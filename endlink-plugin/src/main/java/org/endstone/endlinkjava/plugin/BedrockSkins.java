/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776Packets.ProfileProperty;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * A Bedrock player's skin as a skin a Java client will draw.
 *
 * <p>A Java client draws another player's skin only from a {@code textures} property Mojang signed,
 * and nothing a Bedrock client sends is signed. So a skin has to be signed by someone, and there are
 * two ways this side can get one:
 *
 * <ul>
 *   <li><b>MineSkin</b>, when the operator configures their own API key. The Bedrock skin is
 *       converted to a Java one ({@link BedrockSkinConverter}) and signed: the player's current skin.
 *       Each distinct image is signed once and remembered on disk, so neither a restart nor a player
 *       rejoining spends the key's rate limit again.</li>
 *   <li><b>GeyserMC's global API</b>, which needs no key: every Bedrock player who has joined a
 *       Floodgate server has their skin converted and signed there, and it is looked up by XUID. The
 *       skin a player last wore on such a server, and nothing for one who never has.</li>
 * </ul>
 *
 * <p>MineSkin is tried first when there is a key, and GeyserMC when there is not or when MineSkin
 * fails. An answer of no properties means the player is drawn in a default skin.
 *
 * <p>Process-wide, like the Java sessions it serves: one player seen by five Java players is one
 * lookup.
 */
final class BedrockSkins {
    private static final String USER_AGENT = "EndlinkJava/" + EndlinkJavaVersion.version();
    private static final String MINESKIN = "https://api.mineskin.org";
    private static final String GEYSER_SKIN = "https://api.geysermc.org/v2/skin/";
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    /** How long a job may take before it is given up on: MineSkin's queue answers in seconds. */
    private static final Duration JOB_DEADLINE = Duration.ofSeconds(90);
    private static final int MAX_REMEMBERED = 4096;
    private static final int MAX_RESPONSE_BYTES = 256 * 1024;
    private static final String CACHE_FILE = "bedrock-skins.properties";

    private static volatile BedrockSkins instance = new BedrockSkins("", false, null, message -> {
    });

