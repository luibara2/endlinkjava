/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerId;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemEnchantment;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemStack;
import org.endstone.endlinkjava.protocol.latest.Java776Facts;
import org.endstone.endlinkjava.protocol.latest.Java776Text;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The player's own inventory, held on this side because the two editions cut it up differently.
 *
 * <p>Bedrock sends the inventory as several containers - the 36 carried slots as one, the four
 * armour pieces as another, the off-hand as a third - and each arrives in its own packet whenever it
 * changes. Java has one window with every slot in it, numbered its own way, and its
 * {@code container_set_content} carries all of them at once. So a slot from any of the Bedrock
 * containers is written into the Java layout here and the whole window is sent, which is also what
 * makes a single changed slot cheap: it is one {@code container_set_slot} rather than a rebuild.
 *
 * <p>The Java layout, which is the game's own and not a choice:
 *
 * <pre>
 *  0      the crafting result
 *  1-4    the 2x2 crafting grid
 *  5-8    armour: head, chest, legs, feet
 *  9-35   the three rows of the pack
 *  36-44  the hotbar
 *  45     the off hand
 * </pre>
 *
 * <p>Bedrock numbers its 36 carried slots the other way up - the hotbar is 0-8 and the pack is 9-35
 * - so the two halves are swapped rather than copied.
 */
final class BedrockInventory implements JavaWindow {
    /** Every slot of the Java player window, the crafting grid and result included. */
    static final int JAVA_SLOTS = 46;
    /** Where the armour begins in the Java window: head, chest, legs, feet. */
    /**
     * The result of the player's own 2x2 grid, which is slot zero of every Java player window.
     *
     * <p>Not addressable as a slot on the Bedrock side at all: what is in it was never put there,
     * and taking it is a recipe being crafted rather than a stack being moved. It is written to and
     * read here so a Java client can be shown what the grid would make, and a click on it is a
     * different packet entirely.
     */
    static final int JAVA_CRAFTING_RESULT = 0;

    /** The player's own 2x2 grid: Java slots 1 to 4, reading left to right and top to bottom. */
    static final int JAVA_CRAFTING_START = 1;
    static final int JAVA_CRAFTING_SLOTS = 4;

    /**
     * Where the player's own 2x2 grid lives inside Bedrock's UI container.
     *
     * <p>Read off a real client crafting sticks: it filled {@code CRAFTING_INPUT[28]} through
     * {@code [31]} with planks and then consumed {@code [28]} and {@code [30]} for the recipe. Two
     * planks make a stick only standing one above the other, so 28 and 30 are one above the other,
     * which fixes the grid as two rows of two rather than two columns.
     */
    static final int BEDROCK_CRAFTING_START = 28;

    /** The player's own grid is two squares by two. */
    static final int JAVA_CRAFTING_WIDTH = 2;
    static final int JAVA_CRAFTING_HEIGHT = 2;

    /** Where the player's own grid is, said once for everything that has to address it. */
    static final JavaWindow.CraftingGrid PLAYER_GRID = new JavaWindow.CraftingGrid(
            JAVA_CRAFTING_WIDTH, JAVA_CRAFTING_HEIGHT, BEDROCK_CRAFTING_START);

    static final int JAVA_ARMOUR_START = 5;
    static final int JAVA_ARMOUR_SLOTS = 4;
    /** Where the pack begins in the Java window, which is where Bedrock's own slot 9 lands. */
    static final int JAVA_PACK_START = 9;
    /** Where the hotbar begins in the Java window. Bedrock's slots 0-8 land here. */
    static final int JAVA_HOTBAR_START = 36;
    static final int JAVA_HOTBAR_SLOTS = 9;
    static final int JAVA_OFFHAND = 45;
    /** The Bedrock carried inventory: hotbar first, then the pack. */
    static final int BEDROCK_CARRIED_SLOTS = 36;

