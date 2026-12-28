/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Bedrock items the two editions do not call by the same name.
 *
 * <p>The two editions name an item the same way for the great majority of the registry, which is
 * what lets the join between them be a lookup by identifier rather than a hand-written table. What
 * is left is two kinds of exception, and both are here.
 *
 * <p><b>Items Bedrock never flattened.</b> Java has sixteen beds and Bedrock has one, called
 * {@code minecraft:bed}, whose colour is the damage value; the same is true of its four logs, its
 * two other logs and its six barks. A lookup by identifier alone finds no Java item for any of them
 * and the slot is drawn empty - which is what a TNT Run player saw where the green bed that leaves
 * the game should have been.
 *
 * <p><b>Items both editions flattened and named differently.</b> Bedrock's
 * {@code minecraft:hardened_clay} is Java's {@code minecraft:terracotta}, and there are a handful
 * more. These blocked 106 of this backend's crafting recipes from the recipe book, because a recipe
 * with an ingredient this side cannot name cannot honestly be listed.
 *
 * <p><b>This table is a judgement and cannot be anything else.</b> Nothing on the wire and nothing
 * in the pinned server jar states that one edition's name means the other's - the backend sends its
 * own names, the jar knows only Java's, and the pair is the one fact neither of them carries. So
 * every entry is written down rather than derived, and two things keep it honest: every Java name
 * here is checked against the generated catalog by the test suite, so a name that is not an item at
 * all cannot survive a build; and the log names every identifier that still finds no counterpart,
 * <em>with its damage value</em>, so the next one to add is one line away rather than one assumption
 * away.
 */
final class BedrockItemNames {
    /**
     * The damage value that means "any of them", which an ingredient uses to accept a whole family.
     *
     * <p>A recipe that takes any log names the log once with this in its damage, so the answer for
     * it is not one item but all of them - and a book entry that offered only the first would tell a
     * player carrying spruce that they cannot make what they can.
     */
    static final int ANY_DAMAGE = 32_767;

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

    /** The Bedrock items whose damage value is a dye colour, and the Java suffix it makes. */
    private static final Map<String, String> COLOURED_BY_DAMAGE = Map.of(
            "minecraft:bed", "_bed");

    /**
     * The Bedrock items whose damage value is a variant, and the Java item each value names.
     *
     * <p>The three wood families Bedrock still keeps as one item apiece. The order is Bedrock's own
     * numbering, and a value outside the list is left unnamed rather than guessed at - which is why
     * the stripped variants, which Bedrock keeps elsewhere in the same item, are absent rather than
     * approximated.
     */
    private static final Map<String, List<String>> VARIANTS_BY_DAMAGE = Map.of(
            "minecraft:log", List.of(
                    "minecraft:oak_log", "minecraft:spruce_log",
                    "minecraft:birch_log", "minecraft:jungle_log"),
            "minecraft:log2", List.of(
                    "minecraft:acacia_log", "minecraft:dark_oak_log"),
            "minecraft:wood", List.of(
                    "minecraft:oak_wood", "minecraft:spruce_wood",
                    "minecraft:birch_wood", "minecraft:jungle_wood",
                    "minecraft:acacia_wood", "minecraft:dark_oak_wood"));

    /**
     * The items both editions flattened and then called different things.
     *
     * <p>Every one of these was named by the log as an ingredient no recipe could be listed for, and
     * every one is the same block under two names rather than a near-enough substitute. What is
     * deliberately absent is anything that is not: {@code minecraft:lodestone_compass} is a compass
     * that remembers a place and Java keeps that in the item's components rather than in its name,
     * so there is no Java item to point it at and a plain compass is not one.
     */
    private static final Map<String, String> RENAMED = renamed();

