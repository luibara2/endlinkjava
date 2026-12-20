/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

public final class Java776Shapes {
    private static final String RESOURCE = "java-776-shapes.txt";

    private static final int NORTH = 0;
    private static final int SOUTH = 1;
    private static final int WEST = 2;
    private static final int EAST = 3;
    private static final int[] STEP_X = {0, 0, -1, 1};
    private static final int[] STEP_Z = {-1, 1, 0, 0};
    private static final int[] CLOCKWISE = {EAST, WEST, NORTH, SOUTH};

    private static final int SIDE_UP = 0;
    private static final int SIDE_SIDE = 1;
    private static final int SIDE_NONE = 2;

    private static final int CONNECTS_ACROSS = 1 << 4;
    private static final int CONDUCTOR = 1 << 5;
    private static final int CLIMBABLE = 1 << 6;
    private static final int STURDY_TOWARDS = 1 << 7;
    private static final int BURNS = 1 << 11;
    private static final int STURDY_UP = 1 << 12;
    private static final int SNOW = 1 << 13;
    private static final int SUPPORTS_CHORUS = 1 << 14;
    private static final int STURDY_DOWN = 1 << 15;

    private enum Kind { WIRE, TRIPWIRE, HOOK, CHORUS, FLOWER, FIRE, VINE, SNOWY, CHEST, LECTERN, PLANT_HEAD, PLANT_BODY }

    private record Run(Kind kind, int minimum, int count, int[] values) {
    }

    private static volatile Java776Shapes cached;

    private final Run[] runs;
    private final char[] flags;
    private final boolean[] shaped;

    private Java776Shapes(Run[] runs, char[] flags) {
        this.runs = runs;
        this.flags = flags;
        this.shaped = new boolean[flags.length];
        for (Run run : runs) {
            if (run.kind != Kind.HOOK && run.kind != Kind.FLOWER && run.kind != Kind.CHEST
                    && run.kind != Kind.LECTERN) {
                java.util.Arrays.fill(shaped, run.minimum, run.minimum + run.count, true);
            }
        }
    }

    public static Java776Shapes load() throws JavaProtocolException {
        Java776Shapes local = cached;
        if (local != null) {
            return local;
        }
        synchronized (Java776Shapes.class) {
            if (cached == null) {
                cached = parse();
            }
            return cached;
        }
    }

    public boolean shapes(int stateId) {
        return stateId >= 0 && stateId < shaped.length && shaped[stateId];
    }

    public int shaped(Java776Neighbourhood around, int stateId, int x, int y, int z) {
        Run run = run(stateId);
        if (run == null) {
            return stateId;
        }
        return switch (run.kind) {
            case WIRE -> wire(around, run, stateId, x, y, z);
            case TRIPWIRE -> tripwire(around, run, stateId, x, y, z);
            case CHORUS -> chorus(around, run, stateId, x, y, z);
            case FIRE -> fire(around, run, stateId, x, y, z);
            case VINE -> booleanAt(run, stateId, 4, (flags(around.at(x, y + 1, z)) & STURDY_DOWN) != 0);
            case SNOWY -> booleanAt(run, stateId, 0, (flags(around.at(x, y + 1, z)) & SNOW) != 0);
            case PLANT_HEAD, PLANT_BODY -> plant(around, run, stateId, x, y, z);
            case HOOK, FLOWER, CHEST, LECTERN -> stateId;
        };
    }

    public int lectern(int stateId, boolean hasBook) {
        Run run = run(stateId);
        return run == null || run.kind != Kind.LECTERN ? stateId : booleanAt(run, stateId, 0, hasBook);
    }

    public int pairedChest(int stateId, int partnerX, int partnerZ) {
        Run run = run(stateId);
        if (run == null || run.kind != Kind.CHEST) {
            return stateId;
        }
        int facing = value(run, stateId, run.values[0], 4);
        int clockwise = CLOCKWISE[facing];
        int type;
        if (partnerX == STEP_X[clockwise] && partnerZ == STEP_Z[clockwise]) {
            type = 1;
        } else if (partnerX == -STEP_X[clockwise] && partnerZ == -STEP_Z[clockwise]) {
            type = 2;
        } else {
            type = 0;
        }
        return with(run, stateId, run.values[1], 3, type);
    }

