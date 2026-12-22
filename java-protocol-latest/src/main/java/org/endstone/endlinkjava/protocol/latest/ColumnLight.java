/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

final class ColumnLight {
    private static final int REACH = 14;
    private static final int WIDTH = 16 + 2 * REACH + 2;
    private static final int PLANE = WIDTH * WIDTH;
    private static final int EDGE = REACH + 1;
    private static final int COLUMN = 256;
    private static final int MAX = Java776Light.MAX_LEVEL;
    private static final int UNKNOWN = -1;
    private static final int DOWN = 0;
    private static final int[] STEPS = {-1, 1, -WIDTH, WIDTH, -PLANE, PLANE};
    private static final int[] DIRECTIONS = {4, 5, 2, 3, 0, 1};
    private static final int[][] RUNS = {{-REACH, REACH}, {0, 16}, {16, REACH}};
    private static final byte[] FLOOR = floor();
    private static final BlockingQueue<ColumnLight> SPARE =
            new ArrayBlockingQueue<>(Math.max(1, Runtime.getRuntime().availableProcessors()));

    private int[] states = new int[0];
    private byte[] loss = new byte[0];
    private byte[] levels = new byte[0];
    private final int[] blocker = new int[PLANE];
    private final int[][] waiting = new int[MAX + 1][1_024];
    private final int[] count = new int[MAX + 1];
    private boolean shaped;

    private static byte[] floor() {
        byte[] floor = new byte[PLANE];
        for (int z = 0; z < WIDTH; z++) {
            for (int x = 0; x < WIDTH; x++) {
                int away = beyond(x) + beyond(z);
                floor[z * WIDTH + x] = (byte) (x == 0 || z == 0 || x == WIDTH - 1 || z == WIDTH - 1
                        ? MAX : Math.min(MAX, away));
            }
        }
        return floor;
    }

    private static int beyond(int at) {
        return Math.max(0, Math.max(EDGE - at, at - EDGE - 15));
    }

    record Levels(byte[] sky, byte[] block) {
    }

    static Levels of(Java776Light light, int[] own, int height, Java776Neighbourhood around) {
        ColumnLight work = SPARE.poll();
        if (work == null) {
            work = new ColumnLight();
        }
        try {
            return work.solve(light, own, height, around);
        } finally {
            SPARE.offer(work);
        }
    }

    private Levels solve(Java776Light light, int[] own, int height, Java776Neighbourhood around) {
        int rows = Math.min(height, Math.max(occupiedRows(own), around.top(height)) + REACH + 2);
        fill(own, rows, around);
        int ceiling = classify(light, rows, height);
        byte[] sky = new byte[height * COLUMN];
        byte[] block = new byte[height * COLUMN];
        border(ceiling);
        sky(light, ceiling);
        spread(light);
        centre(sky, ceiling);
        Arrays.fill(sky, ceiling * COLUMN, sky.length, (byte) MAX);
        border(ceiling);
        boolean lit = false;
        for (int y = 1; y <= ceiling; y++) {
            for (int z = 1; z < WIDTH - 1; z++) {
                int row = y * PLANE + z * WIDTH;
                for (int at = row + 1; at < row + WIDTH - 1; at++) {
                    int emission = states[at] <= 0 ? 0 : light.emission(states[at]);
                    if (emission > levels[at]) {
                        levels[at] = (byte) emission;
                        push(emission, at);
                        lit = true;
                    }
                }
            }
        }
        if (lit) {
            spread(light);
            centre(block, ceiling);
        }
        return new Levels(sky, block);
    }

    private void fill(int[] own, int rows, Java776Neighbourhood around) {
        int size = (rows + 2) * PLANE;
        if (states.length < size) {
            states = new int[size];
            loss = new byte[size];
            levels = new byte[size];
        }
        Arrays.fill(states, 0, size, UNKNOWN);
        for (int y = 0; y < rows; y++) {
            for (int z = 0; z < 16; z++) {
                System.arraycopy(own, y * COLUMN + (z << 4), states,
                        (y + 1) * PLANE + (z + EDGE) * WIDTH + EDGE, 16);
            }
        }
        for (int z = -REACH; z < 16 + REACH; z++) {
            for (int[] run : RUNS) {
                int x = run[0];
                if (x == 0 && z >= 0 && z < 16 || !around.knows(x, z)) {
                    continue;
                }
                int strip = (z + EDGE) * WIDTH + x + EDGE;
                for (int y = 0; y < rows; y++) {
                    around.copyRow(x, y, z, run[1], states, (y + 1) * PLANE + strip);
                }
            }
        }
    }

