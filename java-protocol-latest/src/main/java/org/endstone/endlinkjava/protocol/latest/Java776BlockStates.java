/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Where the properties Bedrock leaves out live inside a Java block-state id.
 *
 * <p>Java numbers a block's states contiguously, ordered by its properties sorted by name with each
 * property's values in declaration order. A property's position is therefore a stride - the distance
 * between two ids that differ in it and nothing else - and reading or changing one property is
 * arithmetic rather than a lookup table over 32,366 states.
 *
 * <p>Only two properties are described, because only two have to be worked out rather than
 * translated. Bedrock has no {@code waterlogged} property at all: it puts water in a second block
 * layer, so which blocks are underwater has to be read from there and applied here. And Bedrock has
 * no stair {@code shape}: its client decides whether a stair is a corner by looking at the stairs
 * around it, and a Java client does not, so the same has to be decided here or every corner in the
 * world renders square.
 *
 * <p>Boolean values are ordered {@code true} then {@code false}, so the false variant of a property
 * sits one stride above the true one. That is Java's own ordering, not a choice made here.
 */
public final class Java776BlockStates {
    /** Java's stair shapes, in the order the property declares them. */
    public static final int SHAPE_STRAIGHT = 0;
    public static final int SHAPE_INNER_LEFT = 1;
    public static final int SHAPE_INNER_RIGHT = 2;
    public static final int SHAPE_OUTER_LEFT = 3;
    public static final int SHAPE_OUTER_RIGHT = 4;

    /** Java's horizontal facings for a stair, in the order the property declares them. */
    public static final int FACING_NORTH = 0;
    public static final int FACING_SOUTH = 1;
    public static final int FACING_WEST = 2;
    public static final int FACING_EAST = 3;

    private static final int STAIR_FACINGS = 4;
    private static final int STAIR_HALVES = 2;
    private static final int STAIR_SHAPES = 5;

    /** One stair block: its first state id and the stride of each property that matters. */
    private final int[] stairMinimum;
    private final int[] stairCount;
    private final int[] stairFacingStride;
    private final int[] stairHalfStride;
    private final int[] stairShapeStride;

    /** One waterloggable block: its state range and the stride of its waterlogged property. */
    private final int[] waterMinimum;
    private final int[] waterCount;
    private final int[] waterStride;

    private Java776BlockStates(
            int[] stairMinimum,
            int[] stairCount,
            int[] stairFacingStride,
            int[] stairHalfStride,
            int[] stairShapeStride,
            int[] waterMinimum,
            int[] waterCount,
            int[] waterStride
    ) {
        this.stairMinimum = stairMinimum;
        this.stairCount = stairCount;
        this.stairFacingStride = stairFacingStride;
        this.stairHalfStride = stairHalfStride;
        this.stairShapeStride = stairShapeStride;
        this.waterMinimum = waterMinimum;
        this.waterCount = waterCount;
        this.waterStride = waterStride;
    }

    /**
     * Builds the table from the generated facts.
     *
     * @param stairs       one {@code {minimum, facingStride, halfStride, shapeStride}} per stair block
     * @param waterloggable one {@code {minimum, stateCount, stride}} per waterloggable block
     */
    static Java776BlockStates of(List<int[]> stairs, List<int[]> waterloggable) {
        List<int[]> sortedStairs = new ArrayList<>(stairs);
        sortedStairs.sort((left, right) -> Integer.compare(left[0], right[0]));
        List<int[]> sortedWater = new ArrayList<>(waterloggable);
        sortedWater.sort((left, right) -> Integer.compare(left[0], right[0]));

        int[] stairMinimum = new int[sortedStairs.size()];
        int[] stairCount = new int[sortedStairs.size()];
        int[] facing = new int[sortedStairs.size()];
        int[] half = new int[sortedStairs.size()];
        int[] shape = new int[sortedStairs.size()];
        for (int index = 0; index < sortedStairs.size(); index++) {
            int[] entry = sortedStairs.get(index);
            stairMinimum[index] = entry[0];
            facing[index] = entry[1];
            half[index] = entry[2];
            shape[index] = entry[3];
            // Facing is the outermost property of a stair, so its stride times the number of
            // facings is the whole run.
            stairCount[index] = facing[index] * STAIR_FACINGS;
        }

        int[] waterMinimum = new int[sortedWater.size()];
        int[] waterCount = new int[sortedWater.size()];
        int[] waterStride = new int[sortedWater.size()];
        for (int index = 0; index < sortedWater.size(); index++) {
            int[] entry = sortedWater.get(index);
            waterMinimum[index] = entry[0];
            waterCount[index] = entry[1];
            waterStride[index] = entry[2];
        }
        return new Java776BlockStates(stairMinimum, stairCount, facing, half, shape,
                waterMinimum, waterCount, waterStride);
    }

