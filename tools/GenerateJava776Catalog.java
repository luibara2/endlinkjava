/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Project-owned deterministic extractor for the minimal Java 26.2 / protocol 776 facts EndlinkJava's
 * codecs need: the dynamic registry entry identifiers the configuration state must offer, and the
 * default block-state identifiers a named terrain rule uses.
 *
 * <p>Run it against the exact hash-pinned official server jar. The jar and its reports are never
 * committed; only this generator and its minimized output are. See {@code docs/PROVENANCE_POLICY.md}
 * — every value below is a namespaced identifier or a numeric id required by a named codec, and
 * nothing carries Mojang prose, assets, NBT, or unused report structure.
 *
 * <pre>
 * java tools/GenerateJava776Catalog.java \
 *     --server-jar &lt;server.jar&gt; \
 *     --blocks-report &lt;generated/reports/blocks.json&gt; \
 *     --output java-protocol-latest/src/main/resources/org/endstone/endlinkjava/protocol/latest/java-776-catalog.txt
 * </pre>
 *
 * <p>The output is byte-for-byte reproducible: entries are sorted, line endings are LF, and no
 * timestamp, path, or environment value is written.
 */
public final class GenerateJava776Catalog {
    /** Expected SHA-1 of the official 26.2 server jar, from Mojang's version manifest. */
    private static final String SERVER_JAR_SHA1 = "823e2250d24b3ddac457a60c92a6a941943fcd6a";

    private static final String MINECRAFT_VERSION = "26.2";
    private static final int PROTOCOL_VERSION = 776;

    /**
     * The 27 dynamic registry categories from {@code CONFIG-022}, in that specification's order,
     * paired with the datapack directory each is loaded from. The order fixes the numeric ids the
     * client derives from our Registry Data packets, so it must never be reshuffled casually.
     */
    private static final Map<String, String> DYNAMIC_REGISTRIES = new LinkedHashMap<>();

    static {
        DYNAMIC_REGISTRIES.put("minecraft:chat_type", "chat_type");
        DYNAMIC_REGISTRIES.put("minecraft:worldgen/biome", "worldgen/biome");
        DYNAMIC_REGISTRIES.put("minecraft:dialog", "dialog");
        DYNAMIC_REGISTRIES.put("minecraft:damage_type", "damage_type");
        DYNAMIC_REGISTRIES.put("minecraft:trim_material", "trim_material");
        DYNAMIC_REGISTRIES.put("minecraft:trim_pattern", "trim_pattern");
        DYNAMIC_REGISTRIES.put("minecraft:banner_pattern", "banner_pattern");
        DYNAMIC_REGISTRIES.put("minecraft:enchantment", "enchantment");
        DYNAMIC_REGISTRIES.put("minecraft:painting_variant", "painting_variant");
        DYNAMIC_REGISTRIES.put("minecraft:jukebox_song", "jukebox_song");
        DYNAMIC_REGISTRIES.put("minecraft:instrument", "instrument");
        DYNAMIC_REGISTRIES.put("minecraft:wolf_variant", "wolf_variant");
        DYNAMIC_REGISTRIES.put("minecraft:wolf_sound_variant", "wolf_sound_variant");
        DYNAMIC_REGISTRIES.put("minecraft:cat_variant", "cat_variant");
        DYNAMIC_REGISTRIES.put("minecraft:cat_sound_variant", "cat_sound_variant");
        DYNAMIC_REGISTRIES.put("minecraft:chicken_variant", "chicken_variant");
        DYNAMIC_REGISTRIES.put("minecraft:chicken_sound_variant", "chicken_sound_variant");
        DYNAMIC_REGISTRIES.put("minecraft:cow_variant", "cow_variant");
        DYNAMIC_REGISTRIES.put("minecraft:cow_sound_variant", "cow_sound_variant");
        DYNAMIC_REGISTRIES.put("minecraft:frog_variant", "frog_variant");
        DYNAMIC_REGISTRIES.put("minecraft:pig_variant", "pig_variant");
        DYNAMIC_REGISTRIES.put("minecraft:pig_sound_variant", "pig_sound_variant");
        DYNAMIC_REGISTRIES.put("minecraft:zombie_nautilus_variant", "zombie_nautilus_variant");
        DYNAMIC_REGISTRIES.put("minecraft:world_clock", "world_clock");
        DYNAMIC_REGISTRIES.put("minecraft:timeline", "timeline");
        DYNAMIC_REGISTRIES.put("minecraft:dimension_type", "dimension_type");
        DYNAMIC_REGISTRIES.put("minecraft:sulfur_cube_archetype", "sulfur_cube_archetype");
    }

