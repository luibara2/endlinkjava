/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776Connections;

/**
 * Reaches every fence, wall, pane and iron bar in a column out to what it stands beside.
 *
 * <p>The same fault as a squared-off stair corner, and the same fix. Bedrock has no arms on these
 * blocks at all - it sends one state and its client decides, every frame, from the neighbours - and
 * a Java client draws exactly the state it is sent. Left alone, every fence line in a translated
 * world is a row of separate posts, every pane is a floating sheet, and every wall is a stub.
 *
 * <p>Whether one block reaches another is {@link Java776Connections}, which carries the game's own
 * answers rather than a restatement of its rule. Two things are decided here because they are about
 * the column rather than about a pair of blocks:
 *
 * <ul>
 *   <li>The arms are worked out for the whole column before any of them is written, so a fence that
 *       has already been reached out never changes what the next one beside it sees.</li>
 *   <li>Walls are finished from the top down. A wall's arm is tall or low, and its post rises or
 *       does not, according to what stands on top of it - and when that is another wall, the answer
 *       depends on the post of the wall above, which therefore has to be settled first.</li>
 * </ul>
 *
 * <p>Blocks at the edge of a column reach into the next one through {@link ColumnNeighbourhood}, so
 * a fence line crosses a chunk boundary. A neighbour the backend has not delivered yet reads as
 * nothing, and the seam is settled again by {@link #resolveEdge} once it arrives.
 *
 * <p>Re-running this over a column it has already resolved changes nothing: a joining block presents
 * the same face to its neighbours in every one of its own states, which the generated table is
 * checked for. That is what lets a seam be settled later without keeping the states the column
 * arrived with.
 */
final class BlockJoints {
    private static final int WIDTH = ColumnNeighbourhood.WIDTH;

    private BlockJoints() {
    }

    /** Gives every joining block in {@code column} the arms its neighbours imply. */
    static void resolve(ColumnNeighbourhood column, Java776Connections joints) {
        int[][] sections = column.sections();
        byte[][] reached = null;
        for (int index = 0; index < sections.length; index++) {
            int[] section = sections[index];
            if (section == null) {
                continue;
            }
            for (int offset = 0; offset < section.length; offset++) {
                int stateId = section[offset];
                if (!joints.joins(stateId)) {
                    continue;
                }
                if (reached == null) {
                    reached = new byte[sections.length][];
                }
                if (reached[index] == null) {
                    reached[index] = new byte[section.length];
                }
                reached[index][offset] = (byte) armsOf(column, joints, stateId,
                        offset & (WIDTH - 1), index * WIDTH + (offset >> 8), (offset >> 4) & (WIDTH - 1));
            }
        }
        if (reached == null) {
            return;
        }

        // Downwards, and within a section downwards too: a Java index counts x fastest and y
        // slowest, so walking the offsets backwards walks the column from its top.
        for (int index = sections.length - 1; index >= 0; index--) {
            byte[] arms = reached[index];
            if (arms == null) {
                continue;
            }
            int[] section = sections[index];
            for (int offset = section.length - 1; offset >= 0; offset--) {
                int stateId = section[offset];
                if (!joints.joins(stateId)) {
                    continue;
                }
                section[offset] = armed(column, joints, stateId, arms[offset],
                        offset & (WIDTH - 1), index * WIDTH + (offset >> 8), (offset >> 4) & (WIDTH - 1));
            }
        }
    }

