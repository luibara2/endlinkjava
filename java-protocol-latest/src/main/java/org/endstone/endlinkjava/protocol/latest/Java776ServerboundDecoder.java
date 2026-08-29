package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.transport.JavaConnectionPhase;
import org.endstone.endlinkjava.transport.JavaPacketReader;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.endstone.endlinkjava.protocol.latest.Java776Packets.*;

/** Strict serverbound packet decoder for the protocol-776 MVP surface. */
public final class Java776ServerboundDecoder {
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final double MAX_COORDINATE = 2_000_000_000D;
    private static final int MAX_PLUGIN_PAYLOAD_BYTES = 32_767;
    private static final int MOVEMENT_FLAGS = 0x03;
    private static final int INPUT_FLAGS = 0x7f;
    /** {@code ServerboundContainerClickPacket.MAX_SLOT_COUNT}, which the game's own codec caps at. */
    private static final int MAX_CHANGED_SLOTS = 128;
    /** The cap the game's own hashed-component codec carries. */
    private static final int MAX_COMPONENT_HASHES = 256;
    /** A resource identifier, which is what a dialog button's answer is named by. */
    private static final int MAX_IDENTIFIER_CHARACTERS = 256;
    private static final float MINIMUM_CHUNK_RATE = 0.01F;
    private static final float MAXIMUM_CHUNK_RATE = 64F;

    public DecodedServerbound decode(JavaConnectionPhase phase, byte[] packetData)
            throws JavaProtocolException {
        if (phase == null) {
            throw new IllegalArgumentException("phase cannot be null");
        }
        JavaPacketReader input = new JavaPacketReader(packetData);
        int packetId = input.readVarInt();
        final Serverbound packet;
        try {
            packet = switch (phase) {
                case HANDSHAKE -> decodeHandshake(packetId, input);
                case STATUS -> decodeStatus(packetId, input);
                case LOGIN -> decodeLogin(packetId, input);
                case CONFIGURATION -> decodeConfiguration(packetId, input);
                case PLAY -> decodePlay(packetId, input);
                case CLOSED -> throw new JavaProtocolException("Packet received after connection close");
            };
        } catch (IllegalArgumentException exception) {
            throw new JavaProtocolException("Invalid protocol 776 packet 0x"
                    + Integer.toHexString(packetId) + " in " + phase, exception);
        }
        if (!(packet instanceof UnhandledPacket)) {
            input.requireFullyRead();
        }
        return new DecodedServerbound(packetId, packet);
    }

    private Serverbound decodeHandshake(int packetId, JavaPacketReader input) throws JavaProtocolException {
        requireId(packetId, 0x00, JavaConnectionPhase.HANDSHAKE);
        int protocol = input.readVarInt();
        String address = input.readString(255);
        int port = input.readUnsignedShort();
        int rawIntent = input.readVarInt();
        HandshakeIntent intent = switch (rawIntent) {
            case 1 -> HandshakeIntent.STATUS;
            case 2 -> HandshakeIntent.LOGIN;
            case 3 -> throw new JavaProtocolException("Transfer handshakes are not supported by the MVP");
            default -> throw new JavaProtocolException("Unknown handshake intent " + rawIntent);
        };
        // Which versions may log in is policy rather than parsing, and it is enforced one layer up,
        // in JavaClientSession, immediately after the login phase is selected and before anything is
        // spent on the connection. Refusing it here instead meant refusing it while the connection
        // was still in the handshake phase, which has no disconnect packet of its own - so the
        // client was closed on with nothing written and the player saw a reset with no reason,
        // rather than the one number they can act on. The version travels on in the record.
        return new Handshake(protocol, address, port, intent);
    }

    private Serverbound decodeStatus(int packetId, JavaPacketReader input) throws JavaProtocolException {
        return switch (packetId) {
            case 0x00 -> new StatusRequest();
            case 0x01 -> new PingRequest(input.readLong());
            default -> throw unknown(packetId, JavaConnectionPhase.STATUS);
        };
    }

