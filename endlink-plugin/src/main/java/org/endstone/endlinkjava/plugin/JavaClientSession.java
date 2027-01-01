/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import io.netty.util.ReferenceCountUtil;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.DisconnectPacket;
import org.endstone.proxy.frontend.AuthenticatedFrontendIdentity;
import org.endstone.proxy.frontend.FrontendAcceptor;
import org.endstone.proxy.frontend.FrontendConnection;
import org.endstone.proxy.frontend.FrontendOpenRequest;
import org.endstone.proxy.frontend.FrontendOpenResult;
import org.endstone.proxy.frontend.FrontendTransport;
import org.endstone.endlinkjava.auth.AuthenticatedProfile;
import org.endstone.endlinkjava.auth.AuthenticationAdmission;
import org.endstone.endlinkjava.auth.AuthenticationException;
import org.endstone.endlinkjava.auth.JavaLoginChallenge;
import org.endstone.endlinkjava.auth.JavaKeyExchange;
import org.endstone.endlinkjava.auth.JavaOnlineCrypto;
import org.endstone.endlinkjava.auth.SessionVerificationRequest;
import org.endstone.endlinkjava.auth.SessionVerifier;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776Text;
import org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog;
import org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.RegistryData;
import org.endstone.endlinkjava.protocol.latest.Java776Facts;
import org.endstone.endlinkjava.protocol.latest.JavaWireVersion;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ClientSettings;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.DecodedServerbound;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.EncryptionResponse;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.KeyResponse;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.OptionsApplied;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.FinishConfiguration;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.Handshake;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.HandshakeIntent;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.LoginAcknowledged;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.LoginProfile;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.LoginStart;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.PingRequest;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.PluginMessage;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ProfileProperty;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.SelectedKnownPacks;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.StatusRequest;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.UnhandledPacket;
import org.endstone.endlinkjava.protocol.latest.Java776ServerboundDecoder;
import org.endstone.endlinkjava.protocol.latest.LatestJavaProtocolAdapter;
import org.endstone.endlinkjava.transport.JavaCompression;
import org.endstone.endlinkjava.transport.JavaConnectionPhase;
import org.endstone.endlinkjava.transport.JavaFrameDecoder;
import org.endstone.endlinkjava.transport.JavaPacketStream;
import org.endstone.endlinkjava.transport.JavaProtocolException;
import org.endstone.endlinkjava.transport.JavaProtocolState;
import org.endstone.endlinkjava.transport.JavaTrafficLimiter;

import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.security.KeyPair;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import javax.crypto.SecretKey;

/** One stateful Java TCP login, tied to exactly one authenticated Endlink frontend session. */
final class JavaClientSession implements Runnable, AutoCloseable {
    private static final int PRE_AUTH_FRAME_BYTES = 8_192;
    private static final int STATUS_FRAME_BYTES = 128 * 1024;
    private static final int FRAME_BYTES = 1_048_576;
    static final int UNCOMPRESSED_BYTES = 1_048_576;
    // Legitimate chunk data compresses far better than 64:1 - a column of uniform sections and
    // constant sky light routinely exceeds 500:1 - so a ratio that low rejects real traffic. The
    // bounds that actually cap work are the absolute decompressed size and the decoded-byte rate
    // limiter, both checked before any allocation or inflate; this stays as a third, looser layer.
    private static final int EXPANSION_RATIO = 1_024;
    private static final int FRAME_RATE = 200;
    private static final int FRAME_BURST = 1_200;
    private static final long BYTE_RATE = 2L * 1_024 * 1_024;
    private static final long BYTE_BURST = 4L * 1_024 * 1_024;
    private static final int MAX_CONFIGURATION_PACKETS = 16;
    private static final String NOT_LISTED_REASON = "Java account is not on the allowlist";
    private static final String FULL_REASON = "The server is full for Java players";
    private static final String NO_ROOM_REASON = "The server is full";
    static final String RELOAD_REASON =
            "Java support is restarting for an update.\nYou can join again in a few seconds.";
    private static final String FRONTEND_STOPPED = "Direct frontend stopped";
    private static final String LEAVE_REASON = "Java connection closed";
    private static final int MAX_PENDING_BACKEND_PACKETS = 512;

    private final Socket socket;
    private final EndlinkJavaConfig config;
    private final FrontendAcceptor frontendAcceptor;
    private final KeyPair loginKeyPair;
    private final SessionVerifier sessionVerifier;
    private final JavaAllowlist allowlist;
    private final String serverIcon;
    private final AuthenticationAdmission authenticationAdmission;
    private final IntSupplier activeConnections;
    private final ProxyRoom room;
    private final ScheduledExecutorService deadlineScheduler;
    private final Consumer<String> logger;
    private final Consumer<JavaClientSession> closeListener;
    private final Object lifecycleLock = new Object();
    /** The signed skin this session lent {@link JavaProfileSkins}, and whose, until it closes. */
    private List<ProfileProperty> registeredSkin;
    private String registeredSkinOwner;
    private final Object outboundProtocolLock = new Object();
    private final Object runnerLifecycleLock = new Object();
    private final JavaProtocolState state = new JavaProtocolState();
    private final Java776ServerboundDecoder decoder = new Java776ServerboundDecoder();
    private final Java776ClientboundEncoder encoder = new Java776ClientboundEncoder(UNCOMPRESSED_BYTES);
    private final JavaFrameDecoder.FrameAdmission admission = new JavaTrafficLimiter(
            FRAME_RATE,
            FRAME_BURST,
            BYTE_RATE,
            BYTE_BURST
    );
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicBoolean encryptionBoundaryEntered = new AtomicBoolean();
    private final AtomicBoolean encryptionEstablished = new AtomicBoolean();
    private final AtomicReference<JavaLoginChallenge> challenge = new AtomicReference<>();
    private final AtomicReference<Thread> runnerThread = new AtomicReference<>();
    private final java.util.Set<String> unhandledLogged =
            java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** Backend packets that arrived before the play state existed. Guarded by lifecycleLock. */
    private final java.util.List<BedrockPacket> pendingBackendPackets = new java.util.ArrayList<>();

