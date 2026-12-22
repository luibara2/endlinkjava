package org.endstone.endlinkjava.plugin;

final class MovementTests {
    private MovementTests() {
    }

    static void feetOnTheFloor() {
        for (int sixteenth = -64 * 16; sixteenth <= 320 * 16; sixteenth++) {
            double floor = sixteenth / 16.0;
            float eyes = (float) floor + (float) BedrockFeet.EYE_HEIGHT;
            check(BedrockFeet.fromEyes(eyes) == floor, "a floor at " + floor + " gave " + BedrockFeet.fromEyes(eyes));
        }
        check(Math.abs(BedrockFeet.fromEyes(71.67) - 70.05) < 1.0E-9, "a player in the air stays where they are");
    }

    private static void check(boolean holds, String what) {
        if (!holds) {
            throw new AssertionError(what);
        }
    }
}
