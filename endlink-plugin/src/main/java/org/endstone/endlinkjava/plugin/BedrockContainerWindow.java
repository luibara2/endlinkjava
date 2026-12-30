/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemStack;
import org.endstone.endlinkjava.protocol.latest.Java776Facts;
import org.endstone.endlinkjava.protocol.latest.Java776Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * A chest, a furnace, an anvil or anything else the backend opens in front of the player.
 *
 * <p>Java draws such a window as the container's own slots followed by the player's pack and hotbar,
 * numbered from zero straight through - so slot {@code menuSlots} is the first slot of the player's
 * pack whatever {@code menuSlots} happens to be, and the same physical slot has a different number
 * in every window the player opens. Bedrock does the opposite: it keeps every container separate,
 * never renumbers anything, and names a slot in a request by the <em>kind</em> of container it is
 * in. So this class is the join, and its lower half is the same {@link BedrockInventory} the player
 * window draws, seen through different numbers.
 *
 * <p>The armour and the off hand are deliberately absent: no window here has slots for them, so
 * nothing can be clicked there and nothing is sent.
 *
 * <p><b>Bedrock numbers a window's slots twice, and the two numberings are different.</b> That is
 * the whole reason {@link Address} exists, and it is the fact that made every window but a chest
 * hard:
 *
 * <ul>
 *   <li>{@code InventoryContentPacket} carries the window's contents as a plain list, indexed from
 *       zero within that container - a furnace sends three, an anvil three, a beacon one.</li>
 *   <li>An {@code ItemStackRequest} names a slot by a {@link ContainerSlotType} <em>and an index
 *       that is not that one</em>: it is a position in one fixed, game-wide numbering shared by
 *       every window. A real 1.26.44 client on this wire sends {@code ANVIL_INPUT[1]}, not
 *       {@code ANVIL_INPUT[0]}, and {@code LOOM_MATERIAL[11]} for the loom's third slot.</li>
 * </ul>
 *
 * <p>For a chest the two coincide, which is why the chest path worked without anyone noticing there
 * were two numbers. For everything else they do not, and an address carries both.
 *
 * <p><b>How big the window is comes from the backend, not from the kind of block.</b> Bedrock's
 * {@code ContainerOpenPacket} says what sort of container it is and never how many slots it has -
 * a chest and a double chest are both {@code CONTAINER} - so the size is taken from the contents
 * that follow it, which is the one statement of it on the wire. For the kinds whose size is fixed
 * the count that arrived is checked against the count that kind must have, and a window that does
 * not match is refused rather than drawn short.
 */
final class BedrockContainerWindow implements JavaWindow {
    /** The three rows of the player's pack, which every container window carries under its own slots. */
    static final int PACK_SLOTS = 27;
    /** The hotbar, which comes last in a Java container window as it does in the player's own. */
    static final int HOTBAR_SLOTS = BedrockInventory.JAVA_HOTBAR_SLOTS;
    /** How many of the player's own slots a container window draws: the pack and the hotbar. */
    static final int PLAYER_SLOTS = PACK_SLOTS + HOTBAR_SLOTS;
    /** The largest container a Java generic menu can draw, which is a double chest. */
    static final int MAX_CONTAINER_SLOTS = 54;

    /**
     * Where a crafting table's 3x3 grid lives inside Bedrock's UI numbering.
     *
     * <p>Read off a real client at a crafting table on this wire, four recipes over, rather than
     * inferred from where the player's own 2x2 is. A wooden pickaxe consumed {@code CRAFTING_INPUT}
     * 32, 33, 34, 36 and 39; a wooden axe consumed 32, 33, 35, 36 and 39; a wooden pressure plate
     * consumed 32 and 33. Laid out three to a row from 32 those are exactly the pickaxe's top row
     * and centre column, the axe's left-hand corner, and the plate's two side by side - and no other
     * layout of nine squares fits all three.
     */
    static final int BEDROCK_WORKBENCH_START = 32;

    /** A crafting table's own slots: the result and the nine squares of its grid. */
    static final int WORKBENCH_SLOTS = 10;

    /** Where a crafting table's grid is, said once for everything that has to address it. */
    static final JavaWindow.CraftingGrid WORKBENCH_GRID =
            new JavaWindow.CraftingGrid(3, 3, BEDROCK_WORKBENCH_START);

    /**
     * One slot of a window as both editions name it.
     *
     * <p>Every field is measured or derived, never chosen. See {@link #kindOf} for where each of
     * them came from.
     *
     * @param requestType  how an {@code ItemStackRequest} names this slot's container, or null for a
     *                     slot Bedrock will not accept a move out of or into - which is a result
     *                     slot, since Bedrock does not move a stack out of one at all
     * @param requestIndex this slot's position in Bedrock's fixed game-wide slot numbering, which is
     *                     what a request carries beside the type
     * @param contentIndex this slot's position in the container's own contents, which is what
     *                     {@code InventoryContentPacket} and {@code InventorySlotPacket} carry, or
     *                     {@link #NOT_SENT} for a slot the backend never states
     */
    record Address(ContainerSlotType requestType, int requestIndex, int contentIndex) {
        /** A slot the backend sends no contents for: a crafting grid, and every computed result. */
        static final int NOT_SENT = -1;

        /** A slot with no request address, which no click may move a stack out of or into. */
        static Address drawnOnly(int contentIndex) {
            return new Address(null, -1, contentIndex);
        }

        /** A slot Bedrock addresses but never states the contents of. */
        static Address requestedOnly(ContainerSlotType type, int requestIndex) {
            return new Address(type, requestIndex, NOT_SENT);
        }

        boolean addressable() {
            return requestType != null;
        }

        boolean sent() {
            return contentIndex != NOT_SENT;
        }
    }