    private volatile JavaPacketStream packets;
    private volatile JavaPlaySession playSession;
    /**
     * The thread backend packets are translated on, or null until the play state exists.
     *
     * <p>Published under {@code lifecycleLock} before {@link #playSession} is, so anything that has
     * seen a play state has seen the pump that serves it.
     */
    private volatile TranslationPump translation;
    private FrontendConnection frontendConnection;
    private ScheduledFuture<?> deadlineTask;
    private long deadlineGeneration;
    private boolean outboundClosing;
    private boolean outboundTransitionIndeterminate;

    JavaClientSession(
            Socket socket,
            EndlinkJavaConfig config,
            FrontendAcceptor frontendAcceptor,
            KeyPair loginKeyPair,
            SessionVerifier sessionVerifier,
            JavaAllowlist allowlist,
            String serverIcon,
            AuthenticationAdmission authenticationAdmission,
            IntSupplier activeConnections,
            ProxyRoom room,
            ScheduledExecutorService deadlineScheduler,
            Consumer<String> logger,
            Consumer<JavaClientSession> closeListener
    ) {
        this.socket = java.util.Objects.requireNonNull(socket, "socket");
        this.config = java.util.Objects.requireNonNull(config, "config");
        this.frontendAcceptor = java.util.Objects.requireNonNull(frontendAcceptor, "frontendAcceptor");
        this.loginKeyPair = java.util.Objects.requireNonNull(loginKeyPair, "loginKeyPair");
        this.sessionVerifier = java.util.Objects.requireNonNull(sessionVerifier, "sessionVerifier");
        this.allowlist = allowlist;
        this.serverIcon = serverIcon;
        this.authenticationAdmission = java.util.Objects.requireNonNull(
                authenticationAdmission,
                "authenticationAdmission"
        );
        this.activeConnections = java.util.Objects.requireNonNull(activeConnections, "activeConnections");
        this.room = java.util.Objects.requireNonNull(room, "room");
        this.deadlineScheduler = java.util.Objects.requireNonNull(deadlineScheduler, "deadlineScheduler");
        this.logger = java.util.Objects.requireNonNull(logger, "logger");
        this.closeListener = java.util.Objects.requireNonNull(closeListener, "closeListener");
    }

    @Override
    public void run() {
        Thread runner = Thread.currentThread();
        synchronized (runnerLifecycleLock) {
            if (!runnerThread.compareAndSet(null, runner)) {
                close("Java session was submitted more than once");
                return;
            }
        }
        String closeReason = "Java connection closed";
        try {
            packets = new JavaPacketStream(
                    new java.io.BufferedInputStream(socket.getInputStream()), socket.getOutputStream());
            setStageDeadline(config.handshakeTimeout());
            Handshake handshake = requirePacket(
                    Handshake.class,
                    readDecoded(PRE_AUTH_FRAME_BYTES),
                    "handshake"
            );
            java.util.Optional<JavaWireVersion> spoken =
                    JavaWireVersion.forProtocol(handshake.protocolVersion());
            if (handshake.intent() == HandshakeIntent.STATUS) {
                state.selectStatus();
                // Answered in the client's own release when this build speaks it, so the server list
                // shows it as compatible, and in the newest otherwise, so it names what to run.
                encoder.useWire(spoken.isPresent() ? spoken.get() : JavaWireVersion.newest());
                handleStatus();
                closeReason = "Status query complete";
            } else {
                state.selectLogin();
                String wrongVersion = unsupportedProtocolMessage(handshake);
                if (wrongVersion != null) {
                    closeReason = wrongVersion;
                    tryDisconnect(closeReason);
                } else {
                    encoder.useWire(spoken.get());
                    decoder.useWire(spoken.get());
                    handleLogin(handshake);
                    closeReason = LEAVE_REASON;
                }
            }
        } catch (SocketTimeoutException exception) {
            closeReason = "Java protocol timeout";
            tryDisconnect(closeReason);
        } catch (AuthenticationException exception) {
            closeReason = authenticationMessage(exception.reason());
            tryDisconnect(closeReason);
        } catch (ClientLeftException left) {
            closeReason = left.getMessage();
        } catch (FrontendRefusedException refused) {
            closeReason = safeReason(refused.getMessage());
            tryDisconnect(closeReason, shownReason(refused.getMessage()));
        } catch (JavaProtocolException | EOFException exception) {
            closeReason = protocolFaultMessage(exception);
            tryDisconnect(closeReason);
        } catch (IOException exception) {
            if (!closed.get()) {
                closeReason = "Java connection I/O failure";
                // The socket is closed without a disconnect packet from here, so the client sees a
                // reset and nothing else. Saying which failure it was is the only way to tell a
                // client that walked away from one this end broke.
                safeLog("Closed one Java connection after an I/O failure: " + concise(exception));
            }
        } catch (RuntimeException exception) {
            closeReason = "Internal EndlinkJava session failure";
            safeLog("Closed one Java connection after an internal failure: " + concise(exception));
            tryDisconnect(closeReason);
        } finally {
            close(closeReason);
            synchronized (runnerLifecycleLock) {
                runnerThread.compareAndSet(runner, null);
            }
        }
    }

    private void handleStatus() throws IOException {
        requirePacket(StatusRequest.class, readDecoded(PRE_AUTH_FRAME_BYTES), "status request");
        writePacket(
                encoder.statusResponse(new Java776ClientboundEncoder.StatusSnapshot(
                        config.statusDescription(),
                        room.maximum(),
                        Math.min(room.online().getAsInt(), room.maximum()),
                        serverIcon
                )),
                STATUS_FRAME_BYTES
        );

        byte[] pingFrame = packets.readPacket(PRE_AUTH_FRAME_BYTES, admission);
        if (pingFrame == null) {
            return;
        }
        PingRequest ping = requirePacket(PingRequest.class, decoder.decode(state.inbound(), pingFrame), "status ping");
        writePacket(encoder.pingResponse(ping.payload()), PRE_AUTH_FRAME_BYTES);
    }