    private Serverbound decodeLogin(int packetId, JavaPacketReader input) throws JavaProtocolException {
        return switch (packetId) {
            case 0x00 -> {
                String username = input.readString(16);
                if (!USERNAME.matcher(username).matches()) {
                    throw new JavaProtocolException("Login username has invalid syntax");
                }
                yield new LoginStart(username, input.readUuid());
            }
            case 0x01 -> new EncryptionResponse(
                    input.readByteArray(256),
                    input.readByteArray(256)
            );
            case 0x03 -> new LoginAcknowledged();
            default -> throw unknown(packetId, JavaConnectionPhase.LOGIN);
        };
    }

    private Serverbound decodeConfiguration(int packetId, JavaPacketReader input)
            throws JavaProtocolException {
        return switch (packetId) {
            case 0x00 -> decodeSettings(input);
            case 0x02 -> decodePluginMessage(input);
            case 0x03 -> new FinishConfiguration();
            case 0x04 -> new KeepAlive(input.readLong());
            case 0x07 -> decodeKnownPacks(input);
            // The peer is authenticated by now, so an unimplemented identifier is tolerated rather
            // than fatal. Pre-authentication states above stay strict.
            default -> new UnhandledPacket(packetId);
        };
    }

    private Serverbound decodePlay(int packetId, JavaPacketReader input) throws JavaProtocolException {
        return switch (packetId) {
            case 0x00 -> new TeleportConfirm(nonNegative(input.readVarInt(), "teleport id"));
            case 0x06 -> new ChatAcknowledgment(nonNegative(input.readVarInt(), "chat acknowledgment offset"));
            case 0x07 -> new UnsignedCommand(input.readString(256));
            case 0x08 -> decodeSignedCommand(input);
            case 0x09 -> decodeChatMessage(input);
            case 0x0a -> new ChatSessionUpdate(
                    input.readUuid(),
                    input.readLong(),
                    input.readByteArray(4096),
                    input.readByteArray(4096)
            );
            case 0x0b -> new ChunkBatchReceived(effectiveChunkRate(input.readFloat()));
            case 0x12 -> decodeContainerClick(input);
            case 0x13 -> new ContainerClose(nonNegative(input.readVarInt(), "container id"));
            // Place Recipe: a click on an entry of the recipe book, which asks the server to lay
            // the recipe out in the grid. A Java client fills nothing in itself.
            case 0x27 -> new Java776Packets.PlaceRecipe(
                    nonNegative(input.readVarInt(), "container id"),
                    nonNegative(input.readVarInt(), "recipe display id"),
                    input.readBoolean());
            case 0x01 -> new Java776Packets.Attack(nonNegative(input.readVarInt(), "entity id"));
            case 0x1a -> decodeInteract(input);
            case 0x0c -> new Java776Packets.ClientCommand(
                    range(input.readVarInt(), 0, 2, "client command action"));
            case 0x0d -> new TickEnd();
            case 0x0e -> decodeSettings(input);
            // The client asking what may be typed next. Bedrock has no request like it, so this is
            // answered from the command list the backend already sent rather than passed on.
            case 0x0f -> new Java776Packets.CommandSuggestion(
                    input.readVarInt(),
                    input.readString(Java776Packets.CommandSuggestion.MAX_COMMAND_CHARACTERS));
            case 0x10 -> new ConfigurationAcknowledged();
            case 0x16 -> decodePluginMessage(input);
            case 0x1c -> new KeepAlive(input.readLong());
            case 0x1e -> decodePosition(input);
            case 0x1f -> decodePositionRotation(input);
            case 0x20 -> decodeRotation(input);
            case 0x21 -> decodeMovementStatus(input);
            // Picking a block, and picking an entity. Both are a plain flag after their subject,
            // and the block's position is the packed long rather than three VarInts.
            case 0x24 -> decodePickFromBlock(input);
            case 0x25 -> new Java776Packets.PickItemFromEntity(
                    nonNegative(input.readVarInt(), "entity id"), input.readBoolean());
            // Player Abilities: one byte, of which only the flying bit is ever meant. The client
            // sends it when the player toggles their own flight and at no other time.
            case 0x28 -> new Java776Packets.PlayerAbilities(
                    (input.readUnsignedByte() & Java776Packets.ABILITY_FLYING) != 0);
            case 0x29 -> decodePlayerAction(input);
            case 0x2a -> decodeEntityAction(input);
            case 0x2b -> new PlayerInput(inputFlags(input.readUnsignedByte()));
            case 0x2c -> new PlayerLoaded();
            case 0x35 -> new HeldSlot(range(input.readShort(), 0, 8, "hotbar slot"));
            case 0x3f -> new Swing(hand(input.readVarInt()));
            case 0x42 -> decodeUseItemOn(input);
            case 0x44 -> decodeCustomClickAction(input);
            case 0x43 -> new UseItem(
                    hand(input.readVarInt()),
                    nonNegative(input.readVarInt(), "use sequence"),
                    rotation(input.readFloat()),
                    rotation(input.readFloat())
            );
            // As in configuration: an authenticated client sends far more than the MVP translates,
            // and disconnecting on the first unimplemented action would make play unusable.
            default -> new UnhandledPacket(packetId);
        };
    }

