/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import static org.endstone.endlinkjava.plugin.BedrockLiveBlockEntities.Position;

final class BedrockPistons {
    static final boolean ANIMATE = true;
    static final long SETTLE_NANOS = 250_000_000L;

    private static final int MAX_REMEMBERED = 4_096;
    private static final int EXTENDED_OFFSET = 6;
    private static final int[] FACING_3D = {2, 5, 3, 4, 1, 0};
    private static final int[][] STEPS =
            {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    private static final int EXPANDING = 1;
    private static final int RETRACTING = 3;

    record Motion(int action, int direction) {
    }

    private final int[] retracted;
    private final Map<Position, Integer> states = new HashMap<>();
    private final Map<Position, Long> held = new HashMap<>();

    BedrockPistons(int pistonNorth, int stickyPistonNorth) {
        this.retracted = new int[] {pistonNorth, stickyPistonNorth};
    }

    static BedrockPistons from(BedrockBlockMapping mapping) {
        return new BedrockPistons(
                retractedNorth(mapping, "minecraft:piston"),
                retractedNorth(mapping, "minecraft:sticky_piston"));
    }

    private static int retractedNorth(BedrockBlockMapping mapping, String identifier) {
        int up = mapping.javaStateForNetworkId(
                BedrockBlockHash.of(identifier, Map.of("facing_direction", 1)));
        return up == BedrockBlockMapping.UNMAPPED ? Integer.MIN_VALUE / 2 : up - 4;
    }

    int extended(int javaState, boolean extended) {
        for (int first : retracted) {
            if (extended && javaState >= first && javaState < first + 6) {
                return javaState - EXTENDED_OFFSET;
            }
        }
        return javaState;
    }

    OptionalInt direction(int javaState) {
        for (int first : retracted) {
            int from = first - EXTENDED_OFFSET;
            if (javaState >= from && javaState < first + 6) {
                return OptionalInt.of(FACING_3D[(javaState - from) % 6]);
            }
        }
        return OptionalInt.empty();
    }

    synchronized Optional<Motion> change(int x, int y, int z, NbtMap tag, int javaState, long now) {
        if (!"PistonArm".equals(tag.getString("id", ""))) {
            return Optional.empty();
        }
        if (states.size() >= MAX_REMEMBERED) {
            states.clear();
        }
        int state = tag.getByte("State");
        Integer before = states.put(new Position(x, y, z), state);
        OptionalInt direction = direction(javaState);
        if (!ANIMATE || direction.isEmpty() || before != null && before == state
                || state != EXPANDING && state != RETRACTING) {
            return Optional.empty();
        }
        int action = state == EXPANDING ? 0 : 1;
        for (Position at : affected(x, y, z, direction.getAsInt(), action, tag)) {
            held.put(at, now + SETTLE_NANOS);
        }
        return Optional.of(new Motion(action, direction.getAsInt()));
    }

    static List<Position> affected(int x, int y, int z, int direction, int action, NbtMap tag) {
        int[] step = STEPS[direction];
        LinkedHashSet<Position> positions = new LinkedHashSet<>();
        for (int out = 0; out <= 2; out++) {
            positions.add(new Position(x + step[0] * out, y + step[1] * out, z + step[2] * out));
        }
        List<Integer> attached = tag.getList("AttachedBlocks", NbtType.INT, List.of());
        for (int index = 0; index + 2 < attached.size() && index < 3 * 64; index += 3) {
            for (int out = 0; out <= 2; out++) {
                int by = action == 0 ? out : -out;
                positions.add(new Position(attached.get(index) + step[0] * by,
                        attached.get(index + 1) + step[1] * by,
                        attached.get(index + 2) + step[2] * by));
            }
        }
        return List.copyOf(positions);
    }

    synchronized boolean holding(int x, int y, int z) {
        return !held.isEmpty() && held.containsKey(new Position(x, y, z));
    }

    synchronized List<Position> due(long now) {
        if (held.isEmpty()) {
            return List.of();
        }
        List<Position> due = new ArrayList<>();
        for (Iterator<Map.Entry<Position, Long>> entries = held.entrySet().iterator(); entries.hasNext();) {
            Map.Entry<Position, Long> entry = entries.next();
            if (now - entry.getValue() >= 0) {
                due.add(entry.getKey());
                entries.remove();
            }
        }
        return due;
    }

    synchronized void clear() {
        states.clear();
        held.clear();
    }
}
