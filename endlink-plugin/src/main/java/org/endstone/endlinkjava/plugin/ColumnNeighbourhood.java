/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776Neighbourhood;

/**
 * One column and whatever is known of the four columns around it.
 *
 * <p>Everything Bedrock leaves for its client to work out - a stair's corner, a fence's arms - is
 * decided from the blocks immediately around a block, and at the edge of a column one of those
 * blocks lives in the next one. Resolving a column on its own therefore leaves a seam of wrong
 * blocks every sixteen along every chunk boundary, which is what a fence line breaking up every
 * sixteen blocks and the odd squared-off stair corner both are.
 *
 * <p>A neighbour that has not arrived yet reads as nothing, which is exactly what resolving a lone
 * column used to do everywhere.
 */
final class ColumnNeighbourhood implements Java776Neighbourhood {
    /** Blocks along one edge of a section, and the width of the x and z fields of an index. */
    static final int WIDTH = 16;

    /** Nothing is there: outside the world, or a column the backend has not delivered. */
    static final int NOTHING = -1;

    private final int[][] sections;
    private final int[][] north;
    private final int[][] south;
    private final int[][] west;
    private final int[][] east;
    private final int height;

    ColumnNeighbourhood(int[][] sections, int[][] north, int[][] south, int[][] west, int[][] east) {
        this.sections = sections;
        this.north = north;
        this.south = south;
        this.west = west;
        this.east = east;
        this.height = sections.length * WIDTH;
    }

    /** A column with nothing known around it, which is how a column arrives before its neighbours. */
    ColumnNeighbourhood(int[][] sections) {
        this(sections, null, null, null, null);
    }

    int[][] sections() {
        return sections;
    }

    int height() {
        return height;
    }

    /**
     * The state at a position, where {@code x} and {@code z} may be one block outside the column.
     *
     * <p>Anything further out, or below or above the column, is {@link #NOTHING}: no rule here looks
     * more than one block sideways, so one block of reach is the whole of what a neighbour is for.
     */
    @Override
    public int at(int x, int y, int z) {
        if (y < 0 || y >= height) {
            return NOTHING;
        }
        int[][] column = sections;
        if (x < 0) {
            column = west;
            x += WIDTH;
        } else if (x >= WIDTH) {
            column = east;
            x -= WIDTH;
        } else if (z < 0) {
            column = north;
            z += WIDTH;
        } else if (z >= WIDTH) {
            column = south;
            z -= WIDTH;
        }
        // A diagonal step leaves the column in both x and z at once, and no rule here takes one.
        if (column == null || x < 0 || x >= WIDTH || z < 0 || z >= WIDTH) {
            return NOTHING;
        }
        int[] section = column[y >> 4];
        return section == null ? NOTHING : section[index(x, y, z)];
    }

    /**
     * Whether the column holding a position has arrived, which is a different question from whether
     * anything is in it.
     *
     * <p>A column that is there still holds nothing through most of the sky above its terrain, and
     * open sky is exactly where light comes from - so light asks this before it believes a wall is
     * in shadow.
     */
    @Override
    public boolean knows(int x, int z) {
        if ((x < 0 || x >= WIDTH) && (z < 0 || z >= WIDTH)) {
            return false;
        }
        if (x < 0) {
            return west != null;
        }
        if (x >= WIDTH) {
            return east != null;
        }
        if (z < 0) {
            return north != null;
        }
        if (z >= WIDTH) {
            return south != null;
        }
        return true;
    }

    /** Writes into this column itself; a neighbour is only ever read. */
    void set(int x, int y, int z, int stateId) {
        sections[y >> 4][index(x, y, z)] = stateId;
    }

    /** Java counts x fastest and y slowest inside a section. */
    static int index(int x, int y, int z) {
        return ((y & (WIDTH - 1)) << 8) | (z << 4) | x;
    }
}
