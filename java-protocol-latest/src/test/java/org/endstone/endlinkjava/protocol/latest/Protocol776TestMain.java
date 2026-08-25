package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.transport.JavaConnectionPhase;
import org.endstone.endlinkjava.transport.JavaPacketReader;
import org.endstone.endlinkjava.transport.JavaPacketWriter;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import org.endstone.endlinkjava.transport.JavaProtocolState;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.Category;
import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.RegistryData;
import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.RegistryEntryRef;
import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.RegistryTag;
import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.RegistryTags;
import static org.endstone.endlinkjava.protocol.latest.Java776Packets.*;

/** Dependency-free packet vectors and hostile-input tests for Java protocol 776. */
public final class Protocol776TestMain {
    private final Java776ServerboundDecoder decoder = new Java776ServerboundDecoder();
    private final Java776ClientboundEncoder encoder = new Java776ClientboundEncoder(8192);
    private int passed;

    public static void main(String[] args) throws Exception {
        new Protocol776TestMain().run();
    }

    private void run() throws Exception {
        test("handshake golden vector", this::handshakeVector);
        test("status request and ping", this::statusPackets);
        test("login start and encryption response", this::loginPackets);
        test("configuration settings and known packs", this::configurationPackets);
        test("duplicate known packs fail", this::duplicateKnownPacks);
        test("unoffered known packs fail", this::unofferedKnownPacks);
        test("movement packet variants", this::movementPackets);
        test("invalid movement values fail", this::invalidMovement);
        test("chunk rate sanitization", this::chunkRateSanitization);
        test("reconfiguration acknowledgment state", this::reconfigurationState);
        test("bounded chat packet", this::chatPacket);
        test("packet array value semantics", this::packetArrayValueSemantics);
        test("clientbound status JSON is escaped", this::statusResponse);
        test("clientbound online login sequence fields", this::loginEncoders);
        test("clientbound configuration fields", this::configurationEncoders);
        test("brand plugin message vector", this::brandPluginMessage);
        test("registry data and tags vectors", this::registryAndTagVectors);
        test("configuration catalog order and bounds", this::configurationCatalog);
        test("play disconnect component", this::playDisconnect);
        test("position correction fields", this::positionCorrection);
        System.out.println("Java protocol 776 tests passed: " + passed);
    }