    /**
     * What one Bedrock container kind is on the other side: the Java menu that draws it, where each
     * of its slots is on both sides, and what the window is called.
     *
     * <p>The menu decides how many slots a Java client draws and must therefore match the layout's
     * length; the title is a translation key so the client writes it in its own language, which is
     * also the only way to name a window whose real name this side never learns - Bedrock keeps a
     * container's custom name in the block entity and says nothing about it when the container is
     * opened.
     *
     * @param slots        one entry per slot the Java menu draws, in Java's own order
     * @param contentSlots how many entries the backend's {@code InventoryContentPacket} must carry
     */
    record Kind(String menu, String titleKey, Address[] slots, int contentSlots, WindowData data,
            Combiner combiner) {
        Kind(String menu, String titleKey, Address[] slots, int contentSlots) {
            this(menu, titleKey, slots, contentSlots, WindowData.NONE, null);
        }

        Kind(String menu, String titleKey, Address[] slots, int contentSlots, WindowData data) {
            this(menu, titleKey, slots, contentSlots, data, null);
        }

        int menuSlots() {
            return slots.length;
        }
    }

    /**
     * A window whose result slot is made rather than moved.
     *
     * <p>Bedrock does not carry a stack out of an anvil, a grindstone or a loom: the result is a
     * <em>craft</em>, and the item arrives from {@code CREATED_OUTPUT[50]} under the request's own
     * id, exactly as a crafting table's does. So a click on one of these slots cannot be planned as
     * a move and has to be recognised before the comparison that would refuse it.
     *
     * <p>Read off a real 1.26.44 client renaming an item on this wire. An anvil's whole request is
     * {@code CRAFT_RECIPE_OPTIONAL}, one {@code CONSUME} per occupied input, and the take - with no
     * {@code CRAFT_RESULTS_DEPRECATED} echo, which every other craft carries and this one does not.
     *
     * @param resultSlot the Java slot the result is drawn in
     * @param inputSlots the Java slots a craft spends, in the order the client's own request lists
     * @param named      whether the request carries the typed name beside it, which an anvil does
     */
    record Combiner(int resultSlot, int[] inputSlots, boolean named, Craft craft) {
        Combiner(int resultSlot, int[] inputSlots, boolean named) {
            this(resultSlot, inputSlots, named, Craft.ANVIL);
        }
    }

    enum Craft {
        ANVIL(false), GRINDSTONE(false), SMITHING(true), STONECUTTER(true), TRADE(true), CARTOGRAPHY(true), LOOM(false);

        private final boolean computedHere;

        Craft(boolean computedHere) {
            this.computedHere = computedHere;
        }

        boolean computedHere() {
            return computedHere;
        }
    }

    /**
     * The half of a window that is not slots: a furnace's fire and arrow, an anvil's cost in levels,
     * a beacon's level, a brewing stand's bubbles.
     *
     * <p>Both editions carry these as a little array of numbers belonging to the window, and
     * <b>both number them their own way</b> - which is the same shape of problem as the slots and
     * needs the same kind of table. A Java client draws nothing at all where it has not been told,
     * so a furnace that really was smelting drew a cold fire and a motionless arrow until this
     * existed.
     *
     * @param javaOfBedrock   the Java property each Bedrock property is, indexed by the Bedrock one,
     *                        with {@link #NOT_DRAWN} for a Bedrock property Java has nowhere to put
     * @param onOpen          properties Java needs that Bedrock never sends, as id/value pairs
     */
    record WindowData(int[] javaOfBedrock, int[] onOpen) {
        /** A window with no numbers of its own, which is a chest and most others. */
        static final WindowData NONE = new WindowData(new int[0], new int[0]);

        /** A Bedrock property with no Java counterpart, which is left undrawn rather than guessed. */
        static final int NOT_DRAWN = -1;

        /** Which Java property one of Bedrock's is, or empty for one this window does not draw. */
        OptionalInt javaProperty(int bedrockProperty) {
            if (bedrockProperty < 0 || bedrockProperty >= javaOfBedrock.length) {
                return OptionalInt.empty();
            }
            int java = javaOfBedrock[bedrockProperty];
            return java == NOT_DRAWN ? OptionalInt.empty() : OptionalInt.of(java);
        }
    }

    /**
     * The three that cook, whose four Java numbers are three of Bedrock's and one constant.
     *
     * <p>Java's order is its own and was read out of the pinned client rather than counted:
     * {@code AbstractFurnaceMenu.isLit} reads property 0, {@code getLitProgress} divides 0 by 1, and
     * {@code getBurnProgress} divides 2 by 3. So 0 is how much fire is left, 1 is how much there was,
     * 2 is how far the smelt has got and 3 is how far it has to go.
     *
     * <p>Bedrock's are the vendored protocol's own constants: {@code FURNACE_TICK_COUNT} 0,
     * {@code FURNACE_LIT_TIME} 1, {@code FURNACE_LIT_DURATION} 2.
     *
     * <p><b>The fourth is not on the wire at all.</b> Bedrock never states how long a smelt takes,
     * because its own client knows; Java's divides by it and draws no arrow at all when it is zero.
     * The value sent is the vanilla cooking time of that block - 200 ticks in a furnace and 100 in
     * the two fast ones - which is the same number on both editions and is what makes the arrow move
     * at the speed the smelt really is going. A backend whose recipes cook for some other time draws
     * an arrow at the wrong speed and smelts correctly, which is the right way round for a guess
     * that cannot be avoided.
     */
    private static WindowData cookingData(int ticksToCook) {
        return new WindowData(
                new int[] {2, 0, 1},
                new int[] {JAVA_FURNACE_COOK_TOTAL, ticksToCook});
    }

    /** Java's furnace property for how long a smelt takes, which Bedrock never sends. */
    private static final int JAVA_FURNACE_COOK_TOTAL = 3;

    /** How long a smelt takes in each of the three, in ticks; the same number on both editions. */
    private static final int FURNACE_COOK_TICKS = 200;
    private static final int FAST_COOK_TICKS = 100;