    private final Java776Facts facts;
    /** What the operator says the backend's own items should be drawn as, empty when they said nothing. */
    private final EndlinkJavaContent content;
    /**
     * The backend's item identifiers that this side has no Java item for, in the order they were met.
     *
     * <p>Kept so the log can name them once each rather than at every slot, and bounded because it
     * is filled from the wire.
     */
    private final java.util.Set<String> placeholders = new java.util.LinkedHashSet<>();
    private final ItemStack[] slots = new ItemStack[JAVA_SLOTS];
    /**
     * What the backend actually sent for each slot, kept beside the translation.
     *
     * <p>The Java client is shown the translation, but the backend has to be told what the player
     * is holding in its own terms - a server acts on the item it handed out, and an equipment packet
     * claiming an empty hand is a player holding nothing as far as it is concerned.
     */
    private final ItemData[] raw = new ItemData[JAVA_SLOTS];
    private int heldHotbarSlot;
    /**
     * What the player is holding on the cursor, in the backend's own terms.
     *
     * <p>Bedrock addresses the cursor as a container of its own with one slot in it, and a request
     * that moves a stack through it names the stack network id on both sides. So the cursor has to
     * be modelled here: a click that takes a stack is only half of the move, and the click that
     * completes it names what the first one picked up.
     */
    private ItemData cursor;
    /**
     * Whether the backend has said anything about the inventory at all.
     *
     * <p>A join sends what was learned before the Java client was ready to hear it, and this is
     * what separates "the player has nothing" from "nobody has said yet" - the second is what the
     * client already believes, and telling it again is a packet spent saying nothing.
     */
    private boolean known;

    /**
     * Which Java banner each of Bedrock's aux values means, as the backend's own recipes stated it.
     *
     * <p>Empty until a recipe list arrives, and empty for ever on a backend that sends none - in
     * which case a banner keeps finding no Java item under the one name it came in with, exactly as
     * it did before. See {@link BedrockBannerColours}.
     */
    private BedrockBannerColours banners = BedrockBannerColours.NONE;

    /** Told what the backend's recipe list said about banners, once per recipe list. */
    void banners(BedrockBannerColours derived) {
        this.banners = derived == null ? BedrockBannerColours.NONE : derived;
    }

    BedrockInventory(Java776Facts facts) {
        this(facts, EndlinkJavaContent.empty(), null);
    }

    BedrockInventory(Java776Facts facts, EndlinkJavaContent content) {
        this(facts, content, null);
    }

    BedrockInventory(Java776Facts facts, EndlinkJavaContent content, java.util.function.Consumer<String> log) {
        this.facts = facts;
        this.content = content == null ? EndlinkJavaContent.empty() : content;
        this.log = log == null ? message -> { } : log;
    }

    /**
     * Where a line about an item this side could not fully translate goes.
     *
     * <p>Nothing by default: an inventory is built in tests as well as in a session, and a test that
     * has to be given a logger to hold an item would be the wrong way round.
     */
    private final java.util.function.Consumer<String> log;

    /** Whether the backend has said anything about the inventory or the held slot. */
    boolean isKnown() {
        return known;
    }

    /** Which hotbar slot the player is holding, 0..8. */
    int heldHotbarSlot() {
        return heldHotbarSlot;
    }

    /**
     * Records the held hotbar slot.
     *
     * @return true when it changed, which is when the Java client needs telling
     */
    boolean holdHotbarSlot(int slot) {
        if (slot >= 0 && slot < JAVA_HOTBAR_SLOTS) {
            known = true;
        }
        if (slot < 0 || slot >= JAVA_HOTBAR_SLOTS || slot == heldHotbarSlot) {
            return false;
        }
        heldHotbarSlot = slot;
        return true;
    }

    boolean wearsElytra() {
        ItemData chest = raw[JAVA_ARMOUR_START + 1];
        return chest != null && !chest.isNull() && chest.getDefinition() != null
                && "minecraft:elytra".equals(chest.getDefinition().getIdentifier());
    }

    /** What the backend sent for the given hotbar slot, in its own terms, or null for nothing. */
    ItemData rawHotbarItem(int hotbarSlot) {
        if (hotbarSlot < 0 || hotbarSlot >= JAVA_HOTBAR_SLOTS) {
            return null;
        }
        return raw[JAVA_HOTBAR_START + hotbarSlot];
    }

    /** The whole Java window as it stands, ready for {@code container_set_content}. */
    @Override
    public List<ItemStack> contents() {
        return Arrays.asList(slots.clone());
    }

    /** What is on the cursor as a Java client draws it, or null for an empty cursor. */
    ItemStack cursorStack() {
        return translateForDisplay(cursor).orElse(null);
    }

