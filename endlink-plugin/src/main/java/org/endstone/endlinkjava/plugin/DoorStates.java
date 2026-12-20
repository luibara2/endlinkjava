/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776Light;

final class DoorStates {
    private DoorStates() {
    }

    static void resolve(ColumnNeighbourhood column, Java776Light doors) {
        int[][] sections = column.sections();
        for (int y = 0; y < column.height() - 1; y++) {
            int[] section = sections[y >> 4];
            int[] above = sections[(y + 1) >> 4];
            if (section == null || above == null) {
                continue;
            }
            for (int z = 0; z < ColumnNeighbourhood.WIDTH; z++) {
                for (int x = 0; x < ColumnNeighbourhood.WIDTH; x++) {
                    int at = ColumnNeighbourhood.index(x, y, z);
                    int lower = section[at];
                    if (doors.doorBase(lower) < 0 || doors.doorIsUpper(lower)) {
                        continue;
                    }
                    int over = ColumnNeighbourhood.index(x, y + 1, z);
                    int[] halves = doors.doorHalves(lower, above[over]);
                    section[at] = halves[0];
                    above[over] = halves[1];
                }
            }
        }
    }
}