    private final int bedrockContainerId;
    private final ContainerType type;
    private final int javaWindowId;
    private final Address[] layout;
    private final int menuId;
    private final WindowData data;
    private final Combiner combiner;
    private final Java776Text title;
    private final BedrockInventory player;
    private final JavaWindow.CraftingGrid grid;
    private final ItemData[] raw;
    private final ItemStack[] slots;

    private BedrockContainerWindow(
            int bedrockContainerId,
            ContainerType type,
            int javaWindowId,
            Address[] layout,
            int menuId,
            WindowData data,
            Combiner combiner,
            Java776Text title,
            BedrockInventory player,
            JavaWindow.CraftingGrid grid
    ) {
        this.bedrockContainerId = bedrockContainerId;
        this.type = type;
        this.javaWindowId = javaWindowId;
        this.layout = layout;
        this.menuId = menuId;
        this.data = data;
        this.combiner = combiner;
        this.title = title;
        this.player = player;
        this.grid = grid;
        this.raw = new ItemData[layout.length];
        this.slots = new ItemStack[layout.length];
    }

    /**
     * The Java menu that draws a Bedrock container of this kind and size, or empty for a container
     * this does not model.
     *
     * <h2>Where every number below came from</h2>
     *
     * <p><b>The Java order</b> is the game's own, read out of the pinned 26.2 client jar: each menu
     * class declares its slots as named constants - {@code AbstractFurnaceMenu.INGREDIENT_SLOT} is
     * 0, {@code FUEL_SLOT} 1, {@code RESULT_SLOT} 2; {@code AnvilMenu} 0/1/2 input, additional,
     * result; {@code CartographyTableMenu} 0/1/2 map, additional, result; {@code GrindstoneMenu}
     * 0/1/2; {@code BeaconMenu.PAYMENT_SLOT} 0; and {@code LoomMenu} adds banner, dye, pattern and
     * result in that order, which its own slot classes name by what they accept. Nothing here is
     * counted from a screenshot.
     *
     * <p><b>The Bedrock request indices</b> are measured. A real 1.26.44 client, on this wire,
     * against this backend, sent exactly these while using each block:
     * {@code FURNACE_INGREDIENT[0]}, {@code FURNACE_FUEL[1]}, {@code BLAST_FURNACE_INGREDIENT[0]},
     * {@code SMOKER_INGREDIENT[0]}, {@code ANVIL_INPUT[1]}, {@code ANVIL_MATERIAL[2]},
     * {@code LOOM_INPUT[9]}, {@code LOOM_DYE[10]}, {@code LOOM_MATERIAL[11]},
     * {@code CARTOGRAPHY_INPUT[12]}, {@code CARTOGRAPHY_ADDITIONAL[13]},
     * {@code ENCHANTING_MATERIAL[15]}, {@code GRINDSTONE_INPUT[16]},
     * {@code GRINDSTONE_ADDITIONAL[17]} and {@code BEACON_PAYMENT[27]}.
     *
     * <p>Two of the indices used here were not sent by that client and are settled by elimination
     * rather than left to a guess. {@code FURNACE_RESULT} is 2 because a furnace has three slots and
     * two of the three are measured. {@code ENCHANTING_INPUT} is 14 because every window whose
     * indices were measured occupies a contiguous run - the loom 9 to 11, the cartography table 12
     * and 13, the grindstone 16 and 17 - which leaves exactly 14 and 15 for the enchanting table's
     * exactly two slots, and 15 is measured.
     *
     * <p><b>The content order</b> - which entry of {@code InventoryContentPacket} is which slot - is
     * the window's own order, which the furnace proved: {@code raw_iron} written into content index
     * 0 and {@code coal} into content index 1 made the furnace light, so 0 is the thing being
     * smelted and 1 the fuel, exactly as Java orders them. The sizes are measured too, one open per
     * kind: furnace, blast furnace, smoker, anvil, grindstone and cartography table send three, the
     * loom four, the enchanting table two, the beacon one, a brewing stand five and a smithing table
     * three.
     *
     * <p><b>A result slot is not a slot a stack moves out of.</b> The same client never named one:
     * taking what an anvil, a grindstone, a loom or a cartography table offers is a craft, and the
     * item comes out of {@code CREATED_OUTPUT[50]}. So those results are drawn if the backend states
     * them and carry no request address, which makes a click on one a click this side refuses and
     * answers by sending the window back - not a move into a slot that means something else.
     *
     * <p>A shulker box is the one knowingly wrong case that is still drawn. Bedrock opens it as an
     * ordinary {@code CONTAINER} of 27 slots, exactly as it opens a chest, and nothing in the packet
     * distinguishes them - so it is drawn as a chest, which is the right shape and the wrong name.
     */
    static Optional<Kind> kindOf(ContainerType type, int size, Chestlike block) {
        if (type == null || size <= 0 || size > MAX_CONTAINER_SLOTS) {
            return Optional.empty();
        }
        return switch (type) {
            case CONTAINER, MINECART_CHEST, CHEST_BOAT ->
                    Optional.of(chestOf(size, type, block == null ? Chestlike.CHEST : block));
            case HOPPER, MINECART_HOPPER -> fixed(size, 5, () -> boxOf(
                    5, "minecraft:hopper", "container.hopper", ContainerSlotType.LEVEL_ENTITY));
            case DISPENSER -> fixed(size, 9, () -> boxOf(
                    9, "minecraft:generic_3x3", "container.dispenser", ContainerSlotType.LEVEL_ENTITY));
            case DROPPER -> fixed(size, 9, () -> boxOf(
                    9, "minecraft:generic_3x3", "container.dropper", ContainerSlotType.LEVEL_ENTITY));
            case CRAFTER -> fixed(size, 9, () -> boxOf(
                    9, "minecraft:crafter_3x3", "container.crafter",
                    ContainerSlotType.CRAFTER_BLOCK_CONTAINER));
            // The three that cook. Their three slots are the same three on both sides and in the
            // same order, and the result is a real slot the backend states and a stack really moves
            // out of - which makes these the only kinds here that work end to end.
            case FURNACE -> fixed(size, 3, () -> furnaceOf(
                    ContainerSlotType.FURNACE_INGREDIENT, "minecraft:furnace", "container.furnace",
                    FURNACE_COOK_TICKS));
            case BLAST_FURNACE -> fixed(size, 3, () -> furnaceOf(
                    ContainerSlotType.BLAST_FURNACE_INGREDIENT, "minecraft:blast_furnace",
                    "container.blast_furnace", FAST_COOK_TICKS));
            case SMOKER -> fixed(size, 3, () -> furnaceOf(
                    ContainerSlotType.SMOKER_INGREDIENT, "minecraft:smoker", "container.smoker",
                    FAST_COOK_TICKS));
            case BREWING_STAND -> fixed(size, 5, () -> new Kind(
                    "minecraft:brewing_stand", "container.brewing",
                    new Address[] {
                            new Address(ContainerSlotType.BREWING_RESULT, 1, 1),
                            new Address(ContainerSlotType.BREWING_RESULT, 2, 2),
                            new Address(ContainerSlotType.BREWING_RESULT, 3, 3),
                            new Address(ContainerSlotType.BREWING_INPUT, 0, 0),
                            new Address(ContainerSlotType.BREWING_FUEL, 4, 4),
                    },
                    5,
                    new WindowData(new int[] {0, 1, WindowData.NOT_DRAWN}, new int[0])));
            // Two inputs and a result that is a craft rather than a slot.
            case ANVIL -> fixed(size, 3, () -> new Kind(
                    "minecraft:anvil", "container.repair",
                    new Address[] {
                            new Address(ContainerSlotType.ANVIL_INPUT, 1, 0),
                            new Address(ContainerSlotType.ANVIL_MATERIAL, 2, 1),
                            Address.drawnOnly(2),
                    },
                    3,
                    WindowData.NONE,
                    // Its result is a craft, and it is the one that carries a typed name.
                    new Combiner(2, new int[] {0, 1}, true)));
            case GRINDSTONE -> fixed(size, 3, () -> new Kind(
                    // Not container.grindstone. Every other window here is container.<name> and
                    // this one is the exception in the game's own language file, which is why a
                    // live test drew the literal text "container.grindstone" as the window title:
                    // a Java client renders a key it has no translation for as the key.
                    "minecraft:grindstone", "container.grindstone_title",
                    new Address[] {
                            new Address(ContainerSlotType.GRINDSTONE_INPUT, 16, 0),
                            new Address(ContainerSlotType.GRINDSTONE_ADDITIONAL, 17, 1),
                            Address.drawnOnly(2),
                    },
                    3,
                    WindowData.NONE,
                    new Combiner(2, new int[] {0, 1}, false, Craft.GRINDSTONE)));
            case CARTOGRAPHY -> fixed(size, 3, () -> new Kind(
                    "minecraft:cartography_table", "container.cartography_table",
                    new Address[] {
                            new Address(ContainerSlotType.CARTOGRAPHY_INPUT, 12, 0),
                            new Address(ContainerSlotType.CARTOGRAPHY_ADDITIONAL, 13, 1),
                            Address.drawnOnly(2),
                    },
                    3,
                    WindowData.NONE,
                    new Combiner(2, new int[] {0, 1}, false, Craft.CARTOGRAPHY)));
            case LOOM -> fixed(size, 4, () -> new Kind(
                    "minecraft:loom", "container.loom",
                    new Address[] {
                            new Address(ContainerSlotType.LOOM_INPUT, 9, 0),
                            new Address(ContainerSlotType.LOOM_DYE, 10, 1),
                            new Address(ContainerSlotType.LOOM_MATERIAL, 11, 2),
                            Address.drawnOnly(3),
                    },
                    4,
                    WindowData.NONE,
                    new Combiner(3, new int[] {0, 1}, false, Craft.LOOM)));
            // Two slots and no result slot at all: on Java an enchantment is chosen with a button
            // rather than taken out of a slot. Nothing carries the offers yet, so the table draws,
            // holds an item and its lapis, and offers nothing.
            case ENCHANTMENT -> fixed(size, 2, () -> new Kind(
                    "minecraft:enchantment", "container.enchant",
                    new Address[] {
                            new Address(ContainerSlotType.ENCHANTING_INPUT, 14, 0),
                            new Address(ContainerSlotType.ENCHANTING_MATERIAL, 15, 1),
                    },
                    2));
            // Four slots on Java where Bedrock sends three, and the fourth is the result. Its
            // three request indices are measured; its three *contents* are not identified, and do
            // not need to be: a window whose items live in the UI container states its own contents
            // only at open, and at open they are always empty. A capture of a real client opening
            // one, filling all three and forging shows exactly that - the backend never speaks about
            // the smithing container again after the empty three it opens with.
            case SMITHING_TABLE -> fixed(size, 3, () -> new Kind(
                    "minecraft:smithing", "container.upgrade",
                    new Address[] {
                            new Address(ContainerSlotType.SMITHING_TABLE_TEMPLATE, 53, 2),
                            new Address(ContainerSlotType.SMITHING_TABLE_INPUT, 51, 0),
                            new Address(ContainerSlotType.SMITHING_TABLE_MATERIAL, 52, 1),
                            Address.drawnOnly(Address.NOT_SENT),
                    },
                    3,
                    WindowData.NONE,
                    new Combiner(3, new int[] {0, 1, 2}, false, Craft.SMITHING)));
            case BEACON -> fixed(size, 1, () -> new Kind(
                    "minecraft:beacon", "container.beacon",
                    new Address[] {
                            new Address(ContainerSlotType.BEACON_PAYMENT, 27, 0),
                    },
                    1));
            default -> Optional.empty();
        };
    }