    private void handshakeVector() throws Exception {
        byte[] packet = new byte[]{
                0x00,
                (byte) 0x88, 0x06,
                0x09, 'l', 'o', 'c', 'a', 'l', 'h', 'o', 's', 't',
                0x63, (byte) 0xdd,
                0x02
        };
        DecodedServerbound decoded = decoder.decode(JavaConnectionPhase.HANDSHAKE, packet);
        equal(0, decoded.packetId(), "packet id");
        Handshake handshake = require(Handshake.class, decoded.packet());
        equal(776, handshake.protocolVersion(), "protocol");
        equal("localhost", handshake.serverAddress(), "address");
        equal(25565, handshake.serverPort(), "port");
        equal(HandshakeIntent.LOGIN, handshake.intent(), "intent");

        byte[] transfer = packet.clone();
        transfer[transfer.length - 1] = 0x03;
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.HANDSHAKE, transfer),
                "transfer intent is rejected");
        byte[] unknown = packet.clone();
        unknown[unknown.length - 1] = 0x04;
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.HANDSHAKE, unknown), "unknown intent");

        byte[] oldLogin = packet.clone();
        oldLogin[1] = (byte) 0x87;
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.HANDSHAKE, oldLogin),
                "login protocol mismatch");

        byte[] oldStatus = oldLogin.clone();
        oldStatus[oldStatus.length - 1] = 0x01;
        equal(
                HandshakeIntent.STATUS,
                require(Handshake.class,
                        decoder.decode(JavaConnectionPhase.HANDSHAKE, oldStatus).packet()).intent(),
                "status accepts other protocol probes");

        JavaPacketWriter forwardedHost = new JavaPacketWriter(64);
        forwardedHost.writeVarInt(0)
                .writeVarInt(776)
                .writeString("localhost\0forwarded", 255)
                .writeShort(25565)
                .writeVarInt(2);
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.HANDSHAKE, forwardedHost.toByteArray()),
                "unsupported NUL forwarding host");
    }

    private void statusPackets() throws Exception {
        require(StatusRequest.class, decoder.decode(JavaConnectionPhase.STATUS, new byte[]{0}).packet());
        JavaPacketWriter ping = new JavaPacketWriter(16);
        ping.writeVarInt(1).writeLong(0x0123456789abcdefL);
        PingRequest request = require(
                PingRequest.class,
                decoder.decode(JavaConnectionPhase.STATUS, ping.toByteArray()).packet()
        );
        equal(0x0123456789abcdefL, request.payload(), "ping payload");
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.STATUS, new byte[]{0, 1}),
                "status trailing byte");
    }

    private void loginPackets() throws Exception {
        UUID claimed = UUID.fromString("01234567-89ab-cdef-0123-456789abcdef");
        JavaPacketWriter start = new JavaPacketWriter(64);
        start.writeVarInt(0).writeString("Player_1", 16).writeUuid(claimed);
        LoginStart login = require(
                LoginStart.class,
                decoder.decode(JavaConnectionPhase.LOGIN, start.toByteArray()).packet()
        );
        equal("Player_1", login.username(), "login username");
        equal(claimed, login.claimedProfileId(), "claimed UUID");

        byte[] secret = new byte[128];
        byte[] nonce = new byte[128];
        Arrays.fill(secret, (byte) 1);
        Arrays.fill(nonce, (byte) 2);
        JavaPacketWriter response = new JavaPacketWriter(300);
        response.writeVarInt(1).writeByteArray(secret, 256).writeByteArray(nonce, 256);
        EncryptionResponse encryption = require(
                EncryptionResponse.class,
                decoder.decode(JavaConnectionPhase.LOGIN, response.toByteArray()).packet()
        );
        secret[0] = 9;
        equal(1, encryption.encryptedSharedSecret()[0] & 0xff, "secret copied on construction");
        byte[] exposed = encryption.encryptedVerifyToken();
        exposed[0] = 9;
        equal(2, encryption.encryptedVerifyToken()[0] & 0xff, "nonce copied on access");
        require(LoginAcknowledged.class,
                decoder.decode(JavaConnectionPhase.LOGIN, new byte[]{3}).packet());

        JavaPacketWriter invalidName = new JavaPacketWriter(64);
        invalidName.writeVarInt(0).writeString("bad name", 16).writeUuid(claimed);
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.LOGIN, invalidName.toByteArray()),
                "invalid login name");
    }

    private void configurationPackets() throws Exception {
        JavaPacketWriter settings = new JavaPacketWriter(128);
        settings.writeVarInt(0)
                .writeString("en_US", 32)
                .writeByte(12)
                .writeVarInt(0)
                .writeBoolean(true)
                .writeByte(0x7f)
                .writeVarInt(1)
                .writeBoolean(false)
                .writeBoolean(true)
                .writeVarInt(2);
        ClientSettings decoded = require(
                ClientSettings.class,
                decoder.decode(JavaConnectionPhase.CONFIGURATION, settings.toByteArray()).packet()
        );
        equal("en_US", decoded.locale(), "locale");
        equal(12, decoded.viewDistance(), "view distance");
        equal(1, decoded.mainHand(), "main hand");
        equal(2, decoded.particleStatus(), "particles");

        JavaPacketWriter packs = new JavaPacketWriter(128);
        packs.writeVarInt(7)
                .writeVarInt(1)
                .writeString("minecraft", 128)
                .writeString("core", 128)
                .writeString("26.2", 128);
        SelectedKnownPacks selected = require(
                SelectedKnownPacks.class,
                decoder.decode(JavaConnectionPhase.CONFIGURATION, packs.toByteArray()).packet()
        );
        equal(List.of(Java776ClientboundEncoder.CORE_PACK), selected.packs(), "known pack");
    }

    private void duplicateKnownPacks() throws Exception {
        JavaPacketWriter packs = new JavaPacketWriter(256);
        packs.writeVarInt(7).writeVarInt(2);
        for (int index = 0; index < 2; index++) {
            packs.writeString("minecraft", 128).writeString("core", 128).writeString("26.2", 128);
        }
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.CONFIGURATION, packs.toByteArray()),
                "duplicate pack response");
    }

    private void unofferedKnownPacks() throws Exception {
        JavaPacketWriter packs = new JavaPacketWriter(128);
        packs.writeVarInt(7)
                .writeVarInt(1)
                .writeString("example", 128)
                .writeString("unoffered", 128)
                .writeString("1", 128);
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.CONFIGURATION, packs.toByteArray()),
                "unoffered pack response");
    }

    private void movementPackets() throws Exception {
        JavaPacketWriter position = new JavaPacketWriter(64);
        position.writeVarInt(0x1e)
                .writeDouble(1.5)
                .writeDouble(-64)
                .writeDouble(2_000_000_000D)
                .writeByte(3);
        Position decodedPosition = require(
                Position.class,
                decoder.decode(JavaConnectionPhase.PLAY, position.toByteArray()).packet()
        );
        equal(1.5, decodedPosition.x(), "position x");
        check(decodedPosition.onGround(), "on ground");
        check(decodedPosition.horizontalCollision(), "horizontal collision");

        JavaPacketWriter rotation = new JavaPacketWriter(32);
        rotation.writeVarInt(0x20).writeFloat(90).writeFloat(-10).writeByte(0);
        Rotation decodedRotation = require(
                Rotation.class,
                decoder.decode(JavaConnectionPhase.PLAY, rotation.toByteArray()).packet()
        );
        equal(90F, decodedRotation.yaw(), "yaw");

        JavaPacketWriter input = new JavaPacketWriter(8);
        input.writeVarInt(0x2b).writeByte(0x71);
        equal(0x71, require(PlayerInput.class,
                decoder.decode(JavaConnectionPhase.PLAY, input.toByteArray()).packet()).flags(), "input flags");

        JavaPacketWriter sprint = new JavaPacketWriter(16);
        sprint.writeVarInt(0x2a).writeVarInt(42).writeVarInt(1).writeVarInt(0);
        EntityAction action = require(
                EntityAction.class,
                decoder.decode(JavaConnectionPhase.PLAY, sprint.toByteArray()).packet());
        equal(42, action.entityId(), "entity action id");
        equal(EntityActionType.START_SPRINTING, action.action(), "entity sprint action");
    }

    private void invalidMovement() throws Exception {
        JavaPacketWriter nan = new JavaPacketWriter(64);
        nan.writeVarInt(0x1e).writeDouble(Double.NaN).writeDouble(0).writeDouble(0).writeByte(0);
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.PLAY, nan.toByteArray()), "NaN coordinate");

        JavaPacketWriter flags = new JavaPacketWriter(64);
        flags.writeVarInt(0x21).writeByte(4);
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.PLAY, flags.toByteArray()),
                "unknown movement flag");

        JavaPacketWriter entityAction = new JavaPacketWriter(16);
        entityAction.writeVarInt(0x2a).writeVarInt(1).writeVarInt(7).writeVarInt(0);
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.PLAY, entityAction.toByteArray()),
                "unknown entity action");
    }

    private void chunkRateSanitization() throws Exception {
        equal(0.01F, chunkRate(Float.NaN), "NaN chunk rate");
        equal(0.01F, chunkRate(Float.NEGATIVE_INFINITY), "negative infinite chunk rate");
        equal(0.01F, chunkRate(-10F), "negative chunk rate");
        equal(4F, chunkRate(4F), "ordinary chunk rate");
        equal(64F, chunkRate(Float.POSITIVE_INFINITY), "positive infinite chunk rate");
        equal(64F, chunkRate(1000F), "excessive chunk rate");
    }

    private float chunkRate(float value) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(8);
        packet.writeVarInt(0x0b).writeFloat(value);
        return require(
                ChunkBatchReceived.class,
                decoder.decode(JavaConnectionPhase.PLAY, packet.toByteArray()).packet())
                .effectiveChunksPerTick();
    }

    private void reconfigurationState() throws Exception {
        JavaProtocolState state = new JavaProtocolState();
        state.selectLogin();
        state.sentLoginSuccess();
        state.receivedLoginAcknowledged();
        state.sentFinishConfiguration();
        state.receivedFinishConfiguration();
        state.sentStartConfiguration();

        ConfigurationAcknowledged acknowledged = require(
                ConfigurationAcknowledged.class,
                decoder.decode(state.inbound(), new byte[] {0x10}).packet());
        check(acknowledged != null, "configuration acknowledgment decoded");
        state.receivedConfigurationAcknowledged();
        equal(JavaConnectionPhase.CONFIGURATION, state.inbound(), "reconfiguration inbound phase");
        equal(JavaConnectionPhase.CONFIGURATION, state.outbound(), "reconfiguration outbound phase");
    }

    private void chatPacket() throws Exception {
        JavaPacketWriter chat = new JavaPacketWriter(512);
        chat.writeVarInt(0x09)
                .writeString("hello", 256)
                .writeLong(1234)
                .writeLong(5678)
                .writeBoolean(false)
                .writeVarInt(0)
                .writeBytes(new byte[]{1, 2, 3})
                .writeByte(0x7a);
        ChatMessage message = require(
                ChatMessage.class,
                decoder.decode(JavaConnectionPhase.PLAY, chat.toByteArray()).packet()
        );
        equal("hello", message.message(), "chat text");
        equal(null, message.signature(), "optional signature");
        bytes(new byte[]{1, 2, 3}, message.acknowledgmentBits(), "acknowledgment bits");

        JavaPacketWriter tooManySignatures = new JavaPacketWriter(64);
        tooManySignatures.writeVarInt(0x08)
                .writeString("command", 256)
                .writeLong(0)
                .writeLong(0)
                .writeVarInt(9);
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.PLAY, tooManySignatures.toByteArray()),
                "argument signature count");
    }

    private void packetArrayValueSemantics() {
        ChatMessage firstChat = new ChatMessage("hello", 1, 2, new byte[] {3}, 4, new byte[] {5, 6, 7}, 8);
        ChatMessage secondChat = new ChatMessage("hello", 1, 2, new byte[] {3}, 4, new byte[] {5, 6, 7}, 8);
        equal(firstChat, secondChat, "chat packet array equality");
        equal(firstChat.hashCode(), secondChat.hashCode(), "chat packet array hash");

        SignedCommand firstCommand = new SignedCommand(
                "go", 1, 2, List.of(new ArgumentSignature("target", new byte[256])), 3, new byte[3], 4);
        SignedCommand secondCommand = new SignedCommand(
                "go", 1, 2, List.of(new ArgumentSignature("target", new byte[256])), 3, new byte[3], 4);
        equal(firstCommand, secondCommand, "signed-command packet array equality");

        UUID sessionId = UUID.fromString("01234567-89ab-cdef-0123-456789abcdef");
        ChatSessionUpdate firstSession = new ChatSessionUpdate(sessionId, 1, new byte[] {2}, new byte[] {3});
        ChatSessionUpdate secondSession = new ChatSessionUpdate(sessionId, 1, new byte[] {2}, new byte[] {3});
        equal(firstSession, secondSession, "chat-session packet array equality");
    }

    private void statusResponse() throws Exception {
        byte[] data = encoder.statusResponse(new Java776ClientboundEncoder.StatusSnapshot(
                "Via \"Endlink\"\nready", 80, 3));
        JavaPacketReader reader = new JavaPacketReader(data);
        equal(0, reader.readVarInt(), "status response id");
        String json = reader.readString(32_767);
        reader.requireFullyRead();
        check(json.contains("\"name\":\"26.2\""), "version name");
        check(json.contains("\"protocol\":776"), "protocol number");
        check(json.contains("Via \\\"Endlink\\\"\\nready"), "description escaped");
        check(json.endsWith("\"enforcesSecureChat\":false}"), "secure chat disabled");

        JavaPacketReader ping = new JavaPacketReader(encoder.pingResponse(44));
        equal(1, ping.readVarInt(), "ping response id");
        equal(44L, ping.readLong(), "ping response payload");
        ping.requireFullyRead();
    }

    private void loginEncoders() throws Exception {
        byte[] publicKey = {1, 2, 3};
        byte[] token = {4, 5, 6, 7};
        JavaPacketReader request = new JavaPacketReader(encoder.encryptionRequest(publicKey, token));
        equal(1, request.readVarInt(), "encryption request id");
        equal("", request.readString(20), "server id");
        bytes(publicKey, request.readByteArray(2048), "public key");
        bytes(token, request.readByteArray(32), "token");
        check(request.readBoolean(), "authenticate flag");
        request.requireFullyRead();
        expectIllegalArgument(
                () -> encoder.encryptionRequest(publicKey, new byte[] {1, 2, 3}),
                "short login verify token");
        expectIllegalArgument(
                () -> encoder.encryptionRequest(publicKey, new byte[] {1, 2, 3, 4, 5}),
                "long login verify token");

        UUID profileId = UUID.fromString("01234567-89ab-cdef-0123-456789abcdef");
        UUID sessionId = UUID.fromString("fedcba98-7654-3210-fedc-ba9876543210");
        LoginProfile profile = new LoginProfile(
                profileId,
                "Player_1",
                List.of(new ProfileProperty("textures", "value", "signature")),
                sessionId
        );
        JavaPacketReader success = new JavaPacketReader(encoder.loginSuccess(profile));
        equal(2, success.readVarInt(), "login success id");
        equal(profileId, success.readUuid(), "profile UUID");
        equal("Player_1", success.readString(16), "profile name");
        equal(1, success.readVarInt(), "property count");
        equal("textures", success.readString(64), "property name");
        equal("value", success.readString(32_767), "property value");
        check(success.readBoolean(), "property signed");
        equal("signature", success.readString(32_767), "property signature");
        equal(sessionId, success.readUuid(), "trailing session UUID");
        success.requireFullyRead();

        JavaPacketReader compression = new JavaPacketReader(encoder.setCompression(256));
        equal(3, compression.readVarInt(), "set compression id");
        equal(256, compression.readVarInt(), "compression threshold");
    }

    private void configurationEncoders() throws Exception {
        JavaPacketReader packs = new JavaPacketReader(
                encoder.selectKnownPacks()
        );
        equal(0x0e, packs.readVarInt(), "select packs id");
        equal(1, packs.readVarInt(), "pack count");
        equal("minecraft", packs.readString(128), "pack namespace");
        equal("core", packs.readString(128), "pack id");
        equal("26.2", packs.readString(128), "pack version");
        packs.requireFullyRead();

        JavaPacketReader features = new JavaPacketReader(encoder.enabledFeatures(List.of("minecraft:vanilla")));
        equal(0x0c, features.readVarInt(), "features id");
        equal(1, features.readVarInt(), "feature count");
        equal("minecraft:vanilla", features.readString(128), "feature");
        features.requireFullyRead();
        expectIllegalArgument(() -> encoder.enabledFeatures(List.of()), "missing vanilla feature");

        JavaPacketReader disconnect = new JavaPacketReader(encoder.configurationDisconnect("not ready"));
        equal(0x02, disconnect.readVarInt(), "configuration disconnect id");
        equal("not ready", readPlainNbtText(disconnect.readRemaining()), "configuration reason");

        bytes(new byte[]{3}, encoder.finishConfiguration(), "finish configuration");
    }

    private void brandPluginMessage() throws Exception {
        byte[] expected = {
                0x01,
                0x0f, 'm', 'i', 'n', 'e', 'c', 'r', 'a', 'f', 't', ':', 'b', 'r', 'a', 'n', 'd',
                0x0b, 'E', 'n', 'd', 'l', 'i', 'n', 'k', 'J', 'a', 'v', 'a'
        };
        bytes(expected, encoder.brandMessage(Java776ClientboundEncoder.BRAND), "brand plugin message");

        // The payload consumes the rest of the packet and carries no outer length of its own.
        JavaPacketReader message = new JavaPacketReader(encoder.brandMessage("Custom"));
        equal(0x01, message.readVarInt(), "plugin message id");
        equal(Java776ClientboundEncoder.BRAND_CHANNEL, message.readString(256), "brand channel");
        JavaPacketReader payload = new JavaPacketReader(message.readRemaining());
        equal("Custom", payload.readString(128), "brand payload string");
        payload.requireFullyRead();

        expectIllegalArgument(
                () -> encoder.configurationPluginMessage("", new byte[0]),
                "empty plugin channel");
        expectIllegalArgument(
                () -> encoder.configurationPluginMessage("minecraft:test", new byte[32_768]),
                "oversized plugin payload");
    }

    private void registryAndTagVectors() throws Exception {
        RegistryData registry = new RegistryData("minecraft:test", List.of(
                new RegistryEntryRef("minecraft:a"),
                new RegistryEntryRef("minecraft:b")
        ));
        byte[] expectedRegistry = {
                0x07,
                0x0e, 'm', 'i', 'n', 'e', 'c', 'r', 'a', 'f', 't', ':', 't', 'e', 's', 't',
                0x02,
                0x0b, 'm', 'i', 'n', 'e', 'c', 'r', 'a', 'f', 't', ':', 'a', 0x00,
                0x0b, 'm', 'i', 'n', 'e', 'c', 'r', 'a', 'f', 't', ':', 'b', 0x00
        };
        bytes(expectedRegistry, encoder.registryData(registry), "registry data vector");

        RegistryTags group = new RegistryTags("minecraft:test", 3, List.of(
                new RegistryTag("minecraft:tag", new int[] {0, 2})
        ));
        byte[] expectedTags = {
                0x0d,
                0x01,
                0x0e, 'm', 'i', 'n', 'e', 'c', 'r', 'a', 'f', 't', ':', 't', 'e', 's', 't',
                0x01,
                0x0d, 'm', 'i', 'n', 'e', 'c', 'r', 'a', 'f', 't', ':', 't', 'a', 'g',
                0x02, 0x00, 0x02
        };
        bytes(expectedTags, encoder.tags(List.of(group)), "tags vector");
        bytes(new byte[] {0x0d, 0x00}, encoder.tags(List.of()), "empty tags vector");

        expectIllegalArgument(
                () -> encoder.tags(List.of(group, new RegistryTags("minecraft:test", 3, List.of()))),
                "duplicate tagged registry");
    }

    private void configurationCatalog() throws Exception {
        Java776ConfigurationCatalog pending = Java776ConfigurationCatalog.pendingCore();
        equal(List.of(), pending.registries(), "pending catalog sends no registry data");
        equal(List.of(), pending.tags(), "pending catalog sends no tag group");
        check(!pending.coversEveryCategory(), "pending catalog is not a complete registry catalog");

        equal(27, Category.values().length, "declared dynamic registry categories");
        equal(
                "CHAT_TYPE,BIOME,DIALOG,DAMAGE_TYPE,TRIM_MATERIAL,TRIM_PATTERN,BANNER_PATTERN,"
                        + "ENCHANTMENT,PAINTING_VARIANT,JUKEBOX_SONG,INSTRUMENT,WOLF_VARIANT,"
                        + "WOLF_SOUND_VARIANT,CAT_VARIANT,CAT_SOUND_VARIANT,CHICKEN_VARIANT,"
                        + "CHICKEN_SOUND_VARIANT,COW_VARIANT,COW_SOUND_VARIANT,FROG_VARIANT,"
                        + "PIG_VARIANT,PIG_SOUND_VARIANT,ZOMBIE_NAUTILUS_VARIANT,WORLD_CLOCK,"
                        + "TIMELINE,DIMENSION_TYPE,SULFUR_CUBE_ARCHETYPE",
                String.join(",", Arrays.stream(Category.values()).map(Enum::name).toList()),
                "deterministic declared category order"
        );

        expectIllegalArgument(
                () -> new RegistryData("minecraft:test", List.of(
                        new RegistryEntryRef("minecraft:a"),
                        new RegistryEntryRef("minecraft:a"))),
                "duplicate registry entry");
        expectIllegalArgument(() -> new RegistryEntryRef(""), "empty entry identifier");
        expectIllegalArgument(
                () -> new RegistryEntryRef("a".repeat(257)),
                "oversized entry identifier");
        expectIllegalArgument(() -> new RegistryTag("minecraft:tag", new int[] {-1}), "negative tag index");
        expectIllegalArgument(
                () -> new RegistryTags("minecraft:test", 2, List.of(
                        new RegistryTag("minecraft:tag", new int[0]),
                        new RegistryTag("minecraft:tag", new int[0]))),
                "duplicate tag");
        expectIllegalArgument(
                () -> new RegistryTags("minecraft:test", 2, List.of(
                        new RegistryTag("minecraft:tag", new int[] {2}))),
                "tag index outside its registry");
        expectIllegalArgument(
                () -> Java776ConfigurationCatalog.of(
                        List.of(
                                new RegistryData("minecraft:test", List.of()),
                                new RegistryData("minecraft:test", List.of())),
                        List.of()),
                "catalog declares one registry twice");
        expectIllegalArgument(
                () -> Java776ConfigurationCatalog.of(
                        List.of(new RegistryData("minecraft:test", List.of(
                                new RegistryEntryRef("minecraft:a")))),
                        List.of(new RegistryTags("minecraft:test", 2, List.of()))),
                "tag group contradicts its registry size");

        Java776ConfigurationCatalog catalog = Java776ConfigurationCatalog.of(
                List.of(new RegistryData("minecraft:test", List.of(new RegistryEntryRef("minecraft:a")))),
                List.of(new RegistryTags("minecraft:test", 1, List.of(
                        new RegistryTag("minecraft:tag", new int[] {0}))))
        );
        equal(1, catalog.registries().size(), "catalog preserves its registry list");
        equal("minecraft:test", catalog.registries().get(0).registryId(), "catalog registry identifier");
        check(!catalog.coversEveryCategory(), "partial catalog is not a complete registry catalog");
    }

    private void playDisconnect() throws Exception {
        JavaPacketReader disconnect = new JavaPacketReader(encoder.playDisconnect("not ready"));
        equal(0x20, disconnect.readVarInt(), "play disconnect id");
        equal("not ready", readPlainNbtText(disconnect.readRemaining()), "play disconnect reason");
    }

    private void positionCorrection() throws Exception {
        JavaPacketReader input = new JavaPacketReader(
                encoder.positionAndLook(7, 1, 2, 3, 0, 0, 0, 90, 45, 0)
        );
        equal(0x48, input.readVarInt(), "position packet id");
        equal(7, input.readVarInt(), "teleport id");
        equal(1D, input.readDouble(), "x");
        equal(2D, input.readDouble(), "y");
        equal(3D, input.readDouble(), "z");
        equal(0D, input.readDouble(), "delta x");
        equal(0D, input.readDouble(), "delta y");
        equal(0D, input.readDouble(), "delta z");
        equal(90F, input.readFloat(), "yaw");
        equal(45F, input.readFloat(), "pitch");
        equal(0, input.readInt(), "relative flags");
        input.requireFullyRead();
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
        try {
            action.run();
        } catch (JavaProtocolException expected) {
            return;
        }
        throw new AssertionError(description + "; expected JavaProtocolException");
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

    private static void expectIllegalArgument(ThrowingRunnable action, String description) throws Exception {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError(description + "; expected IllegalArgumentException");
    }

    private static <T> T require(Class<T> type, Object value) {
        if (!type.isInstance(value)) {
            throw new AssertionError("expected " + type.getSimpleName() + " but got " + value);
        }
        return type.cast(value);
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
