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
import java.util.HexFormat;

/**
 * How much light each Java block state stops, and how much it gives off.
 *
 * <p>Bedrock transmits no light whatsoever - its client works light out locally - so what a Java
 * client is sent is light computed here, and computing it needs these two numbers per block state.
 * Nothing on the wire carries them and no data report states them; they are extracted by
 * {@code tools/GenerateJava776Light.java} from the same hash-pinned official server artifact the
 * rest of the generated facts come from, and recorded in
 * {@code provenance/java-776-generated-light.source.json}.
 *
 * <p>Treating every non-air block as fully opaque instead - which is all that was possible before -
 * puts a hard shadow under every flower, blackens every pane of glass, and renders every chest,
 * sign and banner pitch black, because a block entity is lit by the light at its own position and a
 * block that stops light holds none.
 */
public final class Java776Light {
    static final String RESOURCE = "java-776-light.txt";

    /** The largest value a light level fits in, and the reason one byte holds two of them. */
    public static final int MAX_LEVEL = 15;

    private static final int MAX_LINE_CHARACTERS = 512;
    private static final int MAX_STATES = 1 << 20;

    private static volatile Java776Light cached;

    /** High nibble: what the state takes out of light crossing it. Low nibble: what it gives off. */
    private final byte[] packed;

    private final int[] faces;

    private final int[] doors;

    private Java776Light(byte[] packed, java.util.Map<Integer, Integer> faces, int[] doors) {
        this.packed = packed;
        this.faces = new int[packed.length];
        faces.forEach((state, mask) -> {
            if (state >= 0 && state < packed.length) {
                this.faces[state] = mask;
            }
        });
        this.doors = doors;
    }

    public int doorBase(int stateId) {
        for (int base : doors) {
            if (stateId >= base && stateId < base + 64) {
                return base;
            }
        }
        return -1;
    }

    public boolean doorIsUpper(int stateId) {
        int base = doorBase(stateId);
        return base >= 0 && ((stateId - base) & 8) == 0;
    }

    public int[] doorHalves(int lower, int upper) {
        int base = doorBase(lower);
        if (base < 0 || doorBase(upper) != base || doorIsUpper(lower) || !doorIsUpper(upper)) {
            return new int[] {lower, upper};
        }
        int shared = (lower - base) & ~(8 | 4);
        int hinge = (upper - base) & 4;
        return new int[] {base + (shared | 8 | hinge), base + (shared | hinge)};
    }

    /** Loads and caches the generated light table. */
    public static Java776Light load() throws JavaProtocolException {
        Java776Light local = cached;
        if (local != null) {
            return local;
        }
        synchronized (Java776Light.class) {
            if (cached == null) {
                cached = parse();
            }
            return cached;
        }
    }

    /** How many block states the table describes. */
    public int size() {
        return packed.length;
    }

    /**
     * What this state takes out of light passing into it: 0 for air and glass, 15 for stone.
     *
     * <p>A state the table does not cover is treated as fully opaque, which errs towards a shadow
     * rather than towards light leaking through a wall.
     */
    public int dampening(int stateId) {
        if (stateId < 0 || stateId >= packed.length) {
            return MAX_LEVEL;
        }
        return (packed[stateId] & 0xff) >>> 4;
    }

    /** What this state gives off: 15 for a lantern, 14 for a torch, 0 for almost everything. */
    public int emission(int stateId) {
        if (stateId < 0 || stateId >= packed.length) {
            return 0;
        }
        return packed[stateId] & 0x0f;
    }

    public int faces(int stateId) {
        return stateId >= 0 && stateId < faces.length ? faces[stateId] : 0;
    }

    public boolean blocks(int fromState, int toState, int direction) {
        int from = (faces(fromState) >>> (direction * 4)) & 0xf;
        int to = (faces(toState) >>> ((direction ^ 1) * 4)) & 0xf;
        return (from | to) == 0xf && (from | to) != 0;
    }

    /**
     * Whether sunlight falls straight through this state without losing anything.
     *
     * <p>The generator checks that this is exactly the states that take nothing out of the light, and
     * refuses to emit a table where it is not, so it is derived here rather than stored.
     */
    public boolean passesSunlight(int stateId) {
        return dampening(stateId) == 0;
    }

    private static Java776Light parse() throws JavaProtocolException {
        int declared = -1;
        StringBuilder hex = new StringBuilder(1 << 16);
        java.util.Map<Integer, Integer> faces = new java.util.HashMap<>();
        java.util.List<Integer> doors = new java.util.ArrayList<>();
        try (InputStream stream = Java776Light.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new JavaProtocolException("generated light facts resource is missing");
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.length() > MAX_LINE_CHARACTERS) {
                    throw new JavaProtocolException("generated light facts line " + lineNumber
                            + " exceeds " + MAX_LINE_CHARACTERS + " characters");
                }
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                int space = line.indexOf(' ');
                if (space <= 0) {
                    throw new JavaProtocolException("malformed generated light fact on line " + lineNumber);
                }
                String directive = line.substring(0, space);
                String value = line.substring(space + 1);
                switch (directive) {
                    case "version" -> {
                        if (!value.equals(Java776ClientboundEncoder.MINECRAFT_VERSION)) {
                            throw new JavaProtocolException(
                                    "generated light facts describe " + value + " rather than "
                                            + Java776ClientboundEncoder.MINECRAFT_VERSION);
                        }
                    }
                    case "protocol" -> {
                        if (!value.equals(Integer.toString(Java776ClientboundEncoder.PROTOCOL_VERSION))) {
                            throw new JavaProtocolException(
                                    "generated light facts describe protocol " + value);
                        }
                    }
                    case "states" -> declared = parseCount(value, lineNumber);
                    case "light" -> hex.append(value);
                    case "faces" -> parseFaces(value, lineNumber, faces);
                    case "door" -> doors.add(parseCount(value, lineNumber));
                    default -> throw new JavaProtocolException(
                            "unknown generated light fact '" + directive + "' on line " + lineNumber);
                }
            }
        } catch (IOException exception) {
            throw new JavaProtocolException("generated light facts could not be read", exception);
        }

        if (declared < 1) {
            throw new JavaProtocolException("generated light facts declare no state count");
        }
        if (hex.length() != 2 * declared) {
            throw new JavaProtocolException("generated light facts carry " + hex.length() / 2
                    + " states rather than the " + declared + " they declare");
        }
        try {
            return new Java776Light(HexFormat.of().parseHex(hex), java.util.Map.copyOf(faces),
                    doors.stream().mapToInt(Integer::intValue).toArray());
        } catch (IllegalArgumentException exception) {
            throw new JavaProtocolException("generated light facts are not hexadecimal", exception);
        }
    }

    private static void parseFaces(String value, int lineNumber, java.util.Map<Integer, Integer> faces)
            throws JavaProtocolException {
        try {
            for (String entry : value.split(" ")) {
                int colon = entry.indexOf(':');
                faces.put(Integer.parseInt(entry.substring(0, colon)),
                        Integer.parseInt(entry.substring(colon + 1), 16));
            }
        } catch (IndexOutOfBoundsException | NumberFormatException exception) {
            throw new JavaProtocolException("malformed generated face fact on line " + lineNumber, exception);
        }
    }

    private static int parseCount(String value, int lineNumber) throws JavaProtocolException {
        int parsed;
        try {
            parsed = Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw new JavaProtocolException("malformed state count on line " + lineNumber, exception);
        }
        if (parsed < 1 || parsed > MAX_STATES) {
            throw new JavaProtocolException("generated light facts declare " + parsed + " states");
        }
        return parsed;
    }
}
