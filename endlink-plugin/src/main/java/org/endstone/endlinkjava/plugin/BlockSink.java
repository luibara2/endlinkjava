/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

/** One block that has changed since its column was sent, at a position relative to that column. */
@FunctionalInterface
interface BlockSink {
    void accept(int x, int y, int z, int stateId);
}