    /**
     * Refuses a client that does not speak the one protocol this listener implements, by name.
     *
     * <p>The refusal itself is not new and never was missing - the decoder threw on a login
     * handshake that named any other version, and `SUPPORT_MATRIX.md` has always said it would.
     * **What was missing was the client ever being told.** The decoder runs while the connection is
     * still in the handshake phase, and the handshake phase has no disconnect packet of its own, so
     * the refusal was a socket closing with nothing written: the player saw a bare reset, and the
     * one number that would have explained it - which version this server wants - was in the log and
     * nowhere else.
     *
     * <p>So the check moved one layer up, from parsing to policy. It runs immediately after
     * {@code selectLogin} and before anything is spent on the connection - no encryption request, no
     * round trip to Mojang's session server, no frontend - so nothing about what is refused has
     * changed, and now it is refused as a login disconnect the player can read.
     *
     * <p>This is also the first thing anyone testing with a client that is not 26.2 will hit, and a
     * reset with no reason is an hour of looking in the wrong place.
     */
    private String unsupportedProtocolMessage(Handshake handshake) throws JavaProtocolException {
        if (JavaWireVersion.forProtocol(handshake.protocolVersion()).isPresent()) {
            return null;
        }
        StringBuilder releases = new StringBuilder();
        for (int protocol : JavaWireVersion.supportedProtocols()) {
            JavaWireVersion version = JavaWireVersion.forProtocol(protocol).orElseThrow();
            if (releases.length() > 0) {
                releases.append(" or ");
            }
            releases.append(version.minecraftVersion()).append(" (protocol ").append(protocol).append(')');
        }
        return "This server needs Minecraft " + releases
                + "; you connected with protocol " + handshake.protocolVersion();
    }

