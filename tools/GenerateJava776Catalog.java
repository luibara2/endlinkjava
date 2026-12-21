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
import java.util.TreeMap;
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
 *     --registries-report &lt;generated/reports/registries.json&gt; \
 *     --output java-protocol-latest/src/main/resources/org/endstone/endlinkjava/protocol/latest/java-776-catalog.txt
 * </pre>
 *
 * <p>The output is byte-for-byte reproducible: entries are sorted, line endings are LF, and no
 * timestamp, path, or environment value is written.
 */
public final class GenerateJava776Catalog {
    /**
     * The releases this generator knows, each pinned to the SHA-1 of its official server jar from
     * Mojang's version manifest and to the protocol number that release speaks. {@code --version}
     * picks one; without it the generator produces the 26.2 facts exactly as it always has.
     */
    private record Release(String version, int protocol, String serverJarSha1, List<String> addedRegistries) {
    }

    private static final Map<String, Release> RELEASES = Map.of(
            "26.2", new Release("26.2", 776, "823e2250d24b3ddac457a60c92a6a941943fcd6a", List.of()),
            // 26.3 synchronises three registries 26.2 kept to itself - decorated_pot_pattern moved
            // from built-in to data-driven - read out of RegistryDataLoader.SYNCHRONIZED_REGISTRIES
            // in the pinned jar. A client that is sent no entries for one holds it empty.
            "26.3", new Release("26.3", 777, "33680f5f2ac32864d6d7cf5e56a705fdb3e05f4c", List.of(
                    "minecraft:decorated_pot_pattern",
                    "minecraft:block_transformer",
                    "minecraft:worldgen/block_state_provider")),
            "26.4", new Release("26.4", 778, "61082a6d523bb729ae1e775a0c3c74bdee576c27", List.of(
                    "minecraft:decorated_pot_pattern",
                    "minecraft:block_transformer",
                    "minecraft:worldgen/block_state_provider",
                    "minecraft:block_sound_set",
                    "minecraft:dispense_behavior")),
            "26.4.1", new Release("26.4.1", 779, "20079a472e74225dc17f924ae69eb7710b372f58", List.of(
                    "minecraft:decorated_pot_pattern",
                    "minecraft:block_transformer",
                    "minecraft:worldgen/block_state_provider",
                    "minecraft:block_sound_set",
                    "minecraft:dispense_behavior")));

    /** Expected SHA-1 of the official server jar for the release being generated. */
    private static String SERVER_JAR_SHA1;

