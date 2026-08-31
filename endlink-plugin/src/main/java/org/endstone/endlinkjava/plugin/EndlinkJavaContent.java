/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.endstone.endlinkjava.protocol.latest.Java776Font;
import org.endstone.endlinkjava.protocol.latest.Java776TextRows;

/**
 * What an operator says a backend's own content should look like to a Java player.
 *
 * <p>Two directories under the plugin's data folder, both made on first run.
 *
 * <ul>
 *   <li>{@code mappings/} holds any number of {@code .properties} files: one {@code key = value} a
 *       line, naming one of the backend's identifiers and what a Java client should draw for it.
 *       Every file is read and later files win, so an operator can keep one file per backend. The
 *       identifiers are written plainly - nothing is escaped, and {@link #read} says why the
 *       properties format could not be used to read them.</li>
 *   <li>{@code packs/} holds {@code pack.properties}, which points a Java client at a resource pack
 *       of the <em>operator's</em> own, on top of the one EndlinkJava ships. Java's packet takes a URL
 *       the client fetches for itself, so that one is hosted by the operator and this only carries
 *       the address.</li>
 * </ul>
 *
 * <p>Nothing here is required. With no files at all every custom thing still draws, as the
 * placeholder its kind defaults to; the mappings are what make it draw <em>correctly</em>.
 *
 * <p>The format is this project's own. A pack plus a mapping an operator writes is the right shape
 * for the problem and that shape is not anyone's property, but no key name, no value syntax and no
 * default is taken from another implementation.
 */
final class EndlinkJavaContent {
    static final String MAPPINGS_DIRECTORY = "mappings";
    static final String PACKS_DIRECTORY = "packs";
    static final String PACK_FILE = "pack.properties";

    /** How many mapping entries are read before the rest of a file is ignored. */
    private static final int MAX_ENTRIES = 65_536;

    /** How many mapping files are read. */
    private static final int MAX_FILES = 64;

    /** Bytes of one mapping file, over which it is refused rather than loaded. */
    private static final long MAX_FILE_BYTES = 4L * 1024 * 1024;

    /** What a Java client is told to draw where the backend has something of its own. */
    record Appearance(String value) {
        Appearance {
            value = Objects.requireNonNull(value, "value").trim();
        }
    }

    /**
     * How an entity with no Java counterpart is stood in for.
     *
     * <p>{@link #TEXT} is Java's text display, which is what floating text is on Java: no body, the
     * words themselves drawn in the world. {@link #DISPLAY} is Java's item display carrying a model
     * out of the operator's own pack, which is the only way a backend's own statue, prop or
     * shopkeeper is drawn as itself rather than as a stand-in. {@link #ENTITY} is an ordinary entity
     * with the backend's name tag over it. {@link #HIDDEN} draws nothing, which an operator may want
     * for a marker entity that is invisible on Bedrock too and means nothing to a player.
     */
    enum EntityKind { TEXT, DISPLAY, ENTITY, HIDDEN }

    /** An operator's choice for one of the backend's entity kinds. */
    record EntityAppearance(EntityKind kind, String javaEntityId) {
    }

    /** The resource pack an operator hosts, or empty when none is configured. */
    record ResourcePack(String url, String sha1, boolean required, String prompt) {
    }

    private final Map<String, Appearance> blocks;
    private final Map<String, Appearance> items;
    private final Map<String, String> itemModels;
    private final Map<String, EntityAppearance> entities;
    private final Map<String, String> entityModels;
    private final Map<String, Float> entityScales;
    private final Map<String, float[]> entityHitboxes;
    private final Map<String, String> blockModels;
    private final Map<String, Integer> blockYaws;
    private final String defaultBlock;
    private final String defaultItem;
    private final String defaultEntity;
    private final ResourcePack resourcePack;
    private final List<String> notes;

