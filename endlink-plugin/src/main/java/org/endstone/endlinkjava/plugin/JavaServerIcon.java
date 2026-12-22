/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.function.Consumer;

final class JavaServerIcon {
    static final String FILE_NAME = "server-icon.png";
    static final int SIDE = 64;
    static final int MAXIMUM_BYTES = 16 * 1024;
    private static final byte[] PNG_START = {
            (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R'
    };

    private JavaServerIcon() {
    }

    static String load(Path dataFolder, Consumer<String> logger) {
        Path file = dataFolder.resolve(FILE_NAME);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        byte[] png;
        try (InputStream input = Files.newInputStream(file)) {
            png = input.readNBytes(MAXIMUM_BYTES + 1);
        } catch (IOException exception) {
            logger.accept(FILE_NAME + " cannot be read, so the server list shows no icon: " + exception);
            return null;
        }
        String problem = problemWith(png);
        if (problem != null) {
            logger.accept(FILE_NAME + " " + problem + ", so the server list shows no icon");
            return null;
        }
        logger.accept("Java server list icon loaded from " + FILE_NAME);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(png);
    }

    static String problemWith(byte[] png) {
        if (png.length > MAXIMUM_BYTES) {
            return "is larger than " + MAXIMUM_BYTES / 1024 + " KiB";
        }
        if (png.length < PNG_START.length + 8
                || !Arrays.equals(png, 0, PNG_START.length, PNG_START, 0, PNG_START.length)) {
            return "is not a PNG";
        }
        ByteBuffer size = ByteBuffer.wrap(png, PNG_START.length, 8);
        int width = size.getInt();
        int height = size.getInt();
        return width == SIDE && height == SIDE ? null
                : "is " + width + "x" + height + " and has to be " + SIDE + "x" + SIDE;
    }
}