    /** A kind whose size is fixed, refused outright when the backend sent a different number. */
    private static Optional<Kind> fixed(int size, int expected, java.util.function.Supplier<Kind> kind) {
        return size == expected ? Optional.of(kind.get()) : Optional.empty();
    }

    /** The three that cook, which differ only in what their ingredient slot is called. */
    private static Kind furnaceOf(
            ContainerSlotType ingredient, String menu, String titleKey, int ticksToCook) {
        return new Kind(menu, titleKey,
                new Address[] {
                        new Address(ingredient, 0, 0),
                        new Address(ContainerSlotType.FURNACE_FUEL, 1, 1),
                        new Address(ContainerSlotType.FURNACE_RESULT, 2, 2),
                },
                3,
                cookingData(ticksToCook));
    }

    /**
     * A window whose slots all mean the same thing and are numbered the same way on both sides.
     *
     * <p>A chest, a hopper, a dispenser and a crafter are all of this shape: the contents arrive in
     * the order they are drawn, and a request names the same index the contents did.
     */
    private static Kind boxOf(int slots, String menu, String titleKey, ContainerSlotType type) {
        return boxOf(slots, slots, menu, titleKey, type);
    }

    private static Kind boxOf(
            int menuSlots, int sent, String menu, String titleKey, ContainerSlotType type) {
        Address[] layout = new Address[menuSlots];
        for (int slot = 0; slot < menuSlots; slot++) {
            // A chest whose size is not a whole number of rows is drawn in the next menu up, and its
            // extra slots are not slots the backend has: neither drawn from nor addressable.
            layout[slot] = slot < sent
                    ? new Address(type, slot, slot)
                    : Address.drawnOnly(Address.NOT_SENT);
        }
        return new Kind(menu, titleKey, layout, sent);
    }

