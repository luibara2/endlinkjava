/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.Objects;
import java.util.function.IntSupplier;

record ProxyRoom(IntSupplier online, int maximum) {
    ProxyRoom {
        Objects.requireNonNull(online, "online");
        if (maximum < 1) {
            throw new IllegalArgumentException("maximum must be positive");
        }
    }

    boolean full() {
        return online.getAsInt() >= maximum;
    }
}
