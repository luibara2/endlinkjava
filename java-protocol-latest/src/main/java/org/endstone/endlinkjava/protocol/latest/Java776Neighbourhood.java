/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

/**
 * A column and whatever is known of the columns beside it, as far as light needs to see.
 *
 * <p>Light is the one thing computed here that does not stop at a column's own walls. Sunlight lands
 * in the street and spreads sideways into the face of the building next to it, and when the street
 * and the building are in different columns, a column lit alone leaves that face black - which is
 * what a building with one wall in shadow, its edges square on a chunk boundary, is.
 *
 * <p>One column of reach is enough. What the light walk needs from outside is the strip of blocks
 * immediately beyond each of the four walls: how far sunlight falls down it, and therefore how much
 * arrives at the wall. Anything further is reached by the spread itself once that seed is in.
 *
 * <p><strong>{@link #knows} is not {@code at() != NOTHING}.</strong> A column that has arrived still
 * reads {@link #NOTHING} everywhere its sections hold no blocks, which is most of the sky above it -
 * and open sky is exactly where the light comes from. Asking whether the column is there has to be a
 * separate question from asking what is in it, or every wall would be lit by a neighbour that has not
 * arrived, or none would be lit at all.
 */
public interface Java776Neighbourhood {
    /** Nothing is there: outside the world, above the terrain, or a column that has not arrived. */
    int NOTHING = -1;

    /** A column with nothing known around it, which is how one arrives before its neighbours. */
    Java776Neighbourhood NONE = new Java776Neighbourhood() {
        @Override
        public int at(int x, int y, int z) {
            return NOTHING;
        }

        @Override
        public boolean knows(int x, int z) {
            return false;
        }
    };

    /**
     * The block state at a position, where {@code x} and {@code z} may be one block outside the
     * column, and {@link #NOTHING} for a position with no block in it.
     */
    int at(int x, int y, int z);

    /**
     * Whether the column holding this position has arrived, whatever is in it.
     *
     * <p>{@code x} and {@code z} may be one block outside the column, which is how a caller asks
     * about a neighbour.
     */
    boolean knows(int x, int z);

    /** A height, at most {@code height}, from which everything known is empty. */
    default int top(int height) {
        return height;
    }

    /**
     * Copies a run of one column's row along {@code x}, with air where there is no block. The run must
     * not cross a column's edge.
     */
    default void copyRow(int x, int y, int z, int length, int[] into, int offset) {
        for (int index = 0; index < length; index++) {
            int state = at(x + index, y, z);
            into[offset + index] = state == NOTHING ? 0 : state;
        }
    }
}