    /**
     * Where one slot of one Bedrock container lands in the Java window, or empty when that container
     * is not part of the player's own inventory.
     *
     * <p>Anything else - a chest, a furnace, the crafting UI's own scratch container - belongs to a
     * window this does not model, and writing it into the player's inventory would put a chest's
     * contents in their pack.
     */
    static OptionalInt javaSlot(int containerId, int bedrockSlot) {
        if (bedrockSlot < 0) {
            return OptionalInt.empty();
        }
        if (containerId == ContainerId.INVENTORY) {
            if (bedrockSlot >= BEDROCK_CARRIED_SLOTS) {
                return OptionalInt.empty();
            }
            // Bedrock puts the hotbar first and Java puts it last.
            return OptionalInt.of(bedrockSlot < JAVA_HOTBAR_SLOTS
                    ? JAVA_HOTBAR_START + bedrockSlot
                    : JAVA_PACK_START + (bedrockSlot - JAVA_HOTBAR_SLOTS));
        }
        if (containerId == ContainerId.UI) {
            // The UI container holds a great deal this side does not model - the cursor, an anvil's
            // slots, a beacon's - and only the player's own grid is claimed out of it.
            int grid = bedrockSlot - BEDROCK_CRAFTING_START;
            return grid >= 0 && grid < JAVA_CRAFTING_SLOTS
                    ? OptionalInt.of(JAVA_CRAFTING_START + grid)
                    : OptionalInt.empty();
        }
        if (containerId == ContainerId.ARMOR) {
            return bedrockSlot < JAVA_ARMOUR_SLOTS
                    ? OptionalInt.of(JAVA_ARMOUR_START + bedrockSlot)
                    : OptionalInt.empty();
        }
        if (containerId == ContainerId.OFFHAND) {
            // The off-hand container has one slot that matters, and Bedrock numbers it 1, not 0.
            return bedrockSlot <= 1 ? OptionalInt.of(JAVA_OFFHAND) : OptionalInt.empty();
        }
        return OptionalInt.empty();
    }

    /** What is on the cursor, in the backend's own terms, or null for an empty cursor. */
    ItemData cursor() {
        return cursor;
    }

    /** Records what the cursor now holds, which a click that took a stack has just decided. */
    void holdOnCursor(ItemData item) {
        cursor = item == null || item.isNull() || item.getCount() <= 0 ? null : item;
    }

    /** The stack network id the backend gave whatever is on the cursor, or zero for nothing. */
    int cursorNetId() {
        return cursor == null ? 0 : cursor.getNetId();
    }

    /** What the backend sent for one Java slot, in its own terms, or null for nothing. */
    @Override
    public ItemData rawItem(int javaSlot) {
        return javaSlot < 0 || javaSlot >= JAVA_SLOTS ? null : raw[javaSlot];
    }

    /** The player's own window is container zero, and it is open from the moment they join. */
    @Override
    public int javaWindowId() {
        return PLAYER_WINDOW;
    }

    @Override
    public int slotCount() {
        return JAVA_SLOTS;
    }

    @Override
    public Optional<BedrockSlot> slotAddress(int javaSlot) {
        return bedrockSlot(javaSlot);
    }

    /** The player's own window draws their own 2x2 grid, which every Java player window has. */
    @Override
    public Optional<JavaWindow.CraftingGrid> craftingGrid() {
        return Optional.of(PLAYER_GRID);
    }

    /** In the player's own window a slot of the player's own inventory is itself. */
    @Override
    public OptionalInt windowSlotOfPlayerSlot(int javaSlot) {
        boolean carried = (javaSlot >= JAVA_PACK_START && javaSlot < JAVA_HOTBAR_START)
                || (javaSlot >= JAVA_HOTBAR_START && javaSlot < JAVA_HOTBAR_START + JAVA_HOTBAR_SLOTS);
        return carried ? OptionalInt.of(javaSlot) : OptionalInt.empty();
    }

    /** Container zero: the player's own window, which every Java client has open always. */
    static final int PLAYER_WINDOW = 0;

    /**
     * What one slot holds after the backend has accepted a move, which is a count and a new id.
     *
     * <p>A response says what changed and by how much, and never what the item is - so the item is
     * the one this side already had and only its count and its stack network id move. <b>The id is
     * the point.</b> Bedrock gives a stack a new network id every time its count changes, and a
     * request naming the id a stack had before the last move is refused on exactly the field the
     * first click was refused on. Without this, one click works and the next one on the same stack
     * does not.
     */
    OptionalInt applyResponse(int javaSlot, int count, int netId, int wear) {
        if (javaSlot < 0 || javaSlot >= JAVA_SLOTS) {
            return OptionalInt.empty();
        }
        return set(javaSlot, restack(raw[javaSlot], count, netId, wear));
    }

