/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

/**
 * The runtime id a backend gives a block state when it numbers blocks by hash.
 *
 * <p>A chunk carries runtime ids and nothing else. When {@code StartGamePacket.isBlockNetworkIdsHashed()}
 * is set - which it is on every backend seen here - that id is not an index into a palette anyone
 * holds: it is a hash of the block state itself. So a block the mapping has never heard of, which is
 * every custom block a server defines, cannot be named from a chunk at all. It can only be named the
 * other way round: take the definition the backend declared in Start Game, build every state it
 * allows, hash each one, and look the chunk's id up in what comes out.
 *
 * <p><b>What the hash is, and how that was settled.</b> The state is written as plain little-endian
 * NBT - not the network form with its VarInts - as an unnamed root compound holding two entries: the
 * identifier under {@code name}, and the state values under {@code states}, <em>sorted by state
 * name</em>. Those bytes are then run through 32-bit FNV-1a and the result is read as a signed int.
 * There is no {@code version} field and no other entry.
 *
 * <p>None of that was assumed. The hub logs every runtime id it sends that this side cannot resolve,
 * and its behaviour packs declare every custom block it has, so the two are an oracle for each
 * other: 202 block definitions expand to 2,206 states, and hashing those under this rule accounts
 * for 297 of the 308 unresolved ids one session produced, with no two states colliding. Every other
 * combination tried - FNV-1, the 64-bit variants truncated, big-endian NBT, the VarInt network form,
 * a {@code version} entry, the states left in declaration order - explained either none of them or,
 * for declaration order, only the 90 that belong to blocks with fewer than two states, where sorting
 * changes nothing. The eleven left over are vanilla states this side does not resolve for an
 * unrelated reason.
 *
 * <p>The identifiers are learned from the backend at run time and nothing about any server's content
 * is written down here.
 */
final class BedrockBlockHash {
    /** FNV-1a's 32-bit offset basis. */
    private static final int OFFSET_BASIS = 0x811c9dc5;
    /** FNV-1a's 32-bit prime. */
    private static final int PRIME = 0x01000193;

    private static final int TAG_END = 0;
    private static final int TAG_BYTE = 1;
    private static final int TAG_INT = 3;
    private static final int TAG_STRING = 8;
    private static final int TAG_COMPOUND = 10;

    /** How long a state name or value may be before the definition is refused as implausible. */
    private static final int MAX_TEXT_BYTES = 1_024;

    private BedrockBlockHash() {
    }

    /**
     * The runtime id for one block state.
     *
     * @param identifier the block's namespaced identifier, as the backend declared it
     * @param states     its state values by state name; each value must be an {@link Integer}, a
     *                   {@link Byte}, a {@link Boolean} or a {@link String}, which is every type a
     *                   Bedrock block state has. The map's own order is ignored - the hash sorts.
     * @throws IllegalArgumentException when a value is of a type a block state cannot hold, or a
     *                                  name or value is longer than the wire could carry
     */
    static int of(String identifier, Map<String, Object> states) {
        if (identifier == null || identifier.isEmpty()) {
            throw new IllegalArgumentException("a block state has no identifier");
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(64 + identifier.length());
        writeByte(bytes, TAG_COMPOUND);
        writeString(bytes, "");            // the root compound is unnamed
        writeByte(bytes, TAG_STRING);
        writeString(bytes, "name");
        writeString(bytes, identifier);
        writeByte(bytes, TAG_COMPOUND);
        writeString(bytes, "states");
        // Sorted, always. Two servers can declare the same states in different orders and a chunk
        // from either has to resolve; the backend hashes the sorted form and so does this.
        for (Map.Entry<String, Object> state : new TreeMap<>(states).entrySet()) {
            writeState(bytes, state.getKey(), state.getValue());
        }
        writeByte(bytes, TAG_END);         // end of states
        writeByte(bytes, TAG_END);         // end of the root
        return fnv1a(bytes.toByteArray());
    }

    /** 32-bit FNV-1a: the value is exclusive-ored in first and multiplied after. */
    static int fnv1a(byte[] data) {
        int hash = OFFSET_BASIS;
        for (byte value : data) {
            hash ^= value & 0xff;
            hash *= PRIME;
        }
        return hash;
    }

    private static void writeState(ByteArrayOutputStream bytes, String name, Object value) {
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException("a block state value has no name");
        }
        if (value instanceof Integer number) {
            writeByte(bytes, TAG_INT);
            writeString(bytes, name);
            writeIntLe(bytes, number);
        } else if (value instanceof Byte number) {
            writeByte(bytes, TAG_BYTE);
            writeString(bytes, name);
            writeByte(bytes, number);
        } else if (value instanceof Boolean flag) {
            // Bedrock writes a boolean state as a byte, which is what its own definition carries.
            writeByte(bytes, TAG_BYTE);
            writeString(bytes, name);
            writeByte(bytes, flag ? 1 : 0);
        } else if (value instanceof String text) {
            writeByte(bytes, TAG_STRING);
            writeString(bytes, name);
            writeString(bytes, text);
        } else {
            throw new IllegalArgumentException("block state " + name + " holds "
                    + (value == null ? "nothing" : value.getClass().getName())
                    + ", which is not a value a block state can hold");
        }
    }

    private static void writeByte(ByteArrayOutputStream bytes, int value) {
        bytes.write(value & 0xff);
    }

    /** A little-endian NBT string: an unsigned 16-bit length and then the UTF-8 bytes. */
    private static void writeString(ByteArrayOutputStream bytes, String text) {
        byte[] encoded = text.getBytes(StandardCharsets.UTF_8);
        if (encoded.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("a block state name or value is "
                    + encoded.length + " bytes, over the " + MAX_TEXT_BYTES + " allowed");
        }
        writeByte(bytes, encoded.length);
        writeByte(bytes, encoded.length >> 8);
        bytes.write(encoded, 0, encoded.length);
    }

    private static void writeIntLe(ByteArrayOutputStream bytes, int value) {
        writeByte(bytes, value);
        writeByte(bytes, value >> 8);
        writeByte(bytes, value >> 16);
        writeByte(bytes, value >> 24);
    }
}
