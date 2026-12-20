/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */

import java.io.BufferedWriter;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;

/**
 * Project-owned deterministic extractor for the Bedrock-to-Java block-state mapping.
 *
 * <p>It joins three pinned inputs and keeps only the numeric result:
 *
 * <ul>
 *   <li>the Bedrock 2168 block palette, which gives every Bedrock state its network id;</li>
 *   <li>a Java-state-indexed list of Bedrock counterparts, which says which Bedrock state each Java
 *       block state corresponds to;</li>
 *   <li>the official Java block report, which says which block owns each Java state id.</li>
 * </ul>
 *
 * <p>The output is a pair of numbers per Bedrock palette entry and nothing else: no identifier, no
 * state name, no version, no structure from any input file. The inputs themselves are never
 * committed. Both third-party inputs are recorded in {@code provenance/sources.toml} with the
 * maintainer decision that admitted them, and the output carries its own manifest.
 *
 * <pre>
 * java tools/GenerateBedrockBlockMapping.java \
 *     --bedrock-palette &lt;block_palette.nbt&gt; \
 *     --java-to-bedrock &lt;blocks.nbt&gt; \
 *     --blocks-report &lt;generated/reports/blocks.json&gt; \
 *     --output endlink-plugin/src/main/resources/org/endstone/endlinkjava/plugin/bedrock-2168-blocks.txt
 * </pre>
 */
public final class GenerateBedrockBlockMapping {
    private static final String PALETTE_SHA256 =
            "26826e766aa0916d757706adbbb53da0f548308a14ab0ff389db9dec9b297aca";
    private static final String MAPPING_SHA256 =
            "b70797b2ce0d47bef552861562fbdb037201e9763db8cfa59e0a06e55eff0aa8";

    /**
     * The two names Bedrock gives each liquid, each pointing at the other.
     *
     * <p>{@code minecraft:water} and {@code minecraft:flowing_water} are one block under two names,
     * and so are the two lavas. Which name a server uses is the server's choice, and the mapping has
     * to answer for both.
     */
    private static final Map<String, String> LIQUID_TWIN = Map.of(
            "minecraft:water", "minecraft:flowing_water",
            "minecraft:flowing_water", "minecraft:water",
            "minecraft:lava", "minecraft:flowing_lava",
            "minecraft:flowing_lava", "minecraft:lava");

    private static final Map<String, String> STAND_IN = Map.of(
            "minecraft:invisible_bedrock", "minecraft:barrier");

    private static final int BEDROCK_PROTOCOL = 2168;
    private static final int JAVA_PROTOCOL = 776;

    private GenerateBedrockBlockMapping() {
    }