    /** The same for the cursor, which a response names as a container of its own. */
    void applyCursorResponse(int count, int netId, int wear) {
        holdOnCursor(restack(cursor, count, netId, wear));
    }

    /**
     * The same stack with a new count and a new network id, or null when nothing is left of it.
     *
     * <p>A count of zero is the slot being emptied; anything else keeps the item, its damage and its
     * tag, because a response carries none of the three and the backend has not changed them.
     */
    static ItemData restack(ItemData item, int count, int netId) {
        return restack(item, count, netId, NO_WEAR_STATED);
    }

    /**
     * The same, and how worn the item now is when the answer says so.
     *
     * <p><b>This is the only place a backend ever states tool wear.</b> Nothing else does: the item
     * it hands over carries no {@code Damage} tag and a zero in the field beside the count, at join,
     * in a container and after every break - measured all three ways. What it sends instead is a
     * {@code durabilityCorrection} beside the count in the answer to the request that wore the tool,
     * which is why a block broken on this wire is answered by a stack response naming the held slot
     * and carrying no item at all.
     */
    static ItemData restack(ItemData item, int count, int netId, int wear) {
        if (item == null || item.isNull() || count <= 0) {
            return null;
        }
        ItemData restacked = item.toBuilder().count(count).netId(netId).usingNetId(netId != 0).build();
        return wear == NO_WEAR_STATED ? restacked : BedrockItemWear.worn(restacked, wear);
    }

    /** What a response carries when it says nothing about wear, which is most of them. */
    static final int NO_WEAR_STATED = 0;

    /**
     * One slot of the Java window as Bedrock addresses it in an item-stack request.
     *
     * <p>A request names a slot by the <em>kind</em> of container and the index within the Bedrock
     * container - {@code HOTBAR[0]} and {@code INVENTORY[9]} are both slots of Bedrock's single
     * carried container, and the kind is what says which half. So this is not the inverse of
     * {@link #javaSlot(int, int)}: it carries the kind as well.
     */
    record BedrockSlot(ContainerSlotType container, int slot) {
    }

    /**
     * Where one Java slot lives on the Bedrock side, or empty for a slot Bedrock has no counterpart
     * for.
     *
     * <p>The crafting result and the 2x2 grid are the empty ones. Bedrock keeps them in a container
     * of their own that this does not model, and a click on one of them has nowhere true to go.
     */
    static Optional<BedrockSlot> bedrockSlot(int javaSlot) {
        if (javaSlot >= JAVA_HOTBAR_START && javaSlot < JAVA_HOTBAR_START + JAVA_HOTBAR_SLOTS) {
            return Optional.of(new BedrockSlot(ContainerSlotType.HOTBAR, javaSlot - JAVA_HOTBAR_START));
        }
        if (javaSlot >= JAVA_PACK_START && javaSlot < JAVA_HOTBAR_START) {
            // Bedrock numbers the pack from 9 too, because its hotbar is the nine slots before it.
            return Optional.of(new BedrockSlot(ContainerSlotType.INVENTORY, javaSlot));
        }
        if (javaSlot >= JAVA_ARMOUR_START && javaSlot < JAVA_ARMOUR_START + JAVA_ARMOUR_SLOTS) {
            return Optional.of(new BedrockSlot(ContainerSlotType.ARMOR, javaSlot - JAVA_ARMOUR_START));
        }
        if (javaSlot >= JAVA_CRAFTING_START && javaSlot < JAVA_CRAFTING_START + JAVA_CRAFTING_SLOTS) {
            return Optional.of(new BedrockSlot(
                    ContainerSlotType.CRAFTING_INPUT,
                    BEDROCK_CRAFTING_START + javaSlot - JAVA_CRAFTING_START));
        }
        if (javaSlot == JAVA_OFFHAND) {
            // The off-hand container has one slot that matters, and Bedrock numbers it 1, not 0.
            return Optional.of(new BedrockSlot(ContainerSlotType.OFFHAND, 1));
        }
        return Optional.empty();
    }

