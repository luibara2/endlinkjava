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
    private static final double SIDEWAYS = 0.1505;
    private static final double HOLD_BELOW = -0.35;
    private static final double HOLD_UNTIL = 0.2;

    private boolean climbing;
    private boolean holding;
    private double expected;
    private double ahead;
    private double velocity;

    Step next(double deltaX, double deltaY, double deltaZ, boolean onGround, boolean pushing, boolean jumping) {
        boolean slow = !onGround && Math.abs(deltaX) <= SIDEWAYS && Math.abs(deltaZ) <= SIDEWAYS;
        boolean up = slow && Math.abs(deltaY - JAVA_CLIMB) <= SAME_SPEED;
        boolean down = slow && Math.abs(deltaY - JAVA_DESCENT) <= SAME_SPEED;
        boolean coasting = slow && climbing && Math.abs(deltaY - expected) <= SAME_SPEED;
        if (!up && !down && !coasting) {
            reset();
            return Step.AS_HELD;
        }
        expected = Math.max(JAVA_DESCENT, (deltaY - GRAVITY) * DRAG);
        if ((up || climbing) && (pushing || jumping)) {
            return climb(deltaY, pushing);
        }
        return descend(deltaY);
    }

    void reset() {
        climbing = false;
        holding = false;
    }

    private Step climb(double deltaY, boolean pushing) {
        boolean first = !climbing;
        if (first) {
            climbing = true;
            ahead = BEDROCK_CLIMB;
            velocity = BEDROCK_CLIMB;
        }
        holding = false;
        double rise = pushing ? velocity : BEDROCK_CLIMB;
        double risen = pushing ? BEDROCK_CLIMB : after(BEDROCK_CLIMB);
        double held = ahead + rise - deltaY + risen - JAVA_CLIMB;
        double idle = after(velocity);
        double idled = ahead + velocity - deltaY + idle - JAVA_CLIMB;
        boolean climb = first || Math.abs(held) < Math.abs(idled);
        ahead += (climb ? rise : velocity) - deltaY;
        velocity = climb ? risen : idle;
        return climb ? Step.CLIMB : Step.LET_GO;
    }

    private Step descend(double deltaY) {
        if (!climbing) {
            climbing = true;
            ahead = 0;
            velocity = BEDROCK_DESCENT;
        }
        holding = velocity < 0 && (holding ? ahead < HOLD_UNTIL : ahead < HOLD_BELOW);
        double moved = holding ? 0 : velocity;
        ahead += moved - deltaY;
        velocity = after(moved);
        return holding ? Step.HOLD_ON : Step.AS_HELD;
    }

    private static double after(double velocity) {
        return Math.max(BEDROCK_DESCENT, (velocity - GRAVITY) * DRAG);
    }
}
