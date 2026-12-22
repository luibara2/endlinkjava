/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.proxy.frontend.FrontendSkin;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ProfileProperty;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A Java player's own skin as the pixels a Bedrock client is sent, so Bedrock players see them.
 *
 * <p>The profile Mojang's session server returned at login names the skin: a {@code textures}
 * property whose value is base64 JSON with a URL on {@code textures.minecraft.net} and, for a
 * three-pixel-armed skin, {@code "model":"slim"}. That image is fetched and handed to Endlink,
 * which puts it in the client data a Bedrock backend relays to everyone - where it used to put a
 * generated plain one.
 *
 * <p>Only Mojang's texture host is fetched from, the image is size-capped, and any failure is the
 * plain skin rather than a failed join: a skin is not worth refusing a player over.
 */
final class JavaSkinPixels {
    private static final Pattern SKIN_URL = Pattern.compile(
            "\"SKIN\"\\s*:\\s*\\{\\s*\"url\"\\s*:\\s*\"(https?://textures\\.minecraft\\.net/texture/[0-9a-f]{1,128})\"");
    private static final Pattern SLIM = Pattern.compile(
            "\"SKIN\"\\s*:\\s*\\{[^}]*\"metadata\"\\s*:\\s*\\{[^}]*\"model\"\\s*:\\s*\"slim\"");
    /** A skin is a few kilobytes; anything near this is not one. */
    private static final int MAX_IMAGE_BYTES = 256 * 1024;
    private static final Duration TIMEOUT = Duration.ofSeconds(3);
    private static final OwnedHttpClient HTTP = new OwnedHttpClient(() -> HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build());

    private JavaSkinPixels() {
    }

    static void disable() {
        HTTP.close();
    }

    /** The player's skin, or nothing for a default-skinned player or one whose skin cannot be had. */
    static Optional<FrontendSkin> fetch(List<ProfileProperty> properties) {
        try {
            for (ProfileProperty property : properties) {
                if (!JavaProfileSkins.TEXTURES.equals(property.name())) {
                    continue;
                }
                String payload = new String(Base64.getDecoder().decode(property.value()), StandardCharsets.UTF_8);
                Matcher url = SKIN_URL.matcher(payload);
                if (!url.find()) {
                    return Optional.empty();
                }
                boolean slim = SLIM.matcher(payload).find();
                // Mojang writes the URL as http; the same host serves it over TLS.
                byte[] png = download(url.group(1).replaceFirst("^http://", "https://"));
                return png == null ? Optional.empty() : decode(png, slim);
            }
        } catch (IllegalArgumentException | IOException exception) {
            return Optional.empty();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
        return Optional.empty();
    }

    private static byte[] download(String url) throws IOException, InterruptedException {
        HttpResponse<InputStream> response = HTTP.get().send(
                HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT).GET().build(),
                HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream body = response.body()) {
            if (response.statusCode() != 200) {
                return null;
            }
            byte[] bytes = body.readNBytes(MAX_IMAGE_BYTES + 1);
            return bytes.length > MAX_IMAGE_BYTES ? null : bytes;
        }
    }

    /** A PNG as the 64x64 RGBA Bedrock is sent, converting a 64x32 legacy skin as Java itself does. */
    static Optional<FrontendSkin> decode(byte[] png, boolean slim) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        if (image == null || image.getWidth() != 64
                || (image.getHeight() != 64 && image.getHeight() != 32)) {
            return Optional.empty();
        }
        int[] argb = new int[64 * 64];
        image.getRGB(0, 0, 64, image.getHeight(), argb, 0, 64);
        if (image.getHeight() == 32) {
            expandLegacy(argb);
        }
        makeOpaqueWhereJavaDoes(argb);
        byte[] rgba = new byte[64 * 64 * 4];
        for (int index = 0; index < argb.length; index++) {
            int pixel = argb[index];
            rgba[index * 4] = (byte) (pixel >> 16);
            rgba[index * 4 + 1] = (byte) (pixel >> 8);
            rgba[index * 4 + 2] = (byte) pixel;
            rgba[index * 4 + 3] = (byte) (pixel >>> 24);
        }
        return Optional.of(new FrontendSkin(rgba, 64, 64, slim));
    }

    /**
     * A 64x32 skin grown to 64x64, which is what the Java client's own
     * {@code SkinTextureDownloader.processLegacySkin} does before drawing one: the lower half is
     * cleared, the one leg and one arm a legacy skin has are mirrored into the left limbs, and a hat
     * layer painted fully opaque - the old way of having no hat - is made transparent.
     */
    static void expandLegacy(int[] argb) {
        java.util.Arrays.fill(argb, 64 * 32, argb.length, 0);
        int[][] copies = {
                {4, 16, 16, 32, 4, 4}, {8, 16, 16, 32, 4, 4}, {0, 20, 24, 32, 4, 12},
                {4, 20, 16, 32, 4, 12}, {8, 20, 8, 32, 4, 12}, {12, 20, 16, 32, 4, 12},
                {44, 16, -8, 32, 4, 4}, {48, 16, -8, 32, 4, 4}, {40, 20, 0, 32, 4, 12},
                {44, 20, -8, 32, 4, 12}, {48, 20, -16, 32, 4, 12}, {52, 20, -8, 32, 4, 12},
        };
        for (int[] copy : copies) {
            copyMirrored(argb, copy[0], copy[1], copy[2], copy[3], copy[4], copy[5]);
        }
        opaque(argb, 0, 0, 32, 16);
        hatHack(argb, 32, 0, 64, 32);
    }

    /** {@code NativeImage.copyRect} with the mirror across X that every legacy copy asks for. */
    private static void copyMirrored(int[] argb, int x, int y, int dx, int dy, int width, int height) {
        for (int row = 0; row < height; row++) {
            for (int column = 0; column < width; column++) {
                int pixel = argb[(y + row) * 64 + x + column];
                argb[(y + dy + row) * 64 + x + dx + (width - 1 - column)] = pixel;
            }
        }
    }

    /**
     * The base layers made fully opaque, as Java's {@code SkinTextureDownloader} does to every skin:
     * the head, the body and limbs, and the lower-half limbs. Only the outer layers keep alpha.
     */
    static void makeOpaqueWhereJavaDoes(int[] argb) {
        opaque(argb, 0, 0, 32, 16);
        opaque(argb, 0, 16, 64, 32);
        opaque(argb, 16, 48, 48, 64);
    }

    /** Every pixel in the box made fully opaque. */
    private static void opaque(int[] argb, int x1, int y1, int x2, int y2) {
        for (int y = y1; y < y2; y++) {
            for (int x = x1; x < x2; x++) {
                argb[y * 64 + x] |= 0xFF000000;
            }
        }
    }

    /** A box with no pixel under half opacity is taken to mean nothing, and cleared. */
    private static void hatHack(int[] argb, int x1, int y1, int x2, int y2) {
        for (int y = y1; y < y2; y++) {
            for (int x = x1; x < x2; x++) {
                if ((argb[y * 64 + x] >>> 24) < 128) {
                    return;
                }
            }
        }
        for (int y = y1; y < y2; y++) {
            for (int x = x1; x < x2; x++) {
                argb[y * 64 + x] &= 0x00FFFFFF;
            }
        }
    }
}
