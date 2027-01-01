/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;

import java.util.List;
import java.util.Set;

final class BedrockVehicles {
    private static final List<String> BOAT_WOODS = List.of("oak", "spruce", "birch", "jungle",
            "acacia", "dark_oak", "mangrove", "bamboo", "cherry", "pale_oak", "poplar");
    private static final double BOAT_HEIGHT_OFFSET = 0.375;
    private static final double MINECART_HEIGHT_OFFSET = 0.35;
    private static final float BOAT_YAW_OFFSET = 90F;

    private static final Set<String> AGEABLE = Set.of(
            "armadillo", "axolotl", "bee", "camel", "camel_husk", "cat", "chicken", "cow",
            "dolphin", "donkey", "fox", "frog", "glow_squid", "goat", "happy_ghast", "hoglin",
            "horse", "llama", "mooshroom", "mule", "nautilus", "ocelot", "panda", "parrot", "pig",
            "polar_bear", "rabbit", "sheep", "skeleton_horse", "sniffer", "squid", "strider",
            "trader_llama", "turtle", "villager", "wandering_trader", "wolf", "zombie_horse",
            "zombie_nautilus");
    private static final Set<String> BABY_MONSTERS =
            Set.of("zombie", "husk", "drowned", "zombie_villager", "zombified_piglin", "zoglin");
    private static final Set<String> OTHER_LIVING = Set.of(
            "allay", "armor_stand", "bat", "blaze", "bogged", "breeze", "cave_spider", "cod",
            "copper_golem", "creaking", "creeper", "elder_guardian", "ender_dragon", "enderman",
            "endermite", "evoker", "ghast", "giant", "guardian", "illusioner", "iron_golem",
            "magma_cube", "mannequin", "parched", "phantom", "piglin", "piglin_brute", "pillager",
            "player", "pufferfish", "ravager", "salmon", "shulker", "silverfish", "skeleton",
            "slime", "snow_golem", "spider", "stray", "sulfur_cube", "tadpole", "tropical_fish",
            "vex", "vindicator", "warden", "witch", "wither", "wither_skeleton");
    private static final Set<String> SADDLEABLE = Set.of(
            "camel", "camel_husk", "donkey", "horse", "mule", "nautilus", "pig", "skeleton_horse",
            "strider", "zombie_horse", "zombie_nautilus");

    private BedrockVehicles() {
    }

    static String javaBoat(String backendIdentifier, EntityDataMap metadata) {
        boolean chest = "minecraft:chest_boat".equals(backendIdentifier);
        if (!chest && !"minecraft:boat".equals(backendIdentifier)) {
            return null;
        }
        Integer variant = metadata == null ? null : metadata.get(EntityDataTypes.VARIANT);
        int index = variant == null || variant < 0 || variant >= BOAT_WOODS.size() ? 0 : variant;
        String wood = BOAT_WOODS.get(index);
        String kind = "bamboo".equals(wood) ? "raft" : "boat";
        return "minecraft:" + wood + (chest ? "_chest_" : "_") + kind;
    }

    static double exitLift(BedrockEntityTracker.Tracked vehicle) {
        if (BedrockRiding.CUSHION.equals(vehicle.backendIdentifier())
                || BedrockRiding.CUSHION.equals(vehicle.javaIdentifier())) {
            return 0.3;
        }
        if (isBoat(vehicle.javaIdentifier())) {
            return 0.7;
        }
        if (vehicle.backendIdentifier() != null) {
            return 0.6;
        }
        return "minecraft:happy_ghast".equals(vehicle.javaIdentifier()) ? 4.1 : 0.1;
    }

    static boolean movesRiderOut(BedrockEntityTracker.Tracked vehicle) {
        return vehicle.backendIdentifier() == null || isBoat(vehicle.javaIdentifier())
                || BedrockRiding.CUSHION.equals(vehicle.backendIdentifier());
    }

    static String olderBoat(String javaIdentifier) {
        return javaIdentifier.replace(":poplar_", ":birch_");
    }

    static boolean isBoat(String javaIdentifier) {
        return javaIdentifier != null
                && (javaIdentifier.endsWith("_boat") || javaIdentifier.endsWith("_raft"));
    }

    static double heightOffset(String javaIdentifier) {
        if (isBoat(javaIdentifier)) {
            return BOAT_HEIGHT_OFFSET;
        }
        return javaIdentifier != null && javaIdentifier.endsWith("minecart")
                ? MINECART_HEIGHT_OFFSET : 0;
    }

    static float yawOffset(String javaIdentifier) {
        return isBoat(javaIdentifier) ? BOAT_YAW_OFFSET : 0F;
    }

    static boolean isLiving(String javaIdentifier) {
        String path = path(javaIdentifier);
        return AGEABLE.contains(path) || BABY_MONSTERS.contains(path) || OTHER_LIVING.contains(path);
    }

    static boolean isSaddleable(String javaIdentifier) {
        return SADDLEABLE.contains(path(javaIdentifier));
    }

    static int babyIndex(String javaIdentifier) {
        String path = path(javaIdentifier);
        if (AGEABLE.contains(path) || BABY_MONSTERS.contains(path)) {
            return 16;
        }
        return "piglin".equals(path) ? 17 : -1;
    }

    private static String path(String javaIdentifier) {
        return javaIdentifier == null ? ""
                : javaIdentifier.substring(javaIdentifier.indexOf(':') + 1);
    }
}
