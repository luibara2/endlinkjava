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
 * under the same condition. Which side that neighbour is on decides left from right.
 *
 * <p>A stair at the edge of a column has neighbours in the next column, which is not available here,
 * so it stays straight. That is what it looked like everywhere before, now confined to one block at
 * a chunk boundary.
 */
final class StairShapes {
    private StairShapes() {
    }

    /**
     * Replaces every stair in {@code sections} with the shape its neighbours imply.
     *
     * @param sections one section per entry, bottom first, holding Java state ids in Java index
     *                 order; a null entry is a section of air
     */
    static void resolve(int[][] sections, Java776BlockStates states) {
        int height = sections.length * 16;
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
                int shape = shapeOf(sections, states, stateId, x, y, z, height);
                if (shape != Java776BlockStates.SHAPE_STRAIGHT) {
                    section[offset] = states.withStairShape(stateId, shape);
                }
            }
        }
    }

    private static int shapeOf(
            int[][] sections,
            Java776BlockStates states,
            int stateId,
            int x,
            int y,
            int z,
            int height
    ) {
        int facing = states.stairFacing(stateId);
        boolean top = states.stairIsTop(stateId);

        int ahead = neighbour(sections, x, y, z, facing, height);
        if (states.isStairs(ahead) && states.stairIsTop(ahead) == top) {
            int aheadFacing = states.stairFacing(ahead);
            if (crosses(aheadFacing, facing)
                    && !continues(sections, states, x, y, z, opposite(aheadFacing), facing, top, height)) {
                return aheadFacing == counterClockwise(facing)
                        ? Java776BlockStates.SHAPE_OUTER_LEFT
                        : Java776BlockStates.SHAPE_OUTER_RIGHT;
            }
        }

        int behind = neighbour(sections, x, y, z, opposite(facing), height);
        if (states.isStairs(behind) && states.stairIsTop(behind) == top) {
            int behindFacing = states.stairFacing(behind);
            if (crosses(behindFacing, facing)
                    && !continues(sections, states, x, y, z, behindFacing, facing, top, height)) {
                return behindFacing == counterClockwise(facing)
                        ? Java776BlockStates.SHAPE_INNER_LEFT
                        : Java776BlockStates.SHAPE_INNER_RIGHT;
            }
        }
        return Java776BlockStates.SHAPE_STRAIGHT;
    }

    /** Whether the stair on {@code side} carries this stair's own run onward, which blocks a corner. */
    private static boolean continues(
            int[][] sections,
            Java776BlockStates states,
            int x,
            int y,
            int z,
            int side,
            int facing,
            boolean top,
            int height
    ) {
        int neighbour = neighbour(sections, x, y, z, side, height);
        return states.isStairs(neighbour)
                && states.stairFacing(neighbour) == facing
                && states.stairIsTop(neighbour) == top;
    }

    /** The state one block away in {@code facing}, or air when that leaves the column. */
    private static int neighbour(int[][] sections, int x, int y, int z, int facing, int height) {
        int nextX = x + (facing == Java776BlockStates.FACING_WEST ? -1
                : facing == Java776BlockStates.FACING_EAST ? 1 : 0);
        int nextZ = z + (facing == Java776BlockStates.FACING_NORTH ? -1
                : facing == Java776BlockStates.FACING_SOUTH ? 1 : 0);
        if (nextX < 0 || nextX > 15 || nextZ < 0 || nextZ > 15 || y < 0 || y >= height) {
            return -1;
        }
        int[] section = sections[y >> 4];
        if (section == null) {
            return -1;
        }
        return section[((y & 15) << 8) | (nextZ << 4) | nextX];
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
