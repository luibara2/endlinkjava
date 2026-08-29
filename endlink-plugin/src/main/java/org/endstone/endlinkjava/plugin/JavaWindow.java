/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemStack;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * One window as a Java client sees it: a flat run of slots, each with a Bedrock address behind it.
 *
 * <p>Java has exactly one shape for every window it draws - a numbered run of slots that
 * {@code container_set_content} fills at once - and Bedrock has none: it keeps the hotbar, the pack,
 * the armour, the off hand and whatever block is open as separate containers, and names a slot in a
 * request by the <em>kind</em> of container rather than by which window is on the screen. So a
 * window here is the join between the two: the Java numbering a client clicks in, and what each of
 * those numbers is called on the other side.
 *
 * <p>Two implement it. {@link BedrockInventory} is the player's own window, which is open from the
 * moment they join and has the crafting grid, the armour and the off hand in it;
 * {@link BedrockContainerWindow} is a chest, a barrel or anything else the backend opens, whose own
 * slots come first and whose lower half is the same player inventory seen through different numbers.
 * A click is translated the same way for both, which is the whole reason this exists.
 */
interface JavaWindow {
    /**
     * Where the crafting result stands in a window that draws a grid, which is its very first slot.
     *
     * <p>True of both windows that have one, and not a coincidence: Java lays the player's own
     * window and its crafting table out the same way at the top - the result, then the grid, then
     * everything else - and only the size of the grid differs.
     */
    int JAVA_RESULT_SLOT = 0;

    /** Where the grid itself begins, which is the slot after the result. */
    int JAVA_GRID_START = 1;

    /**
     * The crafting grid a window draws: how big it is, and where Bedrock keeps it.
     *
     * <p>Bedrock puts every grid in the one UI container and tells the two apart by where in it they
     * begin - the player's own 2x2 at 28 and a crafting table's 3x3 at 32 - which is the one fact
     * here that was read off a real client rather than reasoned out. See
     * {@link BedrockInventory#BEDROCK_CRAFTING_START} and
     * {@link BedrockContainerWindow#BEDROCK_WORKBENCH_START}.
     *
     * @param bedrockStart the UI slot the top left square of the grid is
     */
    record CraftingGrid(int width, int height, int bedrockStart) {
        int slots() {
            return width * height;
        }

        /** Whether one of this window's slots is a square of the grid. */
        boolean holds(int windowSlot) {
            return windowSlot >= JAVA_GRID_START && windowSlot < JAVA_GRID_START + slots();
        }
    }

    /** The container id a Java client names this window by. Zero is the player's own. */
    int javaWindowId();

    /** The crafting grid this window draws, or empty for one with none. */
    default Optional<CraftingGrid> craftingGrid() {
        return Optional.empty();
    }

    /**
     * Where one slot of the player's own inventory is drawn in this window, or empty for a slot it
     * does not draw.
     *
     * <p>Every window carries the player's pack and hotbar under its own slots and numbers them from
     * its own beginning, so the same physical slot has a different number in each. What no window
     * but the player's own draws is the armour, the off hand and the player's own 2x2 grid.
     */
    OptionalInt windowSlotOfPlayerSlot(int javaSlot);

    /** How many slots the Java client draws, which is what {@code container_set_content} carries. */
    int slotCount();

    /** What the backend last said is in one slot, in its own terms, or null for nothing. */
    ItemData rawItem(int windowSlot);

    /**
     * Puts one item in one slot.
     *
     * @return the window slot, if what a Java client would draw there changed
     */
    OptionalInt set(int windowSlot, ItemData item);

    /**
     * How Bedrock addresses one of this window's slots, or empty for a slot it has no name for.
     *
     * <p>The crafting grid and its result are the empty ones: Bedrock keeps them in a container this
     * does not model, and a click on one of them has nowhere true to go.
     */
    Optional<BedrockInventory.BedrockSlot> slotAddress(int windowSlot);

    /** Every slot at once, in the Java numbering, ready for {@code container_set_content}. */
    List<ItemStack> contents();
}
