/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.transport.JavaConnectionPhase;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Which Java release one connection speaks, and how that differs on the wire from the release this
 * project is written in.
 *
 * <p>Everything here builds packets in protocol 776's terms - 26.2's packet ids, block states, item
 * and entity type numbers, and the positions of the dynamic registry entries 26.2's catalog sends.
 * A client on a later release is spoken to by renumbering at the one place each number is written,
 * so the translation above the wire never learns there is more than one Java release. That is the
 * whole design: 776 is the model, and every other release is a renumbering of it plus the handful
 * of layouts that changed, each named where the encoder or decoder writes it.
 *
 * <p>The renumbering is generated from Mojang's own reports for both releases by
 * {@code tools/GenerateJavaWireRemap.java}; nothing in it is typed by hand.
 */
public final class JavaWireVersion {
    /** The release this project is written in. Every translation is the identity. */
    public static final JavaWireVersion V776 = new JavaWireVersion(
            776, "26.2", Java776Facts.RESOURCE, null);

    /** 26.3. */
    public static final int PROTOCOL_777 = 777;

    public static final int PROTOCOL_778 = 778;
    public static final int PROTOCOL_779 = 779;

    private record Release(int protocol, String minecraftVersion, int dataProtocol, String dataVersion) {
    }

    private static final List<Release> RELEASES = List.of(
            new Release(PROTOCOL_779, "26.4.1", PROTOCOL_778, "26.4"),
            new Release(PROTOCOL_778, "26.4", PROTOCOL_778, "26.4"),
            new Release(PROTOCOL_777, "26.3", PROTOCOL_777, "26.3"));
    private static final int MAX_LINES = 16_384;

    private static final Map<Integer, JavaWireVersion> LOADED = new java.util.concurrent.ConcurrentHashMap<>();

    private final int protocol;
    private final String minecraftVersion;
    private final String catalogResource;
    private final int dataProtocol;
    private final String dataVersion;
    private final Remap remap;

    private JavaWireVersion(int protocol, String minecraftVersion, String catalogResource, Remap remap) {
        this(protocol, minecraftVersion, protocol, minecraftVersion, catalogResource, remap);
    }

    private JavaWireVersion(int protocol, String minecraftVersion, int dataProtocol, String dataVersion,
            String catalogResource, Remap remap) {
        this.dataProtocol = dataProtocol;
        this.dataVersion = dataVersion;
        this.protocol = protocol;
        this.minecraftVersion = minecraftVersion;
        this.catalogResource = catalogResource;
        this.remap = remap;
    }

    /** Every protocol a client may connect with, newest first. */
    public static List<Integer> supportedProtocols() {
        return List.of(PROTOCOL_779, PROTOCOL_778, PROTOCOL_777, V776.protocol);
    }

    /** The newest release this build speaks: what a server list is told it runs. */
    public static JavaWireVersion newest() throws JavaProtocolException {
        return forProtocol(PROTOCOL_779).orElseThrow();
    }

    /** The version a client announcing {@code protocol} is spoken to in, if it is one this speaks. */
    public static Optional<JavaWireVersion> forProtocol(int protocol) throws JavaProtocolException {
        if (protocol == V776.protocol) {
            return Optional.of(V776);
        }
        JavaWireVersion known = LOADED.get(protocol);
        if (known != null) {
            return Optional.of(known);
        }
        for (Release release : RELEASES) {
            if (release.protocol == protocol) {
                synchronized (LOADED) {
                    known = LOADED.get(protocol);
                    if (known == null) {
                        String data = "java-" + release.dataProtocol;
                        known = new JavaWireVersion(protocol, release.minecraftVersion, release.dataProtocol,
                                release.dataVersion, data + "-catalog.txt",
                                Remap.load(data + "-wire.txt", release.dataProtocol));
                        LOADED.put(protocol, known);
                    }
                }
                return Optional.of(known);
            }
        }
        return Optional.empty();
    }

    public int protocol() {
        return protocol;
    }

    public String minecraftVersion() {
        return minecraftVersion;
    }

    /**
     * The catalog the configuration state sends this client: its own release's dynamic registries
     * and tags. Only the configuration state reads it; everything later is numbered by 776's and
     * renumbered here.
     */
    public String catalogResource() {
        return catalogResource;
    }

    int dataProtocol() {
        return dataProtocol;
    }

    String dataVersion() {
        return dataVersion;
    }

    public int registryId(String registry, String entry) throws JavaProtocolException {
        Integer id = remap == null ? null : remap.registryNames.get(registry + ' ' + entry);
        if (id == null) {
            throw new JavaProtocolException(entry + " is not numbered in " + registry + " for protocol " + protocol);
        }
        return id;
    }

    /** Whether this is the release the project is written in, so every translation is the identity. */
    public boolean isNative() {
        return remap == null;
    }