    /**
     * The slot within Bedrock's carried container, which is what a legacy transaction names - a
     * drop, for one. Empty for a Java slot that is not one of the 36 carried ones.
     */
    static OptionalInt carriedSlot(int javaSlot) {
        if (javaSlot >= JAVA_HOTBAR_START && javaSlot < JAVA_HOTBAR_START + JAVA_HOTBAR_SLOTS) {
            return OptionalInt.of(javaSlot - JAVA_HOTBAR_START);
        }
        if (javaSlot >= JAVA_PACK_START && javaSlot < JAVA_HOTBAR_START) {
            return OptionalInt.of(javaSlot);
        }
        return OptionalInt.empty();
    }

    /**
     * Puts one item in one Java slot.
     *
     * @return the slot, if it changed and the Java client needs telling
     */
    @Override
    public OptionalInt set(int javaSlot, ItemData item) {
        if (javaSlot < 0 || javaSlot >= JAVA_SLOTS) {
            return OptionalInt.empty();
        }
        known = true;
        ItemStack translated = translateForDisplay(item).orElse(null);
        ItemStack previous = slots[javaSlot];
        raw[javaSlot] = item;
        if (java.util.Objects.equals(previous, translated)) {
            return OptionalInt.empty();
        }
        slots[javaSlot] = translated;
        return OptionalInt.of(javaSlot);
    }

    /**
     * One Bedrock item as the Java item it really is, or empty when this edition has no such item.
     *
     * <p>The join is by identifier. Bedrock names an item on the wire and Java names it by a numeric
     * id, and the two editions agree on the great majority of those names, so the generated item
     * table answers most of them outright. What it cannot answer - a Bedrock-only item, or one a
     * server defined for itself - comes back empty here.
     *
     * <p><b>Empty, and not a placeholder, because this is the answer everything that reasons about
     * an item uses.</b> A recipe's ingredient, a recipe's result, the ingredient a craft has to find
     * in the pack: for all of those "no Java item" is a fact and a stand-in is a lie that gets acted
     * on. A recipe book listing a recipe whose ingredient is really a placeholder would tell a player
     * they can make something out of paper. {@link #translateForDisplay} is the one for a slot a
     * player looks at.
     *
     * <p>The name and the lore are carried either way. Bedrock puts both in the item's own NBT and
     * both were dropped, so a compass a backend renamed "Server Selector" arrived as a plain compass.
     */
    Optional<ItemStack> translate(ItemData item) {
        if (item == null || item.isNull() || item.getCount() <= 0) {
            return Optional.empty();
        }
        ItemDefinition definition = item.getDefinition();
        if (definition == null) {
            return Optional.empty();
        }
        String backendIdentifier = definition.getIdentifier();
        // Nearly always the identifier it arrived with. The exceptions are the items Bedrock never
        // flattened - one bed with its colour in the damage value where Java has sixteen - which
        // find no Java item at all under the name they came in with.
        String identifier = BedrockItemNames.javaIdentifier(backendIdentifier, item.getDamage());
        if ("minecraft:air".equals(identifier) || "minecraft:air".equals(backendIdentifier)) {
            return Optional.empty();
        }
        OptionalInt javaId = identifier == null || identifier.isEmpty()
                ? OptionalInt.empty()
                : facts.itemId(identifier);
        if (javaId.isEmpty()) {
            // The one family whose sixteen names cannot be written down here: a banner keeps the
            // name it arrived with, which is no Java item at all, and the colour is the aux value
            // beside the count under a numbering only the backend knows. It states that numbering
            // in its own recipe list - see BedrockBannerColours - so this is asked last, after the
            // name has been tried and found to name nothing.
            String banner = banners.javaName(backendIdentifier, item.getDamage());
            if (banner != null) {
                javaId = facts.itemId(banner);
            }
            if (javaId.isEmpty()) {
                return Optional.empty();
            }
        }
        return Optional.of(new ItemStack(
                javaId.getAsInt(),
                count(item),
                BedrockItemText.displayName(item),
                BedrockItemText.lore(item),
                null,
                enchantments(item),
                wear(item),
                extra(backendIdentifier, item)));
    }

    private java.util.function.Predicate<String> laterItems = identifier -> false;

    void knowsLaterItems(java.util.function.Predicate<String> known) {
        laterItems = known;
    }

    private String laterModel(String identifier) {
        if (laterItems.test(identifier)) {
            return identifier;
        }
        if (identifier.equals("minecraft:poplar_boat") || identifier.equals("minecraft:poplar_chest_boat")) {
            return identifier.replace("poplar", "birch");
        }
        return identifier.startsWith("minecraft:") && identifier.endsWith(CUSHION)
                ? identifier.substring(0, identifier.length() - CUSHION.length()) + "_carpet" : null;
    }

