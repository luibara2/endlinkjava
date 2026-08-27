/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.Map;

/**
 * What the other edition calls an entity kind, in Java's own words.
 *
 * <p>Almost nothing has to be here. The two editions agree on the identifier for the overwhelming
 * majority of entities - {@code minecraft:pig} is {@code minecraft:pig} on both - so the identifier
 * an {@code AddEntityPacket} carries is looked up in Java's own entity registry unchanged, and this
 * is only the list of the ones where that is not true.
 *
 * <p>That is why this is a short hand-written table rather than a generated artifact: what would be
 * generated is a mapping that is the identity function nearly everywhere, and the exceptions are not
 * derivable from either side's data anyway. They are historical names Bedrock kept when Java renamed
 * them, and a few things one edition has and the other does not.
 *
 * <p>An identifier that is in neither this table nor Java's registry is answered with null, and the
 * caller names it once. That line is the list of what to add next, which is the same shape of
 * handling {@link BedrockSounds} and the block entities use.
 */
final class BedrockEntityTypes {
    /**
     * The Bedrock identifiers Java spells differently.
     *
     * <p>Every one of these is a name Java changed and Bedrock did not: {@code zombie_pigman} became
     * {@code zombified_piglin}, {@code evocation_illager} became {@code evoker}, the experience orb
     * lost its {@code xp_} prefix. The fishing bobber and the ender-eye signal are the same object
     * under two names, and {@code ender_crystal} is the end crystal.
     */
    private static final Map<String, String> RENAMED = Map.ofEntries(
            Map.entry("minecraft:zombie_pigman", "minecraft:zombified_piglin"),
            Map.entry("minecraft:evocation_illager", "minecraft:evoker"),
            Map.entry("minecraft:vindicator", "minecraft:vindicator"),
            Map.entry("minecraft:tropicalfish", "minecraft:tropical_fish"),
            Map.entry("minecraft:ender_crystal", "minecraft:end_crystal"),
            Map.entry("minecraft:eye_of_ender_signal", "minecraft:eye_of_ender"),
            Map.entry("minecraft:fishing_hook", "minecraft:fishing_bobber"),
            Map.entry("minecraft:xp_orb", "minecraft:experience_orb"),
            Map.entry("minecraft:xp_bottle", "minecraft:experience_bottle"),
            Map.entry("minecraft:thrown_trident", "minecraft:trident"),
            Map.entry("minecraft:lingering_potion", "minecraft:lingering_potion"),
            Map.entry("minecraft:splash_potion", "minecraft:splash_potion"),
            Map.entry("minecraft:shulker_bullet", "minecraft:shulker_bullet"),
            Map.entry("minecraft:moving_block", "minecraft:falling_block"),
            Map.entry("minecraft:villager_v2", "minecraft:villager"),
            Map.entry("minecraft:zombie_villager_v2", "minecraft:zombie_villager"));

    private BedrockEntityTypes() {
    }

    /**
     * The Java identifier for a Bedrock one, or null when there is none to look up.
     *
     * <p>Answering with the identifier itself for everything not renamed is the whole point: the
     * caller then asks Java's own registry, and an identifier Java does not know - a Bedrock-only
     * kind such as {@code minecraft:npc} - falls out there rather than needing a listing here.
     */
    static String javaIdentifier(String bedrockIdentifier) {
        if (bedrockIdentifier == null || bedrockIdentifier.isEmpty()) {
            return null;
        }
        String named = bedrockIdentifier.indexOf(':') < 0
                ? "minecraft:" + bedrockIdentifier
                : bedrockIdentifier;
        return RENAMED.getOrDefault(named, named);
    }
}
