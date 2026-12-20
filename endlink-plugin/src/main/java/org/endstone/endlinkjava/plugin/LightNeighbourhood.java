/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776Neighbourhood;

final class LightNeighbourhood implements Java776Neighbourhood {
    static final int WIDTH = 16;

    private final int[][][] columns;
    private final int height;

    LightNeighbourhood(int[][][] columns) {
        if (columns.length != 9 || columns[slot(0, 0)] == null) {
            throw new IllegalArgumentException("a light neighbourhood is 3 by 3 columns around one");
        }
        this.columns = columns;
        this.height = columns[slot(0, 0)].length * WIDTH;
    }

    static int slot(int dx, int dz) {
        return (dz + 1) * 3 + dx + 1;
    }

    private int[][] columnAt(int x, int z) {
        if (x < -WIDTH || x >= 2 * WIDTH || z < -WIDTH || z >= 2 * WIDTH) {
            return null;
        }
        return columns[slot(Math.floorDiv(x, WIDTH), Math.floorDiv(z, WIDTH))];
    }

    @Override
    public int at(int x, int y, int z) {
        if (y < 0 || y >= height) {
            return NOTHING;
        }
        int[][] column = columnAt(x, z);
        if (column == null) {
            return inReach(x, z) ? 0 : NOTHING;
        }
        int section = y >> 4;
        if (section >= column.length || column[section] == null) {
            return NOTHING;
        }
        return column[section][((y & 15) << 8) | (Math.floorMod(z, WIDTH) << 4) | Math.floorMod(x, WIDTH)];
    }

    @Override
    public int top(int limit) {
        int sections = 0;
        for (int[][] column : columns) {
            if (column == null) {
                continue;
            }
            for (int index = column.length - 1; index >= sections; index--) {
                if (column[index] != null) {
                    sections = index + 1;
                    break;
                }
            }
        }
        return Math.min(limit, sections * WIDTH);
    }

    @Override
    public void copyRow(int x, int y, int z, int length, int[] into, int offset) {
        int[][] column = columnAt(x, z);
        int section = y >> 4;
        if (y < 0 || y >= height || column == null || section >= column.length || column[section] == null) {
            java.util.Arrays.fill(into, offset, offset + length, 0);
            return;
        }
        System.arraycopy(column[section],
                ((y & 15) << 8) | (Math.floorMod(z, WIDTH) << 4) | Math.floorMod(x, WIDTH),
                into, offset, length);
    }

    @Override
    public boolean knows(int x, int z) {
        return inReach(x, z);
    }

    private static boolean inReach(int x, int z) {
        return x >= -WIDTH && x < 2 * WIDTH && z >= -WIDTH && z < 2 * WIDTH;
    }
}