    /**
     * A chest-shaped window of any size, rounded up to whole rows of nine.
     *
     * <p>Java has one menu per row count and nothing between them, so a container whose size is not
     * a multiple of nine is drawn in the next menu up and its extra slots are left empty - which is
     * a window with a blank corner rather than a window with items missing from it.
     */
    private static Kind chestOf(int size, ContainerType type, Chestlike block) {
        int rows = Math.min(6, (size + 8) / 9);
        String menu = "minecraft:generic_9x" + rows;
        // A chest minecart and a chest boat are titled by the entity's own name rather than by a
        // container key - the game has no container.minecart and no container.chestBoat, and both
        // of those would have drawn as their own key.
        String titleKey = switch (type) {
            case MINECART_CHEST -> "entity.minecraft.chest_minecart";
            case CHEST_BOAT -> "entity.minecraft.chest_boat";
            default -> block == Chestlike.CHEST
                    ? (rows > 3 ? "container.chestDouble" : "container.chest")
                    : block.titleKey();
        };
        return boxOf(rows * 9, size, menu, titleKey, block.slotType());
    }

    /**
     * Which of the three chest-shaped blocks a {@code CONTAINER} window really is.
     *
     * <p><b>The open packet cannot say.</b> A chest, a barrel and a shulker box are all
     * {@code ContainerType.CONTAINER} of 27 slots and nothing in the packet distinguishes them - so
     * a barrel was drawn titled "Chest" and, worse, its slots were named to the backend the way a
     * chest's are.
     *
     * <p>They are not the same on the wire. A real 1.26.44 client against this backend addressed a
     * chest as {@code LEVEL_ENTITY[n]}, a barrel as {@code BARREL[n]} and a shulker box as
     * {@code SHULKER_BOX[n]} - the same index each time and a different container kind - so the
     * name was a symptom and the address was the fault.
     *
     * <p>What separates them is the block entity standing at the position the open packet carries,
     * whose {@code id} the backend states outright: {@code Chest}, {@code Barrel},
     * {@code ShulkerBox}. That is read rather than inferred, and a position nothing is remembered
     * for falls back to a chest - which is what every one of them was before this.
     */
    enum Chestlike {
        CHEST(ContainerSlotType.LEVEL_ENTITY, "container.chest"),
        BARREL(ContainerSlotType.BARREL, "container.barrel"),
        SHULKER_BOX(ContainerSlotType.SHULKER_BOX, "container.shulkerBox");

        private final ContainerSlotType slotType;
        private final String titleKey;

        Chestlike(ContainerSlotType slotType, String titleKey) {
            this.slotType = slotType;
            this.titleKey = titleKey;
        }

        ContainerSlotType slotType() {
            return slotType;
        }

        String titleKey() {
            return titleKey;
        }

        /** Which one the backend's own block entity id names, or empty for anything else. */
        static Optional<Chestlike> ofBlockEntity(String bedrockId) {
            if (bedrockId == null) {
                return Optional.empty();
            }
            return switch (bedrockId) {
                case "Chest", "EnderChest" -> Optional.of(CHEST);
                case "Barrel" -> Optional.of(BARREL);
                case "ShulkerBox" -> Optional.of(SHULKER_BOX);
                default -> Optional.empty();
            };
        }
    }

    /**
     * Opens a window for a container the backend has just sent the contents of, or empty for a kind
     * this does not model or a menu the generated facts do not name.
     *
     * @param bedrockContainerId the id the backend addresses this container by
     * @param javaWindowId       the id a Java client will name it by, which is not zero
     * @param size               how many slots the backend actually sent
     */
    static Optional<BedrockContainerWindow> open(
            int bedrockContainerId,
            int javaWindowId,
            ContainerType type,
            int size,
            Chestlike block,
            Java776Facts facts,
            BedrockInventory player
    ) {
        return open(bedrockContainerId, javaWindowId, type, size, block, "", facts, player);
    }