    /**
     * Settles the joining blocks along one edge of {@code column}, and reports which ones moved.
     *
     * @param face  which edge, as one of {@link Java776Connections}'s sides
     * @param moved called with the column-relative position and new state of each block that changed
     */
    static void resolveEdge(
            ColumnNeighbourhood column,
            Java776Connections joints,
            int face,
            BlockSink moved
    ) {
        int[][] sections = column.sections();
        for (int along = 0; along < WIDTH; along++) {
            int x = face == Java776Connections.SIDE_WEST ? 0
                    : face == Java776Connections.SIDE_EAST ? WIDTH - 1 : along;
            int z = face == Java776Connections.SIDE_NORTH ? 0
                    : face == Java776Connections.SIDE_SOUTH ? WIDTH - 1 : along;
            // From the top down, because a wall's post is decided by the wall above it and this
            // edge may hold a stack of them.
            for (int y = column.height() - 1; y >= 0; y--) {
                int[] section = sections[y >> 4];
                if (section == null) {
                    continue;
                }
                int offset = ColumnNeighbourhood.index(x, y, z);
                int stateId = section[offset];
                if (!joints.joins(stateId)) {
                    continue;
                }
                int settled = armed(column, joints, stateId,
                        armsOf(column, joints, stateId, x, y, z), x, y, z);
                if (settled != stateId) {
                    section[offset] = settled;
                    moved.accept(x, y, z, settled);
                }
            }
        }
    }

    static int settle(
            ColumnNeighbourhood column, Java776Connections joints, int stateId, int x, int y, int z) {
        return armed(column, joints, stateId, armsOf(column, joints, stateId, x, y, z), x, y, z);
    }

    /** Which sides this block reaches out on, one bit per side. */
    private static int armsOf(
            ColumnNeighbourhood column, Java776Connections joints, int stateId, int x, int y, int z) {
        int sides = 0;
        for (int side = 0; side < Java776Connections.SIDES; side++) {
            if (joints.reaches(stateId, beside(column, x, y, z, side), side)) {
                sides |= 1 << side;
            }
        }
        return sides;
    }

    /** The same block wearing those arms, and for a wall the post that follows from them. */
    private static int armed(
            ColumnNeighbourhood column,
            Java776Connections joints,
            int stateId,
            int sides,
            int x,
            int y,
            int z
    ) {
        if (!joints.hasPost(stateId)) {
            return joints.withArms(stateId,
                    level(sides, Java776Connections.SIDE_NORTH),
                    level(sides, Java776Connections.SIDE_SOUTH),
                    level(sides, Java776Connections.SIDE_WEST),
                    level(sides, Java776Connections.SIDE_EAST));
        }
        int above = column.at(x, y + 1, z);
        int north = arm(joints, sides, Java776Connections.SIDE_NORTH, above);
        int south = arm(joints, sides, Java776Connections.SIDE_SOUTH, above);
        int west = arm(joints, sides, Java776Connections.SIDE_WEST, above);
        int east = arm(joints, sides, Java776Connections.SIDE_EAST, above);
        boolean up = joints.isRaisedWallPost(above)
                || joints.postUp(north, south, west, east, joints.raisesPost(above));
        return joints.withPost(joints.withArms(stateId, north, south, west, east), up);
    }

    /** A fence, pane or bar has an arm or it has none. */
    private static int level(int sides, int side) {
        return (sides & (1 << side)) == 0
                ? Java776Connections.ARM_NONE
                : Java776Connections.ARM_LOW;
    }

    /** A wall's arm is also tall or low, and the block standing on the wall is what says which. */
    private static int arm(Java776Connections joints, int sides, int side, int above) {
        if ((sides & (1 << side)) == 0) {
            return Java776Connections.ARM_NONE;
        }
        return joints.makesArmTall(above, side)
                ? Java776Connections.ARM_TALL
                : Java776Connections.ARM_LOW;
    }

    /** The state one block away towards {@code side}, or nothing when that leaves what is known. */
    private static int beside(ColumnNeighbourhood column, int x, int y, int z, int side) {
        return column.at(
                x + (side == Java776Connections.SIDE_WEST ? -1
                        : side == Java776Connections.SIDE_EAST ? 1 : 0),
                y,
                z + (side == Java776Connections.SIDE_NORTH ? -1
                        : side == Java776Connections.SIDE_SOUTH ? 1 : 0));
    }
}
