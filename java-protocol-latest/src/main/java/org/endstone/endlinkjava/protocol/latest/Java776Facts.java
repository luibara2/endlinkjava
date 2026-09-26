/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.RegistryData;
import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.RegistryEntryRef;
import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.RegistryTag;
import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.RegistryTags;

/**
 * The generated Java 26.2 / protocol 776 facts: the dynamic registry entry identifiers the
 * configuration state offers, the default block-state ids named terrain rules use, and the numeric
 * type of every block entity and every entity.
 *
 * <p>The backing resource is produced by {@code tools/GenerateJava776Catalog.java} from the exact
 * hash-pinned official server artifact and is recorded in
 * {@code provenance/java-776-generated-catalog.source.json}. It is never hand-edited: regenerate it
 * instead, and update the manifest hash in the same commit.
 */
public final class Java776Facts {
    static final String RESOURCE = "java-776-catalog.txt";

    // A single tag line carries every numeric entry of that tag, and the largest vanilla block tag
    // runs to a few thousand characters.
    private static final int MAX_LINES = 8_192;
    private static final int MAX_LINE_CHARACTERS = 16_384;

    private static volatile Java776Facts cached;

    private final String minecraftVersion;
    private final int protocolVersion;
    private final Java776ConfigurationCatalog catalog;
    private final Map<String, Integer> blockStateIds;
    private final Map<String, Integer> blockEntityTypeIds;
    private final Map<String, Integer> entityTypeIds;
    private final Map<String, Integer> itemIds;
    private final Map<String, Integer> menuIds;
    private final Java776BlockStates blockStates;
    private final int[] borderWallStates;

    private Java776Facts(
            String minecraftVersion,
            int protocolVersion,
            Java776ConfigurationCatalog catalog,
            Map<String, Integer> blockStateIds,
            Map<String, Integer> blockEntityTypeIds,
            Map<String, Integer> entityTypeIds,
            Map<String, Integer> itemIds,
            Map<String, Integer> menuIds,
            Java776BlockStates blockStates,
            int[] borderWallStates
    ) {
        this.minecraftVersion = minecraftVersion;
        this.protocolVersion = protocolVersion;
        this.catalog = catalog;
        this.blockStateIds = Map.copyOf(blockStateIds);
        this.blockEntityTypeIds = Map.copyOf(blockEntityTypeIds);
        this.entityTypeIds = Map.copyOf(entityTypeIds);
        this.itemIds = Map.copyOf(itemIds);
        this.menuIds = Map.copyOf(menuIds);
        this.blockStates = blockStates;
        this.borderWallStates = borderWallStates;
    }

    /** How many states {@link #borderWallState} is indexed over: four heights of three, and a post. */
    public static final int BORDER_WALL_STATES = 3 * 3 * 3 * 3 * 2;

    /**
     * The Java wall state Bedrock's {@code border_block} is drawn as, or -1 when these facts carry
     * none.
     *
     * @param east  0 none, 1 low, 2 tall - and the same for the other three sides
     * @param post  whether the wall stands on a post
     */
    public int borderWallState(int east, int north, int south, int west, boolean post) {
        if (borderWallStates == null) {
            return -1;
        }
        return borderWallStates[((((east * 3 + north) * 3 + south) * 3 + west) * 2) + (post ? 1 : 0)];
    }

    /** Where the properties Bedrock leaves out live inside a Java state id. */
    public Java776BlockStates blockStates() {
        return blockStates;
    }

    /** The registry whose tags a recipe ingredient names, which is the only group read below. */
    private static final String ITEM_REGISTRY = "minecraft:item";

    /** The item tags, indexed on first use rather than at load: most sessions never ask. */
    private volatile Map<String, int[]> itemTagsByName;

    /**
     * The numeric item ids one item tag holds, or empty when there is no tag of that name.
     *
     * <p>Read out of the same generated catalog as everything else here, which resolves every
     * vanilla tag to numeric ids at generation time - a tag whose entries are other tags is already
     * flattened, so nothing here has to follow a reference.
     *
     * <p>What asks for one is the Bedrock side. Bedrock names some crafting ingredients by an item
     * tag and never says what is in one, so the tag of the same name here is the only statement of
     * its membership either edition makes. That is a real assumption and it is worth naming: it
     * says the two editions agree about the contents of a list neither of them sends. It is the
     * same assumption {@link #itemId(String)} already rests on, one item at a time, and a tag whose
     * name this side does not carry is left unresolved rather than guessed at.
     */
    public Optional<int[]> itemTagMembers(String tagId) {
        Objects.requireNonNull(tagId, "tagId");
        Map<String, int[]> local = itemTagsByName;
        if (local == null) {
            local = indexItemTags();
            itemTagsByName = local;
        }
        int[] members = local.get(tagId);
        return members == null ? Optional.empty() : Optional.of(members.clone());
    }

