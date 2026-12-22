/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Turns a backend's own Bedrock resource pack into a Java resource pack plus the EndlinkJava mapping
 * that points at it.
 *
 * <p>A Bedrock server draws its own blocks out of two files a Java client cannot read: a behaviour
 * pack that declares the block, its states and which geometry each state uses, and a resource pack
 * that holds that geometry and its texture. EndlinkJava already learns the <em>identity</em> of every
 * such block at run time and draws a placeholder cube for it. What it cannot learn is the shape, so
 * this converts the shape once, offline, into the only thing a Java client will take: a resource
 * pack of block models plus a table saying which Java block state each of the backend's states is to
 * be drawn as.
 *
 * <p><b>Nothing here knows any server.</b> Every identifier, geometry, texture and state comes out of
 * the packs named on the command line. The output is specific to whichever packs those are; this
 * program is not.
 *
 * <h2>Which Java block states the models are hung on</h2>
 *
 * <p>A Java client draws a block state the way its resource pack says to, so a backend's block is
 * drawn by taking a Java block state the world does not otherwise use and giving it a new model.
 * Which states may be taken is decided by two rules, and both matter:
 *
 * <ul>
 *   <li><b>The state must not occlude.</b> A Java client hides the face of a block that touches an
 *       opaque neighbour. A full cube standing in for a flowerpot would therefore delete the top
 *       face of the floor under every pot, and a plaza would be full of holes. Only blocks the game
 *       marks as not occluding may host a model, which is what {@link #DEFAULT_HOSTS} is a list
 *       of.</li>
 *   <li><b>The state must be one the edition mapping never produces.</b> Otherwise a real oak door
 *       somewhere in the world would be drawn as a barrel. The generated Bedrock-to-Java mapping is
 *       read for exactly this, and every Java state it can produce is struck off the pool. States
 *       that are left keep their vanilla appearance: the host's own blockstate file is copied from
 *       the client jar and only the taken variants are replaced.</li>
 * </ul>
 *
 * <h2>Geometry</h2>
 *
 * <p>Bedrock block geometry is bones of axis-aligned cubes in a space whose origin is the centre of
 * the block's bottom face; Java block models are axis-aligned elements in a space whose origin is
 * the block's minimum corner. So a cube crosses as {@code from = origin + (8, 0, 8)}. That the two
 * spaces agree on which way the axes point is not assumed: the packs this was written against
 * declare a collision box beside every geometry, and the two agree in x and z to the pixel, which
 * they could not if either axis were mirrored.
 *
 * <p>A permutation's {@code minecraft:transformation} carries a rotation about y and a translation.
 * The rotation goes into the Java blockstate variant, where <b>the two editions turn opposite
 * ways</b>: a Bedrock pack that answers {@code cardinal_direction == 'west'} with 90 degrees is
 * answered here with 270, which is what vanilla Java's own furnace and ladder blockstates use for
 * west. The translation is baked into the model, because a Java variant cannot carry one.
 *
 * <h2>Texture coordinates</h2>
 *
 * <p>Bedrock's box UV names no faces: it gives one corner and unwraps the cube around it, in the
 * same layout Java's own entity models use. The layout is settled by the packs themselves - the
 * humanoid geometry in them is the vanilla player rig, whose head sits at (0,0) and whose right arm
 * sits at x = -5 with its texture at (40,16), exactly as Java's player model does - so the strip
 * left to right is west, north, east, south, with the two square patches above it being up then
 * down.
 *
 * <p>Java's own convention is that a texture drawn for a face appears unmirrored when the face is
 * looked at from outside. Reading the unwrap around the box gives the opposite sense on all four
 * sides, so every side face is emitted with its u reversed, and the up and down patches with their
 * v reversed. {@link #SIDE_U_REVERSED} and {@link #UP_DOWN_V_REVERSED} are those two decisions and
 * nothing else depends on them: a face that comes out mirrored is one constant, not a rewrite.
 */
public final class GenerateJavaPackFromBedrock {

    /**
     * Whether a side face's u runs opposite to the way Java reads it. See the class note.
     */
    private static final boolean SIDE_U_REVERSED = true;

    /**
     * Whether the up and down patches' v runs opposite to the way Java reads it. See the class note.
     */
    private static final boolean UP_DOWN_V_REVERSED = true;

    /**
     * The Java blocks whose spare states a model may be hung on, in the order they are used up.
     *
     * <p>Three things decide whether a block belongs here, and every one of them is a property of
     * the game rather than of any world:
     *
     * <ul>
     *   <li><b>It must not occlude.</b> A Java client hides the face of a block that touches an
     *       opaque neighbour, so a full cube standing in for a flowerpot would delete the top face
     *       of the floor under every pot and leave a plaza full of holes.</li>
     *   <li><b>Vanilla must write it as variants rather than multipart.</b> Only the states this
     *       takes are replaced and the rest have to keep the appearance they had, which cannot be
     *       done for a file that composes several models per state.</li>
     *   <li><b>It must have no block entity and no particles of its own</b>, either of which the
     *       client would draw on top of the model whatever the pack says.</li>
     * </ul>
     *
     * <p>They are ordered by how close their collision is to a piece of furniture, because that is
     * the one thing a pack cannot change: a leaf block is a whole cube, a door or a trapdoor is a
     * panel, and a button is nothing at all.
     */
    private static final List<String> DEFAULT_HOSTS = List.of(
            "minecraft:oak_leaves",
            "minecraft:spruce_leaves",
            "minecraft:birch_leaves",
            "minecraft:jungle_leaves",
            "minecraft:acacia_leaves",
            "minecraft:dark_oak_leaves",
            "minecraft:pale_oak_leaves",
            "minecraft:mangrove_leaves",
            "minecraft:cherry_leaves",
            "minecraft:azalea_leaves",
            "minecraft:flowering_azalea_leaves",
            "minecraft:oak_door",
            "minecraft:spruce_door",
            "minecraft:birch_door",
            "minecraft:jungle_door",
            "minecraft:acacia_door",
            "minecraft:dark_oak_door",
            "minecraft:pale_oak_door",
            "minecraft:mangrove_door",
            "minecraft:cherry_door",
            "minecraft:oak_trapdoor",
            "minecraft:spruce_trapdoor",
            "minecraft:birch_trapdoor",
            "minecraft:jungle_trapdoor",
            "minecraft:acacia_trapdoor",
            "minecraft:dark_oak_trapdoor",
            "minecraft:pale_oak_trapdoor",
            "minecraft:mangrove_trapdoor",
            "minecraft:cherry_trapdoor",
            "minecraft:oak_fence_gate",
            "minecraft:spruce_fence_gate",
            "minecraft:birch_fence_gate",
            "minecraft:jungle_fence_gate",
            "minecraft:acacia_fence_gate",
            "minecraft:dark_oak_fence_gate",
            "minecraft:pale_oak_fence_gate",
            "minecraft:mangrove_fence_gate",
            "minecraft:cherry_fence_gate",
            "minecraft:bamboo_fence_gate",
            "minecraft:crimson_fence_gate",
            "minecraft:warped_fence_gate",
            "minecraft:oak_button",
            "minecraft:spruce_button",
            "minecraft:birch_button",
            "minecraft:jungle_button",
            "minecraft:acacia_button",
            "minecraft:dark_oak_button",
            "minecraft:pale_oak_button",
            "minecraft:mangrove_button",
            "minecraft:cherry_button",
            "minecraft:bamboo_button",
            "minecraft:crimson_button",
            "minecraft:warped_button",
            "minecraft:stone_button",
            "minecraft:polished_blackstone_button",
            "minecraft:tripwire",
            "minecraft:lever",
            "minecraft:scaffolding",
            "minecraft:mangrove_propagule");

    /**
     * Blocks whose <em>whole</em> state list may be taken, used only after the spare states run out.
     *
     * <p>Taking every state of a block means its own blockstate file is replaced outright, so a
     * world holding one of these would draw a piece of furniture where it stands. That is a claim
     * about a particular world rather than about the game, which is why these are last and why an
     * operator can name their own with {@code --host-all}: the ones here are the woods and metals a
     * server is least likely to have built its lobby out of, and the order is how unlikely.
     */
    private static final List<String> DEFAULT_WHOLE_HOSTS = List.of(
            "minecraft:crimson_door",
            "minecraft:warped_door",
            "minecraft:crimson_trapdoor",
            "minecraft:warped_trapdoor",
            "minecraft:copper_door",
            "minecraft:exposed_copper_door",
            "minecraft:weathered_copper_door",
            "minecraft:oxidized_copper_door",
            "minecraft:waxed_copper_door",
            "minecraft:waxed_exposed_copper_door",
            "minecraft:waxed_weathered_copper_door",
            "minecraft:waxed_oxidized_copper_door",
            "minecraft:copper_trapdoor",
            "minecraft:exposed_copper_trapdoor",
            "minecraft:weathered_copper_trapdoor",
            "minecraft:oxidized_copper_trapdoor",
            "minecraft:waxed_copper_trapdoor",
            "minecraft:waxed_exposed_copper_trapdoor",
            "minecraft:waxed_weathered_copper_trapdoor",
            "minecraft:waxed_oxidized_copper_trapdoor",
            "minecraft:bamboo_door",
            "minecraft:bamboo_trapdoor",
            "minecraft:crimson_fence",
            "minecraft:warped_fence",
            "minecraft:bamboo_fence",
            "minecraft:crimson_fence_gate",
            "minecraft:warped_fence_gate",
            "minecraft:bamboo_fence_gate",
            "minecraft:crimson_button",
            "minecraft:warped_button",
            "minecraft:bamboo_button",
            "minecraft:iron_door",
            "minecraft:iron_trapdoor");

    private GenerateJavaPackFromBedrock() {
    }

    public static void main(String[] arguments) throws Exception {
        Options options = Options.parse(arguments);
        new Runner(options).run();
    }

    // ------------------------------------------------------------------------------------------
    // Options
    // ------------------------------------------------------------------------------------------

    /** Everything the run was told, already checked. */
    record Options(
            List<Path> resourcePacks,
            List<Path> behaviourPacks,
            Path clientJar,
            Path blocksReport,
            Path reservedStates,
            String namespace,
            Map<String, String> textureAliases,
            Path packOutput,
            Path mappingOutput,
            String packDescription,
            int packFormat,
            List<String> hosts,
            List<String> wholeHosts,
            List<Path> extraGeometries,
            boolean entities,
            Map<String, String> cubeBlocks) {

        static Options parse(String[] arguments) {
            List<Path> resourcePacks = new ArrayList<>();
            List<Path> behaviourPacks = new ArrayList<>();
            Map<String, String> aliases = new LinkedHashMap<>();
            List<String> hosts = new ArrayList<>();
            List<String> wholeHosts = new ArrayList<>();
            List<Path> extraGeometries = new ArrayList<>();
            boolean entities = true;
            Map<String, String> cubeBlocks = new LinkedHashMap<>();
            Path clientJar = null;
            Path blocksReport = null;
            Path reserved = null;
            Path packOutput = null;
            Path mappingOutput = null;
            String namespace = null;
            String description = "Generated by EndlinkJava";
            int format = 88;
            for (int index = 0; index < arguments.length; index++) {
                String flag = arguments[index];
                if (!flag.startsWith("--")) {
                    throw new IllegalArgumentException("Unexpected argument " + flag);
                }
                if (index + 1 >= arguments.length) {
                    throw new IllegalArgumentException("Missing value for " + flag);
                }
                String value = arguments[++index];
                switch (flag) {
                    case "--resource-pack" -> resourcePacks.add(Path.of(value));
                    case "--behaviour-pack" -> behaviourPacks.add(Path.of(value));
                    case "--client-jar" -> clientJar = Path.of(value);
                    case "--blocks-report" -> blocksReport = Path.of(value);
                    case "--reserved-states" -> reserved = Path.of(value);
                    case "--namespace" -> namespace = value;
                    case "--pack-output" -> packOutput = Path.of(value);
                    case "--mapping-output" -> mappingOutput = Path.of(value);
                    case "--pack-description" -> description = value;
                    case "--pack-format" -> format = Integer.parseInt(value);
                    case "--host" -> hosts.add(value);
                    case "--host-all" -> wholeHosts.add(value);
                    case "--geometry" -> extraGeometries.add(Path.of(value));
                    case "--entities" -> entities = Boolean.parseBoolean(value);
                    case "--cube-block" -> {
                        int split = value.indexOf('=');
                        if (split <= 0) {
                            throw new IllegalArgumentException(
                                    "--cube-block wants bedrockTexture=namespace:block, not " + value);
                        }
                        cubeBlocks.put(value.substring(0, split), value.substring(split + 1));
                    }
                    case "--texture-alias" -> {
                        int split = value.indexOf('=');
                        if (split <= 0) {
                            throw new IllegalArgumentException(
                                    "--texture-alias wants bedrockName=namespace:path, not " + value);
                        }
                        aliases.put(value.substring(0, split), value.substring(split + 1));
                    }
                    default -> throw new IllegalArgumentException("Unknown flag " + flag);
                }
            }
            require(!resourcePacks.isEmpty(), "--resource-pack");
            require(namespace != null, "--namespace");
            require(packOutput != null, "--pack-output");
            // Blocks need all three: the report to know what a Java state is, the client jar to keep
            // the untaken states of a host looking like themselves, and the edition mapping to know
            // which states the world already uses. Without a behaviour pack there are no blocks to
            // convert and the entities alone are the whole of the job.
            if (!behaviourPacks.isEmpty()) {
                require(clientJar != null, "--client-jar");
                require(blocksReport != null, "--blocks-report");
                require(reserved != null, "--reserved-states");
            }
            return new Options(
                    List.copyOf(resourcePacks),
                    List.copyOf(behaviourPacks),
                    clientJar,
                    blocksReport,
                    reserved,
                    namespace,
                    Map.copyOf(aliases),
                    packOutput,
                    mappingOutput,
                    description,
                    format,
                    hosts.isEmpty() ? DEFAULT_HOSTS : List.copyOf(hosts),
                    wholeHosts.isEmpty() ? DEFAULT_WHOLE_HOSTS : List.copyOf(wholeHosts),
                    List.copyOf(extraGeometries),
                    entities,
                    Map.copyOf(cubeBlocks));
        }

        private static void require(boolean present, String flag) {
            if (!present) {
                throw new IllegalArgumentException("Missing required " + flag);
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // The run
    // ------------------------------------------------------------------------------------------

    /** One conversion, from reading the packs to writing the zip. */
    static final class Runner {
        private final Options options;
        private final Map<String, Object> geometries = new LinkedHashMap<>();
        private final Map<String, String> terrainTextures = new LinkedHashMap<>();
        private final Map<String, Path> packFiles = new LinkedHashMap<>();
        private final Map<String, byte[]> output = new TreeMap<>();
        private final Map<String, String> javaTextureOf = new LinkedHashMap<>();
        private final Map<String, byte[]> models = new TreeMap<>();
        private final Map<String, byte[]> entityModels = new TreeMap<>();
        private final Map<String, String> modelNameOf = new LinkedHashMap<>();
        private final List<String> mappingLines = new ArrayList<>();
        private final Set<String> hostsTakenWhole = new LinkedHashSet<>();
        private final List<String> notes = new ArrayList<>();

        Runner(Options options) {
            this.options = options;
        }

        void run() throws Exception {
            readGeometries();
            readTerrainTextures();
            if (!options.behaviourPacks().isEmpty()) {
                readBlockTextures();
                convertBlocks();
                convertItems();
            }
            convertFonts();
            convertParticles();
            carryVanillaBlockTextures();
            if (options.entities()) {
                convertEntities();
            }
            writeModels();
            writeMeta();
            writeZip();
            writeMapping();
            for (String note : notes) {
                System.out.println("  note: " + note);
            }
        }

        private void convertBlocks() throws Exception {
            Map<String, JavaBlockStates.Block> javaBlocks =
                    JavaBlockStates.read(Files.readString(options.blocksReport(), StandardCharsets.UTF_8));
            Set<Integer> reserved = readReservedStates();
            Set<String> multipart = readMultipartHosts();
            HostPool pool = HostPool.build(
                    options.hosts(), options.wholeHosts(), javaBlocks, reserved, multipart);
            List<BedrockBlock> blocks = readBehaviourBlocks();
            blocks.sort(Comparator.comparing(BedrockBlock::identifier));
            collisionState = defaultStateOf(javaBlocks, COLLISION_BLOCK);
            this.javaBlocks = javaBlocks;

            int stateCount = 0;
            for (BedrockBlock block : blocks) {
                stateCount += block.expand().size();
            }
            System.out.println("Read " + blocks.size() + " blocks declaring " + stateCount
                    + " states, " + geometries.size() + " geometries and "
                    + terrainTextures.size() + " textures.");
            Map<String, String> hostVariants = new LinkedHashMap<>();
            for (BedrockBlock block : blocks) {
                convert(block, pool, hostVariants);
            }
            writeBlockModelItems();
            System.out.println("Wrote " + blockModelItems.size()
                    + " block models, each drawn by an item display rather than hung on a spare"
                    + " Java block state.");
        }

        private Map<String, JavaBlockStates.Block> javaBlocks = Map.of();
        private final Map<String, Map<String, String>> blockTextures = new LinkedHashMap<>();

        private void readBlockTextures() throws IOException {
            for (Path pack : options.resourcePacks()) {
                Path file = pack.resolve("blocks.json");
                if (!Files.isRegularFile(file) || !(Json.parse(read(file)) instanceof Map<?, ?> entries)) {
                    continue;
                }
                for (Map.Entry<?, ?> entry : entries.entrySet()) {
                    Object textures = Json.get(entry.getValue(), "textures");
                    Map<String, String> faces = new LinkedHashMap<>();
                    if (textures instanceof String single) {
                        faces.put("*", single);
                    } else if (textures instanceof Map<?, ?> named) {
                        if (named.get("side") instanceof String side) {
                            for (String face : List.of("north", "south", "east", "west")) {
                                faces.put(face, side);
                            }
                        }
                        for (String face : Geometry.FACES) {
                            if (named.get(face) instanceof String own) {
                                faces.put(face, own);
                            }
                        }
                    }
                    if (!faces.isEmpty()) {
                        blockTextures.putIfAbsent(String.valueOf(entry.getKey()), faces);
                    }
                }
            }
        }

        private record BlockItem(String base, String model, String name) {
        }

        private final Map<String, BlockItem> blockItems = new LinkedHashMap<>();

        private void noteBlockItem(String identifier, String base, String model, Map<String, Object> components) {
            Object name = components.get("minecraft:display_name");
            if (name != null && !(name instanceof String)) {
                name = Json.get(name, "value");
            }
            blockItems.putIfAbsent(identifier,
                    new BlockItem(base, model, name instanceof String text ? text : null));
        }

        private void convertCube(BedrockBlock block, Map<String, Object> state,
                Map<String, Object> components) {
            Map<String, String> faces = facesOf(components);
            if (faces.isEmpty()) {
                faces = blockTextures.getOrDefault(block.identifier(), Map.of());
            }
            if (faces.isEmpty()) {
                note(block.identifier() + " has neither a geometry nor a texture");
                return;
            }
            String described = block.describe(state);
            if (Json.get(components.get("minecraft:destructible_by_mining"), "seconds_to_destroy")
                    instanceof Number seconds) {
                String line = "block-seconds." + block.identifier() + " = " + seconds.doubleValue();
                if (!mappingLines.contains(line)) {
                    mappingLines.add(line);
                }
            }
            Set<String> names = new LinkedHashSet<>(faces.values());
            if (names.size() == 1) {
                String texture = names.iterator().next();
                String java = options.cubeBlocks().get(texture);
                if (java == null && !terrainTextures.containsKey(texture)
                        && javaBlocks.containsKey("minecraft:" + texture)) {
                    java = "minecraft:" + texture;
                }
                if (java != null) {
                    mappingLines.add("block." + described + " = " + defaultStateOf(javaBlocks, java));
                    noteBlockItem(block.identifier(), java, null, components);
                    return;
                }
            }
            String name = "cube_" + sanitise(block.identifier().replace(':', '_'));
            if (!state.isEmpty()) {
                name = name + "_" + sanitise(described.substring(block.identifier().length()));
            }
            StringBuilder text = new StringBuilder("{\n  \"parent\": \"minecraft:block/cube\",\n  \"textures\": {");
            for (String face : Geometry.FACES) {
                String texture = faces.getOrDefault(face, faces.getOrDefault("*", faces.values().iterator().next()));
                text.append("\n    \"").append(face).append("\": ").append(Json.quote(javaTexture(texture))).append(',');
            }
            String particle = faces.getOrDefault("north", faces.values().iterator().next());
            text.append("\n    \"particle\": ").append(Json.quote(javaTexture(particle))).append("\n  },\n  \"display\": {\"fixed\": {\"scale\": [1.002, 1.002, 1.002]}}\n}\n");
            models.put(name, text.toString().getBytes(StandardCharsets.UTF_8));
            output.put("assets/" + options.namespace() + "/items/" + name + ".json", itemDefinition(
                    options.namespace() + ":block/" + name));
            mappingLines.add("block." + described + " = "
                    + (hasCollision(components) ? collisionState : NO_COLLISION_BLOCK));
            mappingLines.add("block-model." + described + " = " + options.namespace() + ":" + name);
            noteBlockItem(block.identifier(), "minecraft:paper", options.namespace() + ":" + name, components);
        }

        private static byte[] itemDefinition(String model) {
            return ("{\n  \"model\": {\n    \"type\": \"minecraft:model\",\n    \"model\": "
                    + Json.quote(model) + "\n  }\n}\n").getBytes(StandardCharsets.UTF_8);
        }

        private record Item(String identifier, String icon, List<String> tags, String slot,
                boolean handHeld, boolean foil, boolean digger, String name) {
        }

        private void convertItems() throws IOException {
            Map<String, String> icons = new LinkedHashMap<>();
            Map<String, String> words = new LinkedHashMap<>();
            Map<String, Object> attachables = new LinkedHashMap<>();
            List<Path> packs = new ArrayList<>(options.behaviourPacks());
            packs.addAll(options.resourcePacks());
            for (Path pack : options.resourcePacks()) {
                Path table = pack.resolve("textures").resolve("item_texture.json");
                if (Files.isRegularFile(table)
                        && Json.get(Json.parse(read(table)), "texture_data") instanceof Map<?, ?> entries) {
                    for (Map.Entry<?, ?> entry : entries.entrySet()) {
                        Object textures = Json.get(entry.getValue(), "textures");
                        if (textures instanceof List<?> many && !many.isEmpty()) {
                            textures = many.get(0);
                        }
                        if (textures instanceof String path) {
                            icons.putIfAbsent(String.valueOf(entry.getKey()), path);
                        }
                    }
                }
                Path lang = pack.resolve("texts").resolve("en_US.lang");
                if (Files.isRegularFile(lang)) {
                    for (String line : read(lang).split("\\R")) {
                        int split = line.indexOf('=');
                        if (split > 0) {
                            String value = line.substring(split + 1);
                            int comment = value.indexOf('\t');
                            words.putIfAbsent(line.substring(0, split).trim(),
                                    comment < 0 ? value : value.substring(0, comment));
                        }
                    }
                }
                Path directory = pack.resolve("attachables");
                if (Files.isDirectory(directory)) {
                    try (Stream<Path> files = Files.walk(directory)) {
                        for (Path file : files.filter(path -> path.toString().endsWith(".json")).sorted().toList()) {
                            Object description = Json.get(Json.get(Json.parse(read(file)),
                                    "minecraft:attachable"), "description");
                            if (Json.get(description, "identifier") instanceof String identifier) {
                                attachables.putIfAbsent(identifier, description);
                            }
                        }
                    }
                }
            }
            Map<String, Item> items = new TreeMap<>();
            for (Path pack : packs) {
                Path directory = pack.resolve("items");
                if (!Files.isDirectory(directory)) {
                    continue;
                }
                try (Stream<Path> files = Files.walk(directory)) {
                    for (Path file : files.filter(path -> path.toString().endsWith(".json")).sorted().toList()) {
                        Object item = Json.get(Json.parse(read(file)), "minecraft:item");
                        if (item != null) {
                            merge(items, readItem(item));
                        }
                    }
                }
            }
            for (String identifier : attachables.keySet()) {
                String local = identifier.substring(identifier.indexOf(':') + 1);
                if (!items.containsKey(identifier) && !identifier.startsWith("minecraft:") && icons.containsKey(local)) {
                    items.put(identifier, new Item(identifier, local, List.of(), "head", false, false, false, null));
                }
            }
            for (Item item : items.values()) {
                if (item.icon() == null) {
                    note(item.identifier() + " names no icon");
                    continue;
                }
                convertItem(item, icons, words, attachables.get(item.identifier()));
            }
            for (Map.Entry<String, BlockItem> entry : blockItems.entrySet()) {
                String identifier = entry.getKey();
                String prefix = "item." + identifier + " = ";
                if (mappingLines.stream().anyMatch(line -> line.startsWith(prefix))) {
                    continue;
                }
                BlockItem item = entry.getValue();
                mappingLines.add(prefix + item.base());
                if (item.model() != null) {
                    mappingLines.add("item-model." + identifier + " = " + item.model());
                }
                String name = item.name() == null ? words.get("tile." + identifier + ".name") : words.getOrDefault(item.name(), item.name());
                if (name != null) {
                    mappingLines.add("item-name." + identifier + " = " + name);
                }
            }
        }

        private static void merge(Map<String, Item> items, Item item) {
            Item known = items.get(item.identifier());
            if (known == null) {
                items.put(item.identifier(), item);
                return;
            }
            items.put(item.identifier(), new Item(known.identifier(),
                    known.icon() != null ? known.icon() : item.icon(),
                    known.tags().isEmpty() ? item.tags() : known.tags(),
                    known.slot() != null ? known.slot() : item.slot(),
                    known.handHeld() || item.handHeld(), known.foil() || item.foil(),
                    known.digger() || item.digger(),
                    known.name() != null ? known.name() : item.name()));
        }

        private static Item readItem(Object item) {
            String identifier = String.valueOf(Json.get(Json.get(item, "description"), "identifier"));
            Object components = Json.get(item, "components");
            Object icon = Json.get(components, "minecraft:icon");
            if (icon != null && !(icon instanceof String)) {
                Object named = Json.get(icon, "texture");
                icon = named != null ? named : Json.get(Json.get(icon, "textures"), "default");
            }
            List<String> tags = new ArrayList<>();
            if (Json.get(Json.get(components, "minecraft:tags"), "tags") instanceof List<?> entries) {
                entries.forEach(tag -> tags.add(String.valueOf(tag)));
            }
            String slot = null;
            if (Json.get(Json.get(components, "minecraft:wearable"), "slot") instanceof String wearable) {
                slot = switch (wearable) {
                    case "slot.armor.head" -> "head";
                    case "slot.armor.chest" -> "chest";
                    case "slot.armor.legs" -> "legs";
                    case "slot.armor.feet" -> "feet";
                    default -> null;
                };
            }
            Object name = Json.get(components, "minecraft:display_name");
            if (name != null && !(name instanceof String)) {
                name = Json.get(name, "value");
            }
            return new Item(identifier, icon instanceof String text ? text : null, tags, slot,
                    Boolean.TRUE.equals(Json.get(components, "minecraft:hand_equipped")),
                    Boolean.TRUE.equals(Json.get(components, "minecraft:foil")),
                    Json.get(components, "minecraft:digger") != null,
                    name instanceof String text ? text : null);
        }

        private void convertItem(Item item, Map<String, String> icons, Map<String, String> words,
                Object attachable) throws IOException {
            String local = item.identifier().substring(item.identifier().indexOf(':') + 1);
            String base = "minecraft:paper";
            if (item.tags().contains("minecraft:is_sword")) {
                base = "minecraft:netherite_sword";
            } else if (item.tags().contains("minecraft:is_pickaxe") || item.digger()) {
                base = "minecraft:netherite_pickaxe";
            }
            String geometryName = null;
            String wornTexture = null;
            if (attachable != null) {
                if (Json.get(Json.get(attachable, "geometry"), "default") instanceof String named) {
                    geometryName = named;
                }
                if (Json.get(Json.get(attachable, "textures"), "default") instanceof String named) {
                    wornTexture = named;
                }
            }
            String model = "item_" + sanitise(item.identifier().replace(':', '_'));
            boolean armour = geometryName != null && geometryName.startsWith("geometry.player.armor.");
            boolean shaped = !armour && "head".equals(item.slot()) && geometryName != null
                    && geometries.containsKey(geometryName) && wornTexture != null;
            if (armour && item.slot() != null && wornTexture != null && packFiles.containsKey(wornTexture + ".png")) {
                base = "minecraft:netherite_" + switch (item.slot()) {
                    case "head" -> "helmet";
                    case "chest" -> "chestplate";
                    case "legs" -> "leggings";
                    default -> "boots";
                };
                String layer = "legs".equals(item.slot()) ? "humanoid_leggings" : "humanoid";
                String asset = sanitise(item.identifier().replace(':', '_'));
                output.put("assets/" + options.namespace() + "/textures/entity/equipment/" + layer + "/" + asset + ".png",
                        Files.readAllBytes(packFiles.get(wornTexture + ".png")));
                output.put("assets/" + options.namespace() + "/equipment/" + asset + ".json",
                        ("{\n  \"layers\": {\n    \"" + layer + "\": [{\"texture\": \"" + options.namespace() + ":"
                                + asset + "\"}]\n  }\n}\n").getBytes(StandardCharsets.UTF_8));
                mappingLines.add("item-equipment." + item.identifier() + " = " + options.namespace() + ":" + asset
                        + " " + item.slot());
            } else if (shaped) {
                mappingLines.add("item-equipment." + item.identifier() + " = none head");
            }
            String flat = itemTexture(item.icon(), icons);
            String flatModel = "{\n  \"parent\": \"minecraft:item/" + (item.handHeld() ? "handheld" : "generated")
                    + "\",\n  \"textures\": {\"layer0\": " + Json.quote(flat) + "}\n}\n";
            output.put("assets/" + options.namespace() + "/models/item/" + model + ".json",
                    flatModel.getBytes(StandardCharsets.UTF_8));
            String flatReference = options.namespace() + ":item/" + model;
            if (shaped) {
                byte[] worn = Geometry.toJavaModel(geometries.get(geometryName), Map.of("*", wornTexture),
                        new double[3], this::javaTexture, 1, HEAD_ORIGIN, false);
                String text = new String(worn, StandardCharsets.UTF_8).stripTrailing();
                text = text.substring(0, text.length() - 1).stripTrailing()
                        + ",\n  \"display\": {\"head\": {\"scale\": [1.6, 1.6, 1.6]}}\n}\n";
                output.put("assets/" + options.namespace() + "/models/item/" + model + "_worn.json",
                        text.getBytes(StandardCharsets.UTF_8));
                output.put("assets/" + options.namespace() + "/items/" + model + ".json",
                        ("{\n  \"model\": {\n    \"type\": \"minecraft:select\",\n"
                                + "    \"property\": \"minecraft:display_context\",\n"
                                + "    \"cases\": [{\"when\": \"head\", \"model\": {\"type\": \"minecraft:model\", \"model\": \""
                                + flatReference + "_worn\"}}],\n"
                                + "    \"fallback\": {\"type\": \"minecraft:model\", \"model\": \"" + flatReference + "\"}\n  }\n}\n")
                                .getBytes(StandardCharsets.UTF_8));
            } else {
                output.put("assets/" + options.namespace() + "/items/" + model + ".json",
                        itemDefinition(flatReference));
            }
            mappingLines.add("item." + item.identifier() + " = " + base);
            mappingLines.add("item-model." + item.identifier() + " = " + options.namespace() + ":" + model);
            String name = item.name();
            if (name == null) {
                name = words.getOrDefault("item." + item.identifier(),
                        words.get("item." + item.identifier() + ".name"));
            } else if (words.containsKey(name)) {
                name = words.get(name);
            }
            if (name == null) {
                name = local.replace('_', ' ');
            }
            mappingLines.add("item-name." + item.identifier() + " = " + name);
            if (item.foil()) {
                mappingLines.add("item-glint." + item.identifier() + " = true");
            }
        }

        private String itemTexture(String icon, Map<String, String> icons) throws IOException {
            String path = icons.getOrDefault(icon, icon);
            if (path.endsWith(".png")) {
                path = path.substring(0, path.length() - 4);
            }
            String base = path.substring(path.lastIndexOf('/') + 1);
            String alias = options.textureAliases().getOrDefault(icon, options.textureAliases().get(base));
            if (alias != null) {
                return alias;
            }
            Path file = packFiles.get(path + ".png");
            if (file == null) {
                if (options.clientJar() != null) {
                    try (ZipFile jar = new ZipFile(options.clientJar().toFile())) {
                        for (String folder : List.of("item", "block")) {
                            if (jar.getEntry("assets/minecraft/textures/" + folder + "/" + base + ".png") != null) {
                                return "minecraft:" + folder + "/" + base;
                            }
                        }
                    }
                }
                note("no texture file for the icon " + icon + " (" + path + ".png)");
                return "minecraft:item/paper";
            }
            String name = sanitise(path.substring(path.indexOf('/') + 1).replace('/', '_'));
            output.put("assets/" + options.namespace() + "/textures/item/" + name + ".png",
                    Files.readAllBytes(file));
            return options.namespace() + ":item/" + name;
        }

        private void convertParticles() throws IOException {
            for (Path pack : options.resourcePacks()) {
                Path folder = pack.resolve("particles");
                if (!Files.isDirectory(folder)) {
                    continue;
                }
                List<Path> files;
                try (Stream<Path> walked = Files.walk(folder)) {
                    files = walked.filter(file -> file.toString().endsWith(".json")).sorted().toList();
                }
                for (Path file : files) {
                    Object effect = Json.get(Json.parse(read(file)), "particle_effect");
                    Object description = Json.get(effect, "description");
                    if (Json.get(description, "identifier") instanceof String identifier
                            && !identifier.startsWith("minecraft:")) {
                        convertParticle(pack, identifier, description, Json.get(effect, "components"));
                    }
                }
            }
        }

        private void convertParticle(Path pack, String identifier, Object description, Object components)
                throws IOException {
            Object steady = Json.get(components, "minecraft:emitter_rate_steady");
            double seconds = constant(Json.get(Json.get(components, "minecraft:emitter_lifetime_once"),
                    "active_time"), 1);
            double count = steady != null ? constant(Json.get(steady, "spawn_rate"), 1) * seconds
                    : constant(Json.get(Json.get(components, "minecraft:emitter_rate_instant"), "num_particles"), 1);
            double lives = constant(Json.get(Json.get(components, "minecraft:particle_lifetime_expression"),
                    "max_lifetime"), 2);
            count = Math.max(1, Math.min(200, count * Math.max(1, Math.min(2, lives / 3))));
            double[] half = {0, 0, 0};
            boolean falls = false;
            for (String shape : List.of("box", "point", "sphere", "disc", "custom")) {
                Object at = Json.get(components, "minecraft:emitter_shape_" + shape);
                if (at == null) {
                    continue;
                }
                double radius = constant(Json.get(at, "radius"), 0);
                for (int axis = 0; axis < 3; axis++) {
                    half[axis] = Json.get(at, "half_dimensions") instanceof List<?> sizes && sizes.size() == 3
                            ? constant(sizes.get(axis), 0) : radius;
                }
                falls = Json.get(at, "direction") instanceof List<?> way && way.size() == 3
                        && constant(way.get(1), 0) < 0;
            }
            falls |= Json.get(Json.get(components, "minecraft:particle_motion_dynamic"), "linear_acceleration")
                    instanceof List<?> pull && pull.size() == 3 && constant(pull.get(1), 0) < 0;
            int colour = Json.get(Json.get(description, "basic_render_parameters"), "texture") instanceof String texture
                    ? averageColour(pack.resolve(texture + ".png")) : 0xFFFFFF;
            boolean white = (colour >> 16 & 255) > 190 && (colour >> 8 & 255) > 190 && (colour & 255) > 190;
            mappingLines.add(String.format(Locale.ROOT, "particle.%s = %s %d %.2f,%.2f,%.2f 0%s", identifier,
                    white && falls ? "snowflake" : white ? "end_rod" : "dust", Math.round(count),
                    half[0] * 0.58, half[1] * 0.58, half[2] * 0.58,
                    white ? "" : String.format(" rgb=%06x", colour)));
        }

        private static double constant(Object value, double otherwise) {
            if (value instanceof Number number) {
                return number.doubleValue();
            }
            Matcher first = Pattern.compile("^\\s*(-?[0-9]+(?:\\.[0-9]+)?)").matcher(String.valueOf(value));
            return first.find() ? Double.parseDouble(first.group(1)) : otherwise;
        }

        private static int averageColour(Path file) throws IOException {
            BufferedImage image = Files.isRegularFile(file) ? ImageIO.read(file.toFile()) : null;
            if (image == null) {
                return 0xFFFFFF;
            }
            long[] sums = new long[4];
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int pixel = image.getRGB(x, y);
                    int alpha = pixel >>> 24;
                    sums[0] += (long) (pixel >> 16 & 255) * alpha;
                    sums[1] += (long) (pixel >> 8 & 255) * alpha;
                    sums[2] += (long) (pixel & 255) * alpha;
                    sums[3] += alpha;
                }
            }
            return sums[3] == 0 ? 0xFFFFFF
                    : (int) (sums[0] / sums[3] << 16 | sums[1] / sums[3] << 8 | sums[2] / sums[3]);
        }

        private void carryVanillaBlockTextures() throws IOException {
            int carried = 0;
            for (Map.Entry<String, Path> entry : packFiles.entrySet()) {
                String path = entry.getKey();
                if (!path.startsWith("textures/blocks/") || !path.endsWith(".png")
                        || path.indexOf('/', "textures/blocks/".length()) >= 0) {
                    continue;
                }
                String vanilla = vanillaBlockTexture(path.substring(0, path.length() - 4));
                if (vanilla == null) {
                    continue;
                }
                String name = vanilla.substring("minecraft:block/".length());
                output.put("assets/minecraft/textures/block/" + name + ".png",
                        Files.readAllBytes(entry.getValue()));
                carried++;
            }
            if (carried > 0) {
                System.out.println("Carried " + carried + " overridden vanilla block textures.");
            }
        }

        private void convertFonts() throws IOException {
            List<String> providers = new ArrayList<>();
            for (Map.Entry<String, Path> entry : packFiles.entrySet()) {
                String path = entry.getKey();
                if (!path.matches("font/glyph_[0-9A-Fa-f]{2}\\.png")) {
                    continue;
                }
                int page = Integer.parseInt(path.substring("font/glyph_".length(), path.length() - 4), 16);
                if (page == 0) {
                    continue;
                }
                String name = sanitise(path.substring("font/".length()));
                Glyphs glyphs = trimmedGlyphs(entry.getValue());
                if (glyphs == null) {
                    note(path + " holds nothing to draw");
                    continue;
                }
                output.put("assets/" + options.namespace() + "/textures/font/" + name, glyphs.page());
                List<String> rows = new ArrayList<>();
                for (int row = 0; row < 16; row++) {
                    StringBuilder chars = new StringBuilder("\"");
                    for (int column = 0; column < 16; column++) {
                        chars.append(String.format("\\u%04x", page << 8 | row << 4 | column));
                    }
                    rows.add(chars.append('"').toString());
                }
                providers.add("{\"type\": \"bitmap\", \"file\": \"" + options.namespace() + ":font/" + name
                        + "\", \"height\": " + glyphs.height() + ", \"ascent\": " + Math.min(8, glyphs.height()) + ", \"chars\": [" + String.join(", ", rows) + "]}");
            }
            if (!providers.isEmpty()) {
                output.put("assets/minecraft/font/default.json",
                        ("{\n  \"providers\": [\n    " + String.join(",\n    ", providers) + "\n  ]\n}\n")
                                .getBytes(StandardCharsets.UTF_8));
            }
        }

        private record Glyphs(byte[] page, int height) {
        }

        private static Glyphs trimmedGlyphs(Path file) throws IOException {
            BufferedImage page = ImageIO.read(file.toFile());
            if (page == null) {
                return null;
            }
            int width = page.getWidth() / 16;
            int height = page.getHeight() / 16;
            int left = width;
            int top = height;
            int right = -1;
            int bottom = -1;
            for (int y = 0; y < height * 16; y++) {
                for (int x = 0; x < width * 16; x++) {
                    if ((page.getRGB(x, y) >>> 24) != 0) {
                        left = Math.min(left, x % width);
                        right = Math.max(right, x % width);
                        top = Math.min(top, y % height);
                        bottom = Math.max(bottom, y % height);
                    }
                }
            }
            if (right < 0) {
                return null;
            }
            int cut = right - left + 1;
            int tall = bottom - top + 1;
            BufferedImage trimmed = new BufferedImage(cut * 16, tall * 16, BufferedImage.TYPE_INT_ARGB);
            for (int row = 0; row < 16; row++) {
                for (int column = 0; column < 16; column++) {
                    for (int y = 0; y < tall; y++) {
                        for (int x = 0; x < cut; x++) {
                            trimmed.setRGB(column * cut + x, row * tall + y,
                                    page.getRGB(column * width + left + x, row * height + top + y));
                        }
                    }
                }
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(trimmed, "png", bytes);
            return new Glyphs(bytes.toByteArray(), tall);
        }

        // -- inputs ---------------------------------------------------------------------------

        private void readGeometries() throws IOException {
            // Named on the command line rather than found in a pack: a client entity may use one of
            // the game's own rigs, which no pack carries a copy of. First declaration wins, so one
            // named here is only reached when the packs themselves have nothing by that name.
            for (Path file : options.extraGeometries()) {
                Object parsed = Json.parse(read(file));
                if (Json.get(parsed, "minecraft:geometry") instanceof List<?> entries) {
                    for (Object entry : entries) {
                        Object identifier = Json.get(Json.get(entry, "description"), "identifier");
                        if (identifier instanceof String name) {
                            geometries.putIfAbsent(name, entry);
                        }
                    }
                }
            }
            for (Path pack : options.resourcePacks()) {
                try (Stream<Path> files = Files.walk(pack)) {
                    for (Path file : files.filter(Files::isRegularFile).toList()) {
                        packFiles.putIfAbsent(
                                pack.relativize(file).toString().replace('\\', '/'), file);
                    }
                }
                Path models = pack.resolve("models");
                if (!Files.isDirectory(models)) {
                    continue;
                }
                try (Stream<Path> files = Files.walk(models)) {
                    for (Path file : files.filter(Files::isRegularFile)
                            .filter(path -> path.toString().endsWith(".json")).toList()) {
                        Object parsed = Json.parse(read(file));
                        legacyGeometries(parsed);
                        Object list = Json.get(parsed, "minecraft:geometry");
                        if (!(list instanceof List<?> entries)) {
                            continue;
                        }
                        for (Object entry : entries) {
                            Object identifier = Json.get(Json.get(entry, "description"), "identifier");
                            if (identifier instanceof String name) {
                                geometries.putIfAbsent(name, entry);
                            }
                        }
                    }
                }
            }
        }

        private void legacyGeometries(Object parsed) {
            if (!(parsed instanceof Map<?, ?> entries)) {
                return;
            }
            for (Map.Entry<?, ?> entry : entries.entrySet()) {
                String key = String.valueOf(entry.getKey());
                if (!key.startsWith("geometry.") || !(entry.getValue() instanceof Map<?, ?> body)) {
                    continue;
                }
                int parent = key.indexOf(':');
                String name = parent < 0 ? key : key.substring(0, parent);
                Map<String, Object> description = new LinkedHashMap<>();
                description.put("identifier", name);
                if (body.get("texturewidth") != null) {
                    description.put("texture_width", body.get("texturewidth"));
                }
                if (body.get("textureheight") != null) {
                    description.put("texture_height", body.get("textureheight"));
                }
                Map<String, Object> geometry = new LinkedHashMap<>();
                geometry.put("description", description);
                if (body.get("bones") != null) {
                    geometry.put("bones", body.get("bones"));
                }
                geometries.putIfAbsent(name, geometry);
            }
        }

        private void readTerrainTextures() throws IOException {
            for (Path pack : options.resourcePacks()) {
                Path file = pack.resolve("textures").resolve("terrain_texture.json");
                if (!Files.isRegularFile(file)) {
                    continue;
                }
                Object data = Json.get(Json.parse(read(file)), "texture_data");
                if (!(data instanceof Map<?, ?> entries)) {
                    continue;
                }
                for (Map.Entry<?, ?> entry : entries.entrySet()) {
                    Object textures = Json.get(entry.getValue(), "textures");
                    String path = textures instanceof String single
                            ? single
                            : textures instanceof List<?> many && !many.isEmpty()
                                    ? String.valueOf(first(many.get(0)))
                                    : null;
                    if (path != null) {
                        terrainTextures.putIfAbsent(String.valueOf(entry.getKey()), path);
                    }
                }
            }
        }

        private static Object first(Object value) {
            Object path = Json.get(value, "path");
            return path != null ? path : value;
        }

        private Set<Integer> readReservedStates() throws IOException {
            Set<Integer> reserved = new HashSet<>();
            for (String line : Files.readAllLines(options.reservedStates(), StandardCharsets.UTF_8)) {
                if (!line.startsWith("b ")) {
                    continue;
                }
                String[] parts = line.split(" ");
                if (parts.length >= 3) {
                    int java = Integer.parseInt(parts[2]);
                    if (java >= 0) {
                        reserved.add(java);
                    }
                }
            }
            return reserved;
        }

        /** Which blocks vanilla writes as multipart, which is what a spare state cannot be taken from. */
        private Set<String> readMultipartHosts() throws IOException {
            Set<String> multipart = new HashSet<>();
            try (ZipFile jar = new ZipFile(options.clientJar().toFile())) {
                for (String host : options.hosts()) {
                    String name = host.substring(host.indexOf(':') + 1);
                    ZipEntry entry = jar.getEntry("assets/minecraft/blockstates/" + name + ".json");
                    if (entry == null) {
                        continue;
                    }
                    try (InputStream stream = jar.getInputStream(entry)) {
                        if (Json.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
                                instanceof Map<?, ?> parsed && parsed.containsKey("multipart")) {
                            multipart.add(host);
                        }
                    }
                }
            }
            return multipart;
        }

        private List<BedrockBlock> readBehaviourBlocks() throws IOException {
            List<BedrockBlock> blocks = new ArrayList<>();
            for (Path pack : options.behaviourPacks()) {
                Path directory = pack.resolve("blocks");
                if (!Files.isDirectory(directory)) {
                    continue;
                }
                try (Stream<Path> files = Files.list(directory)) {
                    for (Path file : files.filter(Files::isRegularFile)
                            .filter(path -> path.toString().endsWith(".json")).sorted().toList()) {
                        Object block = Json.get(Json.parse(read(file)), "minecraft:block");
                        if (block != null) {
                            blocks.add(BedrockBlock.of(block));
                        }
                    }
                }
            }
            return blocks;
        }

        private static String read(Path file) throws IOException {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            return text.isEmpty() || text.charAt(0) != '﻿' ? text : text.substring(1);
        }

        // -- conversion -----------------------------------------------------------------------

        /**
         * One of the backend's blocks, as a model on a display and a shape to walk into.
         *
         * <p><b>The model is not hung on a spare vanilla block state.</b> That is what this used to
         * do, and it was wrong three ways at once. Almost every state with a model to spare belongs
         * to a door, a trapdoor, a fence gate, a button or a lever, and a Java client <em>predicts a
         * right-click on those locally</em> - so a decoration answered the crosshair, played a
         * trapdoor's noise, and flashed to whatever other decoration had been given the opened
         * state before the proxy could say otherwise. The states that are not interactive come to
         * 1,633 across the whole game and a furnished hub wants more. And taking a block whole
         * ignores the reserved set on purpose, so a real bamboo trapdoor in the world was drawn as
         * a flowerpot.
         *
         * <p>So the appearance is an item display carrying the model, and the block underneath
         * exists only to be walked into. Nothing about a display can be clicked, toggled or
         * predicted; there is no state budget, because a model is an item rather than a state; and
         * no vanilla state is taken, so nothing real is drawn as anything else.
         *
         * <p>The collision is {@code minecraft:barrier} for a block that has any, and air for one
         * that has none - which is 57 of this hub's 202. A barrier is invisible, is not interactive,
         * does not occlude, and is the one Java block that is solid and draws nothing. It is also
         * safe to share with the world: a real Bedrock barrier crosses to a Java barrier anyway, so
         * a decoration standing on one is indistinguishable from what was already there.
         */
        private void convert(BedrockBlock block, HostPool pool, Map<String, String> hostVariants) {
            for (Map<String, Object> state : block.expand()) {
                Map<String, Object> components = block.componentsFor(state);
                String geometry = geometryOf(components);
                if (geometry == null) {
                    convertCube(block, state, components);
                    continue;
                }
                if (!geometries.containsKey(geometry)) {
                    note(block.identifier() + " names the geometry " + geometry
                            + ", which no resource pack holds");
                    continue;
                }
                double[] rotation = doubles(Json.get(
                        Json.get(components, "minecraft:transformation"), "rotation"), 3);
                double[] translation = doubles(Json.get(
                        Json.get(components, "minecraft:transformation"), "translation"), 3);
                Map<String, String> faceTextures = facesOf(components);
                String modelName = modelFor(geometry, faceTextures, translation);
                blockModelItems.add(modelName);
                // Bedrock turns one way about y and Java the other, which is settled by vanilla
                // Java's own furnace and ladder blockstates against this pack's cardinal answers.
                // It goes on the display rather than into the model: Java lets an element turn about
                // one axis by one of five angles, and ninety degrees is not among them.
                int yaw = Math.floorMod(-(int) Math.round(rotation[1]), 360);
                String described = block.describe(state);
                mappingLines.add("block." + described + " = "
                        + (hasCollision(components) ? collisionState : NO_COLLISION_BLOCK));
                mappingLines.add("block-model." + described + " = "
                        + options.namespace() + ":" + modelName);
                if (yaw != 0) {
                    mappingLines.add("block-yaw." + described + " = " + yaw);
                }
            }
        }

        /**
         * Whether a player can walk into this block, which decides whether it gets one at all.
         *
         * <p>Bedrock says so three ways: nothing at all, which is a whole cube; {@code false}, which
         * is none; and a box, which is some. Only the middle one is drawn as air here - a box that
         * is not a whole cube is still answered with a whole one, which is the part of this that is
         * approximate and the part a shape table would improve.
         */
        private static boolean hasCollision(Map<String, Object> components) {
            Object box = components.get("minecraft:collision_box");
            if (box == null) {
                return true;
            }
            if (box instanceof Boolean enabled) {
                return enabled;
            }
            double[] size = doubles(Json.get(box, "size"), 3);
            return size[0] > 0 && size[1] > 0 && size[2] > 0;
        }

        /** Invisible, solid, uninteractive, and the same thing a real Bedrock barrier crosses to. */
        private static final String COLLISION_BLOCK = "minecraft:barrier";
        /** A decoration a player walks through is no block at all. */
        private static final String NO_COLLISION_BLOCK = "minecraft:air";

        /**
         * The barrier as the mapping writes it: its default state id out of the block report.
         *
         * <p><b>Not its name.</b> The proxy's own catalog carries the default states of a handful
         * of blocks by name and the barrier is not among them, so a line reading
         * {@code minecraft:barrier} resolves to nothing there and falls back to the solid-stone
         * placeholder - which is what the first join of the display design found: every
         * decoration with a collision box stood inside a stone cube that hid it. A state id is what
         * the proxy accepts for any Java state, checked against how many states there are.
         */
        private String collisionState = COLLISION_BLOCK;

        private static String defaultStateOf(Map<String, JavaBlockStates.Block> javaBlocks,
                String name) {
            JavaBlockStates.Block block = javaBlocks.get(name);
            if (block == null || block.defaultId() < 0) {
                throw new IllegalArgumentException("The block report has no default state for "
                        + name);
            }
            return String.valueOf(block.defaultId());
        }

        /**
         * An item for every block model, because an item display carries an item and nothing else.
         *
         * <p>The item under it is never seen: {@code minecraft:item_model} replaces the model
         * outright. It has to be something, because an empty stack draws nothing at all.
         */
        private void writeBlockModelItems() {
            for (String name : blockModelItems) {
                output.put("assets/" + options.namespace() + "/items/" + name + ".json",
                        ("{\n  \"model\": {\n    \"type\": \"minecraft:model\",\n"
                                + "    \"model\": \"" + options.namespace() + ":block/" + name
                                + "\"\n  }\n}\n").getBytes(StandardCharsets.UTF_8));
            }
        }

        /** Every block model written, which is what needs an item apiece. */
        private final Set<String> blockModelItems = new LinkedHashSet<>();

        private String variant(String modelName, int yaw) {
            StringBuilder text = new StringBuilder("{\"model\": \"")
                    .append(options.namespace()).append(":block/").append(modelName).append('"');
            if (yaw != 0) {
                text.append(", \"y\": ").append(yaw);
            }
            return text.append('}').toString();
        }

        private static String geometryOf(Map<String, Object> components) {
            Object geometry = components.get("minecraft:geometry");
            if (geometry instanceof String name) {
                return name;
            }
            Object identifier = Json.get(geometry, "identifier");
            return identifier instanceof String name ? name : null;
        }

        /** Which Bedrock texture name draws each face, by the material instance that names it. */
        private static Map<String, String> facesOf(Map<String, Object> components) {
            Map<String, String> faces = new LinkedHashMap<>();
            Object instances = components.get("minecraft:material_instances");
            if (!(instances instanceof Map<?, ?> entries)) {
                return faces;
            }
            for (Map.Entry<?, ?> entry : entries.entrySet()) {
                Object texture = Json.get(entry.getValue(), "texture");
                if (texture instanceof String name) {
                    faces.put(String.valueOf(entry.getKey()), name);
                }
            }
            return faces;
        }

        private static double[] doubles(Object value, int length) {
            double[] result = new double[length];
            if (value instanceof List<?> entries) {
                for (int index = 0; index < Math.min(length, entries.size()); index++) {
                    result[index] = ((Number) entries.get(index)).doubleValue();
                }
            }
            return result;
        }

        /** One model per shape, texture set and offset, however many states share it. */
        private String modelFor(String geometry, Map<String, String> faces, double[] translation) {
            String key = geometry + "|" + faces + "|" + Arrays.toString(translation);
            String existing = modelNameOf.get(key);
            if (existing != null) {
                return existing;
            }
            String base = geometry.startsWith("geometry.")
                    ? geometry.substring("geometry.".length())
                    : geometry;
            String name = sanitise(base);
            String candidate = name;
            for (int suffix = 2; models.containsKey(candidate); suffix++) {
                candidate = name + "_" + suffix;
            }
            byte[] model = Geometry.toJavaModel(
                    geometries.get(geometry), faces, translation, this::javaTexture);
            models.put(candidate, model);
            modelNameOf.put(key, candidate);
            return candidate;
        }

        /**
         * The Java texture reference for one of the pack's Bedrock texture names, copying the file.
         *
         * <p><b>Every texture lands under {@code textures/block/}, whatever it is for.</b> A Java
         * client does not load a model's texture by path: it looks the name up in the block atlas,
         * and the block atlas is built from one directory - {@code textures/block/}, across every
         * namespace - plus a handful of named singles. A texture written anywhere else is not in the
         * atlas and the model drawn with it comes out in the black and magenta of a missing one,
         * which is what the first entities converted here did.
         *
         * <p>The name is the whole of the Bedrock path with its separators flattened, so two files
         * called {@code store.png} in different folders stay two textures, and so a texture used by
         * both a block and an entity - a banner's, here - is written once and shared.
         */
        private String javaTexture(String bedrockName) {
            String alias = options.textureAliases().get(bedrockName);
            if (alias != null) {
                return alias;
            }
            String cached = javaTextureOf.get(bedrockName);
            if (cached != null) {
                return cached;
            }
            String path = terrainTextures.getOrDefault(bedrockName, bedrockName);
            String source = path.startsWith("textures/") ? path : "textures/" + path;
            Path file = packFiles.get(source + ".png");
            if (file == null) {
                String vanilla = vanillaBlockTexture(source);
                if (vanilla != null) {
                    javaTextureOf.put(bedrockName, vanilla);
                    return vanilla;
                }
                note("no texture file for " + bedrockName + " (" + source + ".png)");
                javaTextureOf.put(bedrockName, "minecraft:block/stone");
                return "minecraft:block/stone";
            }
            String name = sanitise(source.substring("textures/".length()).replace('/', '_'));
            String reference = options.namespace() + ":block/" + name;
            javaTextureOf.put(bedrockName, reference);
            try {
                output.put("assets/" + options.namespace() + "/textures/block/" + name + ".png",
                        Files.readAllBytes(file));
            } catch (IOException exception) {
                throw new IllegalStateException("Could not read " + file, exception);
            }
            return reference;
        }

        private Set<String> vanillaBlockTextures;

        private static final Map<String, String> VANILLA_TEXTURE_RENAMES = Map.ofEntries(
                Map.entry("farmland_wet", "farmland_moist"),
                Map.entry("farmland_dry", "farmland"),
                Map.entry("grass_top", "grass_block_top"),
                Map.entry("grass_side_carried", "grass_block_side"),
                Map.entry("mushroom_red", "red_mushroom"),
                Map.entry("mushroom_brown", "brown_mushroom"),
                Map.entry("reeds", "sugar_cane"),
                Map.entry("carrots_stage_0", "carrots_stage0"),
                Map.entry("potatoes_stage_0", "potatoes_stage0"));

        private String vanillaBlockTexture(String source) {
            String prefix = "textures/blocks/";
            if (!source.startsWith(prefix) || options.clientJar() == null) {
                return null;
            }
            if (vanillaBlockTextures == null) {
                vanillaBlockTextures = new HashSet<>();
                String folder = "assets/minecraft/textures/block/";
                try (ZipFile jar = new ZipFile(options.clientJar().toFile())) {
                    jar.stream().map(java.util.zip.ZipEntry::getName)
                            .filter(entry -> entry.startsWith(folder) && entry.endsWith(".png"))
                            .forEach(entry -> vanillaBlockTextures.add(
                                    entry.substring(folder.length(), entry.length() - 4)));
                } catch (IOException exception) {
                    throw new IllegalStateException("Could not read " + options.clientJar(), exception);
                }
            }
            String name = source.substring(prefix.length());
            List<String> candidates = new ArrayList<>();
            candidates.add(name);
            String renamed = VANILLA_TEXTURE_RENAMES.get(name);
            if (renamed != null) {
                candidates.add(renamed);
            }
            candidates.add(name.replace("_stage_", "_stage"));
            for (String candidate : candidates) {
                if (vanillaBlockTextures.contains(candidate)) {
                    return "minecraft:block/" + candidate;
                }
            }
            return null;
        }

        private static String sanitise(String name) {
            StringBuilder text = new StringBuilder(name.length());
            for (char character : name.toLowerCase(Locale.ROOT).toCharArray()) {
                text.append(Character.isLetterOrDigit(character) || character == '_'
                        || character == '.' || character == '-' ? character : '_');
            }
            return text.toString();
        }

        private void note(String detail) {
            if (!notes.contains(detail)) {
                notes.add(detail);
            }
        }


        // -- entities ---------------------------------------------------------------------------

        /**
         * Turns every one of the backend's client entities into a Java item model.
         *
         * <p>Java has no way to add an entity and a resource pack cannot add one either. What a pack
         * <em>can</em> do is give an item any model, and Java's item display is an entity whose
         * whole appearance is one item - so a backend's statue, prop or shopkeeper crosses as a
         * model in the pack plus a mapping line naming it.
         *
         * <p><b>An entity whose render controller hides parts is refused rather than guessed at.</b>
         * Those geometries are kitbashes: one rig holding every variant the server has, with a
         * controller picking which bones show from a property the entity carries at run time.
         * Converting one wholesale would draw a villager holding a hoe, a pitchfork, a hammer, a
         * sword and an axe at once, which is worse than the stand-in it already gets.
         */
        private void convertEntities() throws IOException {
            Map<String, Object> controllers = readRenderControllers();
            List<Path> files = new ArrayList<>();
            for (Path pack : options.resourcePacks()) {
                Path directory = pack.resolve("entity");
                if (!Files.isDirectory(directory)) {
                    continue;
                }
                try (Stream<Path> listing = Files.list(directory)) {
                    files.addAll(listing.filter(Files::isRegularFile)
                            .filter(path -> path.toString().endsWith(".json")).sorted().toList());
                }
            }
            Map<String, Map<String, Object>> behaviourEntities = readBehaviourEntities();
            int drawn = 0;
            int withParts = 0;
            int texts = 0;
            int bodiless = 0;
            int refused = 0;
            for (Path file : files) {
                Object description =
                        Json.get(Json.get(Json.parse(read(file)), "minecraft:client_entity"),
                                "description");
                Object identifier = Json.get(description, "identifier");
                if (!(identifier instanceof String name)) {
                    continue;
                }
                TextPlan text = textPlanOf(description, controllers, behaviourProperties.get(name));
                if (text != null) {
                    writeTextEntity(name, text);
                    texts++;
                    continue;
                }
                PartPlan parts = partPlanOf(description, controllers, behaviourProperties.get(name));
                if (parts == null) {
                    note(name + " has a render controller that chooses its shape by an expression"
                            + " this cannot follow, so it is left to the stand-in");
                    refused++;
                    continue;
                }
                String geometry = firstValue(Json.get(description, "geometry"));
                Object shape = geometry == null ? null : geometries.get(geometry);
                if (shape == null) {
                    note(name + " names the geometry " + geometry + ", which no pack holds"
                            + " (--geometry adds one)");
                    refused++;
                    continue;
                }
                if (!hasCubes(shape)) {
                    // A geometry with no cubes is the pack saying this draws nothing but the name
                    // tag over it, so nothing but the name is the faithful answer - not the body an
                    // entity with no mapping line is stood in for. One its pack lets a player tap
                    // keeps a box to tap.
                    bodilessEntity(name, behaviourEntities.get(name));
                    bodiless++;
                    continue;
                }
                String texture = firstValue(Json.get(description, "textures"));
                if (parts.isEmpty() && !animates(description)) {
                    entityModelFor(name, shape, texture);
                } else {
                    writeRig(name, description, geometry, shape, texture, parts,
                            behaviourProperties.get(name));
                    withParts++;
                }
                drawn++;
            }
            System.out.println("Read " + files.size() + " entities: " + drawn
                    + " drawn as a model of their own (" + withParts + " of them as parts a"
                    + " property chooses between), " + texts + " as text, " + bodiless
                    + " with no body at all, " + refused + " refused.");
        }

        // -- rigs whose parts a property chooses ------------------------------------------------

        /** What decides whether one bone of a rig is drawn: always, never, or one property value. */
        record Rule(String property, int value, boolean shown) {
            static final Rule SHOWN = new Rule(null, 0, true);
            static final Rule HIDDEN = new Rule(null, 0, false);

            boolean conditional() {
                return property != null;
            }
        }

        /**
         * Which of a rig's bones are drawn for which property values.
         *
         * <p>Empty for a rig that draws every bone, which is every entity this converted before.
         */
        record PartPlan(Map<String, Rule> rules, Rule otherwise) {
            static final PartPlan NONE = new PartPlan(Map.of(), Rule.SHOWN);

            boolean isEmpty() {
                return rules.values().stream().noneMatch(Rule::conditional) && otherwise.shown();
            }

            Rule ruleFor(String bone) {
                return rules.getOrDefault(bone.toLowerCase(Locale.ROOT), otherwise);
            }
        }

        private static final Pattern PROPERTY_EQUALS = Pattern.compile(
                "\\s*q(?:uery)?\\.property\\(\\s*'([^']+)'\\s*\\)\\s*==\\s*(-?\\d+)\\s*");

        private static final Pattern PROPERTY_EQUALS_NAME = Pattern.compile(
                "\\s*q(?:uery)?\\.property\\(\\s*'([^']+)'\\s*\\)\\s*==\\s*'([^']*)'\\s*");

        /**
         * One part_visibility value, or null for an expression this cannot follow.
         *
         * <p>An enum property is compared by name - {@code == 'stacked'} - and travels on the wire
         * as its position in the declaration's {@code values}, so the name is turned into that
         * position here, out of the behaviour pack's own declaration.
         */
        private static Rule ruleOf(Object value, Map<String, Object> properties) {
            if (value instanceof String expression) {
                Matcher named = PROPERTY_EQUALS_NAME.matcher(expression);
                if (named.matches()) {
                    Object declared = properties == null ? null : properties.get(named.group(1));
                    if (!(Json.get(declared, "values") instanceof List<?> values)) {
                        return null;
                    }
                    int index = values.indexOf(named.group(2));
                    return index < 0 ? null : new Rule(named.group(1), index, true);
                }
            }
            return ruleOf(value);
        }

        /** One part_visibility value, or null for an expression this cannot follow. */
        private static Rule ruleOf(Object value) {
            if (value instanceof Boolean shown) {
                return shown ? Rule.SHOWN : Rule.HIDDEN;
            }
            if (!(value instanceof String expression)) {
                return null;
            }
            String trimmed = expression.trim();
            if (trimmed.equals("true") || trimmed.equals("1") || trimmed.equals("1.0")) {
                return Rule.SHOWN;
            }
            if (trimmed.equals("false") || trimmed.equals("0") || trimmed.equals("0.0")) {
                return Rule.HIDDEN;
            }
            Matcher matcher = PROPERTY_EQUALS.matcher(trimmed);
            return matcher.matches()
                    ? new Rule(matcher.group(1), Integer.parseInt(matcher.group(2)), true)
                    : null;
        }

        private static String controllerName(Object entry) {
            return entry instanceof String plain
                    ? plain
                    : entry instanceof Map<?, ?> map && !map.isEmpty()
                            ? String.valueOf(map.keySet().iterator().next())
                            : null;
        }

        /**
         * How an entity's render controllers decide which bones to draw, or null for a way this
         * cannot follow.
         *
         * <p>A kitbash rig - one geometry carrying every tool, hat and animal a server has - names
         * each variant's bones in {@code part_visibility} against a property it sets at run time:
         * {@code q.property('luibara2:held') == 3}. That is followable: it becomes a body of every
         * bone no condition hides, and one part per property value holding the bones that value
         * adds, and the proxy draws the parts whose values the entity actually carries. Anything
         * else - a geometry picked by an expression, arithmetic, two controllers each hiding bones -
         * is refused rather than guessed at.
         */
        private static PartPlan partPlanOf(Object description, Map<String, Object> controllers,
                Map<String, Object> properties) {
            if (!(Json.get(description, "render_controllers") instanceof List<?> named)) {
                return PartPlan.NONE;
            }
            PartPlan plan = null;
            for (Object entry : named) {
                String name = controllerName(entry);
                Object controller = name == null ? null : controllers.get(name);
                if (controller == null) {
                    continue;
                }
                if (Json.get(controller, "geometry") instanceof String chosen
                        && !chosen.equals("Geometry.default")) {
                    return null;
                }
                if (!(Json.get(controller, "part_visibility") instanceof List<?> visibility)
                        || visibility.isEmpty()) {
                    continue;
                }
                if (plan != null) {
                    return null;
                }
                Map<String, Rule> rules = new LinkedHashMap<>();
                Rule otherwise = Rule.SHOWN;
                for (Object rule : visibility) {
                    if (!(rule instanceof Map<?, ?> one) || one.size() != 1) {
                        return null;
                    }
                    Map.Entry<?, ?> only = one.entrySet().iterator().next();
                    Rule parsed = ruleOf(only.getValue(), properties);
                    if (parsed == null) {
                        return null;
                    }
                    String bone = String.valueOf(only.getKey()).toLowerCase(Locale.ROOT);
                    if (bone.equals("*")) {
                        // A wildcard sets every bone, including any named before it.
                        otherwise = parsed;
                        rules.clear();
                    } else {
                        rules.put(bone, parsed);
                    }
                }
                plan = new PartPlan(Map.copyOf(rules), otherwise);
            }
            return plan == null ? PartPlan.NONE : plan;
        }

        /**
         * The rig's bones, sorted into the body ({@code ""}) and what each property value adds.
         *
         * <p>A hidden bone hides its children, so a bone belongs to the nearest condition above it
         * or on it, and one under a bone that is never drawn is not drawn either.
         */
        private static Map<String, List<Object>> partsOf(Object geometry, PartPlan plan) {
            Map<String, List<Object>> groups = new LinkedHashMap<>();
            if (!(Json.get(geometry, "bones") instanceof List<?> bones)) {
                return groups;
            }
            Map<String, Object> byName = new LinkedHashMap<>();
            for (Object bone : bones) {
                byName.putIfAbsent(String.valueOf(Json.get(bone, "name")).toLowerCase(Locale.ROOT), bone);
            }
            for (Object bone : bones) {
                boolean drawn = true;
                String chosen = null;
                Object at = bone;
                for (int depth = 0; at != null && depth < 64; depth++) {
                    Rule rule = plan.ruleFor(String.valueOf(Json.get(at, "name")));
                    if (!rule.conditional() && !rule.shown()) {
                        drawn = false;
                        break;
                    }
                    if (rule.conditional() && chosen == null) {
                        chosen = rule.property() + "=" + rule.value();
                    }
                    Object parent = Json.get(at, "parent");
                    at = parent == null ? null
                            : byName.get(String.valueOf(parent).toLowerCase(Locale.ROOT));
                }
                if (drawn) {
                    groups.computeIfAbsent(chosen == null ? "" : chosen, key -> new ArrayList<>())
                            .add(bone);
                }
            }
            return groups;
        }

        /** The same geometry holding only these bones. */
        private static Object withBones(Object geometry, List<Object> bones) {
            Map<String, Object> copy = new LinkedHashMap<>();
            if (geometry instanceof Map<?, ?> map) {
                map.forEach((key, value) -> copy.put(String.valueOf(key), value));
            }
            copy.put("bones", bones);
            return copy;
        }

        /**
         * A rig as a body and the parts its properties choose between.
         *
         * <p>Every part is drawn at the body's own scale about the body's own origin, so the proxy
         * can stand one display per part on the same spot and the rig reassembles.
         */
        private void entityPartsFor(String identifier, Object geometry, String texture, PartPlan plan) {
            double[] bounds = Geometry.bounds(geometry);
            int factor = factorFor(bounds);
            String name = sanitise(identifier.replace(':', '_'));
            Map<String, List<Object>> groups = partsOf(geometry, plan);
            writeEntityModel(name, withBones(geometry, groups.getOrDefault("", List.of())),
                    texture, factor);
            mappingLines.add("entity." + identifier + " = display");
            mappingLines.add("entity-model." + identifier + " = " + options.namespace() + ":" + name);
            if (factor != 1) {
                mappingLines.add("entity-scale." + identifier + " = " + factor);
            }
            int parts = 0;
            for (Map.Entry<String, List<Object>> group : groups.entrySet()) {
                Object shape = withBones(geometry, group.getValue());
                if (group.getKey().isEmpty() || !hasCubes(shape)) {
                    continue;
                }
                int split = group.getKey().lastIndexOf('=');
                String property = group.getKey().substring(0, split);
                String value = group.getKey().substring(split + 1);
                String part = name + "__" + sanitise(property.replace(':', '_')) + "_"
                        + value.replace('-', 'm');
                writeEntityModel(part, shape, texture, factor);
                mappingLines.add("entity-part." + identifier + "[" + property + "=" + value + "] = "
                        + options.namespace() + ":" + part);
                parts++;
            }
            writeHitbox(identifier, bounds);
            note(identifier + " is drawn as a body and " + parts
                    + " parts its properties choose between");
        }

        // -- how a rig's own animation places it -------------------------------------------------

        /** Whether a client entity runs any animation at all. */
        private static boolean animates(Object description) {
            return Json.get(Json.get(description, "scripts"), "animate") instanceof List<?> animate
                    && !animate.isEmpty();
        }

        private static String boneName(Object bone) {
            return String.valueOf(Json.get(bone, "name")).toLowerCase(Locale.ROOT);
        }

        /** Rigs already written: several entities share one geometry and one set of animations. */
        private final Set<String> rigsWritten = new LinkedHashSet<>();

        /**
         * A rig drawn limb by limb, so that its pose can be.
         *
         * <p>A display is one rigid model, and a posed NPC is not rigid: its arms are turned about
         * their shoulders, its head about its neck, a child's body scaled about its hips. So the rig
         * is cut into <em>limbs</em> - every bone at the top, every bone an animation moves, and every
         * bone the geometry itself turns - and each limb is a model of its own, per part condition,
         * with its turn taken out of the elements. The limb tree is written once per rig
         * ({@code rig-bone}, {@code rig-rotation}, {@code rig-position}, {@code rig-size}); the proxy
         * composes each limb's transform down that tree with the entity's own property values and
         * stands each model's display where its limb has been carried. A turn about two axes, which a
         * Java element cannot take and was dropped before, is exact this way.
         */
        private void writeRig(String identifier, Object description, String geometryName,
                Object geometry, String texture, PartPlan plan, Map<String, Object> properties) {
            List<?> bones = Json.get(geometry, "bones") instanceof List<?> list ? list : List.of();
            Map<String, Object> byName = new LinkedHashMap<>();
            for (Object bone : bones) {
                byName.putIfAbsent(boneName(bone), bone);
            }
            Map<String, List<List<String>>> channels = animationChannels(description);
            Set<String> limbs = new LinkedHashSet<>();
            for (Object bone : bones) {
                String name = boneName(bone);
                Object parent = Json.get(bone, "parent");
                double[] rest = doubles(Json.get(bone, "rotation"), 3);
                if (parent == null
                        || !byName.containsKey(String.valueOf(parent).toLowerCase(Locale.ROOT))
                        || rest[0] != 0 || rest[1] != 0 || rest[2] != 0
                        || channels.containsKey(name)) {
                    limbs.add(name);
                }
            }
            Map<String, List<Object>> groups = new LinkedHashMap<>();
            for (Object bone : bones) {
                boolean drawn = true;
                String chosen = null;
                String limb = null;
                Object at = bone;
                for (int depth = 0; at != null && depth < 64; depth++) {
                    String name = boneName(at);
                    Rule rule = plan.ruleFor(name);
                    if (!rule.conditional() && !rule.shown()) {
                        drawn = false;
                        break;
                    }
                    if (rule.conditional() && chosen == null) {
                        chosen = rule.property() + "=" + rule.value();
                    }
                    if (limb == null && limbs.contains(name)) {
                        limb = name;
                    }
                    Object parent = Json.get(at, "parent");
                    at = parent == null ? null
                            : byName.get(String.valueOf(parent).toLowerCase(Locale.ROOT));
                }
                if (!drawn || limb == null) {
                    continue;
                }
                Map<String, Object> copy = new LinkedHashMap<>();
                if (bone instanceof Map<?, ?> map) {
                    map.forEach((key, value) -> copy.put(String.valueOf(key), value));
                }
                // Its turn rides on the limb's transform, composed down the rig by the proxy.
                copy.remove("rotation");
                groups.computeIfAbsent((chosen == null ? "" : chosen) + "@" + limb,
                        key -> new ArrayList<>()).add(copy);
            }

            double[] bounds = Geometry.bounds(geometry);
            int factor = factorFor(bounds);
            String name = sanitise(identifier.replace(':', '_'));
            String rig = sanitise(String.valueOf(geometryName) + "_" + Integer.toHexString(
                    String.valueOf(Json.get(description, "animations")).hashCode() * 31
                            + String.valueOf(Json.get(Json.get(description, "scripts"), "animate"))
                                    .hashCode())).replace('.', '_');
            mappingLines.add("entity." + identifier + " = display");
            mappingLines.add("entity-rig." + identifier + " = " + rig);
            if (factor != 1) {
                mappingLines.add("entity-scale." + identifier + " = " + factor);
            }
            boolean body = false;
            int parts = 0;
            for (Map.Entry<String, List<Object>> group : groups.entrySet()) {
                Object shape = withBones(geometry, group.getValue());
                if (!hasCubes(shape)) {
                    continue;
                }
                int split = group.getKey().lastIndexOf('@');
                String condition = group.getKey().substring(0, split);
                String limb = group.getKey().substring(split + 1);
                String model = name + "__" + sanitise(limb) + (condition.isEmpty() ? ""
                        : "__" + sanitise(condition.replace(':', '_').replace('=', '_')
                                .replace('-', 'm')));
                writeEntityModel(model, shape, texture, factor);
                if (!body && condition.isEmpty()) {
                    mappingLines.add("entity-model." + identifier + " = " + options.namespace()
                            + ":" + model);
                    mappingLines.add("entity-model-bone." + identifier + " = " + limb);
                    body = true;
                } else {
                    mappingLines.add("entity-part." + identifier + "[" + condition + "@" + limb
                            + "] = " + options.namespace() + ":" + model + " " + limb);
                    parts++;
                }
            }
            if (!body) {
                // Something has to stand where the entity stands; a model of nothing does.
                String none = name + "__none";
                writeEntityModel(none, withBones(geometry, List.of()), texture, factor);
                mappingLines.add("entity-model." + identifier + " = " + options.namespace() + ":"
                        + none);
            }
            writeHitbox(identifier, bounds);
            if (rigsWritten.add(rig)) {
                writeRigBones(rig, byName, limbs, channels, properties);
            }
            note(identifier + " is drawn as " + limbs.size() + " limbs of rig " + rig + " and "
                    + parts + " parts beside its body");
        }

        /** The limb tree of one rig: each limb's parent limb, pivot, rest turn and animation. */
        private void writeRigBones(String rig, Map<String, Object> byName, Set<String> limbs,
                Map<String, List<List<String>>> channels, Map<String, Object> properties) {
            for (String limb : limbs) {
                Object bone = byName.get(limb);
                String parent = "-";
                Object up = Json.get(bone, "parent");
                for (int depth = 0; up != null && depth < 64; depth++) {
                    String above = String.valueOf(up).toLowerCase(Locale.ROOT);
                    if (limbs.contains(above)) {
                        parent = above;
                        break;
                    }
                    up = Json.get(byName.get(above), "parent");
                }
                double[] pivot = doubles(Json.get(bone, "pivot"), 3);
                double[] rest = doubles(Json.get(bone, "rotation"), 3);
                mappingLines.add("rig-bone." + rig + "." + limb + " = " + parent + " " + pivot[0] + " "
                        + pivot[1] + " " + pivot[2] + " " + rest[0] + " " + rest[1] + " " + rest[2]);
                List<List<String>> own = channels.get(limb);
                if (own == null) {
                    continue;
                }
                if (!own.get(0).equals(List.of("0", "0", "0"))) {
                    mappingLines.add("rig-rotation." + rig + "." + limb + " = "
                            + channel(own.get(0), properties));
                }
                if (!own.get(1).equals(List.of("0", "0", "0"))) {
                    mappingLines.add("rig-position." + rig + "." + limb + " = "
                            + channel(own.get(1), properties));
                }
                if (!own.get(2).equals(List.of("1", "1", "1"))) {
                    mappingLines.add("rig-size." + rig + "." + limb + " = "
                            + channel(own.get(2), properties));
                }
            }
        }

        /**
         * Every bone the entity's animations move, with its turn, move and size as expressions:
         * turns and moves summed and sizes multiplied across the animate list, an animation that
         * runs under a condition contributing only while it holds.
         */
        private Map<String, List<List<String>>> animationChannels(Object description) {
            Map<String, List<List<String>>> channels = new LinkedHashMap<>();
            if (!(Json.get(Json.get(description, "scripts"), "animate") instanceof List<?> animate)
                    || !(Json.get(description, "animations") instanceof Map<?, ?> named)) {
                return channels;
            }
            Map<String, Object> animations = readAnimations();
            for (Object entry : animate) {
                String shortName;
                String condition = null;
                if (entry instanceof String plain) {
                    shortName = plain;
                } else if (entry instanceof Map<?, ?> one && one.size() == 1) {
                    Map.Entry<?, ?> only = one.entrySet().iterator().next();
                    shortName = String.valueOf(only.getKey());
                    condition = String.valueOf(only.getValue());
                } else {
                    continue;
                }
                Object id = named.get(shortName);
                Object bones = id == null ? null : Json.get(animations.get(String.valueOf(id)), "bones");
                if (!(bones instanceof Map<?, ?> byBone)) {
                    continue;
                }
                for (Map.Entry<?, ?> bone : byBone.entrySet()) {
                    String name = String.valueOf(bone.getKey()).toLowerCase(Locale.ROOT);
                    List<List<String>> own = channels.computeIfAbsent(name, key -> List.of(
                            new ArrayList<>(List.of("0", "0", "0")),
                            new ArrayList<>(List.of("0", "0", "0")),
                            new ArrayList<>(List.of("1", "1", "1"))));
                    accumulate(own.get(0), Json.get(bone.getValue(), "rotation"), condition, false);
                    accumulate(own.get(1), Json.get(bone.getValue(), "position"), condition, false);
                    accumulate(own.get(2), Json.get(bone.getValue(), "scale"), condition, true);
                }
            }
            channels.values().removeIf(own -> own.get(0).equals(List.of("0", "0", "0"))
                    && own.get(1).equals(List.of("0", "0", "0"))
                    && own.get(2).equals(List.of("1", "1", "1")));
            return channels;
        }

        private static final Pattern ENUM_COMPARISON = Pattern.compile(
                "(q(?:uery)?\\.property\\(\\s*'([^']+)'\\s*\\)\\s*(?:==|!=)\\s*)'([^']*)'");

        /** Folds one animation's value for a channel into the running expression for each axis. */
        private static boolean accumulate(List<String> axes, Object value, String condition,
                boolean multiply) {
            if (value == null || value instanceof Map<?, ?>) {
                // A keyframed channel is a timeline, not an expression; at rest it is not carried.
                return false;
            }
            List<Object> terms = new ArrayList<>();
            if (value instanceof List<?> list && list.size() == 3) {
                terms.addAll(list);
            } else if (value instanceof List<?>) {
                return false;
            } else {
                terms.add(value);
                terms.add(value);
                terms.add(value);
            }
            String identity = multiply ? "1" : "0";
            boolean changed = false;
            for (int axis = 0; axis < 3; axis++) {
                String term = String.valueOf(terms.get(axis)).trim();
                if (term.isEmpty() || term.equals(identity) || term.equals(identity + ".0")) {
                    continue;
                }
                if (condition != null) {
                    term = "((" + condition + ") ? (" + term + ") : " + identity + ")";
                }
                String running = axes.get(axis);
                axes.set(axis, running.equals(identity) ? "(" + term + ")"
                        : running + (multiply ? " * " : " + ") + "(" + term + ")");
                changed = true;
            }
            return changed;
        }

        /** Three axes as one mapping value, with every enum name replaced by its position. */
        private static String channel(List<String> axes, Map<String, Object> properties) {
            List<String> resolved = new ArrayList<>();
            for (String axis : axes) {
                Matcher matcher = ENUM_COMPARISON.matcher(axis);
                StringBuilder text = new StringBuilder();
                while (matcher.find()) {
                    Object declared = properties == null ? null : properties.get(matcher.group(2));
                    int index = Json.get(declared, "values") instanceof List<?> values
                            ? values.indexOf(matcher.group(3)) : -1;
                    matcher.appendReplacement(text, Matcher.quoteReplacement(
                            matcher.group(1) + (index < 0 ? "-1" : String.valueOf(index))));
                }
                matcher.appendTail(text);
                resolved.add(text.toString().replace(",,", ", ,"));
            }
            return String.join(" ,, ", resolved);
        }

        // -- text drawn in glyphs -----------------------------------------------------------------

        /** A text line a backend draws glyph by glyph, one property per character slot. */
        record TextPlan(int multiplier, List<String> slots, List<String> palette, List<Integer> glyphs,
                String scaleProperty, double scaleFactor, String flip, String pitchProperty) {
        }

        private static final Pattern FLIP_TURN = Pattern.compile(
                "\\s*math\\.mod\\(\\s*math\\.floor\\(\\s*q(?:uery)?\\.property\\(\\s*'([^']+)'\\s*\\)"
                        + "\\s*/\\s*(\\d+)\\s*\\)\\s*,\\s*2\\s*\\)\\s*>\\s*0\\s*\\?\\s*180\\s*:\\s*0\\s*");

        private static final Pattern BARE_PROPERTY = Pattern.compile(
                "\\s*q(?:uery)?\\.property\\(\\s*'([^']+)'\\s*\\)\\s*");

        /**
         * How the entity's own animations turn the whole line, as {@code {flip, pitch}}: the property
         * and bit whose setting turns it half way round, and the property it is tilted by.
         *
         * <p>Read off the animation's bone rotations, where a flipped board is
         * {@code math.mod(math.floor(q.property('flags') / 16384), 2) > 0 ? 180 : 0} about y and a
         * tilted one is {@code q.property('pitch')} about x.
         */
        private String[] turnOf(Object description) {
            String flip = null;
            String pitch = null;
            if (!(Json.get(description, "animations") instanceof Map<?, ?> named)) {
                return new String[2];
            }
            Map<String, Object> animations = readAnimations();
            for (Object id : named.values()) {
                Object bones = Json.get(animations.get(String.valueOf(id)), "bones");
                if (!(bones instanceof Map<?, ?> byBone)) {
                    continue;
                }
                for (Object bone : byBone.values()) {
                    if (!(Json.get(bone, "rotation") instanceof List<?> rotation) || rotation.size() != 3) {
                        continue;
                    }
                    Matcher turn = FLIP_TURN.matcher(String.valueOf(rotation.get(1)));
                    if (turn.matches()) {
                        flip = turn.group(1) + " " + turn.group(2);
                    }
                    Matcher tilt = BARE_PROPERTY.matcher(String.valueOf(rotation.get(0)));
                    if (tilt.matches()) {
                        pitch = tilt.group(1);
                    }
                }
            }
            return new String[] {flip, pitch};
        }

        /** Every animation the resource packs declare, by name. */
        private Map<String, Object> readAnimations() {
            if (animations != null) {
                return animations;
            }
            animations = new LinkedHashMap<>();
            for (Path pack : options.resourcePacks()) {
                Path directory = pack.resolve("animations");
                if (!Files.isDirectory(directory)) {
                    continue;
                }
                try (Stream<Path> files = Files.walk(directory)) {
                    for (Path file : files.filter(Files::isRegularFile)
                            .filter(path -> path.toString().endsWith(".json")).sorted().toList()) {
                        if (Json.get(Json.parse(read(file)), "animations") instanceof Map<?, ?> declared) {
                            declared.forEach((key, value) ->
                                    animations.putIfAbsent(String.valueOf(key), value));
                        }
                    }
                } catch (IOException | RuntimeException exception) {
                    note("could not read the animations in " + directory + ": " + exception);
                }
            }
            return animations;
        }

        private Map<String, Object> animations;

        private static final Pattern GLYPH_GEOMETRY = Pattern.compile(
                "\\s*(Array\\.\\w+)\\[\\s*math\\.mod\\(\\s*q(?:uery)?\\.property\\(\\s*'([^']+)'\\s*\\)"
                        + "\\s*,\\s*(\\d+)\\s*\\)\\s*\\]\\s*");

        private static final Pattern COLOUR_TEXTURE = Pattern.compile(
                "\\s*(Array\\.\\w+)\\[\\s*math\\.floor\\(\\s*q(?:uery)?\\.property\\(\\s*'[^']+'\\s*\\)"
                        + "\\s*/\\s*\\d+\\s*\\).*", Pattern.DOTALL);

        /** Java draws a text display ten pixels to a line at a fortieth of a block each. */
        private static final double JAVA_TEXT_LINE_BLOCKS = 10 / 40.0;

        /**
         * A text line, or null for an entity that is not one.
         *
         * <p>Its render controllers say so themselves: each one draws one character slot, picking
         * the glyph's geometry as {@code Array.g[math.mod(q.property('slot'), M)]} and its colour's
         * texture from {@code math.floor(q.property('slot') / M)}. So the slots, the multiplier, the
         * palette - one pixel sampled from each colour's own texture - and how many colours there
         * are all come out of the pack. What a glyph index <em>means</em> is the one thing the
         * geometry cannot say; that is read from the pack's own script, which numbers printable
         * ASCII from one and lists its other symbols in a {@code SYMBOLS} table.
         */
        private TextPlan textPlanOf(Object description, Map<String, Object> controllers,
                Map<String, Object> properties) {
            if (!(Json.get(description, "render_controllers") instanceof List<?> named)) {
                return null;
            }
            List<String> slots = new ArrayList<>();
            int multiplier = 0;
            int glyphCount = 0;
            List<String> palette = List.of();
            for (Object entry : named) {
                String name = controllerName(entry);
                Object controller = name == null ? null : controllers.get(name);
                if (!(Json.get(controller, "geometry") instanceof String chosen)) {
                    continue;
                }
                Matcher glyph = GLYPH_GEOMETRY.matcher(chosen);
                if (!glyph.matches()) {
                    continue;
                }
                int modulus = Integer.parseInt(glyph.group(3));
                if (multiplier != 0 && modulus != multiplier) {
                    return null;
                }
                multiplier = modulus;
                slots.add(glyph.group(2));
                if (glyphCount == 0 && Json.get(Json.get(Json.get(controller, "arrays"), "geometries"),
                        glyph.group(1)) instanceof List<?> shapes) {
                    glyphCount = shapes.size();
                }
                if (palette.isEmpty()) {
                    palette = paletteOf(description, controller, multiplier,
                            properties == null ? null : properties.get(glyph.group(2)));
                }
            }
            if (slots.isEmpty()) {
                return null;
            }
            // Left to right is the order the behaviour pack declares the slots in, not the order a
            // client entity happens to list its controllers - which may be alphabetical, and put
            // the eleventh slot third.
            if (properties != null) {
                List<String> declared = new ArrayList<>(properties.keySet());
                slots.sort(Comparator.comparingInt(slot -> declared.indexOf(slot) < 0
                        ? Integer.MAX_VALUE : declared.indexOf(slot)));
            }
            String scaleProperty = null;
            if (properties != null) {
                for (Map.Entry<String, Object> property : properties.entrySet()) {
                    if ("float".equals(Json.get(property.getValue(), "type"))
                            && property.getKey().toLowerCase(Locale.ROOT).endsWith("scale")) {
                        scaleProperty = property.getKey();
                    }
                }
            }
            String scripts = behaviourScripts();
            Matcher units = Pattern.compile("LINE_UNITS\\s*=\\s*(\\d+(?:\\.\\d+)?)").matcher(scripts);
            double lineUnits = units.find() ? Double.parseDouble(units.group(1)) : 12;
            List<Integer> glyphs = new ArrayList<>();
            for (int index = 0; index < Math.max(glyphCount, 95); index++) {
                glyphs.add(index >= 1 && index <= 94 ? 32 + index : 32);
            }
            Matcher symbols = Pattern.compile("SYMBOLS\\s*=\\s*(\\{[^}]*\\})").matcher(scripts);
            if (symbols.find() && Json.parse(symbols.group(1)) instanceof Map<?, ?> table) {
                for (Map.Entry<?, ?> symbol : table.entrySet()) {
                    String character = String.valueOf(symbol.getKey());
                    if (symbol.getValue() instanceof Number index && !character.isEmpty()
                            && index.intValue() >= 0 && index.intValue() < 4096) {
                        while (glyphs.size() <= index.intValue()) {
                            glyphs.add(32);
                        }
                        glyphs.set(index.intValue(), character.codePointAt(0));
                    }
                }
            }
            String[] turn = turnOf(description);
            return new TextPlan(multiplier, List.copyOf(slots), palette, List.copyOf(glyphs),
                    scaleProperty, lineUnits / 16.0 / JAVA_TEXT_LINE_BLOCKS, turn[0], turn[1]);
        }

        /** Each colour's own ink, sampled from the texture the controller picks for it. */
        private List<String> paletteOf(Object description, Object controller, int multiplier,
                Object slotProperty) {
            if (!(Json.get(controller, "textures") instanceof List<?> chosen) || chosen.isEmpty()) {
                return List.of();
            }
            Matcher colour = COLOUR_TEXTURE.matcher(String.valueOf(chosen.get(0)));
            if (!colour.matches()
                    || !(Json.get(Json.get(Json.get(controller, "arrays"), "textures"),
                            colour.group(1)) instanceof List<?> textures)) {
                return List.of();
            }
            int colours = textures.size();
            if (Json.get(slotProperty, "range") instanceof List<?> range && range.size() == 2
                    && range.get(1) instanceof Number top) {
                colours = Math.min(colours, (top.intValue() + 1) / multiplier);
            }
            List<String> palette = new ArrayList<>();
            for (int index = 0; index < colours; index++) {
                String reference = String.valueOf(textures.get(index));
                String key = reference.startsWith("Texture.") ? reference.substring(8) : reference;
                Object path = Json.get(Json.get(description, "textures"), key);
                Path file = path == null ? null : packFiles.get(path + ".png");
                palette.add(file == null ? "ffffff" : inkOf(file));
            }
            return List.copyOf(palette);
        }

        /** The commonest opaque colour in an image, which on a glyph texture is its ink. */
        private static String inkOf(Path file) {
            try {
                BufferedImage image = ImageIO.read(file.toFile());
                if (image == null) {
                    return "ffffff";
                }
                Map<Integer, Integer> counts = new LinkedHashMap<>();
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        int argb = image.getRGB(x, y);
                        if ((argb >>> 24) >= 128) {
                            counts.merge(argb & 0xFFFFFF, 1, Integer::sum);
                        }
                    }
                }
                return counts.entrySet().stream().max(Map.Entry.comparingByValue())
                        .map(entry -> String.format(Locale.ROOT, "%06x", entry.getKey()))
                        .orElse("ffffff");
            } catch (IOException exception) {
                return "ffffff";
            }
        }

        private void writeTextEntity(String identifier, TextPlan plan) {
            mappingLines.add("entity." + identifier + " = text");
            mappingLines.add("entity-text." + identifier + " = " + plan.multiplier() + " "
                    + String.join(" ", plan.slots()));
            List<String> codes = new ArrayList<>();
            for (int code : plan.glyphs()) {
                codes.add(Integer.toHexString(code));
            }
            mappingLines.add("entity-text-glyphs." + identifier + " = " + String.join(" ", codes));
            if (!plan.palette().isEmpty()) {
                mappingLines.add("entity-text-colours." + identifier + " = "
                        + String.join(" ", plan.palette()));
            }
            if (plan.scaleProperty() != null) {
                mappingLines.add("entity-text-scale." + identifier + " = " + plan.scaleProperty()
                        + " " + String.format(Locale.ROOT, "%.4f", plan.scaleFactor()));
            }
            if (plan.flip() != null) {
                mappingLines.add("entity-text-flip." + identifier + " = " + plan.flip());
            }
            if (plan.pitchProperty() != null) {
                mappingLines.add("entity-text-pitch." + identifier + " = " + plan.pitchProperty());
            }
            note(identifier + " is text in " + plan.slots().size() + " glyph slots and "
                    + plan.palette().size() + " colours, so it is drawn as a Java text display");
        }

        /** Every script in the behaviour packs, read once: where a pack keeps its glyph table. */
        private String behaviourScripts() {
            if (scriptText != null) {
                return scriptText;
            }
            StringBuilder text = new StringBuilder();
            for (Path pack : options.behaviourPacks()) {
                Path directory = pack.resolve("scripts");
                if (!Files.isDirectory(directory)) {
                    continue;
                }
                try (Stream<Path> files = Files.walk(directory)) {
                    for (Path file : files.filter(Files::isRegularFile)
                            .filter(path -> path.toString().endsWith(".js")).sorted().toList()) {
                        text.append(read(file)).append('\n');
                    }
                } catch (IOException exception) {
                    note("could not read the scripts in " + directory + ": " + exception);
                }
            }
            scriptText = text.toString();
            return scriptText;
        }

        private String scriptText;

        /** Every behaviour-pack entity's declared properties, by identifier. */
        private final Map<String, Map<String, Object>> behaviourProperties = new LinkedHashMap<>();

        /**
         * The mapping for an entity whose own pack gives it no body.
         *
         * <p>Bedrock draws such an entity as its name tag alone, so it becomes Java's text display,
         * which draws the words with nothing under them - and nothing at all when there is no name.
         * One whose behaviour pack answers a player's tap ({@code minecraft:interact}) is a click
         * target instead: an invisible box of the size the pack declares, from its custom hit test
         * where it has one and its collision box where it does not.
         */
        private void bodilessEntity(String identifier, Map<String, Object> components) {
            double[] box = components == null ? null : tapTarget(components);
            if (box != null) {
                mappingLines.add("entity." + identifier + " = hidden");
                mappingLines.add("entity-hitbox." + identifier + " = "
                        + String.format(Locale.ROOT, "%.2f %.2f", box[0], box[1]));
                note(identifier + " has no body but answers a tap, so it is a box to click and"
                        + " nothing else");
            } else {
                mappingLines.add("entity." + identifier + " = text");
                note(identifier + " has no body, so it is drawn as its name alone");
            }
        }

        /** The width and height a player taps, for an entity its pack makes interactive, or null. */
        private static double[] tapTarget(Map<String, Object> components) {
            if (!components.containsKey("minecraft:interact")) {
                return null;
            }
            Object hitboxes = Json.get(components.get("minecraft:custom_hit_test"), "hitboxes");
            if (hitboxes instanceof List<?> boxes && !boxes.isEmpty()) {
                double width = scalar(Json.get(boxes.get(0), "width"));
                double height = scalar(Json.get(boxes.get(0), "height"));
                if (width > 0 && height > 0) {
                    return new double[] {width, height};
                }
            }
            Object collision = components.get("minecraft:collision_box");
            double width = scalar(Json.get(collision, "width"));
            double height = scalar(Json.get(collision, "height"));
            return width > 0 && height > 0 ? new double[] {width, height} : null;
        }

        private static double scalar(Object value) {
            return value instanceof Number number ? number.doubleValue() : 0;
        }

        /** Every behaviour-pack entity's components, by identifier; the first pack to declare wins. */
        private Map<String, Map<String, Object>> readBehaviourEntities() throws IOException {
            Map<String, Map<String, Object>> entities = new LinkedHashMap<>();
            for (Path pack : options.behaviourPacks()) {
                Path directory = pack.resolve("entities");
                if (!Files.isDirectory(directory)) {
                    continue;
                }
                try (Stream<Path> listing = Files.list(directory)) {
                    for (Path file : listing.filter(Files::isRegularFile)
                            .filter(path -> path.toString().endsWith(".json")).sorted().toList()) {
                        Object entity = Json.get(Json.parse(read(file)), "minecraft:entity");
                        Object identifier = Json.get(Json.get(entity, "description"), "identifier");
                        if (identifier instanceof String named && Json.get(
                                Json.get(entity, "description"), "properties") instanceof Map<?, ?> declared) {
                            Map<String, Object> properties = new LinkedHashMap<>();
                            declared.forEach((key, value) -> properties.put(String.valueOf(key), value));
                            behaviourProperties.putIfAbsent(named, properties);
                        }
                        if (identifier instanceof String name
                                && Json.get(entity, "components") instanceof Map<?, ?> components) {
                            Map<String, Object> copy = new LinkedHashMap<>();
                            components.forEach((key, value) -> copy.put(String.valueOf(key), value));
                            entities.putIfAbsent(name, copy);
                        }
                    }
                }
            }
            return entities;
        }

        /** Every render controller the packs declare, by name. */
        private Map<String, Object> readRenderControllers() throws IOException {
            Map<String, Object> controllers = new LinkedHashMap<>();
            for (Path pack : options.resourcePacks()) {
                Path directory = pack.resolve("render_controllers");
                if (!Files.isDirectory(directory)) {
                    continue;
                }
                try (Stream<Path> listing = Files.list(directory)) {
                    for (Path file : listing.filter(Files::isRegularFile)
                            .filter(path -> path.toString().endsWith(".json")).sorted().toList()) {
                        Object declared = Json.get(Json.parse(read(file)), "render_controllers");
                        if (declared instanceof Map<?, ?> entries) {
                            for (Map.Entry<?, ?> entry : entries.entrySet()) {
                                controllers.putIfAbsent(String.valueOf(entry.getKey()),
                                        entry.getValue());
                            }
                        }
                    }
                }
            }
            return controllers;
        }

        /** Whether any controller this entity names decides for itself which bones to draw. */
        private static boolean hidesParts(Object description, Map<String, Object> controllers) {
            if (!(Json.get(description, "render_controllers") instanceof List<?> named)) {
                return false;
            }
            for (Object entry : named) {
                String name = entry instanceof String plain
                        ? plain
                        : entry instanceof Map<?, ?> map && !map.isEmpty()
                                ? String.valueOf(map.keySet().iterator().next())
                                : null;
                Object controller = name == null ? null : controllers.get(name);
                if (controller == null) {
                    continue;
                }
                if (Json.get(controller, "part_visibility") instanceof List<?> visibility
                        && !visibility.isEmpty()) {
                    return true;
                }
                // A geometry chosen by an expression is the same problem in another place: which
                // shape it is comes from a property this side cannot read.
                if (Json.get(controller, "geometry") instanceof String chosen
                        && !chosen.equals("Geometry.default")) {
                    return true;
                }
            }
            return false;
        }

        /** The {@code default} entry of a description map, or its first one. */
        private static String firstValue(Object holder) {
            if (!(holder instanceof Map<?, ?> entries) || entries.isEmpty()) {
                return null;
            }
            Object chosen = entries.get("default");
            if (chosen == null) {
                chosen = entries.values().iterator().next();
            }
            return chosen instanceof String value ? value : null;
        }

        private static boolean hasCubes(Object geometry) {
            if (!(Json.get(geometry, "bones") instanceof List<?> bones)) {
                return false;
            }
            for (Object bone : bones) {
                if (Json.get(bone, "cubes") instanceof List<?> cubes && !cubes.isEmpty()) {
                    return true;
                }
            }
            return false;
        }

        /**
         * Writes the model, the item that names it and the mapping lines that reach it.
         *
         * <p>The model is the geometry divided down until it fits, because <b>Java refuses an
         * element more than sixteen units outside the block</b> and a backend's entity is very often
         * taller than that. What it was divided by is written into the mapping as the scale that
         * grows it back, so the size on screen is the size the backend drew.
         *
         * <p>It is centred on the entity rather than laid in the corner of a block: an item display
         * draws its model's middle where the entity stands, and a Bedrock entity's own origin is the
         * point between its feet. So the origin crosses to the middle and the feet land on the
         * ground, which is where the backend put them.
         */
        /** What a geometry is divided by so that every element fits Java's bounds. */
        private static int factorFor(double[] bounds) {
            double extent = 0;
            for (int index = 0; index < 3; index++) {
                extent = Math.max(extent,
                        Math.max(Math.abs(bounds[index]), Math.abs(bounds[index + 3])));
            }
            return Math.max(1, (int) Math.ceil(extent / MAX_ENTITY_HALF_EXTENT));
        }

        /** One entity model, and the item that names it. */
        private void writeEntityModel(String name, Object geometry, String texture, int factor) {
            String reference = options.namespace() + ":entity/" + name;
            Map<String, String> faces = texture == null ? Map.of() : Map.of("*", texture);
            entityModels.put(name, Geometry.toJavaModel(
                    geometry, faces, new double[3], this::javaTexture, factor, ENTITY_ORIGIN, true));
            output.put("assets/" + options.namespace() + "/items/" + name + ".json",
                    ("{\n  \"model\": {\n    \"type\": \"minecraft:model\",\n    \"model\": \""
                            + reference + "\"\n  }\n}\n").getBytes(StandardCharsets.UTF_8));
        }

        private void entityModelFor(String identifier, Object geometry, String texture) {
            double[] bounds = Geometry.bounds(geometry);
            int factor = factorFor(bounds);
            String name = sanitise(identifier.replace(':', '_'));
            writeEntityModel(name, geometry, texture, factor);
            mappingLines.add("entity." + identifier + " = display");
            mappingLines.add("entity-model." + identifier + " = " + options.namespace() + ":" + name);
            if (factor != 1) {
                mappingLines.add("entity-scale." + identifier + " = " + factor);
            }
            writeHitbox(identifier, bounds);
        }

        /**
         * How wide and how tall the model stands, which is the box a player can point at.
         *
         * <p>Java draws a display and nothing else: a display entity has no interaction shape, so a
         * crosshair goes straight through one and the client never says a word about it. The box
         * that gives the click back is a second entity, and the only honest size for it is the one
         * the model actually occupies - which is known here and nowhere else.
         *
         * <p>The geometry is in Bedrock units about an origin between the entity feet, so the
         * height is how far it reaches above that origin and the width is the larger of its two
         * footprints. A model that reaches below the origin is measured from the ground up all the
         * same: the part of a banner that hangs below where it is anchored is still part of what a
         * player is pointing at.
         */
        private void writeHitbox(String identifier, double[] bounds) {
            double width = Math.max(bounds[3] - bounds[0], bounds[5] - bounds[2]);
            double height = Math.max(bounds[4], bounds[4] - bounds[1]);
            if (!(width > 0) || !(height > 0)) {
                return;
            }
            mappingLines.add("entity-hitbox." + identifier + " = "
                    + round(width / BEDROCK_UNITS_PER_BLOCK) + " " + round(height / BEDROCK_UNITS_PER_BLOCK));
        }

        /** How many of Bedrock own model units make one block, on both editions. */
        private static final double BEDROCK_UNITS_PER_BLOCK = 16.0;

        /** Two decimal places, which is finer than a player can point. */
        private static String round(double value) {
            return String.format(java.util.Locale.ROOT, "%.2f", value);
        }

        /**
         * How far from the middle of its own space a model may reach, in Java's units.
         *
         * <p>Java takes an element from -16 to 32 and the middle is 8, so twenty-four either way.
         */
        private static final double MAX_ENTITY_HALF_EXTENT = 24.0;

        /** Where a Bedrock entity's own origin - the point between its feet - lands in a Java model. */
        private static final double[] ENTITY_ORIGIN = {8, 8, 8};
        private static final double[] HEAD_ORIGIN = {8, 4, 8};

        // -- output ---------------------------------------------------------------------------

        /**
         * Writes one blockstate file per host, with the taken variants replaced and every other
         * variant left exactly as the client jar has it.
         */
        private void writeBlockStateFiles(
                Map<String, String> hostVariants, Map<String, JavaBlockStates.Block> javaBlocks)
                throws IOException {
            Map<String, Map<String, String>> byHost = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : hostVariants.entrySet()) {
                int split = entry.getKey().indexOf('#');
                byHost.computeIfAbsent(entry.getKey().substring(0, split), key -> new LinkedHashMap<>())
                        .put(entry.getKey().substring(split + 1), entry.getValue());
            }
            try (ZipFile jar = new ZipFile(options.clientJar().toFile())) {
                for (Map.Entry<String, Map<String, String>> entry : byHost.entrySet()) {
                    String host = entry.getKey();
                    String name = host.substring(host.indexOf(':') + 1);
                    String path = "assets/minecraft/blockstates/" + name + ".json";
                    String source = null;
                    if (!hostsTakenWhole.contains(host)) {
                        ZipEntry vanilla = jar.getEntry(path);
                        if (vanilla == null) {
                            throw new IllegalStateException("The client jar has no " + path);
                        }
                        try (InputStream stream = jar.getInputStream(vanilla)) {
                            source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                        }
                    }
                    output.put(path, patchBlockStates(
                            source, entry.getValue(), javaBlocks.get(host))
                            .getBytes(StandardCharsets.UTF_8));
                }
            }
        }

        /**
         * Rewrites a vanilla blockstate file as a plain variant map with the taken states replaced.
         *
         * <p>Vanilla writes some of these as {@code multipart}, which cannot have one state singled
         * out of it, so the file is rebuilt from the block's own state list instead: every state the
         * game declares gets a line, taken ones naming the new model and the rest naming what the
         * vanilla file would have drawn. A multipart host therefore loses its vanilla appearance,
         * which is why the pool prefers hosts vanilla writes as variants.
         */
        private String patchBlockStates(
                String vanilla, Map<String, String> taken, JavaBlockStates.Block block) {
            Object variants = vanilla == null ? null : Json.get(Json.parse(vanilla), "variants");
            StringBuilder text = new StringBuilder("{\n  \"variants\": {\n");
            List<String> lines = new ArrayList<>();
            for (JavaBlockStates.State state : block.states()) {
                String key = state.key();
                String replacement = taken.get(key);
                if (replacement != null) {
                    lines.add("    " + Json.quote(key) + ": " + replacement);
                    continue;
                }
                String kept = keptVariant(variants, key);
                // A state of a host taken whole that nothing needed still has to name a model, or
                // the client draws its missing-texture cube there. Nothing is the honest answer:
                // the block was taken on the understanding that the world holds none of it.
                lines.add("    " + Json.quote(key) + ": "
                        + (kept != null ? kept : "{\"model\": \"" + options.namespace()
                                + ":block/nothing\"}"));
            }
            text.append(String.join(",\n", lines));
            return text.append("\n  }\n}\n").toString();
        }

        /** The vanilla variant for one state key, matched the way the game matches them. */
        private String keptVariant(Object variants, String key) {
            if (!(variants instanceof Map<?, ?> entries)) {
                return null;
            }
            Map<String, String> wanted = properties(key);
            for (Map.Entry<?, ?> entry : entries.entrySet()) {
                String candidate = String.valueOf(entry.getKey());
                if (candidate.isEmpty()) {
                    return Json.write(entry.getValue());
                }
                Map<String, String> declared = properties(candidate);
                boolean matches = true;
                for (Map.Entry<String, String> property : declared.entrySet()) {
                    if (!property.getValue().equals(wanted.get(property.getKey()))) {
                        matches = false;
                        break;
                    }
                }
                if (matches) {
                    Object value = entry.getValue();
                    return Json.write(value instanceof List<?> many && !many.isEmpty()
                            ? many.get(0)
                            : value);
                }
            }
            return null;
        }

        private static Map<String, String> properties(String key) {
            Map<String, String> values = new LinkedHashMap<>();
            if (key.isEmpty()) {
                return values;
            }
            for (String part : key.split(",")) {
                int split = part.indexOf('=');
                if (split > 0) {
                    values.put(part.substring(0, split), part.substring(split + 1));
                }
            }
            return values;
        }

        private void writeModels() {
            // A model with no elements, which is what an untaken state of a host taken whole draws.
            models.put("nothing", "{\n  \"textures\": {},\n  \"elements\": []\n}\n"
                    .getBytes(StandardCharsets.UTF_8));
            for (Map.Entry<String, byte[]> entry : models.entrySet()) {
                output.put("assets/" + options.namespace() + "/models/block/" + entry.getKey()
                        + ".json", entry.getValue());
            }
            for (Map.Entry<String, byte[]> entry : entityModels.entrySet()) {
                output.put("assets/" + options.namespace() + "/models/entity/" + entry.getKey()
                        + ".json", entry.getValue());
            }
        }

        private void writeMeta() {
            String meta = "{\n  \"pack\": {\n    \"pack_format\": " + options.packFormat()
                    + ",\n    \"description\": " + Json.quote(options.packDescription())
                    + "\n  }\n}\n";
            output.put("pack.mcmeta", meta.getBytes(StandardCharsets.UTF_8));
        }

        private void writeZip() throws Exception {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
                for (Map.Entry<String, byte[]> entry : output.entrySet()) {
                    ZipEntry zipped = new ZipEntry(entry.getKey());
                    // A fixed time, so the same packs always make the same bytes and the same hash.
                    zipped.setTime(0L);
                    zip.putNextEntry(zipped);
                    zip.write(entry.getValue());
                    zip.closeEntry();
                }
            }
            byte[] pack = bytes.toByteArray();
            Files.createDirectories(options.packOutput().toAbsolutePath().getParent());
            Files.write(options.packOutput(), pack);
            String sha1 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(pack));
            System.out.println("Wrote " + options.packOutput() + " (" + output.size() + " files, "
                    + pack.length + " bytes, SHA-1 " + sha1 + ")");
        }

        private void writeMapping() throws IOException {
            if (options.mappingOutput() == null) {
                System.out.println("No --mapping-output, so the " + mappingLines.size()
                        + " lines that would point EndlinkJava at this pack were not written.");
                return;
            }
            List<String> lines = new ArrayList<>();
            lines.add("# EndlinkJava mapping generated by tools/GenerateJavaPackFromBedrock.java.");
            lines.add("# One line per state the backend declares, naming the Java block state whose");
            lines.add("# model the generated resource pack replaced. Do not edit by hand.");
            lines.addAll(mappingLines);
            Files.createDirectories(options.mappingOutput().toAbsolutePath().getParent());
            Files.write(options.mappingOutput(), String.join("\n", lines).concat("\n")
                    .getBytes(StandardCharsets.UTF_8));
            System.out.println("Wrote " + options.mappingOutput() + " (" + mappingLines.size()
                    + " states)");
        }
    }

    // ------------------------------------------------------------------------------------------
    // Bedrock block definitions
    // ------------------------------------------------------------------------------------------

    /** One block a behaviour pack declares, with its states and permutations. */
    record BedrockBlock(
            String identifier,
            Map<String, List<Object>> states,
            Map<String, Object> components,
            List<Permutation> permutations) {

        record Permutation(String condition, Map<String, Object> components) {
        }

        @SuppressWarnings("unchecked")
        static BedrockBlock of(Object block) {
            Object description = Json.get(block, "description");
            String identifier = String.valueOf(Json.get(description, "identifier"));
            Map<String, List<Object>> states = new LinkedHashMap<>();
            Object declared = Json.get(description, "states");
            if (declared instanceof Map<?, ?> entries) {
                for (Map.Entry<?, ?> entry : entries.entrySet()) {
                    if (entry.getValue() instanceof List<?> values) {
                        states.put(String.valueOf(entry.getKey()), List.copyOf(values));
                    }
                }
            }
            // A trait adds states the block never lists. They change where a block is put rather
            // than what it looks like, and every permutation that reads one also reads a declared
            // state, so a run over the declared states still reaches every appearance.
            Map<String, Object> components = Json.get(block, "components") instanceof Map<?, ?> map
                    ? (Map<String, Object>) map
                    : Map.of();
            List<Permutation> permutations = new ArrayList<>();
            if (Json.get(block, "permutations") instanceof List<?> entries) {
                for (Object entry : entries) {
                    Object condition = Json.get(entry, "condition");
                    Object own = Json.get(entry, "components");
                    permutations.add(new Permutation(
                            condition == null ? "" : String.valueOf(condition),
                            own instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of()));
                }
            }
            return new BedrockBlock(identifier, states, components, permutations);
        }

        /** Every combination of the block's declared states, in the order the ids are hashed. */
        List<Map<String, Object>> expand() {
            List<Map<String, Object>> combinations = new ArrayList<>();
            combinations.add(new LinkedHashMap<>());
            for (Map.Entry<String, List<Object>> state : states.entrySet()) {
                List<Map<String, Object>> next = new ArrayList<>();
                for (Map<String, Object> partial : combinations) {
                    for (Object value : state.getValue()) {
                        Map<String, Object> extended = new LinkedHashMap<>(partial);
                        extended.put(state.getKey(), value);
                        next.add(extended);
                    }
                }
                combinations = next;
            }
            return combinations;
        }

        /** The components that apply to one state: the base ones, then every permutation that hits. */
        Map<String, Object> componentsFor(Map<String, Object> state) {
            Map<String, Object> result = new LinkedHashMap<>(components);
            for (Permutation permutation : permutations) {
                if (Condition.matches(permutation.condition(), state)) {
                    result.putAll(permutation.components());
                }
            }
            return result;
        }

        /**
         * The state as EndlinkJava names it: the identifier, then every state sorted by name.
         *
         * <p>This has to agree exactly with {@code BedrockCustomBlocks.CustomBlock.describe}, which
         * is what the mapping is looked up by.
         */
        String describe(Map<String, Object> state) {
            if (state.isEmpty()) {
                return identifier;
            }
            StringBuilder text = new StringBuilder(identifier).append('[');
            boolean first = true;
            for (Map.Entry<String, Object> entry : new TreeMap<>(state).entrySet()) {
                if (!first) {
                    text.append(',');
                }
                first = false;
                text.append(entry.getKey()).append('=').append(literal(entry.getValue()));
            }
            return text.append(']').toString();
        }

        /**
         * One state value written the way the wire's own declaration comes out.
         *
         * <p>A backend sends a state's values as NBT, where a boolean arrives as a byte, so
         * EndlinkJava names it {@code 1} or {@code 0}. A behaviour pack writes the same thing as
         * {@code true}; spelling it that way here would make a key nothing ever looks up.
         */
        private static String literal(Object value) {
            if (value instanceof Boolean flag) {
                return flag ? "1" : "0";
            }
            if (value instanceof Number number) {
                return String.valueOf(number.intValue());
            }
            return String.valueOf(value);
        }
    }

    /**
     * The one expression language a block permutation uses: equality, joined by and.
     *
     * <p>Everything else a condition may hold - inequality, or, arithmetic - is refused rather than
     * guessed at, because a condition read wrongly draws the wrong shape silently.
     */
    static final class Condition {
        private Condition() {
        }

        static boolean matches(String condition, Map<String, Object> state) {
            String text = condition.trim();
            if (text.isEmpty()) {
                return true;
            }
            for (String clause : text.split("&&")) {
                if (!clauseMatches(clause.trim(), state)) {
                    return false;
                }
            }
            return true;
        }

        private static boolean clauseMatches(String clause, Map<String, Object> state) {
            int equals = clause.indexOf("==");
            if (equals < 0) {
                throw new IllegalArgumentException("Unsupported permutation condition: " + clause);
            }
            String name = stateName(clause.substring(0, equals).trim());
            String wanted = value(clause.substring(equals + 2).trim());
            Object held = state.get(name);
            if (held == null) {
                // A state the block never declared: a placement trait, which does not change the
                // shape. Treating it as a miss would drop every permutation that also names one.
                return true;
            }
            return value(String.valueOf(held instanceof Number number
                    ? String.valueOf(number.intValue())
                    : held)).equals(wanted);
        }

        private static String stateName(String text) {
            int open = text.indexOf('(');
            int close = text.lastIndexOf(')');
            if (open < 0 || close < open) {
                throw new IllegalArgumentException("Unsupported permutation term: " + text);
            }
            return unquote(text.substring(open + 1, close).trim());
        }

        private static String value(String text) {
            return unquote(text.trim());
        }

        private static String unquote(String text) {
            if (text.length() >= 2 && (text.charAt(0) == '\'' || text.charAt(0) == '"')
                    && text.charAt(text.length() - 1) == text.charAt(0)) {
                return text.substring(1, text.length() - 1);
            }
            return text;
        }
    }

    // ------------------------------------------------------------------------------------------
    // Geometry
    // ------------------------------------------------------------------------------------------

    /** Bedrock cubes to a Java block model. */
    static final class Geometry {
        private static final List<String> FACES =
                List.of("north", "south", "east", "west", "up", "down");

        private Geometry() {
        }

        interface Textures {
            String javaName(String bedrockName);
        }

        /**
         * The smallest box holding every cube, as min x, y, z then max x, y, z in Bedrock's units.
         *
         * <p>What it is for is deciding how far a model has to be divided down before Java will take
         * it, which is the one thing about an entity's shape this side has to work out rather than
         * carry across.
         */
        static double[] bounds(Object geometry) {
            double[] box = {
                    Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE,
                    -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
            if (Json.get(geometry, "bones") instanceof List<?> bones) {
                for (Object bone : bones) {
                    if (!(Json.get(bone, "cubes") instanceof List<?> cubes)) {
                        continue;
                    }
                    for (Object cube : cubes) {
                        double[] origin = array(Json.get(cube, "origin"), 3);
                        double[] size = array(Json.get(cube, "size"), 3);
                        double inflate = number(Json.get(cube, "inflate"), 0);
                        for (int axis = 0; axis < 3; axis++) {
                            box[axis] = Math.min(box[axis], origin[axis] - inflate);
                            box[axis + 3] =
                                    Math.max(box[axis + 3], origin[axis] + size[axis] + inflate);
                        }
                    }
                }
            }
            for (int axis = 0; axis < 3; axis++) {
                if (box[axis] > box[axis + 3]) {
                    box[axis] = 0;
                    box[axis + 3] = 0;
                }
            }
            return box;
        }

        /** A block's model: laid in the block's own space, at the size the backend drew it. */
        static byte[] toJavaModel(
                Object geometry,
                Map<String, String> faceTextures,
                double[] translation,
                Textures textures) {
            return toJavaModel(geometry, faceTextures, translation, textures, 1, BLOCK_ORIGIN);
        }

        /** Where a Bedrock block's own origin - the middle of its bottom face - lands in a model. */
        private static final double[] BLOCK_ORIGIN = {8, 0, 8};

        /**
         * @param factor what every coordinate is divided by, for a shape Java's bounds will not take
         * @param origin where the Bedrock origin lands in the Java model's own space
         */
        static byte[] toJavaModel(
                Object geometry,
                Map<String, String> faceTextures,
                double[] translation,
                Textures textures,
                int factor,
                double[] origin) {
            return toJavaModel(geometry, faceTextures, translation, textures, factor, origin, false);
        }

        /**
         * @param mirrorX whether to write the model mirrored across its own x, which an entity's
         *                model has to be: Java draws a display through a half turn, which lands a
         *                point at (-x, y, -z), where both editions draw an entity's own geometry at
         *                (x, y, -z). Mirroring the model - its shape, which face is east and which
         *                west, and each face's texture - is what makes the two agree. A humanoid
         *                hid it, being the same both ways; a logo of words read backwards.
         */
        static byte[] toJavaModel(
                Object geometry,
                Map<String, String> faceTextures,
                double[] translation,
                Textures textures,
                int factor,
                double[] origin,
                boolean mirrorX) {
            Object description = Json.get(geometry, "description");
            double textureWidth = number(Json.get(description, "texture_width"), 16);
            double textureHeight = number(Json.get(description, "texture_height"), 16);
            Map<String, String> resolved = new LinkedHashMap<>();
            Map<String, String> slots = new LinkedHashMap<>();
            int slot = 0;
            for (String face : FACES) {
                String bedrockName = faceTextures.containsKey(face)
                        ? faceTextures.get(face)
                        : faceTextures.get("*");
                String java = bedrockName == null ? "minecraft:block/stone" : textures.javaName(bedrockName);
                String key = resolved.get(java);
                if (key == null) {
                    key = "t" + slot++;
                    resolved.put(java, key);
                }
                slots.put(face, key);
            }

            StringBuilder text = new StringBuilder("{\n  \"textures\": {\n");
            List<String> textureLines = new ArrayList<>();
            for (Map.Entry<String, String> entry : resolved.entrySet()) {
                textureLines.add("    \"" + entry.getValue() + "\": " + Json.quote(entry.getKey()));
            }
            textureLines.add("    \"particle\": \"#" + slots.get("north") + "\"");
            text.append(String.join(",\n", textureLines)).append("\n  },\n  \"elements\": [\n");

            List<String> elements = new ArrayList<>();
            if (Json.get(geometry, "bones") instanceof List<?> bones) {
                for (Object bone : bones) {
                    double[] boneRotation = array(Json.get(bone, "rotation"), 3);
                    double[] pivot = array(Json.get(bone, "pivot"), 3);
                    if (Json.get(bone, "cubes") instanceof List<?> cubes) {
                        for (Object cube : cubes) {
                            elements.add(element(cube, boneRotation, pivot, translation,
                                    textureWidth, textureHeight, slots, factor, origin, mirrorX));
                        }
                    }
                }
            }
            text.append(String.join(",\n", elements)).append("\n  ]\n}\n");
            return text.toString().getBytes(StandardCharsets.UTF_8);
        }

        private static String element(
                Object cube,
                double[] boneRotation,
                double[] pivot,
                double[] translation,
                double textureWidth,
                double textureHeight,
                Map<String, String> slots,
                int factor,
                double[] modelOrigin,
                boolean mirrorX) {
            double[] origin = array(Json.get(cube, "origin"), 3);
            double[] size = array(Json.get(cube, "size"), 3);
            double inflate = number(Json.get(cube, "inflate"), 0);
            double offsetY = translation[1] * 16.0;
            double[] from = {
                    (origin[0] - inflate) / factor + modelOrigin[0],
                    (origin[1] + offsetY - inflate) / factor + modelOrigin[1],
                    (origin[2] - inflate) / factor + modelOrigin[2]};
            double[] to = {
                    (origin[0] + size[0] + inflate) / factor + modelOrigin[0],
                    (origin[1] + size[1] + offsetY + inflate) / factor + modelOrigin[1],
                    (origin[2] + size[2] + inflate) / factor + modelOrigin[2]};
            if (mirrorX) {
                double mirroredFrom = 2 * modelOrigin[0] - to[0];
                to[0] = 2 * modelOrigin[0] - from[0];
                from[0] = mirroredFrom;
            }

            StringBuilder text = new StringBuilder("    {\n      \"from\": ")
                    .append(point(from)).append(",\n      \"to\": ").append(point(to));
            String rotation = rotation(boneRotation, pivot, offsetY, factor, modelOrigin, mirrorX);
            if (rotation != null) {
                text.append(",\n      \"rotation\": ").append(rotation);
            }
            text.append(",\n      \"faces\": {\n");
            List<String> faces = new ArrayList<>();
            Object uv = Json.get(cube, "uv");
            boolean mirror = Boolean.TRUE.equals(Json.get(cube, "mirror"));
            for (String face : FACES) {
                // Only where each cube stands is mirrored, never what is painted on it: a face
                // keeps its own texture the way round the box UV already reads it. Mirroring the
                // paint as well was tried, and turned a banner's words round while it fixed the
                // logo's - the logo's words are cubes, the banner's are texture.
                double[] rect = uv instanceof Map<?, ?> perFace
                        ? perFaceUv(perFace, face)
                        : boxUv(array(uv, 2), size, face, mirror);
                if (rect == null) {
                    continue;
                }
                faces.add("        \"" + face + "\": {\"uv\": ["
                        + trim(clampUv(rect[0] * 16.0 / textureWidth)) + ", "
                        + trim(clampUv(rect[1] * 16.0 / textureHeight)) + ", "
                        + trim(clampUv(rect[2] * 16.0 / textureWidth)) + ", "
                        + trim(clampUv(rect[3] * 16.0 / textureHeight)) + "], \"texture\": \"#"
                        + slots.get(face) + "\"}");
            }
            text.append(String.join(",\n", faces)).append("\n      }\n    }");
            return text.toString();
        }

        /**
         * A bone's rotation, as far as Java will take one.
         *
         * <p>Java allows one axis and one of five angles per element, which is enough for the only
         * rotations these packs use. Anything else is dropped rather than approximated, and the cube
         * stands unrotated: a shape that is a little wrong beats a shape somewhere else entirely.
         */
        private static String rotation(
                double[] boneRotation, double[] pivot, double offsetY, int factor,
                double[] modelOrigin, boolean mirrorX) {
            if (mirrorX) {
                // Mirrored across x, a turn about x is the same turn and one about y or z is the
                // opposite one, about a pivot mirrored with everything else.
                double[] mirroredTurn = {boneRotation[0], -boneRotation[1], -boneRotation[2]};
                double[] mirroredPivot = {-pivot[0], pivot[1], pivot[2]};
                return rotation(mirroredTurn, mirroredPivot, offsetY, factor, modelOrigin, false);
            }
            int axes = 0;
            int axis = -1;
            for (int index = 0; index < 3; index++) {
                if (Math.abs(boneRotation[index]) > 1.0e-6) {
                    axes++;
                    axis = index;
                }
            }
            if (axes != 1) {
                return null;
            }
            // Bedrock turns the opposite way about y to Java, and about x and z its rotations are
            // the negative of Java's too, which is the same handedness difference.
            double angle = -boneRotation[axis];
            double[] allowed = {-45, -22.5, 0, 22.5, 45};
            double closest = allowed[0];
            for (double candidate : allowed) {
                if (Math.abs(candidate - angle) < Math.abs(closest - angle)) {
                    closest = candidate;
                }
            }
            if (Math.abs(closest - angle) > 1.0e-6) {
                return null;
            }
            String name = axis == 0 ? "x" : axis == 1 ? "y" : "z";
            double[] origin = {
                    pivot[0] / factor + modelOrigin[0],
                    (pivot[1] + offsetY) / factor + modelOrigin[1],
                    pivot[2] / factor + modelOrigin[2]};
            return "{\"origin\": " + point(origin) + ", \"axis\": \"" + name + "\", \"angle\": "
                    + trim(closest) + "}";
        }

        private static double[] perFaceUv(Map<?, ?> perFace, String face) {
            Object entry = perFace.get(face);
            if (entry == null) {
                return null;
            }
            double[] corner = array(Json.get(entry, "uv"), 2);
            double[] size = array(Json.get(entry, "uv_size"), 2);
            return new double[] {corner[0], corner[1], corner[0] + size[0], corner[1] + size[1]};
        }

        /**
         * The patch box UV gives one face, turned the way Java reads a face.
         *
         * <p>The unwrap runs west, north, east, south with up and down above it; see the class note
         * for how that was settled and for why every side is reversed in u and the two square
         * patches in v.
         */
        private static double[] boxUv(double[] corner, double[] size, String face, boolean mirror) {
            double u = corner[0];
            double v = corner[1];
            double x = size[0];
            double y = size[1];
            double z = size[2];
            double u0;
            double u1;
            double v0;
            double v1;
            switch (face) {
                case "west" -> {
                    u0 = u;
                    u1 = u + z;
                    v0 = v + z;
                    v1 = v + z + y;
                }
                case "north" -> {
                    u0 = u + z;
                    u1 = u + z + x;
                    v0 = v + z;
                    v1 = v + z + y;
                }
                case "east" -> {
                    u0 = u + z + x;
                    u1 = u + z + x + z;
                    v0 = v + z;
                    v1 = v + z + y;
                }
                case "south" -> {
                    u0 = u + z + x + z;
                    u1 = u + z + x + z + x;
                    v0 = v + z;
                    v1 = v + z + y;
                }
                case "up" -> {
                    u0 = u + z;
                    u1 = u + z + x;
                    v0 = v;
                    v1 = v + z;
                }
                case "down" -> {
                    u0 = u + z + x;
                    u1 = u + z + x + x;
                    v0 = v;
                    v1 = v + z;
                }
                default -> {
                    return null;
                }
            }
            boolean side = !face.equals("up") && !face.equals("down");
            boolean flipU = side ? SIDE_U_REVERSED : false;
            boolean flipV = side ? false : UP_DOWN_V_REVERSED;
            if (mirror && side) {
                flipU = !flipU;
            }
            return new double[] {
                    flipU ? u1 : u0,
                    flipV ? v1 : v0,
                    flipU ? u0 : u1,
                    flipV ? v0 : v1};
        }

        /**
         * A texture coordinate held inside the texture.
         *
         * <p>Bedrock lets a cube's uv run off its own texture and repeats what is there; Java puts
         * every texture in one atlas, where running off the edge samples whichever sprite happens to
         * be next to it. Clamping stretches the last row of pixels along that face instead, which is
         * wrong in a way nobody can see and is what the faces this happens to - the top and bottom
         * edges of a flat panel - would have shown anyway.
         */
        private static double clampUv(double value) {
            return Math.min(16.0, Math.max(0.0, value));
        }

        private static String point(double[] values) {
            return "[" + trim(values[0]) + ", " + trim(values[1]) + ", " + trim(values[2]) + "]";
        }

        private static String trim(double value) {
            double rounded = Math.round(value * 10000.0) / 10000.0;
            if (rounded == Math.rint(rounded)) {
                return String.valueOf((long) rounded);
            }
            return String.valueOf(rounded);
        }

        private static double[] array(Object value, int length) {
            double[] result = new double[length];
            if (value instanceof List<?> entries) {
                for (int index = 0; index < Math.min(length, entries.size()); index++) {
                    if (entries.get(index) instanceof Number number) {
                        result[index] = number.doubleValue();
                    }
                }
            }
            return result;
        }

        private static double number(Object value, double fallback) {
            return value instanceof Number number ? number.doubleValue() : fallback;
        }
    }

    // ------------------------------------------------------------------------------------------
    // Java block states
    // ------------------------------------------------------------------------------------------

    /** The official block report, read for what it alone says: which id each Java state has. */
    static final class JavaBlockStates {
        record State(int id, String key) {
        }

        /** A block, its states, and the one the report marks default, or -1 if it marks none. */
        record Block(String name, List<State> states, int defaultId) {
        }

        private JavaBlockStates() {
        }

        static Map<String, Block> read(String json) {
            Map<String, Block> blocks = new LinkedHashMap<>();
            Object parsed = Json.parse(json);
            if (!(parsed instanceof Map<?, ?> entries)) {
                throw new IllegalArgumentException("The block report is not an object");
            }
            for (Map.Entry<?, ?> entry : entries.entrySet()) {
                String name = String.valueOf(entry.getKey());
                List<State> states = new ArrayList<>();
                int defaultId = -1;
                if (Json.get(entry.getValue(), "states") instanceof List<?> declared) {
                    for (Object state : declared) {
                        int id = (int) ((Number) Json.get(state, "id")).doubleValue();
                        states.add(new State(id, key(Json.get(state, "properties"))));
                        if (Boolean.TRUE.equals(Json.get(state, "default"))) {
                            defaultId = id;
                        }
                    }
                }
                blocks.put(name, new Block(name, states, defaultId));
            }
            return blocks;
        }

        /** The variant key a blockstate file uses: every property, sorted, {@code name=value}. */
        private static String key(Object properties) {
            if (!(properties instanceof Map<?, ?> entries) || entries.isEmpty()) {
                return "";
            }
            Map<String, String> sorted = new TreeMap<>();
            for (Map.Entry<?, ?> entry : entries.entrySet()) {
                sorted.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
            }
            List<String> parts = new ArrayList<>();
            sorted.forEach((name, value) -> parts.add(name + "=" + value));
            return String.join(",", parts);
        }
    }

    /** The Java block states a model may be hung on, handed out one at a time. */
    static final class HostPool {
        record State(String host, String variantKey, int id, boolean whole) {
        }

        private final List<State> free;
        private final int spare;
        private int next;

        private HostPool(List<State> free, int spare) {
            this.free = free;
            this.spare = spare;
        }

        /** How many of the pool are spare states of a block that keeps its vanilla appearance. */
        int spare() {
            return spare;
        }

        static HostPool build(
                List<String> hosts,
                List<String> wholeHosts,
                Map<String, JavaBlockStates.Block> javaBlocks,
                Set<Integer> reserved,
                Set<String> multipart) {
            Set<String> whole = new LinkedHashSet<>(wholeHosts);
            List<State> free = new ArrayList<>();
            for (String host : new LinkedHashSet<>(hosts)) {
                if (whole.contains(host)) {
                    // Named both ways: taking it whole subsumes taking its spare states, and
                    // allocating from both pools would hand the same state out twice.
                    continue;
                }
                if (multipart.contains(host)) {
                    throw new IllegalArgumentException("Vanilla writes " + host
                            + " as multipart, so a state cannot be singled out of it. Use"
                            + " --host-all if this world holds none of them.");
                }
                for (JavaBlockStates.State state : states(javaBlocks, host)) {
                    if (!reserved.contains(state.id())) {
                        free.add(new State(host, host + "#" + state.key(), state.id(), false));
                    }
                }
            }
            int spare = free.size();
            for (String host : whole) {
                for (JavaBlockStates.State state : states(javaBlocks, host)) {
                    free.add(new State(host, host + "#" + state.key(), state.id(), true));
                }
            }
            return new HostPool(free, spare);
        }

        /** Every state of one host that could carry a model at all. */
        private static List<JavaBlockStates.State> states(
                Map<String, JavaBlockStates.Block> javaBlocks, String host) {
            JavaBlockStates.Block block = javaBlocks.get(host);
            if (block == null) {
                throw new IllegalArgumentException("The block report has no " + host);
            }
            List<JavaBlockStates.State> usable = new ArrayList<>();
            for (JavaBlockStates.State state : block.states()) {
                // A waterlogged host would put water in the block, which no model says otherwise.
                if (!state.key().contains("waterlogged=true")) {
                    usable.add(state);
                }
            }
            return usable;
        }

        int size() {
            return free.size();
        }

        State take() {
            if (next >= free.size()) {
                throw new IllegalStateException("Every free Java block state has been used");
            }
            return free.get(next++);
        }
    }

    // ------------------------------------------------------------------------------------------
    // A small JSON reader and writer, so this needs nothing outside the JDK
    // ------------------------------------------------------------------------------------------

    /** Enough JSON to read a pack and write a model. Objects are maps, arrays lists, numbers doubles. */
    static final class Json {
        private final String text;
        private int cursor;

        private Json(String text) {
            this.text = text;
        }

        static Object parse(String text) {
            Json reader = new Json(text);
            reader.skipSpace();
            Object value = reader.value();
            reader.skipSpace();
            return value;
        }

        static Object get(Object holder, String name) {
            return holder instanceof Map<?, ?> map ? map.get(name) : null;
        }

        static String quote(String value) {
            StringBuilder text = new StringBuilder("\"");
            for (char character : value.toCharArray()) {
                switch (character) {
                    case '"' -> text.append("\\\"");
                    case '\\' -> text.append("\\\\");
                    case '\n' -> text.append("\\n");
                    case '\r' -> text.append("\\r");
                    case '\t' -> text.append("\\t");
                    default -> {
                        if (character < 0x20) {
                            text.append(String.format("\\u%04x", (int) character));
                        } else {
                            text.append(character);
                        }
                    }
                }
            }
            return text.append('"').toString();
        }

        static String write(Object value) {
            if (value == null) {
                return "null";
            }
            if (value instanceof String string) {
                return quote(string);
            }
            if (value instanceof Boolean flag) {
                return String.valueOf(flag);
            }
            if (value instanceof Number number) {
                double raw = number.doubleValue();
                return raw == Math.rint(raw) ? String.valueOf((long) raw) : String.valueOf(raw);
            }
            if (value instanceof List<?> entries) {
                List<String> parts = new ArrayList<>();
                for (Object entry : entries) {
                    parts.add(write(entry));
                }
                return "[" + String.join(", ", parts) + "]";
            }
            if (value instanceof Map<?, ?> entries) {
                List<String> parts = new ArrayList<>();
                for (Map.Entry<?, ?> entry : entries.entrySet()) {
                    parts.add(quote(String.valueOf(entry.getKey())) + ": " + write(entry.getValue()));
                }
                return "{" + String.join(", ", parts) + "}";
            }
            throw new IllegalArgumentException("Cannot write " + value.getClass());
        }

        private Object value() {
            char character = text.charAt(cursor);
            return switch (character) {
                case '{' -> object();
                case '[' -> array();
                case '"' -> string();
                case 't' -> literal("true", Boolean.TRUE);
                case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null);
                default -> number();
            };
        }

        private Object literal(String word, Object value) {
            if (!text.startsWith(word, cursor)) {
                throw new IllegalArgumentException("Bad JSON at " + cursor);
            }
            cursor += word.length();
            return value;
        }

        private Map<String, Object> object() {
            Map<String, Object> values = new LinkedHashMap<>();
            cursor++;
            skipSpace();
            if (text.charAt(cursor) == '}') {
                cursor++;
                return values;
            }
            while (true) {
                skipSpace();
                String name = string();
                skipSpace();
                expect(':');
                skipSpace();
                values.put(name, value());
                skipSpace();
                char character = text.charAt(cursor++);
                if (character == '}') {
                    return values;
                }
                if (character != ',') {
                    throw new IllegalArgumentException("Bad JSON object at " + cursor);
                }
            }
        }

        private List<Object> array() {
            List<Object> values = new ArrayList<>();
            cursor++;
            skipSpace();
            if (text.charAt(cursor) == ']') {
                cursor++;
                return values;
            }
            while (true) {
                skipSpace();
                values.add(value());
                skipSpace();
                char character = text.charAt(cursor++);
                if (character == ']') {
                    return values;
                }
                if (character != ',') {
                    throw new IllegalArgumentException("Bad JSON array at " + cursor);
                }
            }
        }

        private String string() {
            expect('"');
            StringBuilder value = new StringBuilder();
            while (true) {
                char character = text.charAt(cursor++);
                if (character == '"') {
                    return value.toString();
                }
                if (character != '\\') {
                    value.append(character);
                    continue;
                }
                char escape = text.charAt(cursor++);
                switch (escape) {
                    case '"' -> value.append('"');
                    case '\\' -> value.append('\\');
                    case '/' -> value.append('/');
                    case 'b' -> value.append('\b');
                    case 'f' -> value.append('\f');
                    case 'n' -> value.append('\n');
                    case 'r' -> value.append('\r');
                    case 't' -> value.append('\t');
                    case 'u' -> {
                        value.append((char) Integer.parseInt(text.substring(cursor, cursor + 4), 16));
                        cursor += 4;
                    }
                    default -> throw new IllegalArgumentException("Bad escape at " + cursor);
                }
            }
        }

        private Double number() {
            int start = cursor;
            while (cursor < text.length() && "+-.eE0123456789".indexOf(text.charAt(cursor)) >= 0) {
                cursor++;
            }
            return Double.valueOf(text.substring(start, cursor));
        }

        private void expect(char character) {
            if (text.charAt(cursor) != character) {
                throw new IllegalArgumentException(
                        "Expected " + character + " at " + cursor + " but found " + text.charAt(cursor));
            }
            cursor++;
        }

        private void skipSpace() {
            while (cursor < text.length() && Character.isWhitespace(text.charAt(cursor))) {
                cursor++;
            }
        }
    }

}
