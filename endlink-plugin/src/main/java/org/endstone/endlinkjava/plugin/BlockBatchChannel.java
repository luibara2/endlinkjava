/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.DecodedServerbound;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

final class BlockBatchChannel implements JavaPlaySession.Channel {
    private record Section(int x, int y, int z) {
    }

    private final JavaPlaySession.Channel channel;
    private final Java776ClientboundEncoder encoder;
    private final Map<Section, Map<Integer, Integer>> changed = new LinkedHashMap<>();
    private Thread collecting;
    private boolean open;
    private int heldBack;

    BlockBatchChannel(JavaPlaySession.Channel channel, Java776ClientboundEncoder encoder) {
        this.channel = channel;
        this.encoder = encoder;
    }

    synchronized int open(byte[] joinGame) throws IOException {
        channel.write(joinGame);
        open = true;
        return heldBack;
    }

    synchronized void collect() {
        collecting = Thread.currentThread();
    }

    synchronized void release() throws IOException {
        collecting = null;
        flush();
    }

    synchronized void block(int x, int y, int z, int state) throws IOException {
        if (!open) {
            heldBack++;
            return;
        }
        if (collecting != Thread.currentThread()) {
            write(encoder.blockUpdate(x, y, z, state));
            return;
        }
        changed.computeIfAbsent(new Section(x >> 4, y >> 4, z >> 4), ignored -> new LinkedHashMap<>())
                .put((x & 15) << 8 | (z & 15) << 4 | y & 15, state);
    }

    @Override
    public synchronized void write(byte[] packet) throws IOException {
        if (!open) {
            heldBack++;
            return;
        }
        flush();
        channel.write(packet);
    }

    private void flush() throws IOException {
        if (changed.isEmpty()) {
            return;
        }
        Map<Section, Map<Integer, Integer>> sections = new LinkedHashMap<>(changed);
        changed.clear();
        for (Map.Entry<Section, Map<Integer, Integer>> entry : sections.entrySet()) {
            Section at = entry.getKey();
            Map<Integer, Integer> blocks = entry.getValue();
            if (blocks.size() == 1) {
                Map.Entry<Integer, Integer> only = blocks.entrySet().iterator().next();
                int local = only.getKey();
                channel.write(encoder.blockUpdate(at.x() << 4 | local >> 8, at.y() << 4 | local & 15,
                        at.z() << 4 | local >> 4 & 15, only.getValue()));
            } else {
                channel.write(encoder.sectionBlocksUpdate(at.x(), at.y(), at.z(), blocks));
            }
        }
    }

    @Override
    public DecodedServerbound read() throws IOException {
        return channel.read();
    }

    @Override
    public void readTimeout(long millis) throws IOException {
        channel.readTimeout(millis);
    }
}
