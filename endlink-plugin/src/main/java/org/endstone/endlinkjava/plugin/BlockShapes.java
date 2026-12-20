/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776BlockStates;
import org.endstone.endlinkjava.protocol.latest.Java776Connections;
import org.endstone.endlinkjava.protocol.latest.Java776Shapes;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.function.BiFunction;

final class BlockShapes {
    private static final int WIDTH = ColumnNeighbourhood.WIDTH;
    private static final int MAX_SETTLED = 256;
    private static final int[][] AROUND = {
            {0, -1, -1}, {0, 0, -1}, {0, 1, -1},
            {0, -1, 1}, {0, 0, 1}, {0, 1, 1},
            {-1, -1, 0}, {-1, 0, 0}, {-1, 1, 0},
            {1, -1, 0}, {1, 0, 0}, {1, 1, 0},
            {0, -1, 0}, {0, 1, 0}
    };

    @FunctionalInterface
    interface Columns extends BiFunction<Integer, Integer, ColumnNeighbourhood> {
    }

    private final Java776BlockStates states;
    private final Java776Connections joints;
    private final Java776Shapes shapes;
    private final int airStateId;

    BlockShapes(Java776BlockStates states, Java776Connections joints, Java776Shapes shapes, int airStateId) {
        this.states = states;
        this.joints = joints;
        this.shapes = shapes;
        this.airStateId = airStateId;
    }

    void resolve(ColumnNeighbourhood column) {
        int[][] sections = column.sections();
        for (int index = 0; index < sections.length; index++) {
            int[] section = sections[index];
            if (section == null) {
                continue;
            }
            for (int offset = 0; offset < section.length; offset++) {
                if (shapes.shapes(section[offset])) {
                    section[offset] = shapes.shaped(column, section[offset],
                            offset & 15, index * WIDTH + (offset >> 8), (offset >> 4) & 15);
                }
            }
        }
    }

    void resolveEdge(ColumnNeighbourhood column, int face, BlockSink moved) {
        for (int along = 0; along < WIDTH; along++) {
            int x = face == Java776Connections.SIDE_WEST ? 0
                    : face == Java776Connections.SIDE_EAST ? WIDTH - 1 : along;
            int z = face == Java776Connections.SIDE_NORTH ? 0
                    : face == Java776Connections.SIDE_SOUTH ? WIDTH - 1 : along;
            for (int y = 0; y < column.height(); y++) {
                int stateId = column.at(x, y, z);
                if (!shapes.shapes(stateId)) {
                    continue;
                }
                int settled = shapes.shaped(column, stateId, x, y, z);
                if (settled != stateId) {
                    column.set(x, y, z, settled);
                    moved.accept(x, y, z, settled);
                }
            }
        }
    }

    boolean reshapes(int stateId) {
        return states.isStairs(stateId) || joints.joins(stateId) || shapes.shapes(stateId);
    }

    int place(Columns columns, int x, int y, int z, int stateId) {
        ColumnNeighbourhood column = columns.apply(x >> 4, z >> 4);
        if (column == null || y < 0 || y >= column.height()) {
            return stateId;
        }
        write(column, x & 15, y, z & 15, stateId);
        int settled = settled(column, stateId, x & 15, y, z & 15);
        if (settled != stateId) {
            write(column, x & 15, y, z & 15, settled);
        }
        return settled;
    }

    void settleAround(Columns columns, int x, int y, int z, BlockSink moved) {
        ArrayDeque<int[]> pending = new ArrayDeque<>();
        enqueue(pending, x, y, z);
        int settled = 0;
        while (!pending.isEmpty() && settled < MAX_SETTLED) {
            int[] at = pending.poll();
            ColumnNeighbourhood column = columns.apply(at[0] >> 4, at[2] >> 4);
            if (column == null) {
                continue;
            }
            int stateId = column.at(at[0] & 15, at[1], at[2] & 15);
            if (stateId == ColumnNeighbourhood.NOTHING) {
                continue;
            }
            int next = settled(column, stateId, at[0] & 15, at[1], at[2] & 15);
            if (next != stateId) {
                column.set(at[0] & 15, at[1], at[2] & 15, next);
                moved.accept(at[0], at[1], at[2], next);
                enqueue(pending, at[0], at[1], at[2]);
                settled++;
            }
        }
    }

    private static void enqueue(ArrayDeque<int[]> pending, int x, int y, int z) {
        for (int[] step : AROUND) {
            pending.add(new int[] {x + step[0], y + step[1], z + step[2]});
        }
    }

    private int settled(ColumnNeighbourhood column, int stateId, int x, int y, int z) {
        if (states.isStairs(stateId)) {
            return StairShapes.settle(column, states, stateId, x, y, z);
        }
        if (joints.joins(stateId)) {
            return BlockJoints.settle(column, joints, stateId, x, y, z);
        }
        return shapes.shaped(column, stateId, x, y, z);
    }

    private void write(ColumnNeighbourhood column, int x, int y, int z, int stateId) {
        int[][] sections = column.sections();
        if (sections[y >> 4] == null) {
            if (stateId == airStateId) {
                return;
            }
            int[] empty = new int[WIDTH * WIDTH * WIDTH];
            Arrays.fill(empty, airStateId);
            sections[y >> 4] = empty;
        }
        column.set(x, y, z, stateId);
    }
}
