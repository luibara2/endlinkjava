/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * Builds the small NBT compounds a Java block entity carries.
 *
 * <p>Java's network NBT is big-endian and its root compound has no name, which is the one difference
 * from the little-endian, named form the Bedrock payload arrives in - so nothing read from a backend
 * can be forwarded as it stands. Only the handful of tag types block entity data actually uses are
 * here; a type this cannot write is a type nothing needs yet.
 */
final class JavaNbt {
    private static final int TAG_END = 0;
    private static final int TAG_BYTE = 1;
    private static final int TAG_INT = 3;
    private static final int TAG_STRING = 8;
    private static final int TAG_LIST = 9;
    private static final int TAG_COMPOUND = 10;

    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream(64);
    private final DataOutputStream body = new DataOutputStream(bytes);

    private JavaNbt() {
    }

    /** An empty compound, to be filled and then asked for its bytes. */
    static JavaNbt compound() {
        return new JavaNbt();
    }

    JavaNbt putByte(String name, int value) throws JavaProtocolException {
        return write(TAG_BYTE, name, () -> body.writeByte(value));
    }

    JavaNbt putInt(String name, int value) throws JavaProtocolException {
        return write(TAG_INT, name, () -> body.writeInt(value));
    }

    JavaNbt putString(String name, String value) throws JavaProtocolException {
        return write(TAG_STRING, name, () -> body.writeUTF(value));
    }

    JavaNbt putCompound(String name, JavaNbt value) throws JavaProtocolException {
        return write(TAG_COMPOUND, name, () -> {
            body.write(value.bytes.toByteArray());
            body.writeByte(TAG_END);
        });
    }

    /**
     * A list of strings. A Java text component may be written as a bare string, which is what every
     * line of a translated sign is, so this is all the list support block entity data needs.
     */
    JavaNbt putStringList(String name, List<String> values) throws JavaProtocolException {
        return write(TAG_LIST, name, () -> {
            body.writeByte(TAG_STRING);
            body.writeInt(values.size());
            for (String value : values) {
                body.writeUTF(value);
            }
        });
    }

    /** The compound as a whole network NBT root: an unnamed compound, ready to be sent. */
    JavaNbt putCompoundList(String name, List<JavaNbt> values) throws JavaProtocolException {
        return write(TAG_LIST, name, () -> {
            body.writeByte(values.isEmpty() ? TAG_END : TAG_COMPOUND);
            body.writeInt(values.size());
            for (JavaNbt value : values) {
                body.write(value.bytes.toByteArray());
                body.writeByte(TAG_END);
            }
        });
    }

    byte[] toBytes() throws JavaProtocolException {
        ByteArrayOutputStream root = new ByteArrayOutputStream(bytes.size() + 2);
        root.write(TAG_COMPOUND);
        root.writeBytes(bytes.toByteArray());
        root.write(TAG_END);
        return root.toByteArray();
    }

    private JavaNbt write(int type, String name, Entry entry) throws JavaProtocolException {
        try {
            body.writeByte(type);
            body.writeUTF(name);
            entry.write();
            body.flush();
        } catch (IOException exception) {
            throw new JavaProtocolException("Unable to encode block entity NBT", exception);
        }
        return this;
    }

    /** One tag payload, written after its type and name. */
    private interface Entry {
        void write() throws IOException;
    }
}
