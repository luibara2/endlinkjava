package org.endstone.endlinkjava.transport;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** Bounded writer for Java packet IDs and payload fields. */
public final class JavaPacketWriter {
    private static final int DEFAULT_INITIAL_CAPACITY = 64;

    private static final int LARGEST_KEPT_BUFFER = 1 << 20;

    private int maxBytes;
    private byte[] data;
    private int size;

    public JavaPacketWriter(int maxBytes) {
        if (maxBytes < 1) {
            throw new IllegalArgumentException("maxBytes must be positive");
        }
        this.maxBytes = maxBytes;
        this.data = new byte[Math.min(DEFAULT_INITIAL_CAPACITY, maxBytes)];
    }

    public int size() {
        return size;
    }

    public JavaPacketWriter reset(int maxBytes) {
        if (maxBytes < 1) {
            throw new IllegalArgumentException("maxBytes must be positive");
        }
        this.maxBytes = maxBytes;
        if (data.length > Math.min(maxBytes, LARGEST_KEPT_BUFFER)) {
            data = new byte[Math.min(DEFAULT_INITIAL_CAPACITY, maxBytes)];
        }
        size = 0;
        return this;
    }

    public JavaPacketWriter writeByte(int value) throws JavaProtocolException {
        ensureCapacity(1);
        data[size++] = (byte) value;
        return this;
    }

    public JavaPacketWriter writeBoolean(boolean value) throws JavaProtocolException {
        return writeByte(value ? 1 : 0);
    }

    public JavaPacketWriter writeShort(int value) throws JavaProtocolException {
        ensureCapacity(2);
        data[size++] = (byte) (value >>> 8);
        data[size++] = (byte) value;
        return this;
    }

    public JavaPacketWriter writeInt(int value) throws JavaProtocolException {
        ensureCapacity(4);
        data[size++] = (byte) (value >>> 24);
        data[size++] = (byte) (value >>> 16);
        data[size++] = (byte) (value >>> 8);
        data[size++] = (byte) value;
        return this;
    }

    public JavaPacketWriter writeLong(long value) throws JavaProtocolException {
        ensureCapacity(8);
        for (int shift = 56; shift >= 0; shift -= 8) {
            data[size++] = (byte) (value >>> shift);
        }
        return this;
    }

    public JavaPacketWriter writeFloat(float value) throws JavaProtocolException {
        return writeInt(Float.floatToRawIntBits(value));
    }

    public JavaPacketWriter writeDouble(double value) throws JavaProtocolException {
        return writeLong(Double.doubleToRawLongBits(value));
    }

    public JavaPacketWriter writeVarInt(int value) throws JavaProtocolException {
        do {
            int next = value & 0x7f;
            value >>>= 7;
            if (value != 0) {
                next |= 0x80;
            }
            writeByte(next);
        } while (value != 0);
        return this;
    }

    public JavaPacketWriter writeVarLong(long value) throws JavaProtocolException {
        do {
            int next = (int) value & 0x7f;
            value >>>= 7;
            if (value != 0) {
                next |= 0x80;
            }
            writeByte(next);
        } while (value != 0);
        return this;
    }

    public JavaPacketWriter writeString(String value, int maxCharacters) throws JavaProtocolException {
        Objects.requireNonNull(value, "value");
        if (maxCharacters < 0) {
            throw new IllegalArgumentException("maxCharacters cannot be negative");
        }
        if (value.length() > maxCharacters) {
            throw new JavaProtocolException("String character length exceeds its limit");
        }
        final ByteBuffer encoded;
        try {
            encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(value));
        } catch (CharacterCodingException exception) {
            throw new JavaProtocolException("String contains malformed UTF-16", exception);
        }
        if (encoded.remaining() > (long) maxCharacters * 3L) {
            throw new JavaProtocolException("String byte length exceeds its limit");
        }
        byte[] bytes = new byte[encoded.remaining()];
        encoded.get(bytes);
        return writeVarInt(bytes.length).writeBytes(bytes);
    }

    public JavaPacketWriter writeByteArray(byte[] value, int maxLength) throws JavaProtocolException {
        Objects.requireNonNull(value, "value");
        if (maxLength < 0) {
            throw new IllegalArgumentException("maxLength cannot be negative");
        }
        if (value.length > maxLength) {
            throw new JavaProtocolException("Byte array length exceeds its limit");
        }
        return writeVarInt(value.length).writeBytes(value);
    }

    public JavaPacketWriter writeBytes(byte[] value) throws JavaProtocolException {
        Objects.requireNonNull(value, "value");
        ensureCapacity(value.length);
        System.arraycopy(value, 0, data, size, value.length);
        size += value.length;
        return this;
    }

    public JavaPacketWriter writePrefixed(JavaPacketWriter value) throws JavaProtocolException {
        Objects.requireNonNull(value, "value");
        if (value == this) {
            throw new IllegalArgumentException("A writer cannot be written into itself");
        }
        writeVarInt(value.size);
        ensureCapacity(value.size);
        System.arraycopy(value.data, 0, data, size, value.size);
        size += value.size;
        return this;
    }

    public JavaPacketWriter writeUuid(UUID value) throws JavaProtocolException {
        Objects.requireNonNull(value, "value");
        return writeLong(value.getMostSignificantBits()).writeLong(value.getLeastSignificantBits());
    }

    public byte[] toByteArray() {
        return Arrays.copyOf(data, size);
    }

    static int varIntSize(int value) {
        if (value < 0) {
            return 5;
        }
        int bytes = 1;
        while ((value & ~0x7f) != 0) {
            value >>>= 7;
            bytes++;
        }
        return bytes;
    }

    static int varLongSize(long value) {
        if (value < 0) {
            return 10;
        }
        int bytes = 1;
        while ((value & ~0x7fL) != 0) {
            value >>>= 7;
            bytes++;
        }
        return bytes;
    }

    private void ensureCapacity(int additionalBytes) throws JavaProtocolException {
        if (additionalBytes < 0 || additionalBytes > maxBytes - size) {
            throw new JavaProtocolException("Encoded packet exceeds " + maxBytes + " bytes");
        }
        int required = size + additionalBytes;
        if (required <= data.length) {
            return;
        }
        int grown = Math.max(required, Math.min(maxBytes, data.length << 1));
        data = Arrays.copyOf(data, grown);
    }
}
