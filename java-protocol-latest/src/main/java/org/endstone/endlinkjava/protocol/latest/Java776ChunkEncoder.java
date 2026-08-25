/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Column;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Dense;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Section;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Uniform;
import org.endstone.endlinkjava.transport.JavaPacketWriter;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Encodes Chunk Data and Light {@code 0x2D} for protocol 776 ({@code CHUNK-001} .. {@code CHUNK-018}).
 *
 * <p>Two details of this format are easy to get wrong and are asserted by the vectors: packed
 * palette longs carry no long-array count of their own ({@code CHUNK-008}), and light masks include
 * one section below and one above the column, so real section {@code i} is bit {@code i + 1}
 * ({@code CHUNK-016}).
 */
public final class Java776ChunkEncoder {
    /** Heightmap type id for World Surface ({@code CHUNK-002}). */
    public static final int HEIGHTMAP_WORLD_SURFACE = 1;

    /** Heightmap type id for Motion Blocking ({@code CHUNK-002}). */
    public static final int HEIGHTMAP_MOTION_BLOCKING = 4;

    private static final int PACKET_ID = 0x2d;
    private static final int HEIGHTMAP_BITS = 9;
    private static final int HEIGHTMAP_COLUMNS = 256;
    private static final int LIGHT_ARRAY_BYTES = 2_048;
    private static final int MINIMUM_INDIRECT_BLOCK_BITS = 4;
    private static final int MAXIMUM_INDIRECT_BLOCK_BITS = 8;
    private static final int DIRECT_BLOCK_BITS = 15;

    private final int maxPacketBytes;
    private final int airStateId;
    private final int biomeRegistrySize;

    /**
     * @param maxPacketBytes    the encoder's byte budget for one chunk packet
     * @param airStateId        the generated {@code minecraft:air} state id, used for the non-air count
     * @param biomeRegistrySize the number of entries in the offered biome registry, which fixes the
     *                          direct biome palette width ({@code CHUNK-007})
     */
    public Java776ChunkEncoder(int maxPacketBytes, int airStateId, int biomeRegistrySize) {
        if (maxPacketBytes < 1) {
            throw new IllegalArgumentException("maxPacketBytes must be positive");
        }
        if (airStateId < 0) {
            throw new IllegalArgumentException("airStateId cannot be negative");
        }
        if (biomeRegistrySize < 1) {
            throw new IllegalArgumentException("biomeRegistrySize must be positive");
        }
        this.maxPacketBytes = maxPacketBytes;
        this.airStateId = airStateId;
        this.biomeRegistrySize = biomeRegistrySize;
    }

    /** Encodes one column, with full sky light above the surface and no block light. */
    public byte[] levelChunkWithLight(Column column) throws JavaProtocolException {
        Objects.requireNonNull(column, "column");
        JavaPacketWriter output = new JavaPacketWriter(maxPacketBytes);
        output.writeVarInt(PACKET_ID)
                .writeInt(column.chunkX())
                .writeInt(column.chunkZ());
        writeHeightmaps(output, column);

        JavaPacketWriter sections = new JavaPacketWriter(maxPacketBytes);
        for (Section section : column.sections()) {
            writeSection(sections, section);
        }
        output.writeByteArray(sections.toByteArray(), maxPacketBytes);

        output.writeVarInt(0); // No block entities in a translated column yet (CHUNK-011).
        writeLight(output, column);
        return output.toByteArray();
    }

    private void writeSection(JavaPacketWriter output, Section section) throws JavaProtocolException {
        int nonAir;
        if (section instanceof Uniform uniform) {
            nonAir = uniform.blockStateId() == airStateId ? 0 : Java776Chunk.SECTION_BLOCKS;
        } else {
            Dense dense = (Dense) section;
            nonAir = 0;
            for (int index = 0; index < Java776Chunk.SECTION_BLOCKS; index++) {
                if (dense.blockStateIdAt(index) != airStateId) {
                    nonAir++;
                }
            }
        }
        if (section.biomeId() >= biomeRegistrySize) {
            throw new JavaProtocolException("biome id " + section.biomeId()
                    + " is outside the offered registry of " + biomeRegistrySize + " biomes");
        }
        output.writeShort(nonAir);
        // Liquid count (CHUNK-004). Translated terrain carries no liquids yet; a wrong non-zero
        // value would desynchronise client-side fluid ticking, so it stays exact at zero.
        output.writeShort(0);

        if (section instanceof Uniform uniform) {
            writeSingleValuePalette(output, uniform.blockStateId());
        } else {
            writeBlockPalette(output, (Dense) section);
        }
        writeSingleValuePalette(output, section.biomeId());
    }

    private static void writeSingleValuePalette(JavaPacketWriter output, int value)
            throws JavaProtocolException {
        // Bits 0 means one global value and no packed longs at all (CHUNK-005).
        output.writeByte(0).writeVarInt(value);
    }

