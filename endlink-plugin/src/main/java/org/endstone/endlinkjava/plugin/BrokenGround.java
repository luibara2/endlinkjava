/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

final class BrokenGround {
    record Spot(double x, double y, double z) {
    }

    private record Block(int x, int y, int z) {
    }

    private static final class Hole {
        private final int backendId;
        private final Spot from;
        private final long at;
        private boolean entered;
        private boolean accepted;
        private long restatedAt;

        private Hole(int backendId, Spot from, long at) {
            this.backendId = backendId;
            this.from = from;
            this.at = at;
        }
    }

    static final long SILENCE_NANOS = 1_000_000_000L;
    static final long RESTATED_NANOS = 250_000_000L;
    static final long FORGET_NANOS = 3_000_000_000L;
    private static final int MAX_HOLES = 64;
    private static final double HALF_WIDTH = 0.3;
    private static final double HEIGHT = 1.8;
    private static final double TOUCH = 1.0E-3;
    private static final double LOWEST_FOOTING = 0.5;

    private final Map<Block, Hole> holes = new LinkedHashMap<>();
    private Spot now = new Spot(0, 0, 0);

    synchronized void predicted(int x, int y, int z, int backendId, boolean alreadyOpen, Spot feet, long nanos) {
        if (alreadyOpen) {
            return;
        }
        predicted(x, y, z, backendId, feet, nanos);
    }

    synchronized void predicted(int x, int y, int z, int backendId, Spot feet, long nanos) {
        Spot from = feet;
        for (Hole hole : holes.values()) {
            if (hole.entered && !hole.accepted) {
                from = hole.from;
                break;
            }
        }
        now = feet;
        Block block = new Block(x, y, z);
        holes.remove(block);
        if (holes.size() >= MAX_HOLES) {
            Iterator<Block> oldest = holes.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
        holes.put(block, new Hole(backendId, from, nanos));
    }

    synchronized void moved(double x, double y, double z) {
        if (holes.isEmpty()) {
            return;
        }
        now = new Spot(x, y, z);
        for (Map.Entry<Block, Hole> entry : holes.entrySet()) {
            Hole hole = entry.getValue();
            hole.entered |= inside(entry.getKey(), now) || fellThrough(entry.getKey(), hole.from, now);
        }
    }

    synchronized Spot backendSays(int x, int y, int z, int backendId, long nanos) {
        if (holes.isEmpty()) {
            return null;
        }
        Block block = new Block(x, y, z);
        Hole hole = holes.get(block);
        if (hole == null) {
            return null;
        }
        if (backendId != hole.backendId) {
            hole.accepted = true;
            return null;
        }
        if (!hole.accepted) {
            hole.restatedAt = nanos;
            return null;
        }
        holes.remove(block);
        if (!inside(block, now)) {
            return null;
        }
        holes.clear();
        return hole.from;
    }

    synchronized Spot due(long nanos) {
        if (holes.isEmpty()) {
            return null;
        }
        Iterator<Hole> all = holes.values().iterator();
        while (all.hasNext()) {
            Hole hole = all.next();
            boolean answered = hole.restatedAt != 0
                    ? nanos - hole.restatedAt >= RESTATED_NANOS
                    : nanos - hole.at >= SILENCE_NANOS;
            if (!hole.accepted && hole.entered && answered) {
                holes.clear();
                return hole.from;
            }
            if (nanos - hole.at >= FORGET_NANOS) {
                all.remove();
            }
        }
        return null;
    }

    synchronized void clear() {
        holes.clear();
    }

    private static boolean above(Block block, Spot feet) {
        return feet.x + HALF_WIDTH > block.x + TOUCH && feet.x - HALF_WIDTH < block.x + 1 - TOUCH
                && feet.z + HALF_WIDTH > block.z + TOUCH && feet.z - HALF_WIDTH < block.z + 1 - TOUCH;
    }

    private static boolean inside(Block block, Spot feet) {
        return above(block, feet) && feet.y < block.y + LOWEST_FOOTING - TOUCH && feet.y + HEIGHT > block.y + TOUCH;
    }

    private static boolean fellThrough(Block block, Spot from, Spot feet) {
        return above(block, feet) && from.y >= block.y + 1 - TOUCH && feet.y < block.y + LOWEST_FOOTING - TOUCH;
    }
}