    /** The generated table of which tab of the recipe book each crafted item is filed under. */
    static final String RECIPE_BOOK_RESOURCE = "java-776-recipe-book.txt";

    /** The recipe book tabs, indexed on first use: only a session that draws the book asks. */
    private volatile Map<Integer, Integer> recipeBookTabs;

    /** The recipe groups, numbered by the order the generated file lists them in. */
    private volatile Map<Integer, Integer> recipeBookGroups;

    /**
     * Which tab of the recipe book an item is filed under, or empty for the miscellaneous one.
     *
     * <p>Java files every crafting recipe under one of four tabs and keeps that in the recipe's own
     * definition. Bedrock's recipe list carries nothing of the kind, so a backend cannot say - and
     * the join is by result: the tab Java's own recipe for the same item is filed under.
     *
     * <p>Narrower than it looks. It says nothing about how either edition makes the item - the
     * shape, the ingredients and the count all stay the backend's - only which of four drawers a
     * player would look in for it. An item with no answer here falls to the miscellaneous tab, which
     * is where an uncategorised recipe goes on both editions.
     *
     * <p>Produced by {@code tools/GenerateJava776RecipeCategories.java} from the same hash-pinned
     * official server artifact as everything else here.
     */
    public OptionalInt recipeBookTab(int javaItemId) throws JavaProtocolException {
        readRecipeBook();
        Integer tab = recipeBookTabs.get(javaItemId);
        return tab == null ? OptionalInt.empty() : OptionalInt.of(tab);
    }

    /**
     * Which entries of the recipe book are drawn as one, or empty for one drawn on its own.
     *
     * <p>Java puts recipes that differ only in their materials - every kind of plank, every boat -
     * into a named group, and the book draws a group as a single icon cycling through its recipes.
     * Bedrock's recipe list has no such thing, and without it a translated book is hundreds of pages
     * of near-identical entries. It is also the only reason the craftable filter ever shows a recipe
     * you cannot make: a group is drawn when any recipe in it can be made, and the rest are drawn
     * red as its icon cycles.
     *
     * <p>The number is this side's own and only has to be the same for entries meant to be drawn
     * together. It is the order the generated file lists the groups in, which is sorted, so nothing
     * has to be written down for the two ends to agree.
     */
    public OptionalInt recipeBookGroup(int javaItemId) throws JavaProtocolException {
        readRecipeBook();
        Integer group = recipeBookGroups.get(javaItemId);
        return group == null ? OptionalInt.empty() : OptionalInt.of(group);
    }

