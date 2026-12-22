/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

final class BedrockFeet {
    static final double EYE_HEIGHT = 1.62;
    private static final double SURFACES_PER_BLOCK = 16;
    private static final double ROUNDING = 1.0E-4;

    private BedrockFeet() {
    }

    static double fromEyes(double eyes) {
        double feet = eyes - EYE_HEIGHT;
        double surface = Math.rint(feet * SURFACES_PER_BLOCK) / SURFACES_PER_BLOCK;
        return Math.abs(feet - surface) < ROUNDING ? surface : feet;
    }
}
