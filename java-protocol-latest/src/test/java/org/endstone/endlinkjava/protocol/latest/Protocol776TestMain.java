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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemEnchantment;
import static org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemStack;
import static org.endstone.endlinkjava.protocol.latest.Java776Packets.JoinGame;
import static org.endstone.endlinkjava.protocol.latest.Java776Packets.SpawnInfo;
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
        test("generated catalog loads and numbers entries", this::generatedFacts);
        test("join game field order", this::joinGameVector);
        test("chunk data and light structure", this::chunkVector);
        test("section fluid count", this::sectionFluidCount);
        test("chunk block entity entries", this::chunkBlockEntities);
        test("generated light table", this::lightTable);
        test("generated joining table", this::joiningTable);
        test("block update position packing", this::blockUpdateVector);
        test("block entity, block action and sign packets", this::blockEntityPackets);
        test("packed palette values pack low bits first", this::packedValues);
        test("serverbound plugin messages decode", this::serverboundPluginMessages);
        test("unknown identifiers are tolerated only after authentication", this::unknownIdentifiers);
        test("position correction fields", this::positionCorrection);
        test("tab list add and remove vectors", this::tabListVectors);
        test("entity spawn, move and removal vectors", this::entityVectors);
        test("use, release and drop decode", this::itemActionVectors);
        test("container click decodes its hashed stacks", this::containerClickVector);
        test("block interaction acknowledgment", this::blockChangedAckVector);
        test("a sound names itself rather than being indexed", this::soundVector);
        test("the experience bar is the level, the fraction and the total behind both",
                this::experienceVector);
        test("an item's enchantments are written as the component the client reads",
                this::itemEnchantmentVector);
        test("picking a stack up names the stack, the taker and how many",
                this::takeItemEntityVector);
        test("sunlight comes in through the wall from the next column", this::neighbourLight);
        test("light spreads across a chunk seam from a hole beyond it", this::lightSpreadsAcrossTheSeam);
        test("light comes in from a diagonal neighbour", this::lightComesInFromTheCorner);
        test("the full face of a partial block stops light", this::fullFacesStopLight);
        test("a dialog is written inline and answers by name", this::dialogVector);
        test("titles and the action bar are the game's own bytes", this::titleVectors);
        test("what an entity looks like is written as the game reads it",
                this::entityAppearanceVectors);
        test("right-clicking an entity is read the way the game writes it",
                this::interactVectors);
        test("a line break survives as a space where Java draws one line",
                this::singleLineText);
        test("a web address opens when a Java player clicks it",
                this::webAddresses);
        test("a component is split into rows wherever its text breaks",
                this::componentLines);
        test("glyph widths are the game's own, and a row is measured the way it measures one",
                this::fontWidths);
        test("several rows are stacked, centred, and take the width of the widest",
                this::hudRows);
        test("a boss bar's six operations are the game's own bytes", this::bossBarVectors);
        test("a command tree is the game's own bytes", this::commandTreeVector);
        test("a completion answer is the game's own bytes", this::commandSuggestionVectors);
        test("a malformed command tree is refused", this::malformedCommandTree);
        test("game mode and flight are the game's own bytes", this::abilityVectors);
        test("the hearts a player may have are the game's own bytes",
                this::attributeVectors);
        test("the box that makes a display clickable is the game's own bytes",
                this::interactionVectors);
        test("a display turned about the vertical is the game's own bytes",
                this::displayRotationVectors);
        test("26.3 is renumbered by name, and agrees with its own catalog", this::wireRenumbering777);
        test("26.4 and 26.4.1 are renumbered by name", this::wireRenumbering778);
        test("26.4's layouts", this::layouts778);
        test("dialog inputs and their answers", this::dialogInputs);
        test("light agrees with a plain flood fill", this::columnLight);
        test("a column encodes the same whatever was encoded before it", this::reusedScratch);
        test("encoding a column makes little more garbage than the packet itself", this::chunkGarbage);
        test("26.4's cancelled item use and shifted player actions", this::serverbound778);
        test("a 26.3 join writes its game modes the 26.3 way", this::joinGame777);
        test("a 26.3 entity position is a linear path with no delta", this::entityPositionSync777);
        test("a 26.3 light mask is a byte array", this::lightUpdate777);
        test("26.3's punch, teleport acceptance and shifted player actions", this::serverbound777);
        test("a status ping names each release to its own client", this::status777);
        test("particles in the 26.2 and 26.3 layouts", this::particles777);
        test("26.3's swing packet and renumbered animations", this::animations777);
        test("26.3 sends a sign's lines before its side", this::signUpdate777);
        test("equipment, swings and thrown entities, and a Java player's skin on the tab list",
                this::bodyVectors);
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

        // A login handshake naming another version decodes, and carries that version, because which
        // versions may log in is policy rather than parsing. It is refused one layer up, in
        // JavaClientSession, immediately after the login phase is selected and before anything is
        // spent on the connection - and refusing it there rather than here is what lets the player
        // be told why, since the handshake phase has no disconnect packet of its own.
        byte[] oldLogin = packet.clone();
        oldLogin[1] = (byte) 0x87;
        Handshake old = require(Handshake.class,
                decoder.decode(JavaConnectionPhase.HANDSHAKE, oldLogin).packet());
        equal(775, old.protocolVersion(), "an older login protocol is carried, not thrown on");
        equal(HandshakeIntent.LOGIN, old.intent(), "with its intent intact for the policy above");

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

    private void generatedFacts() throws Exception {
        Java776Facts facts = Java776Facts.load();
        equal("26.2", facts.minecraftVersion(), "generated facts version");
        equal(776, facts.protocolVersion(), "generated facts protocol");
        check(facts.catalog().coversEveryCategory(), "generated catalog covers every dynamic registry");
        equal(27, facts.catalog().registries().size(), "generated registry count");

        // Tags are not optional: a client that receives none cannot parse dimension_type, whose
        // infiniburn field is a block tag, nor any enchantment, whose exclusive_set is one too.
        check(!facts.catalog().tags().isEmpty(), "tag groups are generated");
        Map<String, RegistryTags> tagsByRegistry = new LinkedHashMap<>();
        for (RegistryTags group : facts.catalog().tags()) {
            tagsByRegistry.put(group.registryId(), group);
        }
        check(tagsByRegistry.containsKey("minecraft:block"), "block tags are offered");
        check(tagsByRegistry.containsKey("minecraft:item"), "item tags are offered");
        check(tagsByRegistry.containsKey("minecraft:enchantment"), "enchantment tags are offered");

        RegistryTags blocks = tagsByRegistry.get("minecraft:block");
        RegistryTag infiniburn = null;
        for (RegistryTag tag : blocks.tags()) {
            if (tag.tagId().equals("minecraft:infiniburn_overworld")) {
                infiniburn = tag;
            }
        }
        check(infiniburn != null, "the overworld dimension type's infiniburn tag is offered");
        check(infiniburn.entries().length > 0, "infiniburn_overworld is not empty");

        // A dynamic registry's tag indices must address the very entries this catalog sends.
        RegistryTags enchantments = tagsByRegistry.get("minecraft:enchantment");
        equal(facts.catalog().entryCount("minecraft:enchantment").orElseThrow(),
                enchantments.registryEntryCount(),
                "enchantment tags index the offered enchantment registry");

        // An entry id is its position in the Registry Data packet, so it must be stable and dense.
        int overworld = facts.catalog()
                .entryIndex("minecraft:dimension_type", "minecraft:overworld").orElseThrow();
        check(overworld >= 0, "overworld has a dimension id");
        int biomes = facts.catalog().entryCount("minecraft:worldgen/biome").orElseThrow();
        int plains = facts.catalog()
                .entryIndex("minecraft:worldgen/biome", "minecraft:plains").orElseThrow();
        check(plains >= 0 && plains < biomes, "plains is inside the biome registry");
        check(facts.catalog().entryIndex("minecraft:worldgen/biome", "minecraft:nope").isEmpty(),
                "an absent biome has no id");

        equal(0, facts.requireBlockStateId("minecraft:air"), "air is state zero");
        check(facts.requireBlockStateId("minecraft:stone") != 0, "stone is not air");
        expectProtocol(() -> facts.requireBlockStateId("minecraft:not_a_block"),
                "an unextracted block has no state id");
    }

    private void joinGameVector() throws Exception {
        SpawnInfo spawn = new SpawnInfo(
                7, "minecraft:overworld", 0x0102_0304_0506_0708L, 0, -1, false, true, 0, 63);
        JoinGame join = new JoinGame(
                11, false, List.of("minecraft:overworld"), 80, 8, 8, false, true, false, spawn, true, false);
        JavaPacketReader input = new JavaPacketReader(new Java776ClientboundEncoder(4096).joinGame(join));
        equal(0x31, input.readVarInt(), "join game id");
        equal(11, input.readInt(), "entity id");
        check(!input.readBoolean(), "hardcore flag");
        equal(1, input.readVarInt(), "world count");
        equal("minecraft:overworld", input.readString(256), "world name");
        equal(80, input.readVarInt(), "max players");
        equal(8, input.readVarInt(), "view distance");
        equal(8, input.readVarInt(), "simulation distance");
        check(!input.readBoolean(), "reduced debug");
        check(input.readBoolean(), "respawn screen");
        check(!input.readBoolean(), "limited crafting");
        equal(7, input.readVarInt(), "dimension type id");
        equal("minecraft:overworld", input.readString(256), "spawn world");
        equal(0x0102_0304_0506_0708L, input.readLong(), "hashed seed");
        equal(0, (int) input.readByte(), "game mode");
        equal(-1, (int) input.readByte(), "previous game mode");
        check(!input.readBoolean(), "debug world");
        check(input.readBoolean(), "flat world");
        check(!input.readBoolean(), "no death location");
        equal(0, input.readVarInt(), "portal cooldown");
        equal(63, input.readVarInt(), "sea level");
        check(input.readBoolean(), "online mode");
        check(!input.readBoolean(), "secure chat enforcement");
        input.requireFullyRead();

        expectIllegalArgument(
                () -> new JoinGame(1, false, List.of(), 1, 8, 8, false, true, false, spawn, false, false),
                "offline mode is rejected");
        expectIllegalArgument(
                () -> new JoinGame(1, false, List.of(), 1, 8, 8, false, true, false, spawn, true, true),
                "secure chat enforcement is rejected");
    }

    private void sectionFluidCount() throws Exception {
        Java776Fluids fluids = Java776Fluids.load();
        Java776Facts facts = Java776Facts.load();
        int water = facts.requireBlockStateId("minecraft:water");
        int slab = -1;
        for (int state = 1; slab < 0; state++) {
            if (facts.blockStates().isWaterlogged(state)) {
                slab = state;
            }
        }
        equal(11_792, fluids.size(), "states the game gives a fluid");
        check(fluids.holdsFluid(water) && fluids.holdsFluid(water + 15), "still and flowing water");
        check(fluids.holdsFluid(water + 16) && fluids.holdsFluid(water + 31), "still and flowing lava");
        check(!fluids.holdsFluid(water - 1) && !fluids.holdsFluid(water + 32), "the states around them");
        check(fluids.holdsFluid(slab), "a waterlogged block");
        check(!fluids.holdsFluid(facts.blockStates().dry(slab)), "the same block dry");

        int[] states = new int[Java776Chunk.SECTION_BLOCKS];
        states[0] = water;
        states[1] = water + 16;
        states[2] = slab;
        states[3] = facts.blockStates().dry(slab);
        states[4] = 1;
        Java776ChunkEncoder encoder = new Java776ChunkEncoder(1 << 20, 0, 66, Java776Light.load());
        equal(3, sectionFluid(encoder, new Java776Chunk.Dense(states, 4)), "a section with some fluid");
        equal(4096, sectionFluid(encoder, new Java776Chunk.Uniform(water, 4)), "a section of water");
        equal(0, sectionFluid(encoder, new Java776Chunk.Uniform(1, 4)), "a section of stone");
        equal(0, sectionFluid(encoder, new Java776Chunk.Uniform(0, 4)), "a section of air");
    }

    private static int sectionFluid(Java776ChunkEncoder encoder, Java776Chunk.Section section) throws Exception {
        JavaPacketReader input = new JavaPacketReader(encoder.levelChunkWithLight(
                new Java776Chunk.Column(0, 0, 0, List.of(section))));
        input.readVarInt();
        input.readInt();
        input.readInt();
        for (int maps = input.readVarInt(); maps > 0; maps--) {
            input.readVarInt();
            for (int longs = input.readVarInt(); longs > 0; longs--) {
                input.readLong();
            }
        }
        JavaPacketReader sections = new JavaPacketReader(input.readByteArray(1 << 20));
        sections.readShort();
        return sections.readShort();
    }

    private void chunkVector() throws Exception {
        int[] states = new int[Java776Chunk.SECTION_BLOCKS];
        for (int index = 0; index < states.length; index++) {
            states[index] = index % 2 == 0 ? 0 : 5;
        }
        Java776Chunk.Column column = new Java776Chunk.Column(
                -2, 3, 0, List.of(new Java776Chunk.Dense(states, 4)));
        byte[] packet = new Java776ChunkEncoder(1 << 20, 0, 66, Java776Light.load()).levelChunkWithLight(column);

        JavaPacketReader input = new JavaPacketReader(packet);
        equal(0x2d, input.readVarInt(), "chunk data id");
        equal(-2, input.readInt(), "chunk X");
        equal(3, input.readInt(), "chunk Z");

        equal(2, input.readVarInt(), "heightmap count");
        for (int index = 0; index < 2; index++) {
            input.readVarInt();
            int longs = input.readVarInt();
            // 256 nine-bit values, seven per long, none crossing a boundary (CHUNK-013).
            equal(37, longs, "heightmap long count");
            for (int word = 0; word < longs; word++) {
                input.readLong();
            }
        }

        JavaPacketReader sections = new JavaPacketReader(input.readByteArray(1 << 20));
        equal(2048, (int) sections.readShort(), "non-air block count");
        equal(0, (int) sections.readShort(), "liquid count");
        equal(4, sections.readUnsignedByte(), "indirect palettes start at four bits");
        equal(2, sections.readVarInt(), "palette length");
        equal(0, sections.readVarInt(), "first palette entry is air");
        equal(5, sections.readVarInt(), "second palette entry");
        // 4096 entries at 4 bits is 16 per long, and the long count is never prefixed (CHUNK-008).
        for (int word = 0; word < 256; word++) {
            sections.readLong();
        }
        equal(0, sections.readUnsignedByte(), "biome palette is single valued");
        equal(4, sections.readVarInt(), "biome id");
        sections.requireFullyRead();

        equal(0, input.readVarInt(), "block entity count");

        // One real section plus the outer sections below and above (CHUNK-016). Light is per block
        // rather than per section, so every section carries an array: the test column is solid in
        // the strips where x is odd and empty where it is even, and the light has to follow that
        // rather than darkening the whole section because something in it is not air.
        equal(1, input.readVarInt(), "sky mask words");
        equal(0b111L, input.readLong(), "every section carries sky light values");
        equal(1, input.readVarInt(), "block mask words");
        equal(0b111L, input.readLong(), "every section carries block light values");
        equal(0, input.readVarInt(), "empty sky mask words");
        equal(0, input.readVarInt(), "empty block mask words");
        equal(3, input.readVarInt(), "sky light array count");

        byte[] below = input.readByteArray(4096);
        equal(2048, below.length, "sky light arrays are 2048 bytes");
        check(allBytes(below, (byte) 0x00), "the section below the world sees no sky");

        byte[] inside = input.readByteArray(4096);
        // A nibble pair is one even index and one odd index, and the index is (y<<8)|(z<<4)|x, so
        // the low nibble is an x-even block - open to the sky - and the high nibble an x-odd one,
        // which has solid blocks above it all the way up. State 5 is one the generated table calls
        // opaque, so the lit strips do not bleed sideways into it.
        check(allBytes(inside, (byte) 0x0f), "only the open strips of the column are lit");

        byte[] above = input.readByteArray(4096);
        check(allBytes(above, (byte) 0xff), "the section above the column is fully lit");

        equal(3, input.readVarInt(), "block light array count");
        for (int index = 0; index < 3; index++) {
            byte[] dark = input.readByteArray(4096);
            check(allBytes(dark, (byte) 0x00), "nothing in the column gives off light");
        }
        input.requireFullyRead();
    }

    /**
     * Light is the one thing the other edition never sends, so all of it is worked out here, and
     * what a block does to light is not something any packet or data report states.
     *
     * <p>Treating every non-air block as opaque - all that was possible before the table existed -
     * puts a hard shadow under every flower, blackens every pane of glass, and renders every chest,
     * sign and banner black, because a block entity is lit by the light at its own position and a
     * block that stops light holds none.
     */
    private void lightTable() throws Exception {
        Java776Light light = Java776Light.load();
        Java776Facts facts = Java776Facts.load();
        equal(light.size(), 32_366, "the table covers every block state");

        int air = facts.requireBlockStateId("minecraft:air");
        int stone = facts.requireBlockStateId("minecraft:stone");
        equal(0, light.dampening(air), "air takes nothing out of the light");
        equal(15, light.dampening(stone), "stone takes all of it");
        equal(0, light.emission(air), "air gives off nothing");
        check(light.passesSunlight(air), "sunlight falls through air");
        check(!light.passesSunlight(stone), "and not through stone");

        // Leaves are the reason a shadow is not all-or-nothing: they take one level, not fifteen.
        int leaves = facts.requireBlockStateId("minecraft:oak_leaves");
        equal(1, light.dampening(leaves), "leaves take one level out of the light");

        // A state the table cannot cover is treated as a wall rather than as a hole, so a missing
        // value costs a shadow rather than light leaking through a building.
        equal(15, light.dampening(-1), "an unknown state is opaque");
        equal(15, light.dampening(light.size()), "and so is one past the end");
        equal(0, light.emission(-1), "an unknown state gives off nothing");
    }

    private void blockEntityPackets() throws Exception {
        equal(0x06, new JavaPacketReader(encoder.blockEntityData(1, 2, 3, 7, new byte[] {10, 0}))
                .readVarInt(), "block entity data packet id");
        JavaPacketReader action = new JavaPacketReader(encoder.blockEvent(1, 2, 3, 1, 1));
        equal(0x07, action.readVarInt(), "block event packet id");
        action.readLong();
        equal(1, action.readUnsignedByte(), "action");
        equal(1, action.readUnsignedByte(), "parameter");
        equal(0, action.readVarInt(), "block");
        equal(0x3c, new JavaPacketReader(encoder.openSignEditor(1, 2, 3, true)).readVarInt(),
                "open sign editor packet id");
    }

    /**
     * One block, after its column has been sent. It carries its position as a single packed long,
     * and a sign error there puts the block somewhere else in the world rather than failing.
     */
    private void blockUpdateVector() throws Exception {
        byte[] packet = encoder.blockUpdate(-31, -47, 4097, 12345);
        JavaPacketReader input = new JavaPacketReader(packet);
        equal(0x08, input.readVarInt(), "block update packet id");
        long packed = input.readLong();
        equal(-31, (int) (packed >> 38), "x survives the packing");
        equal(-47, (int) (packed << 52 >> 52), "and so does a negative y");
        equal(4097, (int) (packed << 26 >> 38), "and so does z");
        equal(12345, input.readVarInt(), "the state comes after it");
        equal(0, input.remaining(), "and nothing else does");
    }

    /**
     * Bedrock puts no arms on a fence, a wall, a pane or a bar: it sends one state and its client
     * decides from the neighbours, every frame. A Java client draws the state it is sent, so without
     * this table a fence line is a row of separate posts.
     */
    private void joiningTable() throws Exception {
        Java776Connections joints = Java776Connections.load();
        Java776Facts facts = Java776Facts.load();
        equal(32_366, joints.size(), "the table covers every block state");
        check(joints.blocks() > 0, "and describes the blocks that decide their own arms");

        int air = facts.requireBlockStateId("minecraft:air");
        int stone = facts.requireBlockStateId("minecraft:stone");
        int leaves = facts.requireBlockStateId("minecraft:oak_leaves");
        check(!joints.joins(air) && !joints.joins(stone), "neither air nor stone has arms");

        // Every joining block reaches its own kind, on every side, in every state it has. That is
        // what a fence line is, and it is the one thing the table has to get right.
        for (int stateId = 0; stateId < joints.size(); stateId++) {
            if (!joints.joins(stateId)) {
                continue;
            }
            for (int side = 0; side < Java776Connections.SIDES; side++) {
                check(joints.reaches(stateId, stateId, side), "a joining block reaches its own kind");
                check(joints.reaches(stateId, stone, side), "and reaches solid stone");
                check(!joints.reaches(stateId, air, side), "and reaches nothing through air");
                // Leaves are solid and are still not joined to: the game refuses the connection by
                // name, which is why the answers have to come from it rather than from the shape.
                check(!joints.reaches(stateId, leaves, side), "and does not reach leaves");
                check(!joints.reaches(stateId, -1, side), "or a neighbour outside the column");
            }
        }

        // A wall is the only joining block with a post, and its arms have three states rather than
        // two. Writing arms into a state has to stay inside that state's own block.
        int wall = -1;
        int fence = -1;
        for (int stateId = 0; stateId < joints.size() && (wall < 0 || fence < 0); stateId++) {
            if (joints.hasPost(stateId)) {
                wall = wall < 0 ? stateId : wall;
            } else if (joints.joins(stateId)) {
                fence = fence < 0 ? stateId : fence;
            }
        }
        check(wall >= 0 && fence >= 0, "the table carries both a wall and a fence");
        equal(3, joints.armStates(wall), "a wall's arm is none, low or tall");
        equal(2, joints.armStates(fence), "a fence's arm is there or it is not");
        equal(0, joints.armStates(stone), "and stone has no arms at all");

        int bare = joints.withArms(fence, Java776Connections.ARM_NONE, Java776Connections.ARM_NONE,
                Java776Connections.ARM_NONE, Java776Connections.ARM_NONE);
        int reaching = joints.withArms(bare, Java776Connections.ARM_LOW, Java776Connections.ARM_NONE,
                Java776Connections.ARM_NONE, Java776Connections.ARM_NONE);
        check(reaching != bare, "an arm changes the state");
        equal(bare, joints.withArms(reaching, Java776Connections.ARM_NONE,
                Java776Connections.ARM_NONE, Java776Connections.ARM_NONE,
                Java776Connections.ARM_NONE), "and taking it away puts the state back");
        check(joints.joins(reaching), "a fence with an arm is still the same fence");

        int raised = joints.withPost(wall, true);
        int lowered = joints.withPost(wall, false);
        check(raised != lowered, "a wall post is written into the state");
        check(joints.isRaisedWallPost(raised), "and reads back as raised");
        check(!joints.isRaisedWallPost(lowered), "or as lowered");
        equal(stone, joints.withPost(stone, true), "a block with no post is left alone");

        // What stands on a wall decides its arms and its post. Stone above makes every arm tall and
        // raises the post; open air above does neither.
        for (int side = 0; side < Java776Connections.SIDES; side++) {
            check(joints.makesArmTall(stone, side), "stone above a wall makes its arm tall");
            check(!joints.makesArmTall(air, side), "and air above it does not");
        }
        check(joints.raisesPost(stone), "stone above a wall raises its post");
        check(!joints.raisesPost(air), "and air above it does not");

        // The post rule itself. A wall with no arms is a post; one with a straight run through it is
        // not, unless what stands on it says otherwise; and a tall run through it never is.
        check(joints.postUp(Java776Connections.ARM_NONE, Java776Connections.ARM_NONE,
                        Java776Connections.ARM_NONE, Java776Connections.ARM_NONE, false),
                "a wall reaching nothing is a post");
        check(!joints.postUp(Java776Connections.ARM_LOW, Java776Connections.ARM_LOW,
                        Java776Connections.ARM_NONE, Java776Connections.ARM_NONE, false),
                "a straight low run through it is not");
        check(joints.postUp(Java776Connections.ARM_LOW, Java776Connections.ARM_LOW,
                        Java776Connections.ARM_NONE, Java776Connections.ARM_NONE, true),
                "unless what stands on it raises one");
        check(!joints.postUp(Java776Connections.ARM_TALL, Java776Connections.ARM_TALL,
                        Java776Connections.ARM_NONE, Java776Connections.ARM_NONE, true),
                "and a tall run through it never is");
        check(joints.postUp(Java776Connections.ARM_LOW, Java776Connections.ARM_NONE,
                        Java776Connections.ARM_NONE, Java776Connections.ARM_NONE, false),
                "a wall reaching only one way is a post");
    }

    /**
     * A chest, a sign or a shulker box has an empty block model and is drawn by a renderer that only
     * runs where a block entity exists, so a column that names none of them renders none of them -
     * the block is there, solid and in the way, and nothing is drawn.
     */
    private void chunkBlockEntities() throws Exception {
        byte[] noData = {0};
        byte[] someData = {10, 0};   // an unnamed compound holding nothing
        Java776Chunk.Column column = new Java776Chunk.Column(
                0, 0, 0,
                List.of(new Java776Chunk.Uniform(0, 4)),
                List.of(
                        new Java776Chunk.BlockEntity(1, 70, 5, 3, noData),
                        new Java776Chunk.BlockEntity(15, -64, 0, 7, someData)));
        byte[] packet = new Java776ChunkEncoder(1 << 20, 0, 66, Java776Light.load()).levelChunkWithLight(column);

        JavaPacketReader input = new JavaPacketReader(packet);
        input.readVarInt();
        input.readInt();
        input.readInt();
        equal(2, input.readVarInt(), "heightmap count");
        for (int index = 0; index < 2; index++) {
            input.readVarInt();
            int longs = input.readVarInt();
            for (int word = 0; word < longs; word++) {
                input.readLong();
            }
        }
        input.readByteArray(1 << 20);

        equal(2, input.readVarInt(), "block entity count");
        // X and Z share one byte, X first, and Y is a signed short so the bottom of the world fits.
        equal(0x15, input.readUnsignedByte(), "the two horizontal positions pack into one byte");
        equal(70, (int) input.readShort(), "the height is absolute");
        equal(3, input.readVarInt(), "the renderer type");
        equal(0, input.readUnsignedByte(), "a block entity with no data is a bare TAG_End");
        equal(0xf0, input.readUnsignedByte(), "the second entry packs its own position");
        equal(-64, (int) input.readShort(), "a negative height is written as a signed short");
        equal(7, input.readVarInt(), "the second renderer type");
        equal(10, input.readUnsignedByte(), "data is a whole NBT root, so it names its own type");
        equal(0, input.readUnsignedByte(), "the compound ends");
    }

    private static boolean allBytes(byte[] values, byte expected) {
        for (byte value : values) {
            if (value != expected) {
                return false;
            }
        }
        return true;
    }

    private void packedValues() throws Exception {
        JavaPacketWriter output = new JavaPacketWriter(64);
        Java776ChunkEncoder.writePackedValues(output, new int[] {1, 2, 3}, 4);
        JavaPacketReader input = new JavaPacketReader(output.toByteArray());
        // Values occupy low bits first: 1, then 2 at bit 4, then 3 at bit 8.
        equal(0x321L, input.readLong(), "values pack low bits first");
        input.requireFullyRead();

        equal(1, Java776ChunkEncoder.bitsFor(2), "two values need one bit");
        equal(4, Java776ChunkEncoder.bitsFor(16), "sixteen values need four bits");
        equal(5, Java776ChunkEncoder.bitsFor(17), "seventeen values need five bits");
    }

    private void serverboundPluginMessages() throws Exception {
        // A vanilla client announces its own brand in configuration (0x02) and again in play (0x16).
        JavaPacketWriter brand = new JavaPacketWriter(128);
        brand.writeVarInt(0x02).writeString("minecraft:brand", 256).writeString("vanilla", 128);
        PluginMessage configured = require(PluginMessage.class,
                decoder.decode(JavaConnectionPhase.CONFIGURATION, brand.toByteArray()).packet());
        equal("minecraft:brand", configured.channel(), "configuration brand channel");
        equal("vanilla", new JavaPacketReader(configured.payload()).readString(128), "brand payload");

        JavaPacketWriter play = new JavaPacketWriter(128);
        play.writeVarInt(0x16).writeString("minecraft:brand", 256).writeString("vanilla", 128);
        equal("minecraft:brand",
                require(PluginMessage.class,
                        decoder.decode(JavaConnectionPhase.PLAY, play.toByteArray()).packet()).channel(),
                "play brand channel");

        // Play client_information carries the same fields as its configuration counterpart.
        JavaPacketWriter settings = new JavaPacketWriter(128);
        settings.writeVarInt(0x0e)
                .writeString("cs_CZ", 32)
                .writeByte(12)
                .writeVarInt(0)
                .writeBoolean(true)
                .writeByte(0x7f)
                .writeVarInt(1)
                .writeBoolean(false)
                .writeBoolean(true)
                .writeVarInt(2);
        equal("cs_CZ",
                require(ClientSettings.class,
                        decoder.decode(JavaConnectionPhase.PLAY, settings.toByteArray()).packet()).locale(),
                "play client information locale");
    }

    private void unknownIdentifiers() throws Exception {
        // After authentication an untranslated identifier is reported, not fatal, and its body is
        // left unparsed rather than being required to read cleanly.
        byte[] configuration = {0x40, 0x01, 0x02, 0x03};
        UnhandledPacket unhandledConfiguration = require(UnhandledPacket.class,
                decoder.decode(JavaConnectionPhase.CONFIGURATION, configuration).packet());
        equal(0x40, unhandledConfiguration.packetId(), "unhandled configuration identifier");

        Java776Packets.SetBeacon beacon = require(Java776Packets.SetBeacon.class,
                decoder.decode(JavaConnectionPhase.PLAY, new byte[] {0x34, 0x01, 0x09, 0x00}).packet());
        equal(9, beacon.primary(), "beacon primary");
        equal(Java776Packets.SetBeacon.NONE, beacon.secondary(), "no beacon secondary");

        // 0x36 is set_command_block, a real protocol 776 identifier this does not translate. It was
        // swing, then custom_click_action, then container_button_click, until each of those became
        // a packet this understands - which is what this test is really for. Every one of those
        // numbers came out of the game's own registration order, so this line is also a check that
        // the order is being read correctly: an identifier that is not a real one would be a test
        // that proves nothing.
        byte[] play = {0x36, 0x00};
        equal(0x36,
                require(UnhandledPacket.class,
                        decoder.decode(JavaConnectionPhase.PLAY, play).packet()).packetId(),
                "unhandled play identifier");

        // Before authentication nothing is tolerated.
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.STATUS, new byte[] {0x40}),
                "unknown status identifier is refused");
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.LOGIN, new byte[] {0x40}),
                "unknown login identifier is refused");
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.HANDSHAKE, new byte[] {0x40}),
                "unknown handshake identifier is refused");
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.CLOSED, new byte[] {0x00}),
                "a closed connection decodes nothing");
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

    /**
     * The packets an action arrives as, each read the way the game's own codec reads it.
     *
     * <p>The field orders here are not the orders the packets' own field lists suggest, and two of
     * them were wrong in the notes this was written from: {@code player_action} sends the action
     * before the block it is about, and {@code use_item_on} sends its hand before the hit result.
     * Both were read out of the 26.2 server's bytecode.
     */
    private void itemActionVectors() throws Exception {
        JavaPacketWriter swing = new JavaPacketWriter(8);
        swing.writeVarInt(0x3f).writeVarInt(1);
        equal(OFF_HAND,
                require(Swing.class,
                        decoder.decode(JavaConnectionPhase.PLAY, swing.toByteArray()).packet()).hand(),
                "swing hand");

        JavaPacketWriter use = new JavaPacketWriter(32);
        use.writeVarInt(0x43).writeVarInt(0).writeVarInt(7).writeFloat(-180).writeFloat(45);
        UseItem decodedUse = require(
                UseItem.class, decoder.decode(JavaConnectionPhase.PLAY, use.toByteArray()).packet());
        equal(7, decodedUse.sequence(), "use sequence");
        equal(45F, decodedUse.pitch(), "use pitch");

        JavaPacketWriter useOn = new JavaPacketWriter(64);
        useOn.writeVarInt(0x42)
                .writeVarInt(0)
                .writeLong(Java776ClientboundEncoder.blockPosition(-3, 97, 12))
                .writeVarInt(1)
                .writeFloat(0.5F)
                .writeFloat(1F)
                .writeFloat(0.25F)
                .writeBoolean(false)
                .writeBoolean(false)
                .writeVarInt(9);
        UseItemOn decodedUseOn = require(UseItemOn.class,
                decoder.decode(JavaConnectionPhase.PLAY, useOn.toByteArray()).packet());
        equal(-3, decodedUseOn.blockX(), "use-on block x");
        equal(97, decodedUseOn.blockY(), "use-on block y");
        equal(12, decodedUseOn.blockZ(), "use-on block z");
        equal(1, decodedUseOn.face(), "use-on face");
        equal(0.25F, decodedUseOn.cursorZ(), "use-on cursor z");
        equal(9, decodedUseOn.sequence(), "use-on sequence");

        JavaPacketWriter release = new JavaPacketWriter(32);
        release.writeVarInt(0x29)
                .writeVarInt(PlayerActionType.RELEASE_USE_ITEM.ordinal())
                .writeLong(Java776ClientboundEncoder.blockPosition(0, 0, 0))
                .writeByte(0)
                .writeVarInt(11);
        PlayerAction decodedRelease = require(PlayerAction.class,
                decoder.decode(JavaConnectionPhase.PLAY, release.toByteArray()).packet());
        equal(PlayerActionType.RELEASE_USE_ITEM, decodedRelease.action(),
                "release action");
        equal(11, decodedRelease.sequence(), "release sequence");

        JavaPacketWriter startBreak = new JavaPacketWriter(32);
        startBreak.writeVarInt(0x29)
                .writeVarInt(PlayerActionType.START_DESTROY_BLOCK.ordinal())
                .writeLong(Java776ClientboundEncoder.blockPosition(0, 97, 0))
                .writeByte(1)
                .writeVarInt(12);
        PlayerAction decodedBreak = require(PlayerAction.class,
                decoder.decode(JavaConnectionPhase.PLAY, startBreak.toByteArray()).packet());
        equal(PlayerActionType.START_DESTROY_BLOCK, decodedBreak.action(),
                "break action");
        equal(97, decodedBreak.blockY(), "break block y");
        equal(1, decodedBreak.face(), "break face");

        JavaPacketWriter badAction = new JavaPacketWriter(32);
        badAction.writeVarInt(0x29).writeVarInt(64).writeLong(0).writeByte(0).writeVarInt(0);
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.PLAY, badAction.toByteArray()),
                "an unknown player action is refused");

        JavaPacketWriter badFace = new JavaPacketWriter(32);
        badFace.writeVarInt(0x29).writeVarInt(0).writeLong(0).writeByte(9).writeVarInt(0);
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.PLAY, badFace.toByteArray()),
                "an out-of-range block face is refused");
    }

    /**
     * A click on a slot, whose tail is a map of hashed stacks and one more hashed stack.
     *
     * <p>This is the packet whose length cannot be known without reading all of it: the changed
     * slots are variable in number and each stack is variable in size, so a decoder that skipped the
     * tail would have no way to tell a well-formed packet from a truncated one.
     */
    private void containerClickVector() throws Exception {
        JavaPacketWriter click = new JavaPacketWriter(128);
        click.writeVarInt(0x12)
                .writeVarInt(0)
                .writeVarInt(4)
                .writeShort(36)
                .writeByte(0)
                .writeVarInt(ContainerClickKind.PICKUP.ordinal())
                // one changed slot, holding nothing
                .writeVarInt(1)
                .writeShort(36)
                .writeBoolean(false)
                // the carried stack: eight of item 42, one component added and one removed
                .writeBoolean(true)
                .writeVarInt(42)
                .writeVarInt(8)
                .writeVarInt(1)
                .writeVarInt(3)
                .writeInt(0x1234)
                .writeVarInt(1)
                .writeVarInt(5);
        ContainerClick decoded = require(ContainerClick.class,
                decoder.decode(JavaConnectionPhase.PLAY, click.toByteArray()).packet());
        equal(4, decoded.stateId(), "click state id");
        equal(36, decoded.slot(), "clicked slot");
        equal(ContainerClickKind.PICKUP, decoded.kind(), "click kind");
        equal(1, decoded.changedSlots().size(), "changed slot count");
        check(!decoded.changedSlots().get(0).stack().present(), "changed slot is empty");
        check(decoded.carried().present(), "carried stack is present");
        equal(42, decoded.carried().itemId(), "carried item id");
        equal(8, decoded.carried().count(), "carried count");
        equal(1, decoded.carried().addedComponents(), "carried added components");
        equal(1, decoded.carried().removedComponents(), "carried removed components");

        JavaPacketWriter close = new JavaPacketWriter(8);
        close.writeVarInt(0x13).writeVarInt(0);
        equal(0, require(ContainerClose.class,
                        decoder.decode(JavaConnectionPhase.PLAY, close.toByteArray()).packet())
                        .containerId(),
                "closed container id");
    }

    /** The answer that unblocks a Java client's own prediction after it interacts with a block. */
    private void blockChangedAckVector() throws Exception {
        JavaPacketReader input = new JavaPacketReader(encoder.blockChangedAck(2));
        equal(0x04, input.readVarInt(), "block changed ack packet id");
        equal(2, input.readVarInt(), "the sequence it answers");
        equal(0, input.remaining(), "and nothing else");
    }

    /**
     * A sound, written by name rather than by registry index.
     *
     * <p>A {@code Holder} is a varint of {@code id + 1} for something in the registry or a zero
     * followed by the thing itself, and this takes the second road on purpose: naming the sound costs
     * a few bytes over an index and saves generating, pinning and regenerating a whole sound table.
     * The zero at the front is what says so.
     */
    private void soundVector() throws Exception {
        JavaPacketReader input = new JavaPacketReader(
                encoder.sound("minecraft:entity.arrow.shoot", 7, 0.5, 99.5, -3.25, 1F, 1F, 42L));
        equal(0x75, input.readVarInt(), "sound packet id");
        equal(0, input.readVarInt(), "a zero holder means the sound is named here rather than indexed");
        equal("minecraft:entity.arrow.shoot", input.readString(256), "and this is its name");
        check(!input.readBoolean(), "with no fixed range, which is what lets it fade with distance");
        equal(7, input.readVarInt(), "played as a player sound");
        // Eighths of a block: ClientboundSoundPacket.LOCATION_ACCURACY.
        equal(4, input.readInt(), "x is fixed-point in eighths");
        equal(796, input.readInt(), "and so is y");
        equal(-26, input.readInt(), "and z, which rounds down rather than towards zero");
        equal(1F, input.readFloat(), "at its own volume");
        equal(1F, input.readFloat(), "and its own pitch");
        equal(42L, input.readLong(), "and a seed, which is what picks between a sound's variants");
        equal(0, input.remaining(), "and nothing else");

        expectIllegal(() -> encoder.sound("minecraft:x", 11, 0, 0, 0, 1F, 1F, 0L),
                "a sound category outside the eleven is refused");
        expectIllegal(() -> encoder.sound("minecraft:x", 0, 0, 0, 0, Float.NaN, 1F, 0L),
                "and so is a volume that is not a number");
    }

    /**
     * Take Item Entity, which is the whole of a pickup: the animation and the sound both.
     *
     * <p>Worth stating in a test because it is not obvious from the packet: a Java client plays the
     * pickup sound out of its own handler for this, so a server that sends it needs no sound packet
     * and one that does not send it is silent whatever else it sends.
     */
    /**
     * Set Experience, which a Java player had none of at all.
     *
     * <p>The field order is the thing worth pinning: the class declares progress, total, level and
     * <em>writes</em> progress, level, total. Read out of
     * {@code ClientboundSetExperiencePacket.write} in the pinned 26.2 client jar, where the two
     * varints go out in the opposite order to the one the constructor takes them in - which is
     * exactly the kind of thing a reading of a wiki gets wrong and a client shows as a level of
     * 1,395.
     */
    private void experienceVector() throws Exception {
        JavaPacketReader bar = new JavaPacketReader(encoder.setExperience(0.5F, 27, 900));
        equal(0x67, bar.readVarInt(), "set_experience is packet 103");
        equal(0.5F, bar.readFloat(), "how far across the bar, first");
        equal(27, bar.readVarInt(), "then the level, which is the number drawn over it");
        equal(900, bar.readVarInt(), "and then the total, which nothing vanilla draws");
        bar.requireFullyRead();

        JavaPacketReader none = new JavaPacketReader(encoder.setExperience(0F, 0, 0));
        none.readVarInt();
        equal(0F, none.readFloat(), "a player with nothing has an empty bar");
        equal(0, none.readVarInt(), "and no level");
        equal(0, none.readVarInt(), "and no total");
        none.requireFullyRead();

        // Bedrock sends the fraction as a float and a backend is free to send a silly one.
        JavaPacketReader over = new JavaPacketReader(encoder.setExperience(4F, 1, 1));
        over.readVarInt();
        equal(1F, over.readFloat(), "a fraction past the end of the bar is held at the end of it");

        expectIllegal(() -> encoder.setExperience(Float.NaN, 1, 1),
                "a progress that is not a number is refused");
        expectIllegal(() -> encoder.setExperience(0F, -1, 0), "and so is a negative level");
        expectIllegal(() -> encoder.setExperience(0F, 0, -1), "and a negative total");
    }

    /**
     * The enchantments component, which is how an enchantment is drawn, hovered and glinted.
     *
     * <p>Written as a count and then that many pairs of an enchantment and a level - one map, with
     * no "show in tooltip" flag beside it: that moved into {@code tooltip_display} and is not part
     * of this component any more, which is the kind of thing a remembered wire format gets wrong.
     */
    private void itemEnchantmentVector() throws Exception {
        ItemStack sword = new ItemStack(
                600, 1, null, List.of(), null,
                List.of(new ItemEnchantment(9, 5), new ItemEnchantment(37, 1)));
        JavaPacketReader slot = new JavaPacketReader(encoder.containerSetSlot(0, 1, 36, sword));
        equal(0x14, slot.readVarInt(), "container_set_slot");
        equal(0, slot.readVarInt(), "the player's own window");
        equal(1, slot.readVarInt(), "its state");
        equal(36, (int) slot.readShort(), "the slot");
        equal(1, slot.readVarInt(), "one of them");
        equal(600, slot.readVarInt(), "of that item");
        equal(1, slot.readVarInt(), "one component added");
        equal(0, slot.readVarInt(), "and none removed");
        equal(13, slot.readVarInt(), "which is minecraft:enchantments");
        equal(2, slot.readVarInt(), "carrying two");
        equal(9, slot.readVarInt(), "the first enchantment");
        equal(5, slot.readVarInt(), "at its level");
        equal(37, slot.readVarInt(), "and the second");
        equal(1, slot.readVarInt(), "at its own");
        slot.requireFullyRead();

        // An unenchanted stack is unchanged: the component is added only when there is one.
        JavaPacketReader plain = new JavaPacketReader(
                encoder.containerSetSlot(0, 1, 36, new ItemStack(600, 1)));
        plain.readVarInt();
        plain.readVarInt();
        plain.readVarInt();
        plain.readShort();
        equal(1, plain.readVarInt(), "one of them");
        equal(600, plain.readVarInt(), "of that item");
        equal(0, plain.readVarInt(), "nothing added");
        equal(0, plain.readVarInt(), "and nothing removed");
        plain.requireFullyRead();

        // How worn a tool is, which rides in the same patch.
        ItemStack worn = new ItemStack(600, 1, null, List.of(), null, List.of(), 137);
        JavaPacketReader wear = new JavaPacketReader(encoder.containerSetSlot(0, 1, 36, worn));
        wear.readVarInt();
        wear.readVarInt();
        wear.readVarInt();
        wear.readShort();
        equal(1, wear.readVarInt(), "one of them");
        equal(600, wear.readVarInt(), "of that item");
        equal(1, wear.readVarInt(), "one component added");
        equal(0, wear.readVarInt(), "and none removed");
        equal(3, wear.readVarInt(), "which is minecraft:damage");
        equal(137, wear.readVarInt(), "carrying how far worn it is");
        wear.requireFullyRead();

        expectIllegal(() -> new ItemEnchantment(-1, 1), "an impossible enchantment is refused");
        expectIllegal(() -> new ItemEnchantment(0, 0), "and so is a level of none");
        expectIllegal(() -> new ItemEnchantment(0, 256),
                "and one past the game's own bound of 255");
    }

    private void takeItemEntityVector() throws Exception {
        JavaPacketReader taken = new JavaPacketReader(encoder.takeItemEntity(64, 1, 12));
        equal(0x7c, taken.readVarInt(), "take_item_entity is packet 124");
        equal(64, taken.readVarInt(), "the stack that was taken");
        equal(1, taken.readVarInt(), "who took it");
        equal(12, taken.readVarInt(), "and how many, which is what the client shrinks the stack by");
        taken.requireFullyRead();

        expectIllegal(() -> encoder.takeItemEntity(64, 1, -1), "a negative count is refused");
        expectIllegal(() -> encoder.takeItemEntity(-1, 1, 1), "and so is an impossible stack");
        expectIllegal(() -> encoder.takeItemEntity(64, -1, 1), "and an impossible taker");
    }

    private static void expectIllegal(ThrowingRunnable action, String description) throws Exception {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError(description);
    }

    /**
     * A column roofed over is dark, unless the column beside it is open to the sky.
     *
     * <p>This is the difference between a building whose wall is black and one whose wall is lit by
     * the street outside it. The two are in different columns, and a column lit on its own has
     * nothing beyond its walls to be lit by - which is a whole wall in shadow with its edges square
     * on a chunk boundary.
     *
     * <p>The test column is roofed at the top and empty underneath, so no sunlight reaches inside it
     * by itself. Nothing else changes between the two halves of the test but what is known to be
     * beside it.
     */
    private void neighbourLight() throws Exception {
        int stone = 5;
        int[] roofed = new int[Java776Chunk.SECTION_BLOCKS];
        // The topmost layer of the section is solid, and everything below it is air.
        for (int offset = 15 * 256; offset < Java776Chunk.SECTION_BLOCKS; offset++) {
            roofed[offset] = stone;
        }
        Java776Chunk.Column column = new Java776Chunk.Column(
                0, 0, 0, List.of(new Java776Chunk.Dense(roofed, 4)));
        Java776ChunkEncoder encoder776 =
                new Java776ChunkEncoder(1 << 20, 0, 66, Java776Light.load());

        byte[] alone = skySection(encoder776.levelChunkWithLight(column));
        equal(0, skyLevel(alone, 0),
                "a roofed column lit on its own is dark inside, because nothing beyond its walls"
                        + " is known to be there");

        // The same column, with the one to its west arrived and open to the sky all the way down.
        Java776Neighbourhood openToTheWest = new Java776Neighbourhood() {
            @Override
            public int at(int x, int y, int z) {
                // Air everywhere outside the column's west wall, and nothing known anywhere else.
                return x < 0 ? 0 : Java776Neighbourhood.NOTHING;
            }

            @Override
            public boolean knows(int x, int z) {
                return x < 0;
            }
        };
        byte[] beside = skySection(encoder776.levelChunkWithLight(column, openToTheWest));
        check(skyLevel(beside, 0) > 0,
                "with the street beside it, sunlight comes in through the wall and the inside is lit");
        check(skyLevel(beside, 1) > 0,
                "and the light spreads on inwards rather than stopping at the wall it came through");
        for (int position = 0; position < 4096; position++) {
            check(skyLevel(beside, position) >= skyLevel(alone, position),
                    "and no position anywhere in the column is darker than it was");
        }
    }

    private void lightSpreadsAcrossTheSeam() throws Exception {
        int stone = 5;
        int[] roofed = new int[Java776Chunk.SECTION_BLOCKS];
        for (int offset = 15 * 256; offset < Java776Chunk.SECTION_BLOCKS; offset++) {
            roofed[offset] = stone;
        }
        Java776Chunk.Column column = new Java776Chunk.Column(
                0, 0, 0, List.of(new Java776Chunk.Dense(roofed, 4)));
        Java776ChunkEncoder encoder776 =
                new Java776ChunkEncoder(1 << 20, 0, 66, Java776Light.load());
        Java776Neighbourhood holeInTheWestRoof = new Java776Neighbourhood() {
            @Override
            public int at(int x, int y, int z) {
                if (x >= 0) {
                    return Java776Neighbourhood.NOTHING;
                }
                return y == 15 && x != -10 ? stone : 0;
            }

            @Override
            public boolean knows(int x, int z) {
                return x < 0;
            }
        };
        byte[] lit = skySection(encoder776.levelChunkWithLight(column, holeInTheWestRoof));
        int position = (14 << 8) | (8 << 4);
        equal(5, skyLevel(lit, position),
                "light that came in through a hole ten blocks beyond the seam reaches the wall");
        equal(4, skyLevel(lit, position | 1),
                "and goes on fading one level a block inside the column");
    }

    private void lightComesInFromTheCorner() throws Exception {
        int stone = 5;
        int[] roofed = new int[Java776Chunk.SECTION_BLOCKS];
        for (int offset = 15 * 256; offset < Java776Chunk.SECTION_BLOCKS; offset++) {
            roofed[offset] = stone;
        }
        Java776Chunk.Column column = new Java776Chunk.Column(
                0, 0, 0, List.of(new Java776Chunk.Dense(roofed, 4)));
        Java776ChunkEncoder encoder776 =
                new Java776ChunkEncoder(1 << 20, 0, 66, Java776Light.load());
        Java776Neighbourhood openOnlyToTheNorthWest = new Java776Neighbourhood() {
            @Override
            public int at(int x, int y, int z) {
                if (x >= 0 && x < 16 && z >= 0 && z < 16) {
                    return Java776Neighbourhood.NOTHING;
                }
                return y == 15 && !(x < 0 && z < 0) ? stone : 0;
            }

            @Override
            public boolean knows(int x, int z) {
                return true;
            }
        };
        byte[] lit = skySection(encoder776.levelChunkWithLight(column, openOnlyToTheNorthWest));
        equal(13, skyLevel(lit, 14 << 8),
                "sky beside the corner of the column lights the corner under the roof");
    }

    private void fullFacesStopLight() throws Exception {
        int bottomSlab = 2239;
        Java776Light light = Java776Light.load();
        equal(0, light.dampening(bottomSlab), "a slab takes nothing out of light by itself");
        int[] floored = new int[Java776Chunk.SECTION_BLOCKS];
        for (int offset = 15 * 256; offset < Java776Chunk.SECTION_BLOCKS; offset++) {
            floored[offset] = bottomSlab;
        }
        Java776Chunk.Column column = new Java776Chunk.Column(
                0, 0, 0, List.of(new Java776Chunk.Dense(floored, 4)));
        byte[] lit = skySection(new Java776ChunkEncoder(1 << 20, 0, 66, light).levelChunkWithLight(column));
        equal(15, skyLevel(lit, 15 << 8), "the open half of the slab holds daylight");
        equal(0, skyLevel(lit, 14 << 8), "and its full underside lets none of it through");
    }

    /** One position's sky level, which is a nibble: a byte of this array holds two of them. */
    private static int skyLevel(byte[] section, int position) {
        int packed = section[position >> 1] & 0xff;
        return (position & 1) == 0 ? packed & 0x0f : packed >> 4;
    }

    /**
     * The sky-light nibbles of the column's one real section.
     *
     * <p>The masks cover one section below the column and one above, so the real section is the
     * second of the three arrays.
     */
    private static byte[] skySection(byte[] chunkPacket) throws Exception {
        JavaPacketReader input = new JavaPacketReader(chunkPacket);
        input.readVarInt();
        input.readInt();
        input.readInt();
        int heightmaps = input.readVarInt();
        for (int index = 0; index < heightmaps; index++) {
            input.readVarInt();
            int longs = input.readVarInt();
            for (int word = 0; word < longs; word++) {
                input.readLong();
            }
        }
        input.readByteArray(1 << 20);
        int blockEntities = input.readVarInt();
        for (int index = 0; index < blockEntities; index++) {
            throw new AssertionError("the light vector's column has no block entities");
        }
        for (int set = 0; set < 4; set++) {
            int longs = input.readVarInt();
            for (int word = 0; word < longs; word++) {
                input.readLong();
            }
        }
        int skyArrays = input.readVarInt();
        byte[] section = null;
        for (int index = 0; index < skyArrays; index++) {
            byte[] array = input.readByteArray(4096);
            if (index == 1) {
                section = array;
            }
        }
        if (section == null) {
            throw new AssertionError("the column has no real light section");
        }
        return section;
    }

    /**
     * A dialog, written inline, and the answer that comes back from one.
     *
     * <p>Inline is the whole point: a dialog is normally a datapack registry entry and a proxy has no
     * datapack, so the zero at the front - where the registry index would be - is what makes the
     * screen possible at all. Every field name here is out of the 26.2 server's own codecs.
     */
    private void dialogVector() throws Exception {
        byte[] dialog = Java776Dialog.multiAction(
                Java776Text.literal("Server Selector"),
                Java776Text.literal("Choose where you want to play!"),
                List.of(new Java776Dialog.Button(
                        Java776Text.literal("TNT Run"), "endlinkjava:form/7/0")),
                new Java776Dialog.Button(Java776Text.literal("Close"), "endlinkjava:form/7/cancel"));

        JavaPacketReader input = new JavaPacketReader(encoder.showDialog(dialog));
        equal(0x8c, input.readVarInt(), "show dialog packet id");
        equal(0, input.readVarInt(),
                "a zero holder means the dialog is written here rather than named out of a registry"
                        + " this side has no way to put anything in");
        byte[] body = input.readRemaining();
        equal(10, body[0] & 0xff, "and what follows is an unnamed root compound");

        String nbt = new String(body, StandardCharsets.ISO_8859_1);
        check(nbt.contains("minecraft:multi_action"), "a list of choices is a multi-action dialog");
        check(nbt.contains("Server Selector"), "carrying the title");
        check(nbt.contains("minecraft:plain_message") && nbt.contains("Choose where you want to play!"),
                "and the line under it as a plain message body");
        check(nbt.contains("after_action") && nbt.contains("close"),
                "closing itself once the player has chosen, the way a Bedrock form does");
        check(nbt.contains("minecraft:dynamic/custom") && nbt.contains("endlinkjava:form/7/0"),
                "and every button names the answer it stands for, so nothing has to be remembered");
        check(nbt.contains("exit_action") && nbt.contains("endlinkjava:form/7/cancel"),
                "including the way out, which is what an Escape produces as well");

        JavaPacketReader cleared = new JavaPacketReader(encoder.clearDialog());
        equal(0x8b, cleared.readVarInt(), "clear dialog packet id");
        equal(0, cleared.remaining(), "which carries nothing at all");

        // The answer. Its payload is where a dialog's input controls put their values; it is length
        // prefixed, which is the one thing that makes it safe to read past without understanding.
        JavaPacketWriter answer = new JavaPacketWriter(64);
        answer.writeVarInt(0x44).writeString("endlinkjava:form/7/0", 256).writeVarInt(1).writeByte(0);
        equal("endlinkjava:form/7/0",
                require(CustomClickAction.class,
                        decoder.decode(JavaConnectionPhase.PLAY, answer.toByteArray()).packet()).id(),
                "the answer is the id the button carried");

        JavaPacketWriter oversized = new JavaPacketWriter(64);
        oversized.writeVarInt(0x44).writeString("endlinkjava:x", 256).writeVarInt(1 << 20);
        expectProtocol(() -> decoder.decode(JavaConnectionPhase.PLAY, oversized.toByteArray()),
                "a payload claiming more than the packet's own codec allows is refused");
    }

    /**
     * The 26.3 renumbering, checked against 26.3's own catalog rather than against itself.
     *
     * <p>The remap and the 777 catalog are generated separately from the same official jar: one joins
     * two reports by name, the other lists one release's ids. So for every item, entity type and
     * block entity type 26.2 has, renumbering its 26.2 id must land on the id 26.3's catalog gives the
     * same name - which is what says the join was made by name and not by position.
     */
    private void wireRenumbering777() throws Exception {
        JavaWireVersion wire = JavaWireVersion.forProtocol(777).orElseThrow();
        check(!wire.isNative(), "777 is not the native release");
        equal("26.3", wire.minecraftVersion(), "777 is 26.3");
        equal(0x32, wire.clientbound(JavaConnectionPhase.PLAY, 0x31), "login moved up one");
        equal(0x2e, wire.clientbound(JavaConnectionPhase.PLAY, 0x2d), "the chunk packet moved up one");
        equal(0x0f, wire.clientbound(JavaConnectionPhase.CONFIGURATION, 0x0e), "select_known_packs moved");
        equal(0x02, wire.clientbound(JavaConnectionPhase.LOGIN, 0x02), "login ids did not move");
        equal(0x2e, wire.serverboundId(JavaConnectionPhase.PLAY, "minecraft:punch"), "punch is 0x2e");
        equal(0x35, wire.serverboundTo776(JavaConnectionPhase.PLAY, 0x36), "set_carried_item comes back as 776's");
        equal(-1, wire.serverboundTo776(JavaConnectionPhase.PLAY, 0x2e), "punch has no 776 id");
        equal(35_723, wire.blockStateCount(), "26.3's block state count");
        equal(16, Java776ChunkEncoder.bitsFor(wire.blockStateCount()), "a direct palette is 16 bits wide");
        equal(15, Java776ChunkEncoder.bitsFor(JavaWireVersion.V776.blockStateCount()), "and 15 for 26.2");

        Map<String, Map<String, Integer>> from = catalogIds("java-776-catalog.txt");
        Map<String, Map<String, Integer>> to = catalogIds("java-777-catalog.txt");
        int checked = 0;
        for (String kind : List.of("item", "entity", "blockentity", "block")) {
            for (Map.Entry<String, Integer> entry : from.get(kind).entrySet()) {
                Integer expected = to.get(kind).get(entry.getKey());
                check(expected != null, "26.3 still has " + kind + " " + entry.getKey());
                int actual = switch (kind) {
                    case "item" -> wire.item(entry.getValue());
                    case "entity" -> wire.entityType(entry.getValue());
                    case "blockentity" -> wire.blockEntityType(entry.getValue());
                    default -> wire.blockState(entry.getValue());
                };
                equal(expected, actual, kind + " " + entry.getKey() + " renumbered by name");
                if (kind.equals("item")) {
                    equal(entry.getValue(), wire.itemTo776(actual), "and back again");
                }
                checked++;
            }
        }
        check(checked > 1_700, "every item, entity and block entity was compared: " + checked);
        equal(JavaWireVersion.V776, JavaWireVersion.forProtocol(776).orElseThrow(), "776 is native");
        check(JavaWireVersion.forProtocol(775).isEmpty(), "an unknown protocol is not guessed at");
    }

    /** {@code kind -> name -> id} out of one generated catalog's own lines. */
    private static Map<String, Map<String, Integer>> catalogIds(String resource) throws Exception {
        Map<String, Map<String, Integer>> ids = new LinkedHashMap<>();
        for (String kind : List.of("item", "entity", "blockentity", "block")) {
            ids.put(kind, new LinkedHashMap<>());
        }
        try (var stream = Java776Facts.class.getResourceAsStream(resource)) {
            for (String line : new String(stream.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                String[] parts = line.split(" ");
                if (parts.length == 3 && ids.containsKey(parts[0])) {
                    ids.get(parts[0]).put(parts[1], Integer.parseInt(parts[2]));
                }
            }
        }
        return ids;
    }

    /**
     * Join Game for a 26.3 client: 26.3's packet id, and the game modes as 26.3 writes them - the
     * mode as a VarInt and the previous one as an optional VarInt, zero for none.
     */
    private void wireRenumbering778() throws Exception {
        Map<String, Map<String, Integer>> from = catalogIds("java-776-catalog.txt");
        Map<String, Map<String, Integer>> to = catalogIds("java-778-catalog.txt");
        for (int protocol : new int[] {778, 779}) {
            JavaWireVersion wire = JavaWireVersion.forProtocol(protocol).orElseThrow();
            equal(protocol, wire.protocol(), "protocol");
            equal(protocol == 778 ? "26.4" : "26.4.1", wire.minecraftVersion(), "release name");
            equal(wire.minecraftVersion(), wire.corePack().version(), "its own core pack");
            equal(37_840, wire.blockStateCount(), "26.4's block state count");
            check(Java776Facts.forWire(wire).catalog().registries().size() == 32, "32 registries");
            for (String kind : List.of("item", "entity", "blockentity", "block")) {
                for (Map.Entry<String, Integer> entry : from.get(kind).entrySet()) {
                    int actual = switch (kind) {
                        case "item" -> wire.item(entry.getValue());
                        case "entity" -> wire.entityType(entry.getValue());
                        case "blockentity" -> wire.blockEntityType(entry.getValue());
                        default -> wire.blockState(entry.getValue());
                    };
                    equal(to.get(kind).get(entry.getKey()), actual, kind + " " + entry.getKey());
                }
            }
            for (int state = 0; state < JavaWireVersion.V776.blockStateCount(); state++) {
                check(state == 0 || wire.blockState(state) > 0, "state " + state + " still exists");
            }
            equal(9_045, wire.blockState(6_963), "a jukebox with a record");
            equal(9_047, wire.blockState(6_964), "an empty jukebox");
        }
        equal(779, JavaWireVersion.newest().protocol(), "26.4.1 is the newest");
    }

    private void layouts778() throws Exception {
        JavaWireVersion wire = JavaWireVersion.forProtocol(779).orElseThrow();
        Java776ClientboundEncoder wired = new Java776ClientboundEncoder(4096);
        wired.useWire(wire);

        JavaPacketReader join = new JavaPacketReader(wired.joinGame(new JoinGame(
                11, false, List.of("minecraft:overworld"), 80, 8, 8, false, true, false,
                new SpawnInfo(0, "minecraft:overworld", 5L, 1, -1, false, true, 0, 63), true, false)));
        join.readVarInt();
        join.readInt();
        join.readBoolean();
        join.readVarInt();
        join.readString(256);
        join.readVarInt();
        join.readVarInt();
        join.readVarInt();
        join.readBoolean();
        join.readBoolean();
        join.readBoolean();
        join.readVarInt();
        equal("minecraft:overworld", join.readString(256), "world");
        equal(1, join.readVarInt(), "the game mode follows the world with no seed between");
        equal(0, join.readVarInt(), "no previous mode");
        check(join.readBoolean(), "flat, with no debug flag before it");
        check(!join.readBoolean(), "no death location");
        equal(0, join.readVarInt(), "portal cooldown");
        equal(63, join.readVarInt(), "sea level");
        join.readBoolean();
        join.readBoolean();
        join.requireFullyRead();

        JavaPacketReader moved = new JavaPacketReader(wired.entityPositionSync(7, 1, 2, 3, 10F, 20F, 30F, true));
        moved.readVarInt();
        equal(7, moved.readVarInt(), "entity");
        equal(0, moved.readVarInt(), "linear path");
        moved.readDouble();
        moved.readDouble();
        moved.readDouble();
        equal(10F, moved.readFloat(), "yaw");
        equal(20F, moved.readFloat(), "pitch");
        equal(30F, moved.readFloat(), "head yaw");
        check(moved.readBoolean(), "on ground");
        moved.requireFullyRead();

        JavaPacketReader snowball = new JavaPacketReader(wired.levelParticles(
                Java776ClientboundEncoder.Particle.of("item_snowball"), 0, 0, 0, 0, 0, 0, 0, 1));
        snowball.readVarInt();
        equal(wire.map("minecraft:particle_type", Java776ParticleTypes.byName("item").id()),
                snowball.readVarInt(), "a snowball breaks as an item particle");
        equal(catalogIds("java-778-catalog.txt").get("item").get("minecraft:snowball"),
                snowball.readVarInt(), "of a snowball");

        JavaPacketReader commands = new JavaPacketReader(wired.commands(List.of(
                Java776ClientboundEncoder.CommandNode.root(List.of(1)),
                Java776ClientboundEncoder.CommandNode.argument("name", true, List.of(),
                        Java776ClientboundEncoder.ArgumentParser.string(Java776ClientboundEncoder.STRING_WORD),
                        Java776ClientboundEncoder.ASK_SERVER))));
        commands.readVarInt();
        equal(2, commands.readVarInt(), "nodes");
        commands.readUnsignedByte();
        equal(1, commands.readVarInt(), "root children");
        equal(1, commands.readVarInt(), "root child");
        equal(0x16, commands.readUnsignedByte(), "an executable argument with suggestions");
        equal(0, commands.readVarInt(), "no children");
        equal("name", commands.readString(32_767), "argument name");
        equal(62, commands.readVarInt(), "a word, with no properties after it");
        equal(0, commands.readVarInt(), "ask_server, by number");
        equal(0, commands.readVarInt(), "root index");
        commands.requireFullyRead();

        JavaPacketReader place = new JavaPacketReader(wired.commands(List.of(
                Java776ClientboundEncoder.CommandNode.root(List.of(1)),
                Java776ClientboundEncoder.CommandNode.argument("to", false, List.of(),
                        Java776ClientboundEncoder.ArgumentParser.position(), null))));
        place.readBytes(5);
        place.readUnsignedByte();
        place.readVarInt();
        equal("to", place.readString(32_767), "argument name");
        equal(61, place.readVarInt(), "a position");
        check(place.readBoolean(), "whole numbers mean the middle of the block");
        equal(0, place.readVarInt(), "root index");
        place.requireFullyRead();

        Java776ClientboundEncoder previous = new Java776ClientboundEncoder(4096);
        previous.useWire(JavaWireVersion.forProtocol(777).orElseThrow());
        for (String name : List.of("bubble_column_up", "current_down")) {
            byte[] older = previous.levelParticles(
                    Java776ClientboundEncoder.Particle.of(name), 0, 0, 0, 0, 0, 0, 0, 1);
            byte[] newer = wired.levelParticles(
                    Java776ClientboundEncoder.Particle.of(name), 0, 0, 0, 0, 0, 0, 0, 1);
            equal(older.length + 4, newer.length, name + " carries a float in 26.4");
        }

        JavaPacketReader worn = new JavaPacketReader(wired.containerSetSlot(0, 1, 5,
                new Java776ClientboundEncoder.ItemStack(1, 1, null, List.of(), null, List.of(), 0,
                        new Java776ClientboundEncoder.ItemExtra.Equippable(2, null))));
        worn.readVarInt();
        worn.readVarInt();
        worn.readVarInt();
        worn.readShort();
        equal(1, worn.readVarInt(), "count");
        worn.readVarInt();
        equal(1, worn.readVarInt(), "one component");
        equal(0, worn.readVarInt(), "none removed");
        worn.readVarInt();
        equal(2, worn.readVarInt(), "slot");
        check(worn.readBoolean(), "the equip sound is optional in 26.4");
        equal(0, worn.readVarInt(), "a sound by name");

        Java776ClientboundEncoder.ItemStack plain = new Java776ClientboundEncoder.ItemStack(1, 1);
        Java776ClientboundEncoder.ItemStack custom = new Java776ClientboundEncoder.ItemStack(
                1, 1, null, List.of(), "survival:helmet", List.of(), 0,
                new Java776ClientboundEncoder.ItemExtra.Equippable(4, "survival:helmet"));
        Java776ClientboundEncoder.ItemStack vanilla = new Java776ClientboundEncoder.ItemStack(
                1, 1, null, List.of(), "minecraft:stick", List.of(), 0,
                new Java776ClientboundEncoder.ItemExtra.Equippable(4, null));
        Java776ClientboundEncoder.ItemStack modelled = new Java776ClientboundEncoder.ItemStack(
                1, 1, null, List.of(), "survival:helmet", List.of(), 0,
                new Java776ClientboundEncoder.ItemExtra.Equippable(4, null));
        byte[] drawn = wired.containerSetSlot(0, 1, 5, custom);
        byte[] kept = wired.containerSetSlot(0, 1, 5, vanilla);
        wired.usePackContent(false);
        check(java.util.Arrays.equals(wired.containerSetSlot(0, 1, 5, plain), wired.containerSetSlot(0, 1, 5, custom)),
                "without the packs a custom item is its plain vanilla carrier");
        check(java.util.Arrays.equals(wired.containerSetSlot(0, 1, 5, plain), wired.containerSetSlot(0, 1, 5, modelled)),
                "a helmet drawn by its own model is worn as the vanilla one again");
        check(java.util.Arrays.equals(kept, wired.containerSetSlot(0, 1, 5, vanilla)),
                "and vanilla models and hidden looks stay");
        wired.usePackContent(true);
        check(java.util.Arrays.equals(drawn, wired.containerSetSlot(0, 1, 5, custom)), "with them it is drawn again");

        equal(20, wire.registryId("minecraft:command_argument_type", "minecraft:greedy_string"), "greedy string");
        equal(42, wire.registryId("minecraft:command_argument_type", "minecraft:quoted_string"), "quoted string");
        equal(62, wire.map("minecraft:command_argument_type", 5), "a word");
        equal(24, wire.map("minecraft:command_argument_type", 3), "an integer");
    }

    private void columnLight() throws Exception {
        Java776Light light = Java776Light.load();
        int[] kinds = {0, 0, 0, 1, 2_000, 5_000, 9_000, 20_000};
        List<Integer> lit = new java.util.ArrayList<>();
        for (int state = 1; state < light.size() && lit.size() < 400; state++) {
            if (light.emission(state) > 0) {
                lit.add(state);
            }
        }
        for (int world = 0; world < 4; world++) {
            java.util.Random random = new java.util.Random(world);
            int height = 48;
            int[] blocks = new int[48 * 48 * height];
            for (int at = 0; at < blocks.length; at++) {
                int y = at / (48 * 48);
                blocks[at] = y > 34 ? 0 : random.nextInt(60) == 0 ? lit.get(random.nextInt(lit.size()))
                        : random.nextInt(4) < world ? kinds[random.nextInt(kinds.length)] : 0;
            }
            boolean gap = world == 2;
            Java776Neighbourhood around = new Java776Neighbourhood() {
                @Override
                public int at(int x, int y, int z) {
                    return !knows(x, z) || y < 0 || y >= height ? NOTHING
                            : blocks[(y * 48 + z + 16) * 48 + x + 16];
                }

                @Override
                public boolean knows(int x, int z) {
                    return x >= -16 && x < 32 && z >= -16 && z < 32 && !(gap && x >= 16);
                }
            };
            int[] own = new int[256 * height];
            for (int at = 0; at < own.length; at++) {
                own[at] = around.at(at & 15, at >> 8, at >> 4 & 15);
            }
            ColumnLight.Levels levels = new ColumnLight().solve(light, own, height, around);
            byte[] sky = flood(light, around, height, true);
            byte[] block = flood(light, around, height, false);
            check(Arrays.equals(sky, levels.sky()), "sky light of world " + world);
            check(Arrays.equals(block, levels.block()), "block light of world " + world);
        }
    }

    private static Java776Chunk.Column scratchColumn(long seed, int sections, int filled, boolean lit)
            throws Exception {
        Java776Light light = Java776Light.load();
        int lamp = 1;
        while (light.emission(lamp) < 14) {
            lamp++;
        }
        java.util.Random random = new java.util.Random(seed);
        List<Java776Chunk.Section> list = new java.util.ArrayList<>();
        for (int section = 0; section < sections; section++) {
            if (section >= filled) {
                list.add(new Java776Chunk.Uniform(0, 4));
                continue;
            }
            int[] blocks = new int[Java776Chunk.SECTION_BLOCKS];
            for (int at = 0; at < blocks.length; at++) {
                blocks[at] = random.nextInt(3) == 0 ? 1 + random.nextInt(section % 2 == 0 ? 12 : 9_000) : 0;
                if (lit && random.nextInt(200) == 0) {
                    blocks[at] = lamp;
                }
            }
            list.add(new Java776Chunk.Dense(blocks, 4));
        }
        return new Java776Chunk.Column((int) seed, 3, 0, list);
    }

    private void reusedScratch() throws Exception {
        Java776Light light = Java776Light.load();
        List<Java776Chunk.Column> columns = List.of(scratchColumn(1, 24, 20, true), scratchColumn(2, 4, 1, false),
                scratchColumn(3, 16, 0, false), scratchColumn(4, 24, 3, false), scratchColumn(5, 8, 8, true));
        for (JavaWireVersion version : List.of(JavaWireVersion.V776, JavaWireVersion.forProtocol(777).orElseThrow())) {
            Java776ChunkEncoder encoder = new Java776ChunkEncoder(1 << 21, 0, 66, light);
            encoder.useWire(version);
            List<byte[]> chunks = new java.util.ArrayList<>();
            List<byte[]> lights = new java.util.ArrayList<>();
            for (Java776Chunk.Column column : columns) {
                int height = column.sections().size() * 16;
                int[] own = new int[height * 256];
                for (int at = 0; at < own.length; at++) {
                    Java776Chunk.Section section = column.sections().get(at >> 12);
                    own[at] = section instanceof Java776Chunk.Dense dense ? dense.blockStateIdAt(at & 4_095) : 0;
                }
                ColumnLight.Levels fresh = new ColumnLight().solve(light, own, height, Java776Neighbourhood.NONE);
                ColumnLight used = new ColumnLight();
                used.solve(light, java.util.stream.IntStream.range(0, 384 * 256).map(at -> at % 7 == 0 ? 1 : 0)
                        .toArray(), 384, Java776Neighbourhood.NONE);
                ColumnLight.Levels again = used.solve(light, own, height, Java776Neighbourhood.NONE);
                check(Arrays.equals(fresh.sky(), Arrays.copyOf(again.sky(), own.length)), "sky light after another column");
                check(Arrays.equals(fresh.block(), Arrays.copyOf(again.block(), own.length)), "block light after another column");
                chunks.add(encoder.levelChunkWithLight(column));
                lights.add(encoder.lightUpdate(column, Java776Neighbourhood.NONE));
            }
            java.util.Random random = new java.util.Random(9);
            for (int turn = 0; turn < 60; turn++) {
                int at = random.nextInt(columns.size());
                check(Arrays.equals(chunks.get(at), encoder.levelChunkWithLight(columns.get(at))), "column " + at);
                check(Arrays.equals(lights.get(at), encoder.lightUpdate(columns.get(at), Java776Neighbourhood.NONE)),
                        "light of column " + at);
            }
            List<java.util.concurrent.CompletableFuture<Boolean>> workers = new java.util.ArrayList<>();
            for (int worker = 0; worker < 6; worker++) {
                int first = worker;
                workers.add(java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                    try {
                        for (int turn = 0; turn < 20; turn++) {
                            int at = (first + turn) % columns.size();
                            if (!Arrays.equals(chunks.get(at), encoder.levelChunkWithLight(columns.get(at)))) {
                                return false;
                            }
                        }
                        return true;
                    } catch (JavaProtocolException exception) {
                        throw new IllegalStateException(exception);
                    }
                }));
            }
            for (java.util.concurrent.CompletableFuture<Boolean> worker : workers) {
                check(worker.get(), "columns encoded at the same time");
            }
            Java776ChunkEncoder small = new Java776ChunkEncoder(20_000, 0, 66, light);
            small.useWire(version);
            boolean refused = false;
            try {
                small.levelChunkWithLight(columns.get(0));
            } catch (JavaProtocolException expected) {
                refused = true;
            }
            check(refused, "a column over the budget is refused");
            check(Arrays.equals(chunks.get(0), encoder.levelChunkWithLight(columns.get(0))), "a column after a refused one");
        }
    }

    private void chunkGarbage() throws Exception {
        Java776Chunk.Column column = scratchColumn(1, 24, 6, true);
        Java776ChunkEncoder encoder = new Java776ChunkEncoder(1 << 21, 0, 66, Java776Light.load());
        com.sun.management.ThreadMXBean threads =
                (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long bytes = 0;
        for (int turn = 0; turn < 20; turn++) {
            encoder.lightUpdate(column, Java776Neighbourhood.NONE);
        }
        long before = threads.getCurrentThreadAllocatedBytes();
        for (int turn = 0; turn < 50; turn++) {
            bytes += encoder.lightUpdate(column, Java776Neighbourhood.NONE).length;
        }
        long made = threads.getCurrentThreadAllocatedBytes() - before;
        check(made < bytes * 3 / 2, "light updates of " + bytes + " bytes made " + made + " bytes of garbage");
    }

    private static byte[] flood(Java776Light light, Java776Neighbourhood around, int height, boolean sky) {
        int width = 44;
        int[] states = new int[width * width * height];
        byte[] levels = new byte[states.length];
        for (int at = 0; at < states.length; at++) {
            states[at] = around.at(at % width - 14, at / (width * width), at / width % width - 14);
            if (!sky && states[at] >= 0) {
                levels[at] = (byte) light.emission(states[at]);
            }
        }
        for (int strip = 0; sky && strip < width * width; strip++) {
            for (int y = height - 1, above = 0; y >= 0; y--) {
                int state = states[y * width * width + strip];
                if (state < 0 || light.dampening(state) > 0 || y < height - 1 && light.blocks(above, state, 0)) {
                    break;
                }
                levels[y * width * width + strip] = 15;
                above = state;
            }
        }
        int[][] steps = {{-1, 0, 0, 4}, {1, 0, 0, 5}, {0, 0, -1, 2}, {0, 0, 1, 3}, {0, -1, 0, 0}, {0, 1, 0, 1}};
        for (boolean changed = true; changed;) {
            changed = false;
            for (int at = 0; at < states.length; at++) {
                for (int[] step : steps) {
                    int x = at % width + step[0];
                    int y = at / (width * width) + step[1];
                    int z = at / width % width + step[2];
                    if (x < 0 || y < 0 || z < 0 || x >= width || y >= height || z >= width) {
                        continue;
                    }
                    int next = (y * width + z) * width + x;
                    int lost = states[next] < 0 ? 15 : Math.max(1, light.dampening(states[next]));
                    if (levels[at] - lost > levels[next] && !light.blocks(states[at], states[next], step[3])) {
                        levels[next] = (byte) (levels[at] - lost);
                        changed = true;
                    }
                }
            }
        }
        byte[] out = new byte[height * 256];
        for (int at = 0; at < out.length; at++) {
            out[at] = levels[((at >> 8) * width + (at >> 4 & 15) + 14) * width + (at & 15) + 14];
        }
        return out;
    }

    private void dialogInputs() throws Exception {
        Java776Text label = Java776Text.literal("x");
        byte[] nbt = Java776Dialog.multiAction(label, null, List.of(
                new Java776Dialog.Input.Text("e0", label, "a", 16),
                new Java776Dialog.Input.Toggle("e1", label, true),
                new Java776Dialog.Input.Choice("e2", label, List.of(label, label), 1),
                new Java776Dialog.Input.Range("e3", label, 0F, 10F, 2F, 4F)),
                List.of(new Java776Dialog.Button(label, "a:b")), null);
        String text = new String(nbt, StandardCharsets.ISO_8859_1);
        for (String part : List.of("minecraft:text", "minecraft:boolean", "minecraft:single_option",
                "minecraft:number_range", "max_length", "options", "step")) {
            check(text.contains(part), "the dialog carries " + part);
        }
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        java.io.DataOutputStream out = new java.io.DataOutputStream(bytes);
        out.writeByte(10);
        out.writeByte(8);
        out.writeUTF("e0");
        out.writeUTF("typed");
        out.writeByte(1);
        out.writeUTF("e1");
        out.writeByte(1);
        out.writeByte(5);
        out.writeUTF("e3");
        out.writeFloat(6F);
        out.writeByte(0);
        equal(Map.of("e0", "typed", "e1", (byte) 1, "e3", 6F), Java776Dialog.readAnswers(bytes.toByteArray()),
                "the values under their keys");
        equal(Map.of(), Java776Dialog.readAnswers(new byte[] {0}), "a button that carries nothing");
        expectProtocol(() -> Java776Dialog.readAnswers(new byte[] {10, 8, 0}), "a truncated answer");
        expectProtocol(() -> Java776Dialog.readAnswers(new byte[] {10, 9, 0, 0}), "a nested list");
    }

    private void serverbound778() throws Exception {
        Java776ServerboundDecoder wired = new Java776ServerboundDecoder();
        JavaWireVersion wire = JavaWireVersion.forProtocol(778).orElseThrow();
        wired.useWire(wire);
        int playerAction = wire.serverboundId(JavaConnectionPhase.PLAY, "minecraft:player_action");
        for (int[] row : new int[][] {{0, 0}, {2, 1}, {3, 2}, {6, 5}, {7, 8}, {8, 6}, {9, 7}}) {
            JavaPacketWriter action = new JavaPacketWriter(64);
            action.writeVarInt(playerAction).writeVarInt(row[0]).writeLong(0).writeByte(1).writeVarInt(3);
            Serverbound decoded = wired.decode(JavaConnectionPhase.PLAY, action.toByteArray()).packet();
            check(decoded instanceof PlayerAction read && read.action().ordinal() == row[1],
                    "26.4 action " + row[0]);
        }
        JavaPacketWriter unknown = new JavaPacketWriter(64);
        unknown.writeVarInt(playerAction).writeVarInt(10).writeLong(0).writeByte(1).writeVarInt(3);
        expectProtocol(() -> wired.decode(JavaConnectionPhase.PLAY, unknown.toByteArray()), "action 10");
    }

    private void joinGame777() throws Exception {
        Java776ClientboundEncoder wired = new Java776ClientboundEncoder(4096);
        wired.useWire(JavaWireVersion.forProtocol(777).orElseThrow());
        for (int previous : new int[] {-1, 2}) {
            SpawnInfo spawn = new SpawnInfo(
                    0, "minecraft:overworld", 5L, 1, previous, false, false, 0, 63);
            JoinGame join = new JoinGame(
                    11, false, List.of("minecraft:overworld"), 80, 8, 8, false, true, false, spawn, true, false);
            JavaPacketReader input = new JavaPacketReader(wired.joinGame(join));
            equal(0x32, input.readVarInt(), "26.3's login id");
            input.readInt();
            input.readBoolean();
            input.readVarInt();
            input.readString(256);
            input.readVarInt();
            input.readVarInt();
            input.readVarInt();
            input.readBoolean();
            input.readBoolean();
            input.readBoolean();
            input.readVarInt();
            input.readString(256);
            input.readLong();
            equal(1, input.readVarInt(), "game mode as a VarInt");
            equal(previous < 0 ? 0 : previous + 1, input.readVarInt(), "previous mode, optional");
            input.readBoolean();
            input.readBoolean();
            input.readBoolean();
            input.readVarInt();
            input.readVarInt();
            input.readBoolean();
            input.readBoolean();
            input.requireFullyRead();
        }
    }

    /** Entity Position Sync for a 26.3 client: a linear path to the position, and no delta at all. */
    private void entityPositionSync777() throws Exception {
        Java776ClientboundEncoder wired = new Java776ClientboundEncoder(4096);
        wired.useWire(JavaWireVersion.forProtocol(777).orElseThrow());
        JavaPacketReader input = new JavaPacketReader(
                wired.entityPositionSync(9, 1.5, 64, -2.25, 90F, -10F, true));
        equal(0x23, input.readVarInt(), "entity_position_sync kept its id");
        equal(9, input.readVarInt(), "entity");
        equal(0, input.readVarInt(), "a linear path");
        equal(1.5, input.readDouble(), "x");
        equal(64.0, input.readDouble(), "y");
        equal(-2.25, input.readDouble(), "z");
        equal(90F, input.readFloat(), "yaw");
        equal(-10F, input.readFloat(), "pitch");
        check(input.readBoolean(), "on ground");
        input.requireFullyRead();
    }

    /**
     * Light Update for a 26.3 client: every mask a length-prefixed byte array rather than a count of
     * longs, and then the two lists of nibble arrays - read to the last byte, which is what a mask
     * written the old way fails.
     */
    private void lightUpdate777() throws Exception {
        int[] states = new int[Java776Chunk.SECTION_BLOCKS];
        Java776Chunk.Column column = new Java776Chunk.Column(
                0, 0, 0, List.of(new Java776Chunk.Dense(states, 4), new Java776Chunk.Dense(states, 4)));
        Java776ChunkEncoder chunks = new Java776ChunkEncoder(1 << 20, 0, 66, Java776Light.load());
        chunks.useWire(JavaWireVersion.forProtocol(777).orElseThrow());
        JavaPacketReader input = new JavaPacketReader(chunks.lightUpdate(column, Java776Neighbourhood.NONE));
        equal(0x31, input.readVarInt(), "light_update moved up one");
        input.readVarInt();
        input.readVarInt();
        byte[] sky = input.readByteArray(1024);
        byte[] block = input.readByteArray(1024);
        equal(0, input.readByteArray(1024).length, "no empty sky sections");
        equal(0, input.readByteArray(1024).length, "no empty block sections");
        check(sky.length > 0 && block.length > 0, "the masks are bytes, not longs");
        int skySections = java.util.BitSet.valueOf(sky).cardinality();
        int blockSections = java.util.BitSet.valueOf(block).cardinality();
        equal(skySections, input.readVarInt(), "one sky array per sky section");
        for (int index = 0; index < skySections; index++) {
            equal(2048, input.readByteArray(2048).length, "a sky nibble array");
        }
        equal(blockSections, input.readVarInt(), "one block array per block section");
        for (int index = 0; index < blockSections; index++) {
            equal(2048, input.readByteArray(2048).length, "a block nibble array");
        }
        input.requireFullyRead();
    }

    /** The three serverbound packets 26.3 changed the shape or the meaning of. */
    private void particles777() throws Exception {
        Java776ClientboundEncoder wired = new Java776ClientboundEncoder(4096);
        wired.useWire(JavaWireVersion.forProtocol(777).orElseThrow());
        Java776ClientboundEncoder.Particle flame = Java776ClientboundEncoder.Particle.of("flame");

        JavaPacketReader old = new JavaPacketReader(
                encoder.levelParticles(flame, 1.5, 2.5, 3.5, 0.25F, 0.5F, 0.75F, 2F, 300));
        equal(0x2f, old.readVarInt(), "26.2 packet id");
        check(!old.readBoolean() && !old.readBoolean(), "26.2 starts with its two flags");
        check(old.readDouble() == 1.5 && old.readDouble() == 2.5 && old.readDouble() == 3.5, "26.2 position");
        check(old.readFloat() == 0.25F && old.readFloat() == 0.5F && old.readFloat() == 0.75F, "26.2 spread");
        check(old.readFloat() == 2F, "26.2 has one speed");
        equal(300, old.readInt(), "26.2 count is an int");
        int type = old.readVarInt();
        old.requireFullyRead();

        JavaPacketReader renumbered = new JavaPacketReader(
                wired.levelParticles(flame, 1.5, 2.5, 3.5, 0.25F, 0.5F, 0.75F, 2F, 300));
        renumbered.readVarInt();
        equal(JavaWireVersion.forProtocol(777).orElseThrow().map("minecraft:particle_type", type),
                renumbered.readVarInt(), "26.3 names the particle first");
        check(!renumbered.readBoolean() && !renumbered.readBoolean(), "then the two flags");
        check(renumbered.readDouble() == 1.5 && renumbered.readDouble() == 2.5 && renumbered.readDouble() == 3.5,
                "26.3 position");
        check(renumbered.readFloat() == 0.25F && renumbered.readFloat() == 0.5F
                && renumbered.readFloat() == 0.75F, "26.3 spread");
        check(renumbered.readFloat() == 2F && renumbered.readFloat() == 2F && renumbered.readFloat() == 2F,
                "26.3 has a speed for each axis");
        equal(300, renumbered.readVarInt(), "26.3 count is a VarInt");
        equal(0, renumbered.readVarInt(), "26.3 randomization");
        renumbered.requireFullyRead();
    }

    private void animations777() throws Exception {
        Java776ClientboundEncoder wired = new Java776ClientboundEncoder(4096);
        wired.useWire(JavaWireVersion.forProtocol(777).orElseThrow());
        bytes(hex("7b" + "07" + "00" + "01" + "06"),
                wired.animate(7, Java776ClientboundEncoder.ANIMATE_SWING_MAIN_HAND), "26.3 main hand swing");
        bytes(hex("7b" + "07" + "01" + "01" + "06"),
                wired.animate(7, Java776ClientboundEncoder.ANIMATE_SWING_OFF_HAND), "26.3 off hand swing");
        for (int[] pair : new int[][] {{Java776ClientboundEncoder.ANIMATE_WAKE_UP, 0},
                {Java776ClientboundEncoder.ANIMATE_CRITICAL_HIT, 1},
                {Java776ClientboundEncoder.ANIMATE_MAGIC_CRITICAL_HIT, 2}}) {
            JavaPacketReader input = new JavaPacketReader(wired.animate(7, pair[0]));
            input.readVarInt();
            equal(7, input.readVarInt(), "animated entity");
            equal(pair[1], input.readUnsignedByte(), "26.3 animation number");
            input.requireFullyRead();
        }
    }

    private void signUpdate777() throws Exception {
        Java776ServerboundDecoder wired = new Java776ServerboundDecoder();
        JavaWireVersion version = JavaWireVersion.forProtocol(777).orElseThrow();
        wired.useWire(version);
        for (int side : new int[] {0, 1}) {
            JavaPacketWriter output = new JavaPacketWriter(4096);
            int id = 0;
            while (version.serverboundTo776(JavaConnectionPhase.PLAY, id) != 0x3d) {
                id++;
            }
            output.writeVarInt(id).writeLong(0L).writeString("a", 384).writeString("b", 384)
                    .writeString("c", 384).writeString("d", 384).writeVarInt(side);
            Java776Packets.SignUpdate sign = (Java776Packets.SignUpdate) wired
                    .decode(JavaConnectionPhase.PLAY, output.toByteArray()).packet();
            equal(List.of("a", "b", "c", "d"), sign.lines(), "26.3 sign lines");
            equal(side == 1, sign.front(), "26.3 sign side");
        }
    }

    private void serverbound777() throws Exception {
        Java776ServerboundDecoder wired = new Java776ServerboundDecoder();
        wired.useWire(JavaWireVersion.forProtocol(777).orElseThrow());

        DecodedServerbound punch = wired.decode(JavaConnectionPhase.PLAY, new byte[] {0x2e});
        check(punch.packet() instanceof Swing swing && swing.hand() == 0, "punch is a main-hand swing");

        JavaPacketWriter teleport = new JavaPacketWriter(64);
        teleport.writeVarInt(0x00).writeVarInt(5).writeDouble(1).writeDouble(2).writeDouble(3)
                .writeFloat(4).writeFloat(5);
        check(wired.decode(JavaConnectionPhase.PLAY, teleport.toByteArray()).packet()
                instanceof TeleportConfirm confirm && confirm.teleportId() == 5,
                "a teleport accepted with where the client put itself");

        int playerAction = JavaWireVersion.forProtocol(777).orElseThrow()
                .serverboundId(JavaConnectionPhase.PLAY, "minecraft:player_action");
        for (int[] row : new int[][] {{0, 0}, {2, 1}, {3, 2}, {8, 7}}) {
            JavaPacketWriter action = new JavaPacketWriter(64);
            action.writeVarInt(playerAction).writeVarInt(row[0]).writeLong(0).writeByte(1).writeVarInt(3);
            Serverbound decoded = wired.decode(JavaConnectionPhase.PLAY, action.toByteArray()).packet();
            check(decoded instanceof PlayerAction read && read.action().ordinal() == row[1],
                    "26.3 action " + row[0] + " is 26.2's " + row[1]);
        }
        JavaPacketWriter turned = new JavaPacketWriter(64);
        turned.writeVarInt(playerAction).writeVarInt(1).writeLong(0).writeByte(1).writeVarInt(3);
        check(wired.decode(JavaConnectionPhase.PLAY, turned.toByteArray()).packet() instanceof UnhandledPacket,
                "turning to another face of a block being broken is passed over");
    }

    /** A status ping is answered in the client's own release, so each shows as compatible. */
    private void status777() throws Exception {
        Java776ClientboundEncoder wired = new Java776ClientboundEncoder(4096);
        wired.useWire(JavaWireVersion.forProtocol(777).orElseThrow());
        JavaPacketReader reader = new JavaPacketReader(wired.statusResponse(
                new Java776ClientboundEncoder.StatusSnapshot("x", 1, 0)));
        equal(0, reader.readVarInt(), "status ids did not move");
        String json = reader.readString(32_767);
        check(json.contains("\"name\":\"26.3\"") && json.contains("\"protocol\":777"), "26.3 is named");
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

    private void tabListVectors() throws Exception {
        UUID plain = new UUID(0x0011223344556677L, 0x8899aabbccddeeffL);
        UUID drawn = new UUID(1L, 2L);
        byte[] packet = encoder.playerInfoAdd(List.of(
                new TabListEntry(plain, "Steve"),
                new TabListEntry(drawn, "Cool_Guy", Java776Text.literal("Cool Guy"))));

        JavaPacketReader input = new JavaPacketReader(packet);
        equal(0x46, input.readVarInt(), "player_info_update is packet 70");
        // ADD_PLAYER | UPDATE_LISTED | UPDATE_DISPLAY_NAME, one bit per action in declaration order.
        equal(0x29, input.readUnsignedByte(), "action set");
        equal(2, input.readVarInt(), "entry count");

        equal(plain, input.readUuid(), "first uuid");
        equal("Steve", input.readString(16), "first profile name");
        equal(0, input.readVarInt(), "no profile properties, so no skin");
        check(input.readBoolean(), "listed");
        check(!input.readBoolean(), "a name that needs no display name carries none");

        equal(drawn, input.readUuid(), "second uuid");
        equal("Cool_Guy", input.readString(16), "second profile name");
        equal(0, input.readVarInt(), "no profile properties");
        check(input.readBoolean(), "listed");
        check(input.readBoolean(), "a display name is present");
        bytes(Java776Text.literal("Cool Guy").toNbt(), input.readRemaining(), "display name component");

        JavaPacketReader removal = new JavaPacketReader(encoder.playerInfoRemove(List.of(plain, drawn)));
        equal(0x45, removal.readVarInt(), "player_info_remove is packet 69");
        equal(2, removal.readVarInt(), "removed count");
        equal(plain, removal.readUuid(), "first removed uuid");
        equal(drawn, removal.readUuid(), "second removed uuid");
        removal.requireFullyRead();

        expectIllegalArgument(() -> encoder.playerInfoAdd(List.of()), "an empty addition");
        expectIllegalArgument(() -> encoder.playerInfoRemove(List.of()), "an empty removal");
        expectIllegalArgument(
                () -> encoder.playerInfoAdd(List.of(
                        new TabListEntry(plain, "Steve"), new TabListEntry(plain, "Steve"))),
                "the same player listed twice");
        expectIllegalArgument(() -> new TabListEntry(plain, ""), "an empty profile name");
        expectIllegalArgument(() -> new TabListEntry(plain, "seventeen_chars_x"),
                "a profile name longer than sixteen characters");
        expectIllegalArgument(() -> new TabListEntry(plain, "new\nline"),
                "a profile name with a control character");
    }

    private void entityVectors() throws Exception {
        UUID body = new UUID(7L, 9L);
        // 90 degrees is a quarter turn, which Java writes as 64 of its 256 steps.
        byte[] spawn = encoder.addEntity(42, body, 156, 1.5, 64.0, -2.25, 90F, -45F, 180F, 0);

        JavaPacketReader input = new JavaPacketReader(spawn);
        equal(0x01, input.readVarInt(), "add_entity is packet 1");
        equal(42, input.readVarInt(), "entity id");
        equal(body, input.readUuid(), "entity uuid");
        equal(156, input.readVarInt(), "the player entity type");
        equal(1.5D, input.readDouble(), "x");
        equal(64.0D, input.readDouble(), "y");
        equal(-2.25D, input.readDouble(), "z");
        equal(0, input.readUnsignedByte(), "a movement vector of zero is one zero byte");
        equal(224, input.readUnsignedByte(), "pitch, as a byte of a turn");
        equal(64, input.readUnsignedByte(), "yaw");
        equal(128, input.readUnsignedByte(), "head yaw");
        equal(0, input.readVarInt(), "no spawn data");
        input.requireFullyRead();

        JavaPacketReader sync = new JavaPacketReader(
                encoder.entityPositionSync(42, 1.5, 64.0, -2.25, 90F, -45F, true));
        equal(0x23, sync.readVarInt(), "entity_position_sync is packet 35");
        equal(42, sync.readVarInt(), "entity id");
        equal(1.5D, sync.readDouble(), "x");
        equal(64.0D, sync.readDouble(), "y");
        equal(-2.25D, sync.readDouble(), "z");
        for (int axis = 0; axis < 3; axis++) {
            equal(0D, sync.readDouble(), "the position is the whole truth, so no delta movement");
        }
        equal(90F, sync.readFloat(), "yaw is a float of degrees here, not a byte");
        equal(-45F, sync.readFloat(), "and so is pitch");
        check(sync.readBoolean(), "on ground");
        sync.requireFullyRead();

        JavaPacketReader head = new JavaPacketReader(encoder.rotateHead(42, 180F));
        equal(0x53, head.readVarInt(), "rotate_head is packet 83");
        equal(42, head.readVarInt(), "entity id");
        equal(128, head.readUnsignedByte(), "half a turn");
        head.requireFullyRead();

        JavaPacketReader removed = new JavaPacketReader(encoder.removeEntities(List.of(42, 43)));
        equal(0x4d, removed.readVarInt(), "remove_entities is packet 77");
        equal(2, removed.readVarInt(), "two entities");
        equal(42, removed.readVarInt(), "the first");
        equal(43, removed.readVarInt(), "the second");
        removed.requireFullyRead();

        // An angle outside one turn, and a negative one, both wrap rather than overflowing a byte.
        equal(64, Java776ClientboundEncoder.degreesToTurnByte(450F), "450 degrees is a quarter turn");
        equal(192, Java776ClientboundEncoder.degreesToTurnByte(-90F), "and -90 is three quarters");
        equal(0, Java776ClientboundEncoder.degreesToTurnByte(0F), "no turn at all");

        expectIllegalArgument(() -> encoder.removeEntities(List.of()), "an empty removal");
        expectIllegalArgument(() -> encoder.addEntity(-1, body, 156, 0, 0, 0, 0F, 0F, 0F, 0),
                "a negative entity id");
        expectIllegalArgument(
                () -> encoder.entityPositionSync(42, Double.NaN, 0, 0, 0F, 0F, false),
                "a position that is not a number");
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


    /**
     * What an entity looks like, field by field, against the ids the game itself reports.
     *
     * <p>The indices and the serializer numbers here were not counted out of a listing: the pinned
     * 26.2 client jar was loaded, its registries bootstrapped, and each
     * {@code EntityDataAccessor.id()} and {@code EntityDataSerializers.getSerializedId} asked
     * directly. Two of them are not what a reading would give. {@code EntityDataSerializers}
     * <em>registers</em> its serializers in an order that is not the order it declares them in, so
     * {@code BOOLEAN} is 8 rather than the 10 its field position suggests; and {@code Display}'s
     * fifteen fields put {@code TextDisplay}'s first at 23. The whole packet below was then handed
     * back to the game's own {@code EntityDataSerializers} to decode, which read it as the fields
     * this claims and left no byte over.
     *
     * <p>The last case is a fault this caught rather than a shape it documents. A backend that says
     * an entity's name is the empty string is not saying "leave the name alone" - it is saying there
     * is no name - and the answer to it is an <em>absent</em> optional. Reading a blank name as
     * "nothing to say" and returning early meant that on a backend which sends an empty name with
     * every spawn, which this one does, no entity was ever sent its flags or its gravity at all.
     */
    private void entityAppearanceVectors() throws Exception {
        // Shared flags 0x20 (invisible), a name, the name shown, and no gravity: floating text as
        // an entity with its body hidden.
        bytes(hex("63" + "2a"
                        + "00" + "00" + "20"
                        + "02" + "06" + "01" + "080005" + "52554c4553"
                        + "03" + "08" + "01"
                        + "05" + "08" + "01"
                        + "ff"),
                encoder.entityAppearance(42, 0x20, Java776Text.literal("RULES"), true, true, null,
                        Boolean.TRUE),
                "entity appearance with a name");

        // A name the backend cleared: present=false, and every other field still written.
        bytes(hex("63" + "2a"
                        + "00" + "00" + "00"
                        + "02" + "06" + "00"
                        + "03" + "08" + "00"
                        + "05" + "08" + "01"
                        + "ff"),
                encoder.entityAppearance(42, 0, null, true, false, null, Boolean.TRUE),
                "entity appearance whose name was cleared, which still carries the rest");

        // A packet that says nothing at all is not sent.
        check(encoder.entityAppearance(42, null, null, false, null, null, null) == null,
                "an appearance with nothing in it is no packet rather than an empty list");

        // A text display: its words, how wide, the three the game defaults itself, its scale, the
        // billboard that turns it to face the reader, and how far away it is still drawn.
        bytes(hex("63" + "2a"
                        + "17" + "05" + "080005" + "52554c4553"
                        + "18" + "01" + "e807"
                        + "19" + "01" + "8080808004"
                        + "1a" + "00" + "ff"
                        + "1b" + "00" + "00"
                        + "0c" + "27" + "3f800000" + "3f800000" + "3f800000"
                        + "0f" + "00" + "03"
                        + "11" + "03" + "40800000"
                        + "ff"),
                encoder.textDisplay(42, Java776Text.literal("RULES"), 1.0F, 1000),
                "text display");

        // An item display: the stack it carries with nothing on it but the model a pack supplies,
        // the transform an item frame uses, the scale that puts back the division the pack made to
        // fit Java's element bounds, and how far away it is still drawn.
        bytes(hex("63" + "2a"
                        + "17" + "07" + "01" + "8d07" + "01" + "00"
                        + "0a" + "0d" + "6875623a6e70635f73746f7265"
                        + "18" + "00" + "08"
                        + "0c" + "27" + "40000000" + "40000000" + "40000000"
                        + "11" + "03" + "40800000"
                        + "ff"),
                encoder.itemDisplay(42, 909, "hub:npc_store", 2.0F),
                "item display carrying a model out of the operator's pack");
    }

    /**
     * Right-clicking an entity, against packets the game itself encoded.
     *
     * <p>Every pair below came out of {@code ServerboundInteractPacket.STREAM_CODEC} and
     * {@code Vec3.LP_STREAM_CODEC} in the pinned 26.2 client jar, run over a buffer; the expected
     * numbers are what the game's own decoder read back from those same bytes. So what is asserted
     * is the protocol rather than a reading of it.
     *
     * <p>This is here because the reading was wrong and cost a player their connection. The position
     * is a low-precision vector of six bytes, or seven when the point is far from the origin, and it
     * was being read as three floats - twelve bytes. Every right-click on an entity therefore ran
     * off the end of its own packet. Nothing had caught it because nothing could be right-clicked
     * until a backend's own entities started being drawn, and hitting a mob is {@code Attack}, which
     * carries an id and nothing else.
     */
    private void interactVectors() throws Exception {
        // The vector alone, at the precision the quantisation actually gives back.
        interactPosition("00", 0, 0, 0, "the origin, which is one byte and nothing else");
        interactPosition("f1ff7ffeffff", 1, 0, 0, "one block out along x");
        interactPosition("01007ffefffc", -1, 0, 0, "and one back the other way");
        interactPosition("f9ff7ffffff9", 0, 1, 0, "one block up");
        interactPosition("f9fffffcfffd", 0, 0, 1, "one block along z");
        interactPosition("f9ff7ffefffe", 0.5000305194408838D, 0, 0, "half a block");
        interactPosition("f23f7ffeffff", 1.2499542208386742D, 0, 0, "a point between two scales");
        interactPosition("f97f7ffefffd", -0.2500152597204419D, 0, 0, "a quarter of a block back");
        interactPosition("f91f7ffefffe", 0.06250381493011048D, 0, 0, "a sixteenth of one");
        // Past a scale of three the scale spills into a VarInt of its own, which is the seventh byte.
        interactPosition("f4ff7ffeffff19", 100, 0, 0, "a hundred blocks out, whose scale spills");
        interactPosition("04007ffefffc19", -100, 0, 0, "and a hundred the other way");

        // The whole packet: entity 63, main hand, a point on it, not sneaking.
        Java776Packets.Interact interact =
                decodeInteract("3f00fa7f6fff9ffa00", "a whole interact packet");
        equal(63, interact.entityId(), "the entity the client clicked");
        equal(Java776Packets.MAIN_HAND, interact.hand(), "with the main hand");
        check(!interact.usingSecondaryAction(), "and not sneaking");
        near(0.5D, interact.x(), "the point on it, in x");
        near(1.25D, interact.y(), "in y");
        near(-0.25D, interact.z(), "and in z");
    }

    /** One low-precision vector, read as the position of an interact with entity zero. */
    private void interactPosition(String vector, double x, double y, double z, String description)
            throws Exception {
        Java776Packets.Interact interact = decodeInteract("0000" + vector + "00", description);
        near(x, interact.x(), description + ": x");
        near(y, interact.y(), description + ": y");
        near(z, interact.z(), description + ": z");
    }

    /** One interact packet body, decoded through the real dispatch. */
    private Java776Packets.Interact decodeInteract(String body, String detail) throws Exception {
        try {
            return require(Java776Packets.Interact.class,
                    decoder.decode(JavaConnectionPhase.PLAY, hex("1a" + body)).packet());
        } catch (AssertionError | JavaProtocolException failure) {
            throw new AssertionError(detail + ": " + failure.getMessage(), failure);
        }
    }

    /** Equal to within what a float can hold of a quantised double. */
    private static void near(double expected, double actual, String detail) {
        if (Math.abs(expected - actual) > 1.0E-4) {
            throw new AssertionError(detail + "; expected=" + expected + " actual=" + actual);
        }
    }


    /**
     * Flattening a line break, for the places Java draws on one line.
     *
     * <p>The action bar, a title and a subtitle are each drawn by a call that never splits: a line
     * break reaches the font as a character it has no glyph for and comes out as the box a missing
     * glyph is drawn as, which is what a player reported seeing. No resource pack changes it - a
     * pack supplies glyphs and this is layout - so the break becomes a space and every word
     * survives.
     *
     * <p>Recursive on purpose. Bedrock rawtext arrives as a run of parts and the break is as likely
     * to be in the third as in the first.
     */
    private void singleLineText() throws Exception {
        equal("one two", literalOf(Java776Text.literal("one\ntwo").singleLine()),
                "a line break becomes a space");
        equal("one two", literalOf(Java776Text.literal("one\r\ntwo").singleLine()),
                "and so does a carriage return and a line break together");
        Java776Text plain = Java776Text.literal("nothing to do");
        check(plain.singleLine() == plain,
                "text with no break in it is handed back unchanged rather than copied");

        Java776Text nested = Java776Text.literal("first")
                .withExtra(List.of(Java776Text.literal("second\nthird")));
        Java776Text flattened = nested.singleLine();
        check(flattened != nested, "a break in a part makes a new component");
        check(!java.util.Arrays.equals(nested.toNbt(), flattened.toNbt()),
                "and it changes the bytes, because a break in a part is flattened too");

        // And the bytes: the same component, with the break gone.
        bytes(hex("57" + "080007" + "6f6e652074776f"),
                encoder.setActionBarText(Java776Text.literal("one\ntwo").singleLine()),
                "an action bar carries the flattened line");
    }

    private static String latin(byte[] bytes) {
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }

    private void webAddresses() throws Exception {
        bytes(hex("0a" + "08000474797065000474657874" + "080004746578740000"
                        + "09000565787472610a00000003"
                        + "08000474797065000474657874" + "080004746578740003617420" + "00"
                        + "08000474797065000474657874" + "080004746578740" + "00c" + "687474703a2f2f612e622f63"
                        + "01000a756e6465726c696e656401"
                        + "0a000b636c69636b5f6576656e74" + "080006616374696f6e00086f70656e5f75726c"
                        + "08000375726c000c" + "687474703a2f2f612e622f63" + "00" + "00"
                        + "08000474797065000474657874" + "0800047465787400012e" + "00"
                        + "00"),
                Java776Text.literal("at http://a.b/c.").toNbtWithLinks(),
                "a web address opens when clicked, and the full stop after it is not part of it");
        for (String text : List.of("no address", "http:// nothing", "https://[broken", "ftp://a.b", "xhttps://a.b",
                "https://:80/x")) {
            Java776Text plain = Java776Text.literal(text).withColor("red");
            bytes(plain.toNbt(), plain.toNbtWithLinks(),
                    "what the game could not open stays text, because a bad address ends the connection: " + text);
        }
        Java776Text nested = Java776Text.literal("Vote: ").withExtra(List.of(
                Java776Text.literal("HTTPS://a.b/#vote and (https://c.d/?x=1&y=2)").withColor("aqua")));
        String nbt = latin(nested.toNbtWithLinks());
        check(nbt.contains("HTTPS://a.b/#vote"), "a part is searched too");
        equal(2, nbt.split("click_event", -1).length - 1, "both addresses open");
        check(nbt.contains("https://c.d/?x=1&y=2") && !nbt.contains("y=2)"), "without the bracket around one");
        check(latin(encoder.systemChat(nested, false)).contains("open_url"), "chat carries the click");
        check(!latin(encoder.systemChat(nested, true)).contains("open_url"), "the line over the hotbar cannot be clicked");
        check(latin(Java776Dialog.multiAction(Java776Text.literal("Vote"), nested,
                List.of(new Java776Dialog.Button(Java776Text.literal("Done"), "a:b")), null)).contains("open_url"),
                "the text of a dialog carries it as well");
    }

    /** The literal text of a component, for a test that is about the text and not the styling. */
    private static String literalOf(Java776Text text) throws Exception {
        java.lang.reflect.Field field = Java776Text.class.getDeclaredField("literal");
        field.setAccessible(true);
        return (String) field.get(text);
    }


    /**
     * How wide the game draws text, which is what makes a stacked row line up.
     *
     * <p>The advances are generated out of the pinned client jar by
     * {@code tools/GenerateJava776Font.java}: a glyph's advance is the rightmost column of its cell
     * holding any pixel, scaled by its sheet, plus one. The numbers below are the ones every player
     * has seen for a decade - a capital A is six wide, an i is two, an l is three - and a space is
     * four rather than the one its own empty cell in the ASCII sheet would give, because the space
     * provider is declared before the sheets and the <em>first</em> provider holding a codepoint
     * wins. That last one is the check that the precedence is the right way round.
     */
    private void fontWidths() throws Exception {
        Java776Font font = Java776Font.load();
        equal(6, font.advance('A', false), "a capital A is six wide");
        equal(2, font.advance('i', false), "an i is two");
        equal(3, font.advance('l', false), "an l is three");
        equal(2, font.advance('.', false), "a full stop is two");
        equal(4, font.advance(' ', false),
                "a space is four, which is the space provider winning over the ASCII sheet's own"
                        + " empty cell for it");
        equal(7, font.advance('A', true), "and bold draws every glyph one wider");

        equal(font.advance('h', false) + font.advance('i', false),
                font.width("hi", false), "a string is the sum of its glyphs");
        equal(0, font.width("", false), "and nothing is nothing");

        // A component is measured through its tree, and boldness is inherited by a part that does
        // not set its own.
        Java776Text plain = Java776Text.literal("hi");
        equal(font.width("hi", false), font.width(plain), "a plain component measures as its text");
        Java776Text bold = Java776Text.literal("hi").withFormats(true, false, false, false, false);
        equal(font.width("hi", true), font.width(bold), "a bold one measures wider");
        Java776Text nested = Java776Text.literal("hi")
                .withFormats(true, false, false, false, false)
                .withExtra(List.of(Java776Text.literal("hi")));
        equal(font.width("hi", true) * 2, font.width(nested),
                "and a part inherits the boldness around it");

        check(font.cell('A') != null, "a drawn glyph knows which cell it comes from");
        check(!font.sheets().isEmpty(), "and the sheets it could come from are known");
    }

    /**
     * Several rows drawn where the game draws one.
     *
     * <p>Each row moves the cursor to where it should start, draws, and puts the cursor back, so a
     * row takes no width of its own; one pad at the end declares the width of the block, which is
     * what the game centres. That is the arithmetic this asserts, because getting it wrong does not
     * fail - it draws the rows a few pixels off each other and nothing says why.
     */
    private void hudRows() throws Exception {
        Java776Font font = Java776Font.load();
        Java776Text single = Java776Text.literal("only one");
        check(Java776TextRows.rows(List.of(single), font) == single,
                "one row is itself, with nothing wrapped round it");
        equal(0, font.width(Java776TextRows.rows(List.of(), font)),
                "and no rows at all is nothing");

        // Two rows: the wide one sets the width of the block, and the whole thing measures that.
        Java776Text wide = Java776Text.literal("wwwwwwww");
        Java776Text narrow = Java776Text.literal("ii");
        Java776Text stacked = Java776TextRows.rows(List.of(wide, narrow), font);
        check(stacked != wide && stacked != narrow, "two rows are composed into something new");
        check(stacked.toNbt().length > 0, "and the composition encodes");

        // The bottom row is drawn in the client's own font, and the row above it in the pack's.
        String encoded = new String(stacked.toNbt(), java.nio.charset.StandardCharsets.ISO_8859_1);
        check(encoded.contains(Java776TextRows.fontName(1)),
                "the second row names the pack's font for one line down - down and not up, because"
                        + " the client refuses a glyph whose baseline is raised past its own height");
        check(encoded.contains(Java776TextRows.SPACE_FONT),
                "and the winding-back names the pack's space font");

        String raised = new String(Java776TextRows.rows(List.of(wide, narrow, wide, narrow), font,
                        new Java776TextRows.Layout(2, false, false, 6)).toNbt(),
                java.nio.charset.StandardCharsets.ISO_8859_1);
        check(raised.indexOf(Java776TextRows.raisedFontName(2)) >= 0
                        && raised.indexOf(Java776TextRows.raisedFontName(2))
                                < raised.indexOf(Java776TextRows.raisedFontName(1)),
                "with raised fonts the first row is the highest");
        check(raised.contains(Java776TextRows.raisedFontName(0)),
                "and the row at the bottom is placed by the pack too");
        String low = new String(Java776TextRows.rows(List.of(wide, narrow), font,
                        new Java776TextRows.Layout(9, true, true, 6)).toNbt(),
                java.nio.charset.StandardCharsets.ISO_8859_1);
        check(low.contains(Java776TextRows.lowFontName(0)) && low.contains(Java776TextRows.lowFontName(1))
                && !low.contains(Java776TextRows.raisedFontName(0)), "a low bar uses the low fonts for every row");
        check(low.contains(Java776TextRows.panelFontName(2, true)) && low.contains("shadow_color"),
                "its panel is made for two rows and casts no shadow");
        check(low.indexOf(Java776TextRows.panelFontName(2, true)) < low.indexOf(Java776TextRows.lowFontName(1)),
                "and is drawn before the text");
        check(!raised.contains(Java776TextRows.PANEL_FONT), "a bar taller than the raised fonts has no panel");
        check(raised.contains(Java776TextRows.fontName(1)) && !raised.contains(Java776TextRows.fontName(2)),
                "and rows past the raised fonts still go down");
        check(!new String(Java776TextRows.rows(List.of(wide, narrow), font,
                        new Java776TextRows.Layout(9, false, false, 0)).toNbt(),
                        java.nio.charset.StandardCharsets.ISO_8859_1).contains(Java776TextRows.raisedFontName(2)),
                "and two rows are raised by one line only");

        // More rows than can be drawn are folded onto the last rather than lost.
        List<Java776Text> many = new java.util.ArrayList<>();
        for (int index = 0; index < Java776TextRows.MAX_ROWS + 3; index++) {
            many.add(Java776Text.literal("row" + index));
        }
        String folded = new String(Java776TextRows.rows(many, font).toNbt(),
                java.nio.charset.StandardCharsets.ISO_8859_1);
        for (int index = 0; index < many.size(); index++) {
            check(folded.contains("row" + index),
                    "row " + index + " survives even past the rows that can be drawn");
        }
        check(!folded.contains(Java776TextRows.fontName(Java776TextRows.MAX_ROWS)),
                "and nothing is drawn lower than the pack has a font for");

        // The pack is generated from the same facts, so the two cannot drift apart.
        java.util.Map<String, byte[]> pack = Java776TextRows.packFiles(font);
        check(pack.containsKey("pack.mcmeta"), "the pack says what it is");
        check(pack.containsKey("assets/endlinkjava/font/space.json"),
                "and carries the font that winds the cursor back");
        for (int up = 1; up < Java776TextRows.MAX_ROWS; up++) {
            check(pack.containsKey("assets/endlinkjava/font/down" + up + ".json"),
                    "and a font for every row it can draw: " + up);
        }
        String shifted = new String(pack.get("assets/endlinkjava/font/down1.json"),
                java.nio.charset.StandardCharsets.UTF_8);
        check(shifted.contains("\"file\": \"minecraft:font/ascii.png\""),
                "which names the client's own textures rather than carrying any");
        check(shifted.contains("\"ascent\": -2,"),
                "and lowers every baseline by a line rather than repeating the game's own");

        // A shifted font has to declare every provider the default font has, not only its sheets.
        //
        // This is the fault a player saw and the assertion that pins it. A space is in the sheets
        // as well as in the space provider, and the one in the sheets is a pixel wide; it is only
        // the provider in front of them that makes a space four. A shifted font that declared the
        // sheets alone therefore drew a narrower space than this side measured, so every row below
        // the first came up short by three pixels for each space in it, was wound back further than
        // it had drawn, and walked the cursor left - taking the tag's grey background box with it.
        check(font.cell(' ') != null,
                "the sheets hold a space of their own, which is what makes the order matter");
        check(font.advance(' ', false) != 1,
                "and the space that counts is the provider's rather than the sheet's");
        for (int down = 1; down < Java776TextRows.MAX_ROWS; down++) {
            String shiftedFont = new String(pack.get("assets/endlinkjava/font/down" + down + ".json"),
                    java.nio.charset.StandardCharsets.UTF_8);
            int spaceAt = shiftedFont.indexOf("\"type\": \"space\"");
            int bitmapAt = shiftedFont.indexOf("\"type\": \"bitmap\"");
            check(spaceAt >= 0, "row " + down + " down declares the spaces");
            check(bitmapAt >= 0 && spaceAt < bitmapAt,
                    "and declares them before the sheets, because the first provider holding a"
                            + " codepoint wins: row " + down);
            for (java.util.Map.Entry<Integer, Integer> space : font.spaces().entrySet()) {
                check(shiftedFont.contains("\": " + space.getValue()),
                        "carrying the width the default font gives it, unshifted, because a space"
                                + " has no picture to move: row " + down);
            }
            check(font.spaces().containsKey((int) ' ') && font.spaces().get((int) ' ')
                            == font.advance(' ', false),
                    "and a space measured here is the one the client will draw there: row " + down);
        }
    }


    /**
     * Splitting a component into rows, which is the layer the split has to happen at.
     *
     * <p>This is a fault this caught in front of a player rather than a shape it documents. The
     * splitting was done on the Bedrock message before it was converted, and a Bedrock message very
     * often arrives as rawtext - JSON with the break written inside a string as an escape - so the
     * message itself holds no break at all and only the built component does. The split found
     * nothing, the break survived to the client, and the client drew it as the box its font has for
     * a character it cannot print. A hub sending three lines above the hotbar showed exactly that.
     *
     * <p>Style has to survive the split too: a component's parts inherit from the one above them, so
     * a row rebuilt out of the middle of a tree has to carry the style that actually applied there.
     */
    private void componentLines() throws Exception {
        equal(1, Java776Text.literal("one line").lines().size(),
                "text with no break in it is one row");
        check(Java776Text.literal("one line").lines().get(0) != null, "and that row is the text");

        List<Java776Text> rows = Java776Text.literal("one\ntwo\nthree").lines();
        equal(3, rows.size(), "a literal breaks into as many rows as it has lines");
        Java776Font font = Java776Font.load();
        equal(font.width("one", false), font.width(rows.get(0)), "the first row is the first line");
        equal(font.width("three", false), font.width(rows.get(2)), "and the last is the last");

        // The break in a part, which is where a rawtext puts it.
        List<Java776Text> nested = Java776Text.literal("")
                .withExtra(List.of(Java776Text.literal("top\nbottom"))).lines();
        equal(2, nested.size(), "a break inside a part splits the whole component");
        equal(font.width("top", false), font.width(nested.get(0)), "and lands in the right row");

        // A break between parts rather than inside one.
        List<Java776Text> across = Java776Text.literal("")
                .withExtra(List.of(
                        Java776Text.literal("a"),
                        Java776Text.literal("b\nc"),
                        Java776Text.literal("d")))
                .lines();
        equal(2, across.size(), "parts either side of a break fall into different rows");
        equal(font.width("ab", false), font.width(across.get(0)), "what came before it stays before");
        equal(font.width("cd", false), font.width(across.get(1)), "and what came after stays after");

        // Style is inherited down the tree and has to survive being rebuilt into rows.
        List<Java776Text> styled = Java776Text.literal("")
                .withFormats(true, false, false, false, false)
                .withExtra(List.of(Java776Text.literal("one\ntwo")))
                .lines();
        equal(2, styled.size(), "a styled tree splits");
        equal(font.width("one", true), font.width(styled.get(0)),
                "and each row is still bold, because a part inherits the style above it");

        // An empty line in the middle is a row of its own rather than a row that vanishes.
        equal(3, Java776Text.literal("one\n\nthree").lines().size(),
                "a blank line between two is still a line");

        // A carriage return before the break is not a second break.
        equal(2, Java776Text.literal("one\r\ntwo").lines().size(),
                "a carriage return is part of the break rather than a row of its own");
    }

    /**
     * Titles, the subtitle and the action bar, against the bytes the game itself writes.
     *
     * <p>Every vector below was produced by building protocol 776 out of the pinned 26.2 server jar
     * and running the packet's own {@code STREAM_CODEC} over a buffer, so what is asserted is not a
     * reading of the protocol but the protocol. The packet id in front of each is from the same
     * jar's dispatch codec, read by reflection rather than counted.
     *
     * <p>Two things it caught that a reading would not have. The animation is three plain
     * big-endian ints where a VarInt triple was the natural guess. And a plain literal is written
     * as a bare NBT string rather than a compound, which is why {@link Java776Text} now writes one.
     */
    private void titleVectors() throws Exception {
        // set_title_text(Component.literal("Go!"))
        bytes(hex("72" + "080003476f21"),
                encoder.setTitleText(Java776Text.literal("Go!")), "set_title_text");
        // set_subtitle_text(Component.literal("round 3"))
        bytes(hex("70" + "080007726f756e642033"),
                encoder.setSubtitleText(Java776Text.literal("round 3")), "set_subtitle_text");
        // set_action_bar_text(Component.literal("12s"))
        bytes(hex("57" + "080003313273"),
                encoder.setActionBarText(Java776Text.literal("12s")), "set_action_bar_text");
        // new ClientboundSetTitlesAnimationPacket(10, 70, 20)
        bytes(hex("73" + "0000000a0000004600000014"),
                encoder.setTitlesAnimation(10, 70, 20), "set_titles_animation");

        // Clear Titles carries one boolean, which is the difference between the other edition's
        // own clear and its reset.
        bytes(hex("0e00"), encoder.clearTitles(false), "clear_titles keeping the times");
        bytes(hex("0e01"), encoder.clearTitles(true), "clear_titles resetting the times");
    }

    /**
     * A boss bar's six operations, against the bytes the game itself writes.
     *
     * <p>Each was produced by the game's own {@code ClientboundBossEventPacket.create*Packet} over a
     * bar coloured yellow, notched into ten, half full, with the sky darkened and fog on. The
     * operation numbering and the three property bits are read off these rather than assumed.
     */
    private void bossBarVectors() throws Exception {
        UUID bar = UUID.fromString("00112233-4455-6677-8899-aabbccddeeff");
        String id = "00112233445566778899aabbccddeeff";
        Java776Text name = Java776Text.literal("Time left");
        String nameBytes = "080009" + "54696d65206c656674";
        int properties = Java776ClientboundEncoder.BOSS_BAR_DARKEN_SCREEN
                | Java776ClientboundEncoder.BOSS_BAR_CREATE_FOG;

        bytes(hex("09" + id + "00" + nameBytes + "3f000000" + "04" + "02" + "05"),
                encoder.bossBarAdd(bar, name, 0.5f, 4, 2, properties), "boss_event add");
        bytes(hex("09" + id + "01"), encoder.bossBarRemove(bar), "boss_event remove");
        bytes(hex("09" + id + "02" + "3f000000"),
                encoder.bossBarProgress(bar, 0.5f), "boss_event progress");
        bytes(hex("09" + id + "03" + nameBytes),
                encoder.bossBarName(bar, name), "boss_event name");
        bytes(hex("09" + id + "04" + "04" + "02"),
                encoder.bossBarStyle(bar, 4, 2), "boss_event style");
        bytes(hex("09" + id + "05" + "05"),
                encoder.bossBarProperties(bar, properties), "boss_event properties");

        // Java has seven colours and five overlays, and a number outside either is a packet the
        // client cannot decode rather than a bar drawn oddly.
        expectIllegalArgument(() -> encoder.bossBarStyle(bar, 7, 0), "an eighth colour");
        expectIllegalArgument(() -> encoder.bossBarStyle(bar, 0, 5), "a sixth overlay");
        expectIllegalArgument(() -> encoder.bossBarProgress(bar, 1.5f), "progress past full");
    }

    /**
     * A whole command tree, against the bytes the game itself writes.
     *
     * <p>The tree is the shape a translated Bedrock command list really takes: a command whose one
     * argument is a completed word, and one whose arguments are a player selector and then the rest
     * of the line. It pins the node flags, the order of the fields inside a node - the redirect
     * sits between the children and the name - the argument type ids, and the properties of each
     * parser, all at once.
     */
    private void commandTreeVector() throws Exception {
        List<Java776ClientboundEncoder.CommandNode> nodes = List.of(
                Java776ClientboundEncoder.CommandNode.root(List.of(1, 2)),
                Java776ClientboundEncoder.CommandNode.literal("proxy:server", false, List.of(3)),
                Java776ClientboundEncoder.CommandNode.literal("tell", false, List.of(4)),
                Java776ClientboundEncoder.CommandNode.argument("name", true, List.of(),
                        Java776ClientboundEncoder.ArgumentParser
                                .string(Java776ClientboundEncoder.STRING_WORD),
                        Java776ClientboundEncoder.ASK_SERVER),
                Java776ClientboundEncoder.CommandNode.argument("target", false, List.of(5),
                        Java776ClientboundEncoder.ArgumentParser.entity(false, true), null),
                Java776ClientboundEncoder.CommandNode.argument("message", true, List.of(),
                        Java776ClientboundEncoder.ArgumentParser.message(), null));

        bytes(hex("10"
                        + "06"
                        + "00" + "02" + "0102"
                        + "01" + "01" + "03" + "0c" + "70726f78793a736572766572"
                        + "01" + "01" + "04" + "04" + "74656c6c"
                        + "16" + "00" + "04" + "6e616d65" + "05" + "00"
                        + "14" + "6d696e6563726166743a61736b5f736572766572"
                        + "02" + "01" + "05" + "06" + "746172676574" + "06" + "02"
                        + "06" + "00" + "07" + "6d657373616765" + "14"
                        + "00"),
                encoder.commands(nodes), "commands");

        // The parsers this side may emit, each id read out of the game's own
        // minecraft:command_argument_type registry.
        equal(0, Java776ClientboundEncoder.ArgumentParser.bool().typeId(), "brigadier:bool");
        equal(1, Java776ClientboundEncoder.ArgumentParser.floatNumber().typeId(), "brigadier:float");
        equal(2, Java776ClientboundEncoder.ArgumentParser.doubleNumber().typeId(), "brigadier:double");
        equal(3, Java776ClientboundEncoder.ArgumentParser.integer().typeId(), "brigadier:integer");
        equal(5, Java776ClientboundEncoder.ArgumentParser
                .string(Java776ClientboundEncoder.STRING_WORD).typeId(), "brigadier:string");
        equal(6, Java776ClientboundEncoder.ArgumentParser.entity(true, false).typeId(),
                "minecraft:entity");
        equal(8, Java776ClientboundEncoder.ArgumentParser.blockPosition().typeId(),
                "minecraft:block_pos");
        equal(10, Java776ClientboundEncoder.ArgumentParser.position().typeId(), "minecraft:vec3");
        equal(20, Java776ClientboundEncoder.ArgumentParser.message().typeId(), "minecraft:message");

        // The entity parser's one byte, both bits of it, read off the game encoding all four.
        bytes(new byte[] {0},
                Java776ClientboundEncoder.ArgumentParser.entity(false, false).properties(),
                "any number of entities");
        bytes(new byte[] {1},
                Java776ClientboundEncoder.ArgumentParser.entity(true, false).properties(),
                "one entity");
        bytes(new byte[] {2},
                Java776ClientboundEncoder.ArgumentParser.entity(false, true).properties(),
                "any number of players");
        bytes(new byte[] {3},
                Java776ClientboundEncoder.ArgumentParser.entity(true, true).properties(),
                "one player");

        check(Java776ClientboundEncoder.ArgumentParser.message().isGreedy(),
                "a message eats the rest of the line");
        check(Java776ClientboundEncoder.ArgumentParser
                        .string(Java776ClientboundEncoder.STRING_GREEDY).isGreedy(),
                "so does a greedy string");
        check(!Java776ClientboundEncoder.ArgumentParser
                        .string(Java776ClientboundEncoder.STRING_WORD).isGreedy(),
                "a word does not");
    }

    /** A completion answer and the request that asks for one, against the game's own bytes. */
    private void commandSuggestionVectors() throws Exception {
        // new ClientboundCommandSuggestionsPacket(7, 1, 4, [hub, tntrun + tooltip])
        bytes(hex("0f" + "07" + "01" + "04" + "02"
                        + "03" + "687562" + "00"
                        + "06" + "746e7472756e" + "01" + "08000c" + "746865206d696e6967616d65"),
                encoder.commandSuggestions(7, 1, 4, List.of(
                        new Java776ClientboundEncoder.CommandSuggestion("hub"),
                        new Java776ClientboundEncoder.CommandSuggestion(
                                "tntrun", Java776Text.literal("the minigame")))),
                "command_suggestions");

        // new ServerboundCommandSuggestionPacket(3, "/pro"), which is 0x0f the other way.
        equal(new CommandSuggestion(3, "/pro"),
                decoder.decode(JavaConnectionPhase.PLAY, hex("0f" + "03" + "04" + "2f70726f"))
                        .packet(),
                "serverbound command_suggestion");
    }

    /** A tree whose indices do not resolve is refused here rather than by the client. */
    private void malformedCommandTree() throws Exception {
        expectIllegalArgument(() -> encoder.commands(List.of()), "an empty tree");
        expectIllegalArgument(
                () -> encoder.commands(List.of(
                        Java776ClientboundEncoder.CommandNode.literal("only", true, List.of()))),
                "a tree with no root");
        expectIllegalArgument(
                () -> encoder.commands(List.of(
                        Java776ClientboundEncoder.CommandNode.root(List.of(1)),
                        Java776ClientboundEncoder.CommandNode.root(List.of()))),
                "a tree with two roots");
        expectIllegalArgument(
                () -> encoder.commands(List.of(
                        Java776ClientboundEncoder.CommandNode.root(List.of(9)))),
                "a child outside the tree");
        expectIllegalArgument(
                () -> Java776ClientboundEncoder.CommandNode.literal("", true, List.of()),
                "a literal with no word");
    }

    /**
     * The game mode and what it lets the player do, against the bytes the game itself writes.
     *
     * <p>Produced the same way the titles above were: protocol 776 built out of the pinned 26.2
     * server jar, each packet constructed and run through its own {@code STREAM_CODEC}, and the ids
     * read off the bound protocol's dispatch codec by reflection rather than counted.
     *
     * <p>Three things it settled that a reading would not have:
     *
     * <ul>
     *   <li>The Change Game State reason is one unsigned byte and not a VarInt. Every reason the
     *       game declares is below thirteen so the two agree for all of them, and asking the jar for
     *       a reason of 200 is what tells them apart.
     *   <li>The reason numbering itself: {@code CHANGE_GAME_MODE} is 3, and in the same listing
     *       {@code LEVEL_CHUNKS_LOAD_START} is 13 - which is the number this side already had, and
     *       so is the check that the listing being read is the right one.
     *   <li>The serverbound half carries one bit. The game writes {@code flying ? 2 : 0} and reads
     *       nothing else back, so a flying player who is also invulnerable and may build still sends
     *       {@code 0x02}.
     * </ul>
     */
    /**
     * Update Attributes, against the bytes the game itself writes.
     *
     * <p>Produced the way the abilities above were: protocol 776 out of the pinned 26.2 server jar,
     * {@code ClientboundUpdateAttributesPacket} constructed and run through its own
     * {@code STREAM_CODEC}, with the registry ids read off {@code BuiltInRegistries.ATTRIBUTE}
     * rather than counted.
     *
     * <p>Three things it settled that a reading would not have:
     *
     * <ul>
     *   <li>The attribute is written as its plain registry id. The codec's buffer is a registry one
     *       and the field is a {@code Holder}, which is the shape that elsewhere writes one more
     *       than the id and keeps zero for an inline value - and here it does not: max_health is 23
     *       and the byte is {@code 17}.
     *   <li>The base is a double, not the float every other number on this bar is. Forty hearts is
     *       eight bytes of {@code 4044000000000000}.
     *   <li>Every attribute carries its own modifier list, so a packet with no modifiers still
     *       writes a zero for each attribute rather than one for the packet.
     * </ul>
     *
     * <p>The id itself is two bytes: 131 is past what one byte of a VarInt holds, so every packet
     * here opens {@code 8301} where the ones above open with a single byte.
     */
    /**
     * The interaction entity, against the bytes the game itself writes.
     *
     * <p>Java draws a display and nothing else: a display entity has no interaction shape, so a
     * crosshair passes through one and the client never mentions it. {@code minecraft:interaction}
     * is the game own answer - an invisible entity that is a box and nothing else - and it is what
     * gives a backend shopkeeper back the click it had when it was drawn as an armour stand.
     *
     * <p>Its three fields were read off {@code Interaction} own accessors rather than counted, and
     * the bytes below came from {@code ClientboundSetEntityDataPacket.STREAM_CODEC} in the pinned
     * 26.2 server jar over exactly these values. Two things it confirms: the width and height are
     * floats and not doubles, and the boolean serializer really is 8 - which this file already
     * assumed elsewhere, so the vector checks that assumption as well as this packet.
     */
    /**
     * A display turned about the vertical, against the bytes the game itself writes.
     *
     * <p>One of the backend blocks is very often the same shape facing four ways, and turning the
     * display is what lets one model serve all four - baking the turn into the model is not open,
     * because Java lets an element rotate about one axis by one of five angles and ninety degrees
     * is not among them.
     *
     * <p>The quaternion came from {@code Display.DATA_LEFT_ROTATION_ID} run through the game own
     * codec: a quarter turn is {@code (0, 0.7071, 0, 0.7071)}, a half turn is {@code (0, 1, 0, ~0)}
     * where the {@code ~0} is the float nearest to zero that a cosine of pi over two produces, and a
     * three-quarter turn is the quarter turn with a negative w. Written x, y, z then w.
     *
     * <p><b>Nothing is written at all for a display that is not turned.</b> An untouched display is
     * already the identity rotation, and on a backend whose every decoration is one of these, saying
     * so again would be sixteen bytes apiece to say nothing.
     */
    private void displayRotationVectors() throws Exception {
        byte[] untouched = encoder.itemDisplay(7, 1, "hub:crate", 1.0F, 0);
        bytes(untouched, encoder.itemDisplay(7, 1, "hub:crate", 1.0F),
                "a display with no turn is the same bytes as one that was never offered one");

        byte[] quarter = encoder.itemDisplay(7, 1, "hub:crate", 1.0F, 90);
        check(contains(quarter, hex("0d28" + "00000000" + "3f3504f3" + "00000000" + "3f3504f3")),
                "a quarter turn is the game own quaternion");
        byte[] half = encoder.itemDisplay(7, 1, "hub:crate", 1.0F, 180);
        check(contains(half, hex("0d28" + "00000000" + "3f800000" + "00000000" + "248d3132")),
                "and so is a half turn");
        byte[] threeQuarters = encoder.itemDisplay(7, 1, "hub:crate", 1.0F, 270);
        check(contains(threeQuarters,
                        hex("0d28" + "00000000" + "3f3504f3" + "00000000" + "bf3504f3")),
                "and a three-quarter turn, which is the quarter turn with its w negated");
        check(!contains(untouched, hex("0d28")),
                "and an unturned display carries no rotation field at all");

        bytes(encoder.itemDisplay(7, 1, "hub:crate", 1.0F, 450), quarter,
                "a turn past a whole circle is the same as the turn inside it");
        bytes(encoder.itemDisplay(7, 1, "hub:crate", 1.0F, -90), threeQuarters,
                "and a turn the other way is the same as the turn round the other side");
    }

    /** Whether one run of bytes appears inside another, for a field in a packet of many. */
    private static boolean contains(byte[] haystack, byte[] needle) {
        outer:
        for (int at = 0; at + needle.length <= haystack.length; at++) {
            for (int index = 0; index < needle.length; index++) {
                if (haystack[at + index] != needle[index]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    private void interactionVectors() throws Exception {
        // new ClientboundSetEntityDataPacket(7, [width 1.03, height 2.05, response true]), which is
        // the box one of this backend own shopkeepers is given.
        bytes(hex("63" + "07" + "08" + "03" + "3f83d70a"
                        + "09" + "03" + "40033333"
                        + "0a" + "08" + "01" + "ff"),
                encoder.interaction(7, 1.03F, 2.05F, true),
                "an interaction box a player can point at");

        expectIllegalArgument(() -> encoder.interaction(7, 0F, 2F, true),
                "a box with no width, which is a box nobody can point at");
        expectIllegalArgument(() -> encoder.interaction(7, 1F, -1F, true),
                "a box of negative height");
        expectIllegalArgument(() -> encoder.interaction(7, 1F, Float.NaN, true),
                "a height that is not a number");
        expectIllegalArgument(() -> encoder.interaction(-1, 1F, 2F, true),
                "a box on a negative entity");
        expectIllegalArgument(() -> encoder.interaction(7, 1F, 1000F, true),
                "a box taller than any model a pack can carry");
    }

    private void bodyVectors() throws Exception {
        // Equipment: entity 7, main hand emptied. One entry, so no continuation bit.
        bytes(hex("66" + "07" + "00" + "00"),
                encoder.setEquipment(7, List.of(new Java776ClientboundEncoder.Equipment(
                        Java776ClientboundEncoder.EQUIPMENT_MAIN_HAND, null))),
                "set_equipment one empty hand");
        // Two: the head with its continuation bit, then the chest without one.
        bytes(hex("66" + "07" + "85" + "00" + "04" + "00"),
                encoder.setEquipment(7, List.of(
                        new Java776ClientboundEncoder.Equipment(Java776ClientboundEncoder.EQUIPMENT_HEAD, null),
                        new Java776ClientboundEncoder.Equipment(Java776ClientboundEncoder.EQUIPMENT_CHEST, null))),
                "set_equipment chains its slots with the top bit");
        expectIllegalArgument(() -> new Java776ClientboundEncoder.Equipment(8, null), "a slot Java has not got");

        bytes(hex("02" + "07" + "00"), encoder.animate(7, Java776ClientboundEncoder.ANIMATE_SWING_MAIN_HAND),
                "animate swing");
        bytes(hex("02" + "07" + "04"), encoder.animate(7, Java776ClientboundEncoder.ANIMATE_CRITICAL_HIT),
                "animate critical hit");
        expectIllegalArgument(() -> encoder.animate(7, 1), "animation 1, which the game never plays");

        // A velocity too small to write is one zero byte, as in the game's own LpVec3.
        bytes(hex("65" + "07" + "00"), encoder.entityMotion(7, 0.0, 1e-6, 0.0), "set_entity_motion at rest");
        // A knockback, and a vector big enough that its scale spills into a VarInt: each read back
        // the way the decoder reads a Java client's own, to within the quantisation of 1/32766.
        for (double[] vector : new double[][] {{0.4, 0.36, -0.2}, {-12.5, 3.0, 7.25}, {0.0, -0.0784, 0.0}}) {
            JavaPacketWriter written = new JavaPacketWriter(16);
            Java776ClientboundEncoder.writeLowPrecisionVector(written, vector[0], vector[1], vector[2]);
            double[] read = readLowPrecision(new JavaPacketReader(written.toByteArray()));
            double scale = Math.ceil(Math.max(Math.abs(vector[0]), Math.max(Math.abs(vector[1]), Math.abs(vector[2]))));
            for (int axis = 0; axis < 3; axis++) {
                check(Math.abs(read[axis] - vector[axis]) <= scale * 2.0 / 32766.0,
                        "component " + axis + " of " + Arrays.toString(vector) + " came back as " + read[axis]);
            }
        }

        // A Java player's signed skin rides on their tab entry.
        UUID player = new UUID(5L, 6L);
        byte[] skinned = encoder.playerInfoAdd(List.of(new TabListEntry(player, "Alex", null,
                List.of(new ProfileProperty("textures", "dmFsdWU=", "c2lnbmF0dXJl")))));
        JavaPacketReader info = new JavaPacketReader(skinned);
        equal(0x46, info.readVarInt(), "player_info_update");
        equal(0x29, info.readUnsignedByte(), "action set");
        equal(1, info.readVarInt(), "one entry");
        equal(player, info.readUuid(), "uuid");
        equal("Alex", info.readString(16), "name");
        equal(1, info.readVarInt(), "one property");
        equal("textures", info.readString(64), "property name");
        equal("dmFsdWU=", info.readString(32_767), "property value");
        check(info.readBoolean(), "signed");
        equal("c2lnbmF0dXJl", info.readString(1_024), "signature");
        check(info.readBoolean(), "listed");
        check(!info.readBoolean(), "no display name");
        info.requireFullyRead();
    }

    /** The game's own reading of a low-precision vector, as the serverbound decoder does it. */
    private static double[] readLowPrecision(JavaPacketReader input) throws Exception {
        int first = input.readUnsignedByte();
        if (first == 0) {
            return new double[] {0, 0, 0};
        }
        long packed = ((long) input.readUnsignedByte() << 8) | first;
        packed |= (input.readInt() & 0xFFFFFFFFL) << 16;
        long scale = first & 3;
        if ((first & 4) != 0) {
            scale |= (input.readVarInt() & 0xFFFFFFFFL) << 2;
        }
        input.requireFullyRead();
        double[] out = new double[3];
        for (int axis = 0; axis < 3; axis++) {
            long bits = (packed >>> (3 + 15 * axis)) & 0x7FFF;
            out[axis] = (Math.min(bits, 32766) * 2.0 / 32766.0 - 1.0) * scale;
        }
        return out;
    }

    private void attributeVectors() throws Exception {
        // new ClientboundUpdateAttributesPacket(1, [max_health base 40, no modifiers]).
        bytes(hex("8301" + "01" + "01" + "17" + "4044000000000000" + "00"),
                encoder.updateAttributes(1, List.of(
                        new Java776ClientboundEncoder.AttributeValue(
                                Java776Packets.ATTRIBUTE_MAX_HEALTH, 40.0))),
                "update_attributes max_health 40");
        // The same for entity 300, which is what pins the entity id as a VarInt.
        bytes(hex("8301" + "ac02" + "01" + "17" + "4034000000000000" + "00"),
                encoder.updateAttributes(300, List.of(
                        new Java776ClientboundEncoder.AttributeValue(
                                Java776Packets.ATTRIBUTE_MAX_HEALTH, 20.0))),
                "update_attributes max_health 20 on a two-byte entity id");
        // Two of them at once: max_health 40 then scale 2, which pins the per-attribute modifier
        // count - there are two zeroes in this packet and not one.
        bytes(hex("8301" + "01" + "02" + "17" + "4044000000000000" + "00"
                        + "1e" + "4000000000000000" + "00"),
                encoder.updateAttributes(1, List.of(
                        new Java776ClientboundEncoder.AttributeValue(
                                Java776Packets.ATTRIBUTE_MAX_HEALTH, 40.0),
                        new Java776ClientboundEncoder.AttributeValue(
                                Java776Packets.ATTRIBUTE_SCALE, 2.0))),
                "update_attributes max_health and scale together");

        // movement_speed 0.1 with speed II on it, as a Java server writes it: the modifier's id, its
        // amount (0.2 for each level) and ADD_MULTIPLIED_TOTAL as the ordinal 2.
        bytes(hex("8301" + "01" + "01" + "1a" + "3fb999999999999a" + "01"
                        + "16" + "6d696e6563726166743a6566666563742e7370656564" + "3fd999999999999a" + "02"),
                encoder.updateAttributes(1, List.of(
                        new Java776ClientboundEncoder.AttributeValue(
                                Java776Packets.ATTRIBUTE_MOVEMENT_SPEED,
                                Java776Packets.PLAYER_MOVEMENT_SPEED,
                                List.of(new Java776ClientboundEncoder.AttributeModifier(
                                        "minecraft:effect.speed", 0.4,
                                        Java776Packets.MODIFIER_ADD_MULTIPLIED_TOTAL))))),
                "update_attributes movement_speed with the speed modifier");

        // update_mob_effect: night vision (15), amplifier 0, 600 ticks, particles and icon.
        bytes(hex("8401" + "01" + "0f" + "00" + "d804" + "06"),
                encoder.updateMobEffect(1, 15, 0, 600,
                        Java776ClientboundEncoder.EFFECT_VISIBLE | Java776ClientboundEncoder.EFFECT_SHOW_ICON),
                "update_mob_effect night vision");
        // An effect that does not run out is -1, a five-byte VarInt.
        bytes(hex("8401" + "01" + "00" + "01" + "ffffffff0f" + "0c"),
                encoder.updateMobEffect(1, 0, 1, -1,
                        Java776ClientboundEncoder.EFFECT_SHOW_ICON | Java776ClientboundEncoder.EFFECT_BLEND),
                "update_mob_effect speed II for ever, fading in");
        bytes(hex("4e" + "01" + "07"), encoder.removeMobEffect(1, 7), "remove_mob_effect jump boost");
        expectIllegalArgument(() -> encoder.updateMobEffect(1, -1, 0, 20, 0), "an effect outside the registry");
        expectIllegalArgument(() -> new Java776ClientboundEncoder.AttributeModifier("minecraft:x", 1.0, 3),
                "a modifier operation Java does not have");

        expectIllegalArgument(() -> encoder.updateAttributes(1, List.of()),
                "a packet with no attributes in it");
        expectIllegalArgument(() -> encoder.updateAttributes(-1, List.of(
                        new Java776ClientboundEncoder.AttributeValue(
                                Java776Packets.ATTRIBUTE_MAX_HEALTH, 20.0))),
                "an attribute on a negative entity");
        expectIllegalArgument(() -> new Java776ClientboundEncoder.AttributeValue(-1, 20.0),
                "an attribute outside the registry");
        expectIllegalArgument(
                () -> new Java776ClientboundEncoder.AttributeValue(
                        Java776Packets.ATTRIBUTE_MAX_HEALTH, Double.NaN),
                "a maximum that is not a number");
    }

    private void abilityVectors() throws Exception {
        // new ClientboundGameEventPacket(CHANGE_GAME_MODE, 1.0f), which is creative.
        bytes(hex("26" + "03" + "3f800000"),
                encoder.gameEvent(Java776Packets.GAME_EVENT_CHANGE_GAME_MODE, 1.0f),
                "game_event change_game_mode");
        // new ClientboundGameEventPacket(LEVEL_CHUNKS_LOAD_START, 0f), the number already known.
        bytes(hex("26" + "0d" + "00000000"),
                encoder.gameEvent(Java776Packets.GAME_EVENT_LEVEL_CHUNKS_LOADED, 0f),
                "game_event level_chunks_load_start");
        // new ClientboundGameEventPacket(new Type(200), 0f) = c800000000: one byte, not a VarInt.
        bytes(hex("26" + "c8" + "00000000"), encoder.gameEvent(200, 0f),
                "game_event with a reason a VarInt would write in two bytes");
        expectIllegalArgument(() -> encoder.gameEvent(256, 0f), "a reason past one byte");
        expectIllegalArgument(() -> encoder.gameEvent(-1, 0f), "a negative reason");

        // new ClientboundPlayerAbilitiesPacket(new Abilities()) - an untouched survival player.
        bytes(hex("40" + "00" + "3d4ccccd" + "3dcccccd"),
                encoder.playerAbilities(0, Java776Packets.DEFAULT_FLYING_SPEED,
                        Java776Packets.DEFAULT_WALKING_SPEED),
                "player_abilities survival defaults");
        // The same over abilities each of whose four bits was set on its own, which is what pins
        // which bit is which: invulnerable 1, flying 2, may-fly 4, instabuild 8.
        bytes(hex("40" + "01" + "3d4ccccd" + "3dcccccd"),
                encoder.playerAbilities(Java776Packets.ABILITY_INVULNERABLE, 0.05f, 0.1f),
                "player_abilities invulnerable");
        bytes(hex("40" + "02" + "3d4ccccd" + "3dcccccd"),
                encoder.playerAbilities(Java776Packets.ABILITY_FLYING, 0.05f, 0.1f),
                "player_abilities flying");
        bytes(hex("40" + "04" + "3d4ccccd" + "3dcccccd"),
                encoder.playerAbilities(Java776Packets.ABILITY_MAY_FLY, 0.05f, 0.1f),
                "player_abilities may fly");
        bytes(hex("40" + "08" + "3d4ccccd" + "3dcccccd"),
                encoder.playerAbilities(Java776Packets.ABILITY_INSTABUILD, 0.05f, 0.1f),
                "player_abilities instabuild");
        // GameType.SPECTATOR.updatePlayerAbilities(abilities): invulnerable, flying and may fly,
        // and no instant building - which is the case the layer merge on the other side exists for.
        bytes(hex("40" + "07" + "3d4ccccd" + "3dcccccd"),
                encoder.playerAbilities(Java776Packets.ABILITY_INVULNERABLE
                                | Java776Packets.ABILITY_FLYING | Java776Packets.ABILITY_MAY_FLY,
                        0.05f, 0.1f),
                "player_abilities spectator");
        // Every bit, at 0.1 flying and 0.2 walking, which is what pins the order of the two floats:
        // the flying speed is written first.
        bytes(hex("40" + "0f" + "3dcccccd" + "3e4ccccd"),
                encoder.playerAbilities(Java776Packets.ABILITY_BITS, 0.1f, 0.2f),
                "player_abilities everything, fly 0.1 walk 0.2");
        expectIllegalArgument(() -> encoder.playerAbilities(0x10, 0.05f, 0.1f),
                "a fifth ability bit");
        expectIllegalArgument(() -> encoder.playerAbilities(0, -0.05f, 0.1f), "a negative fly speed");
        expectIllegalArgument(() -> encoder.playerAbilities(0, 0.05f, Float.NaN), "a walk speed of NaN");

        // new ServerboundPlayerAbilitiesPacket(abilities) with flying set = 02, and without = 00,
        // whatever else those abilities hold.
        check(!((Java776Packets.PlayerAbilities) decoder
                .decode(JavaConnectionPhase.PLAY, hex("28" + "00")).packet()).flying(),
                "a serverbound abilities packet of zero is not flying");
        check(((Java776Packets.PlayerAbilities) decoder
                .decode(JavaConnectionPhase.PLAY, hex("28" + "02")).packet()).flying(),
                "a serverbound abilities packet of two is flying");
        // ServerboundPickItemFromBlockPacket(new BlockPos(1, 2, 3), false) = 0000004000003002 00,
        // which is the packed block position every position on this wire is, then a plain flag.
        Java776Packets.PickItemFromBlock picked = (Java776Packets.PickItemFromBlock) decoder
                .decode(JavaConnectionPhase.PLAY, hex("24" + "0000004000003002" + "00")).packet();
        equal(1, picked.x(), "picked block x");
        equal(2, picked.y(), "picked block y");
        equal(3, picked.z(), "picked block z");
        check(!picked.includeData(), "without the block's contents");
        // ServerboundPickItemFromBlockPacket(new BlockPos(-5, 70, -9), true) = fffffeffffff7046 01,
        // which is what pins the sign extension of all three fields at once.
        Java776Packets.PickItemFromBlock negative = (Java776Packets.PickItemFromBlock) decoder
                .decode(JavaConnectionPhase.PLAY, hex("24" + "fffffeffffff7046" + "01")).packet();
        equal(-5, negative.x(), "a negative x");
        equal(70, negative.y(), "a positive y beside it");
        equal(-9, negative.z(), "and a negative z");
        check(negative.includeData(), "with the block's contents");
        // ServerboundPickItemFromEntityPacket(42, false) = 2a00, and (300, true) = ac0201.
        Java776Packets.PickItemFromEntity entity = (Java776Packets.PickItemFromEntity) decoder
                .decode(JavaConnectionPhase.PLAY, hex("25" + "2a" + "00")).packet();
        equal(42, entity.entityId(), "picked entity id");
        check(!entity.includeData(), "without its data");
        Java776Packets.PickItemFromEntity far = (Java776Packets.PickItemFromEntity) decoder
                .decode(JavaConnectionPhase.PLAY, hex("25" + "ac02" + "01")).packet();
        equal(300, far.entityId(), "an entity id past one VarInt byte");
        check(far.includeData(), "with its data");

        // A client that set every bit still means only the flying one, and one that set the other
        // three means none of them.
        check(((Java776Packets.PlayerAbilities) decoder
                .decode(JavaConnectionPhase.PLAY, hex("28" + "0f")).packet()).flying(),
                "every bit set still reads as flying");
        check(!((Java776Packets.PlayerAbilities) decoder
                .decode(JavaConnectionPhase.PLAY, hex("28" + "0d")).packet()).flying(),
                "the other three bits are not flight");
    }

    /** The bytes a hex string stands for, so a vector can be written as the game printed it. */
    private static byte[] hex(String text) {
        byte[] value = new byte[text.length() / 2];
        for (int index = 0; index < value.length; index++) {
            value[index] = (byte) Integer.parseInt(text.substring(index * 2, index * 2 + 2), 16);
        }
        return value;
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
