/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776BlockStates;

/**
 * Works out which stairs in a column are corners.
 *
 * <p>Bedrock stairs have a direction and an upside-down flag and nothing else: whether a stair is a
 * corner is decided by its client, from the stairs around it, every time it draws. A Java client
 * does not do that - it draws exactly the state it is sent - so a translated world has every corner
 * squared off unless the same decision is made here. That reads as stairs facing the wrong way
 * rather than as a missing property, because a squared-off corner points somewhere its neighbours do
 * not.
 *
 * <p>The rule is Java's own. A stair turns outward when the stair it faces runs across it and
 * nothing continues its own run on the far side, and inward when the stair behind it runs across it
 * under the same condition. Which side that neighbour is on decides left from right. It is checked
 * against the game's own {@code getStairsShape} over every arrangement of stairs a neighbourhood can
 * hold, which is the only reason it can be trusted at all.
 *
 * <p>A stair at the edge of a column has neighbours in the next column, so it is resolved against
 * {@link ColumnNeighbourhood} rather than against the column alone. A neighbour the backend has not
 * delivered yet still reads as nothing; the column is settled again once it has.
 *
 * <p>Re-running this over a column it has already resolved changes nothing, because a stair's shape
 * is not one of the things the rule reads. That is what lets a seam be settled later without
 * keeping the states the column arrived with.
 */
final class StairShapes {
    private StairShapes() {
    }

    /** Replaces every stair in {@code column} with the shape its neighbours imply. */
    static void resolve(ColumnNeighbourhood column, Java776BlockStates states) {
        int[][] sections = column.sections();
        for (int index = 0; index < sections.length; index++) {
            int[] section = sections[index];
            if (section == null) {
                continue;
            }
            for (int offset = 0; offset < section.length; offset++) {
                int stateId = section[offset];
                if (!states.isStairs(stateId)) {
                    continue;
                }
                int x = offset & 15;
                int z = (offset >> 4) & 15;
                int y = index * 16 + (offset >> 8);
                section[offset] = states.withStairShape(stateId, shapeOf(column, states, stateId, x, y, z));
            }
        }
    }

    /**
     * Settles the stairs along one edge of {@code column}, and reports which ones moved.
     *
     * @param face     which edge, as one of {@link Java776BlockStates}'s facings
     * @param moved    called with the column-relative position and new state of each stair that changed
     */
    static void resolveEdge(
            ColumnNeighbourhood column,
            Java776BlockStates states,
            int face,
            BlockSink moved
    ) {
        int[][] sections = column.sections();
        for (int along = 0; along < ColumnNeighbourhood.WIDTH; along++) {
            int x = face == Java776BlockStates.FACING_WEST ? 0
                    : face == Java776BlockStates.FACING_EAST ? ColumnNeighbourhood.WIDTH - 1
                    : along;
            int z = face == Java776BlockStates.FACING_NORTH ? 0
                    : face == Java776BlockStates.FACING_SOUTH ? ColumnNeighbourhood.WIDTH - 1
                    : along;
            for (int y = 0; y < column.height(); y++) {
                int[] section = sections[y >> 4];
                if (section == null) {
                    continue;
                }
                int offset = ColumnNeighbourhood.index(x, y, z);
                int stateId = section[offset];
                if (!states.isStairs(stateId)) {
                    continue;
                }
                int settled = states.withStairShape(
                        stateId, shapeOf(column, states, stateId, x, y, z));
                if (settled != stateId) {
                    section[offset] = settled;
                    moved.accept(x, y, z, settled);
                }
            }
        }
    }

    static int settle(
            ColumnNeighbourhood column, Java776BlockStates states, int stateId, int x, int y, int z) {
        return states.withStairShape(stateId, shapeOf(column, states, stateId, x, y, z));
    }

    private static int shapeOf(
            ColumnNeighbourhood column,
            Java776BlockStates states,
            int stateId,
            int x,
            int y,
            int z
    ) {
        int facing = states.stairFacing(stateId);
        boolean top = states.stairIsTop(stateId);

        int ahead = neighbour(column, x, y, z, facing);
        if (states.isStairs(ahead) && states.stairIsTop(ahead) == top) {
            int aheadFacing = states.stairFacing(ahead);
            if (crosses(aheadFacing, facing)
                    && !continues(column, states, x, y, z, opposite(aheadFacing), facing, top)) {
                return aheadFacing == counterClockwise(facing)
                        ? Java776BlockStates.SHAPE_OUTER_LEFT
                        : Java776BlockStates.SHAPE_OUTER_RIGHT;
            }
        }

        int behind = neighbour(column, x, y, z, opposite(facing));
        if (states.isStairs(behind) && states.stairIsTop(behind) == top) {
            int behindFacing = states.stairFacing(behind);
            if (crosses(behindFacing, facing)
                    && !continues(column, states, x, y, z, behindFacing, facing, top)) {
                return behindFacing == counterClockwise(facing)
                        ? Java776BlockStates.SHAPE_INNER_LEFT
                        : Java776BlockStates.SHAPE_INNER_RIGHT;
            }
        }
        return Java776BlockStates.SHAPE_STRAIGHT;
    }

    /** Whether the stair on {@code side} carries this stair's own run onward, which blocks a corner. */
    private static boolean continues(
            ColumnNeighbourhood column,
            Java776BlockStates states,
            int x,
            int y,
            int z,
            int side,
            int facing,
            boolean top
    ) {
        int neighbour = neighbour(column, x, y, z, side);
        return states.isStairs(neighbour)
                && states.stairFacing(neighbour) == facing
                && states.stairIsTop(neighbour) == top;
    }

    /** The state one block away in {@code facing}, or nothing when that leaves what is known. */
    private static int neighbour(ColumnNeighbourhood column, int x, int y, int z, int facing) {
        return column.at(
                x + (facing == Java776BlockStates.FACING_WEST ? -1
                        : facing == Java776BlockStates.FACING_EAST ? 1 : 0),
                y,
                z + (facing == Java776BlockStates.FACING_NORTH ? -1
                        : facing == Java776BlockStates.FACING_SOUTH ? 1 : 0));
    }

    /** Whether two facings lie on different axes, which is what makes a corner possible. */
    private static boolean crosses(int left, int right) {
        return axis(left) != axis(right);
    }

    private static int axis(int facing) {
        return facing == Java776BlockStates.FACING_NORTH || facing == Java776BlockStates.FACING_SOUTH ? 0 : 1;
    }

    private static int opposite(int facing) {
        return switch (facing) {
            case Java776BlockStates.FACING_NORTH -> Java776BlockStates.FACING_SOUTH;
            case Java776BlockStates.FACING_SOUTH -> Java776BlockStates.FACING_NORTH;
            case Java776BlockStates.FACING_WEST -> Java776BlockStates.FACING_EAST;
            default -> Java776BlockStates.FACING_WEST;
        };
    }

    /** The facing 90 degrees anticlockwise, looking down, which is Java's own left. */
    private static int counterClockwise(int facing) {
        return switch (facing) {
            case Java776BlockStates.FACING_NORTH -> Java776BlockStates.FACING_WEST;
            case Java776BlockStates.FACING_WEST -> Java776BlockStates.FACING_SOUTH;
            case Java776BlockStates.FACING_SOUTH -> Java776BlockStates.FACING_EAST;
            default -> Java776BlockStates.FACING_NORTH;
        };
    }
}
