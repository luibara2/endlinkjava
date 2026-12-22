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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Java776BlockEntityStates {
    private static final String RESOURCE = "java-776-block-entity-states.txt";

    private final int[] standingBanners = new int[16];
    private final int[] wallBanners = new int[16];
    private final int[] beds = new int[16];
    private final int[] shulkers = new int[17];
    private final List<Integer> skulls = new ArrayList<>();
    private final Map<String, Integer> pots = new HashMap<>();
    private static volatile Java776BlockEntityStates cached;

    private final List<String> drawnTypes = new ArrayList<>();
    private byte[] drawn = new byte[0];
    private int noteFirst;
    private int noteCount;

    private Java776BlockEntityStates() {
    }

    public static Java776BlockEntityStates load() throws JavaProtocolException {
        Java776BlockEntityStates local = cached;
        if (local == null) {
            synchronized (Java776BlockEntityStates.class) {
                if (cached == null) {
                    cached = parse();
                }
                local = cached;
            }
        }
        return local;
    }

    private static Java776BlockEntityStates parse() throws JavaProtocolException {
        Java776BlockEntityStates states = new Java776BlockEntityStates();
        try (InputStream stream = Java776BlockEntityStates.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new JavaProtocolException(RESOURCE + " is missing");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(" ");
                switch (parts[0]) {
                    case "banner" -> {
                        states.standingBanners[Integer.parseInt(parts[1])] = Integer.parseInt(parts[2]);
                        states.wallBanners[Integer.parseInt(parts[1])] = Integer.parseInt(parts[3]);
                    }
                    case "bed" -> states.beds[Integer.parseInt(parts[1])] = Integer.parseInt(parts[2]);
                    case "shulker" -> states.shulkers[Integer.parseInt(parts[1])] = Integer.parseInt(parts[2]);
                    case "skull" -> states.skulls.add(Integer.parseInt(parts[1]));
                    case "pot" -> states.pots.put(parts[1], Integer.parseInt(parts[2]));
                    case "drawn" -> {
                        int first = Integer.parseInt(parts[2]);
                        int last = Integer.parseInt(parts[3]);
                        String type = "minecraft:" + parts[1];
                        if (!states.drawnTypes.contains(type)) {
                            states.drawnTypes.add(type);
                        }
                        if (states.drawn.length <= last) {
                            states.drawn = java.util.Arrays.copyOf(states.drawn, last + 1);
                        }
                        java.util.Arrays.fill(states.drawn, first, last + 1,
                                (byte) (states.drawnTypes.indexOf(type) + 1));
                    }
                    case "note" -> {
                        states.noteFirst = Integer.parseInt(parts[1]);
                        states.noteCount = Integer.parseInt(parts[2]);
                    }
                    default -> {
                    }
                }
            }
        } catch (IOException | RuntimeException exception) {
            throw new JavaProtocolException("Unable to read " + RESOURCE, exception);
        }
        if (states.pots.isEmpty() || states.skulls.isEmpty() || states.drawnTypes.isEmpty() || states.noteCount == 0) {
            throw new JavaProtocolException(RESOURCE + " is incomplete");
        }
        return states;
    }

    public String drawnBy(int state) {
        int type = state < 0 || state >= drawn.length ? 0 : drawn[state];
        return type == 0 ? null : drawnTypes.get(type - 1);
    }

    public int banner(int state, int colour) {
        for (int index = 0; index < 16; index++) {
            if (within(state, standingBanners[index], 16)) {
                return standingBanners[colour & 15] + state - standingBanners[index];
            }
            if (within(state, wallBanners[index], 4)) {
                return wallBanners[colour & 15] + state - wallBanners[index];
            }
        }
        return state;
    }

    public int bed(int state, int colour) {
        for (int first : beds) {
            if (within(state, first, 16)) {
                return beds[colour & 15] + state - first;
            }
        }
        return state;
    }

    public int shulker(int state, int facing) {
        for (int first : shulkers) {
            if (within(state, first, 6)) {
                return first + Math.floorMod(facing, 6);
            }
        }
        return state;
    }

    public int skull(int state, int rotation) {
        for (int first : skulls) {
            if (within(state, first, 32)) {
                return first + (state - first) / 16 * 16 + (rotation & 15);
            }
        }
        return state;
    }

    public int pot(int state, String plant) {
        Integer potted = pots.get(plant);
        return potted != null && pots.containsValue(state) ? potted : state;
    }

    public boolean isNoteBlock(int state) {
        return within(state, noteFirst, noteCount);
    }

    public int note(int state, int instrument, int pitch) {
        if (!isNoteBlock(state) || instrument < 0 || instrument >= noteCount / 50
                || pitch < 0 || pitch > 24) {
            return state;
        }
        return noteFirst + instrument * 50 + pitch * 2 + (state - noteFirst) % 2;
    }

    private static boolean within(int state, int first, int count) {
        return state >= first && state < first + count;
    }
}
