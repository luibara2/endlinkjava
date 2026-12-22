/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

final class JavaGlide {
    static final long SETTLE_NANOS = 1_000_000_000L;

    private boolean active;
    private boolean confirmed;
    private long since;

    synchronized boolean active() {
        return active;
    }

    synchronized boolean start(boolean mayGlide, long now) {
        active = mayGlide;
        confirmed = false;
        since = now;
        return mayGlide;
    }

    synchronized boolean tick(boolean mayGlide) {
        if (!active || mayGlide) {
            return false;
        }
        active = false;
        return true;
    }

    synchronized boolean backendSays(boolean gliding, long now) {
        if (!active) {
            return false;
        }
        if (gliding) {
            confirmed = true;
            return false;
        }
        if (!confirmed && now - since < SETTLE_NANOS) {
            return false;
        }
        active = false;
        return true;
    }
}