    static Optional<BedrockContainerWindow> open(
            int bedrockContainerId,
            int javaWindowId,
            ContainerType type,
            int size,
            Chestlike block,
            String name,
            Java776Facts facts,
            BedrockInventory player
    ) {
        Optional<Kind> kind = kindOf(type, size, block);
        if (kind.isEmpty()) {
            return Optional.empty();
        }
        OptionalInt menuId = facts.menuId(kind.get().menu());
        if (menuId.isEmpty()) {
            return Optional.empty();
        }
        BedrockContainerWindow window = new BedrockContainerWindow(
                bedrockContainerId,
                type,
                javaWindowId,
                kind.get().slots(),
                menuId.getAsInt(),
                kind.get().data(),
                kind.get().combiner(),
                name.isBlank()
                        ? Java776Text.translatable(kind.get().titleKey(), List.of())
                        : BedrockChatText.convert(name, ""),
                player,
                null);
        if (type == ContainerType.LOOM) {
            window.loomPatterns = BedrockMenuCraft.freePatterns(facts);
        }
        return Optional.of(window);
    }

    /**
     * Opens a crafting table, which is a window of a different shape from all of the above.
     *
     * <p><b>It is opened without waiting for any contents, and it has to be.</b> Every other
     * container here is opened by the {@code InventoryContentPacket} that follows the open, because
     * that packet is the only statement of how big the container is. A crafting table sends no such
     * packet - its grid lives in the UI container, which a backend never sends the contents of - so
     * an open that waited for one would wait for ever, which is what a Java player standing in front
     * of an unresponsive crafting table was seeing.
     *
     * <p>Its size is not in question either way: a crafting table is a result and nine squares on
     * both editions.
     */
    static Optional<BedrockContainerWindow> openWorkbench(
            int bedrockContainerId,
            int javaWindowId,
            Java776Facts facts,
            BedrockInventory player
    ) {
        OptionalInt menuId = facts.menuId("minecraft:crafting");
        if (menuId.isEmpty()) {
            return Optional.empty();
        }
        Address[] layout = new Address[WORKBENCH_SLOTS];
        // The result, which is no slot of any Bedrock container: what is in it was never put there,
        // and taking it is a recipe being crafted rather than a stack being moved.
        layout[JavaWindow.JAVA_RESULT_SLOT] = Address.drawnOnly(Address.NOT_SENT);
        for (int square = 0; square < WORKBENCH_GRID.slots(); square++) {
            layout[JavaWindow.JAVA_GRID_START + square] = Address.requestedOnly(
                    // Its grid is the UI container's crafting input, which is also what the
                    // backend's answer to a click in it names.
                    ContainerSlotType.CRAFTING_INPUT, BEDROCK_WORKBENCH_START + square);
        }
        return Optional.of(new BedrockContainerWindow(
                bedrockContainerId,
                ContainerType.WORKBENCH,
                javaWindowId,
                layout,
                menuId.getAsInt(),
                WindowData.NONE,
                null,
                Java776Text.translatable("container.crafting", List.of()),
                player,
                WORKBENCH_GRID));
    }

    static Optional<BedrockContainerWindow> openScreen(int bedrockContainerId, int javaWindowId,
            ContainerType type, BedrockScreen screen, boolean packsLoaded, Java776Facts facts,
            BedrockInventory player) {
        int[] slots = screen.contentSlots();
        OptionalInt menuId = facts.menuId("minecraft:generic_9x" + slots.length / 9);
        if (menuId.isEmpty()) {
            return Optional.empty();
        }
        Address[] layout = new Address[slots.length];
        for (int slot = 0; slot < slots.length; slot++) {
            layout[slot] = slots[slot] == BedrockScreen.BLANK
                    ? Address.drawnOnly(Address.NOT_SENT)
                    : new Address(ContainerSlotType.LEVEL_ENTITY, slots[slot], slots[slot]);
        }
        BedrockContainerWindow window = new BedrockContainerWindow(bedrockContainerId, type, javaWindowId,
                layout, menuId.getAsInt(), WindowData.NONE, null, screen.title(packsLoaded), player, null);
        window.rearranged = true;
        return Optional.of(window);
    }

    private boolean rearranged;

    boolean rearranged() {
        return rearranged;
    }

    OptionalInt firstFreeSlot(java.util.Set<Integer> taken) {
        int best = -1;
        for (int slot = 0; slot < layout.length; slot++) {
            ItemData held = raw[slot];
            if (!layout[slot].sent() || taken.contains(slot)
                    || held != null && !held.isNull() && held.getCount() > 0) {
                continue;
            }
            if (best < 0 || layout[slot].contentIndex() < layout[best].contentIndex()) {
                best = slot;
            }
        }
        return best < 0 ? OptionalInt.empty() : OptionalInt.of(best);
    }

    static Optional<BedrockContainerWindow> openStonecutter(
            int bedrockContainerId, int javaWindowId, Java776Facts facts, BedrockInventory player) {
        OptionalInt menuId = facts.menuId("minecraft:stonecutter");
        if (menuId.isEmpty()) {
            return Optional.empty();
        }
        Address[] layout = {
                Address.requestedOnly(ContainerSlotType.STONECUTTER_INPUT, 3),
                Address.drawnOnly(Address.NOT_SENT),
        };
        return Optional.of(new BedrockContainerWindow(
                bedrockContainerId, ContainerType.STONECUTTER, javaWindowId, layout, menuId.getAsInt(),
                WindowData.NONE, new Combiner(1, new int[] {0}, false, Craft.STONECUTTER),
                Java776Text.translatable("container.stonecutter", List.of()), player, null));
    }

