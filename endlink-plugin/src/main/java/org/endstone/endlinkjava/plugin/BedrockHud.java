/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.packet.SetSpawnPositionPacket;

import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

final class BedrockHud {
    static final String COMPASS_DIMENSION = "minecraft:overworld";

    private static final int HIGHEST_PACKED_HEIGHT = 2047;
    private static final int UNSET_COORDINATE = Integer.MIN_VALUE;

    private static final Map<String, String> COOLDOWN_GROUPS = Map.of(
            "ender_pearl", "minecraft:ender_pearl",
            "chorusfruit", "minecraft:chorus_fruit",
            "chorus_fruit", "minecraft:chorus_fruit",
            "goat_horn", "minecraft:goat_horn",
            "wind_charge", "minecraft:wind_charge",
            "shield", "minecraft:shield");

    private volatile Vector3i worldSpawn;

    Vector3i worldSpawn() {
        return worldSpawn;
    }

    boolean learnSpawn(Vector3i position) {
        if (position == null || position.getX() == UNSET_COORDINATE
                || position.getZ() == UNSET_COORDINATE) {
            return false;
        }
        int height = position.getY();
        if (height < 0 || height > HIGHEST_PACKED_HEIGHT) {
            height = 0;
        }
        Vector3i next = Vector3i.from(position.getX(), height, position.getZ());
        if (next.equals(worldSpawn)) {
            return false;
        }
        worldSpawn = next;
        return true;
    }

    boolean onSpawnPosition(SetSpawnPositionPacket packet) {
        if (packet.getSpawnType() != SetSpawnPositionPacket.Type.WORLD_SPAWN) {
            return false;
        }
        Vector3i position = packet.getBlockPosition();
        if (position == null || position.getX() == UNSET_COORDINATE) {
            position = packet.getSpawnPosition();
        }
        return learnSpawn(position);
    }

    static Optional<String> cooldownGroup(String category) {
        if (category == null) {
            return Optional.empty();
        }
        String name = category.startsWith("minecraft:") ? category.substring(10) : category;
        return Optional.ofNullable(COOLDOWN_GROUPS.get(name));
    }

    static OptionalInt teamColour(String textBeforeName) {
        int colour = -1;
        for (int index = 0; index + 1 < textBeforeName.length(); index++) {
            if (textBeforeName.charAt(index) != '§') {
                continue;
            }
            char code = Character.toLowerCase(textBeforeName.charAt(index + 1));
            int value = Character.digit(code, 16);
            if (value >= 0) {
                colour = value;
            } else if (code == 'r') {
                colour = -1;
            }
        }
        return colour < 0 ? OptionalInt.empty() : OptionalInt.of(colour);
    }
}
