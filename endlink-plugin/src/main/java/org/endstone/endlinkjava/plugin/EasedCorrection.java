package org.endstone.endlinkjava.plugin;

final class EasedCorrection {
    record Step(double x, double y, double z) {
        Step level() {
            return new Step(x, 0, z);
        }
    }

    static final int STEPS = 3;
    static final double WORTHWHILE = 0.1;
    static final double AIR_DRAG = 0.91;
    private static final double LEAST_PUSH = 0.03;
    private static final double MOST_PUSH = 0.35;

    record Push(double x, double y, double z) {
        static final Push NONE = new Push(0, 0);

        Push(double x, double z) {
            this(x, 0, z);
        }
    }

    private static final int AGREES_WITHIN = 14;
    static final double GROUND_SHARE = 0.454;
    static final double AIR_SHARE = 0.14;
    static final double WATER_SHARE = 0.2;
    static final int GROUND_REST = 4;
    static final int AIR_REST = 7;
    static final int WATER_REST = 10;
    static final double KNOCK = 1.0;
    static final double CLIMBED = 0.9;
    private static final double FLYING = 0.5;
    private static final double STOPPED_SHARE = 0.25;
    private static final double LEFT_BEHIND = 1.0;
    private static final double DEEP = 0.3;
    private static final double MOST_GLIDE = 0.3;

    private double glideX;
    private double glideY;
    private double glideZ;
    private boolean gliding;
    private int rest;
    private long restingUntil = Long.MIN_VALUE;
    private long lastLevelAt = -AGREES_WITHIN - 1;

    private double lastDepth;
    private long lastDepthAt = -AGREES_WITHIN - 1;
    private double lastAsideX;
    private double lastAsideZ;
    private long lastAsideAt = -AGREES_WITHIN - 1;
    private Step step;
    private Push push = Push.NONE;
    private int unsent;
    private int unconfirmed;
    private final java.util.Map<Integer, Step> taken = new java.util.HashMap<>();

    static boolean bearable(double x, double y, double z, double tolerance) {
        return Math.hypot(x, z) <= tolerance && Math.abs(y) <= tolerance + 0.5;
    }

    static Push lostInTheAir(double backendX, double backendZ, double clientX, double clientZ, long ticksSince) {
        double x = onward(backendX - clientX * AIR_DRAG, backendX);
        double z = onward(backendZ - clientZ * AIR_DRAG, backendZ);
        double size = Math.hypot(x, z);
        if (size < LEAST_PUSH || size > MOST_PUSH) {
            return Push.NONE;
        }
        double kept = Math.pow(AIR_DRAG, Math.max(0, ticksSince));
        return new Push(x * kept, z * kept);
    }

    private static double onward(double change, double backend) {
        return change * backend > 0 ? change : 0;
    }

    static boolean stopped(double off, double backend, double client) {
        return Math.abs(client) > FLYING && Math.abs(backend) < Math.abs(client) * STOPPED_SHARE
                && off * client < 0 && Math.abs(off) > LEFT_BEHIND;
    }

    Step agreed(double x, double z, long atTick, boolean inStep) {
        boolean recent = atTick - lastAsideAt <= AGREES_WITHIN;
        Step kept = inStep ? new Step(x, 0, z)
                : new Step(recent ? shared(x, lastAsideX) : 0, 0, recent ? shared(z, lastAsideZ) : 0);
        lastAsideX = x;
        lastAsideZ = z;
        lastAsideAt = atTick;
        return kept;
    }

    private static double shared(double now, double before) {
        return now * before <= 0 ? 0 : Math.abs(now) < Math.abs(before) ? now : before;
    }

    void pushing(Push given) {
        push = given;
    }

    boolean levelAgain(double rise, long atTick) {
        if (Math.abs(rise) < WORTHWHILE) {
            return false;
        }
        boolean again = atTick - lastLevelAt <= AGREES_WITHIN;
        lastLevelAt = atTick;
        return again;
    }

    static boolean launches(double x, double y, double z) {
        return Math.hypot(x, z) > KNOCK || y > KNOCK / 2;
    }

    double agreedDepth(double rise, long atTick) {
        double kept = atTick - lastDepthAt <= AGREES_WITHIN ? shared(rise, lastDepth) : 0;
        lastDepth = rise;
        lastDepthAt = atTick;
        return Math.abs(kept) < DEEP ? 0 : kept;
    }

    boolean glide(double x, double z) {
        return glide(x, 0, z);
    }

    boolean glide(double x, double y, double z) {
        if (Math.hypot(x, z) < WORTHWHILE && Math.abs(y) < WORTHWHILE) {
            return false;
        }
        cancel();
        step = new Step(0, 0, 0);
        unsent = 1;
        gliding = true;
        glideX = x;
        glideY = y;
        glideZ = z;
        return true;
    }

    boolean resting(long atTick) {
        return atTick < restingUntil;
    }

    Push takePush(boolean sliding, boolean airborne) {
        Push given = airborne ? takePush() : Push.NONE;
        if (!gliding) {
            return given;
        }
        rest = sliding ? GROUND_REST : AIR_REST;
        double share = sliding ? GROUND_SHARE : AIR_SHARE;
        double size = Math.hypot(glideX, glideZ) * share;
        double scale = size > MOST_GLIDE ? share * MOST_GLIDE / size : share;
        return new Push(glideX * scale + given.x(), glideZ * scale + given.z());
    }

    Push takeSwimmingPush() {
        takePush();
        if (!gliding) {
            return Push.NONE;
        }
        rest = WATER_REST;
        double size = Math.sqrt(glideX * glideX + glideY * glideY + glideZ * glideZ) * WATER_SHARE;
        double scale = size > MOST_GLIDE ? WATER_SHARE * MOST_GLIDE / size : WATER_SHARE;
        return new Push(glideX * scale, glideY * scale, glideZ * scale);
    }

    Push takePush() {
        Push given = push;
        push = Push.NONE;
        return given;
    }

    boolean active() {
        return step != null;
    }

    boolean begin(double x, double y, double z) {
        if (x * x + y * y + z * z < WORTHWHILE * WORTHWHILE) {
            return false;
        }
        gliding = false;
        step = new Step(x / STEPS, y / STEPS, z / STEPS);
        unsent = STEPS;
        unconfirmed = 0;
        push = Push.NONE;
        taken.clear();
        return true;
    }

    Step next() {
        return unsent > 0 ? step : null;
    }

    void sent(int teleportId, Step as) {
        taken.put(teleportId, as);
        unsent--;
        unconfirmed++;
    }

    Step confirmed(int teleportId, long atTick) {
        boolean glided = gliding;
        Step landed = confirmed(teleportId);
        if (landed != null && glided && !active()) {
            restingUntil = atTick + rest;
        }
        return landed;
    }

    Step confirmed(int teleportId) {
        Step landed = taken.remove(teleportId);
        if (landed == null) {
            return null;
        }
        unconfirmed--;
        if (unsent <= 0 && unconfirmed <= 0) {
            cancel();
        }
        return landed;
    }

    void cancel() {
        step = null;
        gliding = false;
        push = Push.NONE;
        unsent = 0;
        unconfirmed = 0;
        taken.clear();
    }
}
