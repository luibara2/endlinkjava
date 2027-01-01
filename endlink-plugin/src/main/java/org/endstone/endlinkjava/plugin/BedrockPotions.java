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

    private static final int[] COLOURS = {
            -1, -1, -1, -1, 0xc2ff66, 0xc2ff66, 0xf6f6f6, 0xf6f6f6, 0xfdff84, 0xfdff84,
            0xfdff84, 0xff9900, 0xff9900, 0x33ebff, 0x33ebff, 0x33ebff, 0x8bafe0, 0x8bafe0,
            0x8bafe0, 0x8e7be8, 0x8e7be8, 0x8e7be8, 0x98dac0, 0x98dac0, 0xf82423, 0xf82423,
            0xa9656a, 0xa9656a, 0x87a363, 0x87a363, 0x87a363, 0xcd5cab, 0xcd5cab, 0xcd5cab,
            0xffc700, 0xffc700, 0xffc700, 0x484d48, 0x484d48, 0x59c106, 0xf3cfb9, 0xf3cfb9,
            0xbdc9ff, 0x78695a, 0x99ffa3, 0x8c9b8c};

    private static final int OPAQUE = 0xff000000;

    private BedrockPotions() {
    }

    static int arrowColour(int display) {
        int variant = display - 1;
        return variant >= 0 && variant < JAVA_POTIONS.length && JAVA_POTIONS[variant] >= 0
                ? OPAQUE | COLOURS[JAVA_POTIONS[variant]] : -1;
    }

    static ItemExtra extra(String identifier, int damage) {
        int variant = "minecraft:arrow".equals(identifier) ? damage - 1
                : BOTTLES.contains(identifier) ? damage : -1;
        return variant >= 0 && variant < JAVA_POTIONS.length && JAVA_POTIONS[variant] >= 0
                ? new ItemExtra.Potion(JAVA_POTIONS[variant])
                : null;
    }
}