    private EndlinkJavaContent(
            Map<String, Appearance> blocks,
            Map<String, Appearance> items,
            Map<String, String> itemModels,
            Map<String, EntityAppearance> entities,
            Map<String, String> entityModels,
            Map<String, Float> entityScales,
            Map<String, float[]> entityHitboxes,
            Map<String, String> blockModels,
            Map<String, Integer> blockYaws,
            String defaultBlock,
            String defaultItem,
            String defaultEntity,
            ResourcePack resourcePack,
            List<String> notes) {
        this.blocks = blocks;
        this.items = items;
        this.itemModels = itemModels;
        this.entities = entities;
        this.entityModels = entityModels;
        this.entityScales = entityScales;
        this.entityHitboxes = entityHitboxes;
        this.blockModels = blockModels;
        this.blockYaws = blockYaws;
        this.defaultBlock = defaultBlock;
        this.defaultItem = defaultItem;
        this.defaultEntity = defaultEntity;
        this.resourcePack = resourcePack;
        this.notes = notes;
    }

    /**
     * A full solid cube, because a custom block is usually one a player cannot walk through.
     *
     * <p>Being wrong about the shape costs a player a block that looks unlike itself. Drawing nothing
     * costs them a plaza. The first is the cheaper mistake, so the default errs towards solid.
     */
    static final String DEFAULT_BLOCK = "minecraft:stone";

    /** Something a player can hold and read a name off, which is all a placeholder item has to be. */
    static final String DEFAULT_ITEM = "minecraft:paper";

    /** Person-shaped, still, and silent: what an NPC of an unknown kind is best drawn as. */
    static final String DEFAULT_ENTITY = "minecraft:armor_stand";

    /** Nothing configured: every placeholder is the default for its kind. */
    static EndlinkJavaContent empty() {
        return new EndlinkJavaContent(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(), Map.of(), Map.of(),
                DEFAULT_BLOCK, DEFAULT_ITEM, DEFAULT_ENTITY, null, List.of());
    }

    /**
     * What the plugin read on enable, which every session then uses.
     *
     * <p>Held here rather than passed down because it is one immutable snapshot of one directory,
     * read once for the whole plugin, and threading it through the listener, the client session and
     * the play session would put a parameter in five constructors to say the same thing five times.
     * The same reason {@link BedrockBlockMapping} caches statically.
     */
    private static volatile EndlinkJavaContent active = empty();

    /** What the operator configured, or the defaults when nothing has been installed. */
    static EndlinkJavaContent active() {
        return active;
    }

    /** Reads the directories and makes what is in them the configuration every session sees. */
    static EndlinkJavaContent install(Path dataFolder) {
        EndlinkJavaContent loaded = load(Objects.requireNonNull(dataFolder, "dataFolder"));
        active = loaded;
        return loaded;
    }

    /** Puts the defaults back, which a plugin disable and a test both need. */
    static void uninstall() {
        active = empty();
        shipped = null;
        served = List.of();
    }

    /**
     * The pack EndlinkJava ships, and where a client is told to fetch it from.
     *
     * <p>Not the operator's - theirs is {@link #resourcePack()} and is pushed on top of this. This
     * one carries the fonts that draw a second line of text, which no client can do without, so it
     * is pushed to everyone and is required unless an operator turns the requirement off.
     */
    record ShippedPack(java.util.UUID id, String url, String sha1, boolean required) {
    }

    private static volatile ShippedPack shipped;

    /** The shipped pack, or null when nothing is serving it and no address was configured. */
    static ShippedPack shipped() {
        return shipped;
    }

    /**
     * A pack of the operator's own that EndlinkJava is serving, alongside the one it ships.
     *
     * <p>Distinct from {@link ResourcePack}, which an operator hosts themselves and which this side
     * only carries the address of. This one is a file in {@code packs/}, read once on enable, held
     * in memory and answered from the same socket the shipped pack is - so a server whose own
     * content needs a Java pack needs no web server, no upload and no second address.
     */
    record ServedPack(java.util.UUID id, String fileName, String url, String sha1) {
    }

    private static volatile List<ServedPack> served = List.of();

    /** The operator's own packs this side is serving, in the order they are pushed. */
    static List<ServedPack> served() {
        return served;
    }

    /** Records where each of the operator's own packs can be fetched, once something serves them. */
    static void publishServed(List<ServedPack> packs) {
        served = packs == null ? List.of() : List.copyOf(packs);
    }

