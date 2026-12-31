package org.endstone.endlinkjava.plugin;

final class EasedCorrection {
    record Step(double x, double y, double z) {
        Step level() {
            return new Step(x, 0, z);
        }
    }

    static final int STEPS = 3;

    private Step step;
    private int unsent;
    private int unconfirmed;
    private final java.util.Map<Integer, Step> taken = new java.util.HashMap<>();

    boolean active() {
        return step != null;
    }

    void begin(double x, double y, double z) {
        step = new Step(x / STEPS, y / STEPS, z / STEPS);
        unsent = STEPS;
        unconfirmed = 0;
        taken.clear();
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
        unsent = 0;
        unconfirmed = 0;
        taken.clear();
    }
}
