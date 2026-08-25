package org.endstone.endlinkjava.transport;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** Strict, allocation-bounded reader for one already-framed Java packet payload. */
public final class JavaPacketReader {
    private final byte[] data;
    private int index;

    /**
     * Wraps a connection-owned packet array. The caller must not mutate it while this reader exists.
     */
    public JavaPacketReader(byte[] data) {
        this.data = Objects.requireNonNull(data, "data");
    }

    public int position() {
        return index;
    }

    public int remaining() {
        return data.length - index;
    }

    public boolean hasRemaining() {
        return index < data.length;
    }

    public byte readByte() throws JavaProtocolException {
        require(1);
        return data[index++];
    }

    public int readUnsignedByte() throws JavaProtocolException {
        return readByte() & 0xff;
    }

    public boolean readBoolean() throws JavaProtocolException {
        int value = readUnsignedByte();
        if (value > 1) {
            throw error("Boolean must be encoded as 0 or 1");
        }
        return value == 1;
    }

    public short readShort() throws JavaProtocolException {
        return (short) readUnsignedShort();
    }

    public int readUnsignedShort() throws JavaProtocolException {
        require(2);
        int value = (data[index] & 0xff) << 8 | data[index + 1] & 0xff;
        index += 2;
        return value;
    }

    public int readInt() throws JavaProtocolException {
        require(4);
        int value = (data[index] & 0xff) << 24
                | (data[index + 1] & 0xff) << 16
                | (data[index + 2] & 0xff) << 8
                | data[index + 3] & 0xff;
        index += 4;
        return value;
    }

    public long readLong() throws JavaProtocolException {
        require(8);
        long value = 0;
        for (int offset = 0; offset < 8; offset++) {
            value = value << 8 | data[index + offset] & 0xffL;
        }
        index += 8;
        return value;
    }

    public float readFloat() throws JavaProtocolException {
        return Float.intBitsToFloat(readInt());
    }

    public double readDouble() throws JavaProtocolException {
        return Double.longBitsToDouble(readLong());
    }

    public int readVarInt() throws JavaProtocolException {
        int value = 0;
        for (int byteIndex = 0; byteIndex < 5; byteIndex++) {
            int current = readUnsignedByte();
            int payload = current & 0x7f;
            if (byteIndex == 4 && (payload & 0x70) != 0) {
                throw error("VarInt exceeds 32 bits");
            }
            value |= payload << (byteIndex * 7);
            if ((current & 0x80) == 0) {
                if (JavaPacketWriter.varIntSize(value) != byteIndex + 1) {
                    throw error("VarInt is not minimally encoded");
                }
                return value;
            }
        }
        throw error("VarInt exceeds 5 bytes");
    }

    public long readVarLong() throws JavaProtocolException {
        long value = 0;
        for (int byteIndex = 0; byteIndex < 10; byteIndex++) {
            int current = readUnsignedByte();
            int payload = current & 0x7f;
            if (byteIndex == 9 && (payload & 0x7e) != 0) {
                throw error("VarLong exceeds 64 bits");
            }
            value |= (long) payload << (byteIndex * 7);
            if ((current & 0x80) == 0) {
                if (JavaPacketWriter.varLongSize(value) != byteIndex + 1) {
                    throw error("VarLong is not minimally encoded");
                }
                return value;
            }
        }
        throw error("VarLong exceeds 10 bytes");
    }

    public String readString(int maxCharacters) throws JavaProtocolException {
        if (maxCharacters < 0) {
            throw new IllegalArgumentException("maxCharacters cannot be negative");
        }
        long permittedBytes = (long) maxCharacters * 3L;
        int byteLength = readVarInt();
        if (byteLength < 0 || byteLength > permittedBytes) {
            throw error("String byte length exceeds its limit");
        }
        byte[] encoded = readBytes(byteLength);
        final String value;
        try {
            value = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(encoded))
                    .toString();
        } catch (CharacterCodingException exception) {
            throw new JavaProtocolException("Malformed UTF-8 string at byte " + (index - byteLength), exception);
        }
        if (value.length() > maxCharacters) {
            throw error("String character length exceeds its limit");
        }
        return value;
    }

    public byte[] readByteArray(int maxLength) throws JavaProtocolException {
        if (maxLength < 0) {
            throw new IllegalArgumentException("maxLength cannot be negative");
        }
        int length = readVarInt();
        if (length < 0 || length > maxLength) {
            throw error("Byte array length exceeds its limit");
        }
        return readBytes(length);
    }

    public byte[] readBytes(int length) throws JavaProtocolException {
        if (length < 0) {
            throw new IllegalArgumentException("length cannot be negative");
        }
        require(length);
        byte[] value = Arrays.copyOfRange(data, index, index + length);
        index += length;
        return value;
    }

    public byte[] readRemaining() {
        byte[] value = Arrays.copyOfRange(data, index, data.length);
        index = data.length;
        return value;
    }

    public UUID readUuid() throws JavaProtocolException {
        return new UUID(readLong(), readLong());
    }

    public void requireFullyRead() throws JavaProtocolException {
        if (hasRemaining()) {
            throw error("Packet has " + remaining() + " trailing bytes");
        }
    }

    private void require(int length) throws JavaProtocolException {
        if (length > remaining()) {
            throw error("Packet ended with " + length + " bytes required");
        }
    }

    private JavaProtocolException error(String message) {
        return new JavaProtocolException(message + " at byte " + index);
    }
}
