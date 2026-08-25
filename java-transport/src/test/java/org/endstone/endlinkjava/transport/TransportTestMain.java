package org.endstone.endlinkjava.transport;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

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
        test("decoded bytes are admitted before inflate allocation", this::decodedByteAdmission);
        test("directional protocol transitions do not collapse", this::directionalStates);
        test("blocking stream reads exactly one plain frame", this::blockingPlainFrames);
        test("blocking stream distinguishes EOF and rejects malformed frames", this::blockingFailures);
        test("blocking stream applies admission before payload reads", this::blockingAdmission);
        test("blocking stream applies packet compression", this::blockingCompression);
        test("blocking stream switches to stateful AES CFB8 at a boundary", this::blockingEncryption);
        test("blocking stream composes compression with AES", this::blockingCompressionAndEncryption);
        test("blocking stream serializes concurrent writes", this::blockingSerializedWrites);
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

    private void decodedByteAdmission() throws Exception {
        JavaCompression compression = new JavaCompression(1, 4096, 4096, 4096);
        byte[] packet = new byte[1024];
        Arrays.fill(packet, (byte) 7);
        byte[] frame = compression.encodeFrame(packet);
        AtomicInteger outerBytes = new AtomicInteger();
        AtomicInteger decodedBytes = new AtomicInteger();
        JavaFrameDecoder.FrameAdmission admission = new JavaFrameDecoder.FrameAdmission() {
            @Override
            public boolean allow(int declaredFrameBytes) {
                outerBytes.set(declaredFrameBytes);
                return true;
            }

            @Override
            public boolean allowDecoded(int declaredFrameBytes, int declaredDecodedBytes) {
                equal(outerBytes.get(), declaredFrameBytes, "decoded admission retains outer declaration");
                decodedBytes.set(declaredDecodedBytes);
                return false;
            }
        };

        JavaPacketStream stream = stream(new TrackingInput(frame, 3));
        stream.enableCompression(compression);
        expectProtocol(() -> stream.readPacket(4096, admission), "decoded-byte admission rejection");
        check(outerBytes.get() > 0 && outerBytes.get() < packet.length, "compressed outer frame is smaller");
        equal(packet.length, decodedBytes.get(), "admission sees decoded allocation size");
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

    private void blockingPlainFrames() throws Exception {
        byte[] firstPacket = new byte[]{0x01, 2, 3};
        byte[] secondPacket = new byte[]{0x04, 5, 6, 7};
        byte[] firstFrame = JavaFrames.encode(firstPacket, 64);
        byte[] secondFrame = JavaFrames.encode(secondPacket, 64);
        TrackingInput input = new TrackingInput(concatenate(firstFrame, secondFrame), Integer.MAX_VALUE);
        TrackingOutput output = new TrackingOutput();
        JavaPacketStream stream = new JavaPacketStream(input, output);

        bytes(firstPacket, stream.readPacket(64, JavaFrameDecoder.FrameAdmission.unlimited()),
                "first blocking packet");
        equal(firstFrame.length, input.position(), "first read stopped at the exact frame boundary");
        bytes(secondPacket, stream.readPacket(64, JavaFrameDecoder.FrameAdmission.unlimited()),
                "second blocking packet");
        equal(null, stream.readPacket(64, JavaFrameDecoder.FrameAdmission.unlimited()), "clean EOF");

        stream.writePacket(firstPacket, 64);
        bytes(firstFrame, output.toByteArray(), "plain blocking write");
        check(output.flushes() == 1, "packet write flushes once");
        check(!input.closed() && !output.closed(), "packet stream does not close caller streams");
    }

    private void blockingFailures() throws Exception {
        byte[] packet = new byte[300];
        for (int index = 0; index < packet.length; index++) {
            packet[index] = (byte) (index * 13);
        }
        byte[] encoded = JavaFrames.encode(packet, 512);
        JavaPacketStream fragmented = stream(new TrackingInput(encoded, 1));
        bytes(packet, fragmented.readPacket(512, JavaFrameDecoder.FrameAdmission.unlimited()),
                "one-byte fragmented frame");

        equal(null, stream(new TrackingInput(new byte[0], 1))
                .readPacket(8, JavaFrameDecoder.FrameAdmission.unlimited()), "empty clean EOF");
        expectProtocol(() -> stream(new TrackingInput(new byte[]{(byte) 0x80}, 1))
                .readPacket(8, JavaFrameDecoder.FrameAdmission.unlimited()), "partial length EOF");
        JavaPacketStream partialPayload = stream(new TrackingInput(new byte[]{2, 1}, 1));
        expectProtocol(() -> partialPayload.readPacket(8, JavaFrameDecoder.FrameAdmission.unlimited()),
                "partial payload EOF");
        expectProtocol(() -> partialPayload.readPacket(8, JavaFrameDecoder.FrameAdmission.unlimited()),
                "failed read side remains poisoned");
        expectProtocol(() -> stream(new TrackingInput(new byte[]{0}, 1))
                .readPacket(8, JavaFrameDecoder.FrameAdmission.unlimited()), "zero frame length");
        expectProtocol(() -> stream(new TrackingInput(new byte[]{9}, 1))
                .readPacket(8, JavaFrameDecoder.FrameAdmission.unlimited()), "caller frame limit");
        expectProtocol(() -> stream(new TrackingInput(new byte[]{(byte) 0x81, 0, 1}, 1))
                .readPacket(8, JavaFrameDecoder.FrameAdmission.unlimited()), "overlong frame length");
        expectProtocol(() -> stream(new TrackingInput(new byte[]{
                        (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0
                }, 1)).readPacket(8, JavaFrameDecoder.FrameAdmission.unlimited()),
                "six-byte frame length");
        expectProtocol(() -> stream(new TrackingInput(new byte[]{
                        (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x10
                }, 1)).readPacket(8, JavaFrameDecoder.FrameAdmission.unlimited()),
                "frame length exceeds 32 bits");
    }

    private void blockingAdmission() throws Exception {
        byte[] encoded = JavaFrames.encode(new byte[]{1, 2, 3, 4}, 64);
        TrackingInput input = new TrackingInput(encoded, Integer.MAX_VALUE);
        AtomicInteger calls = new AtomicInteger();
        AtomicInteger declared = new AtomicInteger();
        JavaFrameDecoder.FrameAdmission reject = bytes -> {
            calls.incrementAndGet();
            declared.set(bytes);
            return false;
        };
        expectProtocol(() -> stream(input).readPacket(64, reject), "frame admission rejection");
        equal(1, calls.get(), "admission call count");
        equal(4, declared.get(), "admission sees declared bytes");
        equal(1, input.position(), "rejected admission does not read or allocate the payload");
    }

    private void blockingCompression() throws Exception {
        JavaCompression compression = new JavaCompression(16, 4096, 4096, 1024);
        byte[] packet = new byte[512];
        packet[0] = 0x21;
        for (int index = 1; index < packet.length; index++) {
            packet[index] = (byte) (index % 5);
        }

        TrackingOutput encoded = new TrackingOutput();
        JavaPacketStream writer = new JavaPacketStream(new TrackingInput(new byte[0], 1), encoded);
        writer.enableCompression(compression);
        check(writer.compressionEnabled(), "compression transition visible");
        expectProtocol(() -> writer.writePacket(packet, 1), "compressed write uses current caller limit");
        equal(0, encoded.toByteArray().length, "rejected compressed write emits no bytes");
        writer.writePacket(packet, 4096);
        expectThrows(IllegalStateException.class, () -> writer.enableCompression(compression),
                "compression transition is one-time");

        JavaPacketStream reader = stream(new TrackingInput(encoded.toByteArray(), 2));
        reader.enableCompression(compression);
        bytes(packet, reader.readPacket(4096, JavaFrameDecoder.FrameAdmission.unlimited()),
                "compressed blocking packet");
    }

    private void blockingEncryption() throws Exception {
        byte[] keyBytes = new byte[16];
        for (int index = 0; index < keyBytes.length; index++) {
            keyBytes[index] = (byte) (index * 9 + 1);
        }
        SecretKey key = new SecretKeySpec(keyBytes, "AES");
        byte[] inboundPlain = new byte[]{0x01, 2};
        byte[] inboundEncryptedA = new byte[]{0x02, 3, 4};
        byte[] inboundEncryptedB = new byte[]{0x03, 5, 6, 7};
        byte[] inboundPlainFrame = JavaFrames.encode(inboundPlain, 64);
        byte[] inboundEncryptedFrames = concatenate(
                JavaFrames.encode(inboundEncryptedA, 64),
                JavaFrames.encode(inboundEncryptedB, 64));
        byte[] encryptedInboundSuffix = cipher(Cipher.ENCRYPT_MODE, key).update(inboundEncryptedFrames);

        TrackingInput input = new TrackingInput(
                concatenate(inboundPlainFrame, encryptedInboundSuffix), Integer.MAX_VALUE);
        TrackingOutput output = new TrackingOutput();
        JavaPacketStream stream = new JavaPacketStream(input, output);
        byte[] outboundPlain = new byte[]{0x04, 8};
        byte[] outboundEncryptedA = new byte[]{0x05, 9, 10};
        byte[] outboundEncryptedB = new byte[]{0x06, 11, 12, 13};
        byte[] outboundPlainFrame = JavaFrames.encode(outboundPlain, 64);

        bytes(inboundPlain,
                stream.readPacket(64, JavaFrameDecoder.FrameAdmission.unlimited()),
                "plain packet before AES transition");
        equal(inboundPlainFrame.length, input.position(), "plain read did not consume encrypted suffix");
        stream.writePacket(outboundPlain, 64);

        stream.enableEncryption(cipher(Cipher.DECRYPT_MODE, key), cipher(Cipher.ENCRYPT_MODE, key));
        check(stream.encryptionEnabled(), "encryption transition visible");
        expectThrows(IllegalStateException.class,
                () -> stream.enableEncryption(cipher(Cipher.DECRYPT_MODE, key), cipher(Cipher.ENCRYPT_MODE, key)),
                "encryption transition is one-time");
        bytes(inboundEncryptedA,
                stream.readPacket(64, JavaFrameDecoder.FrameAdmission.unlimited()),
                "first encrypted inbound frame");
        bytes(inboundEncryptedB,
                stream.readPacket(64, JavaFrameDecoder.FrameAdmission.unlimited()),
                "second encrypted inbound frame preserves cipher state");
        stream.writePacket(outboundEncryptedA, 64);
        stream.writePacket(outboundEncryptedB, 64);

        byte[] outputBytes = output.toByteArray();
        bytes(outboundPlainFrame, Arrays.copyOf(outputBytes, outboundPlainFrame.length),
                "plain write before AES transition");
        byte[] encryptedOutput = Arrays.copyOfRange(outputBytes, outboundPlainFrame.length, outputBytes.length);
        byte[] decryptedOutput = cipher(Cipher.DECRYPT_MODE, key).update(encryptedOutput);
        JavaFrameDecoder decoder = decoder(64);
        List<byte[]> frames = new ArrayList<>();
        decoder.accept(decryptedOutput, frames::add);
        decoder.endOfInput();
        equal(2, frames.size(), "encrypted outbound frame count");
        bytes(outboundEncryptedA, frames.get(0), "first encrypted outbound frame");
        bytes(outboundEncryptedB, frames.get(1), "second encrypted outbound frame");
        check(!input.closed() && !output.closed(), "AES transition does not transfer stream ownership");
    }

    private void blockingSerializedWrites() throws Exception {
        YieldingOutput output = new YieldingOutput();
        JavaPacketStream stream = new JavaPacketStream(new TrackingInput(new byte[0], 1), output);
        byte[] first = new byte[2048];
        byte[] second = new byte[2048];
        first[0] = 1;
        second[0] = 2;
        Arrays.fill(first, 1, first.length, (byte) 0x55);
        Arrays.fill(second, 1, second.length, (byte) 0x2a);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService callers = Executors.newFixedThreadPool(2);
        Future<?> firstWrite = callers.submit(() -> {
            start.await();
            stream.writePacket(first, 4096);
            return null;
        });
        Future<?> secondWrite = callers.submit(() -> {
            start.await();
            stream.writePacket(second, 4096);
            return null;
        });
        try {
            start.countDown();
            firstWrite.get(5, TimeUnit.SECONDS);
            secondWrite.get(5, TimeUnit.SECONDS);
        } finally {
            callers.shutdownNow();
        }

        JavaFrameDecoder decoder = decoder(4096);
        List<byte[]> frames = new ArrayList<>();
        decoder.accept(output.toByteArray(), frames::add);
        decoder.endOfInput();
        equal(2, frames.size(), "serialized write frame count");
        boolean firstOrder = Arrays.equals(first, frames.get(0)) && Arrays.equals(second, frames.get(1));
        boolean secondOrder = Arrays.equals(second, frames.get(0)) && Arrays.equals(first, frames.get(1));
        check(firstOrder || secondOrder, "concurrent writes remain whole frames");
    }

    private void blockingCompressionAndEncryption() throws Exception {
        JavaCompression compression = new JavaCompression(16, 4096, 4096, 1024);
        byte[] keyBytes = new byte[16];
        Arrays.fill(keyBytes, (byte) 0x6d);
        SecretKey key = new SecretKeySpec(keyBytes, "AES");
        byte[] packet = new byte[768];
        packet[0] = 0x31;
        for (int index = 1; index < packet.length; index++) {
            packet[index] = (byte) (index % 11);
        }

        TrackingOutput wire = new TrackingOutput();
        JavaPacketStream writer = new JavaPacketStream(new TrackingInput(new byte[0], 1), wire);
        writer.enableEncryption(cipher(Cipher.DECRYPT_MODE, key), cipher(Cipher.ENCRYPT_MODE, key));
        writer.enableCompression(compression);
        writer.writePacket(packet, 4096);

        JavaPacketStream reader = stream(new TrackingInput(wire.toByteArray(), 3));
        reader.enableEncryption(cipher(Cipher.DECRYPT_MODE, key), cipher(Cipher.ENCRYPT_MODE, key));
        reader.enableCompression(compression);
        bytes(packet, reader.readPacket(4096, JavaFrameDecoder.FrameAdmission.unlimited()),
                "compressed and encrypted packet round trip");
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

    private static JavaPacketStream stream(InputStream input) {
        return new JavaPacketStream(input, new TrackingOutput());
    }

    private static Cipher cipher(int mode, SecretKey key) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/CFB8/NoPadding");
        cipher.init(mode, key, new IvParameterSpec(key.getEncoded()));
        return cipher;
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

    private static final class TrackingInput extends InputStream {
        private final byte[] bytes;
        private final int maximumChunk;
        private int position;
        private boolean closed;

        private TrackingInput(byte[] bytes, int maximumChunk) {
            this.bytes = bytes.clone();
            if (maximumChunk < 1) {
                throw new IllegalArgumentException("maximumChunk must be positive");
            }
            this.maximumChunk = maximumChunk;
        }

        @Override
        public int read() {
            if (position == bytes.length) {
                return -1;
            }
            return bytes[position++] & 0xff;
        }

        @Override
        public int read(byte[] destination, int offset, int length) {
            java.util.Objects.checkFromIndexSize(offset, length, destination.length);
            if (length == 0) {
                return 0;
            }
            if (position == bytes.length) {
                return -1;
            }
            int count = Math.min(Math.min(length, maximumChunk), bytes.length - position);
            System.arraycopy(bytes, position, destination, offset, count);
            position += count;
            return count;
        }

        @Override
        public void close() {
            closed = true;
        }

        private int position() {
            return position;
        }

        private boolean closed() {
            return closed;
        }
    }

    private static class TrackingOutput extends OutputStream {
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private int flushes;
        private boolean closed;

        @Override
        public void write(int value) {
            bytes.write(value);
        }

        @Override
        public void write(byte[] source, int offset, int length) {
            bytes.write(source, offset, length);
        }

        @Override
        public void flush() {
            flushes++;
        }

        @Override
        public void close() {
            closed = true;
        }

        byte[] toByteArray() {
            return bytes.toByteArray();
        }

        private int flushes() {
            return flushes;
        }

        private boolean closed() {
            return closed;
        }
    }

    private static final class YieldingOutput extends TrackingOutput {
        @Override
        public void write(byte[] source, int offset, int length) {
            for (int index = 0; index < length; index++) {
                super.write(source[offset + index]);
                Thread.yield();
            }
        }
    }
}