    /**
     * Reads a serverbound plugin message. The payload is the remainder of the packet
     * ({@code CONFIG-020}) and is bounded before it is copied.
     */
    private PluginMessage decodePluginMessage(JavaPacketReader input) throws JavaProtocolException {
        String channel = input.readString(256);
        if (input.remaining() > MAX_PLUGIN_PAYLOAD_BYTES) {
            throw new JavaProtocolException("Plugin message payload exceeds its limit");
        }
        return new PluginMessage(channel, input.readRemaining());
    }

    private Position decodePosition(JavaPacketReader input) throws JavaProtocolException {
        double x = coordinate(input.readDouble());
        double y = coordinate(input.readDouble());
        double z = coordinate(input.readDouble());
        int flags = movementFlags(input.readUnsignedByte());
        return new Position(x, y, z, (flags & 1) != 0, (flags & 2) != 0);
    }

    private PositionRotation decodePositionRotation(JavaPacketReader input) throws JavaProtocolException {
        double x = coordinate(input.readDouble());
        double y = coordinate(input.readDouble());
        double z = coordinate(input.readDouble());
        float yaw = rotation(input.readFloat());
        float pitch = rotation(input.readFloat());
        int flags = movementFlags(input.readUnsignedByte());
        return new PositionRotation(x, y, z, yaw, pitch, (flags & 1) != 0, (flags & 2) != 0);
    }

    private Rotation decodeRotation(JavaPacketReader input) throws JavaProtocolException {
        float yaw = rotation(input.readFloat());
        float pitch = rotation(input.readFloat());
        int flags = movementFlags(input.readUnsignedByte());
        return new Rotation(yaw, pitch, (flags & 1) != 0, (flags & 2) != 0);
    }

    private MovementStatus decodeMovementStatus(JavaPacketReader input) throws JavaProtocolException {
        int flags = movementFlags(input.readUnsignedByte());
        return new MovementStatus((flags & 1) != 0, (flags & 2) != 0);
    }

    private EntityAction decodeEntityAction(JavaPacketReader input) throws JavaProtocolException {
        int entityId = nonNegative(input.readVarInt(), "entity id");
        EntityActionType action = switch (input.readVarInt()) {
            case 0 -> EntityActionType.LEAVE_BED;
            case 1 -> EntityActionType.START_SPRINTING;
            case 2 -> EntityActionType.STOP_SPRINTING;
            case 3 -> EntityActionType.START_HORSE_JUMP;
            case 4 -> EntityActionType.STOP_HORSE_JUMP;
            case 5 -> EntityActionType.OPEN_HORSE_INVENTORY;
            case 6 -> EntityActionType.START_ELYTRA_FLIGHT;
            default -> throw new JavaProtocolException("Unknown entity action");
        };
        int jumpBoost = range(input.readVarInt(), 0, 100, "horse jump boost");
        return new EntityAction(entityId, action, jumpBoost);
    }