    private void readRecipeBook() throws JavaProtocolException {
        if (recipeBookTabs != null) {
            return;
        }
        Map<Integer, Integer> tabs = new LinkedHashMap<>();
        Map<Integer, Integer> groups = new LinkedHashMap<>();
        Map<String, Integer> groupNumbers = new LinkedHashMap<>();
        try (InputStream stream = Java776Facts.class.getResourceAsStream(RECIPE_BOOK_RESOURCE)) {
            if (stream == null) {
                throw new JavaProtocolException("generated recipe book resource is missing");
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                if (++lineNumber > MAX_LINES || line.length() > MAX_LINE_CHARACTERS) {
                    throw new JavaProtocolException("generated recipe book facts are oversized");
                }
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] fields = line.split(" ");
                if (fields.length != 3) {
                    throw new JavaProtocolException(
                            "malformed generated recipe book fact on line " + lineNumber);
                }
                // An item this catalog has no id for is skipped rather than refused: both files
                // are generated from the same jar, so a miss is a recipe for something that is not
                // an item here and belongs in no tab and no group.
                switch (fields[0]) {
                    case "recipetab" -> {
                        OptionalInt itemId = itemId(fields[1]);
                        if (itemId.isPresent()) {
                            tabs.put(itemId.getAsInt(), parseNonNegative(fields[2], lineNumber));
                        }
                    }
                    case "recipegroup" -> {
                        OptionalInt itemId = itemId(fields[2]);
                        if (itemId.isPresent()) {
                            // Numbered by the order the file names them in, which is sorted, so the
                            // numbering is the same every time without one being written down.
                            Integer number = groupNumbers.get(fields[1]);
                            if (number == null) {
                                number = groupNumbers.size();
                                groupNumbers.put(fields[1], number);
                            }
                            groups.put(itemId.getAsInt(), number);
                        }
                    }
                    default -> throw new JavaProtocolException(
                            "unknown generated recipe book fact on line " + lineNumber);
                }
            }
        } catch (IOException exception) {
            throw new JavaProtocolException("generated recipe book could not be read", exception);
        }
        recipeBookGroups = Map.copyOf(groups);
        // Written last: it is the flag the other two are published behind.
        recipeBookTabs = Map.copyOf(tabs);
    }

    private Map<String, int[]> indexItemTags() {
        Map<String, int[]> indexed = new LinkedHashMap<>();
        for (RegistryTags group : catalog.tags()) {
            if (!ITEM_REGISTRY.equals(group.registryId())) {
                continue;
            }
            for (RegistryTag tag : group.tags()) {
                indexed.put(tag.tagId(), tag.entries());
            }
        }
        return Map.copyOf(indexed);
    }

    /** {@code count} non-negative integers from one whitespace-separated fact. */
    private static int[] parseFields(String value, int count, int lineNumber)
            throws JavaProtocolException {
        String[] fields = value.split(" ");
        if (fields.length != count) {
            throw new JavaProtocolException("malformed generated fact on line " + lineNumber);
        }
        int[] parsed = new int[count];
        for (int index = 0; index < count; index++) {
            parsed[index] = parseNonNegative(fields[index], lineNumber);
        }
        return parsed;
    }

    /** Loads and caches the generated facts, or fails if the resource is absent or inconsistent. */
    public static Java776Facts load() throws JavaProtocolException {
        Java776Facts local = cached;
        if (local != null) {
            return local;
        }
        synchronized (Java776Facts.class) {
            if (cached == null) {
                cached = parse(RESOURCE, Java776ClientboundEncoder.MINECRAFT_VERSION,
                        Java776ClientboundEncoder.PROTOCOL_VERSION);
            }
            return cached;
        }
    }

    private static final java.util.concurrent.ConcurrentHashMap<Integer, Java776Facts> OTHER_RELEASES =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The facts of the release {@code wire} speaks, for the one thing that is sent in that release's
     * own terms rather than renumbered from 776's: the configuration state's registries and tags.
     *
     * <p>Everything a play session numbers comes from {@link #load()} whatever the client runs,
     * and is renumbered at the wire. Only the catalog a client is offered has to be its own, because
     * its entries are names the client resolves out of its own core pack and a 26.3 client's pack has
     * registries 26.2's did not.
     */
    public static Java776Facts forWire(JavaWireVersion wire) throws JavaProtocolException {
        if (wire.isNative()) {
            return load();
        }
        Java776Facts known = OTHER_RELEASES.get(wire.protocol());
        if (known != null) {
            return known;
        }
        Java776Facts parsed = parse(wire.catalogResource(), wire.minecraftVersion(), wire.protocol());
        Java776Facts raced = OTHER_RELEASES.putIfAbsent(wire.protocol(), parsed);
        return raced == null ? parsed : raced;
    }

    public String minecraftVersion() {
        return minecraftVersion;
    }

    public int protocolVersion() {
        return protocolVersion;
    }

    /** The full registry catalog, including its tag groups. */
    public Java776ConfigurationCatalog catalog() {
        return catalog;
    }

    /** The default block-state id of a generated block, or empty when it was not extracted. */
    public OptionalInt blockStateId(String blockId) {
        Integer id = blockStateIds.get(Objects.requireNonNull(blockId, "blockId"));
        return id == null ? OptionalInt.empty() : OptionalInt.of(id);
    }

    /**
     * The numeric type of a block entity, or empty when the id is not a Java block entity.
     *
     * <p>A chest, a sign or a shulker box is drawn by a renderer keyed on this id. The block model
     * alone draws nothing, so a block entity the chunk does not name is a block the player cannot
     * see.
     */
    public OptionalInt blockEntityTypeId(String blockEntityId) {
        Integer id = blockEntityTypeIds.get(Objects.requireNonNull(blockEntityId, "blockEntityId"));
        return id == null ? OptionalInt.empty() : OptionalInt.of(id);
    }

    /**
     * The numeric type of an entity, or empty when the id is not a Java entity.
     *
     * <p>An {@code add_entity} packet names what it is spawning by this id alone - the wire carries
     * no identifier - so nothing can be drawn without it.
     */
    public OptionalInt entityTypeId(String entityId) {
        Integer id = entityTypeIds.get(Objects.requireNonNull(entityId, "entityId"));
        return id == null ? OptionalInt.empty() : OptionalInt.of(id);
    }

    /**
     * The numeric id of an item, or empty when the name is not a Java item.
     *
     * <p>A Java item stack names its item by this id and carries no identifier, so an inventory
     * cannot be sent without it. Bedrock names its items the other way round - by identifier -
     * and the two editions agree on the great majority of those names, which is what makes the
     * join between them a lookup here rather than a hand-written table.
     */
    public OptionalInt itemId(String itemId) {
        Integer id = itemIds.get(Objects.requireNonNull(itemId, "itemId"));
        return id == null ? OptionalInt.empty() : OptionalInt.of(id);
    }

    /** The registry an item's enchantments are keyed by, which the client learns at join. */
    private static final String ENCHANTMENT_REGISTRY = "minecraft:enchantment";

    /**
     * The numeric id of an enchantment, or empty when this build's registry has no such name.
     *
     * <p>Enchantments are a <em>dynamic</em> registry: the client is told its entries at join, by
     * this side, out of the same catalog this method reads - so the id is not a constant of the
     * game but a position in a list this side chose, and reading it from anywhere else would be a
     * different number. That is why an item's enchantments cannot be written without asking here.
     */
    public OptionalInt enchantmentId(String enchantmentId) {
        return catalog.entryIndex(
                ENCHANTMENT_REGISTRY, Objects.requireNonNull(enchantmentId, "enchantmentId"));
    }

    /**
     * The numeric id of a menu, or empty when the name is not a Java menu.
     *
     * <p>{@code open_screen} names the kind of window it puts in front of the player by this id
     * alone, and the kind is also what decides how many slots the client draws - so it is the
     * difference between a chest and a double chest, not decoration.
     */
    public OptionalInt menuId(String menuId) {
        Integer id = menuIds.get(Objects.requireNonNull(menuId, "menuId"));
        return id == null ? OptionalInt.empty() : OptionalInt.of(id);
    }

    /** The numeric type of an entity a codec requires. */
    public int requireEntityTypeId(String entityId) throws JavaProtocolException {
        OptionalInt id = entityTypeId(entityId);
        if (id.isEmpty()) {
            throw new JavaProtocolException("generated facts do not carry an entity type for " + entityId);
        }
        return id.getAsInt();
    }

    /** The default block-state id of a block a codec requires. */
    public int requireBlockStateId(String blockId) throws JavaProtocolException {
        OptionalInt id = blockStateId(blockId);
        if (id.isEmpty()) {
            throw new JavaProtocolException("generated facts do not carry a state id for " + blockId);
        }
        return id.getAsInt();
    }

    private static Java776Facts parse(String resource, String expectedVersion, int expectedProtocol)
            throws JavaProtocolException {
        String version = null;
        int protocol = -1;
        Map<String, List<RegistryEntryRef>> registries = new LinkedHashMap<>();
        Map<String, Integer> blocks = new LinkedHashMap<>();
        Map<String, Integer> blockEntityTypes = new LinkedHashMap<>();
        Map<String, Integer> entityTypes = new LinkedHashMap<>();
        Map<String, Integer> items = new LinkedHashMap<>();
        Map<String, Integer> menus = new LinkedHashMap<>();
        List<int[]> stairs = new ArrayList<>();
        int[] borderWall = null;
        List<int[]> waterloggable = new ArrayList<>();
        Map<String, Integer> tagRegistrySizes = new LinkedHashMap<>();
        Map<String, List<RegistryTag>> tagGroups = new LinkedHashMap<>();
        String currentRegistry = null;
        String currentTagRegistry = null;

        try (InputStream stream = Java776Facts.class.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new JavaProtocolException("generated protocol facts resource " + resource + " is missing");
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                if (++lineNumber > MAX_LINES) {
                    throw new JavaProtocolException("generated protocol facts exceed " + MAX_LINES + " lines");
                }
                if (line.length() > MAX_LINE_CHARACTERS) {
                    throw new JavaProtocolException("generated protocol facts line " + lineNumber
                            + " exceeds " + MAX_LINE_CHARACTERS + " characters");
                }
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                int space = line.indexOf(' ');
                if (space <= 0) {
                    throw new JavaProtocolException("malformed generated fact on line " + lineNumber);
                }
                String directive = line.substring(0, space);
                String value = line.substring(space + 1);
                switch (directive) {
                    case "version" -> {
                        requireFirst(version == null, "version", lineNumber);
                        version = value;
                    }
                    case "protocol" -> {
                        requireFirst(protocol < 0, "protocol", lineNumber);
                        protocol = parseNonNegative(value, lineNumber);
                    }
                    case "registry" -> {
                        if (registries.putIfAbsent(value, new ArrayList<>()) != null) {
                            throw new JavaProtocolException(
                                    "generated facts declare registry " + value + " twice");
                        }
                        currentRegistry = value;
                    }
                    case "entry" -> {
                        if (currentRegistry == null) {
                            throw new JavaProtocolException(
                                    "generated facts declare an entry before any registry");
                        }
                        registries.get(currentRegistry).add(new RegistryEntryRef(value));
                    }
                    case "tagregistry" -> {
                        int at = value.lastIndexOf(' ');
                        if (at <= 0) {
                            throw new JavaProtocolException(
                                    "malformed tag registry on line " + lineNumber);
                        }
                        currentTagRegistry = value.substring(0, at);
                        if (tagRegistrySizes.putIfAbsent(
                                currentTagRegistry,
                                parseNonNegative(value.substring(at + 1), lineNumber)) != null) {
                            throw new JavaProtocolException(
                                    "generated facts tag registry " + currentTagRegistry + " twice");
                        }
                        tagGroups.put(currentTagRegistry, new ArrayList<>());
                    }
                    case "tag" -> {
                        if (currentTagRegistry == null) {
                            throw new JavaProtocolException(
                                    "generated facts declare a tag before any tag registry");
                        }
                        tagGroups.get(currentTagRegistry).add(parseTag(value, lineNumber));
                    }
                    case "block" -> {
                        int at = value.lastIndexOf(' ');
                        if (at <= 0) {
                            throw new JavaProtocolException("malformed block fact on line " + lineNumber);
                        }
                        String blockId = value.substring(0, at);
                        if (blocks.putIfAbsent(blockId, parseNonNegative(value.substring(at + 1), lineNumber))
                                != null) {
                            throw new JavaProtocolException(
                                    "generated facts declare block " + blockId + " twice");
                        }
                    }
                    case "blockentity" -> {
                        int at = value.lastIndexOf(' ');
                        if (at <= 0) {
                            throw new JavaProtocolException(
                                    "malformed block entity fact on line " + lineNumber);
                        }
                        String typeId = value.substring(0, at);
                        if (blockEntityTypes.putIfAbsent(
                                typeId, parseNonNegative(value.substring(at + 1), lineNumber)) != null) {
                            throw new JavaProtocolException(
                                    "generated facts declare block entity " + typeId + " twice");
                        }
                    }
                    case "entity" -> {
                        int at = value.lastIndexOf(' ');
                        if (at <= 0) {
                            throw new JavaProtocolException(
                                    "malformed entity fact on line " + lineNumber);
                        }
                        String typeId = value.substring(0, at);
                        if (entityTypes.putIfAbsent(
                                typeId, parseNonNegative(value.substring(at + 1), lineNumber)) != null) {
                            throw new JavaProtocolException(
                                    "generated facts declare entity " + typeId + " twice");
                        }
                    }
                    case "item" -> {
                        int at = value.lastIndexOf(' ');
                        if (at <= 0) {
                            throw new JavaProtocolException(
                                    "malformed item fact on line " + lineNumber);
                        }
                        String itemId = value.substring(0, at);
                        if (items.putIfAbsent(
                                itemId, parseNonNegative(value.substring(at + 1), lineNumber)) != null) {
                            throw new JavaProtocolException(
                                    "generated facts declare item " + itemId + " twice");
                        }
                    }
                    case "menu" -> {
                        int at = value.lastIndexOf(' ');
                        if (at <= 0) {
                            throw new JavaProtocolException(
                                    "malformed menu fact on line " + lineNumber);
                        }
                        String menuId = value.substring(0, at);
                        if (menus.putIfAbsent(
                                menuId, parseNonNegative(value.substring(at + 1), lineNumber)) != null) {
                            throw new JavaProtocolException(
                                    "generated facts declare menu " + menuId + " twice");
                        }
                    }
                    case "stairs" -> stairs.add(parseFields(value, 4, lineNumber));
                    case "wallstates" -> borderWall = parseFields(value, BORDER_WALL_STATES, lineNumber);
                    case "waterloggable" -> waterloggable.add(parseFields(value, 3, lineNumber));
                    default -> throw new JavaProtocolException(
                            "unknown generated fact '" + directive + "' on line " + lineNumber);
                }
            }
        } catch (IOException exception) {
            throw new JavaProtocolException("generated protocol facts could not be read", exception);
        }

        if (version == null || protocol < 0) {
            throw new JavaProtocolException("generated protocol facts omit their version or protocol");
        }
        if (protocol != expectedProtocol || !version.equals(expectedVersion)) {
            throw new JavaProtocolException("generated protocol facts describe " + version + "/" + protocol
                    + " rather than " + expectedVersion + "/" + expectedProtocol);
        }

        List<RegistryData> data = new ArrayList<>(registries.size());
        for (Map.Entry<String, List<RegistryEntryRef>> registry : registries.entrySet()) {
            if (registry.getValue().isEmpty()) {
                throw new JavaProtocolException("generated registry " + registry.getKey() + " is empty");
            }
            data.add(new RegistryData(registry.getKey(), registry.getValue()));
        }
        List<RegistryTags> tags = new ArrayList<>(tagGroups.size());
        for (Map.Entry<String, List<RegistryTag>> group : tagGroups.entrySet()) {
            tags.add(new RegistryTags(
                    group.getKey(),
                    tagRegistrySizes.get(group.getKey()),
                    group.getValue()));
        }

        Java776ConfigurationCatalog catalog;
        try {
            catalog = Java776ConfigurationCatalog.of(data, tags);
        } catch (IllegalArgumentException exception) {
            throw new JavaProtocolException("generated registry catalog is invalid", exception);
        }
        // A later release synchronises registries 26.2 did not, so it carries at least every one of
        // 26.2's categories rather than exactly them.
        boolean nativeRelease = expectedProtocol == Java776ClientboundEncoder.PROTOCOL_VERSION;
        if (nativeRelease ? !catalog.coversEveryCategory()
                : data.size() < Java776ConfigurationCatalog.Category.values().length) {
            throw new JavaProtocolException("generated catalog carries " + data.size()
                    + " registries rather than every declared dynamic category");
        }
        if (blockEntityTypes.isEmpty()) {
            throw new JavaProtocolException("generated protocol facts carry no block entity types");
        }
        if (!entityTypes.containsKey("minecraft:player")) {
            throw new JavaProtocolException("generated protocol facts carry no player entity type");
        }
        if (!items.containsKey("minecraft:air")) {
            throw new JavaProtocolException("generated protocol facts carry no item ids");
        }
        if (!menus.containsKey("minecraft:generic_9x3")) {
            throw new JavaProtocolException("generated protocol facts carry no menu ids");
        }
        return new Java776Facts(version, protocol, catalog, blocks, blockEntityTypes, entityTypes,
                items, menus, Java776BlockStates.of(stairs, waterloggable), borderWall);
    }

    /** Parses {@code <tag-id> <numeric entry> ...}; a tag with no entry is legal and stays empty. */
    private static RegistryTag parseTag(String value, int lineNumber) throws JavaProtocolException {
        int at = value.indexOf(' ');
        if (at == 0) {
            throw new JavaProtocolException("malformed tag on line " + lineNumber);
        }
        if (at < 0) {
            return new RegistryTag(value, new int[0]);
        }
        String tagId = value.substring(0, at);
        String[] fields = value.substring(at + 1).split(" ");
        int[] entries = new int[fields.length];
        for (int index = 0; index < fields.length; index++) {
            entries[index] = parseNonNegative(fields[index], lineNumber);
        }
        return new RegistryTag(tagId, entries);
    }

    private static void requireFirst(boolean unset, String directive, int lineNumber)
            throws JavaProtocolException {
        if (!unset) {
            throw new JavaProtocolException(
                    "generated facts repeat '" + directive + "' on line " + lineNumber);
        }
    }

    private static int parseNonNegative(String value, int lineNumber) throws JavaProtocolException {
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 0) {
                throw new NumberFormatException("negative");
            }
            return parsed;
        } catch (NumberFormatException exception) {
            throw new JavaProtocolException(
                    "generated facts carry a non-numeric value on line " + lineNumber, exception);
        }
    }
}
