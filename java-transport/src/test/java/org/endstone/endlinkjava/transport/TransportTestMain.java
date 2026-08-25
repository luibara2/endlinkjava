package org.endstone.endlinkjava.transport;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/** JDK-only hostile-input and round-trip tests for the pre-authentication transport surface. */
public final class TransportTestMain {
    private int passed;

    public static void main(String[] args) throws Exception {
        new TransportTestMain().run();
    }

    private void run() throws Exception {
        test("VarInt boundary vectors round trip", this::varIntVectors);
        test("VarInt malformed encodings fail", this::malformedVarInts);
        test("VarLong boundary vectors round trip", this::varLongVectors);
        test("primitive and UTF-8 fields round trip", this::primitiveRoundTrip);
        test("malformed and oversized strings fail", this::invalidStrings);
        test("writer byte budget is enforced", this::writerBudget);
        test("frames decode across every byte boundary", this::partialFrames);
        test("coalesced frames decode in order", this::coalescedFrames);
        test("frame limits and EOF are enforced", this::invalidFrames);
        test("connection traffic budget is independent of reads", this::trafficBudget);
        test("uncompressed packets round trip", this::uncompressedRoundTrip);
        test("compressed packets round trip", this::compressedRoundTrip);
        test("compression threshold is enforced", this::compressionThreshold);
        test("compression bombs and malformed zlib fail", this::invalidCompression);
        test("directional protocol transitions do not collapse", this::directionalStates);
        System.out.println("Java transport tests passed: " + passed);
    }

