/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.transport;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.Objects;
import javax.crypto.Cipher;

/**
 * Blocking, allocation-bounded packet framing over an existing Java TCP byte stream.
 *
 * <p>This object never buffers past the current outer frame and never closes either supplied
 * stream. Reads and writes may run concurrently. Writes are serialized, while configuration
 * transitions wait for both directions to be between packets.</p>
 */
public final class JavaPacketStream {
    private static final int MAX_VAR_INT_BYTES = 5;
    private static final int CIPHER_BLOCK_BYTES = 16;
    private static final int READ_CHUNK_BYTES = 8_192;

    private final InputStream input;
    private final OutputStream output;
    private final Object readLock = new Object();
    private final Object writeLock = new Object();
    private final byte[] encryptedReadBuffer = new byte[READ_CHUNK_BYTES];
    private final JavaPacketCapture capture = JavaPacketCapture.open();

    private JavaCompression compression;
    private Cipher decryptCipher;
    private Cipher encryptCipher;
    private boolean compressionConfigured;
    private boolean encryptionConfigured;
    private boolean readPoisoned;
    private boolean writePoisoned;

    /**
     * Creates a packet stream without taking ownership of either byte stream.
     *
     * @param input raw inbound TCP stream
     * @param output raw outbound TCP stream
     */
    public JavaPacketStream(InputStream input, OutputStream output) {
        this.input = Objects.requireNonNull(input, "input");
        this.output = Objects.requireNonNull(output, "output");
    }

    /**
     * Reads exactly one outer frame and returns its packet ID plus payload.
     *
     * @param maxFrameBytes current maximum outer-frame payload length
     * @param admission connection-scoped admission checked before frame allocation
     * @return one decoded packet, or {@code null} only when EOF occurs before any length byte
     * @throws IOException if the peer frame is invalid or the underlying stream fails
     */
    public byte[] readPacket(int maxFrameBytes, JavaFrameDecoder.FrameAdmission admission)
            throws IOException {
        requireFrameLimit(maxFrameBytes);
        Objects.requireNonNull(admission, "admission");
        synchronized (readLock) {
            if (readPoisoned) {
                throw new JavaProtocolException("Packet stream read side is poisoned after an earlier failure");
            }
            try {
                int declaredLength = readFrameLength(maxFrameBytes, admission);
                if (declaredLength < 0) {
                    return null;
                }

                // Admission has already accepted this exact declaration before the frame allocation.
                byte[] frame = new byte[declaredLength];
                int offset = 0;
                while (offset < frame.length) {
                    int count = readPlainBytes(frame, offset, frame.length - offset);
                    if (count < 0) {
                        throw new JavaProtocolException("Connection ended in the middle of a frame payload");
                    }
                    offset += count;
                }

                JavaCompression currentCompression = compression;
                byte[] packet = currentCompression == null ? frame : currentCompression.decode(frame, admission);
                if (capture != null) {
                    capture.record('S', packet);
                }
                return packet;
            } catch (IOException exception) {
                readPoisoned = true;
                throw exception;
            }
        }
    }

    /**
     * Encodes and writes one packet atomically with respect to other writers, then flushes it.
     *
     * @param packetData packet ID plus payload
     * @param maxFrameBytes current maximum outer-frame payload length
     * @throws IOException if encoding or the underlying stream fails
     */
    public void writePacket(byte[] packetData, int maxFrameBytes) throws IOException {
        Objects.requireNonNull(packetData, "packetData");
        requireFrameLimit(maxFrameBytes);
        synchronized (writeLock) {
            if (writePoisoned) {
                throw new JavaProtocolException("Packet stream write side is poisoned after an earlier failure");
            }
            JavaCompression currentCompression = compression;
            byte[] frame = currentCompression == null
                    ? JavaFrames.encode(packetData, maxFrameBytes)
                    : currentCompression.encodeFrame(packetData);
            validateEncodedFrame(frame, maxFrameBytes);
            if (capture != null) {
                capture.record('C', packetData);
            }

            try {
                if (encryptCipher == null) {
                    output.write(frame);
                } else {
                    byte[] encrypted = updateCipher(encryptCipher, frame, 0, frame.length);
                    output.write(encrypted);
                }
                output.flush();
            } catch (IOException exception) {
                writePoisoned = true;
                throw exception;
            }
        }
    }

