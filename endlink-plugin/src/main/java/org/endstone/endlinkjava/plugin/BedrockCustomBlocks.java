/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.BlockPropertyData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The blocks a backend defines for itself, named by the runtime id its chunks carry.
 *
 * <p>Start Game declares every custom block a server has: its identifier and the states it allows.
 * Nothing on this side read that, so a chunk full of a server's own blocks arrived as a chunk full
 * of unresolvable ids and was drawn as air - the whole of a hub plaza, in the case this was built
 * against.
 *
 * <p>The declaration is not a palette and does not carry ids. What joins it to a chunk is
 * {@link BedrockBlockHash}: expand each definition into every state it allows, hash each state the
 * way the backend does, and the result is the id a chunk will use for it. That is the only route -
 * the ids in a chunk are hashes and a hash does not run backwards.
 *
 * <p>Everything here is learned from the backend at run time. No identifier of any server's content
 * is written down in this project, which is what makes this work for a backend nobody here has seen.
 */
final class BedrockCustomBlocks {
    /**
     * How many states one definition may expand to before it is skipped.
     *
     * <p>A definition's states multiply, and the numbers come off the wire. A block with six states
     * of sixteen values each is sixteen million, which is not a block anyone built - it is either a
     * malformed declaration or one this cannot afford to hold, and either way the block is better
     * named by its identifier alone than allowed to exhaust the heap.
     */
    private static final int MAX_STATES_PER_BLOCK = 4_096;

    /** How many states in total, across every definition, are held. */
    private static final int MAX_STATES = 262_144;

    /** How many definitions one backend may declare. */
    private static final int MAX_DEFINITIONS = 8_192;

    /** How many values one state may take. */
    private static final int MAX_VALUES_PER_STATE = 256;

    /** The empty set, for a backend that declares no custom block at all. */
    static final BedrockCustomBlocks NONE =
            new BedrockCustomBlocks(Map.of(), Set.of(), 0, 0, List.of());

    /** One custom block state, in the terms the backend declared it. */
    record CustomBlock(String identifier, Map<String, Object> states) {
        CustomBlock {
            states = Map.copyOf(states);
        }

        /** {@code identifier[state=value,...]}, for a log line and for a mapping file to key on. */
        String describe() {
            if (states.isEmpty()) {
                return identifier;
            }
            StringBuilder text = new StringBuilder(identifier).append('[');
            boolean first = true;
            for (Map.Entry<String, Object> state : new TreeMap<>(states).entrySet()) {
                if (!first) {
                    text.append(',');
                }
                first = false;
                text.append(state.getKey()).append('=').append(state.getValue());
            }
            return text.append(']').toString();
        }
    }

    private final Map<Integer, CustomBlock> byRuntimeId;
    private final Set<String> identifiers;
    private final int declared;
    private final int skipped;
    private final List<String> notes;

    private BedrockCustomBlocks(
            Map<Integer, CustomBlock> byRuntimeId,
            Set<String> identifiers,
            int declared,
            int skipped,
            List<String> notes) {
        this.byRuntimeId = byRuntimeId;
        this.identifiers = identifiers;
        this.declared = declared;
        this.skipped = skipped;
        this.notes = notes;
    }

    /**
     * Reads a backend's block declarations.
     *
     * <p>A definition this cannot read costs that one block and nothing else: it is counted, its
     * shape is noted for the log, and the rest are still expanded. A backend that declares something
     * unexpected must not be able to cost a player their world.
     */
    static BedrockCustomBlocks learn(List<BlockPropertyData> definitions) {
        if (definitions == null || definitions.isEmpty()) {
            return NONE;
        }
        Map<Integer, CustomBlock> byRuntimeId = new HashMap<>();
        Set<String> identifiers = new LinkedHashSet<>();
        List<String> notes = new ArrayList<>();
        int declared = 0;
        int skipped = 0;
        for (BlockPropertyData definition : definitions) {
            if (declared >= MAX_DEFINITIONS || byRuntimeId.size() >= MAX_STATES) {
                skipped++;
                continue;
            }
            String identifier = definition == null ? null : definition.getName();
            if (identifier == null || identifier.isEmpty()) {
                skipped++;
                continue;
            }
            declared++;
            identifiers.add(identifier);
            List<Map.Entry<String, List<Object>>> states =
                    readStateDefinitions(definition.getProperties(), identifier, notes);
            if (states == null) {
                skipped++;
                continue;
            }
            long total = 1;
            for (Map.Entry<String, List<Object>> state : states) {
                total *= state.getValue().size();
                if (total > MAX_STATES_PER_BLOCK) {
                    break;
                }
            }
            if (total > MAX_STATES_PER_BLOCK) {
                note(notes, identifier + " allows " + total + " states, over the "
                        + MAX_STATES_PER_BLOCK + " one block may hold");
                skipped++;
                continue;
            }
            expand(identifier, states, byRuntimeId);
        }
        return new BedrockCustomBlocks(
                Map.copyOf(byRuntimeId), Set.copyOf(identifiers), declared, skipped,
                List.copyOf(notes));
    }