    private int classify(Java776Light light, int rows, int height) {
        shaped = false;
        int top = -1;
        int size = (rows + 2) * PLANE;
        for (int at = 0; at < size; at++) {
            int state = states[at];
            if (state == 0) {
                loss[at] = 1;
                continue;
            }
            if (state < 0) {
                loss[at] = MAX;
                continue;
            }
            int dampening = light.dampening(state);
            loss[at] = (byte) Math.max(1, dampening);
            boolean faced = light.faces(state) != 0;
            shaped |= faced;
            if (dampening > 0 || faced || light.emission(state) > 0) {
                top = at;
            }
        }
        return Math.min(height, top < 0 ? 1 : top / PLANE - 1 + REACH + 2);
    }

    private void border(int ceiling) {
        Arrays.fill(levels, 0, PLANE, (byte) MAX);
        Arrays.fill(levels, (ceiling + 1) * PLANE, (ceiling + 2) * PLANE, (byte) MAX);
        for (int y = 1; y <= ceiling; y++) {
            System.arraycopy(FLOOR, 0, levels, y * PLANE, PLANE);
        }
    }

    private int through(Java776Light light, int state) {
        return state < 0 ? MAX : light.dampening(state);
    }

    private void sky(Java776Light light, int ceiling) {
        for (int z = 1; z < WIDTH - 1; z++) {
            for (int strip = z * WIDTH + 1; strip < z * WIDTH + WIDTH - 1; strip++) {
                int y = ceiling;
                while (y >= 1 && through(light, states[y * PLANE + strip]) == 0
                        && (y == ceiling || !shaped || !light.blocks(
                                states[(y + 1) * PLANE + strip], states[y * PLANE + strip], DOWN))) {
                    levels[y * PLANE + strip] = MAX;
                    y--;
                }
                blocker[strip] = y;
            }
        }
        for (int z = 1; z < WIDTH - 1; z++) {
            for (int x = 1; x < WIDTH - 1; x++) {
                int strip = z * WIDTH + x;
                if (FLOOR[strip] >= MAX) {
                    continue;
                }
                int reach = blocker[strip] + 1;
                if (x > 1) {
                    reach = Math.max(reach, blocker[strip - 1]);
                }
                if (x < WIDTH - 2) {
                    reach = Math.max(reach, blocker[strip + 1]);
                }
                if (z > 1) {
                    reach = Math.max(reach, blocker[strip - WIDTH]);
                }
                if (z < WIDTH - 2) {
                    reach = Math.max(reach, blocker[strip + WIDTH]);
                }
                for (int y = blocker[strip] + 1; y <= Math.min(reach, ceiling); y++) {
                    push(MAX, y * PLANE + strip);
                }
            }
        }
    }

    private void push(int level, int at) {
        int size = count[level];
        if (size == waiting[level].length) {
            waiting[level] = Arrays.copyOf(waiting[level], size * 2);
        }
        waiting[level][size] = at;
        count[level] = size + 1;
    }

    private void spread(Java776Light light) {
        for (int level = MAX; level > 1; level--) {
            for (int head = 0; head < count[level]; head++) {
                int at = waiting[level][head];
                if (levels[at] != level) {
                    continue;
                }
                for (int side = 0; side < 6; side++) {
                    int next = at + STEPS[side];
                    int reduced = level - loss[next];
                    if (reduced <= levels[next] || shaped
                            && light.blocks(states[at], states[next], DIRECTIONS[side])) {
                        continue;
                    }
                    levels[next] = (byte) reduced;
                    if (reduced > 1) {
                        push(reduced, next);
                    }
                }
            }
        }
        Arrays.fill(count, 0);
    }

    private void centre(byte[] out, int ceiling) {
        for (int y = 0; y < ceiling; y++) {
            for (int z = 0; z < 16; z++) {
                System.arraycopy(levels, (y + 1) * PLANE + (z + EDGE) * WIDTH + EDGE, out,
                        y * COLUMN + (z << 4), 16);
            }
        }
    }

    private static int occupiedRows(int[] states) {
        for (int at = states.length - 1; at >= 0; at--) {
            if (states[at] != 0) {
                return at / COLUMN + 1;
            }
        }
        return 0;
    }
}