    public void writePackets(java.util.List<byte[]> batch, int maxFrameBytes) throws IOException {
        Objects.requireNonNull(batch, "batch");
        requireFrameLimit(maxFrameBytes);
        synchronized (writeLock) {
            if (writePoisoned) {
                throw new JavaProtocolException("Packet stream write side is poisoned after an earlier failure");
            }
            java.io.ByteArrayOutputStream frames = new java.io.ByteArrayOutputStream(8_192);
            for (byte[] packetData : batch) {
                byte[] frame = compression == null
                        ? JavaFrames.encode(packetData, maxFrameBytes)
                        : compression.encodeFrame(packetData);
                validateEncodedFrame(frame, maxFrameBytes);
                if (capture != null) {
                    capture.record('C', packetData);
                }
                frames.write(frame, 0, frame.length);
            }
            byte[] bytes = frames.toByteArray();
            try {
                output.write(encryptCipher == null ? bytes : updateCipher(encryptCipher, bytes, 0, bytes.length));
                output.flush();
            } catch (IOException exception) {
                writePoisoned = true;
                throw exception;
            }
        }
    }

    /**
     * Enables Java packet compression once, at a packet boundary.
     *
     * <p>The Set Compression packet itself must be written before this method is called.</p>
     *
     * @param compression immutable compression policy for both directions
     */
    public void enableCompression(JavaCompression compression) {
        Objects.requireNonNull(compression, "compression");
        synchronized (readLock) {
            synchronized (writeLock) {
                if (compressionConfigured) {
                    throw new IllegalStateException("Java packet compression was already configured");
                }
                this.compression = compression;
                compressionConfigured = true;
            }
        }
    }

    /**
     * Enables an already initialized AES/CFB8/NoPadding cipher pair once, at a packet boundary.
     *
     * <p>The caller transfers exclusive use of the stateful ciphers to this stream. The first
     * cipher decrypts inbound bytes and the second encrypts outbound bytes. The underlying streams
     * remain caller-owned.</p>
     *
     * @param decryptCipher fresh, initialized inbound cipher
     * @param encryptCipher fresh, initialized outbound cipher
     */
    public void enableEncryption(Cipher decryptCipher, Cipher encryptCipher) {
        requireStreamCipher(decryptCipher, "decryptCipher");
        requireStreamCipher(encryptCipher, "encryptCipher");
        if (decryptCipher == encryptCipher) {
            throw new IllegalArgumentException("inbound and outbound encryption require distinct cipher instances");
        }
        synchronized (readLock) {
            synchronized (writeLock) {
                if (encryptionConfigured) {
                    throw new IllegalStateException("Java stream encryption was already configured");
                }
                this.decryptCipher = decryptCipher;
                this.encryptCipher = encryptCipher;
                encryptionConfigured = true;
            }
        }
    }

    /**
     * Records every packet of every stream opened from now on into {@code directory}, one file per
     * stream, or stops doing so for {@code null}. A diagnostic for checking the wire against the
     * official client's codecs; see {@link JavaPacketCapture}. Streams already open are unaffected.
     */
    public static void captureTo(java.nio.file.Path directory) {
        JavaPacketCapture.configure(directory);
    }

    /** Returns whether the one-time compression transition has occurred. */
    public boolean compressionEnabled() {
        synchronized (readLock) {
            return compressionConfigured;
        }
    }

    /** Returns whether the one-time encryption transition has occurred. */
    public boolean encryptionEnabled() {
        synchronized (readLock) {
            return encryptionConfigured;
        }
    }