    /**
     * The only blocks whose default state id EndlinkJava currently needs. Each one is referenced by a
     * named rule in the terrain encoder; the full block-state table is deliberately not extracted.
     */
    private static final List<String> REQUIRED_BLOCKS = List.of(
            "minecraft:air",
            "minecraft:stone",
            "minecraft:dirt",
            "minecraft:grass_block",
            "minecraft:bedrock",
            "minecraft:water",
            "minecraft:sand",
            "minecraft:gravel",
            "minecraft:cobblestone",
            "minecraft:deepslate",
            "minecraft:netherrack",
            "minecraft:end_stone",
            "minecraft:oak_log",
            "minecraft:oak_leaves"
    );

    private GenerateJava776Catalog() {
    }

    public static void main(String[] arguments) throws Exception {
        Map<String, String> options = parseOptions(arguments);
        Path serverJar = Path.of(require(options, "--server-jar"));
        Path blocksReport = Path.of(require(options, "--blocks-report"));
        Path output = Path.of(require(options, "--output"));

        String actualSha1 = sha1(Files.readAllBytes(serverJar));
        if (!SERVER_JAR_SHA1.equals(actualSha1)) {
            throw new IllegalStateException("server jar is not the pinned 26.2 artifact: expected "
                    + SERVER_JAR_SHA1 + " but found " + actualSha1);
        }

        Map<String, List<String>> registries = readRegistries(serverJar);
        Map<String, Integer> blocks = readDefaultBlockStates(blocksReport);

        StringBuilder text = new StringBuilder(16_384);
        text.append("# EndlinkJava Java protocol facts. Generated: do not edit by hand.\n");
        text.append("# Generator: tools/GenerateJava776Catalog.java\n");
        text.append("# Input: official Minecraft server jar, SHA-1 ").append(SERVER_JAR_SHA1).append('\n');
        text.append("version ").append(MINECRAFT_VERSION).append('\n');
        text.append("protocol ").append(PROTOCOL_VERSION).append('\n');
        for (Map.Entry<String, List<String>> registry : registries.entrySet()) {
            text.append("registry ").append(registry.getKey()).append('\n');
            for (String entry : registry.getValue()) {
                text.append("entry ").append(entry).append('\n');
            }
        }
        for (String block : REQUIRED_BLOCKS) {
            Integer id = blocks.get(block);
            if (id == null) {
                throw new IllegalStateException("required block is absent from the report: " + block);
            }
            text.append("block ").append(block).append(' ').append(id).append('\n');
        }

        Files.createDirectories(output.getParent());
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8)) {
            writer.write(text.toString());
        }
        byte[] written = Files.readAllBytes(output);
        System.out.println("wrote " + output);
        System.out.println("size   " + written.length);
        System.out.println("sha256 " + sha256(written));
    }

    private static Map<String, List<String>> readRegistries(Path serverJar) throws IOException {
        // The published artifact is a bundler: the vanilla data lives in the nested version jar.
        List<String> names = new ArrayList<>();
        try (ZipFile outer = new ZipFile(serverJar.toFile())) {
            String nested = null;
            var outerEntries = outer.entries();
            while (outerEntries.hasMoreElements()) {
                String name = outerEntries.nextElement().getName();
                if (name.startsWith("META-INF/versions/") && name.endsWith(".jar")) {
                    if (nested != null) {
                        throw new IllegalStateException("bundler contains more than one version jar");
                    }
                    nested = name;
                }
                names.add(name);
            }
            if (nested == null) {
                names.removeIf(name -> !name.startsWith("data/minecraft/"));
            } else {
                names.clear();
                try (var stream = new java.util.zip.ZipInputStream(outer.getInputStream(outer.getEntry(nested)))) {
                    ZipEntry entry;
                    while ((entry = stream.getNextEntry()) != null) {
                        if (!entry.isDirectory() && entry.getName().startsWith("data/minecraft/")) {
                            names.add(entry.getName());
                        }
                    }
                }
            }
        }

        Map<String, List<String>> registries = new LinkedHashMap<>();
        for (Map.Entry<String, String> registry : DYNAMIC_REGISTRIES.entrySet()) {
            String prefix = "data/minecraft/" + registry.getValue() + "/";
            // A TreeSet fixes a deterministic order that does not depend on zip entry order.
            TreeSet<String> entries = new TreeSet<>();
            for (String name : names) {
                if (!name.startsWith(prefix) || !name.endsWith(".json")) {
                    continue;
                }
                String relative = name.substring(prefix.length(), name.length() - ".json".length());
                if (relative.indexOf('/') >= 0) {
                    continue; // Nested directories are not registry elements.
                }
                entries.add("minecraft:" + relative);
            }
            if (entries.isEmpty()) {
                throw new IllegalStateException("no entries found for registry " + registry.getKey());
            }
            registries.put(registry.getKey(), List.copyOf(entries));
        }
        return Collections.unmodifiableMap(registries);
    }

    /**
     * Extracts only the default state id of each required block from the block report. The report's
     * structure, property domains, and non-default states are not copied.
     */
    private static Map<String, Integer> readDefaultBlockStates(Path blocksReport) throws IOException {
        String json = Files.readString(blocksReport, StandardCharsets.UTF_8);
        Map<String, Integer> defaults = new LinkedHashMap<>();
        for (String block : REQUIRED_BLOCKS) {
            int keyAt = json.indexOf("\n  \"" + block + "\": {");
            if (keyAt < 0) {
                throw new IllegalStateException("block report has no entry for " + block);
            }
            int blockStart = json.indexOf('{', keyAt);
            int blockEnd = matchingBrace(json, blockStart);
            String blockObject = json.substring(blockStart, blockEnd + 1);

            int statesAt = blockObject.indexOf("\"states\"");
            if (statesAt < 0) {
                throw new IllegalStateException("block report has no states for " + block);
            }
            int arrayStart = blockObject.indexOf('[', statesAt);
            int arrayEnd = matchingBracket(blockObject, arrayStart);
            String states = blockObject.substring(arrayStart + 1, arrayEnd);

            Integer defaultId = null;
            int cursor = 0;
            while (cursor < states.length()) {
                int stateStart = states.indexOf('{', cursor);
                if (stateStart < 0) {
                    break;
                }
                int stateEnd = matchingBrace(states, stateStart);
                String state = states.substring(stateStart, stateEnd + 1);
                if (state.contains("\"default\": true")) {
                    defaultId = readIntField(state, "\"id\"");
                    break;
                }
                cursor = stateEnd + 1;
            }
            if (defaultId == null) {
                throw new IllegalStateException("block report has no default state for " + block);
            }
            defaults.put(block, defaultId);
        }
        return defaults;
    }

    private static int readIntField(String object, String field) {
        int at = object.indexOf(field);
        if (at < 0) {
            throw new IllegalStateException("object has no field " + field);
        }
        int digits = at + field.length();
        while (digits < object.length() && !Character.isDigit(object.charAt(digits))) {
            digits++;
        }
        int end = digits;
        while (end < object.length() && Character.isDigit(object.charAt(end))) {
            end++;
        }
        if (end == digits) {
            throw new IllegalStateException("field " + field + " is not numeric");
        }
        return Integer.parseInt(object.substring(digits, end));
    }

    private static int matchingBrace(String text, int open) {
        return matching(text, open, '{', '}');
    }

    private static int matchingBracket(String text, int open) {
        return matching(text, open, '[', ']');
    }

    /** Scans to the balanced closing token, honouring JSON string literals and escapes. */
    private static int matching(String text, int open, char opening, char closing) {
        if (open < 0 || text.charAt(open) != opening) {
            throw new IllegalStateException("expected " + opening + " at offset " + open);
        }
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int index = open; index < text.length(); index++) {
            char character = text.charAt(index);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (character == '\\') {
                    escaped = true;
                } else if (character == '"') {
                    inString = false;
                }
                continue;
            }
            if (character == '"') {
                inString = true;
            } else if (character == opening) {
                depth++;
            } else if (character == closing && --depth == 0) {
                return index;
            }
        }
        throw new IllegalStateException("unbalanced " + opening + " at offset " + open);
    }

    private static Map<String, String> parseOptions(String[] arguments) {
        Map<String, String> options = new LinkedHashMap<>();
        List<String> remaining = new ArrayList<>(List.of(arguments));
        while (remaining.size() >= 2) {
            options.put(remaining.remove(0), remaining.remove(0));
        }
        if (!remaining.isEmpty()) {
            throw new IllegalArgumentException("dangling option: " + remaining.get(0));
        }
        return options;
    }

    private static String require(Map<String, String> options, String name) {
        String value = options.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("missing required option " + name);
        }
        return value;
    }

    private static String sha1(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));
    }

    private static String sha256(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }
}