    static Optional<BedrockContainerWindow> openMerchant(
            int bedrockContainerId, int javaWindowId, ContainerType type, boolean newTradingUi,
            Java776Text title,
            Java776Facts facts, BedrockInventory player) {
        OptionalInt menuId = facts.menuId("minecraft:merchant");
        if (menuId.isEmpty()) {
            return Optional.empty();
        }
        Address[] layout = {
                Address.requestedOnly(newTradingUi
                        ? ContainerSlotType.TRADE2_INGREDIENT_1 : ContainerSlotType.TRADE_INGREDIENT_1,
                        newTradingUi ? 4 : 6),
                Address.requestedOnly(newTradingUi
                        ? ContainerSlotType.TRADE2_INGREDIENT_2 : ContainerSlotType.TRADE_INGREDIENT_2,
                        newTradingUi ? 5 : 7),
                Address.drawnOnly(Address.NOT_SENT),
        };
        return Optional.of(new BedrockContainerWindow(
                bedrockContainerId, type == null ? ContainerType.TRADE : type,
                javaWindowId, layout, menuId.getAsInt(), WindowData.NONE,
                new Combiner(2, new int[] {0, 1}, false, Craft.TRADE), title, player, null));
    }

    record Mount(int columns, int entityId) {
    }

    private Mount mount;

    Mount mount() {
        return mount;
    }

    static BedrockContainerWindow openHorse(int bedrockContainerId, int javaWindowId,
            BedrockHorseScreen.Layout layout, int entityId, BedrockInventory player) {
        BedrockContainerWindow window = new BedrockContainerWindow(
                bedrockContainerId, ContainerType.HORSE, javaWindowId, layout.slots(), -1,
                WindowData.NONE, null, Java776Text.translatable("container.inventory", List.of()),
                player, null);
        window.mount = new Mount(layout.columns(), entityId);
        return window;
    }

    private BedrockTrading.Offers offers = BedrockTrading.Offers.NONE;
    private int selected = -1;
    private String inputKind = "";

    private List<String> loomPatterns = List.of();

    List<String> loomPatterns() {
        return loomPatterns;
    }

    BedrockTrading.Offers offers() {
        return offers;
    }

    void offers(BedrockTrading.Offers next) {
        offers = next;
    }

    int selected() {
        return selected;
    }

    void select(int index) {
        selected = index;
    }

    void noteInput(String kind) {
        if (!kind.equals(inputKind)) {
            inputKind = kind;
            selected = -1;
        }
    }

    /** The id the backend addresses this container by, which is what its packets carry. */
    int bedrockContainerId() {
        return bedrockContainerId;
    }

    /**
     * What kind of container the backend called it, which is what a close has to name back.
     *
     * <p>A real client echoes the kind in {@code ContainerClosePacket}, and a backend that keeps a
     * per-kind screen stack has been seen to care.
     */
    ContainerType type() {
        return type;
    }

    /** How many slots the container itself draws, before the player's own begin. */
    int size() {
        return layout.length;
    }

    /** The Java menu that draws this window. */
    int menuId() {
        return menuId;
    }

    /** The numbers this window draws beside its slots, and how the two editions number them. */
    WindowData data() {
        return data;
    }

    /** How this window's result is made, or null for one whose slots are all moves. */
    Combiner combiner() {
        return combiner;
    }

    /** What the window is called, which is a translation key rather than a name. */
    Java776Text title() {
        return title;
    }

    @Override
    public int javaWindowId() {
        return javaWindowId;
    }

    @Override
    public int slotCount() {
        return size() + PLAYER_SLOTS;
    }

    /**
     * Which of this window's slots the backend's statement about one of its own contents is about,
     * or empty for a content index this window does not draw.
     *
     * <p>For a chest the two numbers are the same one; for a furnace they are as well, by
     * coincidence rather than by rule; for an anvil, a loom or a smithing table they are not, which
     * is why this is a search of the layout rather than an addition.
     */
    OptionalInt windowSlotOfContentIndex(int contentIndex) {
        if (contentIndex < 0) {
            return OptionalInt.empty();
        }
        for (int slot = 0; slot < layout.length; slot++) {
            if (layout[slot].contentIndex() == contentIndex) {
                return OptionalInt.of(slot);
            }
        }
        return OptionalInt.empty();
    }

    /**
     * Which Java slot of the player's own window one of this window's slots really is, or
     * {@link #NOT_THE_PLAYERS} for one of the container's own.
     *
     * <p>The pack comes first and the hotbar after it, which is the order Java lays every window out
     * in and the opposite of the order Bedrock numbers the same slots in.
     */
    int playerSlot(int windowSlot) {
        if (windowSlot < size() || windowSlot >= slotCount()) {
            return NOT_THE_PLAYERS;
        }
        int within = windowSlot - size();
        return within < PACK_SLOTS
                ? BedrockInventory.JAVA_PACK_START + within
                : BedrockInventory.JAVA_HOTBAR_START + (within - PACK_SLOTS);
    }

    /** What {@link #playerSlot(int)} answers for a slot of the container itself. */
    static final int NOT_THE_PLAYERS = -1;

    /** A crafting table draws a grid; a chest and a furnace draw none. */
    @Override
    public Optional<JavaWindow.CraftingGrid> craftingGrid() {
        return Optional.ofNullable(grid);
    }

    /**
     * Which of this window's slots the backend's answer about one of its own slots is about, or
     * empty when the answer is about a slot this window does not draw.
     *
     * <p>An answer names a slot the way a request does - by the kind of container and its position
     * in Bedrock's game-wide numbering - so this is the same lookup a request address is built from,
     * read the other way round.
     */
    OptionalInt windowSlotOfBedrockSlot(ContainerSlotType kind, int index) {
        if (kind == null) {
            return OptionalInt.empty();
        }
        for (int slot = 0; slot < layout.length; slot++) {
            Address address = layout[slot];
            if (address.requestType() == kind && address.requestIndex() == index) {
                return OptionalInt.of(slot);
            }
        }
        return OptionalInt.empty();
    }

