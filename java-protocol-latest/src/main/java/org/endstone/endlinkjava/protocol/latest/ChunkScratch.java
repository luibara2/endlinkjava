/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.transport.JavaPacketWriter;

import java.util.concurrent.LinkedBlockingDeque;

final class ChunkScratch {
    private static final LinkedBlockingDeque<ChunkScratch> SPARE =
            new LinkedBlockingDeque<>(Math.max(2, 2 * Runtime.getRuntime().availableProcessors()));

    final ColumnLight light = new ColumnLight();
    final JavaPacketWriter output = new JavaPacketWriter(1 << 20);
    final JavaPacketWriter sections = new JavaPacketWriter(1 << 20);
    final int[] values = new int[Java776Chunk.SECTION_BLOCKS];
    private int[] states = new int[0];

    static ChunkScratch borrow(int maxPacketBytes) {
        ChunkScratch scratch = SPARE.pollFirst();
        if (scratch == null) {
            scratch = new ChunkScratch();
        }
        scratch.output.reset(maxPacketBytes);
        scratch.sections.reset(maxPacketBytes);
        return scratch;
    }

    void release() {
        SPARE.offerFirst(this);
    }

    int[] states(int size) {
        if (states.length < size) {
            states = new int[size];
        }
        return states;
    }
}
