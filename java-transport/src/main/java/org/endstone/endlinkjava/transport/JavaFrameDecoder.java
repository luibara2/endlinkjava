package org.endstone.endlinkjava.transport;

import java.util.Objects;

/**
 * Incrementally splits a TCP byte stream into bounded Java packet frames.
 *
 * <p>One instance belongs to one connection and one event-loop thread. A malformed stream poisons
 * the decoder permanently because callers must close that connection instead of attempting byte
 * resynchronization.</p>
 */
public final class JavaFrameDecoder {
    private final int maxFrameBytes;
    private final FrameAdmission admission;

    private int lengthValue;
    private int lengthBytes;
    private byte[] frame;
    private int frameOffset;
    private boolean poisoned;

    public JavaFrameDecoder(int maxFrameBytes, FrameAdmission admission) {
        if (maxFrameBytes < 1) {
            throw new IllegalArgumentException("maxFrameBytes must be positive");
        }
        this.maxFrameBytes = maxFrameBytes;
        this.admission = Objects.requireNonNull(admission, "admission");
    }

    public int accept(byte[] input, FrameConsumer consumer) throws JavaProtocolException {
        Objects.requireNonNull(input, "input");
        return accept(input, 0, input.length, consumer);
    }

    public int accept(byte[] input, int offset, int length, FrameConsumer consumer)
            throws JavaProtocolException {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(consumer, "consumer");
        Objects.checkFromIndexSize(offset, length, input.length);
        requireUsable();

        int emitted = 0;
        try {
            for (int cursor = offset; cursor < offset + length; cursor++) {
                int current = input[cursor] & 0xff;
                if (frame == null) {
                    readLengthByte(current);
                    if ((current & 0x80) == 0) {
                        int decodedLength = lengthValue;
                        if (decodedLength < 1 || decodedLength > maxFrameBytes) {
                            throw new JavaProtocolException(
                                    "Frame length must be between 1 and " + maxFrameBytes
                            );
                        }
                        if (JavaPacketWriter.varIntSize(decodedLength) != lengthBytes) {
                            throw new JavaProtocolException("Frame length VarInt is not minimally encoded");
                        }
                        if (!admission.allow(decodedLength)) {
                            throw new JavaProtocolException("Connection frame-rate or byte-rate limit exceeded");
                        }
                        frame = new byte[decodedLength];
                        frameOffset = 0;
                        lengthValue = 0;
                        lengthBytes = 0;
                    }
                    continue;
                }

                frame[frameOffset++] = (byte) current;
                if (frameOffset == frame.length) {
                    emitted++;
                    byte[] complete = frame;
                    frame = null;
                    frameOffset = 0;
                    consumer.accept(complete);
                }
            }
            return emitted;
        } catch (JavaProtocolException exception) {
            poisoned = true;
            throw exception;
        }
    }

    /** Rejects EOF when a length or payload was only partially received. */
    public void endOfInput() throws JavaProtocolException {
        requireUsable();
        if (lengthBytes != 0 || frame != null) {
            poisoned = true;
            throw new JavaProtocolException("Connection ended in the middle of a frame");
        }
    }

    public boolean hasPartialFrame() {
        return lengthBytes != 0 || frame != null;
    }

    private void readLengthByte(int current) throws JavaProtocolException {
        if (lengthBytes == 5) {
            throw new JavaProtocolException("Frame length VarInt exceeds 5 bytes");
        }
        int payload = current & 0x7f;
        if (lengthBytes == 4 && (payload & 0x70) != 0) {
            throw new JavaProtocolException("Frame length VarInt exceeds 32 bits");
        }
        lengthValue |= payload << (lengthBytes * 7);
        lengthBytes++;
        if (lengthBytes == 5 && (current & 0x80) != 0) {
            throw new JavaProtocolException("Frame length VarInt exceeds 5 bytes");
        }
    }

    private void requireUsable() throws JavaProtocolException {
        if (poisoned) {
            throw new JavaProtocolException("Frame decoder is poisoned after an earlier protocol error");
        }
    }

    @FunctionalInterface
    public interface FrameConsumer {
        void accept(byte[] frame) throws JavaProtocolException;
    }

    /** Connection-scoped admission invoked after length validation and before frame allocation. */
    @FunctionalInterface
    public interface FrameAdmission {
        boolean allow(int declaredFrameBytes);

        /**
         * Charges bytes revealed only after a compressed frame header is decoded, before the
         * uncompressed allocation is made. The outer-frame bytes have already been admitted.
         */
        default boolean allowDecoded(int declaredFrameBytes, int decodedBytes) {
            return true;
        }

        /** Explicitly disables rate admission for bounded local decoding such as unit tests. */
        static FrameAdmission unlimited() {
            return ignored -> true;
        }
    }
}
