package org.endstone.endlinkjava.transport;

import java.util.Objects;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** Strict zlib packet compression used after Java's Set Compression packet. */
public final class JavaCompression {
    private final int threshold;
    private final int maxFrameBytes;
    private final int maxUncompressedBytes;
    private final int maxExpansionRatio;

    public JavaCompression(
            int threshold,
            int maxFrameBytes,
            int maxUncompressedBytes,
            int maxExpansionRatio
    ) {
        if (threshold < 0) {
            throw new IllegalArgumentException("threshold cannot be negative");
        }
        if (maxFrameBytes < 1 || maxUncompressedBytes < 1) {
            throw new IllegalArgumentException("frame limits must be positive");
        }
        if (maxExpansionRatio < 1) {
            throw new IllegalArgumentException("maxExpansionRatio must be positive");
        }
        if (threshold > maxUncompressedBytes) {
            throw new IllegalArgumentException("threshold cannot exceed maxUncompressedBytes");
        }
        this.threshold = threshold;
        this.maxFrameBytes = maxFrameBytes;
        this.maxUncompressedBytes = maxUncompressedBytes;
        this.maxExpansionRatio = maxExpansionRatio;
    }

    public int threshold() {
        return threshold;
    }

    /** Decodes the bytes inside an outer frame into packet ID plus payload. */
    public byte[] decode(byte[] compressedFrame) throws JavaProtocolException {
        return decode(compressedFrame, JavaFrameDecoder.FrameAdmission.unlimited());
    }

    /**
     * Decodes one compressed frame after charging its declared decoded size before allocation.
     */
    public byte[] decode(
            byte[] compressedFrame,
            JavaFrameDecoder.FrameAdmission admission
    ) throws JavaProtocolException {
        Objects.requireNonNull(compressedFrame, "compressedFrame");
        Objects.requireNonNull(admission, "admission");
        if (compressedFrame.length < 1 || compressedFrame.length > maxFrameBytes) {
            throw new JavaProtocolException("Compressed frame length exceeds its limit");
        }

        JavaPacketReader reader = new JavaPacketReader(compressedFrame);
        int uncompressedLength = reader.readVarInt();
        if (uncompressedLength < 0 || uncompressedLength > maxUncompressedBytes) {
            throw new JavaProtocolException("Declared uncompressed length exceeds its limit");
        }
        byte[] payload = reader.readRemaining();
        if (uncompressedLength == 0) {
            if (payload.length < 1) {
                throw new JavaProtocolException("Compressed packet body is empty");
            }
            if (payload.length >= threshold) {
                throw new JavaProtocolException("Packet at or above the compression threshold was not compressed");
            }
            return payload;
        }

        if (uncompressedLength < threshold) {
            throw new JavaProtocolException("Compressed packet is below the compression threshold");
        }
        if (payload.length == 0
                || (long) uncompressedLength > (long) payload.length * maxExpansionRatio) {
            throw new JavaProtocolException("Compressed packet exceeds the expansion-ratio limit");
        }
        if (!admission.allowDecoded(compressedFrame.length, uncompressedLength)) {
            throw new JavaProtocolException("Connection decoded-byte rate limit exceeded");
        }

        byte[] result = new byte[uncompressedLength];
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(payload);
            int written = 0;
            while (written < result.length) {
                int count = inflater.inflate(result, written, result.length - written);
                if (count > 0) {
                    written += count;
                    continue;
                }
                if (inflater.needsDictionary()) {
                    throw new JavaProtocolException("Compressed packet requires a preset dictionary");
                }
                if (inflater.needsInput()) {
                    break;
                }
                throw new JavaProtocolException("Compressed packet made no decompression progress");
            }
            if (written != result.length || !inflater.finished() || inflater.getRemaining() != 0) {
                throw new JavaProtocolException("Compressed packet length or trailing data is invalid");
            }
            return result;
        } catch (DataFormatException exception) {
            throw new JavaProtocolException("Compressed packet is not valid zlib data", exception);
        } finally {
            inflater.end();
        }
    }

    /** Encodes packet ID plus payload into a complete outer frame. */
    public byte[] encodeFrame(byte[] packetData) throws JavaProtocolException {
        Objects.requireNonNull(packetData, "packetData");
        if (packetData.length < 1 || packetData.length > maxUncompressedBytes) {
            throw new JavaProtocolException("Uncompressed packet length exceeds its limit");
        }

        JavaPacketWriter inner = new JavaPacketWriter(maxFrameBytes);
        if (packetData.length < threshold) {
            inner.writeVarInt(0).writeBytes(packetData);
        } else {
            byte[] compressed = deflate(packetData);
            inner.writeVarInt(packetData.length).writeBytes(compressed);
        }
        return JavaFrames.encode(inner.toByteArray(), maxFrameBytes);
    }

    private byte[] deflate(byte[] input) throws JavaProtocolException {
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION);
        try {
            deflater.setInput(input);
            deflater.finish();
            JavaPacketWriter compressed = new JavaPacketWriter(maxFrameBytes);
            byte[] block = new byte[8192];
            while (!deflater.finished()) {
                int written = deflater.deflate(block);
                if (written == 0) {
                    throw new JavaProtocolException("Packet compressor made no progress");
                }
                compressed.writeBytes(written == block.length
                        ? block
                        : java.util.Arrays.copyOf(block, written));
            }
            return compressed.toByteArray();
        } finally {
            deflater.end();
        }
    }
}
