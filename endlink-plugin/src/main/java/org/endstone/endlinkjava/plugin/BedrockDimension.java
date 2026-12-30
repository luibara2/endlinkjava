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

    /** Resolves a Bedrock dimension id. Dimensions an add-on registers have the overworld's height, so they are shown as one. */
    static BedrockDimension of(int dimensionId) {
        return switch (dimensionId) {
            case 1 -> NETHER;
            case 2 -> END;
            default -> OVERWORLD;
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
