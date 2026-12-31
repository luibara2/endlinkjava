/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

final class BoatSteering {
    static final double KEPT = 0.81;
    static final double WITH_WAY = 0.96;
    static final double ON_THE_SPOT = 1.05;
    private static final int HISTORY = 64;
    private static final double NEAR = 2.6;

    private final long[] ticks = new long[HISTORY];
    private final double[] yaws = new double[HISTORY];
    private final double[] spins = new double[HISTORY];
    private boolean known;
    private double yaw;
    private double spin;

    void forget() {
        known = false;
        spin = 0;
        java.util.Arrays.fill(ticks, 0);
    }

    int steer(long tick, double wanted, boolean underWay) {
        if (!known) {
            known = true;
            yaw = wanted;
            spin = 0;
        }
        double coming = spin * KEPT / (1 - KEPT);
        double off = Math.IEEEremainder(wanted - yaw - coming, 360);
        int side = Math.abs(off) <= NEAR ? 0 : off > 0 ? 1 : -1;
        spin = spin * KEPT + side * (underWay ? WITH_WAY : ON_THE_SPOT);
        yaw += spin;
        int slot = (int) Math.floorMod(tick, (long) HISTORY);
        ticks[slot] = tick;
        yaws[slot] = yaw;
        spins[slot] = spin;
        return side;
    }

    void corrected(long tick, double yawThen, Double spinThen) {
        int slot = (int) Math.floorMod(tick, (long) HISTORY);
        if (!known || ticks[slot] != tick) {
            return;
        }
        double turned = Math.IEEEremainder(yawThen - yaws[slot], 360);
        double spun = spinThen == null ? 0 : spinThen - spins[slot];
        for (int i = 0; i < HISTORY; i++) {
            if (ticks[i] >= tick) {
                double left = Math.pow(KEPT, ticks[i] - tick);
                yaws[i] += turned + spun * KEPT * (1 - left) / (1 - KEPT);
                spins[i] += spun * left;
            }
        }
        long newest = 0;
        for (long each : ticks) {
            newest = Math.max(newest, each);
        }
        int last = (int) Math.floorMod(newest, (long) HISTORY);
        yaw = yaws[last];
        spin = spins[last];
    }

    double yaw() {
        return yaw;
    }
}
