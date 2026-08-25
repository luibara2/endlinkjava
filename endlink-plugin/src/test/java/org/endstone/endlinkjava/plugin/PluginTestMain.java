/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import io.netty.util.ReferenceCountUtil;
import io.netty.buffer.Unpooled;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelChunkPacket;
import org.endstone.proxy.frontend.AuthenticatedFrontendIdentity;
import org.endstone.proxy.frontend.FrontendAcceptor;
import org.endstone.proxy.frontend.FrontendConnection;
import org.endstone.proxy.frontend.FrontendDescriptor;
import org.endstone.proxy.frontend.FrontendOpenRequest;
import org.endstone.proxy.frontend.FrontendOpenResult;
import org.endstone.proxy.frontend.FrontendTransport;
import org.endstone.proxy.config.ProxyConfig;
import org.endstone.proxy.plugin.PluginContext;
import org.endstone.proxy.plugin.PluginRuntime;
import org.endstone.proxy.plugin.TrustedListenerSpec;
import org.endstone.proxy.protocol.CanonicalProtocol;
import org.endstone.proxy.protocol.PacketTranslator;
import org.endstone.endlinkjava.auth.AuthenticatedProfile;
import org.endstone.endlinkjava.auth.AuthenticationException;
import org.endstone.endlinkjava.auth.JavaOnlineCrypto;
import org.endstone.endlinkjava.auth.ProfileProperty;
import org.endstone.endlinkjava.auth.SessionVerificationRequest;
import org.endstone.endlinkjava.auth.SessionVerifier;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.transport.JavaCompression;
import org.endstone.endlinkjava.transport.JavaFrameDecoder;
import org.endstone.endlinkjava.transport.JavaPacketReader;
import org.endstone.endlinkjava.transport.JavaPacketStream;
import org.endstone.endlinkjava.transport.JavaPacketWriter;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/** Executable loopback tests for the actual Endlink plugin listener and online-login composition. */
public final class PluginTestMain {
    private static final int PRE_AUTH_FRAME_BYTES = 8_192;
    private static final int FRAME_BYTES = 1_048_576;
    private static final int UNCOMPRESSED_BYTES = 1_048_576;
    private static final int EXPANSION_RATIO = 64;
    private static final JavaFrameDecoder.FrameAdmission UNLIMITED =
            JavaFrameDecoder.FrameAdmission.unlimited();

    private int passed;

    public static void main(String[] arguments) throws Exception {
        new PluginTestMain().runAll();
    }

    private void runAll() throws Exception {
        test("default configuration is materialized and bounded", this::defaultConfig);
        test("Endlink plugin lifecycle binds and closes listener", this::pluginLifecycle);
        test("status and ping round trip over a real socket", this::statusRoundTrip);
        test("absolute handshake deadline defeats slow trickle", this::slowHandshakeDeadline);
        test("per-address connection admission rejects socket floods", this::perAddressConnectionBound);
        test("listener close cannot miss a concurrently accepted socket", this::listenerCloseAcceptRace);
        test("shutdown never writes after its terminal login packet", this::shutdownFinalPacketOrdering);
        test("listener shutdown hard closes after its encryption request", this::shutdownAfterEncryptionRequest);
        test("malformed encryption response closes without plaintext", this::malformedEncryptionBoundary);
        test("partial encryption response closes without plaintext", this::partialEncryptionBoundary);
        test("absolute login deadline interrupts session verification", this::authenticationDeadline);
        test("online login uses canonical identity and direct Endlink frontend", this::authenticatedBridge);
        test("session verification failure is encrypted and fail closed", this::authenticationFailure);
        test("missing finish-configuration acknowledgment closes the session",
                this::configurationAcknowledgmentTimeout);
        test("a packet other than finish configuration fails closed in play state",
                this::configurationAcknowledgmentMismatch);
        System.out.println("EndlinkJava plugin tests passed: " + passed);
    }

    private void defaultConfig() throws Exception {
        Path directory = Files.createTempDirectory("endlinkjava-config-test-");
        try {
            EndlinkJavaConfig config = EndlinkJavaConfig.load(directory);
            equal("0.0.0.0", config.listenerAddress(), "default listener address");
            equal(25_565, config.listenerPort(), "default listener port");
            equal(80, config.maximumPlayers(), "default player bound");
            equal(4, config.maximumConnectionsPerAddress(), "default per-address connection bound");
            check(Files.isRegularFile(directory.resolve(EndlinkJavaConfig.FILE_NAME)), "config file created");
            EndlinkJavaConfig escapedStatus = testConfig(
                    25_565,
                    "\"".repeat(1_024),
                    Duration.ofSeconds(1),
                    4,
                    false
            );
            byte[] encodedStatus = new Java776ClientboundEncoder(UNCOMPRESSED_BYTES).statusResponse(
                    new Java776ClientboundEncoder.StatusSnapshot(
                            escapedStatus.statusDescription(),
                            escapedStatus.maximumPlayers(),
                            0
                    )
            );
            check(encodedStatus.length < PRE_AUTH_FRAME_BYTES,
                    "largest configured escaped status fits the pre-auth frame cap");
            expectThrows(
                    IllegalArgumentException.class,
                    () -> testConfig(
                            25_565,
                            "界".repeat(1_025),
                            Duration.ofSeconds(1),
                            4,
                            false
                    ),
                    "status descriptions above the safe bound are rejected"
            );
            expectThrows(
                    IllegalArgumentException.class,
                    () -> new EndlinkJavaConfig(
                            "127.0.0.1",
                            25_565,
                            100,
                            4,
                            "test",
                            256,
                            Duration.ofSeconds(1),
                            Duration.ofSeconds(1),
                            Duration.ofSeconds(1),
                            false,
                            120,
                            32,
                            12,
                            3,
                            Duration.ofSeconds(30)
                    ),
                    "one hundred players exceeds declared target"
            );
        } finally {
            deleteTree(directory);
        }
    }

