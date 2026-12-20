/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

final class JavaChunkView {
    static final int MINIMUM = 2;
    static final int MAXIMUM = 16;
    static final int DEFAULT_CAP = 8;
    static final int UNCLAMPED_FIRST_REQUEST = 8;
    private static final int CLIENT_MARGIN = 3;

    private final int cap;
    private int requested;
    private int granted;
    private boolean askedAgain;

    JavaChunkView(int cap, int requested) {
        this.cap = clamp(cap);
        this.requested = requested;
    }

    synchronized int wanted() {
        return Math.min(clamp(requested), cap);
    }

    synchronized int radius() {
        return granted > 0 ? Math.min(wanted(), clamp(granted)) : wanted();
    }

    synchronized boolean request(int distance) {
        int before = wanted();
        requested = distance;
        if (wanted() == before) {
            return false;
        }
        granted = 0;
        askedAgain = false;
        return true;
    }

    synchronized boolean grant(int chunks) {
        int before = radius();
        granted = chunks;
        return radius() != before;
    }

    synchronized boolean shouldAskAgain() {
        if (askedAgain || wanted() <= UNCLAMPED_FIRST_REQUEST) {
            return false;
        }
        askedAgain = true;
        return true;
    }

    int clientReach() {
        return radius() + CLIENT_MARGIN;
    }

    static int publisherReach(int radiusBlocks) {
        return (radiusBlocks + 15) / 16 + 1;
    }

    static List<Long> beyond(Collection<Long> columns, int centreX, int centreZ, int reach) {
        List<Long> distant = new ArrayList<>();
        for (long key : columns) {
            if (Math.max(Math.abs((int) (key >> 32) - centreX), Math.abs((int) key - centreZ)) > reach) {
                distant.add(key);
            }
        }
        return distant;
    }

    private static int clamp(int chunks) {
        return Math.max(MINIMUM, Math.min(MAXIMUM, chunks));
    }
}
