/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemExtra;

import java.util.Set;

final class BedrockPotions {
    private static final Set<String> BOTTLES = Set.of(
            "minecraft:potion", "minecraft:splash_potion", "minecraft:lingering_potion");

    private static final int[] JAVA_POTIONS = {
            0, 1, 1, 2, 3, 4, 5, 6, 7, 8,
            9, 10, 11, 12, 13, 14, 15, 16, 17, 22,
            23, 24, 25, 26, 27, 28, 29, 30, 31, 32,
            33, 34, 35, 36, 37, 38, -1, 19, 20, 21,
            40, 41, 18, 42, 43, 44, 45};

    private BedrockPotions() {
    }

    static ItemExtra extra(String identifier, int damage) {
        int variant = "minecraft:arrow".equals(identifier) ? damage - 1
                : BOTTLES.contains(identifier) ? damage : -1;
        return variant >= 0 && variant < JAVA_POTIONS.length && JAVA_POTIONS[variant] >= 0
                ? new ItemExtra.Potion(JAVA_POTIONS[variant])
                : null;
    }
}