    private static Java776Text plainName(String identifier) {
        StringBuilder name = new StringBuilder();
        for (String word : identifier.substring(identifier.indexOf(':') + 1).split("_")) {
            if (!word.isEmpty()) {
                name.append(name.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0)))
                        .append(word, 1, word.length());
            }
        }
        return Java776Text.literal(name.toString());
    }

    private static final String CUSHION = "_cushion";

    private final BedrockMaps maps = new BedrockMaps();

    BedrockMaps maps() {
        return maps;
    }

    private org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemExtra extra(
            String identifier, ItemData item) {
        org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemExtra potion =
                BedrockPotions.extra(identifier, item.getDamage());
        if (potion != null) {
            return potion;
        }
        if ("minecraft:banner".equals(identifier)) {
            return BedrockBlockEntities.bannerExtra(item.getTag(), facts);
        }
        org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemExtra armour =
                BedrockArmour.extra(item.getTag(), facts.catalog());
        if (armour != null) {
            return armour;
        }
        return BedrockMaps.FILLED_MAP.equals(identifier)
                ? maps.extra(identifier, item)
                : BedrockBooks.extra(identifier, item);
    }

    /**
     * The enchantments on one stack, in Java's own numbering, and a log line for any this side
     * cannot name.
     *
     * <p>An unnamed one is dropped rather than guessed at - see {@link BedrockEnchantments} - and
     * the log line is the only thing that says a backend really sends it, which is what the table
     * is grown from. Each id is named once per session rather than once per slot: a full inventory
     * redraw carries the same sword forty times.
     */
    private List<ItemEnchantment> enchantments(ItemData item) {
        List<BedrockEnchantments.BedrockEnchantment> carried = BedrockEnchantments.raw(item);
        if (carried.isEmpty()) {
            return List.of();
        }
        for (BedrockEnchantments.BedrockEnchantment entry : carried) {
            if (BedrockEnchantments.javaName(entry.id()) != null) {
                continue;
            }
            if (unnamedEnchantments.size() < MAX_REPORTED_ENCHANTMENTS
                    && unnamedEnchantments.add(entry.id())) {
                log.accept("EndlinkJava was sent an enchantment id it has no name for: "
                        + entry.id() + " level " + entry.level()
                        + " on " + nameOf(item));
            }
        }
        return BedrockEnchantments.translate(
                item, name -> facts.enchantmentId(name).orElse(-1));
    }

    /**
     * How worn the item is, out of the item's own NBT.
     *
     * <p><b>Not {@code ItemData.getDamage()}</b>, which is what this read first and was wrong.
     * Bedrock has two fields that both get called damage and they are unrelated: the one on the
     * wire beside the count is the aux value, which is a <em>name</em> - which bed, which banner,
     * which wool - and the wear of a tool is an int called {@code Damage} inside the item's tag.
     *
     * <p>Measured, after a live session said otherwise: a real Bedrock client broke blocks with a
     * wooden pickaxe until its bar moved, and every item it sent back carried
     * {@code tag={"Damage": ...}} with the wire field at zero throughout. Reading the wire field
     * meant a worn sword was never worn and a red bed was very nearly broken.
     *
     * <p>The bed problem disappears with the field rather than being guarded against, because an
     * aux value is never in the tag - so this no longer has to know which items name themselves
     * with it.
     */
    private static int wear(ItemData item) {
        return BedrockItemWear.of(item);
    }

    /** The Bedrock enchantment ids named in the log so far, so each is named once and not per slot. */
    private final java.util.Set<Integer> unnamedEnchantments = new java.util.LinkedHashSet<>();

    /** How many distinct unnamed enchantment ids are remembered for the log. */
    private static final int MAX_REPORTED_ENCHANTMENTS = 256;

    /**
     * One Bedrock item as something to <em>draw in a slot</em>, which is never nothing.
     *
     * <p>An item this edition has no counterpart for is drawn as a placeholder rather than left as an
     * empty square. That used to be the other way round on the reasoning that a wrong item is worse
     * than an empty slot, and that was right while the placeholder would have been anonymous: a
     * server's coin, its dungeon key and its menu compass would have been three identical sheets of
     * paper. It is a different trade once the slot carries the item's own name and lore, which
     * Bedrock has been sending all along. An empty slot tells a player nothing and cannot be clicked;
     * a named placeholder is at least the truth about what is there, and an operator can map it to
     * something better.
     */
    Optional<ItemStack> translateForDisplay(ItemData item) {
        Optional<ItemStack> exact = translate(item);
        if (exact.isPresent()) {
            return exact;
        }
        if (item == null || item.isNull() || item.getCount() <= 0
                || item.getDefinition() == null) {
            return Optional.empty();
        }
        String backendIdentifier = item.getDefinition().getIdentifier();
        if (backendIdentifier == null || backendIdentifier.isEmpty()
                || "minecraft:air".equals(backendIdentifier)) {
            return Optional.empty();
        }
        String drawnAs = content.item(backendIdentifier).value();
        String relative = BedrockStandIns.item(backendIdentifier);
        if (relative != null && EndlinkJavaContent.DEFAULT_ITEM.equals(drawnAs)) {
            drawnAs = BedrockItemNames.javaIdentifier(relative, 0);
        }
        OptionalInt placeholderId = facts.itemId(drawnAs);
        if (placeholderId.isEmpty()) {
            placeholderId = facts.itemId(EndlinkJavaContent.DEFAULT_ITEM);
        }
        if (placeholderId.isEmpty()) {
            return Optional.empty();
        }
        if (placeholders.size() < MAX_REPORTED_PLACEHOLDER_ITEMS) {
            placeholders.add(backendIdentifier);
        }
        Java776Text name = BedrockItemText.displayName(item);
        boolean upright = false;
        if (name == null && content.itemName(backendIdentifier) != null) {
            name = BedrockItemText.styled(content.itemName(backendIdentifier));
            upright = true;
        }
        String model = content.itemModel(backendIdentifier);
        if (model == null && EndlinkJavaContent.DEFAULT_ITEM.equals(drawnAs)) {
            model = laterModel(backendIdentifier);
            if (model != null && name == null) {
                name = plainName(backendIdentifier);
                upright = true;
            }
        }
        List<org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemEnchantment> enchanted =
                enchantments(item);
        return Optional.of(new ItemStack(
                placeholderId.getAsInt(),
                count(item),
                // With no name of its own a placeholder would be an anonymous sheet of paper. The
                // identifier is not a nice name but it is the true one, and it is what an operator
                // needs to see to write a mapping line for it.
                name != null ? name : Java776Text.literal(backendIdentifier),
                BedrockItemText.lore(item),
                model,
                enchanted,
                wear(item),
                extraOf(backendIdentifier),
                upright));
    }

    private org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemExtra extraOf(
            String identifier) {
        String worn = content.itemEquipment(identifier);
        if (worn != null) {
            String[] parts = worn.split(" ");
            int slot = parts.length < 2 ? 0 : java.util.List.of("feet", "legs", "chest", "head").indexOf(parts[1]) + 1;
            if (slot > 0) {
                return new org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemExtra.Equippable(
                        slot, "none".equals(parts[0]) ? null : parts[0]);
            }
        }
        return content.itemGlint(identifier)
                ? new org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemExtra.Glint()
                : null;
    }

    private static int count(ItemData item) {
        return Math.min(item.getCount(),
                org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.MAX_ITEM_COUNT);
    }

    /** How many distinct placeholder item identifiers are remembered for the log. */
    private static final int MAX_REPORTED_PLACEHOLDER_ITEMS = 128;

    /**
     * The backend item identifiers drawn as placeholders so far, for the log and for an operator
     * writing mapping lines.
     */
    java.util.Set<String> placeholderItems() {
        return java.util.Set.copyOf(placeholders);
    }

    /**
     * The identifier of an item the translation could not place, for the log. Never null.
     *
     * <p>The damage value rides along because it is half of the name for the items Bedrock never
     * flattened: {@code minecraft:bed} says nothing about which of Java's sixteen beds it is, and a
     * log line without it cannot be acted on. See {@link BedrockItemNames}.
     */
    static String nameOf(ItemData item) {
        if (item == null || item.getDefinition() == null) {
            return "an item with no definition";
        }
        String identifier = item.getDefinition().getIdentifier();
        String name = identifier == null || identifier.isEmpty()
                ? "runtime id " + item.getDefinition().getRuntimeId()
                : identifier;
        return item.getDamage() == 0 ? name : name + " damage=" + item.getDamage();
    }
}