    /** Where one slot of the player's own window is drawn in this one, or empty for the rest. */
    @Override
    public OptionalInt windowSlotOfPlayerSlot(int javaSlot) {
        if (javaSlot >= BedrockInventory.JAVA_PACK_START
                && javaSlot < BedrockInventory.JAVA_HOTBAR_START) {
            return OptionalInt.of(size() + (javaSlot - BedrockInventory.JAVA_PACK_START));
        }
        if (javaSlot >= BedrockInventory.JAVA_HOTBAR_START
                && javaSlot < BedrockInventory.JAVA_HOTBAR_START + HOTBAR_SLOTS) {
            return OptionalInt.of(
                    size() + PACK_SLOTS + (javaSlot - BedrockInventory.JAVA_HOTBAR_START));
        }
        // The armour, the off hand and the crafting grid, none of which a container window draws.
        return OptionalInt.empty();
    }

    @Override
    public ItemData rawItem(int windowSlot) {
        if (windowSlot < 0 || windowSlot >= slotCount()) {
            return null;
        }
        int player = playerSlot(windowSlot);
        return player == NOT_THE_PLAYERS ? raw[windowSlot] : this.player.rawItem(player);
    }

    @Override
    public OptionalInt set(int windowSlot, ItemData item) {
        if (windowSlot < 0 || windowSlot >= slotCount()) {
            return OptionalInt.empty();
        }
        int playerJavaSlot = playerSlot(windowSlot);
        if (playerJavaSlot != NOT_THE_PLAYERS) {
            // The player's half of a container window is the player's own inventory: changing it
            // here has to change it there, or closing the window would put the old items back.
            return player.set(playerJavaSlot, item).isPresent()
                    ? OptionalInt.of(windowSlot)
                    : OptionalInt.empty();
        }
        ItemStack translated = player.translateForDisplay(item).orElse(null);
        raw[windowSlot] = item;
        if (java.util.Objects.equals(slots[windowSlot], translated)) {
            return OptionalInt.empty();
        }
        slots[windowSlot] = translated;
        return OptionalInt.of(windowSlot);
    }

    /**
     * What one slot holds after the backend has accepted a move: the same item, a new count and a
     * new stack network id, and how worn it now is when the answer bothers to say. See
     * {@link BedrockInventory#applyResponse(int, int, int, int)} - the id is what the next move in
     * the same plan has to name, and the wear is the only thing a backend ever says about
     * durability.
     */
    OptionalInt applyResponse(int windowSlot, int count, int netId, int wear) {
        if (windowSlot < 0 || windowSlot >= slotCount()) {
            return OptionalInt.empty();
        }
        return set(windowSlot, BedrockInventory.restack(rawItem(windowSlot), count, netId, wear));
    }

    @Override
    public Optional<BedrockInventory.BedrockSlot> slotAddress(int windowSlot) {
        if (windowSlot < 0 || windowSlot >= slotCount()) {
            return Optional.empty();
        }
        int playerJavaSlot = playerSlot(windowSlot);
        if (playerJavaSlot != NOT_THE_PLAYERS) {
            return BedrockInventory.bedrockSlot(playerJavaSlot);
        }
        Address address = layout[windowSlot];
        // A result slot, and a crafting table's result with it. Bedrock does not move a stack out of
        // one: what an anvil, a grindstone or a loom offers is taken by asking for the craft, and it
        // arrives from CREATED_OUTPUT rather than from the slot the preview was drawn in. Until that
        // is built, a click here is a click with nowhere true to go, and the caller answers it by
        // sending the window back rather than by moving something.
        return address.addressable()
                ? Optional.of(new BedrockInventory.BedrockSlot(
                        address.requestType(), address.requestIndex()))
                : Optional.empty();
    }

    /**
     * What the client last said this window's result slot holds, or null when it has said nothing.
     *
     * <p>Held rather than computed, and never acted on: it decides what is drawn and nothing else.
     * Taking the result is a craft built from the <em>inputs</em>, so a stale or wrong claim here
     * costs a wrong picture for one click and cannot make a wrong request.
     */
    private ItemStack predictedResult;

    /** Records what the client says its own result slot holds. */
    void predictResult(ItemStack result) {
        predictedResult = result;
    }

    @Override
    public List<ItemStack> contents() {
        List<ItemStack> all = new ArrayList<>(slotCount());
        for (int slot = 0; slot < size(); slot++) {
            all.add(slots[slot]);
        }
        /*
         * A combiner's result is the client's, and saying it is empty is a lie that stops the
         * window working.
         *
         * A Java client runs the anvil's own menu locally and works the result out for itself -
         * nothing on this wire states it, and this side has no way to compute a repair. So the
         * result slot here is always empty, and sending that emptiness to the client overwrites
         * what it had just worked out. `container_set_content` sets the slots without asking the
         * menu to recompute, so the result never comes back: it appears for the instant between the
         * click and the answer, and then goes, which is exactly what a player reported.
         *
         * What goes out instead is the client's own last claim about that slot, which it reports in
         * the changed slots of every click that touches the window. That is not this side inventing
         * an item - it is declining to contradict the one thing that does know.
         *
         * A rename is why this is not merely cosmetic: typing in the box makes the client recompute
         * and the result comes back, so before this an anvil could only ever repair something that
         * was also being renamed.
         */
        if (combiner != null && !combiner.craft().computedHere() && predictedResult != null
                && combiner.resultSlot() >= 0 && combiner.resultSlot() < all.size()) {
            all.set(combiner.resultSlot(), predictedResult);
        }
        List<ItemStack> playerContents = player.contents();
        for (int slot = BedrockInventory.JAVA_PACK_START;
                slot < BedrockInventory.JAVA_HOTBAR_START; slot++) {
            all.add(playerContents.get(slot));
        }
        for (int slot = BedrockInventory.JAVA_HOTBAR_START;
                slot < BedrockInventory.JAVA_HOTBAR_START + HOTBAR_SLOTS; slot++) {
            all.add(playerContents.get(slot));
        }
        return all;
    }
}