    /** At least {@code protocol}, for a layout that changed at a release and stayed changed. */
    public boolean atLeast(int other) {
        return protocol >= other;
    }

    /** The core pack the client is asked to confirm; named by release, and the release moved. */
    public Java776Packets.KnownPack corePack() {
        return new Java776Packets.KnownPack("minecraft", "core", minecraftVersion);
    }

    /** A clientbound 776 packet id, as this release numbers the same packet. */
    public int clientbound(JavaConnectionPhase phase, int id) throws JavaProtocolException {
        if (remap == null) {
            return id;
        }
        int mapped = remap.packet(phase, true, id);
        if (mapped < 0) {
            throw new JavaProtocolException("Clientbound packet 0x" + Integer.toHexString(id) + " in "
                    + phase + " does not exist in protocol " + protocol);
        }
        return mapped;
    }

    public int clientboundId(JavaConnectionPhase phase, String name) throws JavaProtocolException {
        int id = remap == null ? -1 : remap.named(phase, true, name);
        if (id < 0) {
            throw new JavaProtocolException("Clientbound packet " + name + " does not exist in protocol "
                    + protocol);
        }
        return id;
    }

    /**
     * A serverbound packet id as this release sent it, in 776's numbering, or {@code -1} for a
     * packet 776 has no id for. {@link #serverboundId} names the ones that need handling anyway.
     */
    public int serverboundTo776(JavaConnectionPhase phase, int id) {
        return remap == null ? id : remap.packet(phase, false, id);
    }

    /** This release's id for a serverbound packet named by its identifier, or {@code -1}. */
    public int serverboundId(JavaConnectionPhase phase, String name) {
        return remap == null ? -1 : remap.named(phase, false, name);
    }

    /** A 776 block state id as this release numbers it. */
    public int blockState(int state) {
        return remap == null ? state : remap.blockState(state);
    }

    /** How many block states this release has, which sizes the chunk format's global palette. */
    public int blockStateCount() {
        return remap == null ? V776_BLOCK_STATES : remap.blockStateCount;
    }

    /** 26.2's block state count, from its block report. */
    private static final int V776_BLOCK_STATES = 32_366;

    public int item(int id) {
        return map("minecraft:item", id);
    }

    /** An item id as this release sent it, in 776's numbering; {@code -1} for one 776 has not got. */
    public int itemTo776(int id) {
        return remap == null ? id : remap.inverse("minecraft:item", id);
    }

    public static final int CUSHION_ENTITY = 1 << 20;
    private static final int CUSHION_ENTITY_777 = 33;

    public boolean hasCushions() {
        return atLeast(PROTOCOL_777);
    }

    public int entityType(int id) {
        if (id == CUSHION_ENTITY && hasCushions()) {
            return CUSHION_ENTITY_777;
        }
        return map("minecraft:entity_type", id);
    }

    public int blockEntityType(int id) {
        return map("minecraft:block_entity_type", id);
    }

    /**
     * Any registry's 776 id as this release numbers it: a built-in registry by the client's own
     * numbering, a dynamic one by the position its catalog sent it at.
     */
    public int map(String registry, int id) {
        if (remap == null) {
            return id;
        }
        int[] table = remap.registries.get(registry);
        if (table == null || id < 0 || id >= table.length) {
            return id;
        }
        return table[id];
    }

    /** The renumbering table of one release against 776. */
    private static final class Remap {
        private final Map<String, int[]> packets = new HashMap<>();
        private final Map<String, Integer> packetNames = new HashMap<>();
        private final Map<String, Integer> registryNames = new HashMap<>();
        private final Map<String, int[]> registries = new HashMap<>();
        private final Map<String, int[]> inverses = new HashMap<>();
        private int[] runStart = new int[0];
        private int[] runTarget = new int[0];
        private int blockStateCount;

        int packet(JavaConnectionPhase phase, boolean clientbound, int id) {
            int[] table = packets.get(key(phase, clientbound));
            return table == null || id < 0 || id >= table.length ? -1 : table[id];
        }

        int named(JavaConnectionPhase phase, boolean clientbound, String name) {
            return packetNames.getOrDefault(key(phase, clientbound) + ' ' + name, -1);
        }

        int blockState(int state) {
            int run = Arrays.binarySearch(runStart, state);
            if (run < 0) {
                run = -run - 2;
            }
            if (run < 0) {
                return state;
            }
            int target = runTarget[run];
            // A state 776 has and this release dropped would be -1; none exists for 26.3, and air
            // is a better answer than a number the client would reject.
            return target < 0 ? 0 : target + (state - runStart[run]);
        }

        int inverse(String registry, int id) {
            int[] table = inverses.get(registry);
            return table == null || id < 0 || id >= table.length ? -1 : table[id];
        }

        private static String key(JavaConnectionPhase phase, boolean clientbound) {
            return phase.name() + (clientbound ? " C" : " S");
        }