    /**
     * The state definitions of one block, or null when the declaration could not be read.
     *
     * <p>A block with no states at all is a real and common case - most decorative blocks have none -
     * and comes back as an empty list rather than null. Only a declaration whose shape is not the one
     * a backend sends is refused, and the shape it did have goes into the notes so the next backend
     * that surprises this is one log line away rather than one deploy away.
     */
    private static List<Map.Entry<String, List<Object>>> readStateDefinitions(
            NbtMap properties, String identifier, List<String> notes) {
        if (properties == null) {
            return List.of();
        }
        Object declared = properties.get("properties");
        if (declared == null) {
            // A block with no states of its own. Its single state is the identifier alone.
            return List.of();
        }
        if (!(declared instanceof List<?> entries)) {
            note(notes, identifier + " declares its states as "
                    + declared.getClass().getSimpleName() + ", not a list; keys="
                    + properties.keySet());
            return null;
        }
        List<Map.Entry<String, List<Object>>> states = new ArrayList<>(entries.size());
        for (Object entry : entries) {
            if (!(entry instanceof NbtMap state)) {
                note(notes, identifier + " has a state declaration that is not a compound");
                return null;
            }
            String name = state.getString("name", null);
            Object values = state.get("enum");
            if (name == null || name.isEmpty() || !(values instanceof List<?> allowed)) {
                note(notes, identifier + " has a state whose name or values are missing; keys="
                        + state.keySet());
                return null;
            }
            if (allowed.isEmpty() || allowed.size() > MAX_VALUES_PER_STATE) {
                note(notes, identifier + " state " + name + " allows " + allowed.size() + " values");
                return null;
            }
            List<Object> canonical = new ArrayList<>(allowed.size());
            for (Object value : allowed) {
                if (value instanceof Integer || value instanceof Byte || value instanceof String) {
                    canonical.add(value);
                } else if (value instanceof Boolean flag) {
                    canonical.add((byte) (flag ? 1 : 0));
                } else {
                    note(notes, identifier + " state " + name + " holds a "
                            + (value == null ? "null" : value.getClass().getSimpleName()));
                    return null;
                }
            }
            states.add(Map.entry(name, canonical));
        }
        return states;
    }

    /** Every combination of every state, hashed into the ids a chunk will name them by. */
    private static void expand(
            String identifier,
            List<Map.Entry<String, List<Object>>> states,
            Map<Integer, CustomBlock> byRuntimeId) {
        int total = 1;
        for (Map.Entry<String, List<Object>> state : states) {
            total *= state.getValue().size();
        }
        for (int combination = 0; combination < total; combination++) {
            Map<String, Object> values = new LinkedHashMap<>();
            int remaining = combination;
            for (Map.Entry<String, List<Object>> state : states) {
                List<Object> allowed = state.getValue();
                values.put(state.getKey(), allowed.get(remaining % allowed.size()));
                remaining /= allowed.size();
            }
            int runtimeId;
            try {
                runtimeId = BedrockBlockHash.of(identifier, values);
            } catch (IllegalArgumentException exception) {
                return;
            }
            // First declaration wins. Two states hashing the same is a collision this cannot resolve
            // and keeping the first is at least stable across sessions.
            byRuntimeId.putIfAbsent(runtimeId, new CustomBlock(identifier, values));
        }
    }

    private static void note(List<String> notes, String detail) {
        if (notes.size() < 16) {
            notes.add(detail);
        }
    }

    /** The block a chunk's runtime id names, or null when no declaration accounts for it. */
    CustomBlock byRuntimeId(int runtimeId) {
        return byRuntimeId.get(runtimeId);
    }

    /** Whether this backend declared any custom block at all. */
    boolean isEmpty() {
        return byRuntimeId.isEmpty();
    }

    /** Every custom block identifier the backend declared, in declaration order. */
    Set<String> identifiers() {
        return identifiers;
    }

    /** How many block definitions the backend declared. */
    int declared() {
        return declared;
    }

    /** How many of those could not be expanded, and so cannot be named from a chunk. */
    int skipped() {
        return skipped;
    }

    /** How many states in total are known, which is how many chunk ids this can answer. */
    int stateCount() {
        return byRuntimeId.size();
    }

    /** What was unreadable about the declarations that were skipped, bounded, for the log. */
    List<String> notes() {
        return notes;
    }
}