    private void writeBlockPalette(JavaPacketWriter output, Dense section) throws JavaProtocolException {
        Map<Integer, Integer> palette = new LinkedHashMap<>();
        for (int index = 0; index < Java776Chunk.SECTION_BLOCKS; index++) {
            palette.putIfAbsent(section.blockStateIdAt(index), palette.size());
            if (palette.size() > 1 << MAXIMUM_INDIRECT_BLOCK_BITS) {
                break;
            }
        }
        if (palette.size() == 1) {
            writeSingleValuePalette(output, section.blockStateIdAt(0));
            return;
        }

        int[] values = new int[Java776Chunk.SECTION_BLOCKS];
        if (palette.size() <= 1 << MAXIMUM_INDIRECT_BLOCK_BITS) {
            int bits = Math.max(MINIMUM_INDIRECT_BLOCK_BITS, bitsFor(palette.size()));
            output.writeByte(bits).writeVarInt(palette.size());
            for (Integer stateId : palette.keySet()) {
                output.writeVarInt(stateId);
            }
            for (int index = 0; index < values.length; index++) {
                values[index] = palette.get(section.blockStateIdAt(index));
            }
            writePackedValues(output, values, bits);
            return;
        }

        // A direct palette uses exactly 15 bits and omits the palette list (CHUNK-006).
        output.writeByte(DIRECT_BLOCK_BITS);
        for (int index = 0; index < values.length; index++) {
            int stateId = section.blockStateIdAt(index);
            if (stateId >= 1 << DIRECT_BLOCK_BITS) {
                throw new JavaProtocolException(
                        "block state " + stateId + " does not fit a direct 15-bit palette");
            }
            values[index] = stateId;
        }
        writePackedValues(output, values, DIRECT_BLOCK_BITS);
    }

    private void writeHeightmaps(JavaPacketWriter output, Column column) throws JavaProtocolException {
        int[] surface = new int[HEIGHTMAP_COLUMNS];
        int topY = column.minimumY() + column.sections().size() * 16 - 1;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int height = 0;
                for (int y = topY; y >= column.minimumY(); y--) {
                    if (column.blockStateIdAt(x, y, z) != airStateId) {
                        // Values are offsets from minimumY - 1, so an empty column is 0 (CHUNK-013).
                        height = y - (column.minimumY() - 1);
                        break;
                    }
                }
                surface[(z << 4) | x] = height;
            }
        }
        output.writeVarInt(2);
        writeHeightmap(output, HEIGHTMAP_WORLD_SURFACE, surface);
        writeHeightmap(output, HEIGHTMAP_MOTION_BLOCKING, surface);
    }

    private static void writeHeightmap(JavaPacketWriter output, int type, int[] values)
            throws JavaProtocolException {
        int valuesPerLong = 64 / HEIGHTMAP_BITS;
        int longCount = (values.length + valuesPerLong - 1) / valuesPerLong;
        output.writeVarInt(type).writeVarInt(longCount);
        writePackedValues(output, values, HEIGHTMAP_BITS);
    }

    private void writeLight(JavaPacketWriter output, Column column) throws JavaProtocolException {
        // Masks cover one section below and one above the column (CHUNK-016).
        // Masks cover one section below and one above the column, so real section i is bit i + 1
        // (CHUNK-016).
        int sectionCount = column.sections().size();
        int lightSections = sectionCount + 2;
        boolean[] lit = new boolean[lightSections];
        boolean openToSky = true;
        for (int index = sectionCount - 1; index >= 0; index--) {
            Section section = column.sections().get(index);
            openToSky &= section instanceof Uniform uniform && uniform.blockStateId() == airStateId;
            lit[index + 1] = openToSky;
        }
        lit[lightSections - 1] = true;  // The section above the column always sees the sky.

        long[] skyMask = new long[(lightSections + 63) / 64];
        long[] emptySkyMask = new long[skyMask.length];
        int populated = 0;
        for (int index = 0; index < lightSections; index++) {
            if (lit[index]) {
                skyMask[index >> 6] |= 1L << (index & 63);
                populated++;
            } else {
                emptySkyMask[index >> 6] |= 1L << (index & 63);
            }
        }

        writeBitSet(output, skyMask);
        writeBitSet(output, new long[0]);   // No block light is translated yet.
        writeBitSet(output, emptySkyMask);
        writeBitSet(output, new long[0]);

        byte[] full = new byte[LIGHT_ARRAY_BYTES];
        Arrays.fill(full, (byte) 0xff);
        output.writeVarInt(populated);
        for (int index = 0; index < populated; index++) {
            output.writeByteArray(full, LIGHT_ARRAY_BYTES);
        }
        output.writeVarInt(0);
    }

    private static void writeBitSet(JavaPacketWriter output, long[] words) throws JavaProtocolException {
        // A variable BitSet is a VarInt long count followed by its words (WIRE-008).
        output.writeVarInt(words.length);
        for (long word : words) {
            output.writeLong(word);
        }
    }

    /**
     * Packs values low bits first, never letting one cross a long boundary ({@code CHUNK-009}). The
     * long count is implied by the entry count and never prefixed ({@code CHUNK-008}).
     */
    static void writePackedValues(JavaPacketWriter output, int[] values, int bits)
            throws JavaProtocolException {
        if (bits < 1 || bits > 32) {
            throw new IllegalArgumentException("bits must be between 1 and 32");
        }
        int valuesPerLong = 64 / bits;
        long mask = bits == 32 ? 0xffff_ffffL : (1L << bits) - 1;
        int longCount = (values.length + valuesPerLong - 1) / valuesPerLong;
        for (int longIndex = 0; longIndex < longCount; longIndex++) {
            long packed = 0L;
            for (int slot = 0; slot < valuesPerLong; slot++) {
                int valueIndex = longIndex * valuesPerLong + slot;
                if (valueIndex >= values.length) {
                    break;
                }
                packed |= (values[valueIndex] & mask) << (slot * bits);
            }
            output.writeLong(packed);
        }
    }

    /** The smallest number of bits that can hold {@code count} distinct indices. */
    static int bitsFor(int count) {
        int bits = 1;
        while ((1 << bits) < count) {
            bits++;
        }
        return bits;
    }
}
