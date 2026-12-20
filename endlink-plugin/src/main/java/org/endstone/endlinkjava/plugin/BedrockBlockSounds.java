/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class BedrockBlockSounds {
    record Block(String identifier, Map<String, Object> states, String material, String door) {
    }

    private static final List<String> WOODS = List.of(
            "oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "bamboo",
            "crimson", "warped", "pale_oak");
    private static final List<String> COLOURS = List.of(
            "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray",
            "cyan", "purple", "blue", "brown", "green", "red", "black");
    private static final List<String> FACINGS = List.of("south", "west", "north", "east");

    private static final Map<Integer, Block> BY_HASH = build();

    private BedrockBlockSounds() {
    }

    static Block of(int hashedRuntimeId) {
        return BY_HASH.get(hashedRuntimeId);
    }

    static Map<Integer, Block> all() {
        return BY_HASH;
    }

    private static Map<Integer, Block> build() {
        Map<Integer, Block> blocks = new HashMap<>();
        for (String wood : WOODS) {
            String material = switch (wood) {
                case "cherry" -> "cherry_wood";
                case "bamboo" -> "bamboo_wood";
                case "crimson", "warped" -> "nether_wood";
                default -> "wood";
            };
            String door = switch (wood) {
                case "cherry" -> "cherry_wood";
                case "bamboo" -> "bamboo_wood";
                case "crimson", "warped" -> "nether_wood";
                default -> "wooden";
            };
            plain(blocks, wood + "_planks", material);
            doors(blocks, wood.equals("oak") ? "wooden_door" : wood + "_door", material, door);
            trapdoors(blocks, wood.equals("oak") ? "trapdoor" : wood + "_trapdoor", material, door);
            gates(blocks, wood.equals("oak") ? "fence_gate" : wood + "_fence_gate", material,
                    door.equals("wooden") ? "" : door);
            if (material.equals("nether_wood")) {
                pillar(blocks, wood + "_stem", "stem");
            } else {
                pillar(blocks, wood.equals("bamboo") ? "bamboo_block" : wood + "_log", material);
            }
        }
        doors(blocks, "iron_door", "metal", "iron");
        doors(blocks, "copper_door", "copper", "copper");
        trapdoors(blocks, "iron_trapdoor", "metal", "iron");
        trapdoors(blocks, "copper_trapdoor", "copper", "copper");
        for (String colour : COLOURS) {
            plain(blocks, colour + "_wool", "wool");
            plain(blocks, colour + "_carpet", "wool");
            plain(blocks, colour + "_stained_glass", "glass");
        }
        for (String name : List.of("glass", "glowstone", "sea_lantern", "glass_pane")) {
            plain(blocks, name, "glass");
        }
        for (String name : List.of("sand", "red_sand", "soul_sand", "snow")) {
            plain(blocks, name, name.equals("snow") ? "snow" : name.equals("soul_sand") ? "soul_sand" : "sand");
        }
        for (String name : List.of("gravel", "dirt", "clay", "coarse_dirt")) {
            plain(blocks, name, "gravel");
        }
        for (String name : List.of("stone", "cobblestone", "mossy_cobblestone", "andesite", "granite", "diorite",
                "stone_bricks", "smooth_stone", "brick_block", "sandstone", "obsidian", "end_stone", "coal_ore",
                "iron_ore", "gold_ore", "diamond_ore")) {
            plain(blocks, name, "stone");
        }
        for (String colour : COLOURS) {
            plain(blocks, colour + "_concrete", "stone");
            plain(blocks, colour + "_terracotta", "stone");
        }
        plain(blocks, "moss_block", "moss");
        plain(blocks, "slime", "slime_block");
        plain(blocks, "honey_block", "honey_block");
        plain(blocks, "grass_block", "grass");
        plain(blocks, "netherrack", "netherrack");
        plain(blocks, "iron_block", "iron");
        plain(blocks, "gold_block", "metal");
        plain(blocks, "diamond_block", "metal");
        plain(blocks, "emerald_block", "metal");
        plain(blocks, "netherite_block", "netherite_block");
        plain(blocks, "bookshelf", "wood");
        plain(blocks, "crafting_table", "wood");
        return Map.copyOf(blocks);
    }

    private static void plain(Map<Integer, Block> blocks, String name, String material) {
        add(blocks, name, Map.of(), material, "");
    }

    private static void pillar(Map<Integer, Block> blocks, String name, String material) {
        for (String axis : List.of("x", "y", "z")) {
            add(blocks, name, Map.of("pillar_axis", axis), material, "");
        }
    }

    private static void doors(Map<Integer, Block> blocks, String name, String material, String door) {
        for (String facing : FACINGS) {
            for (int bits = 0; bits < 8; bits++) {
                Map<String, Object> states = new LinkedHashMap<>();
                states.put("minecraft:cardinal_direction", facing);
                states.put("door_hinge_bit", (byte) (bits & 1));
                states.put("open_bit", (byte) (bits >> 1 & 1));
                states.put("upper_block_bit", (byte) (bits >> 2 & 1));
                add(blocks, name, states, material, door);
            }
        }
    }

    private static void trapdoors(Map<Integer, Block> blocks, String name, String material, String door) {
        for (int direction = 0; direction < 4; direction++) {
            for (int bits = 0; bits < 4; bits++) {
                Map<String, Object> states = new LinkedHashMap<>();
                states.put("direction", direction);
                states.put("open_bit", (byte) (bits & 1));
                states.put("upside_down_bit", (byte) (bits >> 1 & 1));
                add(blocks, name, states, material, door);
            }
        }
    }

    private static void gates(Map<Integer, Block> blocks, String name, String material, String door) {
        for (String facing : FACINGS) {
            for (int bits = 0; bits < 4; bits++) {
                Map<String, Object> states = new LinkedHashMap<>();
                states.put("minecraft:cardinal_direction", facing);
                states.put("in_wall_bit", (byte) (bits & 1));
                states.put("open_bit", (byte) (bits >> 1 & 1));
                add(blocks, name, states, material, door);
            }
        }
    }

    private static void add(Map<Integer, Block> blocks, String name, Map<String, Object> states,
            String material, String door) {
        String identifier = "minecraft:" + name;
        blocks.put(BedrockBlockHash.of(identifier, states), new Block(identifier, states, material, door));
    }
}