    private void statusRoundTrip() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        SessionVerifier unusedVerifier = request -> {
            throw new AssertionError("status must not invoke authentication");
        };
        try (JavaTcpListener listener = listener(acceptor, unusedVerifier)) {
            try (Client client = Client.connect(listener.localAddress())) {
                client.send(handshake(776, listener.localAddress().getPort(), 1), PRE_AUTH_FRAME_BYTES);
                client.send(new byte[] {0}, PRE_AUTH_FRAME_BYTES);

                JavaPacketReader response = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
                equal(0, response.readVarInt(), "status response id");
                String json = response.readString(32_767);
                response.requireFullyRead();
                check(json.contains("\"protocol\":776"), "status advertises protocol 776");
                check(json.contains("Standalone test"), "status description");
                check(json.contains("\"online\":0"), "status excludes unauthenticated TCP sessions");

                JavaPacketWriter ping = new JavaPacketWriter(16);
                ping.writeVarInt(1).writeLong(0x1234_5678_9abc_def0L);
                client.send(ping.toByteArray(), PRE_AUTH_FRAME_BYTES);
                JavaPacketReader pong = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
                equal(1, pong.readVarInt(), "pong id");
                equal(0x1234_5678_9abc_def0L, pong.readLong(), "pong payload");
                pong.requireFullyRead();
            }
        }
        equal(0, acceptor.openCalls.get(), "status did not open Endlink frontend");
    }

    private void slowHandshakeDeadline() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        SessionVerifier unusedVerifier = request -> {
            throw new AssertionError("incomplete handshake must not invoke authentication");
        };
        try (JavaTcpListener listener = listener(
                acceptor,
                unusedVerifier,
                Duration.ofSeconds(1),
                4,
                false
        ); Socket socket = rawClient(listener.localAddress())) {
            OutputStream output = socket.getOutputStream();
            output.write(100);
            output.flush();
            long stopAt = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1_300);
            while (System.nanoTime() < stopAt) {
                try {
                    output.write(0);
                    output.flush();
                } catch (IOException expected) {
                    break;
                }
                Thread.sleep(125);
            }
            assertSocketClosed(socket, "absolute deadline closes a trickling frame");
            waitUntil(() -> listener.activeConnections() == 0, Duration.ofSeconds(2),
                    "trickling session retired");
        }
        equal(0, acceptor.openCalls.get(), "slow trickle never opens Endlink frontend");
    }

    private void perAddressConnectionBound() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        SessionVerifier unusedVerifier = request -> {
            throw new AssertionError("idle sockets must not invoke authentication");
        };
        try (JavaTcpListener listener = listener(
                acceptor,
                unusedVerifier,
                Duration.ofSeconds(5),
                1,
                false
        ); Socket first = rawClient(listener.localAddress())) {
            check(first.isConnected(), "first socket connected");
            waitUntil(() -> listener.activeConnections() == 1, Duration.ofSeconds(2),
                    "first address slot admitted");
            try (Socket rejected = rawClient(listener.localAddress())) {
                assertSocketClosed(rejected, "second socket from one address is rejected");
            }
            equal(1, listener.activeConnections(), "rejected socket does not consume a worker slot");
        }
    }

    private void listenerCloseAcceptRace() throws Exception {
        for (int iteration = 0; iteration < 16; iteration++) {
            RecordingAcceptor acceptor = new RecordingAcceptor();
            SessionVerifier unusedVerifier = request -> {
                throw new AssertionError("shutdown race must not invoke authentication");
            };
            JavaTcpListener listener = listener(acceptor, unusedVerifier);
            InetSocketAddress address = listener.localAddress();
            CountDownLatch start = new CountDownLatch(1);
            AtomicReference<Socket> connected = new AtomicReference<>();
            AtomicReference<Throwable> unexpected = new AtomicReference<>();
            Thread connector = new Thread(() -> {
                try {
                    start.await();
                    connected.set(rawClient(address));
                } catch (IOException expected) {
                    // Closing the listener is allowed to win the connect race.
                } catch (Throwable failure) {
                    unexpected.set(failure);
                }
            }, "endlinkjava-close-race-client-" + iteration);
            connector.setDaemon(true);
            connector.start();
            start.countDown();
            listener.close();
            connector.join(6_000);
            check(!connector.isAlive(), "racing connector terminates");
            Throwable failure = unexpected.get();
            if (failure != null) {
                throw new AssertionError("racing connector failed unexpectedly", failure);
            }
            Socket socket = connected.get();
            if (socket != null) {
                try (socket) {
                    assertSocketClosed(socket, "accepted socket cannot survive listener close");
                }
            }
            equal(0, listener.activeConnections(), "listener retains no raced session");
        }
    }

    private void shutdownAfterEncryptionRequest() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        SessionVerifier unusedVerifier = request -> {
            throw new AssertionError("shutdown before encryption must not invoke authentication");
        };
        JavaTcpListener listener = listener(acceptor, unusedVerifier);
        try (Client client = Client.connect(listener.localAddress())) {
            client.send(handshake(776, listener.localAddress().getPort(), 2), PRE_AUTH_FRAME_BYTES);
            client.send(loginStart("Player_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
            JavaPacketReader request = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
            equal(1, request.readVarInt(), "shutdown test encryption request id");
            equal(1, listener.activeConnections(), "login session is active before listener shutdown");
            listener.close();
            client.expectClosedWithoutPacket(
                    PRE_AUTH_FRAME_BYTES,
                    "shutdown emits no possibly-plaintext packet after the encryption request"
            );
            equal(0, listener.activeConnections(), "shutdown retires all listener sessions");
        } finally {
            listener.close();
        }
    }

    private void shutdownFinalPacketOrdering() throws Exception {
        for (int iteration = 0; iteration < 24; iteration++) {
            RecordingAcceptor acceptor = new RecordingAcceptor();
            SessionVerifier unusedVerifier = request -> {
                throw new AssertionError("shutdown ordering race must not invoke authentication");
            };
            JavaTcpListener listener = listener(acceptor, unusedVerifier);
            try (Client client = Client.connect(listener.localAddress())) {
                client.send(handshake(776, listener.localAddress().getPort(), 2), PRE_AUTH_FRAME_BYTES);
                client.send(loginStart("Player_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
                listener.close();

                boolean terminalDisconnectSeen = false;
                int packetsRead = 0;
                try {
                    for (; packetsRead < 3; packetsRead++) {
                        byte[] packet = client.readOrNull(PRE_AUTH_FRAME_BYTES);
                        if (packet == null) {
                            break;
                        }
                        check(!terminalDisconnectSeen, "no packet follows a terminal login disconnect");
                        int packetId = new JavaPacketReader(packet).readVarInt();
                        check(packetId == 0 || packetId == 1,
                                "shutdown emits only login disconnect or encryption request");
                        terminalDisconnectSeen = packetId == 0;
                    }
                } catch (SocketTimeoutException exception) {
                    throw new AssertionError("shutdown-ordering socket remained open", exception);
                } catch (IOException expected) {
                    // A reset is a valid terminal outcome.
                }
                check(packetsRead < 3, "shutdown output is bounded");
            } finally {
                listener.close();
            }
        }
    }

    private void malformedEncryptionBoundary() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        SessionVerifier unusedVerifier = request -> {
            throw new AssertionError("invalid RSA material must not invoke authentication");
        };
        try (JavaTcpListener listener = listener(acceptor, unusedVerifier);
                Client client = Client.connect(listener.localAddress())) {
            client.send(handshake(776, listener.localAddress().getPort(), 2), PRE_AUTH_FRAME_BYTES);
            client.send(loginStart("Player_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
            JavaPacketReader request = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
            equal(1, request.readVarInt(), "malformed-response encryption request id");

            JavaPacketWriter malformed = new JavaPacketWriter(16);
            malformed.writeVarInt(1).writeByteArray(new byte[] {1}, 256).writeByteArray(new byte[] {2}, 256);
            client.send(malformed.toByteArray(), PRE_AUTH_FRAME_BYTES);
            client.expectClosedWithoutPacket(PRE_AUTH_FRAME_BYTES,
                    "server emits no plaintext after receiving an encryption response");
        }
        equal(0, acceptor.openCalls.get(), "malformed encryption never opens Endlink frontend");
    }

    private void partialEncryptionBoundary() throws Exception {
        List<byte[]> fragments = List.of(
                new byte[] {(byte) 0x80},
                new byte[] {5, 1}
        );
        for (byte[] fragment : fragments) {
            RecordingAcceptor acceptor = new RecordingAcceptor();
            SessionVerifier unusedVerifier = request -> {
                throw new AssertionError("partial encryption material must not invoke authentication");
            };
            JavaTcpListener listener = listener(acceptor, unusedVerifier);
            try (Client client = Client.connect(listener.localAddress())) {
                client.send(handshake(776, listener.localAddress().getPort(), 2), PRE_AUTH_FRAME_BYTES);
                client.send(loginStart("Player_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
                JavaPacketReader request = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
                equal(1, request.readVarInt(), "partial-response encryption request id");
                client.writeRaw(fragment);
                listener.close();
                client.expectClosedWithoutPacket(
                        PRE_AUTH_FRAME_BYTES,
                        "partial encryption response never causes a plaintext disconnect"
                );
            } finally {
                listener.close();
            }
            equal(0, acceptor.openCalls.get(), "partial encryption response never opens Endlink frontend");
        }
    }

    private void authenticationDeadline() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        CountDownLatch verifierEntered = new CountDownLatch(1);
        CountDownLatch verifierInterrupted = new CountDownLatch(1);
        CountDownLatch neverComplete = new CountDownLatch(1);
        SessionVerifier slowVerifier = request -> {
            verifierEntered.countDown();
            try {
                neverComplete.await();
            } catch (InterruptedException exception) {
                verifierInterrupted.countDown();
                Thread.currentThread().interrupt();
                throw new AuthenticationException(
                        AuthenticationException.Reason.INTERRUPTED,
                        "synthetic verifier interruption",
                        exception
                );
            }
            throw new AssertionError("synthetic verifier should only finish through interruption");
        };

        try (JavaTcpListener listener = listener(
                acceptor,
                slowVerifier,
                Duration.ofSeconds(5),
                Duration.ofSeconds(2),
                4,
                false
        ); Client client = Client.connect(listener.localAddress())) {
            client.send(handshake(776, listener.localAddress().getPort(), 2), PRE_AUTH_FRAME_BYTES);
            client.send(loginStart("Player_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
            client.completeEncryptionHandshake();
            check(verifierEntered.await(2, TimeUnit.SECONDS), "slow verifier was entered");
            client.expectClosedWithoutPacket(
                    PRE_AUTH_FRAME_BYTES,
                    "absolute login deadline closes an authenticating socket"
            );
            check(verifierInterrupted.await(2, TimeUnit.SECONDS), "login deadline interrupts verifier work");
            waitUntil(() -> listener.activeConnections() == 0, Duration.ofSeconds(2),
                    "deadline-expired authentication session retired");
        }
        equal(0, acceptor.openCalls.get(), "deadline-expired authentication never opens Endlink frontend");
    }

    private void pluginLifecycle() throws Exception {
        Path directory = Files.createTempDirectory("endlinkjava-plugin-test-");
        int port = unusedPort();
        Files.writeString(directory.resolve(EndlinkJavaConfig.FILE_NAME), """
                listener-address=127.0.0.1
                listener-port=%d
                max-java-players=8
                max-connections-per-address=4
                status-description=Lifecycle test
                compression-threshold=256
                handshake-timeout-seconds=5
                login-timeout-seconds=5
                configuration-timeout-seconds=5
                verify-client-ip=false
                auth-global-attempts-per-minute=120
                auth-global-burst=32
                auth-address-attempts-per-minute=12
                auth-address-burst=3
                auth-upstream-backoff-seconds=30
                """.formatted(port));
        RecordingAcceptor acceptor = new RecordingAcceptor();
        List<String> log = new java.util.concurrent.CopyOnWriteArrayList<>();
        EndlinkJavaPlugin plugin = new EndlinkJavaPlugin();
        try {
            plugin.onEnable(new TestPluginContext(directory, log));
            PluginRuntime runtime = () -> descriptor -> {
                equal("java", descriptor.id(), "registered frontend id");
                equal("*", descriptor.namePrefix(), "registered prefix");
                return acceptor;
            };
            plugin.onProxyReady(runtime);
            try (Client client = Client.connect(new InetSocketAddress("127.0.0.1", port))) {
                client.send(handshake(776, port, 1), PRE_AUTH_FRAME_BYTES);
                client.send(new byte[] {0}, PRE_AUTH_FRAME_BYTES);
                JavaPacketReader status = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
                equal(0, status.readVarInt(), "lifecycle status id");
                check(status.readString(32_767).contains("Lifecycle test"), "configured description used");
            }
            check(Files.isDirectory(directory.resolve("protocols")), "protocol module directory created");
            check(log.stream().anyMatch(message -> message.contains("online authentication required")),
                    "listener startup logged");
        } finally {
            plugin.onDisable();
            deleteTree(directory);
        }
        check(Boolean.TRUE.equals(acceptor.closed.get()), "frontend acceptor closed on disable");
        expectThrows(
                IOException.class,
                () -> Client.connect(new InetSocketAddress("127.0.0.1", port)),
                "listener no longer accepts after disable"
        );
    }

    private void authenticatedBridge() throws Exception {
        UUID claimedId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        UUID canonicalId = UUID.fromString("01234567-89ab-cdef-0123-456789abcdef");
        AuthenticatedProfile canonical = new AuthenticatedProfile(
                canonicalId,
                "Canonical_1",
                List.of(new ProfileProperty("textures", "value", "signature"))
        );
        AtomicReference<SessionVerificationRequest> verification = new AtomicReference<>();
        SessionVerifier verifier = request -> {
            verification.set(request);
            return canonical;
        };
        RecordingAcceptor acceptor = new RecordingAcceptor();
        acceptor.connection.throwAfterClose = true;

        try (JavaTcpListener listener = listener(acceptor, verifier);
                Client client = Client.connect(listener.localAddress())) {
            client.send(handshake(776, 24_444, 2), PRE_AUTH_FRAME_BYTES);
            client.send(loginStart("canonical_1", claimedId), PRE_AUTH_FRAME_BYTES);
            client.completeEncryptionHandshake();

            JavaPacketReader compressionPacket = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
            equal(3, compressionPacket.readVarInt(), "set compression id");
            int threshold = compressionPacket.readVarInt();
            equal(256, threshold, "compression threshold");
            compressionPacket.requireFullyRead();
            client.enableCompression(threshold);

            JavaPacketReader success = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(2, success.readVarInt(), "login success id");
            equal(canonicalId, success.readUuid(), "Mojang UUID replaces claimed UUID");
            equal("Canonical_1", success.readString(16), "Mojang name replaces claimed name");
            equal(1, success.readVarInt(), "profile property count");
            equal("textures", success.readString(64), "profile property name");
            equal("value", success.readString(32_767), "profile property value");
            check(success.readBoolean(), "profile property signature present");
            equal("signature", success.readString(32_767), "profile property signature");
            UUID connectionSessionId = success.readUuid();
            check(!connectionSessionId.equals(new UUID(0, 0)), "connection session id is non-nil");
            success.requireFullyRead();

            client.send(new byte[] {3}, FRAME_BYTES);
            assertBrandMessage(client.read(FRAME_BYTES));
            assertKnownPackOffer(client.read(FRAME_BYTES));
            client.send(clientSettings("cs_CZ"), FRAME_BYTES);
            client.send(selectedCorePack(), FRAME_BYTES);
            assertFeatureOffer(client.read(FRAME_BYTES));
            assertEmptyTags(client.read(FRAME_BYTES));

            assertFinishConfiguration(client.read(FRAME_BYTES));
            client.send(new byte[] {0x03}, FRAME_BYTES);

            JavaPacketReader disconnect = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x20, disconnect.readVarInt(), "play disconnect id");
            String disconnectReason = readPlainNbtText(disconnect.readRemaining());
            check(disconnectReason.contains("authenticated successfully"),
                    "development boundary is explicit: " + disconnectReason);
            client.expectClosedWithoutPacket(FRAME_BYTES, "no packet follows the terminal play disconnect");

            check(acceptor.opened.await(5, TimeUnit.SECONDS), "frontend opened");
            waitUntil(() -> listener.activeConnections() == 0, Duration.ofSeconds(2),
                    "socket/session cleanup survives a throwing Endlink close");
        }

        SessionVerificationRequest verifyRequest = verification.get();
        check(verifyRequest != null, "session verifier invoked");
        equal("canonical_1", verifyRequest.username(), "login name used only for session lookup");
        check(!verifyRequest.serverDigest().isBlank(), "signed server digest supplied");
        check(!verifyRequest.includesRemoteAddress(), "client IP verification follows secure default setting");

        FrontendOpenRequest opened = acceptor.request.get();
        equal(canonicalId, opened.identity().accountId(), "Endlink receives canonical Mojang UUID");
        equal("Canonical_1", opened.identity().accountName(), "Endlink receives canonical Mojang name");
        equal("cs_CZ", opened.locale(), "Endlink receives Java locale");
        equal("localhost:24444", opened.virtualHost(), "virtual host retains selected port");
        equal("*", acceptor.descriptor().namePrefix(), "Endlink applies Java presentation prefix");
        check(acceptor.releasedPacket.get(), "discarded reference-counted packet was released");
        check(acceptor.connection.closeCalls.get() == 1, "frontend connection closed exactly once");
    }

    private void authenticationFailure() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        SessionVerifier verifier = request -> {
            throw new AuthenticationException(
                    AuthenticationException.Reason.NOT_AUTHENTICATED,
                    "synthetic authentication miss"
            );
        };
        try (JavaTcpListener listener = listener(acceptor, verifier);
                Client client = Client.connect(listener.localAddress())) {
            client.send(handshake(776, listener.localAddress().getPort(), 2), PRE_AUTH_FRAME_BYTES);
            client.send(loginStart("Player_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
            client.completeEncryptionHandshake();

            JavaPacketReader disconnect = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
            equal(0, disconnect.readVarInt(), "login disconnect id");
            check(disconnect.readString(32_767).contains("authentication failed"),
                    "authentication miss fails closed");
            disconnect.requireFullyRead();
        }
        equal(0, acceptor.openCalls.get(), "failed authentication never opens Endlink frontend");
    }

    private void configurationAcknowledgmentTimeout() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(
                        acceptor,
                        canonicalVerifier(),
                        Duration.ofSeconds(5),
                        Duration.ofSeconds(5),
                        Duration.ofMillis(750),
                        4,
                        false
                );
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());

            // The client never sends Finish Configuration; only the absolute deadline can end this.
            waitUntil(() -> listener.activeConnections() == 0, Duration.ofSeconds(4),
                    "unacknowledged configuration is retired by its absolute deadline");
            client.expectClosedWithoutPacket(FRAME_BYTES, "deadline close emits no further packet");
        }
        equal(1, acceptor.connection.closeCalls.get(), "frontend closed exactly once after the deadline");
    }

    private void configurationAcknowledgmentMismatch() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());

            // Outbound is already PLAY, so the refusal must use the Play Disconnect identifier.
            client.send(new byte[] {0x2c}, FRAME_BYTES);
            JavaPacketReader disconnect = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x20, disconnect.readVarInt(), "play disconnect id");
            check(readPlainNbtText(disconnect.readRemaining()).contains("Invalid Java protocol sequence"),
                    "invalid acknowledgment fails closed");
            client.expectClosedWithoutPacket(FRAME_BYTES, "no packet follows the refusal");
            waitUntil(() -> listener.activeConnections() == 0, Duration.ofSeconds(2), "session retired");
        }
        equal(1, acceptor.connection.closeCalls.get(), "frontend closed exactly once after the refusal");
    }

    private static SessionVerifier canonicalVerifier() {
        AuthenticatedProfile canonical = new AuthenticatedProfile(
                UUID.fromString("01234567-89ab-cdef-0123-456789abcdef"),
                "Canonical_1",
                List.of()
        );
        return request -> canonical;
    }

    /** Drives one client through login and configuration up to the clientbound Finish Configuration. */
    private static void completeAuthenticatedConfiguration(Client client, int port) throws Exception {
        client.send(handshake(776, port, 2), PRE_AUTH_FRAME_BYTES);
        client.send(loginStart("canonical_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
        client.completeEncryptionHandshake();

        JavaPacketReader compression = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
        equal(3, compression.readVarInt(), "set compression id");
        client.enableCompression(compression.readVarInt());

        JavaPacketReader success = new JavaPacketReader(client.read(FRAME_BYTES));
        equal(2, success.readVarInt(), "login success id");
        client.send(new byte[] {3}, FRAME_BYTES);

        assertBrandMessage(client.read(FRAME_BYTES));
        assertKnownPackOffer(client.read(FRAME_BYTES));
        client.send(clientSettings("en_US"), FRAME_BYTES);
        client.send(selectedCorePack(), FRAME_BYTES);
        assertFeatureOffer(client.read(FRAME_BYTES));
        assertEmptyTags(client.read(FRAME_BYTES));
        assertFinishConfiguration(client.read(FRAME_BYTES));
    }

    private static JavaTcpListener listener(RecordingAcceptor acceptor, SessionVerifier verifier)
            throws Exception {
        return listener(acceptor, verifier, Duration.ofSeconds(5), 4, false);
    }

    private static JavaTcpListener listener(
            RecordingAcceptor acceptor,
            SessionVerifier verifier,
            Duration handshakeTimeout,
            int maximumConnectionsPerAddress,
            boolean verifyClientIp
    ) throws Exception {
        return listener(
                acceptor,
                verifier,
                handshakeTimeout,
                Duration.ofSeconds(5),
                maximumConnectionsPerAddress,
                verifyClientIp
        );
    }

    private static JavaTcpListener listener(
            RecordingAcceptor acceptor,
            SessionVerifier verifier,
            Duration handshakeTimeout,
            Duration loginTimeout,
            int maximumConnectionsPerAddress,
            boolean verifyClientIp
    ) throws Exception {
        return listener(
                acceptor,
                verifier,
                handshakeTimeout,
                loginTimeout,
                Duration.ofSeconds(5),
                maximumConnectionsPerAddress,
                verifyClientIp
        );
    }

    private static JavaTcpListener listener(
            RecordingAcceptor acceptor,
            SessionVerifier verifier,
            Duration handshakeTimeout,
            Duration loginTimeout,
            Duration configurationTimeout,
            int maximumConnectionsPerAddress,
            boolean verifyClientIp
    ) throws Exception {
        int port = unusedPort();
        acceptor.port.set(port);
        EndlinkJavaConfig config = testConfig(
                port,
                "Standalone test",
                handshakeTimeout,
                loginTimeout,
                configurationTimeout,
                maximumConnectionsPerAddress,
                verifyClientIp
        );
        KeyPair keyPair = JavaOnlineCrypto.generateRsaKeyPair();
        JavaTcpListener listener = new JavaTcpListener(
                config,
                acceptor,
                keyPair,
                verifier,
                ignored -> { }
        );
        listener.start();
        return listener;
    }

    private static EndlinkJavaConfig testConfig(
            int port,
            String description,
            Duration handshakeTimeout,
            int maximumConnectionsPerAddress,
            boolean verifyClientIp
    ) {
        return testConfig(
                port,
                description,
                handshakeTimeout,
                Duration.ofSeconds(5),
                maximumConnectionsPerAddress,
                verifyClientIp
        );
    }

    private static EndlinkJavaConfig testConfig(
            int port,
            String description,
            Duration handshakeTimeout,
            Duration loginTimeout,
            int maximumConnectionsPerAddress,
            boolean verifyClientIp
    ) {
        return testConfig(
                port,
                description,
                handshakeTimeout,
                loginTimeout,
                Duration.ofSeconds(5),
                maximumConnectionsPerAddress,
                verifyClientIp
        );
    }

    private static EndlinkJavaConfig testConfig(
            int port,
            String description,
            Duration handshakeTimeout,
            Duration loginTimeout,
            Duration configurationTimeout,
            int maximumConnectionsPerAddress,
            boolean verifyClientIp
    ) {
        return new EndlinkJavaConfig(
                "127.0.0.1",
                port,
                8,
                maximumConnectionsPerAddress,
                description,
                256,
                handshakeTimeout,
                loginTimeout,
                configurationTimeout,
                verifyClientIp,
                120,
                32,
                12,
                3,
                Duration.ofSeconds(30)
        );
    }

    private static Socket rawClient(InetSocketAddress address) throws IOException {
        Socket socket = new Socket();
        socket.connect(address, 5_000);
        socket.setSoTimeout(3_000);
        socket.setTcpNoDelay(true);
        return socket;
    }

    private static void assertSocketClosed(Socket socket, String detail) throws Exception {
        try {
            equal(-1, socket.getInputStream().read(), detail);
        } catch (SocketTimeoutException exception) {
            throw new AssertionError(detail + "; socket remained open", exception);
        } catch (IOException expected) {
            // A reset is also a valid hard-close outcome when unread hostile input remains queued.
        }
    }

    private static int unusedPort() throws IOException {
        InetAddress loopback = InetAddress.getByAddress(new byte[] {127, 0, 0, 1});
        try (ServerSocket socket = new ServerSocket(0, 1, loopback)) {
            return socket.getLocalPort();
        }
    }

    private static byte[] handshake(int protocol, int port, int intent) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(128);
        packet.writeVarInt(0)
                .writeVarInt(protocol)
                .writeString("localhost", 255)
                .writeShort(port)
                .writeVarInt(intent);
        return packet.toByteArray();
    }

    private static byte[] loginStart(String name, UUID claimedId) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(64);
        packet.writeVarInt(0).writeString(name, 16).writeUuid(claimedId);
        return packet.toByteArray();
    }

    private static byte[] clientSettings(String locale) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(128);
        packet.writeVarInt(0)
                .writeString(locale, 32)
                .writeByte(12)
                .writeVarInt(0)
                .writeBoolean(true)
                .writeByte(0x7f)
                .writeVarInt(1)
                .writeBoolean(false)
                .writeBoolean(true)
                .writeVarInt(2);
        return packet.toByteArray();
    }

    private static byte[] selectedCorePack() throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(128);
        packet.writeVarInt(7)
                .writeVarInt(1)
                .writeString("minecraft", 128)
                .writeString("core", 128)
                .writeString("26.2", 128);
        return packet.toByteArray();
    }

    private static void assertKnownPackOffer(byte[] packet) throws Exception {
        JavaPacketReader reader = new JavaPacketReader(packet);
        equal(0x0e, reader.readVarInt(), "known-pack offer id");
        equal(1, reader.readVarInt(), "known-pack count");
        equal("minecraft", reader.readString(128), "known-pack namespace");
        equal("core", reader.readString(128), "known-pack id");
        equal("26.2", reader.readString(128), "known-pack version");
        reader.requireFullyRead();
    }

    private static void assertBrandMessage(byte[] packet) throws Exception {
        JavaPacketReader reader = new JavaPacketReader(packet);
        equal(0x01, reader.readVarInt(), "configuration plugin message id");
        equal(Java776ClientboundEncoder.BRAND_CHANNEL, reader.readString(256), "brand channel");
        JavaPacketReader payload = new JavaPacketReader(reader.readRemaining());
        equal(Java776ClientboundEncoder.BRAND, payload.readString(128), "advertised brand");
        payload.requireFullyRead();
    }

    private static void assertEmptyTags(byte[] packet) throws Exception {
        JavaPacketReader reader = new JavaPacketReader(packet);
        equal(0x0d, reader.readVarInt(), "tags id");
        equal(0, reader.readVarInt(), "pending catalog tags no registry");
        reader.requireFullyRead();
    }

    private static void assertFinishConfiguration(byte[] packet) throws Exception {
        JavaPacketReader reader = new JavaPacketReader(packet);
        equal(0x03, reader.readVarInt(), "clientbound finish configuration id");
        reader.requireFullyRead();
    }

    private static void assertFeatureOffer(byte[] packet) throws Exception {
        JavaPacketReader reader = new JavaPacketReader(packet);
        equal(0x0c, reader.readVarInt(), "feature offer id");
        equal(1, reader.readVarInt(), "feature count");
        equal(Java776ClientboundEncoder.VANILLA_FEATURE, reader.readString(128), "vanilla feature");
        reader.requireFullyRead();
    }

    private static String readPlainNbtText(byte[] data) throws Exception {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(data))) {
            equal(10, input.readUnsignedByte(), "NBT root compound");
            equal(8, input.readUnsignedByte(), "NBT type tag");
            equal("type", input.readUTF(), "NBT type name");
            equal("text", input.readUTF(), "NBT component type");
            equal(8, input.readUnsignedByte(), "NBT text tag");
            equal("text", input.readUTF(), "NBT text name");
            String text = input.readUTF();
            equal(0, input.readUnsignedByte(), "NBT compound end");
            equal(0, input.available(), "NBT trailing bytes");
            return text;
        }
    }

    private void test(String name, ThrowingRunnable operation) throws Exception {
        try {
            operation.run();
            passed++;
        } catch (Throwable failure) {
            throw new AssertionError("Test failed: " + name, failure);
        }
    }

    private static void deleteTree(Path root) throws IOException {
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    private static void expectThrows(
            Class<? extends Throwable> expected,
            ThrowingRunnable operation,
            String detail
    ) throws Exception {
        try {
            operation.run();
        } catch (Throwable failure) {
            if (expected.isInstance(failure)) {
                return;
            }
            throw new AssertionError(detail + "; caught " + failure, failure);
        }
        throw new AssertionError(detail + "; expected " + expected.getSimpleName());
    }

    private static void equal(Object expected, Object actual, String detail) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(detail + "; expected=" + expected + " actual=" + actual);
        }
    }

    private static void check(boolean condition, String detail) {
        if (!condition) {
            throw new AssertionError(detail);
        }
    }

    private static void waitUntil(BooleanSupplier condition, Duration timeout, String detail) throws Exception {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        check(condition.getAsBoolean(), detail);
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static final class Client implements AutoCloseable {
        private final Socket socket;
        private final JavaPacketStream packets;

        private Client(Socket socket) throws IOException {
            this.socket = socket;
            packets = new JavaPacketStream(socket.getInputStream(), socket.getOutputStream());
        }

        static Client connect(InetSocketAddress address) throws IOException {
            Socket socket = new Socket();
            socket.connect(address, 5_000);
            socket.setSoTimeout(5_000);
            socket.setTcpNoDelay(true);
            return new Client(socket);
        }

        void send(byte[] packet, int maximumFrameBytes) throws IOException {
            packets.writePacket(packet, maximumFrameBytes);
        }

        void writeRaw(byte[] bytes) throws IOException {
            socket.getOutputStream().write(bytes);
            socket.getOutputStream().flush();
        }

        byte[] read(int maximumFrameBytes) throws IOException {
            byte[] packet = packets.readPacket(maximumFrameBytes, UNLIMITED);
            if (packet == null) {
                throw new IOException("server closed before expected packet");
            }
            return packet;
        }

        byte[] readOrNull(int maximumFrameBytes) throws IOException {
            return packets.readPacket(maximumFrameBytes, UNLIMITED);
        }

        void expectClosedWithoutPacket(int maximumFrameBytes, String detail) throws Exception {
            try {
                equal(null, packets.readPacket(maximumFrameBytes, UNLIMITED), detail);
            } catch (SocketTimeoutException exception) {
                throw new AssertionError(detail + "; socket remained open", exception);
            } catch (IOException expected) {
                // A reset still proves that no framed plaintext packet was received.
            }
        }

        void completeEncryptionHandshake() throws Exception {
            JavaPacketReader request = new JavaPacketReader(read(PRE_AUTH_FRAME_BYTES));
            equal(1, request.readVarInt(), "encryption request id");
            equal("", request.readString(20), "empty server id");
            byte[] publicKeyBytes = request.readByteArray(2_048);
            byte[] verifyToken = request.readByteArray(32);
            equal(4, verifyToken.length, "verify-token length");
            check(request.readBoolean(), "server requires authentication");
            request.requireFullyRead();

            PublicKey publicKey = KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(publicKeyBytes));
            byte[] secretBytes = new byte[JavaOnlineCrypto.AES_SECRET_BYTES];
            for (int index = 0; index < secretBytes.length; index++) {
                secretBytes[index] = (byte) (index * 11 + 7);
            }
            JavaPacketWriter response = new JavaPacketWriter(300);
            response.writeVarInt(1)
                    .writeByteArray(rsaEncrypt(publicKey, secretBytes), 256)
                    .writeByteArray(rsaEncrypt(publicKey, verifyToken), 256);
            send(response.toByteArray(), PRE_AUTH_FRAME_BYTES);

            SecretKey sharedSecret = new SecretKeySpec(secretBytes, "AES");
            packets.enableEncryption(
                    JavaOnlineCrypto.newDecryptCipher(sharedSecret),
                    JavaOnlineCrypto.newEncryptCipher(sharedSecret)
            );
            Arrays.fill(secretBytes, (byte) 0);
        }

        void enableCompression(int threshold) {
            packets.enableCompression(new JavaCompression(
                    threshold,
                    FRAME_BYTES,
                    UNCOMPRESSED_BYTES,
                    EXPANSION_RATIO
            ));
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }

        private static byte[] rsaEncrypt(PublicKey key, byte[] value) throws Exception {
            Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            return cipher.doFinal(value);
        }
    }

    private static final class RecordingAcceptor implements FrontendAcceptor {
        private final FrontendDescriptor descriptor = new FrontendDescriptor(
                "java",
                CanonicalProtocol.V1_26_40,
                "*"
        );
        private final AtomicInteger openCalls = new AtomicInteger();
        private final AtomicInteger port = new AtomicInteger();
        private final AtomicReference<FrontendOpenRequest> request = new AtomicReference<>();
        private final CountDownLatch opened = new CountDownLatch(1);
        private final RecordingConnection connection = new RecordingConnection();
        private final AtomicReference<Boolean> closed = new AtomicReference<>(false);
        private final AtomicReference<Boolean> releasedPacket = new AtomicReference<>(false);

        @Override
        public FrontendDescriptor descriptor() {
            return descriptor;
        }

        @Override
        public FrontendOpenResult open(FrontendOpenRequest openRequest, FrontendTransport transport) {
            openCalls.incrementAndGet();
            request.set(openRequest);
            connection.identity = openRequest.identity();
            connection.address = openRequest.clientAddress();
            LevelChunkPacket packet = new LevelChunkPacket();
            packet.setData(Unpooled.buffer(0));
            transport.sendToFrontend(packet);
            releasedPacket.set(packet.refCnt() == 0);
            opened.countDown();
            return new FrontendOpenResult.Accepted(connection);
        }

        @Override
        public void close() {
            closed.set(true);
        }
    }

    private record TestPluginContext(Path dataFolder, List<String> messages) implements PluginContext {
        @Override
        public ProxyConfig proxyConfig() {
            return null;
        }

        @Override
        public void info(String message) {
            messages.add(message);
        }

        @Override
        public void addProtocolUpgrade(
                CanonicalProtocol older,
                CanonicalProtocol newer,
                PacketTranslator translator
        ) {
            throw new AssertionError("EndlinkJava must not register a Bedrock protocol upgrade");
        }

        @Override
        public void addTrustedListener(TrustedListenerSpec spec) {
            throw new AssertionError("EndlinkJava must not register a loopback trusted listener");
        }
    }

    private static final class RecordingConnection implements FrontendConnection {
        private final AtomicInteger closeCalls = new AtomicInteger();
        private volatile AuthenticatedFrontendIdentity identity;
        private volatile InetSocketAddress address;
        private volatile boolean open = true;
        private volatile boolean throwAfterClose;

        @Override
        public String frontendId() {
            return "java";
        }

        @Override
        public AuthenticatedFrontendIdentity identity() {
            return identity;
        }

        @Override
        public InetSocketAddress clientAddress() {
            return address;
        }

        @Override
        public boolean sendToProxy(BedrockPacket packet) {
            ReferenceCountUtil.release(packet);
            return open;
        }

        @Override
        public boolean isOpen() {
            return open;
        }

        @Override
        public Optional<String> backendName() {
            return Optional.empty();
        }

        @Override
        public void close(CharSequence reason) {
            if (open) {
                open = false;
                closeCalls.incrementAndGet();
                if (throwAfterClose) {
                    throw new IllegalStateException("synthetic Endlink close failure");
                }
            }
        }
    }
}
