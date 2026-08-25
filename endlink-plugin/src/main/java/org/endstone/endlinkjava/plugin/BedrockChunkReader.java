/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import io.netty.buffer.ByteBuf;
import org.endstone.endlinkjava.protocol.latest.Java776BlockStates;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.util.Arrays;

/**
 * Decodes the block storage of one Bedrock chunk column into Java block-state ids.
 *
 * <p>Only the block sections are read. Biomes, border blocks and block entities follow them in the
 * payload and are deliberately left alone: nothing downstream needs them yet, and stopping early
 * cannot corrupt what has already been decoded.
 *
 * <p>Two details differ from the Java side and are easy to get wrong. Bedrock packs a section in
 * x-major order, so its index is {@code (x << 8) | (z << 4) | y} with Y varying fastest, where Java
 * varies X fastest. And a Bedrock palette word never lets a value straddle a 32-bit boundary, so the
 * spare high bits of each word are padding.
 */
final class BedrockChunkReader {
    /** Blocks in one Bedrock section, matching the Java section size. */
    static final int SECTION_BLOCKS = 4_096;

    private static final int MAX_SECTIONS = 64;
    private static final int MAX_PALETTE_ENTRIES = 4_096;
    private static final int MAX_STORAGES = 8;

    private final BedrockBlockMapping mapping;
    private final boolean hashedRuntimeIds;
    private final Java776BlockStates blockStates;
    private final int waterStateId;

    BedrockChunkReader(
            BedrockBlockMapping mapping,
            boolean hashedRuntimeIds,
            Java776BlockStates blockStates,
            int waterStateId
    ) {
        this.mapping = mapping;
        this.hashedRuntimeIds = hashedRuntimeIds;
        this.blockStates = blockStates;
        this.waterStateId = waterStateId;
    }

    /**
     * One decoded column.
     *
     * @param sections    Java block-state ids per section in Java index order, bottom section first;
     *                    a null element is a section the payload did not carry
     * @param lowestIndex the section index the first entry corresponds to, relative to the payload
     * @param unmapped    how many palette entries had no Java counterpart and were rendered as air
     */
    record Column(int[][] sections, int lowestIndex, int unmapped) {
    }

    /**
     * Decodes up to {@code sectionCount} sections from a chunk payload.
     *
     * @param data         the packet payload; its reader index is advanced but never rewound
     * @param sectionCount the number of sections the packet declares
     * @param airStateId   the Java state used for Bedrock blocks with no Java counterpart
     */
    Column read(ByteBuf data, int sectionCount, int airStateId) throws JavaProtocolException {
        if (sectionCount < 0 || sectionCount > MAX_SECTIONS) {
            throw new JavaProtocolException("Bedrock chunk declares " + sectionCount + " sections");
        }
        int[][] sections = new int[sectionCount][];
        int[] unmapped = new int[1];
        int lowest = 0;
        for (int index = 0; index < sectionCount; index++) {
            if (!data.isReadable()) {
                break; // A short payload leaves the remaining sections empty rather than failing.
            }
            int version = data.readUnsignedByte();
            int storages;
            switch (version) {
                case 1 -> storages = 1;
                case 8 -> storages = data.readUnsignedByte();
                case 9 -> {
                    storages = data.readUnsignedByte();
                    int yIndex = data.readByte();
                    if (index == 0) {
                        lowest = yIndex;
                    }
                }
                default -> throw new JavaProtocolException(
                        "Unsupported Bedrock sub-chunk version " + version);
            }
            if (storages < 0 || storages > MAX_STORAGES) {
                throw new JavaProtocolException("Bedrock sub-chunk declares " + storages + " storages");
            }

            int[] javaStates = null;
            for (int storage = 0; storage < storages; storage++) {
                int[] decoded = readStorage(data, airStateId, unmapped);
                if (storage == 0) {
                    // The block layer.
                    javaStates = decoded;
                } else if (storage == 1 && javaStates != null) {
                    // The liquid layer. Bedrock has no waterlogged property: a block standing in
                    // water keeps its own state in layer 0 and the water goes here, so without this
                    // every coral, sea pickle, fence and slab placed in water comes out dry - and,
                    // with the block layer alone, the water itself disappears.
                    merge(javaStates, decoded, airStateId);
                }
            }
            sections[index] = javaStates;
        }
        return new Column(sections, lowest, unmapped[0]);
    }

