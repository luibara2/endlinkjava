/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

final class LadderPace {
    enum Step { AS_HELD, CLIMB, LET_GO, HOLD_ON }

    static final double JAVA_CLIMB = 0.1176;
    static final double JAVA_DESCENT = -0.15;
    static final double BEDROCK_CLIMB = 0.2;
    static final double BEDROCK_DESCENT = -0.2;
    private static final double GRAVITY = 0.08;
    private static final double DRAG = 0.98;
    private static final double SAME_SPEED = 0.0005;
    private static final double STILL = 0.003;
    private static final double HOLD_BELOW = -0.35;
    private static final double HOLD_UNTIL = 0.2;

    private int climbed;
    private int descended;
    private boolean holding;
    private double ahead;
    private double velocity;

    Step next(double deltaX, double deltaY, double deltaZ, boolean onGround, boolean pushing) {
        boolean still = !onGround && Math.abs(deltaX) <= STILL && Math.abs(deltaZ) <= STILL;
        climbed = still && Math.abs(deltaY - JAVA_CLIMB) <= SAME_SPEED ? climbed + 1 : 0;
        descended = still && Math.abs(deltaY - JAVA_DESCENT) <= SAME_SPEED ? descended + 1 : 0;
        if (climbed > 0) {
            return climb(pushing);
        }
        return descended > 0 ? descend() : Step.AS_HELD;
    }

    private Step climb(boolean pushing) {
        if (climbed == 1) {
            ahead = BEDROCK_CLIMB;
            velocity = BEDROCK_CLIMB;
        }
        double rise = pushing ? velocity : BEDROCK_CLIMB;
        double risen = pushing ? BEDROCK_CLIMB : after(BEDROCK_CLIMB);
        double held = ahead + rise - JAVA_CLIMB + risen - JAVA_CLIMB;
        double idle = after(velocity);
        double idled = ahead + velocity - JAVA_CLIMB + idle - JAVA_CLIMB;
        boolean climb = climbed == 1 || Math.abs(held) < Math.abs(idled);
        ahead += (climb ? rise : velocity) - JAVA_CLIMB;
        velocity = climb ? risen : idle;
        return climb ? Step.CLIMB : Step.LET_GO;
    }

    private Step descend() {
        if (descended == 1) {
            ahead = 0;
            velocity = BEDROCK_DESCENT;
            holding = false;
        }
        holding = holding ? ahead < HOLD_UNTIL : ahead < HOLD_BELOW;
        double moved = holding ? 0 : velocity;
        ahead += moved - JAVA_DESCENT;
        velocity = after(moved);
        return holding ? Step.HOLD_ON : Step.AS_HELD;
    }

    private static double after(double velocity) {
        return Math.max(BEDROCK_DESCENT, (velocity - GRAVITY) * DRAG);
    }
}
