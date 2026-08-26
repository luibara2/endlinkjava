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
 * <p>A block at the edge of a column has neighbours in the next column, which is not available here,
 * so it reaches out to nothing across that edge. That is what the whole world looked like before;
 * now it is one block at a chunk boundary, exactly as it is for stair corners.
 */
final class BlockJoints {
    /** Blocks along one edge of a section, and the width of the x and z fields of an index. */
    private static final int WIDTH = 16;

    private BlockJoints() {
    }

    /**
     * Gives every joining block in {@code sections} the arms its neighbours imply.
     *
     * @param sections one section per entry, bottom first, holding Java state ids in Java index
     *                 order; a null entry is a section of air
     */
    static void resolve(int[][] sections, Java776Connections joints) {
        int height = sections.length * WIDTH;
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
                int x = offset & (WIDTH - 1);
                int z = (offset >> 4) & (WIDTH - 1);
                int y = index * WIDTH + (offset >> 8);
                int sides = 0;
                for (int side = 0; side < Java776Connections.SIDES; side++) {
                    int neighbour = beside(sections, x, y, z, side, height);
                    if (joints.reaches(stateId, neighbour, side)) {
                        sides |= 1 << side;
                    }
                }
                if (reached == null) {
                    reached = new byte[sections.length][];
                }
                if (reached[index] == null) {
                    reached[index] = new byte[section.length];
                }
                reached[index][offset] = (byte) sides;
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
                int sides = arms[offset];
                if (!joints.hasPost(stateId)) {
                    section[offset] = joints.withArms(stateId,
                            level(sides, Java776Connections.SIDE_NORTH),
                            level(sides, Java776Connections.SIDE_SOUTH),
                            level(sides, Java776Connections.SIDE_WEST),
                            level(sides, Java776Connections.SIDE_EAST));
                    continue;
                }
                int x = offset & (WIDTH - 1);
                int z = (offset >> 4) & (WIDTH - 1);
                int y = index * WIDTH + (offset >> 8);
                int above = at(sections, x, y + 1, z, height);
                int north = arm(joints, sides, Java776Connections.SIDE_NORTH, above);
                int south = arm(joints, sides, Java776Connections.SIDE_SOUTH, above);
                int west = arm(joints, sides, Java776Connections.SIDE_WEST, above);
                int east = arm(joints, sides, Java776Connections.SIDE_EAST, above);
                boolean up = joints.isRaisedWallPost(above)
                        || joints.postUp(north, south, west, east, joints.raisesPost(above));
                section[offset] = joints.withPost(
                        joints.withArms(stateId, north, south, west, east), up);
            }
        }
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

    /** The state one block away towards {@code side}, or -1 when that leaves the column. */
    private static int beside(int[][] sections, int x, int y, int z, int side, int height) {
        int nextX = x + (side == Java776Connections.SIDE_WEST ? -1
                : side == Java776Connections.SIDE_EAST ? 1 : 0);
        int nextZ = z + (side == Java776Connections.SIDE_NORTH ? -1
                : side == Java776Connections.SIDE_SOUTH ? 1 : 0);
        return at(sections, nextX, y, nextZ, height);
    }

    /** The state at a position in the column, or -1 when it is outside it. */
    private static int at(int[][] sections, int x, int y, int z, int height) {
        if (x < 0 || x >= WIDTH || z < 0 || z >= WIDTH || y < 0 || y >= height) {
            return -1;
        }
        int[] section = sections[y >> 4];
        if (section == null) {
            return -1;
        }
        return section[((y & (WIDTH - 1)) << 8) | (z << 4) | x];
    }
}
