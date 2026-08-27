/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.List;
import java.util.Map;

/**
 * The Bedrock items that are still one item with a variant in their damage value.
 *
 * <p>The two editions name an item the same way for the great majority of the registry, which is
 * what lets the join between them be a lookup by identifier rather than a hand-written table. The
 * exceptions are the items Bedrock never flattened: Java has sixteen beds and Bedrock has one,
 * called {@code minecraft:bed}, whose colour is the damage value. A lookup by identifier alone finds
 * no Java item for it at all, and the slot is drawn empty - which is what a TNT Run player saw where
 * the green bed that leaves the game should have been.
 *
 * <p>Only the items that have actually been seen on the wire are here. A guess costs a player an
 * item drawn as the wrong one, and the log names every identifier that finds no counterpart -
 * <em>with its damage value</em> - so the next one to add is one line away rather than one
 * assumption away.
 */
final class BedrockItemNames {
    /**
     * The sixteen dye colours in the order both editions number them.
     *
     * <p>Bedrock's colour index and Java's {@code DyeColor} ordinal are the same sequence, which is
     * why this is a list rather than a mapping: white is 0 in both and black is 15 in both.
     */
    private static final List<String> COLOURS = List.of(
            "white", "orange", "magenta", "light_blue",
            "yellow", "lime", "pink", "gray",
            "light_gray", "cyan", "purple", "blue",
            "brown", "green", "red", "black");

    /**
     * The Bedrock items whose damage value is a dye colour, and the Java suffix that colour makes.
     *
     * <p>A bed is the one seen live. It is kept as a map rather than a special case because the
     * shape is the point: the next such item is a line here, and getting the shape right once is
     * what makes that true.
     */
    private static final Map<String, String> COLOURED_BY_DAMAGE = Map.of(
            "minecraft:bed", "_bed");

    private BedrockItemNames() {
    }

    /**
     * The Java identifier for one Bedrock item, which is nearly always the identifier it arrived
     * with.
     *
     * <p>A damage value outside the range its item allows falls back to the identifier unchanged,
     * so an unexpected value is a slot the log names rather than a wrong item drawn.
     */
    static String javaIdentifier(String bedrockIdentifier, int damage) {
        if (bedrockIdentifier == null) {
            return null;
        }
        String suffix = COLOURED_BY_DAMAGE.get(bedrockIdentifier);
        if (suffix == null || damage < 0 || damage >= COLOURS.size()) {
            return bedrockIdentifier;
        }
        return "minecraft:" + COLOURS.get(damage) + suffix;
    }
}
