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
    /** The container id a Java client names this window by. Zero is the player's own. */
    int javaWindowId();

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