        static Remap load(String resource, int protocol) throws JavaProtocolException {
            Remap remap = new Remap();
            Map<String, int[][]> packetRows = new HashMap<>();
            List<int[]> runs = new java.util.ArrayList<>();
            try (InputStream stream = JavaWireVersion.class.getResourceAsStream(resource)) {
                if (stream == null) {
                    throw new JavaProtocolException("Java wire renumbering " + resource + " is missing");
                }
                BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
                String line;
                String pendingRegistry = null;
                int lines = 0;
                boolean sawTo = false;
                while ((line = reader.readLine()) != null) {
                    if (++lines > MAX_LINES) {
                        throw new JavaProtocolException(resource + " is longer than " + MAX_LINES + " lines");
                    }
                    if (line.isEmpty() || line.charAt(0) == '#') {
                        continue;
                    }
                    String[] parts = line.split(" ");
                    switch (parts[0]) {
                        case "from" -> {
                            if (Integer.parseInt(parts[1]) != V776.protocol) {
                                throw new JavaProtocolException(resource + " does not renumber from 776");
                            }
                        }
                        case "to" -> {
                            if (Integer.parseInt(parts[1]) != protocol) {
                                throw new JavaProtocolException(resource + " is not for protocol " + protocol);
                            }
                            sawTo = true;
                        }
                        case "packet" -> {
                            JavaConnectionPhase phase = phase(parts[1]);
                            if (phase == null) {
                                continue;
                            }
                            boolean clientbound = parts[2].equals("clientbound");
                            int from = Integer.parseInt(parts[3]);
                            int to = Integer.parseInt(parts[4]);
                            String key = key(phase, clientbound);
                            if (to >= 0) {
                                remap.packetNames.put(key + ' ' + parts[5], to);
                            }
                            // Clientbound tables are indexed by 776's id; serverbound ones by this
                            // release's, because that is the number that arrives.
                            int index = clientbound ? from : to;
                            int value = clientbound ? to : from;
                            if (index >= 0) {
                                int[][] holder = packetRows.computeIfAbsent(key, ignored -> new int[][] {new int[0]});
                                if (index >= holder[0].length) {
                                    int[] grown = Arrays.copyOf(holder[0], index + 1);
                                    Arrays.fill(grown, holder[0].length, grown.length, -1);
                                    holder[0] = grown;
                                }
                                holder[0][index] = value;
                            }
                        }
                        case "registry" -> pendingRegistry = parts[1];
                        case "named" -> remap.registryNames.put(parts[1] + ' ' + parts[2], Integer.parseInt(parts[3]));
                        case "ids" -> {
                            if (pendingRegistry == null) {
                                throw new JavaProtocolException(resource + " has ids with no registry");
                            }
                            int[] table = new int[parts.length - 1];
                            int size = 0;
                            for (int index = 1; index < parts.length; index++) {
                                table[index - 1] = Integer.parseInt(parts[index]);
                                size = Math.max(size, table[index - 1] + 1);
                            }
                            int[] inverse = new int[size];
                            Arrays.fill(inverse, -1);
                            for (int index = 0; index < table.length; index++) {
                                if (table[index] >= 0) {
                                    inverse[table[index]] = index;
                                }
                            }
                            remap.registries.put(pendingRegistry, table);
                            remap.inverses.put(pendingRegistry, inverse);
                            pendingRegistry = null;
                        }
                        case "blockstates" -> remap.blockStateCount = Integer.parseInt(parts[2]);
                        case "run" -> runs.add(new int[] {
                                Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3])});
                        default -> throw new JavaProtocolException(resource + " has an unknown line: " + parts[0]);
                    }
                }
                if (!sawTo || remap.blockStateCount <= 0 || runs.isEmpty()) {
                    throw new JavaProtocolException(resource + " is incomplete");
                }
            } catch (IOException | NumberFormatException | ArrayIndexOutOfBoundsException exception) {
                throw new JavaProtocolException("Unable to read " + resource, exception);
            }
            packetRows.forEach((key, holder) -> remap.packets.put(key, holder[0]));
            remap.runStart = new int[runs.size()];
            remap.runTarget = new int[runs.size()];
            for (int index = 0; index < runs.size(); index++) {
                remap.runStart[index] = runs.get(index)[0];
                remap.runTarget[index] = runs.get(index)[1];
            }
            return remap;
        }

        private static JavaConnectionPhase phase(String state) {
            return switch (state) {
                case "handshake" -> JavaConnectionPhase.HANDSHAKE;
                case "status" -> JavaConnectionPhase.STATUS;
                case "login" -> JavaConnectionPhase.LOGIN;
                case "configuration" -> JavaConnectionPhase.CONFIGURATION;
                case "play" -> JavaConnectionPhase.PLAY;
                default -> null;
            };
        }
    }
}