    private void varIntVectors() throws Exception {
        int[] values = {0, 1, 2, 127, 128, 255, 25565, 2_097_151, Integer.MAX_VALUE, -1, Integer.MIN_VALUE};
        for (int value : values) {
            JavaPacketWriter writer = new JavaPacketWriter(8);
            byte[] encoded = writer.writeVarInt(value).toByteArray();
            equal(JavaPacketWriter.varIntSize(value), encoded.length, "VarInt byte count for " + value);
            JavaPacketReader reader = new JavaPacketReader(encoded);
            equal(value, reader.readVarInt(), "VarInt value");
            reader.requireFullyRead();
        }
        bytes(new byte[]{(byte) 0x80, 0x01}, varInt(128), "128 vector");
        bytes(new byte[]{(byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x0f},
                varInt(-1), "negative vector");
    }

    private void malformedVarInts() throws Exception {
        expectProtocol(() -> new JavaPacketReader(new byte[]{(byte) 0x80, 0x00}).readVarInt(),
                "overlong zero");
        expectProtocol(() -> new JavaPacketReader(new byte[]{
                (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0x00
        }).readVarInt(), "six-byte VarInt");
        expectProtocol(() -> new JavaPacketReader(new byte[]{
                (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x1f
        }).readVarInt(), "32-bit overflow");
        expectProtocol(() -> new JavaPacketReader(new byte[]{(byte) 0x80}).readVarInt(),
                "truncated VarInt");
    }

    private void varLongVectors() throws Exception {
        long[] values = {0L, 1L, 127L, 128L, 2_097_151L, Long.MAX_VALUE, -1L, Long.MIN_VALUE};
        for (long value : values) {
            JavaPacketWriter writer = new JavaPacketWriter(16);
            byte[] encoded = writer.writeVarLong(value).toByteArray();
            equal(JavaPacketWriter.varLongSize(value), encoded.length, "VarLong byte count");
            JavaPacketReader reader = new JavaPacketReader(encoded);
            equal(value, reader.readVarLong(), "VarLong value");
            reader.requireFullyRead();
        }
        byte[] overflow = new byte[10];
        Arrays.fill(overflow, (byte) 0x80);
        overflow[9] = 0x02;
        expectProtocol(() -> new JavaPacketReader(overflow).readVarLong(), "64-bit overflow");
    }

    private void primitiveRoundTrip() throws Exception {
        UUID uuid = UUID.fromString("12345678-9abc-def0-1234-56789abcdef0");
        JavaPacketWriter writer = new JavaPacketWriter(512);
        writer.writeBoolean(true)
                .writeByte(0xfe)
                .writeShort(0xabcd)
                .writeInt(0x12345678)
                .writeLong(0x0123456789abcdefL)
                .writeFloat(1.25f)
                .writeDouble(-42.5d)
                .writeUuid(uuid)
                .writeString("Ahoj, 世界 😀", 32)
                .writeByteArray(new byte[]{3, 1, 4, 1, 5}, 5);

        JavaPacketReader reader = new JavaPacketReader(writer.toByteArray());
        check(reader.readBoolean(), "boolean");
        equal(0xfe, reader.readUnsignedByte(), "unsigned byte");
        equal(0xabcd, reader.readUnsignedShort(), "unsigned short");
        equal(0x12345678, reader.readInt(), "int");
        equal(0x0123456789abcdefL, reader.readLong(), "long");
        equal(Float.floatToRawIntBits(1.25f), Float.floatToRawIntBits(reader.readFloat()), "float");
        equal(Double.doubleToRawLongBits(-42.5d), Double.doubleToRawLongBits(reader.readDouble()), "double");
        equal(uuid, reader.readUuid(), "UUID");
        equal("Ahoj, 世界 😀", reader.readString(32), "string");
        bytes(new byte[]{3, 1, 4, 1, 5}, reader.readByteArray(5), "byte array");
        reader.requireFullyRead();
    }

    private void invalidStrings() throws Exception {
        expectProtocol(() -> new JavaPacketReader(new byte[]{2, (byte) 0xc3, 0x28}).readString(2),
                "malformed UTF-8");
        expectProtocol(() -> new JavaPacketReader(new byte[]{4, 't', 'o', 'o', 'o'}).readString(1),
                "encoded byte bound");
        expectProtocol(() -> new JavaPacketReader(new byte[]{2, 'o', 'k'}).readString(1),
                "decoded character bound");
        expectProtocol(() -> new JavaPacketWriter(32).writeString("\ud800", 1),
                "unpaired surrogate");
        expectProtocol(() -> new JavaPacketReader(new byte[]{2}).readByteArray(1),
                "byte-array bound");
        expectProtocol(() -> new JavaPacketReader(new byte[]{2, 1}).readByteArray(2),
                "truncated byte array");
    }

    private void writerBudget() throws Exception {
        JavaPacketWriter writer = new JavaPacketWriter(3);
        writer.writeBytes(new byte[]{1, 2, 3});
        expectProtocol(() -> writer.writeByte(4), "writer overflow");
        expectThrows(IllegalArgumentException.class, () -> new JavaPacketWriter(0), "zero budget");
    }

    private void partialFrames() throws Exception {
        byte[] payload = new byte[300];
        for (int index = 0; index < payload.length; index++) {
            payload[index] = (byte) index;
        }
        byte[] encoded = JavaFrames.encode(payload, 512);
        for (int split = 0; split <= encoded.length; split++) {
            JavaFrameDecoder decoder = decoder(512);
            List<byte[]> frames = new ArrayList<>();
            decoder.accept(encoded, 0, split, frames::add);
            decoder.accept(encoded, split, encoded.length - split, frames::add);
            decoder.endOfInput();
            equal(1, frames.size(), "frame count at split " + split);
            bytes(payload, frames.get(0), "payload at split " + split);
        }
    }

    private void coalescedFrames() throws Exception {
        byte[] first = JavaFrames.encode(new byte[]{0, 1}, 64);
        byte[] second = JavaFrames.encode(new byte[]{2, 3, 4}, 64);
        byte[] joined = concatenate(first, second);
        JavaFrameDecoder decoder = decoder(64);
        List<byte[]> frames = new ArrayList<>();
        equal(2, decoder.accept(joined, frames::add), "emitted frames");
        bytes(new byte[]{0, 1}, frames.get(0), "first frame");
        bytes(new byte[]{2, 3, 4}, frames.get(1), "second frame");
        decoder.endOfInput();

    }

    private void invalidFrames() throws Exception {
        expectProtocol(() -> decoder(8).accept(new byte[]{0}, ignored -> { }),
                "empty frame");
        expectProtocol(() -> decoder(8).accept(new byte[]{9}, ignored -> { }),
                "oversized frame");
        expectProtocol(() -> decoder(8).accept(
                new byte[]{(byte) 0x81, 0x00, 0x00}, ignored -> { }), "overlong frame length");
        JavaFrameDecoder truncatedLength = decoder(8);
        truncatedLength.accept(new byte[]{(byte) 0x80}, ignored -> { });
        expectProtocol(truncatedLength::endOfInput, "partial length at EOF");
        JavaFrameDecoder truncatedBody = decoder(8);
        truncatedBody.accept(new byte[]{2, 1}, ignored -> { });
        expectProtocol(truncatedBody::endOfInput, "partial body at EOF");
    }

    private void trafficBudget() throws Exception {
        AtomicLong clock = new AtomicLong();
        JavaTrafficLimiter limiter = new JavaTrafficLimiter(2, 2, 20, 10, clock::get);
        check(limiter.allow(4), "first burst frame");
        check(limiter.allow(4), "second burst frame");
        check(!limiter.allow(1), "frame burst exhausted");
        clock.addAndGet(500_000_000L);
        check(limiter.allow(5), "half-second refill");
        check(!limiter.allow(11), "frame larger than byte burst");

        byte[] twoFrames = concatenate(
                JavaFrames.encode(new byte[]{0}, 8),
                JavaFrames.encode(new byte[]{1}, 8)
        );
        JavaTrafficLimiter coalescedLimit = new JavaTrafficLimiter(1, 1, 8, 8, clock::get);
        JavaFrameDecoder coalesced = new JavaFrameDecoder(8, coalescedLimit);
        expectProtocol(() -> coalesced.accept(twoFrames, ignored -> { }), "coalesced flood");

        JavaTrafficLimiter splitLimit = new JavaTrafficLimiter(1, 1, 8, 8, clock::get);
        JavaFrameDecoder split = new JavaFrameDecoder(8, splitLimit);
        split.accept(JavaFrames.encode(new byte[]{0}, 8), ignored -> { });
        expectProtocol(() -> split.accept(JavaFrames.encode(new byte[]{1}, 8), ignored -> { }),
                "split flood");
    }

    private void uncompressedRoundTrip() throws Exception {
        JavaCompression compression = new JavaCompression(32, 1024, 1024, 128);
        byte[] packet = new byte[]{0x01, 2, 3, 4};
        byte[] inside = singleFrame(compression.encodeFrame(packet), 1024);
        equal(0, inside[0] & 0xff, "uncompressed marker");
        bytes(packet, compression.decode(inside), "uncompressed round trip");
    }

    private void compressedRoundTrip() throws Exception {
        JavaCompression compression = new JavaCompression(16, 4096, 4096, 1024);
        byte[] packet = new byte[1024];
        packet[0] = 0x2d;
        for (int index = 1; index < packet.length; index++) {
            packet[index] = (byte) (index % 7);
        }
        byte[] inside = singleFrame(compression.encodeFrame(packet), 4096);
        check((inside[0] & 0xff) != 0, "compressed marker");
        bytes(packet, compression.decode(inside), "compressed round trip");
    }

    private void compressionThreshold() throws Exception {
        JavaPacketWriter uncompressed = new JavaPacketWriter(64);
        uncompressed.writeVarInt(0).writeBytes(new byte[16]);
        expectProtocol(() -> new JavaCompression(16, 64, 64, 64).decode(uncompressed.toByteArray()),
                "uncompressed packet at threshold");

        JavaCompression compressEverything = new JavaCompression(0, 128, 128, 128);
        byte[] belowThreshold = singleFrame(compressEverything.encodeFrame(new byte[]{1, 2, 3}), 128);
        expectProtocol(() -> new JavaCompression(16, 128, 128, 128).decode(belowThreshold),
                "compressed packet below threshold");
    }

    private void invalidCompression() throws Exception {
        byte[] zeros = new byte[2048];
        zeros[0] = 1;
        JavaCompression permissive = new JavaCompression(1, 4096, 4096, 4096);
        byte[] compressed = singleFrame(permissive.encodeFrame(zeros), 4096);
        expectProtocol(() -> new JavaCompression(1, 4096, 4096, 4).decode(compressed),
                "expansion-ratio limit");

        JavaPacketWriter invalidZlib = new JavaPacketWriter(64);
        invalidZlib.writeVarInt(32).writeBytes(new byte[]{1, 2, 3, 4});
        expectProtocol(() -> new JavaCompression(1, 64, 64, 64).decode(invalidZlib.toByteArray()),
                "malformed zlib");

        byte[] valid = singleFrame(permissive.encodeFrame(new byte[256]), 4096);
        JavaPacketReader header = new JavaPacketReader(valid);
        equal(256, header.readVarInt(), "declared length before corruption");
        byte[] zlib = header.readRemaining();
        JavaPacketWriter wrongLength = new JavaPacketWriter(4096);
        wrongLength.writeVarInt(255).writeBytes(zlib);
        expectProtocol(() -> permissive.decode(wrongLength.toByteArray()), "inflate length mismatch");

        JavaPacketWriter trailing = new JavaPacketWriter(4096);
        trailing.writeVarInt(256).writeBytes(zlib).writeByte(0);
        expectProtocol(() -> permissive.decode(trailing.toByteArray()), "trailing compressed bytes");
    }

    private void directionalStates() throws Exception {
        JavaProtocolState state = new JavaProtocolState();
        state.selectLogin();
        state.sentLoginSuccess();
        equal(JavaConnectionPhase.LOGIN, state.inbound(), "inbound after login success");
        equal(JavaConnectionPhase.CONFIGURATION, state.outbound(), "outbound after login success");
        expectProtocol(state::sentFinishConfiguration, "finish before login acknowledgment");
        state.receivedLoginAcknowledged();
        state.sentFinishConfiguration();
        equal(JavaConnectionPhase.CONFIGURATION, state.inbound(), "inbound before config response");
        equal(JavaConnectionPhase.PLAY, state.outbound(), "outbound after config finish");
        state.receivedFinishConfiguration();
        equal(JavaConnectionPhase.PLAY, state.inbound(), "inbound play");
        expectProtocol(state::receivedConfigurationAcknowledged, "unsolicited reconfiguration acknowledgment");
        state.sentStartConfiguration();
        equal(JavaConnectionPhase.PLAY, state.inbound(), "inbound before reconfiguration acknowledgment");
        equal(JavaConnectionPhase.CONFIGURATION, state.outbound(), "outbound after start configuration");
        state.receivedConfigurationAcknowledged();
        equal(JavaConnectionPhase.CONFIGURATION, state.inbound(), "reconfiguration inbound");
        equal(JavaConnectionPhase.CONFIGURATION, state.outbound(), "reconfiguration outbound");
        check(state.close(), "first close");
        check(!state.close(), "idempotent close");
        expectProtocol(state::selectStatus, "transition after close");
    }

    private static byte[] varInt(int value) throws JavaProtocolException {
        return new JavaPacketWriter(5).writeVarInt(value).toByteArray();
    }

    private static byte[] singleFrame(byte[] bytes, int maxFrameBytes) throws JavaProtocolException {
        JavaFrameDecoder decoder = decoder(maxFrameBytes);
        List<byte[]> frames = new ArrayList<>();
        decoder.accept(bytes, frames::add);
        decoder.endOfInput();
        equal(1, frames.size(), "single frame count");
        return frames.get(0);
    }

    private static JavaFrameDecoder decoder(int maxFrameBytes) {
        return new JavaFrameDecoder(maxFrameBytes, JavaFrameDecoder.FrameAdmission.unlimited());
    }

    private static byte[] concatenate(byte[]... arrays) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (byte[] array : arrays) {
            output.writeBytes(array);
        }
        return output.toByteArray();
    }

    private void test(String name, ThrowingRunnable action) throws Exception {
        try {
            action.run();
            passed++;
        } catch (Throwable throwable) {
            throw new AssertionError("Test failed: " + name, throwable);
        }
    }

    private static void expectProtocol(ThrowingRunnable action, String description) throws Exception {
        expectThrows(JavaProtocolException.class, action, description);
    }

    private static void expectThrows(
            Class<? extends Throwable> expected,
            ThrowingRunnable action,
            String description
    ) throws Exception {
        try {
            action.run();
        } catch (Throwable actual) {
            if (expected.isInstance(actual)) {
                return;
            }
            throw new AssertionError(description + "; expected " + expected.getName() + " but got " + actual, actual);
        }
        throw new AssertionError(description + "; expected " + expected.getName());
    }

    private static void bytes(byte[] expected, byte[] actual, String description) {
        if (!Arrays.equals(expected, actual)) {
            throw new AssertionError(description + "; expected=" + Arrays.toString(expected)
                    + " actual=" + Arrays.toString(actual));
        }
    }

    private static void check(boolean condition, String description) {
        if (!condition) {
            throw new AssertionError(description);
        }
    }

    private static void equal(Object expected, Object actual, String description) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(description + "; expected=" + expected + " actual=" + actual);
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