    private ClientSettings decodeSettings(JavaPacketReader input) throws JavaProtocolException {
        String locale = input.readString(32);
        int viewDistance = input.readByte();
        int chatMode = range(input.readVarInt(), 0, 2, "chat mode");
        boolean chatColors = input.readBoolean();
        int skinParts = input.readUnsignedByte();
        int mainHand = range(input.readVarInt(), 0, 1, "main hand");
        boolean textFiltering = input.readBoolean();
        boolean serverListings = input.readBoolean();
        int particleStatus = range(input.readVarInt(), 0, 2, "particle status");
        return new ClientSettings(
                locale,
                viewDistance,
                chatMode,
                chatColors,
                skinParts,
                mainHand,
                textFiltering,
                serverListings,
                particleStatus
        );
    }

    private SelectedKnownPacks decodeKnownPacks(JavaPacketReader input) throws JavaProtocolException {
        int count = count(input.readVarInt(), 64, "known packs");
        List<KnownPack> packs = new ArrayList<>(count);
        Set<KnownPack> unique = new HashSet<>();
        for (int index = 0; index < count; index++) {
            KnownPack pack = new KnownPack(
                    input.readString(128),
                    input.readString(128),
                    input.readString(128)
            );
            if (!unique.add(pack)) {
                throw new JavaProtocolException("Known-pack response contains a duplicate entry");
            }
            if (!Java776ClientboundEncoder.CORE_PACK.equals(pack)) {
                throw new JavaProtocolException("Known-pack response contains a pack that was not offered");
            }
            packs.add(pack);
        }
        return new SelectedKnownPacks(packs);
    }

    private SignedCommand decodeSignedCommand(JavaPacketReader input) throws JavaProtocolException {
        String command = input.readString(256);
        long timestamp = input.readLong();
        long salt = input.readLong();
        int signatureCount = count(input.readVarInt(), 8, "argument signatures");
        List<ArgumentSignature> signatures = new ArrayList<>(signatureCount);
        Set<String> names = new HashSet<>();
        for (int index = 0; index < signatureCount; index++) {
            String name = input.readString(64);
            if (!names.add(name)) {
                throw new JavaProtocolException("Signed command contains a duplicate argument name");
            }
            signatures.add(new ArgumentSignature(name, input.readBytes(256)));
        }
        int offset = nonNegative(input.readVarInt(), "last-seen offset");
        byte[] acknowledged = input.readBytes(3);
        int checksum = input.readUnsignedByte();
        return new SignedCommand(command, timestamp, salt, signatures, offset, acknowledged, checksum);
    }

    private ChatMessage decodeChatMessage(JavaPacketReader input) throws JavaProtocolException {
        String message = input.readString(256);
        long timestamp = input.readLong();
        long salt = input.readLong();
        byte[] signature = input.readBoolean() ? input.readBytes(256) : null;
        int offset = nonNegative(input.readVarInt(), "chat acknowledgment offset");
        byte[] acknowledged = input.readBytes(3);
        int checksum = input.readUnsignedByte();
        return new ChatMessage(message, timestamp, salt, signature, offset, acknowledged, checksum);
    }

    /**
     * A dialog button being pressed.
     *
     * <p>The payload is length-prefixed, which is the one thing that makes it safe to skip: the
     * length is on the wire, so the packet can be read to its end without understanding a byte of the
     * NBT inside it. It carries the values of a dialog's input controls, and nothing here asks for
     * any.
     */
    private CustomClickAction decodeCustomClickAction(JavaPacketReader input)
            throws JavaProtocolException {
        String id = input.readString(MAX_IDENTIFIER_CHARACTERS);
        int payload = count(
                input.readVarInt(), CustomClickAction.MAX_PAYLOAD_BYTES, "dialog payload bytes");
        input.readBytes(payload);
        return new CustomClickAction(id);
    }

