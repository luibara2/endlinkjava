/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class BedrockStandIns {
    private static final Object[] BIT = {(byte) 0, (byte) 1};
    private static final Object[] FOUR = numbers(4);
    private static final Object[] SIX = numbers(6);
    private static final Object[] SIXTEEN = numbers(16);
    private static final Object[] SIDES = {"south", "west", "north", "east"};
    private static final Object[] AXES = {"x", "y", "z"};
    private static final Object[] HALVES = {"bottom", "top"};
    private static final Object[] TORCHES = {"unknown", "west", "east", "north", "south", "top"};
    private static final Object[] CORNERS = {"none", "inner_left", "inner_right", "outer_left", "outer_right"};
    private static final Object[] JOINS = {"none", "short", "tall"};
    private static final Object[] THICKNESS = {"base", "frustum", "merge", "middle", "tip"};
    private static final Object[] FACES = {"down", "up", "north", "south", "west", "east"};
    private static final String SIDE = "minecraft:cardinal_direction";
    private static final Map<String, String> SHAPED_COLOURS = Map.ofEntries(
            Map.entry("white", "quartz"), Map.entry("orange", "acacia"), Map.entry("magenta", "purpur"),
            Map.entry("light_blue", "prismarine_brick"), Map.entry("yellow", "bamboo"),
            Map.entry("lime", "oxidized_cut_copper"), Map.entry("pink", "cherry"),
            Map.entry("gray", "deepslate_tile"), Map.entry("light_gray", "andesite"),
            Map.entry("cyan", "warped"), Map.entry("purple", "crimson"), Map.entry("blue", "dark_prismarine"),
            Map.entry("brown", "dark_oak"), Map.entry("green", "mossy_cobblestone"),
            Map.entry("red", "red_nether_brick"), Map.entry("black", "polished_blackstone"));
    private static final Map<String, String> ITEMS = new HashMap<>();
    private static final List<StandIn> ALL = build();
    private static final List<StandIn> NEWER = buildNewer();

    record StandIn(int hash, int relative) {
    }

    private BedrockStandIns() {
    }

    static List<StandIn> all() {
        return ALL;
    }

    static List<StandIn> newer() {
        return NEWER;
    }

    static String item(String identifier) {
        return ITEMS.get(identifier);
    }

    private static List<StandIn> build() {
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
        return List.copyOf(all);
    }

    private static List<StandIn> buildNewer() {
        List<StandIn> all = new ArrayList<>();
        for (Map.Entry<String, String> colour : SHAPED_COLOURS.entrySet()) {
            for (String kind : List.of("_concrete", "_wool")) {
                cut(all, colour.getKey() + kind, colour.getKey() + kind, colour.getValue());
            }
        }
        for (String kind : List.of("calcite", "polished_calcite", "polished_calcite_brick")) {
            cut(all, kind, "calcite", "diorite");
            wall(all, kind, "diorite");
        }
        cut(all, "snow_brick", "snow", "quartz");
        wall(all, "snow_brick", "diorite");
        cut(all, "packed_ice_brick", "packed_ice", "prismarine_brick");
        wall(all, "packed_ice_brick", "prismarine");
        add(all, "polished_calcite", "calcite");
        add(all, "polished_calcite_bricks", "calcite");
        add(all, "snow_bricks", "snow");
        add(all, "packed_ice_bricks", "packed_ice");
        add(all, "chiseled_packed_ice", "packed_ice");
        add(all, "chiseled_soulshale", "soul_soil");
        add(all, "disc_press", "jukebox", Set.of(SIDE), SIDE, SIDES);
        add(all, "red_shrub", "crimson_roots");
        add(all, "calcite_pillar", "quartz_pillar", "pillar_axis", AXES);
        add(all, "brittle_ice", "frosted_ice", "age", FOUR);
        add(all, "ice_crystal", "amethyst_cluster", "minecraft:block_face", FACES);
        add(all, "icicle", "pointed_dripstone", Set.of("attached_bit"), "attached_bit", BIT,
                "dripstone_thickness", THICKNESS, "hanging", BIT);
        ITEMS.put("minecraft:shelf_mushroom", "minecraft:brown_mushroom");
        for (int side = 0; side < SIDES.length; side++) {
            for (int growth = 0; growth < 2; growth++) {
                all.add(new StandIn(
                        hash("shelf_mushroom", Map.of(SIDE, SIDES[side], "growth", growth)),
                        hash("cocoa", Map.of("direction", (side + 2) % 4, "age", growth * 2))));
            }
        }
        return List.copyOf(all);
    }

    private static void cut(List<StandIn> all, String name, String full, String shaped) {
        add(all, name + "_slab", shaped + "_slab", "minecraft:vertical_half", HALVES);
        add(all, name + "_double_slab", full, Set.of("minecraft:vertical_half"),
                "minecraft:vertical_half", HALVES);
        String stairs = shaped.equals("prismarine_brick") ? "prismarine_bricks_stairs" : shaped + "_stairs";
        add(all, name + "_stairs", stairs, "upside_down_bit", BIT, "weirdo_direction", FOUR);
        add(all, name + "_stairs", stairs, Set.of("minecraft:corner"), "minecraft:corner", CORNERS,
                "upside_down_bit", BIT, "weirdo_direction", FOUR);
    }

    private static void wall(List<StandIn> all, String name, String relative) {
        add(all, name + "_wall", relative + "_wall", "wall_connection_type_east", JOINS,
                "wall_connection_type_north", JOINS, "wall_connection_type_south", JOINS,
                "wall_connection_type_west", JOINS, "wall_post_bit", BIT);
    }

    private static void wood(List<StandIn> all, String kind, Object... states) {
        add(all, "poplar_" + kind, "birch_" + kind, states);
    }

    private static void add(List<StandIn> all, String name, String relative, Object... states) {
        add(all, name, relative, Set.of(), states);
    }

    private static void add(
            List<StandIn> all, String name, String relative, Set<String> dropped, Object... states) {
        ITEMS.put("minecraft:" + name, "minecraft:" + relative);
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
            Map<String, Object> kept = new HashMap<>(combination);
            kept.keySet().removeAll(dropped);
            all.add(new StandIn(hash(name, combination), hash(relative, kept)));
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
