package org.endstone.endlinkjava.plugin;

final class LaunchMatch {
    private static final double AIR_DRAG = 0.91;
    private static final double GROUND_DRAG = 0.546;
    private static final double BETWEEN_THE_DRAGS = 0.73;
    private static final double GRAVITY = 0.08;
    private static final double RISE_DRAG = 0.98;
    private static final double SAME_TICK = 0.02;
    private static final int LATEST = 14;

    private double x;
    private double y;
    private double z;
    private int teleportId;
    private long thrownAt;
    private boolean waiting;
    private boolean backendStood;
    private boolean clientFlew;

    void thrown(double x, double y, double z, int teleportId, long atTick) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.teleportId = teleportId;
        thrownAt = atTick;
        waiting = Math.hypot(x, z) > EasedCorrection.KNOCK && y > 0;
        backendStood = false;
        clientFlew = false;
    }

    void forget() {
        waiting = false;
    }

    EasedCorrection.Push backendSays(double dx, double dy, double dz, long now) {
        if (!waiting || Math.abs(dy - (y - GRAVITY) * RISE_DRAG) > SAME_TICK) {
            return EasedCorrection.Push.NONE;
        }
        backendStood = Math.hypot(dx, dz) < Math.hypot(x, z) * BETWEEN_THE_DRAGS;
        waiting = backendStood;
        return settled(now);
    }

    EasedCorrection.Push confirmed(int confirmedId, boolean onGround, long now) {
        if (!waiting || confirmedId != teleportId) {
            return EasedCorrection.Push.NONE;
        }
        clientFlew = !onGround;
        waiting = clientFlew;
        return settled(now);
    }

    private EasedCorrection.Push settled(long now) {
        if (!waiting || !backendStood || !clientFlew) {
            return EasedCorrection.Push.NONE;
        }
        waiting = false;
        int flown = (int) Math.max(1, now - thrownAt);
        int flight = flightTicks(y);
        if (flown > LATEST || flown >= flight) {
            return EasedCorrection.Push.NONE;
        }
        double speed = Math.pow(AIR_DRAG, flown);
        double wanted = (1 + GROUND_DRAG * glided(flight - 1) - glided(flown)) / glided(flight - flown);
        double change = Math.max(0, wanted) - speed;
        return new EasedCorrection.Push(x * change, z * change);
    }

    private static double glided(int ticks) {
        return (1 - Math.pow(AIR_DRAG, ticks)) / (1 - AIR_DRAG);
    }

    private static int flightTicks(double rise) {
        double height = 0;
        int ticks = 0;
        do {
            height += rise;
            rise = (rise - GRAVITY) * RISE_DRAG;
            ticks++;
        } while (height > 0);
        return ticks;
    }
}