    public static void main(String[] arguments) throws Exception {
        Map<String, String> options = parseOptions(arguments);
        Path palettePath = Path.of(require(options, "--bedrock-palette"));
        Path mappingPath = Path.of(require(options, "--java-to-bedrock"));
        Path blocksReport = Path.of(require(options, "--blocks-report"));
        Path output = Path.of(require(options, "--output"));

        requireDigest(palettePath, PALETTE_SHA256, "Bedrock palette");
        requireDigest(mappingPath, MAPPING_SHA256, "Java-to-Bedrock mapping");

        List<Map<String, Object>> palette = readPalette(palettePath);
        List<Map<String, Object>> javaToBedrock = readJavaToBedrock(mappingPath);
        Map<Integer, String> javaStateOwners = readJavaStateOwners(blocksReport);
        StateFacts javaStateFacts = readJavaStateFacts(blocksReport);

        // Key every Bedrock palette entry by identifier plus its exact state set.
        Map<String, Integer> paletteIndex = new LinkedHashMap<>();
        for (int index = 0; index < palette.size(); index++) {
            paletteIndex.putIfAbsent(paletteKey(palette.get(index)), index);
        }

        // Resolve each Java state to a palette entry. Several Java states legitimately collapse onto
        // one Bedrock state, because Bedrock does not carry every property Java has. Which of them
        // is kept decides what the block looks like: see readJavaStateFacts for why the lowest id is
        // the wrong answer, why the block default is the right one for most properties, and why it
        // is the wrong one for waterlogged. The lowest id remains the tie-break among equals, so the
        // choice stays deterministic either way.
        int[] javaForPalette = new int[palette.size()];
        java.util.Arrays.fill(javaForPalette, -1);
        int resolved = 0;
        for (int javaState = 0; javaState < javaToBedrock.size(); javaState++) {
            Map<String, Object> entry = javaToBedrock.get(javaState);
            Object identifier = entry.get("bedrock_identifier");
            String owner = javaStateOwners.get(javaState);
            String name = namespaced(identifier == null ? owner : identifier.toString());
            @SuppressWarnings("unchecked")
            Map<String, Object> states = (Map<String, Object>) entry.getOrDefault("state", Map.of());
            Integer index = paletteIndex.get(key(name, states));
            if (index == null) {
                throw new IllegalStateException("Java state " + javaState + " (" + owner
                        + ") has no Bedrock palette entry for " + name + " " + states);
            }
            resolved++;
            int chosen = javaForPalette[index];
            if (chosen < 0 || javaStateFacts.better(javaState, chosen)) {
                javaForPalette[index] = javaState;
            }
        }

        // Bedrock names each liquid twice and means the same block by both. Mojang's own
        // Java-to-Bedrock mapping only ever produces one of the two per depth - the source under
        // "water", every flowing level under "flowing_water" - so resolving Java states alone leaves
        // the other half of each pair with no Java state at all. That half is not unused: a server
        // is free to send either name, and BDS sends flowing water as minecraft:water with a depth,
        // which arrived here as nothing and rendered as air. Only the source of a waterfall drew.
        //
        // The two names are the same block, so the twin's answer is this entry's answer.
        int aliased = 0;
        for (int index = 0; index < palette.size(); index++) {
            if (javaForPalette[index] >= 0) {
                continue;
            }
            Map<String, Object> entry = palette.get(index);
            String twinName = LIQUID_TWIN.get(namespaced(entry.get("name").toString()));
            if (twinName == null) {
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> states = (Map<String, Object>) entry.getOrDefault("states", Map.of());
            Integer twin = paletteIndex.get(key(twinName, states));
            if (twin == null || javaForPalette[twin] < 0) {
                continue;
            }
            javaForPalette[index] = javaForPalette[twin];
            aliased++;
        }

        for (int index = 0; index < palette.size(); index++) {
            String standIn = STAND_IN.get(namespaced(palette.get(index).get("name").toString()));
            if (standIn == null || javaForPalette[index] >= 0) {
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> states =
                    (Map<String, Object>) palette.get(index).getOrDefault("states", Map.of());
            javaForPalette[index] = javaForPalette[paletteIndex.get(key(standIn, states))];
        }

        // A Bedrock state no Java state resolved to is very often the same block carrying a property
        // Java has no idea about - a leaf's update_bit, a stem's growth beyond Java's, a hanging
        // sign's Bedrock-only facings. Java has no state for it and never will, but it has a state
        // for the block, and the difference between drawing that and drawing nothing is the
        // difference between a tree and a tree full of holes.
        //
        // So an unresolved state falls back to another state of the same block that did resolve:
        // the one agreeing with it about the most properties, and the lowest palette id among
        // equals so the choice stays deterministic. A block with no resolved state at all - every
        // chemistry element, the education blocks, the deprecated ones - keeps nothing, because
        // there is nothing of it to keep.
        Map<String, List<Integer>> resolvedByName = new LinkedHashMap<>();
        for (int index = 0; index < palette.size(); index++) {
            if (javaForPalette[index] >= 0) {
                resolvedByName
                        .computeIfAbsent(palette.get(index).get("name").toString(),
                                name -> new ArrayList<>())
                        .add(index);
            }
        }
        int approximated = 0;
        for (int index = 0; index < palette.size(); index++) {
            if (javaForPalette[index] >= 0) {
                continue;
            }
            List<Integer> siblings = resolvedByName.get(palette.get(index).get("name").toString());
            if (siblings == null) {
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> states =
                    (Map<String, Object>) palette.get(index).getOrDefault("states", Map.of());
            int best = -1;
            int bestAgreement = -1;
            long bestDistance = Long.MAX_VALUE;
            String blockName = palette.get(index).get("name").toString();
            boolean deadFacing = blockName.endsWith("_stem") || blockName.endsWith("hanging_sign");
            for (int sibling : siblings) {
                @SuppressWarnings("unchecked")
                Map<String, Object> theirs =
                        (Map<String, Object>) palette.get(sibling).getOrDefault("states", Map.of());
                int agreement = 0;
                long distance = 0;
                for (Map.Entry<String, Object> state : states.entrySet()) {
                    if (String.valueOf(theirs.get(state.getKey()))
                            .equals(String.valueOf(state.getValue()))) {
                        agreement++;
                    } else if (!(deadFacing && state.getKey().equals("facing_direction"))
                            && state.getValue() instanceof Number ours
                            && theirs.get(state.getKey()) instanceof Number other) {
                        distance += Math.abs(ours.longValue() - other.longValue());
                    }
                }
                if (agreement > bestAgreement || agreement == bestAgreement && distance < bestDistance) {
                    bestAgreement = agreement;
                    bestDistance = distance;
                    best = sibling;
                }
            }
            javaForPalette[index] = javaForPalette[best];
            approximated++;
        }
        System.out.println("bedrock drawn as a sibling state " + approximated
                + " (the same block, without the property Java has no idea about)");

        // A liquid that is still unresolved means the pairing above stopped being true, and a world
        // with unresolved liquid in it is a world with holes where the water should be. Say so
        // rather than emit it.
        for (int index = 0; index < palette.size(); index++) {
            String name = namespaced(palette.get(index).get("name").toString());
            if (LIQUID_TWIN.containsKey(name) && javaForPalette[index] < 0) {
                throw new IllegalStateException(
                        "Bedrock liquid state has no Java counterpart: " + paletteKey(palette.get(index)));
            }
        }

        int mapped = 0;
        StringBuilder text = new StringBuilder(1 << 19);
        text.append("# EndlinkJava Bedrock-to-Java block-state mapping. Generated: do not edit by hand.\n");
        text.append("# Generator: tools/GenerateBedrockBlockMapping.java\n");
        text.append("bedrock ").append(BEDROCK_PROTOCOL).append('\n');
        text.append("java ").append(JAVA_PROTOCOL).append('\n');
        text.append("count ").append(palette.size()).append('\n');
        for (int index = 0; index < palette.size(); index++) {
            // One line per palette entry, in palette order, so the line number is the runtime id a
            // backend that does not hash uses, and the first field is the id a hashing backend sends.
            int networkId = ((Number) palette.get(index).get("network_id")).intValue();
            int javaState = javaForPalette[index];
            if (javaState >= 0) {
                mapped++;
            }
            text.append("b ").append(networkId).append(' ').append(javaState).append('\n');
        }

        Files.createDirectories(output.getParent());
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8)) {
            writer.write(text.toString());
        }
        byte[] written = Files.readAllBytes(output);
        System.out.println("bedrock states   " + palette.size());
        System.out.println("java states      " + javaToBedrock.size() + " (all resolved: " + resolved + ")");
        System.out.println("liquid aliased   " + aliased
                + " (the name each liquid also answers to)");
        System.out.println("bedrock mapped   " + mapped
                + " (" + (100 * mapped / palette.size()) + "% of the palette)");
        System.out.println("wrote  " + output);
        System.out.println("size   " + written.length);
        System.out.println("sha256 " + sha256(written));
    }

    private static String paletteKey(Map<String, Object> entry) {
        @SuppressWarnings("unchecked")
        Map<String, Object> states = (Map<String, Object>) entry.getOrDefault("states", Map.of());
        return key(entry.get("name").toString(), states);
    }

    /** Identifier plus every state as {@code name=value}, ordered so the key is stable. */
    private static String key(String name, Map<String, Object> states) {
        StringBuilder builder = new StringBuilder(name);
        for (Map.Entry<String, Object> state : new TreeMap<>(states).entrySet()) {
            builder.append('|').append(state.getKey()).append('=').append(state.getValue());
        }
        return builder.toString();
    }

    private static String namespaced(String name) {
        return name.indexOf(':') >= 0 ? name : "minecraft:" + name;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> readPalette(Path path) throws IOException {
        Map<String, Object> root = (Map<String, Object>) readNbt(path);
        return (List<Map<String, Object>>) root.get("blocks");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> readJavaToBedrock(Path path) throws IOException {
        Map<String, Object> root = (Map<String, Object>) readNbt(path);
        return (List<Map<String, Object>>) root.get("bedrock_mappings");
    }

    /**
     * What the report says about each Java state, for choosing between states Bedrock cannot tell
     * apart.
     *
     * <p>Bedrock does not carry every property Java has, so several Java states collapse onto one
     * Bedrock state and one of them has to be kept. Which one is not a free choice. Java orders a
     * boolean property {@code true} before {@code false}, so the lowest colliding state id is the
     * one with {@code waterlogged=true}, and for stairs it is also {@code shape=straight}: keeping
     * it turns every stair, fence, wall and pane in the world waterlogged and squares off every
     * corner stair.
     *
     * <p>Within one collapsed group the properties Bedrock <em>does</em> carry - a stair's facing,
     * its half - are identical across every member, so they contribute the same amount to every
     * score. Only the properties Bedrock leaves out can differ, and preferring agreement with the
     * block default picks {@code shape=straight} for them, which is what a stair with no neighbours
     * looks like.
     *
     * <p>Waterlogging is the exception and is decided before anything else. Java gives every coral,
     * coral fan, sea pickle and conduit a default of {@code waterlogged=true}, because that is where
     * they live, so default agreement fills a dry piece of coral decoration with a block of water.
     * Bedrock has no such property at all: it keeps water in a second block layer, which the chunk
     * reader folds in. Water chosen here is water no backend asked for and that nothing downstream
     * can take away again.
     */
    private record StateFacts(Map<Integer, Integer> affinity, java.util.Set<Integer> waterlogged) {
        /** Whether {@code candidate} is the better member of a collapsed group than {@code chosen}. */
        boolean better(int candidate, int chosen) {
            if (waterlogged.contains(candidate) != waterlogged.contains(chosen)) {
                return !waterlogged.contains(candidate);
            }
            return affinity.getOrDefault(candidate, 0) > affinity.getOrDefault(chosen, 0);
        }
    }

    private static StateFacts readJavaStateFacts(Path blocksReport) throws IOException {
        String json = Files.readString(blocksReport, StandardCharsets.UTF_8);
        Map<Integer, Integer> affinity = new LinkedHashMap<>();
        java.util.Set<Integer> waterlogged = new java.util.TreeSet<>();
        int cursor = 0;
        while (true) {
            int keyStart = json.indexOf("\n  \"minecraft:", cursor);
            if (keyStart < 0) {
                break;
            }
            int nameEnd = json.indexOf('"', json.indexOf('"', keyStart) + 1);
            int objectStart = json.indexOf('{', nameEnd);
            int objectEnd = matching(json, objectStart, '{', '}');
            String body = json.substring(objectStart, objectEnd + 1);
            int arrayStart = body.indexOf('[', body.indexOf("\"states\""));
            int arrayEnd = matching(body, arrayStart, '[', ']');
            String states = body.substring(arrayStart + 1, arrayEnd);

            List<String> stateBodies = new ArrayList<>();
            Map<String, String> defaults = new LinkedHashMap<>();
            int stateCursor = 0;
            while (true) {
                int stateStart = states.indexOf('{', stateCursor);
                if (stateStart < 0) {
                    break;
                }
                int stateEnd = matching(states, stateStart, '{', '}');
                String state = states.substring(stateStart, stateEnd + 1);
                stateBodies.add(state);
                if (state.contains("\"default\"")) {
                    defaults.putAll(readProperties(state));
                }
                stateCursor = stateEnd + 1;
            }
            for (String state : stateBodies) {
                int score = 0;
                Map<String, String> properties = readProperties(state);
                for (Map.Entry<String, String> property : properties.entrySet()) {
                    if (property.getValue().equals(defaults.get(property.getKey()))) {
                        score++;
                    }
                }
                int id = readIntField(state, "\"id\"");
                affinity.put(id, score);
                if ("true".equals(properties.get("waterlogged"))) {
                    waterlogged.add(id);
                }
            }
            cursor = objectEnd;
        }
        return new StateFacts(affinity, waterlogged);
    }

    /** The {@code properties} object of one state in the block report, or empty when it has none. */
    private static Map<String, String> readProperties(String state) {
        Map<String, String> properties = new LinkedHashMap<>();
        int at = state.indexOf("\"properties\"");
        if (at < 0) {
            return properties;
        }
        int objectStart = state.indexOf('{', at);
        int objectEnd = matching(state, objectStart, '{', '}');
        String body = state.substring(objectStart + 1, objectEnd);
        int cursor = 0;
        while (true) {
            int keyStart = body.indexOf('"', cursor);
            if (keyStart < 0) {
                break;
            }
            int keyEnd = body.indexOf('"', keyStart + 1);
            int valueStart = body.indexOf('"', body.indexOf(':', keyEnd));
            int valueEnd = body.indexOf('"', valueStart + 1);
            properties.put(body.substring(keyStart + 1, keyEnd), body.substring(valueStart + 1, valueEnd));
            cursor = valueEnd + 1;
        }
        return properties;
    }

    private static Map<Integer, String> readJavaStateOwners(Path blocksReport) throws IOException {
        String json = Files.readString(blocksReport, StandardCharsets.UTF_8);
        Map<Integer, String> owners = new LinkedHashMap<>();
        int cursor = 0;
        while (true) {
            int keyStart = json.indexOf("\n  \"minecraft:", cursor);
            if (keyStart < 0) {
                break;
            }
            int nameStart = json.indexOf('"', keyStart);
            int nameEnd = json.indexOf('"', nameStart + 1);
            String name = json.substring(nameStart + 1, nameEnd);
            int objectStart = json.indexOf('{', nameEnd);
            int objectEnd = matching(json, objectStart, '{', '}');
            String body = json.substring(objectStart, objectEnd + 1);
            int statesAt = body.indexOf("\"states\"");
            int arrayStart = body.indexOf('[', statesAt);
            int arrayEnd = matching(body, arrayStart, '[', ']');
            String states = body.substring(arrayStart + 1, arrayEnd);
            int stateCursor = 0;
            while (true) {
                int stateStart = states.indexOf('{', stateCursor);
                if (stateStart < 0) {
                    break;
                }
                int stateEnd = matching(states, stateStart, '{', '}');
                owners.put(readIntField(states.substring(stateStart, stateEnd + 1), "\"id\""), name);
                stateCursor = stateEnd + 1;
            }
            cursor = objectEnd;
        }
        return owners;
    }

    // --- Minimal big-endian NBT reader, enough for the two pinned inputs -------------------------

    private static Object readNbt(Path path) throws IOException {
        try (InputStream raw = Files.newInputStream(path);
                DataInputStream input = new DataInputStream(new GZIPInputStream(raw))) {
            int type = input.readUnsignedByte();
            if (type != 10) {
                throw new IOException("expected a root compound but found tag " + type);
            }
            input.readUTF();
            return readPayload(input, 10);
        }
    }

    private static Object readPayload(DataInputStream input, int type) throws IOException {
        switch (type) {
            case 1: return (int) input.readByte();
            case 2: return (int) input.readShort();
            case 3: return input.readInt();
            case 4: return input.readLong();
            case 5: return input.readFloat();
            case 6: return input.readDouble();
            case 7: {
                byte[] bytes = new byte[input.readInt()];
                input.readFully(bytes);
                return bytes;
            }
            case 8: return input.readUTF();
            case 9: {
                int elementType = input.readUnsignedByte();
                int length = input.readInt();
                List<Object> list = new ArrayList<>(Math.max(0, length));
                for (int index = 0; index < length; index++) {
                    list.add(readPayload(input, elementType));
                }
                return list;
            }
            case 10: {
                Map<String, Object> compound = new LinkedHashMap<>();
                while (true) {
                    int childType = input.readUnsignedByte();
                    if (childType == 0) {
                        return compound;
                    }
                    compound.put(input.readUTF(), readPayload(input, childType));
                }
            }
            case 11: {
                int length = input.readInt();
                List<Object> values = new ArrayList<>(length);
                for (int index = 0; index < length; index++) {
                    values.add(input.readInt());
                }
                return values;
            }
            case 12: {
                int length = input.readInt();
                List<Object> values = new ArrayList<>(length);
                for (int index = 0; index < length; index++) {
                    values.add(input.readLong());
                }
                return values;
            }
            default: throw new IOException("unsupported NBT tag " + type);
        }
    }

    // --- shared helpers -------------------------------------------------------------------------

    private static int readIntField(String object, String field) {
        int at = object.indexOf(field);
        int digits = at + field.length();
        while (digits < object.length() && !Character.isDigit(object.charAt(digits))) {
            digits++;
        }
        int end = digits;
        while (end < object.length() && Character.isDigit(object.charAt(end))) {
            end++;
        }
        return Integer.parseInt(object.substring(digits, end));
    }

    private static int matching(String text, int open, char opening, char closing) {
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
        throw new IllegalStateException("unbalanced " + opening);
    }

    private static void requireDigest(Path path, String expected, String what) throws Exception {
        String actual = sha256(Files.readAllBytes(path));
        if (!expected.equals(actual)) {
            throw new IllegalStateException(what + " is not the pinned artifact: expected "
                    + expected + " but found " + actual);
        }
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

    private static String sha256(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }
}
