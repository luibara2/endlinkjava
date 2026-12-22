/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class BedrockStandIns {
    private static final Object[] BIT = {(byte) 0, (byte) 1};
    private static final Object[] FOUR = numbers(4);
    private static final Object[] SIX = numbers(6);
    private static final Object[] SIXTEEN = numbers(16);
    private static final Object[] SIDES = {"south", "west", "north", "east"};
    private static final Object[] AXES = {"x", "y", "z"};
    private static final Object[] HALVES = {"bottom", "top"};
    private static final Object[] TORCHES = {"unknown", "west", "east", "north", "south", "top"};
    private static final String SIDE = "minecraft:cardinal_direction";

    record StandIn(int hash, int relative) {
    }

    private BedrockStandIns() {
    }

    static List<StandIn> all() {
        List<StandIn> all = new ArrayList<>();
        wood(all, "planks");
        wood(all, "fence");
        wood(all, "button", "button_pressed_bit", BIT, "facing_direction", SIX);
        wood(all, "trapdoor", "direction", FOUR, "open_bit", BIT, "upside_down_bit", BIT);
        wood(all, "slab", "minecraft:vertical_half", HALVES);
        wood(all, "double_slab", "minecraft:vertical_half", HALVES);
        wood(all, "standing_sign", "ground_sign_direction", SIXTEEN);
        wood(all, "wall_sign", "facing_direction", SIX);
        wood(all, "hanging_sign", "attached_bit", BIT, "facing_direction", SIX,
                "ground_sign_direction", SIXTEEN, "hanging", BIT);
        wood(all, "shelf", SIDE, SIDES, "powered_bit", BIT, "powered_shelf_type", FOUR);
        wood(all, "pressure_plate", "redstone_signal", SIXTEEN);
        wood(all, "door", "door_hinge_bit", BIT, SIDE, SIDES, "open_bit", BIT, "upper_block_bit", BIT);
        wood(all, "stairs", "upside_down_bit", BIT, "weirdo_direction", FOUR);
        wood(all, "sapling", "age_bit", BIT);
        wood(all, "fence_gate", "in_wall_bit", BIT, SIDE, SIDES, "open_bit", BIT);
        for (String kind : List.of("log", "wood")) {
            wood(all, kind, "pillar_axis", AXES);
            add(all, "stripped_poplar_" + kind, "stripped_birch_" + kind, "pillar_axis", AXES);
        }
        for (String colour : List.of("red", "orange", "yellow")) {
            add(all, colour + "_poplar_leaves", "birch_leaves", "persistent_bit", BIT, "update_bit", BIT);
        }
        for (String glass : List.of("", "white_stained_", "orange_stained_", "magenta_stained_",
                "light_blue_stained_", "yellow_stained_", "lime_stained_", "pink_stained_", "gray_stained_",
                "light_gray_stained_", "cyan_stained_", "purple_stained_", "blue_stained_", "brown_stained_",
                "green_stained_", "red_stained_", "black_stained_")) {
            add(all, "hard_" + glass + "glass", glass + "glass");
            add(all, "hard_" + glass + "glass_pane", glass + "glass_pane");
        }
        for (String torch : List.of("colored_torch_blue", "colored_torch_green", "colored_torch_purple",
                "colored_torch_red", "underwater_torch")) {
            add(all, torch, "torch", "torch_facing_direction", TORCHES);
        }
        for (int side = 0; side < SIDES.length; side++) {
            for (Object head : BIT) {
                for (Object occupied : BIT) {
                    all.add(new StandIn(
                            hash("straw_bed", Map.of(SIDE, SIDES[side], "head_piece_bit", head,
                                    "occupied_bit", occupied)),
                            hash("bed", Map.of("direction", side, "head_piece_bit", head,
                                    "occupied_bit", occupied))));
                }
            }
        }
        return all;
    }

    private static void wood(List<StandIn> all, String kind, Object... states) {
        add(all, "poplar_" + kind, "birch_" + kind, states);
    }

    private static void add(List<StandIn> all, String name, String relative, Object... states) {
        List<Map<String, Object>> combinations = new ArrayList<>();
        combinations.add(Map.of());
        for (int at = 0; at < states.length; at += 2) {
            List<Map<String, Object>> wider = new ArrayList<>();
            for (Map<String, Object> combination : combinations) {
                for (Object value : (Object[]) states[at + 1]) {
                    Map<String, Object> next = new HashMap<>(combination);
                    next.put((String) states[at], value);
                    wider.add(next);
                }
            }
            combinations = wider;
        }
        for (Map<String, Object> combination : combinations) {
            all.add(new StandIn(hash(name, combination), hash(relative, combination)));
        }
    }

    private static int hash(String name, Map<String, Object> states) {
        return BedrockBlockHash.of("minecraft:" + name, states);
    }

    private static Object[] numbers(int count) {
        Object[] numbers = new Object[count];
        for (int number = 0; number < count; number++) {
            numbers[number] = number;
        }
        return numbers;
    }
}