    private void handleLogin(Handshake handshake) throws IOException, AuthenticationException {
        setStageDeadline(config.loginTimeout());
        LoginStart login = requirePacket(LoginStart.class, readDecoded(PRE_AUTH_FRAME_BYTES), "login start");
        if (encoder.wire().atLeast(JavaWireVersion.PROTOCOL_778)) {
            handleKeyExchangeLogin(handshake, login);
            return;
        }

        JavaLoginChallenge loginChallenge = JavaLoginChallenge.create();
        if (!challenge.compareAndSet(null, loginChallenge)) {
            loginChallenge.close();
            throw new IllegalStateException("login challenge already exists");
        }
        sendEncryptionRequest(loginChallenge);
        byte[] responseFrame = packets.readPacket(PRE_AUTH_FRAME_BYTES, admission);
        if (responseFrame == null) {
            throw new EOFException("Java connection ended before the encryption response");
        }
        EncryptionResponse response = requirePacket(
                EncryptionResponse.class,
                decoder.decode(state.inbound(), responseFrame),
                "encryption response"
        );
        admitAuthentication();

        JavaLoginChallenge consumed = challenge.getAndSet(null);
        if (consumed == null) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.INVALID_INPUT,
                    "login challenge was closed before its response"
            );
        }
        SecretKey sharedSecret = consumed.consume(
                loginKeyPair.getPrivate(),
                response.encryptedSharedSecret(),
                response.encryptedVerifyToken()
        );
        enableEncryption(sharedSecret);

        String digest = JavaOnlineCrypto.serverDigest("", sharedSecret, loginKeyPair.getPublic());
        AuthenticatedProfile authenticated = verifySession(login, digest);

        enableCompression();
        sendLoginSuccess(authenticated);

        requirePacket(LoginAcknowledged.class, readDecoded(FRAME_BYTES), "login acknowledgment");
        state.receivedLoginAcknowledged();
        handleConfiguration(handshake, authenticated);
    }

    private void handleKeyExchangeLogin(Handshake handshake, LoginStart login)
            throws IOException, AuthenticationException {
        JavaKeyExchange exchange = JavaKeyExchange.create(encoder.wire().protocol());
        writePacket(encoder.keyRequest(exchange.salt(), JavaKeyExchange.SERVER_NAME, exchange.publicKey()),
                PRE_AUTH_FRAME_BYTES);
        KeyResponse response = requirePacket(
                KeyResponse.class, readDecoded(PRE_AUTH_FRAME_BYTES), "key response");
        admitAuthentication();
        JavaKeyExchange.SessionKeys keys = exchange.accept(
                login.username(), response.publicKey(), response.signature());
        AuthenticatedProfile authenticated = verifySession(login, keys.serverDigest());

        synchronized (outboundProtocolLock) {
            requireOutboundOpen();
            encryptionBoundaryEntered.set(true);
            packets.writePacket(encoder.applyOptions(Java776ClientboundEncoder.OPTION_ENCRYPTION),
                    PRE_AUTH_FRAME_BYTES);
        }
        requirePacket(OptionsApplied.class, readDecoded(PRE_AUTH_FRAME_BYTES), "options applied");
        synchronized (outboundProtocolLock) {
            requireOutboundOpen();
            packets.enableEncryption(keys.newDecryptCipher(), keys.newEncryptCipher());
            encryptionEstablished.set(true);
            packets.writePacket(encoder.setCompression(config.compressionThreshold()), PRE_AUTH_FRAME_BYTES);
            outboundTransitionIndeterminate = true;
            packets.writePacket(encoder.loginSuccess(loginProfile(authenticated)), FRAME_BYTES);
            state.sentLoginSuccess();
        }
        requirePacket(LoginAcknowledged.class, readDecoded(FRAME_BYTES), "login acknowledgment");
        synchronized (outboundProtocolLock) {
            packets.enableCompression(compression());
            outboundTransitionIndeterminate = false;
        }
        state.receivedLoginAcknowledged();
        handleConfiguration(handshake, authenticated);
    }

    private void admitAuthentication() throws AuthenticationException {
        if (!authenticationAdmission.tryAcquire(remoteAddress().getAddress())) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.OVERLOADED,
                    "authentication attempt rate limit reached"
            );
        }
    }

    private AuthenticatedProfile verifySession(LoginStart login, String digest) throws AuthenticationException {
        try {
            return sessionVerifier.verify(new SessionVerificationRequest(
                    login.username(),
                    digest,
                    config.verifyClientIp() ? remoteAddress().getAddress() : null
            ));
        } catch (AuthenticationException exception) {
            if (exception.reason() == AuthenticationException.Reason.RATE_LIMITED) {
                authenticationAdmission.onUpstreamRateLimited();
            }
            throw exception;
        }
    }

    private JavaCompression compression() {
        return new JavaCompression(config.compressionThreshold(), FRAME_BYTES, UNCOMPRESSED_BYTES, EXPANSION_RATIO);
    }

    private void handleConfiguration(Handshake handshake, AuthenticatedProfile authenticated)
            throws IOException {
        if (config.allowlistEnabled() && !allowlist.admits(authenticated.profileId(), authenticated.username())) {
            safeLog("Refused Java player " + authenticated.username() + " (" + authenticated.profileId()
                    + "): not on the allowlist");
            tryDisconnect(NOT_LISTED_REASON, shownReason(config.allowlistMessage()));
            close(NOT_LISTED_REASON);
            return;
        }
        if (!admitPlayer()) {
            return;
        }
        setStageDeadline(config.configurationTimeout());
        writePacket(encoder.brandMessage(Java776ClientboundEncoder.BRAND), FRAME_BYTES);
        writePacket(encoder.selectKnownPacks(), FRAME_BYTES);

        ClientSettings settings = null;
        boolean selectedPacks = false;
        for (int count = 0; count < MAX_CONFIGURATION_PACKETS && (settings == null || !selectedPacks); count++) {
            DecodedServerbound decoded = readDecoded(FRAME_BYTES);
            if (decoded.packet() instanceof ClientSettings value) {
                if (settings != null) {
                    throw new JavaProtocolException("Client settings were sent more than once");
                }
                settings = value;
            } else if (decoded.packet() instanceof SelectedKnownPacks packs) {
                if (selectedPacks) {
                    throw new JavaProtocolException("Known packs were selected more than once");
                }
                if (!packs.packs().equals(List.of(encoder.wire().corePack()))) {
                    throw new JavaProtocolException("Java client did not select the required core pack");
                }
                selectedPacks = true;
            } else if (decoded.packet() instanceof PluginMessage message) {
                // A vanilla client announces its own brand here, unprompted.
                logUnhandled("configuration plugin message on " + message.channel());
            } else if (decoded.packet() instanceof UnhandledPacket unhandled) {
                logUnhandled("configuration packet 0x" + Integer.toHexString(unhandled.packetId()));
            } else {
                throw new JavaProtocolException("Unexpected packet before frontend admission");
            }
        }
        if (settings == null || !selectedPacks) {
            throw new JavaProtocolException("Required Java configuration packets were not received");
        }

        writePacket(encoder.enabledFeatures(List.of(Java776ClientboundEncoder.VANILLA_FEATURE)), FRAME_BYTES);
        Java776Facts facts = Java776Facts.load();
        // The client's own release's registries and tags; everything after this is 776's, renumbered.
        Java776ConfigurationCatalog catalog = Java776Facts.forWire(encoder.wire()).catalog();
        for (RegistryData registry : catalog.registries()) {
            writePacket(encoder.registryData(registry), FRAME_BYTES);
        }
        writePacket(encoder.tags(catalog.tags()), FRAME_BYTES);
        FrontendConnection connection = openFrontend(handshake, authenticated, settings);

        sendFinishConfiguration();
        setStageDeadline(config.configurationTimeout());
        awaitFinishConfiguration();
        state.receivedFinishConfiguration();
        handlePlay(facts, authenticated, connection, settings);
    }

    /**
     * Waits for the client's Finish Configuration, tolerating the packets a vanilla client interleaves
     * with it. Its own brand plugin message in particular can arrive after the known-pack response.
     */
    private void awaitFinishConfiguration() throws IOException {
        for (int count = 0; count < MAX_CONFIGURATION_PACKETS; count++) {
            DecodedServerbound decoded = readDecoded(FRAME_BYTES);
            if (decoded.packet() instanceof FinishConfiguration) {
                return;
            }
            if (decoded.packet() instanceof PluginMessage message) {
                logUnhandled("configuration plugin message on " + message.channel());
            } else if (decoded.packet() instanceof UnhandledPacket unhandled) {
                logUnhandled("configuration packet 0x" + Integer.toHexString(unhandled.packetId()));
            } else if (decoded.packet() instanceof ClientSettings) {
                logUnhandled("repeated client settings during configuration");
            } else {
                throw new JavaProtocolException("Expected finish configuration packet");
            }
        }
        throw new JavaProtocolException("Java client never finished configuration");
    }

    private void logUnhandled(String detail) {
        if (unhandledLogged.add(detail)) {
            safeLog("EndlinkJava ignored an untranslated " + detail);
        }
    }

    private void handlePlay(
            Java776Facts facts,
            AuthenticatedProfile authenticated,
            FrontendConnection connection,
            ClientSettings settings
    ) throws IOException {
        JavaPlaySession play = new JavaPlaySession(
                new SessionChannel(),
                facts,
                encoder,
                authenticated,
                connection,
                config.maximumPlayers(),
                config.namePrefix(),
                new JavaChunkView(config.viewDistance(), settings.viewDistance()),
                settings.displayedSkinParts(),
                logger
        );
        synchronized (lifecycleLock) {
            if (closed.get()) {
                throw new IOException("Java connection closed before its play state started");
            }
            // Everything the backend said before there was anywhere to say it becomes the head of
            // the translation queue, and only then is the play state published - so nothing the
            // transport delivers afterwards can jump ahead of Start Game.
            TranslationPump pump = new TranslationPump(play);
            for (BedrockPacket packet : pendingBackendPackets) {
                pump.submit(packet);
            }
            pendingBackendPackets.clear();
            translation = pump;
            playSession = play;
        }
        // Waiting for the backend is no longer a configuration stage, and it carries its own bounded
        // deadline. Leaving the configuration deadline armed would let a short configured timeout
        // kill the wait with a misleading protocol-fault message instead of the real backend one.
        clearStageDeadline();
        play.join();
        play.run();
    }

    /**
     * Hands one owned backend packet to the translation thread, or translates it here if there is
     * not one yet.
     *
     * <p>The hand-off is the point. See {@link TranslationPump}.
     */
    private void deliverToPlay(JavaPlaySession play, BedrockPacket packet) {
        TranslationPump pump = translation;
        if (pump != null) {
            pump.submit(packet);
            return;
        }
        translateNow(play, packet);
    }

    private boolean buildColumn(JavaPlaySession play) {
        try {
            return !closed.get() && play.buildQueuedColumn();
        } catch (RuntimeException exception) {
            safeLog("Dropped one column the Java relay could not build: " + concise(exception));
            return true;
        }
    }

    /** Translates one owned backend packet on the calling thread and always releases it afterwards. */
    private void translateNow(JavaPlaySession play, BedrockPacket packet) {
        try {
            if (!closed.get()) {
                play.onBedrockPacket(packet);
            }
        } catch (RuntimeException exception) {
            safeLog("Dropped one backend packet the Java relay could not handle: " + concise(exception));
        } finally {
            ReferenceCountUtil.release(packet);
        }
    }

    /**
     * How many backend packets may be waiting to be translated before the session is given up on.
     *
     * <p>Smaller than the socket queue below it, and deliberately: these are packets rather than
     * finished bytes, and a column still holds the buffer the backend sent it in. The bursts this
     * has to absorb are a world arriving column by column and a backend switch sending a hundred of
     * them; a session further behind than this is not going to catch up, and saying so by name is
     * worth more than growing until something else fails.
     *
     * <p>2,048 was too few for a whole-chunk backend. A PowerNukkitX SkyGen join on 2026-09-26 sent
     * about 2,900 packets in its first six seconds - 835 sub-chunk block updates, 783 entity data,
     * 631 block entities and 91 whole columns - while each column took about 40ms to light and seam,
     * so the queue filled on the one burst every join has, and a session that would have caught up
     * was closed as "Java translation queue overflow". Everything behind the columns is small, so
     * the bound is raised rather than removed: it still names a session that is never coming back.
     */
    private static final int MAX_QUEUED_TRANSLATION = 16_384;

    /**
     * Translates backend packets on a thread of its own, in the order they arrived.
     *
     * <p><b>Nothing that translates a packet may run on the host's executor.</b> Endlink hands this
     * plugin every backend packet on one {@code EventExecutor}, and it dispatches the player's own
     * input to the backend on that same executor - so translation and the player's movement are one
     * queue, and the translation is always first. A column costs about thirty milliseconds to
     * assemble; a player sprinting into new terrain is asking for a steady stream of them; and every
     * input tick they send in the meantime waits behind the lot. Measured while chasing the placing
     * bug on the executor: one placement took <b>1.26 s</b> to get from the Java socket to the
     * backend, and eighteen input ticks then drained in 0.58 s behind it. A backend that simulates
     * the player from those ticks is being told, in a burst, about a second of movement that
     * happened smoothly - which is a disagreement it then corrects, and a correction is a hard
     * teleport on this side.
     *
     * <p>So translation is a hand-off, the same shape {@link SessionChannel} already uses for the
     * socket: one queue, one thread. The executor's only work becomes putting a packet on this
     * queue, which leaves it free for the input tick arriving behind it. Order is what a protocol
     * needs and a single queue keeps it - and it keeps it better than before, because the packets
     * that arrived before the play state existed used to be replayed on the Java reader thread while
     * the executor was already delivering new ones.
     */
    private final class TranslationPump {
        private final JavaPlaySession play;
        private final java.util.concurrent.BlockingQueue<BedrockPacket> inbound =
                new java.util.concurrent.ArrayBlockingQueue<>(MAX_QUEUED_TRANSLATION);
        private final Thread worker;

        private TranslationPump(JavaPlaySession play) {
            this.play = play;
            this.worker = new Thread(this::drain, "endlinkjava-java-translator");
            this.worker.setDaemon(true);
            this.worker.start();
        }

        /** Takes ownership of one backend packet. Never blocks, so the host's executor never does. */
        private void submit(BedrockPacket packet) {
            if (closed.get()) {
                ReferenceCountUtil.release(packet);
                return;
            }
            if (!inbound.offer(packet)) {
                ReferenceCountUtil.release(packet);
                safeLog("Java client fell " + MAX_QUEUED_TRANSLATION
                        + " backend packets behind translation; closing it");
                close("Java translation queue overflow");
                return;
            }
            if (closed.get()) {
                // The session ended between the check above and the offer, which may have been after
                // both drains had already run. Whoever polls it now owns it, and both drains poll.
                discard();
            }
        }

        /** Translates what is queued, in the order it was queued, until the session ends. */
        private void drain() {
            try {
                play.deferColumns();
                while (!closed.get()) {
                    BedrockPacket packet = inbound.poll();
                    if (packet == null) {
                        if (buildColumn(play)) {
                            continue;
                        }
                        packet = inbound.poll(200, java.util.concurrent.TimeUnit.MILLISECONDS);
                    }
                    if (packet != null) {
                        translateNow(play, packet);
                        if (play.columnOverdue(inbound.size())) {
                            buildColumn(play);
                        }
                    }
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } finally {
                BedrockPacket packet;
                while ((packet = inbound.poll()) != null) {
                    ReferenceCountUtil.release(packet);
                }
            }
        }

        /** Releases anything still waiting when the session ends before the thread notices. */
        private void discard() {
            BedrockPacket packet;
            while ((packet = inbound.poll()) != null) {
                ReferenceCountUtil.release(packet);
            }
        }
    }

    /**
     * How many packets may be waiting for the Java socket before the session is given up on.
     *
     * <p>Generous, because the bursts this absorbs are real and short: a world arriving column by
     * column, or a backend repositioning a falling player. It is a bound on memory rather than a
     * rate limit, and a client that is this far behind is not going to catch up.
     */
    private static final int MAX_QUEUED_OUTBOUND = 8192;
    private static final int WRITE_BATCH_BYTES = 128 * 1_024;

    /**
     * The Java socket operations the play state borrows, written by a thread of their own.
     *
     * <p><b>Nothing that translates a packet may wait on this socket.</b> The host hands backend
     * packets to this plugin on one executor and closes the session if they pile up - "Direct
     * frontend outbound queue overflow" - so a write that blocks on a slow client stalls the
     * translation of everything behind it and gets the player disconnected. That is not
     * hypothetical: it is what a survival player kept being kicked by, while a hundred entities
     * moved around them and their own client was busy loading terrain.
     *
     * <p>So a write is a hand-off. One queue and one thread draining it keeps the order a protocol
     * needs while letting every other thread return at once.
     */
    private final class SessionChannel implements JavaPlaySession.Channel {
        private final OutboundQueue outbound;
        private final Thread writer;

        private SessionChannel() throws IOException {
            JavaWireVersion wire = encoder.wire();
            this.outbound = new OutboundQueue(MAX_QUEUED_OUTBOUND,
                    wire.clientbound(JavaConnectionPhase.PLAY, 0x23),
                    wire.clientbound(JavaConnectionPhase.PLAY, 0x53),
                    wire.clientbound(JavaConnectionPhase.PLAY, 0x63));
            this.writer = new Thread(this::drain, "endlinkjava-java-writer");
            this.writer.setDaemon(true);
            this.writer.start();
        }

        @Override
        public void write(byte[] packet) throws IOException {
            if (closed.get()) {
                return;
            }
            if (!outbound.offer(packet)) {
                // The client is further behind than anything it can recover from. Said plainly,
                // because "the connection dropped" is what every other cause looks like too.
                safeLog("Java client fell " + MAX_QUEUED_OUTBOUND + " packets behind; closing it: "
                        + commonest());
                close();
                throw new IOException("Java client outbound queue overflow");
            }
        }

        private String commonest() {
            java.util.Map<Integer, Integer> counts = new java.util.HashMap<>();
            for (byte[] packet : outbound.waiting()) {
                counts.merge(packet.length == 0 ? -1 : packet[0] & 0xff, 1, Integer::sum);
            }
            return counts.entrySet().stream()
                    .sorted(java.util.Map.Entry.<Integer, Integer>comparingByValue().reversed())
                    .limit(5)
                    .map(entry -> "0x" + Integer.toHexString(entry.getKey()) + " x" + entry.getValue())
                    .collect(java.util.stream.Collectors.joining(", "));
        }

        /** Writes what is queued, in the order it was queued, until the session ends. */
        private void drain() {
            try {
                while (!closed.get()) {
                    List<byte[]> batch = outbound.take(200, WRITE_BATCH_BYTES);
                    if (!batch.isEmpty()) {
                        synchronized (outboundProtocolLock) {
                            requireOutboundOpen();
                            packets.writePackets(batch, FRAME_BYTES);
                        }
                    }
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (IOException | RuntimeException exception) {
                // The socket has gone. The read side will see the same thing; this only has to stop.
                if (!closed.get()) {
                    safeLog("Java client write failed: " + concise(exception));
                    close();
                }
            }
        }

        @Override
        public DecodedServerbound read() throws IOException {
            return readDecoded(FRAME_BYTES);
        }

        @Override
        public void readTimeout(long millis) throws IOException {
            socket.setSoTimeout(Math.toIntExact(millis));
            clearStageDeadline();
        }
    }

    private FrontendConnection openFrontend(
            Handshake handshake,
            AuthenticatedProfile profile,
            ClientSettings settings
    ) throws IOException {
        // The player's own skin, twice over: signed, for the other Java players on this proxy to be
        // shown, and as pixels, for the Bedrock ones - who were shown a generated plain skin.
        List<ProfileProperty> properties = loginProfile(profile).properties();
        String listedName = config.namePrefix() + profile.username();
        JavaProfileSkins.register(listedName, properties);
        synchronized (lifecycleLock) {
            registeredSkin = properties;
            registeredSkinOwner = listedName;
        }
        FrontendOpenRequest request = new FrontendOpenRequest(
                new AuthenticatedFrontendIdentity(profile.profileId(), profile.username()),
                remoteAddress(),
                virtualHost(handshake),
                settings.locale(),
                JavaSkinPixels.fetch(properties).orElse(null)
        );
        FrontendOpenResult result = frontendAcceptor.open(request, new RelayFrontendTransport());
        if (result instanceof FrontendOpenResult.Rejected rejected) {
            throw new FrontendRefusedException(rejected.message());
        }
        FrontendConnection connection = ((FrontendOpenResult.Accepted) result).connection();
        boolean attached;
        synchronized (lifecycleLock) {
            attached = !closed.get() && frontendConnection == null;
            if (attached) {
                frontendConnection = connection;
            }
        }
        if (!attached) {
            closeFrontend(connection, "Java connection closed during frontend admission");
            throw new JavaProtocolException("Java connection closed during frontend admission");
        }
        return connection;
    }

    /**
     * Drops the absolute stage deadline when the connection reaches play. Play has no fixed length,
     * so its liveness comes from keepalive echoes and the socket read timeout instead.
     */
    private void clearStageDeadline() {
        ScheduledFuture<?> previous;
        synchronized (lifecycleLock) {
            previous = deadlineTask;
            deadlineTask = null;
            deadlineGeneration++;
        }
        if (previous != null) {
            previous.cancel(false);
        }
    }

    private static final class FrontendRefusedException extends IOException {
        private static final long serialVersionUID = 1L;

        private FrontendRefusedException(String message) {
            super(message);
        }
    }

    private static final class ClientLeftException extends EOFException {
        private static final long serialVersionUID = 1L;

        private ClientLeftException() {
            super("Java client left");
        }
    }

    private DecodedServerbound readDecoded(int maximumFrameBytes) throws IOException {
        byte[] frame = packets.readPacket(maximumFrameBytes, admission);
        if (frame == null) {
            throw new ClientLeftException();
        }
        return decoder.decode(state.inbound(), frame);
    }

    private static final long GOODBYE_MILLIS = 1_000;
    private static final int MAX_SHOWN_REASON = 4_000;
    private final AtomicBoolean leaving = new AtomicBoolean();

    private static Java776Text shownReason(CharSequence reason) {
        String text = reason == null || reason.toString().isBlank() ? "Disconnected" : reason.toString();
        if (text.equals(FRONTEND_STOPPED)) {
            text = RELOAD_REASON;
        }
        return BedrockChatText.convert(
                text.length() > MAX_SHOWN_REASON ? text.substring(0, MAX_SHOWN_REASON) : text, null, List.of());
    }

    private void sayGoodbye(CharSequence reason) {
        if (closed.get() || !leaving.compareAndSet(false, true)) {
            return;
        }
        String logged = safeReason(reason);
        try {
            deadlineScheduler.schedule(() -> close(logged), GOODBYE_MILLIS, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException stopping) {
            close(logged);
            return;
        }
        Thread goodbye = new Thread(() -> {
            try {
                tryDisconnect(logged, shownReason(reason));
                socket.shutdownOutput();
            } catch (IOException | RuntimeException exception) {
                close(logged);
            }
        }, "endlinkjava-goodbye");
        goodbye.setDaemon(true);
        goodbye.start();
    }

    private void tryDisconnect(String reason) {
        tryDisconnect(reason, null);
    }

    private void tryDisconnect(String reason, Java776Text shown) {
        JavaPacketStream stream = packets;
        if (stream == null || closed.get()) {
            return;
        }
        synchronized (outboundProtocolLock) {
            if (closed.get() || outboundClosing) {
                return;
            }
            outboundClosing = true;
            if (outboundTransitionIndeterminate) {
                return;
            }
            try {
                JavaConnectionPhase phase = state.outbound();
                if (phase == JavaConnectionPhase.LOGIN) {
                    if (encryptionEstablished.get() || !encryptionBoundaryEntered.get()) {
                        stream.writePacket(encoder.loginDisconnect(reason), PRE_AUTH_FRAME_BYTES);
                    }
                } else if (phase == JavaConnectionPhase.CONFIGURATION) {
                    stream.writePacket(shown == null ? encoder.configurationDisconnect(reason)
                            : encoder.configurationDisconnect(shown), FRAME_BYTES);
                } else if (phase == JavaConnectionPhase.PLAY) {
                    stream.writePacket(shown == null ? encoder.playDisconnect(reason)
                            : encoder.playDisconnect(shown), FRAME_BYTES);
                }
            } catch (IOException | RuntimeException exception) {
                // Closing the socket is the fail-closed fallback when a disconnect cannot be encoded.
                safeLog("Could not send a final Java disconnect packet: " + concise(exception));
            }
        }
    }

    void close(String reason) {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        // Every way out of a session ends here, and several of them say nothing on their own: a
        // frontend the host closed, a stage deadline, an I/O failure noticed after the fact. A
        // session that ends leaving only "Connection reset" on the client and nothing in the log is
        // a session nobody can diagnose, so this is the one line that always names the reason.
        safeLog("Java session closed in " + state.inbound() + "/" + state.outbound() + ": " + reason);
        state.close();
        JavaLoginChallenge pending = challenge.getAndSet(null);
        if (pending != null) {
            pending.close();
        }
        FrontendConnection connection;
        ScheduledFuture<?> deadline;
        java.util.List<BedrockPacket> abandoned;
        TranslationPump pump;
        List<ProfileProperty> skin;
        String skinOwner;
        synchronized (lifecycleLock) {
            skin = registeredSkin;
            skinOwner = registeredSkinOwner;
            registeredSkin = null;
            connection = frontendConnection;
            frontendConnection = null;
            deadline = deadlineTask;
            deadlineTask = null;
            deadlineGeneration++;
            abandoned = java.util.List.copyOf(pendingBackendPackets);
            pendingBackendPackets.clear();
            pump = translation;
        }
        for (BedrockPacket packet : abandoned) {
            ReferenceCountUtil.release(packet);
        }
        if (skin != null && skinOwner != null) {
            JavaProfileSkins.unregister(skinOwner, skin);
        }
        if (pump != null) {
            // The pump's own thread releases what it holds when it notices the session closed, but
            // it may be a fifth of a second away from noticing and the buffers are the backend's.
            // Draining here is safe either way: both sides only ever poll.
            pump.discard();
        }
        if (deadline != null) {
            deadline.cancel(false);
        }
        closeTransport();
        if (connection != null) {
            closeFrontend(connection, safeReason(reason));
        }
        try {
            closeListener.accept(this);
        } catch (RuntimeException exception) {
            safeLog("Failed to retire one closed Java session: " + concise(exception));
        }
    }

    void closeTransport() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // Socket may already have been closed by the peer or listener.
        }
    }

    void disconnectAndClose(String reason) {
        try {
            tryDisconnect(reason);
        } catch (RuntimeException exception) {
            safeLog("Could not send a graceful Java disconnect: " + concise(exception));
        } finally {
            close(reason);
        }
    }

    private final long openedAt = System.nanoTime();
    private volatile boolean admitted;

    boolean admitted() {
        return admitted && !closed.get();
    }

    private boolean admitPlayer() {
        if (room.full()) {
            tryDisconnect(NO_ROOM_REASON);
            close(NO_ROOM_REASON);
            return false;
        }
        admitted = true;
        if (activeConnections.getAsInt() <= config.maximumPlayers()) {
            return true;
        }
        admitted = false;
        tryDisconnect(FULL_REASON);
        close(FULL_REASON);
        return false;
    }

    long openedAt() {
        return openedAt;
    }

    boolean frontendAttached() {
        synchronized (lifecycleLock) {
            return !closed.get() && frontendConnection != null;
        }
    }

    @Override
    public void close() {
        close("Java connection closed");
    }

    private void setStageDeadline(java.time.Duration timeout) throws IOException {
        socket.setSoTimeout(Math.toIntExact(timeout.toMillis()));
        ScheduledFuture<?> previous;
        synchronized (lifecycleLock) {
            if (closed.get()) {
                throw new IOException("Java connection closed while setting its stage deadline");
            }
            long generation = ++deadlineGeneration;
            ScheduledFuture<?> replacement = deadlineScheduler.schedule(
                    () -> expireStageDeadline(generation),
                    timeout.toMillis(),
                    TimeUnit.MILLISECONDS
            );
            previous = deadlineTask;
            deadlineTask = replacement;
        }
        if (previous != null) {
            previous.cancel(false);
        }
    }

    private void expireStageDeadline(long generation) {
        synchronized (lifecycleLock) {
            if (closed.get() || deadlineGeneration != generation) {
                return;
            }
            deadlineTask = null;
            deadlineGeneration++;
        }
        synchronized (runnerLifecycleLock) {
            close("Java protocol stage deadline exceeded");
            Thread runner = runnerThread.get();
            if (runner != null) {
                runner.interrupt();
            }
        }
    }

    private void sendEncryptionRequest(JavaLoginChallenge loginChallenge) throws IOException, AuthenticationException {
        synchronized (outboundProtocolLock) {
            requireOutboundOpen();
            encryptionBoundaryEntered.set(true);
            packets.writePacket(
                    encoder.encryptionRequest(loginKeyPair.getPublic().getEncoded(), loginChallenge.verifyToken()),
                    PRE_AUTH_FRAME_BYTES
            );
        }
    }

    private void enableEncryption(SecretKey sharedSecret) throws IOException, AuthenticationException {
        synchronized (outboundProtocolLock) {
            requireOutboundOpen();
            packets.enableEncryption(
                    JavaOnlineCrypto.newDecryptCipher(sharedSecret),
                    JavaOnlineCrypto.newEncryptCipher(sharedSecret)
            );
            encryptionEstablished.set(true);
        }
    }

    private void enableCompression() throws IOException {
        synchronized (outboundProtocolLock) {
            requireOutboundOpen();
            outboundTransitionIndeterminate = true;
            packets.writePacket(encoder.setCompression(config.compressionThreshold()), PRE_AUTH_FRAME_BYTES);
            packets.enableCompression(compression());
            outboundTransitionIndeterminate = false;
        }
    }

    private void sendLoginSuccess(AuthenticatedProfile authenticated) throws IOException {
        synchronized (outboundProtocolLock) {
            requireOutboundOpen();
            outboundTransitionIndeterminate = true;
            packets.writePacket(encoder.loginSuccess(loginProfile(authenticated)), FRAME_BYTES);
            state.sentLoginSuccess();
            outboundTransitionIndeterminate = false;
        }
    }

    private void writePacket(byte[] packet, int maximumFrameBytes) throws IOException {
        synchronized (outboundProtocolLock) {
            requireOutboundOpen();
            packets.writePacket(packet, maximumFrameBytes);
        }
    }

    private void sendFinishConfiguration() throws IOException {
        synchronized (outboundProtocolLock) {
            requireOutboundOpen();
            outboundTransitionIndeterminate = true;
            packets.writePacket(encoder.finishConfiguration(), FRAME_BYTES);
            state.sentFinishConfiguration();
            outboundTransitionIndeterminate = false;
        }
    }

    private void sendPlayDisconnect(String reason) throws IOException {
        synchronized (outboundProtocolLock) {
            requireOutboundOpen();
            outboundClosing = true;
            packets.writePacket(encoder.playDisconnect(reason), FRAME_BYTES);
        }
    }

    private void requireOutboundOpen() throws IOException {
        if (closed.get() || outboundClosing) {
            throw new IOException("Java session is already closing");
        }
    }

    private InetSocketAddress remoteAddress() {
        return (InetSocketAddress) socket.getRemoteSocketAddress();
    }

    private static String virtualHost(Handshake handshake) {
        String host = handshake.serverAddress();
        if (handshake.serverPort() == 25_565) {
            return host;
        }
        if (host.indexOf(':') >= 0 && !(host.startsWith("[") && host.endsWith("]"))) {
            host = "[" + host + "]";
        }
        return host + ":" + handshake.serverPort();
    }

    private static LoginProfile loginProfile(AuthenticatedProfile authenticated) {
        List<ProfileProperty> properties = authenticated.properties().stream()
                .map(property -> new ProfileProperty(
                        property.name(),
                        property.value(),
                        property.signature()
                ))
                .toList();
        return new LoginProfile(
                authenticated.profileId(),
                authenticated.username(),
                properties,
                UUID.randomUUID()
        );
    }

    private static <T> T requirePacket(Class<T> type, DecodedServerbound decoded, String expected)
            throws JavaProtocolException {
        if (!type.isInstance(decoded.packet())) {
            throw new JavaProtocolException("Expected " + expected + " packet");
        }
        return type.cast(decoded.packet());
    }

    /**
     * Always logs a protocol fault with its real cause, and tells an already-authenticated client what
     * went wrong. Before authentication the message stays generic, so an unauthenticated peer cannot
     * probe internal decoder state.
     */
    private String protocolFaultMessage(Exception exception) {
        String detail = concise(exception);
        safeLog("Java protocol fault in " + state.inbound() + "/" + state.outbound() + ": " + detail);
        JavaConnectionPhase phase = state.outbound();
        if (phase == JavaConnectionPhase.CONFIGURATION || phase == JavaConnectionPhase.PLAY) {
            return "Invalid Java protocol sequence: " + detail;
        }
        return "Invalid Java protocol sequence";
    }

    private static String authenticationMessage(AuthenticationException.Reason reason) {
        return switch (reason) {
            case NOT_AUTHENTICATED, INVALID_RESPONSE, NONCE_MISMATCH, INVALID_INPUT, CRYPTOGRAPHIC_FAILURE ->
                    "Java account authentication failed";
            case SERVICE_FAILURE, RATE_LIMITED, TIMEOUT, OVERLOADED, INTERRUPTED ->
                    "Java session authentication service is unavailable";
        };
    }

    private void closeFrontend(FrontendConnection connection, String reason) {
        try {
            connection.close(reason);
        } catch (RuntimeException exception) {
            safeLog("Endlink frontend close failed during Java cleanup: " + concise(exception));
        }
    }

    private void safeLog(String message) {
        try {
            logger.accept(message);
        } catch (RuntimeException ignored) {
            // Transport cleanup cannot depend on the host logger still accepting messages.
        }
    }

    private static String safeReason(CharSequence reason) {
        String value = reason == null ? "Java connection closed" : reason.toString();
        if (value.isBlank()) {
            return "Java connection closed";
        }
        StringBuilder safe = new StringBuilder(Math.min(value.length(), 256));
        for (int index = 0; index < value.length() && safe.length() < 256; index++) {
            char character = value.charAt(index);
            safe.append(Character.isISOControl(character) ? ' ' : character);
        }
        return safe.toString();
    }

    private static String concise(Exception exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank() ? exception.getClass().getSimpleName() : message;
    }

    /**
     * Hands canonical backend packets to the play state. Ownership arrives with the packet, so it is
     * always released here, including when no play state exists yet.
     */
    private final class RelayFrontendTransport implements FrontendTransport {
        @Override
        public void sendToFrontend(BedrockPacket packet) {
            if (packet instanceof DisconnectPacket kick) {
                sayGoodbye(kick.isMessageSkipped() ? null : kick.getKickMessage());
                ReferenceCountUtil.release(packet);
                return;
            }
            JavaPlaySession play = playSession;
            if (play == null) {
                // The backend can finish its own login before the Java client finishes
                // configuration, and Start Game is exactly the packet that arrives first. Dropping
                // it would leave the play state with no dimension or spawn to join into.
                synchronized (lifecycleLock) {
                    play = playSession;
                    if (play == null) {
                        if (!closed.get() && pendingBackendPackets.size() < MAX_PENDING_BACKEND_PACKETS) {
                            pendingBackendPackets.add(packet);
                            return;
                        }
                        ReferenceCountUtil.release(packet);
                        return;
                    }
                }
            }
            deliverToPlay(play, packet);
        }

        @Override
        public void disconnectFrontend(CharSequence reason) {
            sayGoodbye(reason);
        }
    }
}