    private static Map<String, String> renamed() {
        Map<String, String> named = new LinkedHashMap<>();
        named.put("minecraft:brick_block", "minecraft:bricks");
        named.put("minecraft:end_bricks", "minecraft:end_stone_bricks");
        // A blank map. Bedrock keeps the drawn one as minecraft:filled_map, which Java calls
        // the same thing, and the blank one under a name Java does not use - so this is the
        // one of the pair that needs saying. Named live: a player carrying one saw paper.
        named.put("minecraft:empty_map", "minecraft:map");
        named.put("minecraft:hardened_clay", "minecraft:terracotta");
        named.put("minecraft:netherbrick", "minecraft:nether_brick");
        named.put("minecraft:normal_stone_slab", "minecraft:stone_slab");
        named.put("minecraft:red_nether_brick", "minecraft:red_nether_bricks");
        named.put("minecraft:slime", "minecraft:slime_block");
        named.put("minecraft:prismarine_bricks_stairs", "minecraft:prismarine_brick_stairs");
        named.put("minecraft:waxed_copper", "minecraft:waxed_copper_block");
        named.put("minecraft:wooden_door", "minecraft:oak_door");
        named.put("minecraft:chest_boat", "minecraft:oak_chest_boat");
        named.put("minecraft:zombie_pigman_spawn_egg", "minecraft:zombified_piglin_spawn_egg");
        named.put("minecraft:fence_gate", "minecraft:oak_fence_gate");
        named.put("minecraft:wooden_button", "minecraft:oak_button");
        named.put("minecraft:wooden_pressure_plate", "minecraft:oak_pressure_plate");
        named.put("minecraft:trapdoor", "minecraft:oak_trapdoor");
        named.put("minecraft:boat", "minecraft:oak_boat");
        named.put("minecraft:sign", "minecraft:oak_sign");
        named.put("minecraft:frame", "minecraft:item_frame");
        named.put("minecraft:glow_frame", "minecraft:glow_item_frame");
        named.put("minecraft:grass_path", "minecraft:dirt_path");
        named.put("minecraft:lit_pumpkin", "minecraft:jack_o_lantern");
        named.put("minecraft:melon_block", "minecraft:melon");
        named.put("minecraft:noteblock", "minecraft:note_block");
        named.put("minecraft:web", "minecraft:cobweb");
        named.put("minecraft:deadbush", "minecraft:dead_bush");
        named.put("minecraft:waterlily", "minecraft:lily_pad");
        named.put("minecraft:golden_rail", "minecraft:powered_rail");
        named.put("minecraft:magma", "minecraft:magma_block");
        named.put("minecraft:snow_layer", "minecraft:snow");
        named.put("minecraft:snow", "minecraft:snow_block");
        named.put("minecraft:yellow_flower", "minecraft:dandelion");
        named.put("minecraft:quartz_ore", "minecraft:nether_quartz_ore");
        named.put("minecraft:silver_glazed_terracotta", "minecraft:light_gray_glazed_terracotta");
        named.put("minecraft:undyed_shulker_box", "minecraft:shulker_box");
        return Map.copyOf(named);
    }

    /**
     * The name of one dye colour by the index both editions give it, or null for anything else.
     *
     * <p>Read by {@link BedrockBannerColours} for a backend that still names its wool by that index
     * rather than by the colour.
     */
    static String colourName(int index) {
        return index >= 0 && index < COLOURS.size() ? COLOURS.get(index) : null;
    }

    /** Whether a word is one of the sixteen, which is what says a name really is a coloured one. */
    static boolean isColourName(String colour) {
        return colour != null && COLOURS.contains(colour);
    }

    private BedrockItemNames() {
    }

    /** Every Java name written down here, for the test that checks each one is really an item. */
    static List<String> allJavaNames() {
        List<String> names = new ArrayList<>(RENAMED.values());
        for (List<String> variants : VARIANTS_BY_DAMAGE.values()) {
            names.addAll(variants);
        }
        for (String suffix : COLOURED_BY_DAMAGE.values()) {
            for (String colour : COLOURS) {
                names.add("minecraft:" + colour + suffix);
            }
        }
        return List.copyOf(names);
    }

    /**
     * The Java identifier for one Bedrock item, which is nearly always the one it arrived with.
     *
     * <p>The first of {@link #javaIdentifiers}: what a single slot holds is one item, whatever a
     * recipe that accepts a family of them would take.
     */
    static String javaIdentifier(String bedrockIdentifier, int damage) {
        List<String> names = javaIdentifiers(bedrockIdentifier, damage);
        return names.isEmpty() ? bedrockIdentifier : names.get(0);
    }

    /**
     * Every Java item one Bedrock item and damage value can be.
     *
     * <p>One of them for a named variant, all of them for the wildcard damage a recipe uses to
     * accept a whole family, and the identifier unchanged for the great majority that need no entry
     * here at all.
     *
     * <p>A damage value outside the range its item allows falls back to the identifier unchanged, so
     * an unexpected value is a slot the log names rather than a wrong item drawn.
     */
    static List<String> javaIdentifiers(String bedrockIdentifier, int damage) {
        if (bedrockIdentifier == null) {
            return List.of();
        }
        if ("minecraft:arrow".equals(bedrockIdentifier) && damage > 0 && damage != ANY_DAMAGE) {
            return List.of("minecraft:tipped_arrow");
        }
        String renamed = RENAMED.get(bedrockIdentifier);
        if (renamed != null) {
            return List.of(renamed);
        }
        List<String> variants = VARIANTS_BY_DAMAGE.get(bedrockIdentifier);
        if (variants != null) {
            return oneOrAll(variants, damage);
        }
        String suffix = COLOURED_BY_DAMAGE.get(bedrockIdentifier);
        if (suffix != null) {
            List<String> coloured = new ArrayList<>(COLOURS.size());
            for (String colour : COLOURS) {
                coloured.add("minecraft:" + colour + suffix);
            }
            return oneOrAll(coloured, damage);
        }
        return List.of(bedrockIdentifier);
    }

    private static List<String> oneOrAll(List<String> family, int damage) {
        if (damage == ANY_DAMAGE) {
            return family;
        }
        return damage >= 0 && damage < family.size() ? List.of(family.get(damage)) : List.of();
    }
}