    /** The stair block {@code stateId} belongs to, or -1 when it is not a stair. */
    private int stairAt(int stateId) {
        int at = Arrays.binarySearch(stairMinimum, stateId);
        int index = at >= 0 ? at : -at - 2;
        if (index < 0 || stateId - stairMinimum[index] >= stairCount[index]) {
            return -1;
        }
        return index;
    }

    public boolean isStairs(int stateId) {
        return stairAt(stateId) >= 0;
    }

    /** Which way a stair faces, as one of the {@code FACING_} constants, or -1 for a non-stair. */
    public int stairFacing(int stateId) {
        int index = stairAt(stateId);
        if (index < 0) {
            return -1;
        }
        return (stateId - stairMinimum[index]) / stairFacingStride[index] % STAIR_FACINGS;
    }

    /** Whether a stair sits in the upper half of its block; upside-down stairs corner separately. */
    public boolean stairIsTop(int stateId) {
        int index = stairAt(stateId);
        if (index < 0) {
            return false;
        }
        // "top" is the first value the property declares, so index zero is the upper half.
        return (stateId - stairMinimum[index]) / stairHalfStride[index] % STAIR_HALVES == 0;
    }

    /** The same stair with {@code shape} instead of whatever shape it had. */
    public int withStairShape(int stateId, int shape) {
        int index = stairAt(stateId);
        if (index < 0 || shape < 0 || shape >= STAIR_SHAPES) {
            return stateId;
        }
        int stride = stairShapeStride[index];
        int current = (stateId - stairMinimum[index]) / stride % STAIR_SHAPES;
        return stateId + (shape - current) * stride;
    }

    /**
     * The same block underwater, or {@code stateId} unchanged when it cannot hold water.
     *
     * <p>Bedrock keeps water in a second block layer rather than as a property, so a block that is
     * underwater there arrives here looking dry.
     */
    public int waterlogged(int stateId) {
        int index = waterRun(stateId);
        // Index zero of the property is "true", so a dry state sits exactly one stride above its wet
        // one and a wet state is already where it needs to be.
        return index < 0 || isWaterlogged(stateId) ? stateId : stateId - waterStride[index];
    }

    /**
     * The same block with no water in it, or {@code stateId} unchanged when it holds none.
     *
     * <p>Whether a block stands in water is the chunk's own liquid layer to say. Some Bedrock states
     * have only a waterlogged Java counterpart to map to - a live sea pickle is one - so a block can
     * arrive wet without any liquid layer having asked for it, and water put there by the mapping is
     * water nothing downstream can take away again.
     */
    public int dry(int stateId) {
        int index = waterRun(stateId);
        return index < 0 || !isWaterlogged(stateId) ? stateId : stateId + waterStride[index];
    }

    /**
     * Whether this state already holds water.
     *
     * <p>Not the same question as {@link #waterlogged(int)} returning the state unchanged: that is
     * also true of every block that cannot hold water at all.
     */
    public boolean isWaterlogged(int stateId) {
        int index = waterRun(stateId);
        return index >= 0 && (stateId - waterMinimum[index]) / waterStride[index] % 2 == 0;
    }

    /** The waterloggable run {@code stateId} belongs to, or -1 when it belongs to none. */
    private int waterRun(int stateId) {
        int at = Arrays.binarySearch(waterMinimum, stateId);
        int index = at >= 0 ? at : -at - 2;
        if (index < 0 || stateId - waterMinimum[index] >= waterCount[index]) {
            return -1;
        }
        return index;
    }
}