    /**
     * Folds the liquid layer into the block layer.
     *
     * <p>A block that can hold water becomes its waterlogged self. One that cannot - and an empty
     * space - becomes the liquid itself, which is how water in front of a wall or under a stair is
     * there at all. Anything else keeps the block, because a block that cannot be waterlogged and is
     * not air is the thing the player sees.
     */
    private void merge(int[] blocks, int[] liquid, int airStateId) {
        for (int index = 0; index < blocks.length; index++) {
            if (liquid[index] != waterStateId) {
                continue;
            }
            if (blocks[index] == airStateId) {
                blocks[index] = waterStateId;
                continue;
            }
            blocks[index] = blockStates.waterlogged(blocks[index]);
        }
    }

    /** Reads one paletted storage and returns its 4,096 Java state ids in Java index order. */
    private int[] readStorage(ByteBuf data, int airStateId, int[] unmapped)
            throws JavaProtocolException {
        int header = data.readUnsignedByte();
        int bitsPerBlock = header >>> 1;
        boolean runtime = (header & 1) != 0;
        if (!runtime) {
            throw new JavaProtocolException("Bedrock chunk carries a persistent palette, not runtime ids");
        }
        if (bitsPerBlock == 0 || bitsPerBlock > 32) {
            throw new JavaProtocolException("Bedrock storage uses " + bitsPerBlock + " bits per block");
        }

        int blocksPerWord = 32 / bitsPerBlock;
        int wordCount = (SECTION_BLOCKS + blocksPerWord - 1) / blocksPerWord;
        if (data.readableBytes() < wordCount * 4) {
            throw new JavaProtocolException("Bedrock storage is truncated");
        }
        int[] words = new int[wordCount];
        for (int index = 0; index < wordCount; index++) {
            words[index] = data.readIntLE();
        }

        int paletteSize = readVarInt(data);
        if (paletteSize < 1 || paletteSize > MAX_PALETTE_ENTRIES) {
            throw new JavaProtocolException("Bedrock storage palette holds " + paletteSize + " entries");
        }
        int[] palette = new int[paletteSize];
        for (int index = 0; index < paletteSize; index++) {
            int runtimeId = readVarInt(data);
            int javaState = mapping.javaState(runtimeId, hashedRuntimeIds);
            if (javaState == BedrockBlockMapping.UNMAPPED) {
                unmapped[0]++;
                javaState = airStateId;
            }
            palette[index] = javaState;
        }

        int[] javaStates = new int[SECTION_BLOCKS];
        Arrays.fill(javaStates, airStateId);
        int mask = bitsPerBlock == 32 ? -1 : (1 << bitsPerBlock) - 1;
        for (int bedrockIndex = 0; bedrockIndex < SECTION_BLOCKS; bedrockIndex++) {
            int word = words[bedrockIndex / blocksPerWord];
            int shift = (bedrockIndex % blocksPerWord) * bitsPerBlock;
            int paletteIndex = (word >>> shift) & mask;
            if (paletteIndex >= paletteSize) {
                throw new JavaProtocolException("Bedrock storage indexes outside its palette");
            }
            // Bedrock is x-major with Y fastest; Java is y-major with X fastest.
            int x = (bedrockIndex >> 8) & 0xf;
            int z = (bedrockIndex >> 4) & 0xf;
            int y = bedrockIndex & 0xf;
            javaStates[(y << 8) | (z << 4) | x] = palette[paletteIndex];
        }
        return javaStates;
    }

    /** Bedrock's unsigned LEB128 VarInt, as used for palette sizes and runtime ids. */
    private static int readVarInt(ByteBuf data) throws JavaProtocolException {
        int result = 0;
        for (int shift = 0; shift < 35; shift += 7) {
            if (!data.isReadable()) {
                throw new JavaProtocolException("Bedrock VarInt is truncated");
            }
            int next = data.readUnsignedByte();
            result |= (next & 0x7f) << shift;
            if ((next & 0x80) == 0) {
                // Palette values are written zig-zag encoded.
                return (result >>> 1) ^ -(result & 1);
            }
        }
        throw new JavaProtocolException("Bedrock VarInt is longer than five bytes");
    }
}
