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
     * <p>Both stop at the column's own walls, because a neighbouring column is not available here.
     * That leaves a seam at a chunk boundary under an overhang and beside a light source, and
     * nowhere else.
     */
    private void writeLight(
            JavaPacketWriter output, int[] states, int height, Java776Neighbourhood around)
            throws JavaProtocolException {
        // Masks cover one section below and one above the column, so real section i is bit i + 1
        // (CHUNK-016).
        int sectionCount = height / 16;
        int lightSections = sectionCount + 2;
        byte[] sky = skyLight(states, height, around);
        byte[] block = blockLight(states, height);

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

    /**
     * One sky-light level per block in the column, indexed {@code (y * 256 + (z << 4) + x)} with y
     * measured from the bottom of the column.
     *
     * <p>Direct sunlight alone is not enough. It lights the top of every block that can see the sky
     * and leaves everything else at zero, which puts a hard edge under every overhang and turns the
     * face of every building black. Sky light therefore spreads sideways from where it lands, losing
     * what each block it enters takes out of it.
     */
    private byte[] skyLight(int[] states, int height, Java776Neighbourhood around) {
        byte[] sky = new byte[states.length];
        IntQueue queue = new IntQueue(states.length);

        // Sunlight falls straight down a strip until something takes light out of it, losing nothing
        // on the way. A pane of glass, a flower and a sign are all transparent to it, which is why
        // this is not the same question as whether the block is air.
        for (int strip = 0; strip < HEIGHTMAP_COLUMNS; strip++) {
            for (int y = height - 1; y >= 0; y--) {
                int at = y * HEIGHTMAP_COLUMNS + strip;
                if (!light.passesSunlight(states[at])) {
                    break;
                }
                sky[at] = MAX_LIGHT;
                queue.add(at);
            }
        }
        seedFromNeighbours(states, sky, queue, height, around);
        return spread(states, sky, queue, height);
    }

    /**
     * Lets sunlight in through the column's four walls, from the columns beyond them.
     *
     * <p>Sunlight landing in the street lights the face of the building beside it, and when the two
     * are in different columns a column lit alone leaves that face black - a whole wall in shadow
     * with its edges on a chunk boundary, which is what this exists to stop.
     *
     * <p>What is read from outside is only how far sunlight falls straight down the strip beyond each
     * wall. That is the light that is really there in the open, and it is the part a wall is lit by.
     * Light that reached the neighbouring strip by spreading sideways within its own column is not
     * modelled and would need that column's whole walk; what it would add is a little more light deep
     * under an overhang, and its absence is dimness rather than blackness.
     */
    private void seedFromNeighbours(
            int[] states, byte[] sky, IntQueue queue, int height, Java776Neighbourhood around) {
        for (int side = 0; side < 4; side++) {
            for (int along = 0; along < 16; along++) {
                // The strip just outside this wall, and the column's own blocks against it.
                int outsideX = side == 0 ? -1 : side == 1 ? 16 : along;
                int outsideZ = side == 2 ? -1 : side == 3 ? 16 : along;
                int insideX = side == 0 ? 0 : side == 1 ? 15 : along;
                int insideZ = side == 2 ? 0 : side == 3 ? 15 : along;
                if (!around.knows(outsideX, outsideZ)) {
                    // That column has not arrived. Its wall is settled when it does.
                    continue;
                }
                for (int y = height - 1; y >= 0; y--) {
                    int beyond = around.at(outsideX, y, outsideZ);
                    // Nothing there is open sky, which is where the light is coming from; only
                    // something that really stops the sun ends the strip.
                    if (beyond != Java776Neighbourhood.NOTHING && !light.passesSunlight(beyond)) {
                        // Once something outside stops the sun, everything below it is in shadow as
                        // far as this can see, and there is nothing left to let in.
                        break;
                    }
                    int at = y * HEIGHTMAP_COLUMNS + (insideZ << 4) + insideX;
                    int reduced = MAX_LIGHT - Math.max(1, light.dampening(states[at]));
                    if (reduced <= sky[at]) {
                        continue;
                    }
                    sky[at] = (byte) reduced;
                    queue.add(at);
                }
            }
        }
    }

    /**
     * One block-light level per block in the column.
     *
     * <p>Torches, lanterns, glowstone and lava are the only reason an enclosed room is not black,
     * and they are the whole of it: sky light does not reach inside a building.
     */
    private byte[] blockLight(int[] states, int height) {
        byte[] block = new byte[states.length];
        IntQueue queue = new IntQueue(1_024);
        for (int at = 0; at < states.length; at++) {
            int emission = light.emission(states[at]);
            if (emission > 0) {
                block[at] = (byte) emission;
                queue.add(at);
            }
        }
        return spread(states, block, queue, height);
    }

    /**
     * Spreads what is already lit outwards, one block at a time, until nothing gets brighter.
     *
     * <p>A block takes its own dampening out of whatever enters it, and never less than one, which
     * is what makes light fade with distance at all. A position joins the queue only when it gets
     * brighter, and no position can get brighter more than fifteen times, so the walk terminates -
     * but a dim source reached before a bright one does put the same position in twice, which is why
     * the queue grows rather than being sized to the column.
     */
    private byte[] spread(int[] states, byte[] levels, IntQueue queue, int height) {
        for (int head = 0; head < queue.size(); head++) {
            int at = queue.get(head);
            int level = levels[at];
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
                int reduced = level - Math.max(1, light.dampening(states[next]));
                if (reduced <= levels[next]) {
                    continue;
                }
                levels[next] = (byte) reduced;
                queue.add(next);
            }
        }
        return levels;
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
