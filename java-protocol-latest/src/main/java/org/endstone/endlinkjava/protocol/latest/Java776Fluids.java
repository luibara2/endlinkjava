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
import java.util.BitSet;

public final class Java776Fluids {
    static final String RESOURCE = "java-776-fluids.txt";

    private static final int MAX_STATES = 1 << 20;

    private static volatile Java776Fluids cached;

    private final BitSet holding;

    private Java776Fluids(BitSet holding) {
        this.holding = holding;
    }

    public static Java776Fluids load() throws JavaProtocolException {
        Java776Fluids local = cached;
        if (local != null) {
            return local;
        }
        synchronized (Java776Fluids.class) {
            if (cached == null) {
                cached = parse(Java776Facts.load().blockStates());
            }
            return cached;
        }
    }

    public boolean holdsFluid(int stateId) {
        return stateId >= 0 && holding.get(stateId);
    }

    public int size() {
        return holding.cardinality();
    }

    private static Java776Fluids parse(Java776BlockStates blockStates) throws JavaProtocolException {
        BitSet holding = new BitSet();
        int states = 0;
        int total = 0;
        try (InputStream stream = Java776Fluids.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new JavaProtocolException("generated fluid facts resource is missing");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                String[] fact = line.split(" ");
                switch (fact[0]) {
                    case "version" -> require(
                            fact[1].equals(Java776ClientboundEncoder.MINECRAFT_VERSION), line);
                    case "protocol" -> require(
                            Integer.parseInt(fact[1]) == Java776ClientboundEncoder.PROTOCOL_VERSION, line);
                    case "states" -> states = Integer.parseInt(fact[1]);
                    case "total" -> total = Integer.parseInt(fact[1]);
                    case "fluid" -> {
                        int first = Integer.parseInt(fact[1]);
                        int count = Integer.parseInt(fact[2]);
                        require(first > 0 && count > 0 && first + count <= states, line);
                        holding.set(first, first + count);
                    }
                    default -> throw new JavaProtocolException("unknown generated fluid fact: " + line);
                }
            }
        } catch (IOException exception) {
            throw new JavaProtocolException("generated fluid facts could not be read", exception);
        } catch (IndexOutOfBoundsException | NumberFormatException exception) {
            throw new JavaProtocolException("malformed generated fluid fact", exception);
        }
        require(states > 0 && states <= MAX_STATES, "states " + states);
        for (int state = 0; state < states; state++) {
            if (blockStates.isWaterlogged(state)) {
                holding.set(state);
            }
        }
        require(holding.cardinality() == total, "total " + total + " against " + holding.cardinality());
        return new Java776Fluids(holding);
    }

    private static void require(boolean holds, String fact) throws JavaProtocolException {
        if (!holds) {
            throw new JavaProtocolException("generated fluid fact does not hold: " + fact);
        }
    }
}