    private int readFrameLength(int maxFrameBytes, JavaFrameDecoder.FrameAdmission admission)
            throws IOException {
        int value = 0;
        for (int byteIndex = 0; byteIndex < MAX_VAR_INT_BYTES; byteIndex++) {
            int current = readPlainByte();
            if (current < 0) {
                if (byteIndex == 0) {
                    return -1;
                }
                throw new JavaProtocolException("Connection ended in the middle of a frame length");
            }

            int payload = current & 0x7f;
            if (byteIndex == 4 && (payload & 0x70) != 0) {
                throw new JavaProtocolException("Frame length VarInt exceeds 32 bits");
            }
            value |= payload << (byteIndex * 7);
            if ((current & 0x80) == 0) {
                if (JavaPacketWriter.varIntSize(value) != byteIndex + 1) {
                    throw new JavaProtocolException("Frame length VarInt is not minimally encoded");
                }
                if (value < 1 || value > maxFrameBytes) {
                    throw new JavaProtocolException(
                            "Frame length must be between 1 and " + maxFrameBytes);
                }
                if (!admission.allow(value)) {
                    throw new JavaProtocolException("Connection frame-rate or byte-rate limit exceeded");
                }
                return value;
            }
        }
        throw new JavaProtocolException("Frame length VarInt exceeds 5 bytes");
    }

    private int readPlainByte() throws IOException {
        int current = input.read();
        if (current < 0 || decryptCipher == null) {
            return current;
        }
        byte[] decrypted = updateCipher(decryptCipher, new byte[] {(byte) current}, 0, 1);
        return decrypted[0] & 0xff;
    }

    private int readPlainBytes(byte[] destination, int offset, int length) throws IOException {
        if (decryptCipher == null) {
            int count = input.read(destination, offset, length);
            if (count != 0) {
                return count;
            }
            int single = input.read();
            if (single < 0) {
                return -1;
            }
            destination[offset] = (byte) single;
            return 1;
        }

        int requested = Math.min(length, encryptedReadBuffer.length);
        int count = input.read(encryptedReadBuffer, 0, requested);
        if (count == 0) {
            int single = input.read();
            if (single < 0) {
                return -1;
            }
            encryptedReadBuffer[0] = (byte) single;
            count = 1;
        } else if (count < 0) {
            return -1;
        }
        byte[] decrypted = updateCipher(decryptCipher, encryptedReadBuffer, 0, count);
        System.arraycopy(decrypted, 0, destination, offset, count);
        return count;
    }

    private static byte[] updateCipher(Cipher cipher, byte[] input, int offset, int length)
            throws JavaProtocolException {
        final byte[] output;
        try {
            output = cipher.update(input, offset, length);
        } catch (IllegalStateException exception) {
            throw new JavaProtocolException("AES stream cipher was not initialized", exception);
        }
        if (output == null || output.length != length) {
            throw new JavaProtocolException("AES CFB8 cipher did not preserve the byte-stream length");
        }
        return output;
    }

    private static void validateEncodedFrame(byte[] frame, int maxFrameBytes)
            throws JavaProtocolException {
        JavaPacketReader reader = new JavaPacketReader(frame);
        int declaredLength = reader.readVarInt();
        if (declaredLength < 1 || declaredLength > maxFrameBytes || reader.remaining() != declaredLength) {
            throw new JavaProtocolException("Encoded outer frame exceeds the current frame limit");
        }
    }

    private static void requireFrameLimit(int maxFrameBytes) {
        if (maxFrameBytes < 1) {
            throw new IllegalArgumentException("maxFrameBytes must be positive");
        }
    }

    private static void requireStreamCipher(Cipher cipher, String field) {
        Objects.requireNonNull(cipher, field);
        String normalized = cipher.getAlgorithm().replace(" ", "").toUpperCase(Locale.ROOT);
        byte[] initializationVector = cipher.getIV();
        if (!"AES/CFB8/NOPADDING".equals(normalized)
                || cipher.getBlockSize() != CIPHER_BLOCK_BYTES
                || initializationVector == null
                || initializationVector.length != CIPHER_BLOCK_BYTES) {
            throw new IllegalArgumentException(field + " must be initialized AES/CFB8/NoPadding");
        }
    }
}
