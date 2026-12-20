/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.Arrays;

final class PackedColumn {
    private final Section[] sections;

    private PackedColumn(Section[] sections) {
        this.sections = sections;
    }

    static PackedColumn of(int[][] blocks) {
        Section[] sections = new Section[blocks.length];
        for (int index = 0; index < blocks.length; index++) {
            sections[index] = blocks[index] == null ? null : Section.of(blocks[index]);
        }
        return new PackedColumn(sections);
    }

    synchronized int[][] unpack() {
        int[][] blocks = new int[sections.length][];
        for (int index = 0; index < sections.length; index++) {
            blocks[index] = sections[index] == null ? null : sections[index].unpack();
        }
        return blocks;
    }

    synchronized int[][] unpack(int from, int to) {
        int[][] blocks = new int[sections.length][];
        for (int index = Math.max(0, from); index <= Math.min(sections.length - 1, to); index++) {
            blocks[index] = sections[index] == null ? null : sections[index].unpack();
        }
        return blocks;
    }

    synchronized boolean holds(int section) {
        return section >= 0 && section < sections.length && sections[section] != null;
    }

    synchronized int get(int section, int offset) {
        return section < 0 || section >= sections.length || sections[section] == null
                ? 0 : sections[section].get(offset);
    }

    synchronized void set(int section, int offset, int value) {
        if (section < 0 || section >= sections.length || sections[section] == null
                || sections[section].get(offset) == value) {
            return;
        }
        int[] blocks = sections[section].unpack();
        blocks[offset] = value;
        sections[section] = Section.of(blocks);
    }

    synchronized long bytes() {
        long total = 0;
        for (Section section : sections) {
            if (section != null) {
                total += 4L * section.palette.length + 8L * section.data.length;
            }
        }
        return total;
    }

    private record Section(int size, int bits, int[] palette, long[] data) {
        static Section of(int[] blocks) {
            int[] palette = new int[16];
            int[] entries = new int[blocks.length];
            int count = 0;
            int entry = -1;
            for (int index = 0; index < blocks.length; index++) {
                int value = blocks[index];
                if (entry < 0 || palette[entry] != value) {
                    entry = 0;
                    while (entry < count && palette[entry] != value) {
                        entry++;
                    }
                    if (entry == count) {
                        if (count == palette.length) {
                            palette = Arrays.copyOf(palette, count * 2);
                        }
                        palette[count++] = value;
                    }
                }
                entries[index] = entry;
            }
            palette = Arrays.copyOf(palette, count);
            int bits = 32 - Integer.numberOfLeadingZeros(count - 1);
            if (bits == 0) {
                return new Section(blocks.length, 0, palette, new long[0]);
            }
            int perWord = 64 / bits;
            long[] data = new long[(blocks.length + perWord - 1) / perWord];
            for (int index = 0; index < blocks.length; index++) {
                data[index / perWord] |= (long) entries[index] << (index % perWord * bits);
            }
            return new Section(blocks.length, bits, palette, data);
        }

        int get(int offset) {
            if (bits == 0) {
                return palette[0];
            }
            int perWord = 64 / bits;
            return palette[(int) (data[offset / perWord] >>> (offset % perWord * bits)) & ((1 << bits) - 1)];
        }

        int[] unpack() {
            int[] blocks = new int[size];
            for (int index = 0; index < size; index++) {
                blocks[index] = get(index);
            }
            return blocks;
        }
    }
}
