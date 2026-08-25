/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * An immutable protocol-776 chunk column, expressed the way the wire format wants it.
 *
 * <p>Sections are ordered bottom to top ({@code CHUNK-003}) and their count is implied by the
 * dimension height, so a column carries exactly the sections its dimension declares. A section that
 * holds one block state everywhere — empty air above the surface, solid stone below it — is a
 * {@link Uniform}, which the encoder writes as a single-value palette with no packed longs
 * ({@code CHUNK-005}). Only sections that actually vary need a {@link Dense} block array.
 */
public final class Java776Chunk {
    /** Blocks in one section: 16 x 16 x 16 ({@code CHUNK-009}). */
    public static final int SECTION_BLOCKS = 4_096;

    /** Biome cells in one section: 4 x 4 x 4 ({@code CHUNK-009}). */
    public static final int SECTION_BIOMES = 64;

    private Java776Chunk() {
    }

    /** One 16-block-tall section of a column. */
    public sealed interface Section permits Uniform, Dense {
        /** The biome id assigned to every cell of this section. */
        int biomeId();
    }

    /** A section whose every block is the same state. */
    public record Uniform(int blockStateId, int biomeId) implements Section {
        public Uniform {
            requireStateId(blockStateId, "blockStateId");
            requireStateId(biomeId, "biomeId");
        }
    }

    /**
     * A section with a per-block state array in wire order: X fastest, then Z, then Y, so the index
     * of a block is {@code (y << 8) | (z << 4) | x} ({@code CHUNK-010}).
     */
    public record Dense(int[] blockStateIds, int biomeId) implements Section {
        public Dense {
            Objects.requireNonNull(blockStateIds, "blockStateIds");
            if (blockStateIds.length != SECTION_BLOCKS) {
                throw new IllegalArgumentException(
                        "a dense section needs exactly " + SECTION_BLOCKS + " block states");
            }
            blockStateIds = blockStateIds.clone();
            for (int stateId : blockStateIds) {
                requireStateId(stateId, "blockStateId");
            }
            requireStateId(biomeId, "biomeId");
        }

        @Override
        public int[] blockStateIds() {
            return blockStateIds.clone();
        }

        /** Reads one block without copying the backing array. */
        public int blockStateIdAt(int index) {
            return blockStateIds[index];
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Dense value
                    && biomeId == value.biomeId
                    && Arrays.equals(blockStateIds, value.blockStateIds);
        }

        @Override
        public int hashCode() {
            return 31 * biomeId + Arrays.hashCode(blockStateIds);
        }

        @Override
        public String toString() {
            return "Dense[biomeId=" + biomeId + ", blockStateIds=" + SECTION_BLOCKS + " values]";
        }
    }

    /**
     * One chunk column.
     *
     * @param chunkX    chunk-space X
     * @param chunkZ    chunk-space Z
     * @param minimumY  the dimension's lowest block Y, {@code -64} for the vanilla overworld
     * @param sections  bottom-to-top sections; the vanilla overworld has 24 ({@code CHUNK-012})
     */
    public record Column(int chunkX, int chunkZ, int minimumY, List<Section> sections) {
        public Column {
            sections = List.copyOf(sections);
            if (sections.isEmpty()) {
                throw new IllegalArgumentException("a column needs at least one section");
            }
            if (sections.size() > 128) {
                throw new IllegalArgumentException("a column cannot exceed 128 sections");
            }
            if (minimumY % 16 != 0) {
                throw new IllegalArgumentException("minimumY must be section aligned");
            }
        }

        /** The block state at a column-local position, where {@code y} is absolute. */
        public int blockStateIdAt(int x, int y, int z) {
            int sectionIndex = Math.floorDiv(y - minimumY, 16);
            if (sectionIndex < 0 || sectionIndex >= sections.size()) {
                throw new IndexOutOfBoundsException("y " + y + " is outside the column");
            }
            Section section = sections.get(sectionIndex);
            if (section instanceof Uniform uniform) {
                return uniform.blockStateId();
            }
            int localY = Math.floorMod(y - minimumY, 16);
            return ((Dense) section).blockStateIdAt((localY << 8) | (z << 4) | x);
        }
    }

    private static void requireStateId(int value, String field) {
        if (value < 0) {
            throw new IllegalArgumentException(field + " cannot be negative");
        }
    }
}
