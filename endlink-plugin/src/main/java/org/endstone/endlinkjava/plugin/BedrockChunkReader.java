/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufInputStream;
import org.cloudburstmc.nbt.NBTInputStream;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtUtils;
import org.endstone.endlinkjava.protocol.latest.Java776BlockStates;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Decodes the block storage of one Bedrock chunk column into Java block-state ids.
 *
 * <p>A sub-chunk reply carries its block entities straight after the section, and those are read
 * too: a chest or a sign whose block entity is left behind is a block the Java client draws as
 * nothing at all. The legacy whole-column payload puts biomes and border blocks in between, which
 * this does not decode, so block entities are read only where the section is the last thing before
 * them.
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
    /** More block entities than a section can physically hold means the payload is not what it says. */
    private static final int MAX_BLOCK_ENTITIES = SECTION_BLOCKS;
    /** How many distinct missing block ids one column will name. Enough to see a pattern. */
    private static final int MAX_REPORTED_UNMAPPED = 16;

    /**
     * The second chance a runtime id gets when the generated mapping has never heard of it.
     *
     * <p>Every block a server defines for itself lands here, because none of them is in a mapping
     * generated from the vanilla palette. What answers is {@link BedrockCustomBlocks}, out of the
     * declarations the backend itself sent at Start Game.
     */
    @FunctionalInterface
    interface UnmappedBlocks {
        /** A Java state for this backend id, or {@link BedrockBlockMapping#UNMAPPED} for none. */
        int javaState(int runtimeId);
    }

    /** Answers nothing, which is what a backend that declared no blocks of its own leaves. */
    static final UnmappedBlocks NO_CUSTOM_BLOCKS = runtimeId -> BedrockBlockMapping.UNMAPPED;

    private final BedrockBlockMapping mapping;
    private final boolean hashedRuntimeIds;
    private final Java776BlockStates blockStates;
    private final UnmappedBlocks customBlocks;

    BedrockChunkReader(
            BedrockBlockMapping mapping,
            boolean hashedRuntimeIds,
            Java776BlockStates blockStates
    ) {
        this(mapping, hashedRuntimeIds, blockStates, NO_CUSTOM_BLOCKS);
    }

    BedrockChunkReader(
            BedrockBlockMapping mapping,
            boolean hashedRuntimeIds,
            Java776BlockStates blockStates,
            UnmappedBlocks customBlocks
    ) {
        this.mapping = mapping;
        this.hashedRuntimeIds = hashedRuntimeIds;
        this.blockStates = blockStates;
        this.customBlocks = customBlocks == null ? NO_CUSTOM_BLOCKS : customBlocks;
    }

    /**
     * One decoded column.
     *
     * @param sections      Java block-state ids per section in Java index order, bottom section
     *                      first; a null element is a section the payload did not carry
     * @param bedrockSections the backend's own runtime id for the same block of the same section,
     *                      in the same index order. Kept because a use names the block it acted on
     *                      in the backend's terms and nothing else on this side can say what that
     *                      is: the Java state is the end of a mapping that does not run backwards,
     *                      and the states this side then works out for itself - a stair's corner, a
     *                      fence's arms - were never in the mapping at all
     * @param lowestIndex   the section index the first entry corresponds to, relative to the payload
     * @param unmapped      how many palette entries had no Java counterpart and were rendered as air
     * @param blockEntities the Bedrock block entity compounds that followed the sections
     */
    record Column(
            int[][] sections,
            int[][] bedrockSections,
            int lowestIndex,
            int unmapped,
            java.util.Set<Integer> unmappedIds,
            List<NbtMap> blockEntities) {
    }

    /**
     * Decodes up to {@code sectionCount} sections from a chunk payload.
     *
     * @param data          the packet payload; its reader index is advanced but never rewound
     * @param sectionCount  the number of sections the packet declares
     * @param airStateId    the Java state used for Bedrock blocks with no Java counterpart
     * @param blockEntities whether what follows the sections is block entity NBT and nothing else
     */
    Column read(ByteBuf data, int sectionCount, int airStateId, boolean blockEntities)
            throws JavaProtocolException {
        if (sectionCount < 0 || sectionCount > MAX_SECTIONS) {
            throw new JavaProtocolException("Bedrock chunk declares " + sectionCount + " sections");
        }
        int[][] sections = new int[sectionCount][];
        int[][] bedrockSections = new int[sectionCount][];
        int[] unmapped = new int[1];
        // The ids themselves, not only how many. A block that renders as air is invisible by
        // definition, so the runtime id is the only thing that says *which* block is missing - and
        // the palette it came from names it. Bounded because it is filled from the wire.
        java.util.Set<Integer> unmappedIds = new java.util.LinkedHashSet<>();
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
            int[] bedrockIds = null;
            for (int storage = 0; storage < storages; storage++) {
                // Only the block layer's own ids are kept. The liquid layer is what makes a block
                // waterlogged rather than what the block is, and a use names the block.
                int[] runtimeIds = storage == 0 ? new int[SECTION_BLOCKS] : null;
                int[] decoded = readStorage(data, airStateId, unmapped, unmappedIds, runtimeIds);
                if (storage == 0) {
                    // The block layer.
                    javaStates = decoded;
                    bedrockIds = runtimeIds;
                } else if (storage == 1 && javaStates != null) {
                    // The liquid layer. Bedrock has no waterlogged property: a block standing in
                    // water keeps its own state in layer 0 and the water goes here, so without this
                    // every coral, sea pickle, fence and slab placed in water comes out dry - and,
                    // with the block layer alone, the water itself disappears.
                    merge(javaStates, decoded, airStateId);
                }
            }
            sections[index] = javaStates;
            bedrockSections[index] = bedrockIds;
        }
        return new Column(sections, bedrockSections, lowest, unmapped[0],
                java.util.Set.copyOf(unmappedIds),
                blockEntities ? readBlockEntities(data) : List.of());
    }

    /**
     * Reads the NBT compounds that follow the section data.
     *
     * <p>There is no count: the compounds run to the end of the payload. A malformed one stops the
     * reading and keeps what came before it, because a block entity that cannot be read costs one
     * invisible block, while failing the whole payload costs the column.
     *
     * <p>These are in Bedrock's <em>network</em> NBT - little-endian, but with VarInt string lengths
     * and zig-zag VarInt numbers - and not the plain little-endian form the same edition uses on
     * disk. The two differ by a byte at a time rather than obviously, so reading one as the other
     * consumes most of a compound before it fails, and the wreckage looks like a corrupt payload
     * rather than the wrong reader.
     */
    private static List<NbtMap> readBlockEntities(ByteBuf data) {
        if (!data.isReadable()) {
            return List.of();
        }
        List<NbtMap> tags = new ArrayList<>();
        try (NBTInputStream reader = NbtUtils.createNetworkReader(new ByteBufInputStream(data))) {
            while (data.isReadable() && tags.size() < MAX_BLOCK_ENTITIES) {
                if (reader.readTag() instanceof NbtMap tag) {
                    tags.add(tag);
                }
            }
        } catch (IOException | RuntimeException exception) {
            return List.copyOf(tags);
        }
        return List.copyOf(tags);
    }

    /**
     * Folds the liquid layer into the block layer.
     *
     * <p>An empty space becomes the liquid itself, which is how water in front of a wall or under a
     * stair is there at all. A block that can hold water becomes its waterlogged self. Anything else
     * keeps the block, because a block that cannot be waterlogged and is not air is the thing the
     * player sees.
     *
     * <p><b>Every level of it, not only the source.</b> Bedrock's liquid layer carries the flowing
     * levels as well - {@code minecraft:flowing_water} with a depth, which the mapping resolves to
     * {@code minecraft:water[level=1..15]} - and testing this layer against the source state alone
     * kept exactly the sources. A waterfall then arrived as its top block and nothing else: a full
     * cube of water hanging in the air with dry ground under it, which reads as a mapping fault and
     * is not one. What belongs here is the question "is there liquid at all", and air is the only
     * answer that means no.
     *
     * <p>Waterlogging is water's alone - Java has no other kind - so a block standing in lava keeps
     * itself. That costs nothing: nothing waterloggable stands in lava, and {@code waterlogged}
     * returns a block that cannot hold water unchanged anyway.
     *
     * <p>This is the only thing that puts water into a block: the palette is drained as it is read,
     * so a block is wet here or it is dry.
     */
    private void merge(int[] blocks, int[] liquid, int airStateId) {
        for (int index = 0; index < blocks.length; index++) {
            int liquidState = liquid[index];
            if (liquidState == airStateId) {
                continue;
            }
            if (blocks[index] == airStateId) {
                blocks[index] = liquidState;
                continue;
            }
            blocks[index] = blockStates.waterlogged(blocks[index]);
        }
    }

    /**
     * Reads one paletted storage and returns its 4,096 Java state ids in Java index order.
     *
     * @param runtimeIds filled with the backend's own id for each block, in the same order, or null
     *                   when this storage's ids are not wanted
     */
    private int[] readStorage(
            ByteBuf data, int airStateId, int[] unmapped, java.util.Set<Integer> unmappedIds,
            int[] runtimeIds)
            throws JavaProtocolException {
        int header = data.readUnsignedByte();
        int bitsPerBlock = header >>> 1;
        boolean runtime = (header & 1) != 0;
        if (!runtime) {
            throw new JavaProtocolException("Bedrock chunk carries a persistent palette, not runtime ids");
        }
        if (bitsPerBlock > 32) {
            throw new JavaProtocolException("Bedrock storage uses " + bitsPerBlock + " bits per block");
        }

        boolean single = bitsPerBlock == 0;
        int blocksPerWord = single ? SECTION_BLOCKS : 32 / bitsPerBlock;
        int wordCount = single ? 0 : (SECTION_BLOCKS + blocksPerWord - 1) / blocksPerWord;
        if (data.readableBytes() < wordCount * 4) {
            throw new JavaProtocolException("Bedrock storage is truncated");
        }
        int[] words = new int[wordCount];
        for (int index = 0; index < wordCount; index++) {
            words[index] = data.readIntLE();
        }

        int paletteSize = single ? 1 : readVarInt(data);
        if (paletteSize < 1 || paletteSize > MAX_PALETTE_ENTRIES) {
            throw new JavaProtocolException("Bedrock storage palette holds " + paletteSize + " entries");
        }
        int[] palette = new int[paletteSize];
        int[] runtimePalette = new int[paletteSize];
        boolean[] unknown = null;
        for (int index = 0; index < paletteSize; index++) {
            int runtimeId = readVarInt(data);
            runtimePalette[index] = runtimeId;
            int javaState = mapping.javaState(runtimeId, hashedRuntimeIds);
            if (javaState == BedrockBlockMapping.UNMAPPED) {
                // A block the vanilla mapping does not know is very often one the backend defined
                // for itself, and the backend said so at Start Game. Only what neither can name is
                // counted as missing.
                javaState = customBlocks.javaState(runtimeId);
            }
            if (javaState == BedrockBlockMapping.UNMAPPED) {
                if (unknown == null) {
                    unknown = new boolean[paletteSize];
                }
                unknown[index] = true;
                javaState = airStateId;
            }
            // The liquid layer is what says a block stands in water, and it is read below. A state
            // that arrives wet on its own is water no backend sent: some Bedrock states have only a
            // waterlogged Java counterpart to map to, and a plaza decorated with coral then comes
            // out with a block of water inside every piece of it.
            palette[index] = blockStates.dry(javaState);
        }

        int[] javaStates = new int[SECTION_BLOCKS];
        Arrays.fill(javaStates, airStateId);
        int mask = bitsPerBlock == 32 ? -1 : (1 << bitsPerBlock) - 1;
        for (int bedrockIndex = 0; bedrockIndex < SECTION_BLOCKS; bedrockIndex++) {
            int word = single ? 0 : words[bedrockIndex / blocksPerWord];
            int shift = (bedrockIndex % blocksPerWord) * bitsPerBlock;
            int paletteIndex = (word >>> shift) & mask;
            if (paletteIndex >= paletteSize) {
                throw new JavaProtocolException("Bedrock storage indexes outside its palette");
            }
            if (unknown != null && unknown[paletteIndex]) {
                unknown[paletteIndex] = false;
                unmapped[0]++;
                if (unmappedIds.size() < MAX_REPORTED_UNMAPPED) {
                    unmappedIds.add(runtimePalette[paletteIndex]);
                }
            }
            // Bedrock is x-major with Y fastest; Java is y-major with X fastest.
            int x = (bedrockIndex >> 8) & 0xf;
            int z = (bedrockIndex >> 4) & 0xf;
            int y = bedrockIndex & 0xf;
            javaStates[(y << 8) | (z << 4) | x] = palette[paletteIndex];
            if (runtimeIds != null) {
                runtimeIds[(y << 8) | (z << 4) | x] = runtimePalette[paletteIndex];
            }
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
