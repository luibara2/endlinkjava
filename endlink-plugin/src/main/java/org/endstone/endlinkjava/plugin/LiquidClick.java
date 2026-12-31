/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;

final class LiquidClick {
    static final int TOP = 1;
    private static final double REACH = 4.5;
    private static final double STEP = 0.02;
    private static final double SURFACE = 8.0 / 9.0;

    enum Kind { NONE, SOURCES, ANY }

    enum Cell { EMPTY, SOURCE, FLOWING, SOLID }

    interface World {
        Cell at(int x, int y, int z);
    }

    record Hit(Vector3i block, Vector3f inBlock) {
    }

    private LiquidClick() {
    }

    static Kind kind(String item) {
        if (item == null) {
            return Kind.NONE;
        }
        if (item.endsWith("boat") || item.endsWith("_raft")) {
            return Kind.ANY;
        }
        return switch (item) {
            case "minecraft:bucket", "minecraft:glass_bottle", "minecraft:waterlily",
                    "minecraft:frog_spawn" -> Kind.SOURCES;
            default -> Kind.NONE;
        };
    }

    static Hit find(Vector3f eyes, float yaw, float pitch, World world, Kind kind) {
        double turned = Math.toRadians(yaw);
        double tilted = Math.toRadians(pitch);
        double alongX = -Math.sin(turned) * Math.cos(tilted);
        double alongY = -Math.sin(tilted);
        double alongZ = Math.cos(turned) * Math.cos(tilted);
        for (double far = 0; far <= REACH; far += STEP) {
            double x = eyes.getX() + alongX * far;
            double y = eyes.getY() + alongY * far;
            double z = eyes.getZ() + alongZ * far;
            int blockX = (int) Math.floor(x);
            int blockY = (int) Math.floor(y);
            int blockZ = (int) Math.floor(z);
            Cell cell = world.at(blockX, blockY, blockZ);
            if (cell == Cell.SOLID) {
                return null;
            }
            boolean covered = cell != Cell.EMPTY
                    && (y - blockY <= SURFACE || world.at(blockX, blockY + 1, blockZ) == Cell.SOURCE);
            if (covered && (cell == Cell.SOURCE || kind == Kind.ANY)) {
                return new Hit(Vector3i.from(blockX, blockY, blockZ), Vector3f.from(
                        (float) (x - blockX), (float) (y - blockY), (float) (z - blockZ)));
            }
        }
        return null;
    }
}
