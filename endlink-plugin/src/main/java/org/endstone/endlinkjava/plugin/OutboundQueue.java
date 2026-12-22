/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class OutboundQueue {
    private static final int FIRST_COMPACTION = 1_024;

    private final int capacity;
    private final int positionId;
    private final int headId;
    private final int dataId;
    private ArrayDeque<byte[]> packets = new ArrayDeque<>();
    private int compactAt;

    OutboundQueue(int capacity, int positionId, int headId, int dataId) {
        this.capacity = capacity;
        this.positionId = positionId;
        this.headId = headId;
        this.dataId = dataId;
        this.compactAt = Math.min(FIRST_COMPACTION, capacity);
    }

    synchronized boolean offer(byte[] packet) {
        if (packets.size() >= compactAt) {
            compact();
            compactAt = Math.min(capacity, Math.max(FIRST_COMPACTION, packets.size() * 2));
            if (packets.size() >= capacity) {
                return false;
            }
        }
        packets.addLast(packet);
        if (packets.size() == 1) {
            notifyAll();
        }
        return true;
    }

    synchronized List<byte[]> take(long millis, int mostBytes) throws InterruptedException {
        if (packets.isEmpty()) {
            wait(millis);
        }
        List<byte[]> batch = new ArrayList<>(Math.min(packets.size(), 256));
        int bytes = 0;
        while (!packets.isEmpty() && bytes < mostBytes) {
            byte[] packet = packets.pollFirst();
            bytes += packet.length;
            batch.add(packet);
        }
        if (packets.size() < FIRST_COMPACTION / 2) {
            compactAt = Math.min(FIRST_COMPACTION, capacity);
        }
        return batch;
    }

    synchronized List<byte[]> waiting() {
        return List.copyOf(packets);
    }

    private void compact() {
        Set<Long> newer = new HashSet<>();
        Map<Integer, byte[]> data = new HashMap<>();
        ArrayDeque<byte[]> kept = new ArrayDeque<>(packets.size());
        while (!packets.isEmpty()) {
            byte[] packet = packets.pollLast();
            long head = varInt(packet, 0);
            int id = (int) (head >>> 32) == 0 ? -1 : (int) head;
            if (id == positionId || id == headId) {
                int entity = (int) varInt(packet, (int) (head >>> 32));
                if (!newer.add((long) id << 32 | entity & 0xffffffffL)) {
                    continue;
                }
            } else if (id == dataId) {
                int entity = (int) varInt(packet, (int) (head >>> 32));
                if (Arrays.equals(data.put(entity, packet), packet)) {
                    continue;
                }
            }
            kept.addFirst(packet);
        }
        packets = kept;
    }

    private static long varInt(byte[] packet, int from) {
        int value = 0;
        for (int index = from; index < packet.length && index < from + 5; index++) {
            value |= (packet[index] & 0x7f) << (index - from) * 7;
            if (packet[index] >= 0) {
                return (long) (index + 1) << 32 | value & 0xffffffffL;
            }
        }
        return 0;
    }
}
