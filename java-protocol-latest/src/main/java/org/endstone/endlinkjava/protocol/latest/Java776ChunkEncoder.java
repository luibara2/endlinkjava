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
import java.util.List;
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
    /** Full daylight, and the largest value a light nibble can hold. */
    private static final byte MAX_LIGHT = 15;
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

        writeBlockEntities(output, column);
        writeLight(output, column);
        return output.toByteArray();
    }

    /**
     * Writes the column's block entities ({@code CHUNK-011}).
     *
     * <p>A chest, a sign, a shulker box or a banner has an empty block model and is drawn by a
     * renderer that only runs where a block entity says it should. Leaving these out does not make
     * the block plain: it makes it invisible, while still solid to walk into.
     *
     * <p>An entry is the two positions packed into one byte, the absolute Y as a short, the type's
     * numeric id, and the entity's data. The data is a whole NBT root, so a block entity that needs
     * none is a single {@code TAG_End} byte rather than an empty compound.
     */
    private void writeBlockEntities(JavaPacketWriter output, Column column)
            throws JavaProtocolException {
        List<Java776Chunk.BlockEntity> blockEntities = column.blockEntities();
        output.writeVarInt(blockEntities.size());
        for (Java776Chunk.BlockEntity blockEntity : blockEntities) {
            output.writeByte((blockEntity.x() << 4) | blockEntity.z())
                    .writeShort(blockEntity.y())
                    .writeVarInt(blockEntity.typeId())
                    .writeBytes(blockEntity.nbt());
        }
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

    /**
     * Writes sky light for the column, computed here because the other edition never sends any.
     *
     * <p>A Bedrock server transmits no light at all: its client works light out locally. A Java
     * client does not, so anything this leaves out renders black.
     *
     * <p>Direct sunlight alone is not enough. It lights the top of every block that can see the sky
     * and leaves everything else at zero, which puts a hard edge under every overhang, turns the
     * face of every building black, and stripes a floor under a tree light-dark-light by column. Sky
     * light therefore spreads sideways from where it lands, one level per block, the way it does on
     * both editions. Only air carries it; anything else stops it, so a wall still casts a shadow.
     *
     * <p>The spread stops at the column's own walls, because a neighbouring column is not available
     * here. That leaves a seam at a chunk boundary under an overhang and nowhere else. Block light -
     * torches, lanterns, glowstone - is still not translated at all, so an enclosed room is dark
     * however well lit it is.
     */
    private void writeLight(JavaPacketWriter output, Column column) throws JavaProtocolException {
        // Masks cover one section below and one above the column, so real section i is bit i + 1
        // (CHUNK-016).
        int sectionCount = column.sections().size();
        int lightSections = sectionCount + 2;
        int height = sectionCount * 16;
        byte[] sky = skyLight(column, height);

        long[] skyMask = new long[(lightSections + 63) / 64];
        for (int index = 0; index < lightSections; index++) {
            skyMask[index >> 6] |= 1L << (index & 63);
        }

        writeBitSet(output, skyMask);
        writeBitSet(output, new long[0]);   // No block light is translated yet.
        writeBitSet(output, new long[0]);   // Every sky section carries values, so none is empty.
        writeBitSet(output, new long[0]);

        output.writeVarInt(lightSections);
        byte[] nibbles = new byte[LIGHT_ARRAY_BYTES];
        for (int index = 0; index < lightSections; index++) {
            packSkyLight(nibbles, sky, (index - 1) * 16, height);
            output.writeByteArray(nibbles, LIGHT_ARRAY_BYTES);
        }
        output.writeVarInt(0);
    }

    /**
     * One sky-light level per block in the column, indexed {@code (y * 16 + z) * 16 + x} with y
     * measured from the bottom of the column.
     */
    private byte[] skyLight(Column column, int height) {
        byte[] sky = new byte[height * HEIGHTMAP_COLUMNS];
        int[] queue = new int[sky.length];
        int tail = 0;

        // Sunlight falls straight down each strip until something stops it, losing nothing on the
        // way. Only the lowest lit block of a strip needs to seed the spread: everything above it is
        // already at full strength and can light nothing brighter.
        for (int strip = 0; strip < HEIGHTMAP_COLUMNS; strip++) {
            int x = strip & 15;
            int z = strip >> 4;
            for (int y = height - 1; y >= 0; y--) {
                if (column.blockStateIdAt(x, column.minimumY() + y, z) != airStateId) {
                    break;
                }
                int at = y * HEIGHTMAP_COLUMNS + strip;
                sky[at] = MAX_LIGHT;
                queue[tail++] = at;
            }
        }

        for (int head = 0; head < tail; head++) {
            int at = queue[head];
            int level = sky[at];
            if (level <= 1) {
                continue;
            }
            int strip = at % HEIGHTMAP_COLUMNS;
            int y = at / HEIGHTMAP_COLUMNS;
            int x = strip & 15;
            int z = strip >> 4;
            for (int side = 0; side < 6; side++) {
                int nextX = x + (side == 0 ? -1 : side == 1 ? 1 : 0);
                int nextZ = z + (side == 2 ? -1 : side == 3 ? 1 : 0);
                int nextY = y + (side == 4 ? -1 : side == 5 ? 1 : 0);
                if (nextX < 0 || nextX > 15 || nextZ < 0 || nextZ > 15
                        || nextY < 0 || nextY >= height) {
                    continue;
                }
                int next = nextY * HEIGHTMAP_COLUMNS + (nextZ << 4) + nextX;
                if (sky[next] >= level - 1
                        || column.blockStateIdAt(nextX, column.minimumY() + nextY, nextZ) != airStateId) {
                    continue;
                }
                sky[next] = (byte) (level - 1);
                queue[tail++] = next;
            }
        }
        return sky;
    }

    /**
     * Packs one section of the computed light into nibbles. A light array is indexed the way Java
     * indexes blocks - {@code (y << 8) | (z << 4) | x} - at four bits per block, low nibble first.
     *
     * <p>{@code baseY} is measured from the bottom of the column, so the section below it is
     * negative and the one above it runs past the top; both are outside the world and stay dark
     * below and fully lit above.
     */
    private static void packSkyLight(byte[] nibbles, byte[] sky, int baseY, int height) {
        Arrays.fill(nibbles, (byte) 0);
        for (int y = 0; y < 16; y++) {
            int columnY = baseY + y;
            for (int strip = 0; strip < HEIGHTMAP_COLUMNS; strip++) {
                int level;
                if (columnY >= height) {
                    level = MAX_LIGHT;
                } else if (columnY < 0) {
                    level = 0;
                } else {
                    level = sky[columnY * HEIGHTMAP_COLUMNS + strip];
                }
                if (level == 0) {
                    continue;
                }
                int index = (y << 8) | strip;
                int at = index >> 1;
                nibbles[at] |= (byte) ((index & 1) == 0 ? level : level << 4);
            }
        }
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