    private final String mineskinKey;
    private final boolean geyserLookup;
    private final Path cacheFile;
    private final Consumer<String> log;
    private final OwnedHttpClient http = new OwnedHttpClient(
            () -> HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
    /** One MineSkin job at a time: a key's grant is one concurrent job. */
    private final ExecutorService mineskinWorker = Executors.newFixedThreadPool(1, daemon("endlinkjava-mineskin"));
    private final ExecutorService lookupWorkers = Executors.newFixedThreadPool(2, daemon("endlinkjava-skin-lookup"));
    private final Map<String, List<ProfileProperty>> signed = synchronizedLru();
    private final Map<String, CompletableFuture<List<ProfileProperty>>> inFlight = new ConcurrentHashMap<>();

    private BedrockSkins(String mineskinKey, boolean geyserLookup, Path cacheFile, Consumer<String> log) {
        this.mineskinKey = mineskinKey == null ? "" : mineskinKey.trim();
        this.geyserLookup = geyserLookup;
        this.cacheFile = cacheFile;
        this.log = log;
        loadCache();
    }

    /** Sets how skins are found, from the operator's configuration. */
    static void configure(String mineskinKey, boolean geyserLookup, Path dataFolder, Consumer<String> log) {
        BedrockSkins previous = instance;
        instance = new BedrockSkins(mineskinKey, geyserLookup,
                dataFolder == null ? null : dataFolder.resolve(CACHE_FILE), log);
        previous.shutdown();
        String routes = (instance.mineskinKey.isEmpty() ? "" : "MineSkin (live skins)")
                + (instance.mineskinKey.isEmpty() || !geyserLookup ? "" : ", then ")
                + (geyserLookup ? "GeyserMC's last known skin" : "");
        log.accept("Bedrock players' skins come from " + (routes.isEmpty() ? "nowhere: they are drawn in a"
                + " default skin" : routes));
    }

    static void disable() {
        BedrockSkins previous = instance;
        instance = new BedrockSkins("", false, null, message -> {
        });
        previous.shutdown();
    }

    static BedrockSkins get() {
        return instance;
    }

    boolean enabled() {
        return !mineskinKey.isEmpty() || geyserLookup;
    }

    /** One Bedrock player's skin, as the player list carries it. */
    record Request(String xuid, int width, int height, byte[] rgba, String resourcePatch,
                   String geometryData, String armSize) {
    }

    /** The signed skin for this request if it is already known, and otherwise nothing. */
    List<ProfileProperty> known(Request request) {
        if (!enabled()) {
            return List.of();
        }
        String key = mineskinKey.isEmpty() ? geyserKey(request.xuid()) : imageKey(request);
        List<ProfileProperty> hit = key == null ? null : signed.get(key);
        return hit == null ? List.of() : hit;
    }

    /** Finds the signed skin for one Bedrock player; completes with none when there is none to be had. */
    CompletableFuture<List<ProfileProperty>> resolve(Request request) {
        if (!enabled()) {
            return CompletableFuture.completedFuture(List.of());
        }
        if (!mineskinKey.isEmpty()) {
            String key = imageKey(request);
            if (key != null) {
                return cached(key, () -> CompletableFuture.supplyAsync(() -> sign(request), mineskinWorker))
                        .thenCompose(found -> found.isEmpty() ? lookup(request.xuid())
                                : CompletableFuture.completedFuture(found));
            }
        }
        return lookup(request.xuid());
    }

    private CompletableFuture<List<ProfileProperty>> lookup(String xuid) {
        String key = geyserKey(xuid);
        if (!geyserLookup || key == null) {
            return CompletableFuture.completedFuture(List.of());
        }
        return cached(key, () -> CompletableFuture.supplyAsync(() -> geyser(xuid), lookupWorkers));
    }

    private CompletableFuture<List<ProfileProperty>> cached(
            String key, java.util.function.Supplier<CompletableFuture<List<ProfileProperty>>> work) {
        List<ProfileProperty> hit = signed.get(key);
        if (hit != null) {
            return CompletableFuture.completedFuture(hit);
        }
        return inFlight.computeIfAbsent(key, ignored -> work.get().whenComplete((found, failure) -> {
            inFlight.remove(key);
            if (found != null && !found.isEmpty()) {
                signed.put(key, found);
                if (key.startsWith("image:")) {
                    saveCache();
                }
            }
        }).exceptionally(failure -> List.of()));
    }

    /** The cache key for a converted image, or null for a skin that does not convert. */
    private static String imageKey(Request request) {
        try {
            byte[] png = convert(request).png();
            return "image:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(png));
        } catch (IOException | IllegalStateException | NoSuchAlgorithmException invalid) {
            return null;
        }
    }

    private static String geyserKey(String xuid) {
        return xuid != null && xuid.matches("[0-9]{1,20}") ? "xuid:" + xuid : null;
    }

    private static BedrockSkinConverter.JavaSkin convert(Request request) {
        return BedrockSkinConverter.convert(request.width(), request.height(), request.rgba(),
                        request.resourcePatch(), request.geometryData(), request.armSize())
                .orElseThrow(() -> new IllegalStateException("skin does not convert"));
    }

    /** Uploads the converted skin to MineSkin's queue and waits for its signed texture. */
    private List<ProfileProperty> sign(Request request) {
        try {
            BedrockSkinConverter.JavaSkin skin = convert(request);
            String boundary = "endlinkjava" + Long.toHexString(System.nanoTime());
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            field(body, boundary, "variant", skin.slim() ? "slim" : "classic");
            field(body, boundary, "visibility", "unlisted");
            field(body, boundary, "name", "endlinkjava");
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\n"
                    + "Content-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            body.write(skin.png());
            body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            long deadline = System.nanoTime() + JOB_DEADLINE.toNanos();
            Map<?, ?> queued = null;
            while (queued == null) {
                HttpResponse<InputStream> response = http.get().send(mineskin("/v2/queue")
                                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(),
                        HttpResponse.BodyHandlers.ofInputStream());
                Map<?, ?> answer = json(response);
                if (response.statusCode() == 429) {
                    waitOut(answer, deadline);
                    continue;
                }
                if (response.statusCode() / 100 != 2 || !(answer.get("job") instanceof Map<?, ?> job)) {
                    log.accept("MineSkin refused a Bedrock skin (HTTP " + response.statusCode() + "): "
                            + messages(answer));
                    return List.of();
                }
                queued = job;
            }
            String jobId = String.valueOf(queued.get("id"));
            while (System.nanoTime() < deadline) {
                Thread.sleep(2_000);
                HttpResponse<InputStream> response = http.get().send(mineskin("/v2/queue/" + jobId).GET().build(),
                        HttpResponse.BodyHandlers.ofInputStream());
                Map<?, ?> answer = json(response);
                String status = answer.get("job") instanceof Map<?, ?> job ? String.valueOf(job.get("status")) : "";
                if ("completed".equals(status)) {
                    return textures(answer.get("skin") instanceof Map<?, ?> s ? s.get("texture") : null);
                }
                if ("failed".equals(status)) {
                    log.accept("MineSkin could not sign a Bedrock skin: " + messages(answer));
                    return List.of();
                }
            }
            log.accept("MineSkin did not sign a Bedrock skin within " + JOB_DEADLINE.toSeconds() + "s");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException failure) {
            log.accept("Could not sign a Bedrock skin through MineSkin: " + failure);
        }
        return List.of();
    }

    /** The skin GeyserMC last converted for this XUID, or none. */
    private List<ProfileProperty> geyser(String xuid) {
        try {
            HttpResponse<InputStream> response = http.get().send(HttpRequest.newBuilder(URI.create(GEYSER_SKIN + xuid))
                    .timeout(TIMEOUT).header("User-Agent", USER_AGENT).GET().build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            Map<?, ?> answer = json(response);
            if (response.statusCode() == 200 && answer.get("value") instanceof String value
                    && answer.get("signature") instanceof String signature && !value.isEmpty()) {
                return List.of(new ProfileProperty(JavaProfileSkins.TEXTURES, value, signature));
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException failure) {
            log.accept("Could not look up a Bedrock skin at GeyserMC: " + failure);
        }
        return List.of();
    }

    private HttpRequest.Builder mineskin(String path) {
        return HttpRequest.newBuilder(URI.create(MINESKIN + path)).timeout(TIMEOUT)
                .header("User-Agent", USER_AGENT)
                .header("Authorization", "Bearer " + mineskinKey);
    }

    private static List<ProfileProperty> textures(Object texture) {
        if (texture instanceof Map<?, ?> t && t.get("data") instanceof Map<?, ?> data
                && data.get("value") instanceof String value && data.get("signature") instanceof String signature) {
            return List.of(new ProfileProperty(JavaProfileSkins.TEXTURES, value, signature));
        }
        return List.of();
    }

    /** Sleeps until MineSkin's rate limit says the next job may go, or the deadline passes. */
    private static void waitOut(Map<?, ?> answer, long deadline) throws InterruptedException, IOException {
        long millis = 5_000;
        if (answer.get("rateLimit") instanceof Map<?, ?> limit && limit.get("next") instanceof Map<?, ?> next
                && next.get("relative") instanceof Number relative) {
            millis = Math.max(1_000, relative.longValue());
        }
        if (System.nanoTime() + millis * 1_000_000L > deadline) {
            throw new IOException("MineSkin rate limit outlasts the deadline");
        }
        Thread.sleep(millis);
    }

    private static Map<?, ?> json(HttpResponse<InputStream> response) throws IOException {
        byte[] bytes;
        try (InputStream body = response.body()) {
            bytes = body.readNBytes(MAX_RESPONSE_BYTES + 1);
        }
        if (bytes.length > MAX_RESPONSE_BYTES) {
            throw new IOException("response too large");
        }
        Object parsed = bytes.length == 0 ? Map.of()
                : BedrockForms.parseJson(new String(bytes, StandardCharsets.UTF_8));
        return parsed instanceof Map<?, ?> map ? map : Map.of();
    }

    private static String messages(Map<?, ?> answer) {
        Object errors = answer.get("errors");
        return errors != null ? String.valueOf(errors) : String.valueOf(answer.get("messages"));
    }

    private static void field(OutputStream body, String boundary, String name, String value) throws IOException {
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
                + value + "\r\n").getBytes(StandardCharsets.UTF_8));
    }

    /** Signed images from earlier runs: one line each, {@code image:<sha256>=<value> <signature>}. */
    private void loadCache() {
        if (cacheFile == null || Files.notExists(cacheFile)) {
            return;
        }
        Properties stored = new Properties();
        try (InputStream in = Files.newInputStream(cacheFile)) {
            stored.load(in);
        } catch (IOException | IllegalArgumentException unreadable) {
            log.accept("Ignoring an unreadable " + CACHE_FILE + ": " + unreadable);
            return;
        }
        for (String key : stored.stringPropertyNames()) {
            String[] parts = stored.getProperty(key).split(" ", 2);
            if (key.startsWith("image:") && parts.length == 2) {
                signed.put(key, List.of(new ProfileProperty(JavaProfileSkins.TEXTURES, parts[0], parts[1])));
            }
        }
    }

    private void saveCache() {
        if (cacheFile == null) {
            return;
        }
        Properties stored = new Properties();
        synchronized (signed) {
            for (Map.Entry<String, List<ProfileProperty>> entry : signed.entrySet()) {
                if (entry.getKey().startsWith("image:") && !entry.getValue().isEmpty()) {
                    ProfileProperty textures = entry.getValue().get(0);
                    stored.setProperty(entry.getKey(), textures.value() + " " + textures.signature());
                }
            }
        }
        try (OutputStream out = Files.newOutputStream(cacheFile)) {
            stored.store(out, "Bedrock skins MineSkin has signed, by converted image; safe to delete");
        } catch (IOException failure) {
            log.accept("Could not save " + CACHE_FILE + ": " + failure);
        }
    }

    private void shutdown() {
        http.close();
        mineskinWorker.shutdownNow();
        lookupWorkers.shutdownNow();
    }

    private static Map<String, List<ProfileProperty>> synchronizedLru() {
        return java.util.Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, List<ProfileProperty>> eldest) {
                return size() > MAX_REMEMBERED;
            }
        });
    }

    private static java.util.concurrent.ThreadFactory daemon(String name) {
        return runnable -> {
            Thread thread = new Thread(runnable, name);
            thread.setDaemon(true);
            return thread;
        };
    }
}
