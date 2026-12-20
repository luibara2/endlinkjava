/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Column;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Dense;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Section;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Uniform;
import org.endstone.endlinkjava.transport.JavaConnectionPhase;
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
    /** More than any light mask a column's sections need; a bound on the byte form of one. */
    private static final int MAX_BIT_SET_BYTES = 1_024;

    private final int maxPacketBytes;
    private final int airStateId;
    private final int biomeRegistrySize;
    private final Java776Light light;

    /**
     * The release the connection this encodes for speaks. Terrain is built in 776's block states and
     * renumbered here, at the one place each state id is written.
     */
    private volatile JavaWireVersion wire = JavaWireVersion.V776;

    /**
     * @param maxPacketBytes    the encoder's byte budget for one chunk packet
     * @param airStateId        the generated {@code minecraft:air} state id, used for the non-air count
     * @param biomeRegistrySize the number of entries in the offered biome registry, which fixes the
     *                          direct biome palette width ({@code CHUNK-007})
     * @param light             what each block state does to light, which is what the other edition
     *                          never sends and its client works out for itself
     */
    public Java776ChunkEncoder(
            int maxPacketBytes,
            int airStateId,
            int biomeRegistrySize,
            Java776Light light
    ) {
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
        this.light = Objects.requireNonNull(light, "light");
    }

    /** Speaks {@code version} from the next column on. */
    public void useWire(JavaWireVersion version) {
        wire = Objects.requireNonNull(version, "version");
    }

    /** Encodes one column, resolved on its own, with nothing known of the columns beside it. */
    public byte[] levelChunkWithLight(Column column) throws JavaProtocolException {
        return levelChunkWithLight(column, Java776Neighbourhood.NONE);
    }

    /**
     * Encodes one column, lit against whatever is known of the four columns around it.
     *
     * <p>Light is the only thing here that reads past the column's own walls; see
     * {@link Java776Neighbourhood}.
     */
    public byte[] levelChunkWithLight(Column column, Java776Neighbourhood around)
            throws JavaProtocolException {
        Objects.requireNonNull(column, "column");
        Objects.requireNonNull(around, "around");
        JavaPacketWriter output = new JavaPacketWriter(maxPacketBytes);
        int height = column.sections().size() * 16;
        int[] states = flatten(column, height);

        output.writeVarInt(wire.clientbound(JavaConnectionPhase.PLAY, PACKET_ID))
                .writeInt(column.chunkX())
                .writeInt(column.chunkZ());
        writeHeightmaps(output, states, height);

        JavaPacketWriter sections = new JavaPacketWriter(maxPacketBytes);
        for (Section section : column.sections()) {
            writeSection(sections, section);
        }
        output.writeByteArray(sections.toByteArray(), maxPacketBytes);

        writeBlockEntities(output, column);
        writeLight(output, states, height, around);
        return output.toByteArray();
    }

    /**
     * Light Update {@code 0x30}: the same light a column was sent with, worked out again.
     *
     * <p>A column that arrives before its neighbours is lit against walls with nothing behind them,
     * and nothing it is sent later changes that on its own. When a neighbour does arrive, the first
     * column's light is computed again with the neighbour in place and sent as this - which is the
     * light half of what {@code settleSeams} already does for the blocks themselves.
     */
    public byte[] lightUpdate(Column column, Java776Neighbourhood around)
            throws JavaProtocolException {
        Objects.requireNonNull(column, "column");
        Objects.requireNonNull(around, "around");
        int height = column.sections().size() * 16;
        int[] states = flatten(column, height);
        JavaPacketWriter output = new JavaPacketWriter(maxPacketBytes);
        output.writeVarInt(wire.clientbound(JavaConnectionPhase.PLAY, 0x30))
                .writeVarInt(column.chunkX())
                .writeVarInt(column.chunkZ());
        writeLight(output, states, height, around);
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
                    .writeVarInt(wire.blockEntityType(blockEntity.typeId()))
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
            writeSingleValuePalette(output, wire.blockState(uniform.blockStateId()));
        } else {
            writeBlockPalette(output, (Dense) section);
        }
        writeSingleValuePalette(output, wire.map("minecraft:worldgen/biome", section.biomeId()));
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
            writeSingleValuePalette(output, wire.blockState(section.blockStateIdAt(0)));
            return;
        }

        int[] values = new int[Java776Chunk.SECTION_BLOCKS];
        if (palette.size() <= 1 << MAXIMUM_INDIRECT_BLOCK_BITS) {
            int bits = Math.max(MINIMUM_INDIRECT_BLOCK_BITS, bitsFor(palette.size()));
            output.writeByte(bits).writeVarInt(palette.size());
            for (Integer stateId : palette.keySet()) {
                output.writeVarInt(wire.blockState(stateId));
            }
            for (int index = 0; index < values.length; index++) {
                values[index] = palette.get(section.blockStateIdAt(index));
            }
            writePackedValues(output, values, bits);
            return;
        }

        // A direct palette omits the palette list and is exactly as wide as the release's whole block
        // state count needs (CHUNK-006): 15 bits for 26.2's 32,366 states, and 16 for 26.3's 35,723,
        // which crossed 2^15. The width is the client's own ceil(log2(states)), so a single state
        // too many is a whole bit more per block, and a section written a bit narrow is read as
        // garbage from its first long on.
        int directBits = bitsFor(wire.blockStateCount());
        output.writeByte(directBits);
        for (int index = 0; index < values.length; index++) {
            int stateId = wire.blockState(section.blockStateIdAt(index));
            if (stateId >= 1 << directBits) {
                throw new JavaProtocolException(
                        "block state " + stateId + " does not fit a direct " + directBits + "-bit palette");
            }
            values[index] = stateId;
        }
        writePackedValues(output, values, directBits);
    }

    private void writeHeightmaps(JavaPacketWriter output, int[] states, int height)
            throws JavaProtocolException {
        int[] surface = new int[HEIGHTMAP_COLUMNS];
        for (int strip = 0; strip < HEIGHTMAP_COLUMNS; strip++) {
            int top = 0;
            for (int y = height - 1; y >= 0; y--) {
                if (states[y * HEIGHTMAP_COLUMNS + strip] != airStateId) {
                    // Values are offsets from minimumY - 1, so an empty column is 0 (CHUNK-013).
                    top = y + 1;
                    break;
                }
            }
            surface[strip] = top;
        }
        output.writeVarInt(2);
        writeHeightmap(output, HEIGHTMAP_WORLD_SURFACE, surface);
        writeHeightmap(output, HEIGHTMAP_MOTION_BLOCKING, surface);
    }

    /**
     * The column's block states in one array, indexed {@code (y * 256 + (z << 4) + x)} with y
     * measured from the bottom of the column.
     *
     * <p>Light is worked out by walking the whole column several times over. Reading each block
     * through the section list costs a division and a cast on every one of the hundred thousand
     * positions, several times per column, for a value that does not change while it is being read.
     */
    private static int[] flatten(Column column, int height) {
        int[] states = new int[height * HEIGHTMAP_COLUMNS];
        int minimumY = column.minimumY();
        for (int index = 0; index < column.sections().size(); index++) {
            Section section = column.sections().get(index);
            int base = index * 16 * HEIGHTMAP_COLUMNS;
            if (section instanceof Uniform uniform) {
                Arrays.fill(states, base, base + 16 * HEIGHTMAP_COLUMNS, uniform.blockStateId());
                continue;
            }
            Dense dense = (Dense) section;
            for (int offset = 0; offset < Java776Chunk.SECTION_BLOCKS; offset++) {
                states[base + offset] = dense.blockStateIdAt(offset);
            }
        }
        if (minimumY % 16 != 0) {
            throw new IllegalStateException("minimumY must be section aligned");
        }
        return states;
    }

    private static void writeHeightmap(JavaPacketWriter output, int type, int[] values)
            throws JavaProtocolException {
        int valuesPerLong = 64 / HEIGHTMAP_BITS;
        int longCount = (values.length + valuesPerLong - 1) / valuesPerLong;
        output.writeVarInt(type).writeVarInt(longCount);
        writePackedValues(output, values, HEIGHTMAP_BITS);
    }

    /**
     * Writes both kinds of light for the column, computed here because the other edition sends none.
     *
     * <p>A Bedrock server transmits no light at all: its client works light out locally. A Java
     * client does not, so anything this leaves out renders black.
     *
     * <p>Sky light falls straight down every strip while nothing takes anything out of it - through
     * air, glass, a flower, a sign - and then spreads outwards, losing whatever each block it enters
     * takes. Block light does the same from every torch, lantern, campfire and pool of lava.
     *
     * <p>A side of a partial block that is full stops light crossing it.
     */
    private void writeLight(
            JavaPacketWriter output, int[] states, int height, Java776Neighbourhood around)
            throws JavaProtocolException {
        // Masks cover one section below and one above the column, so real section i is bit i + 1
        // (CHUNK-016).
        int sectionCount = height / 16;
        int lightSections = sectionCount + 2;
        int rows = Math.min(height, Math.max(occupiedRows(states), around.top(height)) + LIGHT_REACH + 2);
        int[] window = lightWindow(states, rows, around);
        int ceiling = lightCeiling(window, height);
        byte[] sky = centre(skyLight(window, ceiling), height, rows);
        Arrays.fill(sky, ceiling * HEIGHTMAP_COLUMNS, sky.length, MAX_LIGHT);
        byte[] block = centre(blockLight(window, ceiling), height, rows);

        long[] mask = new long[(lightSections + 63) / 64];
        for (int index = 0; index < lightSections; index++) {
            mask[index >> 6] |= 1L << (index & 63);
        }

        writeBitSet(output, mask);
        writeBitSet(output, mask);
        writeBitSet(output, new long[0]);   // Every section carries values, so none is empty.
        writeBitSet(output, new long[0]);

        output.writeVarInt(lightSections);
        byte[] nibbles = new byte[LIGHT_ARRAY_BYTES];
        for (int index = 0; index < lightSections; index++) {
            packLight(nibbles, sky, (index - 1) * 16, height, MAX_LIGHT);
            output.writeByteArray(nibbles, LIGHT_ARRAY_BYTES);
        }
        output.writeVarInt(lightSections);
        for (int index = 0; index < lightSections; index++) {
            // Nothing outside the column emits, so the sections beyond it are dark at both ends.
            packLight(nibbles, block, (index - 1) * 16, height, (byte) 0);
            output.writeByteArray(nibbles, LIGHT_ARRAY_BYTES);
        }
    }

    private static final int LIGHT_REACH = 14;
    private static final int WINDOW = 16 + 2 * LIGHT_REACH;
    private static final int UNKNOWN = -1;
    private static final int DOWN = 0;
    private static final int[] SIDE_DIRECTIONS = {4, 5, 2, 3, 0, 1};

    private int[] lightWindow(int[] states, int height, Java776Neighbourhood around) {
        int plane = WINDOW * WINDOW;
        int[] window = new int[height * plane];
        Arrays.fill(window, UNKNOWN);
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < 16; z++) {
                System.arraycopy(states, y * HEIGHTMAP_COLUMNS + (z << 4), window,
                        y * plane + (z + LIGHT_REACH) * WINDOW + LIGHT_REACH, 16);
            }
        }
        for (int wz = 0; wz < WINDOW; wz++) {
            int z = wz - LIGHT_REACH;
            for (int[] run : NEIGHBOUR_RUNS) {
                int x = run[0];
                boolean own = x == 0 && z >= 0 && z < 16;
                if (own || !around.knows(x, z)) {
                    continue;
                }
                int strip = wz * WINDOW + x + LIGHT_REACH;
                for (int y = 0; y < height; y++) {
                    around.copyRow(x, y, z, run[1], window, y * plane + strip);
                }
            }
        }
        return window;
    }

    private static final int[][] NEIGHBOUR_RUNS = {{-LIGHT_REACH, LIGHT_REACH}, {0, 16}, {16, LIGHT_REACH}};

    private static int occupiedRows(int[] states) {
        for (int at = states.length - 1; at >= 0; at--) {
            if (states[at] != 0) {
                return at / HEIGHTMAP_COLUMNS + 1;
            }
        }
        return 0;
    }

    private int lightCeiling(int[] window, int height) {
        int plane = WINDOW * WINDOW;
        for (int at = window.length - 1; at >= 0; at--) {
            int state = window[at];
            if (state > 0 && (light.dampening(state) > 0 || light.emission(state) > 0 || light.faces(state) != 0)) {
                return Math.min(height, at / plane + LIGHT_REACH + 2);
            }
        }
        return Math.min(height, 1);
    }

    private int dampening(int state) {
        return state < 0 ? MAX_LIGHT : light.dampening(state);
    }

    private byte[] skyLight(int[] window, int height) {
        int plane = WINDOW * WINDOW;
        byte[] sky = new byte[window.length];
        int[] blocker = new int[plane];
        for (int strip = 0; strip < plane; strip++) {
            int y = height - 1;
            while (y >= 0 && dampening(window[y * plane + strip]) == 0
                    && (y == height - 1 || !light.blocks(
                            window[(y + 1) * plane + strip], window[y * plane + strip], DOWN))) {
                sky[y * plane + strip] = MAX_LIGHT;
                y--;
            }
            blocker[strip] = y;
        }
        IntQueue queue = new IntQueue(1_024);
        for (int wz = 0; wz < WINDOW; wz++) {
            for (int wx = 0; wx < WINDOW; wx++) {
                int strip = wz * WINDOW + wx;
                int reach = blocker[strip] + 1;
                if (wx > 0) {
                    reach = Math.max(reach, blocker[strip - 1]);
                }
                if (wx < WINDOW - 1) {
                    reach = Math.max(reach, blocker[strip + 1]);
                }
                if (wz > 0) {
                    reach = Math.max(reach, blocker[strip - WINDOW]);
                }
                if (wz < WINDOW - 1) {
                    reach = Math.max(reach, blocker[strip + WINDOW]);
                }
                int top = Math.min(reach, height - 1);
                for (int y = blocker[strip] + 1; y <= top; y++) {
                    queue.add(y * plane + strip);
                }
            }
        }
        return spread(window, sky, queue, height);
    }

    private byte[] blockLight(int[] window, int height) {
        byte[] block = new byte[window.length];
        IntQueue queue = new IntQueue(1_024);
        for (int at = 0; at < height * WINDOW * WINDOW; at++) {
            int state = window[at];
            if (state < 0) {
                continue;
            }
            int emission = light.emission(state);
            if (emission > 0) {
                block[at] = (byte) emission;
                queue.add(at);
            }
        }
        return spread(window, block, queue, height);
    }

    private byte[] spread(int[] window, byte[] levels, IntQueue queue, int height) {
        int plane = WINDOW * WINDOW;
        for (int head = 0; head < queue.size(); head++) {
            int at = queue.get(head);
            int level = levels[at];
            if (level <= 1) {
                continue;
            }
            int strip = at % plane;
            int y = at / plane;
            int wx = strip % WINDOW;
            int wz = strip / WINDOW;
            for (int side = 0; side < 6; side++) {
                int nextX = wx + (side == 0 ? -1 : side == 1 ? 1 : 0);
                int nextZ = wz + (side == 2 ? -1 : side == 3 ? 1 : 0);
                int nextY = y + (side == 4 ? -1 : side == 5 ? 1 : 0);
                if (nextX < 0 || nextX >= WINDOW || nextZ < 0 || nextZ >= WINDOW
                        || nextY < 0 || nextY >= height) {
                    continue;
                }
                int next = nextY * plane + nextZ * WINDOW + nextX;
                int reduced = level - Math.max(1, dampening(window[next]));
                if (reduced <= levels[next] || light.blocks(window[at], window[next], SIDE_DIRECTIONS[side])) {
                    continue;
                }
                levels[next] = (byte) reduced;
                queue.add(next);
            }
        }
        return levels;
    }

    private static byte[] centre(byte[] levels, int height, int rows) {
        int plane = WINDOW * WINDOW;
        byte[] out = new byte[height * HEIGHTMAP_COLUMNS];
        for (int y = 0; y < rows; y++) {
            for (int z = 0; z < 16; z++) {
                System.arraycopy(levels, y * plane + (z + LIGHT_REACH) * WINDOW + LIGHT_REACH, out,
                        y * HEIGHTMAP_COLUMNS + (z << 4), 16);
            }
        }
        return out;
    }

    /** A growable list of positions still to spread light from, without boxing each one. */
    private static final class IntQueue {
        private int[] values;
        private int size;

        private IntQueue(int capacity) {
            values = new int[Math.max(16, capacity)];
        }

        void add(int value) {
            if (size == values.length) {
                values = Arrays.copyOf(values, values.length * 2);
            }
            values[size++] = value;
        }

        int get(int index) {
            return values[index];
        }

        int size() {
            return size;
        }
    }

    /**
     * Packs one section of computed light into nibbles. A light array is indexed the way Java
     * indexes blocks - {@code (y << 8) | (z << 4) | x} - at four bits per block, low nibble first.
     *
     * <p>{@code baseY} is measured from the bottom of the column, so the section below it is
     * negative and the one above it runs past the top. Both are outside the world: below is always
     * dark, and above is {@code outside}, which is full daylight for sky light and nothing at all
     * for block light.
     */
    private static void packLight(byte[] nibbles, byte[] levels, int baseY, int height, byte outside) {
        Arrays.fill(nibbles, (byte) 0);
        for (int y = 0; y < 16; y++) {
            int columnY = baseY + y;
            for (int strip = 0; strip < HEIGHTMAP_COLUMNS; strip++) {
                int level;
                if (columnY >= height) {
                    level = outside;
                } else if (columnY < 0) {
                    level = 0;
                } else {
                    level = levels[columnY * HEIGHTMAP_COLUMNS + strip];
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

    private void writeBitSet(JavaPacketWriter output, long[] words) throws JavaProtocolException {
        if (wire.atLeast(JavaWireVersion.PROTOCOL_777)) {
            // 26.3 writes a BitSet as ByteBufCodecs.BIT_SET: a length-prefixed byte array of
            // BitSet.toByteArray - little-endian bytes, trailing zero bytes dropped - where 26.2 wrote
            // a count of big-endian longs. The same mask is fewer bytes and no longer word-aligned,
            // and reading one as the other is what made every 26.3 chunk undecodable. Read out of
            // ByteBufCodecs$15 in the pinned 26.3 client.
            output.writeByteArray(java.util.BitSet.valueOf(words).toByteArray(), MAX_BIT_SET_BYTES);
            return;
        }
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