    private static String MINECRAFT_VERSION;
    private static int PROTOCOL_VERSION;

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
            "minecraft:oak_leaves",
            // What Bedrock's Education Edition blocks are drawn as: allow and deny are solid cubes
            // with no Java counterpart, and these are the nearest honest stand-ins.
            "minecraft:lime_concrete",
            "minecraft:red_concrete"
    );

    /**
     * The wall Bedrock's {@code border_block} is drawn as. The border block is a wall - it connects
     * low and tall to its neighbours and stands on a post exactly as a wall does - with no Java
     * counterpart, so every one of its states is given the matching state of a real wall.
     */
    private static final String BORDER_WALL = "minecraft:red_nether_brick_wall";

    private GenerateJava776Catalog() {
    }

    public static void main(String[] arguments) throws Exception {
        Map<String, String> options = parseOptions(arguments);
        Path serverJar = Path.of(require(options, "--server-jar"));
        Path blocksReport = Path.of(require(options, "--blocks-report"));
        Path registriesReport = Path.of(require(options, "--registries-report"));
        Path output = Path.of(require(options, "--output"));
        Release release = RELEASES.get(options.getOrDefault("--version", "26.2"));
        if (release == null) {
            throw new IllegalArgumentException("--version must be one of " + RELEASES.keySet());
        }
        SERVER_JAR_SHA1 = release.serverJarSha1();
        MINECRAFT_VERSION = release.version();
        PROTOCOL_VERSION = release.protocol();
        for (String registry : release.addedRegistries()) {
            DYNAMIC_REGISTRIES.put(registry, registry.substring("minecraft:".length()));
        }

        String actualSha1 = sha1(Files.readAllBytes(serverJar));
        if (!SERVER_JAR_SHA1.equals(actualSha1)) {
            throw new IllegalStateException("server jar is not the pinned " + MINECRAFT_VERSION + " artifact: expected "
                    + SERVER_JAR_SHA1 + " but found " + actualSha1);
        }

        Map<String, List<String>> registries = readRegistries(serverJar);
        Map<String, Integer> blocks = readDefaultBlockStates(blocksReport);

        // Numeric ids the client will agree with: dynamic registries are numbered by the order this
        // generator emits them, static ones by the client's own built-in protocol ids.
        Map<String, Map<String, Integer>> registryIds = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> registry : registries.entrySet()) {
            Map<String, Integer> ids = new LinkedHashMap<>();
            List<String> entries = registry.getValue();
            for (int index = 0; index < entries.size(); index++) {
                ids.put(entries.get(index), index);
            }
            registryIds.put(registry.getKey(), ids);
        }
        registryIds.putAll(readStaticRegistryIds(registriesReport));
        Map<String, List<Tag>> tags = readTags(serverJar, registryIds);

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
        for (Map.Entry<String, List<Tag>> group : tags.entrySet()) {
            Map<String, Integer> ids = registryIds.get(group.getKey());
            text.append("tagregistry ").append(group.getKey()).append(' ').append(ids.size()).append('\n');
            for (Tag tag : group.getValue()) {
                text.append("tag ").append(tag.id());
                for (int entry : tag.entries()) {
                    text.append(' ').append(entry);
                }
                text.append('\n');
            }
        }
        for (String block : REQUIRED_BLOCKS) {
            Integer id = blocks.get(block);
            if (id == null) {
                throw new IllegalStateException("required block is absent from the report: " + block);
            }
            text.append("block ").append(block).append(' ').append(id).append('\n');
        }

        // The numeric type of every block entity. A chest, a sign or a shulker box is drawn by a
        // renderer keyed on this id, not by the block model, so a column that names none of them
        // renders those blocks as nothing at all. The ids are the client's own built-in ones.
        Map<String, Integer> blockEntityTypes = registryIds.get("minecraft:block_entity_type");
        if (blockEntityTypes == null || blockEntityTypes.isEmpty()) {
            throw new IllegalStateException("the registry report carries no block entity types");
        }
        for (Map.Entry<String, Integer> type : new TreeMap<>(blockEntityTypes).entrySet()) {
            text.append("blockentity ").append(type.getKey()).append(' ').append(type.getValue())
                    .append('\n');
        }

        // The numeric type of every entity. A Java client is told what an entity is by this id and
        // nothing else - there is no identifier on the wire - so an entity cannot be spawned without
        // it, starting with minecraft:player for another player's body.
        Map<String, Integer> entityTypes = registryIds.get("minecraft:entity_type");
        if (entityTypes == null || entityTypes.isEmpty()) {
            throw new IllegalStateException("the registry report carries no entity types");
        }
        if (!entityTypes.containsKey("minecraft:player")) {
            throw new IllegalStateException("the entity type registry has no minecraft:player");
        }
        for (Map.Entry<String, Integer> type : new TreeMap<>(entityTypes).entrySet()) {
            text.append("entity ").append(type.getKey()).append(' ').append(type.getValue())
                    .append('\n');
        }

        // The numeric id of every item. A Java item stack names its item by this id and nothing else,
        // so an inventory cannot be sent without it. Bedrock sends its items by identifier, and the
        // two editions agree on the great majority of those names, which is what makes the join a
        // lookup here rather than a hand-written table.
        Map<String, Integer> items = registryIds.get("minecraft:item");
        if (items == null || items.isEmpty()) {
            throw new IllegalStateException("the registry report carries no items");
        }
        if (!items.containsKey("minecraft:air")) {
            throw new IllegalStateException("the item registry has no minecraft:air");
        }
        for (Map.Entry<String, Integer> item : new TreeMap<>(items).entrySet()) {
            text.append("item ").append(item.getKey()).append(' ').append(item.getValue())
                    .append('\n');
        }

        // The numeric id of every menu. Open Screen names the kind of window it is putting in front
        // of the player by this id and nothing else, so a chest cannot be opened without it, and the
        // id decides how many slots the client draws - which is the difference between a chest and a
        // double chest.
        Map<String, Integer> menus = registryIds.get("minecraft:menu");
        if (menus == null || menus.isEmpty()) {
            throw new IllegalStateException("the registry report carries no menus");
        }
        if (!menus.containsKey("minecraft:generic_9x3")) {
            throw new IllegalStateException("the menu registry has no minecraft:generic_9x3");
        }
        for (Map.Entry<String, Integer> menu : new TreeMap<>(menus).entrySet()) {
            text.append("menu ").append(menu.getKey()).append(' ').append(menu.getValue())
                    .append('\n');
        }

        // Two facts about block states that a translated world cannot be built without, and that no
        // packet carries. Bedrock leaves out the properties these describe and its client works them
        // out locally, so a proxy has to do the same and needs to know where they live in a state id.
        List<BlockShape> shapes = readBlockShapes(blocksReport);
        // Every dry state of the border wall, in a fixed order the reader decodes: east, north,
        // south and west each none, low, tall, then the post absent or present.
        int[] wall = readWallStates(blocksReport, BORDER_WALL);
        text.append("wallstates");
        for (int state : wall) {
            text.append(' ').append(state);
        }
        text.append('\n');
        for (BlockShape shape : shapes) {
            if (shape.stairs()) {
                text.append("stairs ").append(shape.minimumState())
                        .append(' ').append(shape.stride("facing"))
                        .append(' ').append(shape.stride("half"))
                        .append(' ').append(shape.stride("shape"))
                        .append('\n');
            }
        }
        for (BlockShape shape : shapes) {
            int stride = shape.stride("waterlogged");
            if (stride > 0) {
                text.append("waterloggable ").append(shape.minimumState())
                        .append(' ').append(shape.stateCount())
                        .append(' ').append(stride)
                        .append('\n');
            }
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

    /**
     * Where each property of one block lives inside that block's run of state ids.
     *
     * <p>Java numbers a block's states contiguously, ordered by its properties sorted by name with
     * each property's values in declaration order, so a property's position is a stride: the
     * distance between two ids that differ in it and nothing else. That makes reading a property out
     * of a state id, or building the id that differs in one property, plain arithmetic.
     */
    private record BlockShape(
            String name,
            int minimumState,
            int stateCount,
            Map<String, Integer> strides,
            Map<String, List<String>> values
    ) {
        /** The distance between two ids differing only in {@code property}, or 0 if it has none. */
        int stride(String property) {
            return strides.getOrDefault(property, 0);
        }

        /** Whether this is a stair block, by the exact property set every stair block has. */
        boolean stairs() {
            List<String> shape = values.get("shape");
            return shape != null
                    && strides.containsKey("facing")
                    && strides.containsKey("half")
                    && shape.equals(List.of(
                            "straight", "inner_left", "inner_right", "outer_left", "outer_right"));
        }
    }

    /** Every block in the report whose states carry a property this project has to resolve itself. */
    private static List<BlockShape> readBlockShapes(Path blocksReport) throws IOException {
        String json = Files.readString(blocksReport, StandardCharsets.UTF_8);
        List<BlockShape> shapes = new ArrayList<>();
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
            cursor = objectEnd;

            int arrayStart = body.indexOf('[', body.indexOf("\"states\""));
            int arrayEnd = matching(body, arrayStart, '[', ']');
            String states = body.substring(arrayStart + 1, arrayEnd);

            Map<Integer, Map<String, String>> byId = new TreeMap<>();
            int stateCursor = 0;
            while (true) {
                int stateStart = states.indexOf('{', stateCursor);
                if (stateStart < 0) {
                    break;
                }
                int stateEnd = matching(states, stateStart, '{', '}');
                String state = states.substring(stateStart, stateEnd + 1);
                byId.put(readIntField(state, "\"id\""), readStateProperties(state));
                stateCursor = stateEnd + 1;
            }
            if (byId.isEmpty()) {
                continue;
            }
            int minimum = byId.keySet().iterator().next();
            Map<String, String> base = byId.get(minimum);
            if (base.isEmpty()) {
                continue;
            }

            Map<String, Integer> strides = new LinkedHashMap<>();
            Map<String, List<String>> values = new LinkedHashMap<>();
            for (String property : base.keySet()) {
                List<String> seen = new ArrayList<>();
                int stride = 0;
                for (Map.Entry<Integer, Map<String, String>> entry : byId.entrySet()) {
                    String value = entry.getValue().get(property);
                    if (!seen.contains(value)) {
                        seen.add(value);
                    }
                    if (stride == 0 && !value.equals(base.get(property))) {
                        stride = entry.getKey() - minimum;
                    }
                }
                if (stride > 0) {
                    strides.put(property, stride);
                    values.put(property, seen);
                }
            }
            if (strides.containsKey("waterlogged") || strides.containsKey("shape")) {
                shapes.add(new BlockShape(name, minimum, byId.size(), strides, values));
            }
        }
        shapes.sort((left, right) -> Integer.compare(left.minimumState(), right.minimumState()));
        return shapes;
    }

    /** The {@code properties} object of one state in the block report. */
    private static Map<String, String> readStateProperties(String state) {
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

    /** One resolved tag: an identifier and the numeric registry indices it finally contains. */
    private record Tag(String id, List<Integer> entries) {
    }

    /**
     * Reads the built-in numeric id of every entry of every static registry from the registry report.
     * These are the client's own built-in ids and are never transmitted, so both sides already agree.
     */
    private static Map<String, Map<String, Integer>> readStaticRegistryIds(Path registriesReport)
            throws IOException {
        String json = Files.readString(registriesReport, StandardCharsets.UTF_8);
        Map<String, Map<String, Integer>> registries = new LinkedHashMap<>();
        int cursor = json.indexOf('{');
        int end = matchingBrace(json, cursor);
        int position = cursor + 1;
        while (position < end) {
            int keyStart = json.indexOf('"', position);
            if (keyStart < 0 || keyStart > end) {
                break;
            }
            int keyEnd = json.indexOf('"', keyStart + 1);
            String registryId = json.substring(keyStart + 1, keyEnd);
            int valueStart = json.indexOf('{', keyEnd);
            int valueEnd = matchingBrace(json, valueStart);
            String body = json.substring(valueStart, valueEnd + 1);

            Map<String, Integer> ids = new LinkedHashMap<>();
            int entriesAt = body.indexOf("\"entries\"");
            if (entriesAt >= 0) {
                int entriesStart = body.indexOf('{', entriesAt);
                int entriesEnd = matchingBrace(body, entriesStart);
                int entryCursor = entriesStart + 1;
                while (entryCursor < entriesEnd) {
                    int nameStart = body.indexOf('"', entryCursor);
                    if (nameStart < 0 || nameStart > entriesEnd) {
                        break;
                    }
                    int nameEnd = body.indexOf('"', nameStart + 1);
                    String name = body.substring(nameStart + 1, nameEnd);
                    int objectStart = body.indexOf('{', nameEnd);
                    int objectEnd = matchingBrace(body, objectStart);
                    ids.put(name, readIntField(body.substring(objectStart, objectEnd + 1), "\"protocol_id\""));
                    entryCursor = objectEnd + 1;
                }
            }
            registries.put(registryId, ids);
            position = valueEnd + 1;
        }
        return registries;
    }

    /**
     * Reads every vanilla tag whose registry the client will know about, and flattens it to numeric
     * ids. Tag references are resolved recursively and entries marked not required are dropped when
     * absent, because the wire form carries plain numbers and nothing else ({@code CONFIG-019}).
     *
     * <p>Tags for registries that are never synchronized to a client - the worldgen and villager-trade
     * datapack registries - are skipped: their entries have no numeric id to send.
     */
    private static Map<String, List<Tag>> readTags(
            Path serverJar,
            Map<String, Map<String, Integer>> registryIds
    ) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (ZipFile outer = new ZipFile(serverJar.toFile())) {
            String nested = null;
            var outerEntries = outer.entries();
            while (outerEntries.hasMoreElements()) {
                String name = outerEntries.nextElement().getName();
                if (name.startsWith("META-INF/versions/") && name.endsWith(".jar")) {
                    nested = name;
                }
            }
            if (nested == null) {
                throw new IllegalStateException("bundler contains no version jar");
            }
            try (var stream = new java.util.zip.ZipInputStream(outer.getInputStream(outer.getEntry(nested)))) {
                ZipEntry entry;
                while ((entry = stream.getNextEntry()) != null) {
                    String name = entry.getName();
                    if (entry.isDirectory()
                            || !name.startsWith("data/minecraft/tags/")
                            || !name.endsWith(".json")) {
                        continue;
                    }
                    files.put(name, stream.readAllBytes());
                }
            }
        }

        // Longest-prefix match separates the registry path from a tag name that also has slashes:
        // tags/block/mineable/pickaxe is registry "block", tag "mineable/pickaxe".
        Map<String, Map<String, String>> sources = new TreeMap<>();
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            String relative = file.getKey().substring("data/minecraft/tags/".length(),
                    file.getKey().length() - ".json".length());
            String registryId = null;
            int matchedLength = -1;
            for (String candidate : registryIds.keySet()) {
                String path = candidate.substring("minecraft:".length());
                if ((relative.equals(path) || relative.startsWith(path + "/"))
                        && path.length() > matchedLength) {
                    registryId = candidate;
                    matchedLength = path.length();
                }
            }
            if (registryId == null) {
                continue;
            }
            String tagName = "minecraft:" + relative.substring(matchedLength + 1);
            sources.computeIfAbsent(registryId, ignored -> new TreeMap<>())
                    .put(tagName, new String(file.getValue(), StandardCharsets.UTF_8));
        }

        Map<String, List<Tag>> tags = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, String>> registry : sources.entrySet()) {
            Map<String, Integer> ids = registryIds.get(registry.getKey());
            if (ids.isEmpty()) {
                continue;
            }
            List<Tag> resolved = new ArrayList<>(registry.getValue().size());
            for (String tagName : registry.getValue().keySet()) {
                TreeSet<Integer> entries = new TreeSet<>();
                resolveTag(registry.getKey(), tagName, registry.getValue(), ids, entries, new ArrayList<>());
                resolved.add(new Tag(tagName, List.copyOf(entries)));
            }
            tags.put(registry.getKey(), List.copyOf(resolved));
        }
        return tags;
    }

    private static void resolveTag(
            String registryId,
            String tagName,
            Map<String, String> sources,
            Map<String, Integer> ids,
            TreeSet<Integer> entries,
            List<String> visiting
    ) {
        if (visiting.contains(tagName)) {
            throw new IllegalStateException("tag cycle through " + registryId + " " + tagName);
        }
        String json = sources.get(tagName);
        if (json == null) {
            throw new IllegalStateException("tag " + tagName + " is missing from " + registryId);
        }
        visiting.add(tagName);
        for (String value : readTagValues(json)) {
            boolean required = !value.startsWith("?");
            String reference = required ? value : value.substring(1);
            if (reference.startsWith("#")) {
                String nested = reference.substring(1);
                if (!sources.containsKey(nested)) {
                    if (required) {
                        throw new IllegalStateException(
                                "tag " + tagName + " references missing tag " + nested);
                    }
                    continue;
                }
                resolveTag(registryId, nested, sources, ids, entries, visiting);
                continue;
            }
            Integer id = ids.get(reference);
            if (id == null) {
                if (required) {
                    throw new IllegalStateException(
                            "tag " + tagName + " references unknown entry " + reference);
                }
                continue;
            }
            entries.add(id);
        }
        visiting.remove(visiting.size() - 1);
    }

    /**
     * Extracts a tag file's {@code values}. A value is either a plain identifier or an object with an
     * {@code id} and an optional {@code required} flag; a non-required value is returned with a
     * {@code ?} marker so the caller can drop it when it cannot be resolved.
     */
    private static List<String> readTagValues(String json) {
        int valuesAt = json.indexOf("\"values\"");
        if (valuesAt < 0) {
            return List.of();
        }
        int arrayStart = json.indexOf('[', valuesAt);
        int arrayEnd = matchingBracket(json, arrayStart);
        String body = json.substring(arrayStart + 1, arrayEnd);
        List<String> values = new ArrayList<>();
        int cursor = 0;
        while (cursor < body.length()) {
            int objectStart = body.indexOf('{', cursor);
            int stringStart = body.indexOf('"', cursor);
            if (stringStart < 0 && objectStart < 0) {
                break;
            }
            if (objectStart >= 0 && (stringStart < 0 || objectStart < stringStart)) {
                int objectEnd = matchingBrace(body, objectStart);
                String object = body.substring(objectStart, objectEnd + 1);
                int idAt = object.indexOf("\"id\"");
                int idStart = object.indexOf('"', object.indexOf(':', idAt) + 1);
                int idEnd = object.indexOf('"', idStart + 1);
                String id = object.substring(idStart + 1, idEnd);
                boolean required = !object.contains("\"required\": false")
                        && !object.contains("\"required\":false");
                values.add(required ? id : "?" + id);
                cursor = objectEnd + 1;
                continue;
            }
            int stringEnd = body.indexOf('"', stringStart + 1);
            values.add(body.substring(stringStart + 1, stringEnd));
            cursor = stringEnd + 1;
        }
        return values;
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

    /** The 162 dry states of one wall block, indexed as {@code wallstates} documents. */
    private static int[] readWallStates(Path blocksReport, String block) throws IOException {
        String json = Files.readString(blocksReport, StandardCharsets.UTF_8);
        int keyStart = json.indexOf("\"" + block + "\"");
        if (keyStart < 0) {
            throw new IllegalStateException("the block report has no " + block);
        }
        int objectStart = json.indexOf('{', keyStart);
        String body = json.substring(objectStart, matching(json, objectStart, '{', '}') + 1);
        int arrayStart = body.indexOf('[', body.indexOf("\"states\""));
        String states = body.substring(arrayStart + 1, matching(body, arrayStart, '[', ']'));
        List<String> heights = List.of("none", "low", "tall");
        int[] wall = new int[3 * 3 * 3 * 3 * 2];
        java.util.Arrays.fill(wall, -1);
        int cursor = 0;
        while (true) {
            int stateStart = states.indexOf('{', cursor);
            if (stateStart < 0) {
                break;
            }
            int stateEnd = matching(states, stateStart, '{', '}');
            String state = states.substring(stateStart, stateEnd + 1);
            cursor = stateEnd + 1;
            Map<String, String> properties = readStateProperties(state);
            if (!"false".equals(properties.get("waterlogged"))) {
                continue;
            }
            int index = ((((heights.indexOf(properties.get("east")) * 3
                    + heights.indexOf(properties.get("north"))) * 3
                    + heights.indexOf(properties.get("south"))) * 3
                    + heights.indexOf(properties.get("west"))) * 2)
                    + ("true".equals(properties.get("up")) ? 1 : 0);
            wall[index] = readIntField(state, "\"id\"");
        }
        for (int state : wall) {
            if (state < 0) {
                throw new IllegalStateException(block + " is not shaped like a wall");
            }
        }
        return wall;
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
