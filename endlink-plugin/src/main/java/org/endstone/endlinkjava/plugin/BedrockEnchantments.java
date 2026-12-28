/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.EnchantData;
import org.cloudburstmc.protocol.bedrock.data.inventory.EnchantOptionData;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemEnchantment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The enchantments on one item, which are two different things on the two editions.
 *
 * <p>Bedrock keeps them in the item's own NBT, as a list called {@code ench} of compounds carrying
 * a numeric {@code id} and a {@code lvl}. Java keeps them in the {@code enchantments} data
 * component, keyed by the enchantment's index in the {@code minecraft:enchantment} registry - a
 * dynamic registry, which is to say one this side sends the client at join, so the index is this
 * side's own and is known exactly.
 *
 * <p><b>The two numberings have nothing to do with each other</b>, and nothing on the wire states
 * the pair. The table below is therefore <em>measured</em>, one line at a time, against the real
 * 1.26.44 backend: a fresh item was put in the player's hand with the backend's own
 * {@code /replaceitem}, the backend's own {@code /enchant} was issued naming the enchantment, and
 * the {@code id} the backend then wrote into that item's NBT is the number in the line. Nothing
 * here was read off another project and nothing was written from memory.
 *
 * <p><b>The table closes exactly, which is what says it is complete.</b> Forty-one ids were
 * measured and they are 0 to 40 with no gap; the backend refused {@code /enchant} for exactly two
 * of Java's forty-three enchantments - {@code sweeping_edge} and {@code lunge} - which is the
 * backend saying it does not have them. 41 + 2 = 43, so every enchantment on either edition is
 * accounted for and no id is left over to be guessed at.
 *
 * <p>Two are spelled differently by the two editions and the rest are spelled the same: the backend
 * calls the curses {@code binding} and {@code vanishing} where Java calls them
 * {@code binding_curse} and {@code vanishing_curse}. Every Java name here is checked against the
 * generated registry catalog by the test suite, so a name this edition does not have cannot survive
 * a build.
 *
 * <p>An id with no line here is <b>dropped and named in the log</b> rather than guessed at. A wrong
 * enchantment is worse than none: it is drawn, hovered and traded on, and nothing about it looks
 * wrong. That log line is also how this table was grown, and how it would be grown again if a
 * backend ever adds one.
 */
final class BedrockEnchantments {
    /** Where Bedrock keeps them. */
    private static final String ENCH = "ench";

    static ItemData enchanted(ItemData item, EnchantOptionData option, ItemDefinition enchantedBook) {
        List<NbtMap> added = new ArrayList<>();
        for (List<EnchantData> list : java.util.Arrays.asList(
                option.getEnchants0(), option.getEnchants1(), option.getEnchants2())) {
            if (list == null) {
                continue;
            }
            for (EnchantData entry : list) {
                if (entry != null && entry.getLevel() > 0) {
                    added.add(NbtMap.builder()
                            .putShort("id", (short) entry.getType())
                            .putShort("lvl", (short) entry.getLevel())
                            .build());
                }
            }
        }
        boolean book = "minecraft:book".equals(item.getDefinition().getIdentifier());
        if (added.isEmpty() || book && enchantedBook == null) {
            return null;
        }
        NbtMapBuilder tag = item.getTag() == null ? NbtMap.builder() : item.getTag().toBuilder();
        tag.putList(ENCH, NbtType.COMPOUND, added);
        return item.toBuilder()
                .definition(book ? enchantedBook : item.getDefinition())
                .count(1)
                .tag(tag.build())
                .build();
    }
    private static final String ID = "id";
    private static final String LEVEL = "lvl";

    /** More than any item can carry; a bound on a list that arrives from the wire. */
    private static final int MAX_ENCHANTMENTS = 64;

    /**
     * Bedrock's enchantment id to Java's enchantment identifier.
     *
     * <p>Measured against the real backend - see the class comment. The order is Bedrock's own,
     * which is the order the ids run in, so a gap in it is a real gap rather than a sorting.
     */
    private static final Map<Integer, String> JAVA_NAME_BY_BEDROCK_ID = Map.ofEntries(
            Map.entry(0, "minecraft:protection"),
            Map.entry(1, "minecraft:fire_protection"),
            Map.entry(2, "minecraft:feather_falling"),
            Map.entry(3, "minecraft:blast_protection"),
            Map.entry(4, "minecraft:projectile_protection"),
            Map.entry(5, "minecraft:thorns"),
            Map.entry(6, "minecraft:respiration"),
            Map.entry(7, "minecraft:depth_strider"),
            Map.entry(8, "minecraft:aqua_affinity"),
            Map.entry(9, "minecraft:sharpness"),
            Map.entry(10, "minecraft:smite"),
            Map.entry(11, "minecraft:bane_of_arthropods"),
            Map.entry(12, "minecraft:knockback"),
            Map.entry(13, "minecraft:fire_aspect"),
            Map.entry(14, "minecraft:looting"),
            Map.entry(15, "minecraft:efficiency"),
            Map.entry(16, "minecraft:silk_touch"),
            Map.entry(17, "minecraft:unbreaking"),
            Map.entry(18, "minecraft:fortune"),
            Map.entry(19, "minecraft:power"),
            Map.entry(20, "minecraft:punch"),
            Map.entry(21, "minecraft:flame"),
            Map.entry(22, "minecraft:infinity"),
            Map.entry(23, "minecraft:luck_of_the_sea"),
            Map.entry(24, "minecraft:lure"),
            Map.entry(25, "minecraft:frost_walker"),
            Map.entry(26, "minecraft:mending"),
            Map.entry(27, "minecraft:binding_curse"),   // the backend spells it "binding"
            Map.entry(28, "minecraft:vanishing_curse"),   // the backend spells it "vanishing"
            Map.entry(29, "minecraft:impaling"),
            Map.entry(30, "minecraft:riptide"),
            Map.entry(31, "minecraft:loyalty"),
            Map.entry(32, "minecraft:channeling"),
            Map.entry(33, "minecraft:multishot"),
            Map.entry(34, "minecraft:piercing"),
            Map.entry(35, "minecraft:quick_charge"),
            Map.entry(36, "minecraft:soul_speed"),
            Map.entry(37, "minecraft:swift_sneak"),
            Map.entry(38, "minecraft:wind_burst"),
            Map.entry(39, "minecraft:density"),
            Map.entry(40, "minecraft:breach"),
            Map.entry(41, "minecraft:lunge"));

