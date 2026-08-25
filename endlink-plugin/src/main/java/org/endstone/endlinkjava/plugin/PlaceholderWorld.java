/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776Chunk;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Column;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Dense;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Section;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Uniform;
import org.endstone.endlinkjava.protocol.latest.Java776Facts;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.util.ArrayList;
import java.util.List;

/**
 * A flat stand-in world.
 *
 * <p>This is <strong>not</strong> the Bedrock backend's terrain. Endlink delivers chunks as Bedrock
 * runtime block ids, and protocol 2168 hashes those ids rather than shipping a semantic block-state
 * palette, so nothing in this repository can yet say what a given backend block <em>is</em>. Until
 * that palette is solved, a Java player gets solid ground to stand on, correct lighting, and a
 * working movement/chat path, on terrain that is honestly synthetic.
 *
 * <p>Every block id comes from {@link Java776Facts}, so this class invents no protocol value.
 */
final class PlaceholderWorld {
    /** Vanilla overworld geometry ({@code CHUNK-012}). */
    static final int MINIMUM_Y = -64;
    static final int SECTION_COUNT = 24;
    static final int SEA_LEVEL = 63;

    /** Top solid block; the player stands on it. */
    static final int SURFACE_Y = 63;

    private final int airStateId;
    private final int bedrockStateId;
    private final int stoneStateId;
    private final int dirtStateId;
    private final int grassStateId;
    private final int biomeId;

    PlaceholderWorld(Java776Facts facts, int biomeId) throws JavaProtocolException {
        this.airStateId = facts.requireBlockStateId("minecraft:air");
        this.bedrockStateId = facts.requireBlockStateId("minecraft:bedrock");
        this.stoneStateId = facts.requireBlockStateId("minecraft:stone");
        this.dirtStateId = facts.requireBlockStateId("minecraft:dirt");
        this.grassStateId = facts.requireBlockStateId("minecraft:grass_block");
        this.biomeId = biomeId;
    }

    int airStateId() {
        return airStateId;
    }

    /** The Y a player should be placed at so they stand on the surface. */
    static double spawnY() {
        return SURFACE_Y + 1;
    }

    Column column(int chunkX, int chunkZ) {
        List<Section> sections = new ArrayList<>(SECTION_COUNT);
        for (int sectionIndex = 0; sectionIndex < SECTION_COUNT; sectionIndex++) {
            int bottomY = MINIMUM_Y + sectionIndex * 16;
            int topY = bottomY + 15;
            if (topY < MINIMUM_Y) {
                sections.add(new Uniform(airStateId, biomeId));
            } else if (bottomY > SURFACE_Y) {
                sections.add(new Uniform(airStateId, biomeId));
            } else if (bottomY > MINIMUM_Y && topY < SURFACE_Y - 2) {
                sections.add(new Uniform(stoneStateId, biomeId));
            } else {
                sections.add(dense(bottomY));
            }
        }
        return new Column(chunkX, chunkZ, MINIMUM_Y, sections);
    }

    private Dense dense(int bottomY) {
        int[] states = new int[Java776Chunk.SECTION_BLOCKS];
        for (int localY = 0; localY < 16; localY++) {
            int worldY = bottomY + localY;
            int state = stateAt(worldY);
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    // Block index is (y << 8) | (z << 4) | x (CHUNK-010).
                    states[(localY << 8) | (z << 4) | x] = state;
                }
            }
        }
        return new Dense(states, biomeId);
    }

    private int stateAt(int worldY) {
        if (worldY < MINIMUM_Y || worldY > SURFACE_Y) {
            return airStateId;
        }
        if (worldY == MINIMUM_Y) {
            return bedrockStateId;
        }
        if (worldY == SURFACE_Y) {
            return grassStateId;
        }
        if (worldY >= SURFACE_Y - 2) {
            return dirtStateId;
        }
        return stoneStateId;
    }
}
