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

    record Push(double x, double z) {
        static final Push NONE = new Push(0, 0);
    }

    private Step step;
    private Push push = Push.NONE;
    private int unsent;
    private int unconfirmed;
    private final java.util.Map<Integer, Step> taken = new java.util.HashMap<>();

    static boolean bearable(double x, double y, double z, double tolerance) {
        return Math.hypot(x, z) <= tolerance && Math.abs(y) <= tolerance + 0.5;
    }

    static Push lostInTheAir(double backendX, double backendZ, double clientX, double clientZ, long ticksSince) {
        double x = backendX - clientX * AIR_DRAG;
        double z = backendZ - clientZ * AIR_DRAG;
        double size = Math.hypot(x, z);
        if (size < LEAST_PUSH || size > MOST_PUSH) {
            return Push.NONE;
        }
        double kept = Math.pow(AIR_DRAG, Math.max(0, ticksSince));
        return new Push(x * kept, z * kept);
    }

    void pushing(Push given) {
        push = given;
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
        push = Push.NONE;
        unsent = 0;
        unconfirmed = 0;
        taken.clear();
    }
}