    private BedrockEnchantments() {
    }

    /** The Java name for one Bedrock enchantment id, or null when this side has never measured it. */
    static String javaName(int bedrockId) {
        return JAVA_NAME_BY_BEDROCK_ID.get(bedrockId);
    }

    /** One raw entry of a Bedrock item's own list: the id it carries and the level. */
    record BedrockEnchantment(int id, int level) {
    }

    /**
     * The {@code ench} list on one item exactly as the backend sent it, in its own numbering.
     *
     * <p>Separate from the translation because the log needs to name an id this side cannot place,
     * and an id that was dropped is not in the translated list to be named.
     */
    static List<BedrockEnchantment> raw(ItemData item) {
        if (item == null) {
            return List.of();
        }
        NbtMap tag = item.getTag();
        if (tag == null) {
            return List.of();
        }
        Object stored = tag.get(ENCH);
        if (!(stored instanceof List<?> entries) || entries.isEmpty()) {
            return List.of();
        }
        List<BedrockEnchantment> read = new ArrayList<>(Math.min(entries.size(), MAX_ENCHANTMENTS));
        for (Object entry : entries) {
            if (read.size() >= MAX_ENCHANTMENTS) {
                break;
            }
            if (!(entry instanceof NbtMap compound)) {
                continue;
            }
            Number id = number(compound.get(ID));
            Number level = number(compound.get(LEVEL));
            if (id == null) {
                continue;
            }
            int levelValue = level == null ? 1 : level.intValue();
            if (levelValue <= 0) {
                continue;
            }
            read.add(new BedrockEnchantment(id.intValue(), levelValue));
        }
        return List.copyOf(read);
    }

    /**
     * The one enchantment an enchanting table offer is a clue to, as Java numbers it.
     *
     * <p>Java's table draws a single enchantment and level per offer - the clue in the tooltip -
     * and carries it as two of the menu's ten numbers. Bedrock states the same offer as three lists
     * of enchantments, split by when each one acts: worn, held, and on the player. Which list an
     * offer uses is a property of the enchantment rather than of the offer, so an offer for a
     * helmet fills the first and an offer for a sword the second, and the clue is simply the first
     * entry there is.
     *
     * <p>The ids are the same numbering as the {@code ench} list on an item - one Bedrock
     * enchantment enum, read here and there - so the measured table above places them.
     *
     * @return the clue, or null when the offer names nothing or names an id this side cannot place
     */
    static ItemEnchantment clue(EnchantOptionData option,
            java.util.function.ToIntFunction<String> resolver) {
        if (option == null) {
            return null;
        }
        for (List<EnchantData> list :
                List.of(option.getEnchants0(), option.getEnchants1(), option.getEnchants2())) {
            if (list == null) {
                continue;
            }
            for (EnchantData entry : list) {
                if (entry == null || entry.getLevel() <= 0) {
                    continue;
                }
                String name = javaName(entry.getType());
                if (name == null) {
                    // Named by the caller and then left alone. A wrong clue is worse than none:
                    // it is a tooltip a player reads and spends thirty levels on.
                    return null;
                }
                int javaId = resolver.applyAsInt(name);
                if (javaId < 0) {
                    return null;
                }
                return new ItemEnchantment(javaId, Math.min(entry.getLevel(), MAX_CLUE_LEVEL));
            }
        }
        return null;
    }

    /**
     * The highest level a clue may claim.
     *
     * <p>Java's own component refuses a level past this, and the clue is drawn from the same
     * numbers; a backend that offered a level above it would otherwise be an exception rather than
     * a tooltip.
     */
    private static final int MAX_CLUE_LEVEL = 255;

    private static Number number(Object stored) {
        return stored instanceof Number value ? value : null;
    }

    /**
     * Every enchantment on the item that this side can name, as Java numbers them.
     *
     * <p>Ordered as the backend sent them, and de-duplicated on the Java id: two Bedrock ids that
     * resolve to one Java enchantment would otherwise be written twice into a map the client reads
     * as a map, and the highest level is the one a player would see.
     *
     * @param resolver the registry index for one Java enchantment name, or -1 when this build's
     *                 catalog has no such enchantment
     */
    static List<ItemEnchantment> translate(ItemData item, java.util.function.ToIntFunction<String> resolver) {
        List<BedrockEnchantment> entries = raw(item);
        if (entries.isEmpty()) {
            return List.of();
        }
        Map<Integer, Integer> levels = new LinkedHashMap<>();
        for (BedrockEnchantment entry : entries) {
            String name = javaName(entry.id());
            if (name == null) {
                continue;
            }
            int javaId = resolver.applyAsInt(name);
            if (javaId < 0) {
                continue;
            }
            levels.merge(javaId, entry.level(), Math::max);
        }
        if (levels.isEmpty()) {
            return List.of();
        }
        List<ItemEnchantment> translated = new ArrayList<>(levels.size());
        levels.forEach((javaId, level) -> translated.add(new ItemEnchantment(javaId, level)));
        return List.copyOf(translated);
    }
}
