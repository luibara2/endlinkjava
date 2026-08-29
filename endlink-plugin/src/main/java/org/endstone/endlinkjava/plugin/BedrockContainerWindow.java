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
 * A chest, a barrel or anything else the backend opens in front of the player.
 *
 * <p>Java draws such a window as the container's own slots followed by the player's pack and hotbar,
 * numbered from zero straight through - so slot {@code size} is the first slot of the player's pack
 * whatever {@code size} happens to be, and the same physical slot has a different number in every
 * window the player opens. Bedrock does the opposite: it keeps every container separate, never
 * renumbers anything, and names a slot in a request by the <em>kind</em> of container it is in. So
 * this class is the join, and its lower half is the same {@link BedrockInventory} the player window
 * draws, seen through different numbers.
 *
 * <p>The armour and the off hand are deliberately absent: Java's chest menu has no slots for them,
 * so nothing can be clicked there and nothing is sent.
 *
 * <p><b>How big the window is comes from the backend, not from the kind of block.</b> Bedrock's
 * {@code ContainerOpenPacket} says what sort of container it is and never how many slots it has -
 * a chest and a double chest are both {@code CONTAINER} - so the size is taken from the contents
 * that follow it, which is the one statement of it on the wire.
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
     * Where a crafting table's 3x3 grid lives inside Bedrock's UI container.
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

    private final int bedrockContainerId;
    private final ContainerType type;
    private final int javaWindowId;
    private final int size;
    private final ContainerSlotType slotType;
    private final int menuId;
    private final Java776Text title;
    private final BedrockInventory player;
    private final JavaWindow.CraftingGrid grid;
    private final ItemData[] raw;
    private final ItemStack[] slots;

    private BedrockContainerWindow(
            int bedrockContainerId,
            ContainerType type,
            int javaWindowId,
            int size,
            ContainerSlotType slotType,
            int menuId,
            Java776Text title,
            BedrockInventory player,
            JavaWindow.CraftingGrid grid
    ) {
        this.bedrockContainerId = bedrockContainerId;
        this.type = type;
        this.javaWindowId = javaWindowId;
        this.size = size;
        this.slotType = slotType;
        this.menuId = menuId;
        this.title = title;
        this.player = player;
        this.grid = grid;
        this.raw = new ItemData[size];
        this.slots = new ItemStack[size];
    }

    /**
     * What one Bedrock container kind is on the other side: the Java menu that draws it, the kind of
     * slot a request names its slots by, and what the window is called.
     *
     * <p>Every field here is decided by the pair of editions rather than chosen. The menu decides how
     * many slots a Java client draws and must therefore match the size the backend sent; the slot
     * type is what the backend validates a click against; the title is a translation key so the
     * client writes it in its own language, which is also the only way to name a window whose real
     * name this side never learns - Bedrock keeps a container's custom name in the block entity and
     * says nothing about it when the container is opened.
     */
    record Kind(int menuSlots, String menu, ContainerSlotType slotType, String titleKey) {
    }

    /**
     * The Java menu that draws a Bedrock container of this kind and size, or empty for a container
     * this does not model.
     *
     * <p>The ones left out are the windows whose slots mean something - a furnace's fuel, an anvil's
     * two inputs and its result, a merchant's trade - each of which Bedrock addresses with a slot
     * kind of its own and Java lays out its own way. Refusing to draw one is better than drawing a
     * chest with its contents in it: the player would be able to move an item into a slot that means
     * something else entirely.
     *
     * <p>A shulker box is the one knowingly wrong case. Bedrock opens it as an ordinary
     * {@code CONTAINER} of 27 slots, exactly as it opens a chest, and nothing in the packet
     * distinguishes them - so it is drawn as a chest, which is the right shape and the wrong name.
     */
    static Optional<Kind> kindOf(ContainerType type, int size) {
        if (type == null || size <= 0 || size > MAX_CONTAINER_SLOTS) {
            return Optional.empty();
        }
        return switch (type) {
            case CONTAINER, MINECART_CHEST, CHEST_BOAT -> Optional.of(chestOf(size, type));
            case HOPPER, MINECART_HOPPER -> size == 5
                    ? Optional.of(new Kind(5, "minecraft:hopper",
                            ContainerSlotType.LEVEL_ENTITY, "container.hopper"))
                    : Optional.empty();
            case DISPENSER -> size == 9
                    ? Optional.of(new Kind(9, "minecraft:generic_3x3",
                            ContainerSlotType.LEVEL_ENTITY, "container.dispenser"))
                    : Optional.empty();
            case DROPPER -> size == 9
                    ? Optional.of(new Kind(9, "minecraft:generic_3x3",
                            ContainerSlotType.LEVEL_ENTITY, "container.dropper"))
                    : Optional.empty();
            case CRAFTER -> size == 9
                    ? Optional.of(new Kind(9, "minecraft:crafter_3x3",
                            ContainerSlotType.CRAFTER_BLOCK_CONTAINER, "container.crafter"))
                    : Optional.empty();
            default -> Optional.empty();
        };
    }

    /**
     * A chest-shaped window of any size, rounded up to whole rows of nine.
     *
     * <p>Java has one menu per row count and nothing between them, so a container whose size is not
     * a multiple of nine is drawn in the next menu up and its extra slots are left empty - which is
     * a window with a blank corner rather than a window with items missing from it.
     */
    private static Kind chestOf(int size, ContainerType type) {
        int rows = Math.min(6, (size + 8) / 9);
        String menu = "minecraft:generic_9x" + rows;
        String titleKey = switch (type) {
            case MINECART_CHEST -> "container.minecart";
            case CHEST_BOAT -> "container.chestBoat";
            default -> rows > 3 ? "container.chestDouble" : "container.chest";
        };
        return new Kind(rows * 9, menu, ContainerSlotType.LEVEL_ENTITY, titleKey);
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
            Java776Facts facts,
            BedrockInventory player
    ) {
        Optional<Kind> kind = kindOf(type, size);
        if (kind.isEmpty()) {
            return Optional.empty();
        }
        OptionalInt menuId = facts.menuId(kind.get().menu());
        if (menuId.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new BedrockContainerWindow(
                bedrockContainerId,
                type,
                javaWindowId,
                kind.get().menuSlots(),
                kind.get().slotType(),
                menuId.getAsInt(),
                Java776Text.translatable(kind.get().titleKey(), List.of()),
                player,
                null));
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
        return Optional.of(new BedrockContainerWindow(
                bedrockContainerId,
                ContainerType.WORKBENCH,
                javaWindowId,
                WORKBENCH_SLOTS,
                // Its grid is the UI container's crafting input, which is also what the backend's
                // answer to a click in it names - so this is what a response is matched against.
                ContainerSlotType.CRAFTING_INPUT,
                menuId.getAsInt(),
                Java776Text.translatable("container.crafting", List.of()),
                player,
                WORKBENCH_GRID));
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

    /** How many slots the container itself has, before the player's own begin. */
    int size() {
        return size;
    }

    /** The kind of slot a request names this container's slots by. */
    ContainerSlotType slotType() {
        return slotType;
    }

    /** The Java menu that draws this window. */
    int menuId() {
        return menuId;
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
        return size + PLAYER_SLOTS;
    }

    /**
     * Which Java slot of the player's own window one of this window's slots really is, or
     * {@link #NOT_THE_PLAYERS} for one of the container's own.
     *
     * <p>The pack comes first and the hotbar after it, which is the order Java lays every window out
     * in and the opposite of the order Bedrock numbers the same slots in.
     */
    int playerSlot(int windowSlot) {
        if (windowSlot < size || windowSlot >= slotCount()) {
            return NOT_THE_PLAYERS;
        }
        int within = windowSlot - size;
        return within < PACK_SLOTS
                ? BedrockInventory.JAVA_PACK_START + within
                : BedrockInventory.JAVA_HOTBAR_START + (within - PACK_SLOTS);
    }

    /** What {@link #playerSlot(int)} answers for a slot of the container itself. */
    static final int NOT_THE_PLAYERS = -1;

    /** A crafting table draws a grid; a chest draws none. */
    @Override
    public Optional<JavaWindow.CraftingGrid> craftingGrid() {
        return Optional.ofNullable(grid);
    }

    /**
     * Which of this window's slots the backend's answer about one of its own slots is about, or
     * empty when the answer is about a slot this window does not draw.
     *
     * <p>For every window but the crafting table the two numbers are the same one: a chest's slots
     * are addressed by their index and drawn in that order. A crafting table's are not - its grid is
     * a run of the UI container beginning at {@link #BEDROCK_WORKBENCH_START}, and its first drawn
     * slot is the result, which is not a slot of that container at all.
     */
    OptionalInt windowSlotOfBedrockSlot(ContainerSlotType kind, int index) {
        if (kind != slotType) {
            return OptionalInt.empty();
        }
        if (grid == null) {
            return index >= 0 && index < size ? OptionalInt.of(index) : OptionalInt.empty();
        }
        int within = index - grid.bedrockStart();
        return within >= 0 && within < grid.slots()
                ? OptionalInt.of(JavaWindow.JAVA_GRID_START + within)
                : OptionalInt.empty();
    }

    /** Where one slot of the player's own window is drawn in this one, or empty for the rest. */
    @Override
    public OptionalInt windowSlotOfPlayerSlot(int javaSlot) {
        if (javaSlot >= BedrockInventory.JAVA_PACK_START
                && javaSlot < BedrockInventory.JAVA_HOTBAR_START) {
            return OptionalInt.of(size + (javaSlot - BedrockInventory.JAVA_PACK_START));
        }
        if (javaSlot >= BedrockInventory.JAVA_HOTBAR_START
                && javaSlot < BedrockInventory.JAVA_HOTBAR_START + HOTBAR_SLOTS) {
            return OptionalInt.of(
                    size + PACK_SLOTS + (javaSlot - BedrockInventory.JAVA_HOTBAR_START));
        }
        // The armour, the off hand and the crafting grid, none of which a chest window draws.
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
        ItemStack translated = player.translate(item).orElse(null);
        raw[windowSlot] = item;
        if (java.util.Objects.equals(slots[windowSlot], translated)) {
            return OptionalInt.empty();
        }
        slots[windowSlot] = translated;
        return OptionalInt.of(windowSlot);
    }

    /**
     * What one slot holds after the backend has accepted a move: the same item, a new count and a
     * new stack network id. See {@link BedrockInventory#applyResponse(int, int, int)} - the id is
     * what the next move in the same plan has to name.
     */
    OptionalInt applyResponse(int windowSlot, int count, int netId) {
        if (windowSlot < 0 || windowSlot >= slotCount()) {
            return OptionalInt.empty();
        }
        return set(windowSlot, BedrockInventory.restack(rawItem(windowSlot), count, netId));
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
        if (grid == null) {
            return Optional.of(new BedrockInventory.BedrockSlot(slotType, windowSlot));
        }
        // A crafting table: the squares of the grid, and a result slot that is no slot at all. What
        // is in the result was never put there, and taking it is a recipe being crafted rather than
        // a stack being moved - see BedrockInventory.JAVA_CRAFTING_RESULT.
        return grid.holds(windowSlot)
                ? Optional.of(new BedrockInventory.BedrockSlot(
                        slotType, grid.bedrockStart() + windowSlot - JavaWindow.JAVA_GRID_START))
                : Optional.empty();
    }

    @Override
    public List<ItemStack> contents() {
        List<ItemStack> all = new ArrayList<>(slotCount());
        for (int slot = 0; slot < size; slot++) {
            all.add(slots[slot]);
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