    /**
     * A player action. The wire order is the game's own and is not the order the fields are named
     * in: the action comes first, then the block it is about, then the face, then the sequence.
     */
    private PlayerAction decodePlayerAction(JavaPacketReader input) throws JavaProtocolException {
        int rawAction = input.readVarInt();
        if (rawAction < 0 || rawAction >= PlayerActionType.values().length) {
            throw new JavaProtocolException("Unknown player action " + rawAction);
        }
        PlayerActionType action = PlayerActionType.values()[rawAction];
        long packed = input.readLong();
        int face = range(input.readUnsignedByte(), 0, 5, "block face");
        int sequence = nonNegative(input.readVarInt(), "action sequence");
        return new PlayerAction(action, blockX(packed), blockY(packed), blockZ(packed), face, sequence);
    }

    /**
     * Using an item on a block. The block hit result is a position, a face, the point on the block
     * the ray landed on, and two flags - read exactly as {@code FriendlyByteBuf.readBlockHitResult}
     * reads it.
     */
    private UseItemOn decodeUseItemOn(JavaPacketReader input) throws JavaProtocolException {
        int hand = hand(input.readVarInt());
        long packed = input.readLong();
        int face = range(input.readVarInt(), 0, 5, "block face");
        float cursorX = cursor(input.readFloat());
        float cursorY = cursor(input.readFloat());
        float cursorZ = cursor(input.readFloat());
        boolean insideBlock = input.readBoolean();
        boolean hitsWorldBorder = input.readBoolean();
        int sequence = nonNegative(input.readVarInt(), "use sequence");
        return new UseItemOn(
                hand,
                blockX(packed),
                blockY(packed),
                blockZ(packed),
                face,
                cursorX,
                cursorY,
                cursorZ,
                insideBlock,
                hitsWorldBorder,
                sequence
        );
    }

    /**
     * A click on a slot.
     *
     * <p>The changed slots and the carried stack are <em>hashes</em> of what the client believes is
     * there, which a Java server checks its own view against. Nothing here checks them - this side
     * has no hash of its own to compare against - but they are read in full, because a packet whose
     * tail is skipped is a packet whose length is not really known.
     */
    private ContainerClick decodeContainerClick(JavaPacketReader input) throws JavaProtocolException {
        int containerId = nonNegative(input.readVarInt(), "container id");
        int stateId = nonNegative(input.readVarInt(), "container state id");
        int slot = input.readShort();
        int button = input.readByte();
        int rawKind = input.readVarInt();
        if (rawKind < 0 || rawKind >= ContainerClickKind.values().length) {
            throw new JavaProtocolException("Unknown container click kind " + rawKind);
        }
        ContainerClickKind kind = ContainerClickKind.values()[rawKind];
        int changedCount = count(input.readVarInt(), MAX_CHANGED_SLOTS, "changed slots");
        List<ChangedSlot> changed = new ArrayList<>(changedCount);
        for (int index = 0; index < changedCount; index++) {
            changed.add(new ChangedSlot(input.readShort(), decodeHashedStack(input)));
        }
        return new ContainerClick(
                containerId, stateId, slot, button, kind, changed, decodeHashedStack(input));
    }

    /** One hashed stack: present, then the item, the count, and the component hashes on each side. */
    private HashedStack decodeHashedStack(JavaPacketReader input) throws JavaProtocolException {
        if (!input.readBoolean()) {
            return HashedStack.EMPTY;
        }
        int itemId = nonNegative(input.readVarInt(), "item id");
        int itemCount = nonNegative(input.readVarInt(), "item count");
        int added = count(input.readVarInt(), MAX_COMPONENT_HASHES, "added components");
        for (int index = 0; index < added; index++) {
            nonNegative(input.readVarInt(), "component type");
            input.readInt();
        }
        int removed = count(input.readVarInt(), MAX_COMPONENT_HASHES, "removed components");
        for (int index = 0; index < removed; index++) {
            nonNegative(input.readVarInt(), "component type");
        }
        return new HashedStack(true, itemId, itemCount, added, removed);
    }