    private int wire(Java776Neighbourhood around, Run run, int stateId, int x, int y, int z) {
        boolean open = (flags(around.at(x, y + 1, z)) & CONDUCTOR) == 0;
        int[] sides = new int[4];
        for (int side = 0; side < 4; side++) {
            int nextX = x + STEP_X[side];
            int nextZ = z + STEP_Z[side];
            int beside = flags(around.at(nextX, y, nextZ));
            if (open && (beside & CLIMBABLE) != 0
                    && (flags(around.at(nextX, y + 1, nextZ)) & CONNECTS_ACROSS) != 0) {
                sides[side] = (beside & (STURDY_TOWARDS << side)) != 0 ? SIDE_UP : SIDE_SIDE;
            } else if ((beside & (1 << side)) != 0 || (beside & CONDUCTOR) == 0
                    && (flags(around.at(nextX, y - 1, nextZ)) & CONNECTS_ACROSS) != 0) {
                sides[side] = SIDE_SIDE;
            } else {
                sides[side] = SIDE_NONE;
            }
        }
        boolean noNorthSouth = sides[NORTH] == SIDE_NONE && sides[SOUTH] == SIDE_NONE;
        boolean noWestEast = sides[WEST] == SIDE_NONE && sides[EAST] == SIDE_NONE;
        if (sides[WEST] == SIDE_NONE && noNorthSouth) {
            sides[WEST] = SIDE_SIDE;
        }
        if (sides[EAST] == SIDE_NONE && noNorthSouth) {
            sides[EAST] = SIDE_SIDE;
        }
        if (sides[NORTH] == SIDE_NONE && noWestEast) {
            sides[NORTH] = SIDE_SIDE;
        }
        if (sides[SOUTH] == SIDE_NONE && noWestEast) {
            sides[SOUTH] = SIDE_SIDE;
        }
        int state = stateId;
        for (int side = 0; side < 4; side++) {
            state = with(run, state, run.values[side], 3, sides[side]);
        }
        return state;
    }

    private int tripwire(Java776Neighbourhood around, Run run, int stateId, int x, int y, int z) {
        int state = stateId;
        for (int side = 0; side < 4; side++) {
            int next = around.at(x + STEP_X[side], y, z + STEP_Z[side]);
            Run other = run(next);
            boolean joined = other != null && (other.kind == Kind.TRIPWIRE
                    || other.kind == Kind.HOOK && value(other, next, other.values[0], 4) == (side ^ 1));
            state = booleanAt(run, state, side, joined);
        }
        return state;
    }

    private int chorus(Java776Neighbourhood around, Run run, int stateId, int x, int y, int z) {
        int state = stateId;
        for (int side = 0; side < 4; side++) {
            state = booleanAt(run, state, side, isChorus(around.at(x + STEP_X[side], y, z + STEP_Z[side])));
        }
        int below = around.at(x, y - 1, z);
        state = booleanAt(run, state, 4, isChorus(around.at(x, y + 1, z)));
        return booleanAt(run, state, 5, isChorus(below) || (flags(below) & SUPPORTS_CHORUS) != 0);
    }

    private boolean isChorus(int stateId) {
        Run run = run(stateId);
        return run != null && (run.kind == Kind.CHORUS || run.kind == Kind.FLOWER);
    }

    private int fire(Java776Neighbourhood around, Run run, int stateId, int x, int y, int z) {
        boolean floor = (flags(around.at(x, y - 1, z)) & (BURNS | STURDY_UP)) != 0;
        int state = stateId;
        for (int side = 0; side < 4; side++) {
            boolean lit = !floor && (flags(around.at(x + STEP_X[side], y, z + STEP_Z[side])) & BURNS) != 0;
            state = booleanAt(run, state, side, lit);
        }
        return booleanAt(run, state, 4, !floor && (flags(around.at(x, y + 1, z)) & BURNS) != 0);
    }