    /** One file out of {@code packs/}, with the hash that will name both its address and its version. */
    record LoadedPack(String fileName, byte[] bytes, String sha1) {
    }

    /** The most one of the operator's own packs may be, over which it is refused rather than held. */
    private static final long MAX_PACK_BYTES = 32L * 1024 * 1024;

    /** The most every pack together may be, because all of them are held in memory at once. */
    private static final long MAX_PACKS_BYTES = 96L * 1024 * 1024;

    /** How many of the operator's own packs are read. */
    private static final int MAX_PACKS = 16;

    /**
     * Every {@code .zip} in {@code packs/} except the one EndlinkJava writes there itself.
     *
     * <p>Read in name order, which is the order they are pushed to a client and therefore the order
     * they override one another in: a client applies packs bottom to top, so a later file wins.
     *
     * <p>A pack that cannot be read is noted and stepped over. This is presentation: none of it may
     * be able to stop a player joining.
     */
    static List<LoadedPack> readServedPacks(Path dataFolder, List<String> notes) {
        Path directory = dataFolder.resolve(PACKS_DIRECTORY);
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        List<Path> files;
        try (Stream<Path> listing = Files.list(directory)) {
            files = listing.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".zip"))
                    .filter(path -> !path.getFileName().toString().equals(SHIPPED_PACK_FILE))
                    .sorted()
                    .limit(MAX_PACKS)
                    .toList();
        } catch (IOException exception) {
            note(notes, "could not list " + PACKS_DIRECTORY + ": " + exception);
            return List.of();
        }
        List<LoadedPack> loaded = new ArrayList<>();
        long total = 0;
        for (Path file : files) {
            String name = file.getFileName().toString();
            try {
                long size = Files.size(file);
                if (size > MAX_PACK_BYTES) {
                    note(notes, name + " is larger than " + MAX_PACK_BYTES + " bytes and was not served");
                    continue;
                }
                if (total + size > MAX_PACKS_BYTES) {
                    note(notes, name + " would take the packs over " + MAX_PACKS_BYTES + " bytes in"
                            + " all and was not served");
                    continue;
                }
                byte[] bytes = Files.readAllBytes(file);
                total += bytes.length;
                loaded.add(new LoadedPack(name, bytes,
                        HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes))));
            } catch (IOException | RuntimeException | NoSuchAlgorithmException exception) {
                note(notes, "could not read " + name + ": " + exception);
            }
        }
        return List.copyOf(loaded);
    }

    /** Records where the shipped pack can be fetched, once something is actually serving it. */
    static void publishShipped(String url, String sha1, boolean required) {
        if (url == null || url.isBlank() || sha1 == null || sha1.isBlank()) {
            shipped = null;
            return;
        }
        // Named after the hash, so a rebuilt pack is a different pack to the client rather than the
        // same one it thinks it already has.
        shipped = new ShippedPack(
                java.util.UUID.nameUUIDFromBytes(("endlinkjava:shipped:" + sha1)
                        .getBytes(StandardCharsets.UTF_8)),
                url,
                sha1,
                required);
    }

    /**
     * Creates both directories if they are absent and reads whatever is in them.
     *
     * <p>A directory that cannot be made, a file that cannot be read and a line that means nothing
     * are each noted and stepped over. This is presentation: none of it may be able to stop a player
     * joining.
     */
    static EndlinkJavaContent load(Path dataFolder) {
        List<String> notes = new ArrayList<>();
        Path mappings = dataFolder.resolve(MAPPINGS_DIRECTORY);
        Path packs = dataFolder.resolve(PACKS_DIRECTORY);
        materialize(mappings, "mappings-README.txt", notes);
        materialize(packs, "packs-README.txt", notes);

        Map<String, Appearance> blocks = new HashMap<>();
        Map<String, Appearance> items = new HashMap<>();
        Map<String, String> itemModels = new HashMap<>();
        Map<String, EntityAppearance> entities = new HashMap<>();
        Map<String, String> entityModels = new HashMap<>();
        Map<String, Float> entityScales = new HashMap<>();
        Map<String, float[]> entityHitboxes = new HashMap<>();
        Map<String, String> blockModels = new HashMap<>();
        Map<String, Integer> blockYaws = new HashMap<>();
        String defaultBlock = DEFAULT_BLOCK;
        String defaultItem = DEFAULT_ITEM;
        String defaultEntity = DEFAULT_ENTITY;

        for (Path file : mappingFiles(mappings, notes)) {
            Map<String, String> values = read(file, notes);
            if (values == null) {
                continue;
            }
            for (Map.Entry<String, String> entry : values.entrySet()) {
                String value = entry.getValue();
                if (value.isEmpty()) {
                    continue;
                }
                String name = entry.getKey();
                if (name.startsWith("block.")) {
                    blocks.put(name.substring("block.".length()), new Appearance(value));
                } else if (name.startsWith("item-model.")) {
                    itemModels.put(name.substring("item-model.".length()), value);
                } else if (name.startsWith("entity-model.")) {
                    entityModels.put(name.substring("entity-model.".length()), value);
                } else if (name.startsWith("entity-scale.")) {
                    Float scale = positiveFloat(value);
                    if (scale == null) {
                        note(notes, file.getFileName() + " gives " + name
                                + " the unreadable scale " + value);
                    } else {
                        entityScales.put(name.substring("entity-scale.".length()), scale);
                    }
                } else if (name.startsWith("block-model.")) {
                    blockModels.put(name.substring("block-model.".length()), value);
                } else if (name.startsWith("block-yaw.")) {
                    Integer yaw = wholeTurn(value);
                    if (yaw == null) {
                        note(notes, file.getFileName() + " gives " + name
                                + " the unreadable turn " + value);
                    } else {
                        blockYaws.put(name.substring("block-yaw.".length()), yaw);
                    }
                } else if (name.startsWith("entity-hitbox.")) {
                    float[] box = hitbox(value);
                    if (box == null) {
                        note(notes, file.getFileName() + " gives " + name
                                + " the unreadable hitbox " + value);
                    } else {
                        entityHitboxes.put(name.substring("entity-hitbox.".length()), box);
                    }
                } else if (name.startsWith("item.")) {
                    items.put(name.substring("item.".length()), new Appearance(value));
                } else if (name.startsWith("entity.")) {
                    EntityAppearance appearance = entityAppearance(value);
                    if (appearance == null) {
                        note(notes, file.getFileName() + " gives " + name + " the unreadable value "
                                + value);
                    } else {
                        entities.put(name.substring("entity.".length()), appearance);
                    }
                } else if (name.equals("default.block")) {
                    defaultBlock = value;
                } else if (name.equals("default.item")) {
                    defaultItem = value;
                } else if (name.equals("default.entity")) {
                    defaultEntity = value;
                } else {
                    note(notes, file.getFileName() + " has the unknown key " + name);
                }
            }
        }
        return new EndlinkJavaContent(
                Map.copyOf(blocks), Map.copyOf(items), Map.copyOf(itemModels), Map.copyOf(entities),
                Map.copyOf(entityModels), Map.copyOf(entityScales), Map.copyOf(entityHitboxes),
                Map.copyOf(blockModels), Map.copyOf(blockYaws),
                defaultBlock, defaultItem, defaultEntity,
                readResourcePack(packs.resolve(PACK_FILE), notes),
                List.copyOf(notes));
    }

    /** A scale an operator wrote, or null when it is not a number a model can be drawn at. */
    private static Float positiveFloat(String value) {
        try {
            float parsed = Float.parseFloat(value);
            return Float.isFinite(parsed) && parsed > 0 && parsed <= 64 ? parsed : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static EntityAppearance entityAppearance(String value) {
        String lowered = value.toLowerCase(Locale.ROOT);
        if (lowered.equals("text")) {
            return new EntityAppearance(EntityKind.TEXT, null);
        }
        if (lowered.equals("display")) {
            return new EntityAppearance(EntityKind.DISPLAY, null);
        }
        if (lowered.equals("hidden") || lowered.equals("none")) {
            return new EntityAppearance(EntityKind.HIDDEN, null);
        }
        return value.indexOf(':') > 0 ? new EntityAppearance(EntityKind.ENTITY, value) : null;
    }

    private static ResourcePack readResourcePack(Path file, List<String> notes) {
        Map<String, String> values = Files.isRegularFile(file) ? read(file, notes) : null;
        if (values == null) {
            return null;
        }
        String url = values.getOrDefault("url", "");
        if (url.isEmpty()) {
            return null;
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            note(notes, "the resource pack URL is not http or https and was ignored");
            return null;
        }
        String sha1 = values.getOrDefault("sha1", "").toLowerCase(Locale.ROOT);
        if (!sha1.isEmpty() && !sha1.matches("[0-9a-f]{40}")) {
            note(notes, "the resource pack SHA-1 is not forty hex characters and was ignored");
            sha1 = "";
        }
        String prompt = values.getOrDefault("prompt", "");
        return new ResourcePack(
                url,
                sha1,
                Boolean.parseBoolean(values.getOrDefault("required", "false")),
                prompt.isEmpty() ? null : prompt);
    }

    private static List<Path> mappingFiles(Path directory, List<String> notes) {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".properties"))
                    .sorted()
                    .limit(MAX_FILES)
                    .toList();
        } catch (IOException exception) {
            note(notes, "could not list " + directory.getFileName() + ": " + exception);
            return List.of();
        }
    }

    /**
     * Reads one configuration file: {@code key = value} a line at a time, comments and blanks
     * skipped.
     *
     * <p><b>Written here rather than handed to {@link java.util.Properties}, which cannot read this
     * format.</b> Every key in a mapping file contains a colon, because every key names a Bedrock
     * identifier, and a properties file treats a colon as the separator - so
     * {@code block.decor:beam = minecraft:oak_fence} parses as the key {@code block.decor} and
     * everything after it as one value. A block state makes it worse: it contains an equals sign
     * too. The properties format wants both escaped with backslashes, which would mean an operator
     * writing {@code block.decor\:beam[decor\:facing\=1]} to name something they think of as
     * {@code decor:beam[decor:facing=1]}, and getting silence rather than an error when they do not.
     *
     * <p>So the separator here is the first equals sign <em>outside</em> a bracket, and there are no
     * escapes at all. What an operator writes is what the file means.
     */
    private static Map<String, String> read(Path file, List<String> notes) {
        try {
            if (Files.size(file) > MAX_FILE_BYTES) {
                note(notes, file.getFileName() + " is larger than " + MAX_FILE_BYTES + " bytes");
                return null;
            }
            Map<String, String> values = new LinkedHashMap<>();
            int lineNumber = 0;
            for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                lineNumber++;
                String line = raw.trim();
                if (line.isEmpty() || line.charAt(0) == '#' || line.charAt(0) == '!') {
                    continue;
                }
                if (values.size() >= MAX_ENTRIES) {
                    note(notes, file.getFileName() + " holds more than " + MAX_ENTRIES + " entries");
                    break;
                }
                int separator = separatorIn(line);
                if (separator < 0) {
                    note(notes, file.getFileName() + " line " + lineNumber + " has no value");
                    continue;
                }
                values.put(
                        line.substring(0, separator).trim(),
                        line.substring(separator + 1).trim());
            }
            return values;
        } catch (IOException | RuntimeException exception) {
            note(notes, "could not read " + file.getFileName() + ": " + exception);
            return null;
        }
    }

    /** The first equals sign that is not inside a block state's brackets, or -1 for none. */
    private static int separatorIn(String line) {
        int depth = 0;
        for (int index = 0; index < line.length(); index++) {
            char character = line.charAt(index);
            if (character == '[') {
                depth++;
            } else if (character == ']') {
                depth = Math.max(0, depth - 1);
            } else if (character == '=' && depth == 0) {
                return index;
            }
        }
        return -1;
    }

    /** Creates a directory and drops the note in it that says what it is for. */
    private static void materialize(Path directory, String readme, List<String> notes) {
        try {
            Files.createDirectories(directory);
            Path help = directory.resolve("README.txt");
            if (Files.notExists(help)) {
                try (InputStream template =
                             EndlinkJavaContent.class.getResourceAsStream("/" + readme)) {
                    if (template != null) {
                        Files.copy(template, help);
                    }
                }
            }
        } catch (IOException exception) {
            note(notes, "could not prepare " + directory.getFileName() + ": " + exception);
        }
    }

    private static void note(List<String> notes, String detail) {
        if (notes.size() < 32) {
            notes.add(detail);
        }
    }

    /**
     * What to draw for one of the backend's blocks.
     *
     * <p>A state of its own beats the block as a whole, so an operator can give one facing of a beam
     * its own answer without writing out the other fifteen.
     */
    Appearance block(String identifier, String stateDescription) {
        Appearance exact = stateDescription == null ? null : blocks.get(stateDescription);
        if (exact != null) {
            return exact;
        }
        Appearance named = blocks.get(identifier);
        return named != null ? named : new Appearance(defaultBlock);
    }

    /**
     * The item model a pack supplies for one of the backend's blocks, or null for none.
     *
     * <p>A block with one of these is not drawn by the state {@link #block} names at all: that state
     * is there to be walked into and nothing else, and the shape a player sees is an item display
     * carrying this model. A state of its own beats the block as a whole, exactly as it does there.
     */
    String blockModel(String identifier, String stateDescription) {
        String exact = stateDescription == null ? null : blockModels.get(stateDescription);
        return exact != null ? exact : blockModels.get(identifier);
    }

    /**
     * How far about the vertical that model is turned, which is zero unless the mapping says.
     *
     * <p>It rides on the display rather than in the model because Java lets an element turn about
     * one axis by one of five angles, and the four a block faces are not among them.
     */
    int blockYaw(String identifier, String stateDescription) {
        Integer exact = stateDescription == null ? null : blockYaws.get(stateDescription);
        if (exact != null) {
            return exact;
        }
        Integer named = blockYaws.get(identifier);
        return named == null ? 0 : named;
    }

    /** A turn an operator wrote, or null when it is not one a display can be given. */
    private static Integer wholeTurn(String value) {
        try {
            int parsed = Integer.parseInt(value.trim());
            return parsed >= -360 && parsed <= 360 ? Math.floorMod(parsed, 360) : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /** How many of the backend's blocks have a model, which is zero for most backends. */
    int blockModelCount() {
        return blockModels.size();
    }

    /** What to draw for one of the backend's items. */
    Appearance item(String identifier) {
        Appearance named = items.get(identifier);
        return named != null ? named : new Appearance(defaultItem);
    }

    /** The item model a pack supplies for one of the backend's items, or null for none. */
    String itemModel(String identifier) {
        return itemModels.get(identifier);
    }

    /** The item model a pack supplies for one of the backend's entities, or null for none. */
    String entityModel(String identifier) {
        return entityModels.get(identifier);
    }

    /**
     * How large one of the backend's entities is drawn, which is one because nothing said otherwise.
     *
     * <p>A pack's model is written in Java's own element bounds, which stop at two blocks across. A
     * backend's entity is often larger than that, so the generated model is the shape divided down
     * and this is what multiplies it back.
     */
    float entityScale(String identifier) {
        Float scale = entityScales.get(identifier);
        return scale == null ? 1.0f : scale;
    }

    /**
     * How wide and how tall a player may point at one of the backend's entities, or null for none.
     *
     * <p>A display entity has no interaction shape at all, so this is the only thing that says how
     * big the box beside it should be. It is the model's own footprint and height, written by the
     * converter, so the box is the shape the player can see rather than a guess at it.
     */
    float[] entityHitbox(String identifier) {
        float[] box = entityHitboxes.get(identifier);
        return box == null ? null : new float[] {box[0], box[1]};
    }

    /** {@code width height}, or {@code width}x{@code height}, in blocks. */
    private static float[] hitbox(String value) {
        String[] parts = value.split("[\sx*,]+");
        if (parts.length != 2) {
            return null;
        }
        Float width = positiveFloat(parts[0]);
        Float height = positiveFloat(parts[1]);
        return width == null || height == null ? null : new float[] {width, height};
    }

    /** What to stand in for one of the backend's entities, or null when the operator said nothing. */
    EntityAppearance entity(String identifier) {
        return entities.get(identifier);
    }

    /** The block every unconfigured custom block is drawn as. */
    String defaultBlock() {
        return defaultBlock;
    }

    /** The item every unconfigured custom item is drawn as. */
    String defaultItem() {
        return defaultItem;
    }

    /** The entity every unconfigured stand-in is drawn as. */
    String defaultEntity() {
        return defaultEntity;
    }

    /** The pack an operator hosts, or null when none is configured. */
    Optional<ResourcePack> resourcePack() {
        return Optional.ofNullable(resourcePack);
    }

    /** Whether an operator has configured anything at all. */
    boolean isEmpty() {
        return blocks.isEmpty() && items.isEmpty() && itemModels.isEmpty() && entities.isEmpty()
                && entityModels.isEmpty() && resourcePack == null;
    }

    /** How many identifiers are named, for the line the plugin logs on enable. */
    String summary() {
        return blocks.size() + " blocks, " + items.size() + " items, " + entities.size()
                + " entities"
                + (resourcePack == null ? ", no resource pack" : ", a resource pack");
    }

    /** What could not be read, bounded, for the log. */
    List<String> notes() {
        return notes;
    }

    /** What the generated pack is called on disk, and in the log line that names its hash. */
    static final String SHIPPED_PACK_FILE = "endlinkjava.zip";

    /**
     * Writes the pack that lets a Java client draw more than one line where it draws one.
     *
     * <p>Generated rather than shipped, from the same font facts the measuring uses, so the two
     * cannot drift apart: a pack whose glyph cells disagreed with the widths this side measures
     * would put every row a few pixels off centre and nothing would say why.
     *
     * <p>Written into {@code packs/} and left there. <b>Nothing serves it</b> - Java fetches a pack
     * from a URL itself and this side opens no socket - so an operator puts it somewhere their
     * players can reach and names it in {@code pack.properties}. The SHA-1 is logged beside it
     * because that file wants one and working it out by hand is a step nobody should have to take.
     *
     * @return the pack and its hash, or null when it could not be built
     */
    static BuiltPack writePack(Path dataFolder, Java776Font font, List<String> notes) {
        Path file = dataFolder.resolve(PACKS_DIRECTORY).resolve(SHIPPED_PACK_FILE);
        try {
            Map<String, byte[]> files = Java776TextRows.packFiles(font);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
                for (Map.Entry<String, byte[]> entry : files.entrySet()) {
                    ZipEntry zipped = new ZipEntry(entry.getKey());
                    // A fixed time, so the same font facts always produce the same bytes and the
                    // same SHA-1 - which is the whole point of putting one in pack.properties.
                    zipped.setTime(0L);
                    zip.putNextEntry(zipped);
                    zip.write(entry.getValue());
                    zip.closeEntry();
                }
            }
            byte[] pack = bytes.toByteArray();
            String sha1 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(pack));
            if (!Files.exists(file) || !Arrays.equals(Files.readAllBytes(file), pack)) {
                Files.write(file, pack);
            }
            return new BuiltPack(pack, sha1);
        } catch (IOException | RuntimeException | NoSuchAlgorithmException exception) {
            note(notes, "could not write " + SHIPPED_PACK_FILE + ": " + exception);
            return null;
        }
    }

    /** The pack as it will be served, and the hash that names both its address and its version. */
    record BuiltPack(byte[] bytes, String sha1) {
    }

    /** The text written into {@code mappings/README.txt} when it is created, for the test to check. */
    static String mappingsReadme() throws IOException {
        return resource("/mappings-README.txt");
    }

    private static String resource(String name) throws IOException {
        try (InputStream stream = EndlinkJavaContent.class.getResourceAsStream(name)) {
            if (stream == null) {
                throw new IOException("missing resource " + name);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