    /**
     * Right-clicking an entity: who, which hand, where on it, and whether they were sneaking.
     *
     * <p>The position is {@code Vec3.LP_STREAM_CODEC} - three floats rather than three doubles,
     * which is the low-precision form this packet has always used for a point on an entity.
     */
    private Java776Packets.Interact decodeInteract(JavaPacketReader input)
            throws JavaProtocolException {
        int entityId = nonNegative(input.readVarInt(), "entity id");
        int hand = hand(input.readVarInt());
        float x = finite(input.readFloat());
        float y = finite(input.readFloat());
        float z = finite(input.readFloat());
        return new Java776Packets.Interact(entityId, hand, x, y, z, input.readBoolean());
    }

    /** Java packs a block position into one long: 26 bits of X, 26 of Z, 12 of Y, in that order. */
    private Java776Packets.PickItemFromBlock decodePickFromBlock(JavaPacketReader input)
            throws JavaProtocolException {
        long packed = input.readLong();
        return new Java776Packets.PickItemFromBlock(
                blockX(packed), blockY(packed), blockZ(packed), input.readBoolean());
    }

    private static int blockX(long packed) {
        return (int) (packed >> 38);
    }

    private static int blockY(long packed) {
        return (int) (packed << 52 >> 52);
    }

    private static int blockZ(long packed) {
        return (int) (packed << 26 >> 38);
    }

    private static int hand(int value) throws JavaProtocolException {
        return range(value, 0, 1, "hand");
    }

    /** Where on a block's own face the ray landed, each axis measured from the block's corner. */
    /** A coordinate on an entity, which is unbounded but must still be a number. */
    private static float finite(float value) throws JavaProtocolException {
        if (!Float.isFinite(value)) {
            throw new JavaProtocolException("a point on an entity must be finite");
        }
        return value;
    }

    private static float cursor(float value) throws JavaProtocolException {
        if (!Float.isFinite(value) || value < -1F || value > 2F) {
            throw new JavaProtocolException("Block hit cursor is non-finite or outside its block");
        }
        return value;
    }

    private static void requireId(int actual, int expected, JavaConnectionPhase phase)
            throws JavaProtocolException {
        if (actual != expected) {
            throw unknown(actual, phase);
        }
    }

    private static JavaProtocolException unknown(int packetId, JavaConnectionPhase phase) {
        return new JavaProtocolException(
                "Unsupported protocol 776 serverbound packet 0x"
                        + Integer.toHexString(packetId) + " in " + phase
        );
    }

    private static int count(int value, int maximum, String field) throws JavaProtocolException {
        if (value < 0 || value > maximum) {
            throw new JavaProtocolException(field + " count exceeds " + maximum);
        }
        return value;
    }

    private static int nonNegative(int value, String field) throws JavaProtocolException {
        if (value < 0) {
            throw new JavaProtocolException(field + " cannot be negative");
        }
        return value;
    }

    private static int range(int value, int minimum, int maximum, String field)
            throws JavaProtocolException {
        if (value < minimum || value > maximum) {
            throw new JavaProtocolException(field + " is outside " + minimum + ".." + maximum);
        }
        return value;
    }

    private static double coordinate(double value) throws JavaProtocolException {
        if (!Double.isFinite(value) || Math.abs(value) > MAX_COORDINATE) {
            throw new JavaProtocolException("Movement coordinate is non-finite or outside its limit");
        }
        return value;
    }

    private static float rotation(float value) throws JavaProtocolException {
        if (!Float.isFinite(value)) {
            throw new JavaProtocolException("Movement rotation is non-finite");
        }
        return value;
    }

    private static float effectiveChunkRate(float value) {
        if (Float.isNaN(value)) {
            return MINIMUM_CHUNK_RATE;
        }
        return Math.max(MINIMUM_CHUNK_RATE, Math.min(MAXIMUM_CHUNK_RATE, value));
    }

    private static int movementFlags(int value) throws JavaProtocolException {
        if ((value & ~MOVEMENT_FLAGS) != 0) {
            throw new JavaProtocolException("Movement flags contain unknown bits");
        }
        return value;
    }

    private static int inputFlags(int value) throws JavaProtocolException {
        if ((value & ~INPUT_FLAGS) != 0) {
            throw new JavaProtocolException("Player input contains unknown bits");
        }
        return value;
    }
}