    private int plant(Java776Neighbourhood around, Run run, int stateId, int x, int y, int z) {
        int grows = run.values[0];
        int headMinimum = run.values[1];
        int headCount = run.values[2];
        int headDefault = run.values[3];
        int berryStride = run.values[4];
        int bodyMinimum = run.values[5];
        int bodyCount = run.values[6];
        int next = around.at(x, y + grows, z);
        boolean continued = next >= headMinimum && next < headMinimum + headCount
                || next >= bodyMinimum && next < bodyMinimum + bodyCount;
        boolean head = run.kind == Kind.PLANT_HEAD;
        if (head != continued) {
            return stateId;
        }
        if (head) {
            return berryStride == 0 ? bodyMinimum
                    : bodyMinimum + (stateId - headMinimum) / berryStride % 2;
        }
        boolean berries = berryStride != 0 && stateId == bodyMinimum;
        return berries ? headDefault - berryStride : headDefault;
    }

    private int booleanAt(Run run, int stateId, int property, boolean set) {
        return with(run, stateId, run.values[property], 2, set ? 0 : 1);
    }

    private static int value(Run run, int stateId, int stride, int values) {
        return (stateId - run.minimum) / stride % values;
    }

    private static int with(Run run, int stateId, int stride, int values, int value) {
        return stateId + (value - value(run, stateId, stride, values)) * stride;
    }

    private int flags(int stateId) {
        return stateId < 0 || stateId >= flags.length ? 0 : flags[stateId];
    }

    private Run run(int stateId) {
        int low = 0;
        int high = runs.length - 1;
        while (low <= high) {
            int middle = (low + high) >>> 1;
            Run run = runs[middle];
            if (stateId < run.minimum) {
                high = middle - 1;
            } else if (stateId >= run.minimum + run.count) {
                low = middle + 1;
            } else {
                return run;
            }
        }
        return null;
    }

    private static Java776Shapes parse() throws JavaProtocolException {
        List<Run> runs = new ArrayList<>();
        StringBuilder hex = new StringBuilder(1 << 18);
        int states = -1;
        try (InputStream stream = Java776Shapes.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new JavaProtocolException("generated shape facts resource is missing");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#") || line.startsWith("version ")
                        || line.startsWith("protocol ")) {
                    continue;
                }
                String[] fields = line.split(" ");
                switch (fields[0]) {
                    case "states" -> states = Integer.parseInt(fields[1]);
                    case "flags" -> hex.append(fields[1]);
                    case "plant" -> {
                        int[] values = numbers(fields, 1);
                        runs.add(new Run(Kind.PLANT_HEAD, values[1], values[2], values));
                        runs.add(new Run(Kind.PLANT_BODY, values[5], values[6], values));
                    }
                    default -> {
                        int[] numbers = numbers(fields, 1);
                        int[] values = java.util.Arrays.copyOfRange(numbers, 2, numbers.length);
                        runs.add(new Run(Kind.valueOf(fields[0].toUpperCase(java.util.Locale.ROOT)),
                                numbers[0], numbers[1], values));
                    }
                }
            }
        } catch (IOException | RuntimeException exception) {
            throw new JavaProtocolException("generated shape facts could not be read", exception);
        }
        if (states < 1 || hex.length() != states * 4) {
            throw new JavaProtocolException("generated shape facts are truncated");
        }
        byte[] packed = HexFormat.of().parseHex(hex);
        char[] flags = new char[states];
        for (int id = 0; id < states; id++) {
            flags[id] = (char) ((packed[2 * id] & 0xff) << 8 | packed[2 * id + 1] & 0xff);
        }
        runs.sort(java.util.Comparator.comparingInt(Run::minimum));
        return new Java776Shapes(runs.toArray(Run[]::new), flags);
    }

    private static int[] numbers(String[] fields, int from) {
        int[] numbers = new int[fields.length - from];
        for (int index = 0; index < numbers.length; index++) {
            numbers[index] = Integer.parseInt(fields[from + index]);
        }
        return numbers;
    }
}
