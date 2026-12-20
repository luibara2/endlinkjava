/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

/**
 * The geometry of one Bedrock dimension and the Java dimension type it is presented as.
 *
 * <p>Height matters to the chunk encoder: the section count is implied rather than transmitted
 * ({@code CHUNK-003}), so a column built for the wrong dimension decodes into the wrong vertical
 * range. The overworld shares Java's {@code -64..319} range, but the nether and end do not.
 */
enum BedrockDimension {
    OVERWORLD("minecraft:overworld", -64, 24, 63),
    NETHER("minecraft:the_nether", 0, 8, 32),
    END("minecraft:the_end", 0, 16, 63);

    private final String javaDimensionType;
    private final int minimumY;
    private final int sections;
    private final int seaLevel;

    BedrockDimension(String javaDimensionType, int minimumY, int sections, int seaLevel) {
        this.javaDimensionType = javaDimensionType;
        this.minimumY = minimumY;
        this.sections = sections;
        this.seaLevel = seaLevel;
    }

    /** Resolves a Bedrock dimension id, defaulting to the overworld for anything unrecognised. */
    static BedrockDimension of(int dimensionId) {
        return switch (dimensionId) {
            case 1 -> NETHER;
            case 2 -> END;
            default -> OVERWORLD;
        };
    }

    /**
     * The id this dimension travels under on the Bedrock wire.
     *
     * <p>Needed because a sub-chunk request has to name the dimension it is about, and the request
     * goes back out to the backend rather than staying on the Java side.
     */
    int bedrockId() {
        return switch (this) {
            case NETHER -> 1;
            case END -> 2;
            default -> 0;
        };
    }

    String javaDimensionType() {
        return javaDimensionType;
    }

    int minimumY() {
        return minimumY;
    }

    int sections() {
        return sections;
    }

    int javaSections() {
        return this == NETHER ? END.sections : sections;
    }

    int seaLevel() {
        return seaLevel;
    }
}
