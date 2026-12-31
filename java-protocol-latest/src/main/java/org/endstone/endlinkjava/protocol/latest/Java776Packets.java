package org.endstone.endlinkjava.protocol.latest;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Typed protocol-776 packets used by the first listener/session implementation. */
public final class Java776Packets {
    private Java776Packets() {
    }

    public interface Serverbound {
    }

    public enum HandshakeIntent {
        STATUS,
        LOGIN
    }

    public record Handshake(
            int protocolVersion,
            String serverAddress,
            int serverPort,
            HandshakeIntent intent
    ) implements Serverbound {
        public Handshake {
            Objects.requireNonNull(serverAddress, "serverAddress");
            Objects.requireNonNull(intent, "intent");
            if (serverAddress.isEmpty() || serverAddress.chars().anyMatch(Character::isISOControl)) {
                throw new IllegalArgumentException("serverAddress is empty or contains a control character");
            }
            if (serverPort < 0 || serverPort > 65_535) {
                throw new IllegalArgumentException("serverPort is outside unsigned-short range");
            }
        }
    }

    public record StatusRequest() implements Serverbound {
    }

    public record PingRequest(long payload) implements Serverbound {
    }

    public record LoginStart(String username, UUID claimedProfileId) implements Serverbound {
        public LoginStart {
            Objects.requireNonNull(username, "username");
            Objects.requireNonNull(claimedProfileId, "claimedProfileId");
        }
    }

    public record EncryptionResponse(byte[] encryptedSharedSecret, byte[] encryptedVerifyToken)
            implements Serverbound {
        public EncryptionResponse {
            encryptedSharedSecret = encryptedSharedSecret.clone();
            encryptedVerifyToken = encryptedVerifyToken.clone();
        }

        @Override
        public byte[] encryptedSharedSecret() {
            return encryptedSharedSecret.clone();
        }

        @Override
        public byte[] encryptedVerifyToken() {
            return encryptedVerifyToken.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof EncryptionResponse response
                    && Arrays.equals(encryptedSharedSecret, response.encryptedSharedSecret)
                    && Arrays.equals(encryptedVerifyToken, response.encryptedVerifyToken);
        }

        @Override
        public int hashCode() {
            return 31 * Arrays.hashCode(encryptedSharedSecret) + Arrays.hashCode(encryptedVerifyToken);
        }
    }

    public record KeyResponse(byte[] publicKey, byte[] signature) implements Serverbound {
        public KeyResponse {
            publicKey = publicKey.clone();
            signature = signature.clone();
        }

        @Override
        public byte[] publicKey() {
            return publicKey.clone();
        }

        @Override
        public byte[] signature() {
            return signature.clone();
        }
    }

    public record OptionsApplied() implements Serverbound {
    }

    public record LoginAcknowledged() implements Serverbound {
    }

    public record ClientSettings(
            String locale,
            int viewDistance,
            int chatMode,
            boolean chatColors,
            int displayedSkinParts,
            int mainHand,
            boolean textFiltering,
            boolean serverListings,
            int particleStatus
    ) implements Serverbound {
        public ClientSettings {
            Objects.requireNonNull(locale, "locale");
        }
    }

    public record KnownPack(String namespace, String id, String version) {
        public KnownPack {
            Objects.requireNonNull(namespace, "namespace");
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(version, "version");
        }
    }

    public record SelectedKnownPacks(List<KnownPack> packs) implements Serverbound {
        public SelectedKnownPacks {
            packs = List.copyOf(packs);
        }
    }

    public record FinishConfiguration() implements Serverbound {
    }

    /**
     * A serverbound plugin message. A vanilla client sends its own {@code minecraft:brand} in both
     * configuration and play, unprompted, so this has to be understood rather than refused.
     */
    public record PluginMessage(String channel, byte[] payload) implements Serverbound {
        public PluginMessage {
            Objects.requireNonNull(channel, "channel");
            payload = payload.clone();
        }

        @Override
        public byte[] payload() {
            return payload.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof PluginMessage value
                    && channel.equals(value.channel)
                    && Arrays.equals(payload, value.payload);
        }

        @Override
        public int hashCode() {
            return 31 * channel.hashCode() + Arrays.hashCode(payload);
        }

        @Override
        public String toString() {
            return "PluginMessage[channel=" + channel + ", payload=" + payload.length + " bytes]";
        }
    }

    /**
     * A post-authentication packet whose identifier is valid for the state but which EndlinkJava does
     * not translate yet. Its body is deliberately left unparsed: the frame is already length-bounded
     * and rate-limited, and refusing every unimplemented packet would disconnect a vanilla client the
     * moment it swings an arm.
     */
    public record SignUpdate(int x, int y, int z, boolean front, List<String> lines) implements Serverbound {
    }

    public record UnhandledPacket(int packetId) implements Serverbound {
    }

    public record ConfigurationAcknowledged() implements Serverbound {
    }

    public record KeepAlive(long id) implements Serverbound {
    }

    public record TeleportConfirm(int teleportId) implements Serverbound {
    }

    public record ChunkBatchReceived(float effectiveChunksPerTick) implements Serverbound {
    }

    public record TickEnd() implements Serverbound {
    }

    public record Position(double x, double y, double z, boolean onGround, boolean horizontalCollision)
            implements Serverbound {
    }

    public record PositionRotation(
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            boolean onGround,
            boolean horizontalCollision
    ) implements Serverbound {
    }

    public record Rotation(float yaw, float pitch, boolean onGround, boolean horizontalCollision)
            implements Serverbound {
    }

    public record MovementStatus(boolean onGround, boolean horizontalCollision) implements Serverbound {
    }

    public record PlayerInput(int flags) implements Serverbound {
    }

    public record MoveVehicle(double x, double y, double z, float yaw, float pitch,
            boolean onGround) implements Serverbound {
    }

    public record PaddleBoat(boolean left, boolean right) implements Serverbound {
    }

    /** Which of the nine hotbar slots the player has selected. */
    public record HeldSlot(int slot) implements Serverbound {
        public HeldSlot {
            if (slot < 0 || slot > 8) {
                throw new IllegalArgumentException("a hotbar slot is 0..8");
            }
        }
    }

    public record PlayerLoaded() implements Serverbound {
    }

    /**
     * The middle mouse button on a block: put what this block is into the hand.
     *
     * <p>Java asks its server for it rather than doing it itself, which is why nothing happened at
     * all while this was undecoded - in creative as much as in survival. The position is the packed
     * long every block position on this wire is; {@code includeData} is the control-click that asks
     * for the block's contents with it.
     */
    public record PickItemFromBlock(int x, int y, int z, boolean includeData) implements Serverbound {
    }

    /** The same on an entity, which names it by the entity id Java gave it. */
    public record PickItemFromEntity(int entityId, boolean includeData) implements Serverbound {
    }

    /**
     * The player toggling their own flight, which is the whole of what this packet says.
     *
     * <p>Java's clientbound Player Abilities carries four bits and its serverbound answer carries
     * the same byte with only one of them meant: the game's own encoder writes
     * {@code flying ? 2 : 0} and reads nothing else back, so a client that is invulnerable and may
     * build still sends {@code 0x02} and nothing more. Asserted against the bytes that encoder
     * writes rather than read off the four bits the other direction has.
     */
    public record PlayerAbilities(boolean flying) implements Serverbound {
    }

    /** Which hand an action was taken with. Java numbers the main hand 0 and the off hand 1. */
    public static final int MAIN_HAND = 0;
    public static final int OFF_HAND = 1;

    /** The arm-swing animation, which is the whole content of the packet. */
    public record Swing(int hand) implements Serverbound {
        public Swing {
            requireHand(hand);
        }
    }

    /**
     * Using the held item on nothing - what starts a bow drawing.
     *
     * <p>The rotation is the client's own at the moment of the press, sent because the server
     * simulates the use from it rather than from the last movement packet.
     */
    public record UseItem(int hand, int sequence, float yaw, float pitch) implements Serverbound {
        public UseItem {
            requireHand(hand);
        }
    }

    /**
     * Using the held item on a block.
     *
     * <p>{@code cursorX/Y/Z} are where on the block's own faces the ray landed, each in {@code 0..1}
     * from the block's corner - the same quantity Bedrock calls the click position, so it crosses
     * unchanged.
     */
    public record UseItemOn(
            int hand,
            int blockX,
            int blockY,
            int blockZ,
            int face,
            float cursorX,
            float cursorY,
            float cursorZ,
            boolean insideBlock,
            boolean hitsWorldBorder,
            int sequence
    ) implements Serverbound {
        public UseItemOn {
            requireHand(hand);
            requireFace(face);
        }
    }

    /**
     * Everything a player does that is neither a movement nor a click on a slot.
     *
     * <p>The order here is the game's own, which is what its numbering means on the wire.
     */
    public enum PlayerActionType {
        START_DESTROY_BLOCK,
        ABORT_DESTROY_BLOCK,
        STOP_DESTROY_BLOCK,
        DROP_ALL_ITEMS,
        DROP_ITEM,
        RELEASE_USE_ITEM,
        SWAP_ITEM_WITH_OFFHAND,
        STAB,
        CANCEL_USE_ITEM
    }

    /** A player action. The block position and face are meaningless for the ones that are not about a block. */
    public record PlayerAction(
            PlayerActionType action,
            int blockX,
            int blockY,
            int blockZ,
            int face,
            int sequence
    ) implements Serverbound {
        public PlayerAction {
            Objects.requireNonNull(action, "action");
            requireFace(face);
        }
    }

    public record ContainerClose(int containerId) implements Serverbound {
    }

    /**
     * The name typed into an anvil, which is a packet of its own and not part of any click.
     *
     * <p>A Java client sends this as the text field changes and draws the renamed result itself,
     * before any server has answered - which is why an anvil appeared to work and handed back the
     * old item: the prediction is local and the name had nowhere to go.
     */
    public record RenameItem(String name) implements Serverbound {
        /** What Java's own anvil menu will accept, and what this refuses beyond. */
        public static final int MAX_NAME_LENGTH = 50;
    }

    /**
     * A button inside a window rather than a slot of it: an enchanting table's three offers, a
     * loom's patterns, a stonecutter's list, a beacon's effects.
     *
     * <p>Java has no other way to say any of those - none of them is a slot and none of them is a
     * click on one - so a window with buttons in it cannot work at all until this is decoded.
     */
    public record ContainerButtonClick(int containerId, int buttonId) implements Serverbound {
    }

    public record SetBeacon(int primary, int secondary) implements Serverbound {
        public static final int NONE = -1;
    }

    public record SelectTrade(int index) implements Serverbound {
    }

    public record EditBook(int slot, java.util.List<String> pages, String title) implements Serverbound {
        public EditBook {
            pages = java.util.List.copyOf(pages);
        }
    }

    /**
     * Hitting something, which 26.2 gives a packet of its own.
     *
     * <p>Older versions carried attacking and interacting in one {@code interact} packet with an
     * action inside it; this one splits them, and the attack carries nothing but who was hit - not
     * even which hand, because only one hand can swing.
     */
    public record Attack(int entityId) implements Serverbound {
    }

    /**
     * Right-clicking something: a name tag on a mob, a villager's trades, a boat.
     *
     * <p>{@code x}, {@code y} and {@code z} are where on the entity the click landed, measured from
     * its own position - the same quantity Bedrock wants, so it crosses unchanged.
     */
    public record Interact(
            int entityId, int hand, float x, float y, float z, boolean usingSecondaryAction)
            implements Serverbound {
        public Interact {
            requireHand(hand);
        }
    }

    /**
     * What the client did with a resource pack it was pushed.
     *
     * <p>It matters for one thing: whether the fonts an operator's pack supplies are there to be
     * drawn with. A client that never loaded the pack must not be sent a component naming one of
     * them - the rows would fall back to its default font and draw on top of each other, which is
     * worse than the one flattened line it would otherwise get.
     *
     * <p>The actions are the game's own numbering, read out of its own enum:
     * {@code SUCCESSFULLY_LOADED} first, then declined, failed, accepted, downloaded, an unusable
     * address, a failed reload and discarded.
     */
    public record ResourcePackStatus(UUID packId, int action) implements Serverbound {
        /** The pack is downloaded, applied and its fonts are live. Nothing else means that. */
        public static final int SUCCESSFULLY_LOADED = 0;
        public static final int DECLINED = 1;
        /** The highest action the game declares, so a number past it is a client saying nonsense. */
        public static final int MAX_ACTION = 7;

        public ResourcePackStatus {
            Objects.requireNonNull(packId, "packId");
        }
    }

    /**
     * The player asking for something the client has no packet of its own for.
     *
     * <p>Only one of its three actions matters here: {@code PERFORM_RESPAWN}, which is the button on
     * the death screen. Nothing brings a dead Java player back without it, and nothing brings a dead
     * Bedrock player back without the request it becomes.
     */
    public record ClientCommand(int action) implements Serverbound {
        /** Pressing respawn on the death screen. */
        public static final int PERFORM_RESPAWN = 0;
        /** Opening the statistics screen, which nothing here answers. */
        public static final int REQUEST_STATS = 1;
    }

    /**
     * The player pressing a button on a dialog.
     *
     * <p>{@code id} is whatever the dialog's button named, so it is the answer itself rather than a
     * reference to one - which is what lets a dialog be shown without keeping anything about it.
     *
     * <p>The payload is where a dialog's input controls put their values, each under its own key.
     */
    public record CustomClickAction(String id, Map<String, Object> answers) implements Serverbound {
        /** {@code ByteBufCodecs.lengthPrefixed(65536)}, which is what the packet's own codec allows. */
        public static final int MAX_PAYLOAD_BYTES = 65_536;

        public CustomClickAction(String id) {
            this(id, Map.of());
        }

        public CustomClickAction {
            Objects.requireNonNull(id, "id");
            answers = Map.copyOf(answers);
        }
    }

    /**
     * What kind of click was made on a slot. Java's own enum, whose {@code id} is what goes on the
     * wire and is not the ordinal - {@code PICKUP} is 0 but the numbering is declared per constant.
     */
    public enum ContainerClickKind {
        PICKUP,
        QUICK_MOVE,
        SWAP,
        CLONE,
        THROW,
        QUICK_CRAFT,
        PICKUP_ALL
    }

    /**
     * One item as the client believes it to be, for the server to check its own view against.
     *
     * <p>It is a <em>hash</em> rather than an item: the identifier and count are real, and each
     * component is named by its registry id beside a hash of its value. Nothing here reconstructs an
     * item from it - it is read so the packet is fully understood, and so a click can be refused
     * rather than misread.
     */
    public record HashedStack(boolean present, int itemId, int count, int addedComponents, int removedComponents) {
        public static final HashedStack EMPTY = new HashedStack(false, 0, 0, 0, 0);
    }

    /** One slot the client expects to change, and what it believes will be in it. */
    public record ChangedSlot(int slot, HashedStack stack) {
        public ChangedSlot {
            Objects.requireNonNull(stack, "stack");
        }
    }

    /** An item the creative inventory put into a slot of the player's own window. */
    public record SetCreativeSlot(int slot, int itemId, int count) implements Serverbound {
    }

    /** A click on a slot of an open window. */
    public record ContainerClick(
            int containerId,
            int stateId,
            int slot,
            int button,
            ContainerClickKind kind,
            List<ChangedSlot> changedSlots,
            HashedStack carried
    ) implements Serverbound {
        public ContainerClick {
            Objects.requireNonNull(kind, "kind");
            changedSlots = List.copyOf(changedSlots);
            Objects.requireNonNull(carried, "carried");
        }
    }

    /**
     * A click on an entry of the recipe book.
     *
     * <p>The client fills in nothing of its own: it names the entry it was shown and waits to be
     * told what the grid now holds. {@code recipeDisplayId} is this side's own numbering out of
     * Recipe Book Add, not the backend's recipe network id, which a Java client never sees.
     *
     * @param useMaxItems whether the player was holding shift, which lays out as many as will fit
     */
    public record PlaceRecipe(int containerId, int recipeDisplayId, boolean useMaxItems)
            implements Serverbound {
    }

    private static void requireHand(int hand) {
        if (hand != MAIN_HAND && hand != OFF_HAND) {
            throw new IllegalArgumentException("a hand is 0 or 1");
        }
    }

    private static void requireFace(int face) {
        if (face < 0 || face > 5) {
            throw new IllegalArgumentException("a block face is 0..5");
        }
    }

    public enum EntityActionType {
        LEAVE_BED,
        START_SPRINTING,
        STOP_SPRINTING,
        START_HORSE_JUMP,
        STOP_HORSE_JUMP,
        OPEN_HORSE_INVENTORY,
        START_ELYTRA_FLIGHT
    }

    public record EntityAction(int entityId, EntityActionType action, int horseJumpBoost)
            implements Serverbound {
        public EntityAction {
            Objects.requireNonNull(action, "action");
        }
    }

    public record ChatAcknowledgment(int offset) implements Serverbound {
    }

    public record UnsignedCommand(String command) implements Serverbound {
        public UnsignedCommand {
            Objects.requireNonNull(command, "command");
        }
    }

    /**
     * The client asking what may be typed next.
     *
     * <p>{@code command} is everything typed so far including the leading slash, and {@code id} is
     * the client's own number for the request: an answer that does not carry it back is thrown
     * away. Bedrock has no packet like it - its client completes from the command list it was sent -
     * so this is answered here rather than passed on to a backend.
     */
    public record CommandSuggestion(int id, String command) implements Serverbound {
        /** {@code ByteBufCodecs.stringUtf8(32500)}, which is what the packet's own codec allows. */
        public static final int MAX_COMMAND_CHARACTERS = 32_500;

        public CommandSuggestion {
            Objects.requireNonNull(command, "command");
        }
    }

    public record ArgumentSignature(String name, byte[] signature) {
        public ArgumentSignature {
            Objects.requireNonNull(name, "name");
            signature = signature.clone();
        }

        @Override
        public byte[] signature() {
            return signature.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof ArgumentSignature value
                    && name.equals(value.name)
                    && Arrays.equals(signature, value.signature);
        }

        @Override
        public int hashCode() {
            return 31 * name.hashCode() + Arrays.hashCode(signature);
        }
    }

    public record SignedCommand(
            String command,
            long timestamp,
            long salt,
            List<ArgumentSignature> argumentSignatures,
            int acknowledgmentOffset,
            byte[] acknowledgmentBits,
            int checksum
    ) implements Serverbound {
        public SignedCommand {
            Objects.requireNonNull(command, "command");
            argumentSignatures = List.copyOf(argumentSignatures);
            acknowledgmentBits = acknowledgmentBits.clone();
        }

        @Override
        public byte[] acknowledgmentBits() {
            return acknowledgmentBits.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof SignedCommand value
                    && command.equals(value.command)
                    && timestamp == value.timestamp
                    && salt == value.salt
                    && argumentSignatures.equals(value.argumentSignatures)
                    && acknowledgmentOffset == value.acknowledgmentOffset
                    && Arrays.equals(acknowledgmentBits, value.acknowledgmentBits)
                    && checksum == value.checksum;
        }

        @Override
        public int hashCode() {
            int result = Objects.hash(
                    command,
                    timestamp,
                    salt,
                    argumentSignatures,
                    acknowledgmentOffset,
                    checksum);
            return 31 * result + Arrays.hashCode(acknowledgmentBits);
        }
    }

    public record ChatMessage(
            String message,
            long timestamp,
            long salt,
            byte[] signature,
            int acknowledgmentOffset,
            byte[] acknowledgmentBits,
            int checksum
    ) implements Serverbound {
        public ChatMessage {
            Objects.requireNonNull(message, "message");
            signature = signature == null ? null : signature.clone();
            acknowledgmentBits = acknowledgmentBits.clone();
        }

        @Override
        public byte[] signature() {
            return signature == null ? null : signature.clone();
        }

        @Override
        public byte[] acknowledgmentBits() {
            return acknowledgmentBits.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof ChatMessage value
                    && message.equals(value.message)
                    && timestamp == value.timestamp
                    && salt == value.salt
                    && Arrays.equals(signature, value.signature)
                    && acknowledgmentOffset == value.acknowledgmentOffset
                    && Arrays.equals(acknowledgmentBits, value.acknowledgmentBits)
                    && checksum == value.checksum;
        }

        @Override
        public int hashCode() {
            int result = Objects.hash(message, timestamp, salt, acknowledgmentOffset, checksum);
            result = 31 * result + Arrays.hashCode(signature);
            return 31 * result + Arrays.hashCode(acknowledgmentBits);
        }
    }

    public record ChatSessionUpdate(
            UUID sessionId,
            long expiresAtEpochMillis,
            byte[] publicKey,
            byte[] signature
    ) implements Serverbound {
        public ChatSessionUpdate {
            Objects.requireNonNull(sessionId, "sessionId");
            publicKey = publicKey.clone();
            signature = signature.clone();
        }

        @Override
        public byte[] publicKey() {
            return publicKey.clone();
        }

        @Override
        public byte[] signature() {
            return signature.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof ChatSessionUpdate value
                    && sessionId.equals(value.sessionId)
                    && expiresAtEpochMillis == value.expiresAtEpochMillis
                    && Arrays.equals(publicKey, value.publicKey)
                    && Arrays.equals(signature, value.signature);
        }

        @Override
        public int hashCode() {
            int result = Objects.hash(sessionId, expiresAtEpochMillis);
            result = 31 * result + Arrays.hashCode(publicKey);
            return 31 * result + Arrays.hashCode(signature);
        }
    }

    public record DecodedServerbound(int packetId, Serverbound packet) {
        public DecodedServerbound {
            Objects.requireNonNull(packet, "packet");
        }
    }

    public record ProfileProperty(String name, String value, String signature) {
        public ProfileProperty {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(value, "value");
        }
    }

    /** Game modes, with {@code -1} meaning "no previous mode" ({@code PLAY-023}). */
    public static final int GAME_MODE_SURVIVAL = 0;
    public static final int GAME_MODE_CREATIVE = 1;
    public static final int GAME_MODE_ADVENTURE = 2;
    public static final int GAME_MODE_SPECTATOR = 3;
    public static final int GAME_MODE_ABSENT = -1;

    /** Change Game State reason that ends the client's terrain-loading screen ({@code PLAY-027}). */
    public static final int GAME_EVENT_LEVEL_CHUNKS_LOADED = 13;

    /**
     * Change Game State reason that puts the player in another game mode, its value the mode's id.
     *
     * <p>Read off the same {@code ClientboundGameEventPacket} the loading-screen event above comes
     * from, by asking the pinned 26.2 server jar for the {@code id} of each of its declared types
     * rather than by counting them: {@code CHANGE_GAME_MODE} is the fourth and is 3, and in the same
     * listing {@code LEVEL_CHUNKS_LOAD_START} is 13, which is what this side already knew and is
     * therefore the cross-check that the numbering being read is the right one.
     *
     * <p>The client does not merely record the mode. It applies that mode's own default abilities to
     * the player it is drawing - creative gets flight and instant building, spectator gets both and
     * invulnerability - so this event alone already changes what the player can do, and any Player
     * Abilities that is meant to refine it has to come after rather than before.
     */
    public static final int GAME_EVENT_CHANGE_GAME_MODE = 3;

    /**
     * The four ability bits Player Abilities carries, in the order the game's own encoder writes
     * them.
     *
     * <p>{@code mayBuild} is deliberately absent: the game's {@code Abilities} holds it and its
     * packet does not write it, which is why an adventure-mode restriction cannot be expressed here
     * and travels as the game mode instead.
     */
    public static final int ABILITY_INVULNERABLE = 0x01;
    public static final int ABILITY_FLYING = 0x02;
    public static final int ABILITY_MAY_FLY = 0x04;
    public static final int ABILITY_INSTABUILD = 0x08;
    /** Every bit the packet defines; anything outside it is refused rather than written. */
    public static final int ABILITY_BITS =
            ABILITY_INVULNERABLE | ABILITY_FLYING | ABILITY_MAY_FLY | ABILITY_INSTABUILD;

    /** What the game itself gives a player who is told nothing else ({@code Abilities}). */
    public static final float DEFAULT_FLYING_SPEED = 0.05f;
    public static final float DEFAULT_WALKING_SPEED = 0.1f;

    /**
     * Where an attribute sits in {@code minecraft:attribute}, which is what Update Attributes
     * writes rather than the attribute's name.
     *
     * <p>The registry is one the game builds for itself - it is not sent in the registry data this
     * side writes at configuration - so a position in it is a fact about the protocol and the same
     * for every client on 776. Both numbers were read by asking the pinned 26.2 server jar for
     * {@code BuiltInRegistries.ATTRIBUTE.getId(...)} and confirmed against the bytes its own
     * {@code ClientboundUpdateAttributesPacket.STREAM_CODEC} wrote for the same attribute, which is
     * also what says the id is written plainly rather than one more than itself.
     *
     * <p>{@code minecraft:max_health} is the hearts. {@code minecraft:scale} is how large the game
     * draws an entity, and is here because it is the same packet rather than because it is the same
     * subject.
     */
    public static final int ATTRIBUTE_MAX_HEALTH = 23;
    public static final int ATTRIBUTE_SCALE = 30;
    public static final int ATTRIBUTE_JUMP_STRENGTH = 19;
    /** {@code minecraft:movement_speed}, which speed and slowness change on a Java client. */
    public static final int ATTRIBUTE_MOVEMENT_SPEED = 26;
    public static final int ATTRIBUTE_MINING_EFFICIENCY = 24;
    public static final int ATTRIBUTE_SNEAKING_SPEED = 31;
    public static final int ATTRIBUTE_SUBMERGED_MINING_SPEED = 34;
    public static final int ATTRIBUTE_WATER_MOVEMENT_EFFICIENCY = 37;
    /** A player's own {@code movement_speed} before anything changes it. */
    public static final double PLAYER_MOVEMENT_SPEED = 0.1;
    /** {@code AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL}, by its ordinal on the wire. */
    public static final int MODIFIER_ADD_MULTIPLIED_TOTAL = 2;

    /** Spawn info carried inside Join Game ({@code PLAY-022}). */
    public record SpawnInfo(
            int dimensionTypeId,
            String world,
            long hashedSeed,
            int gameMode,
            int previousGameMode,
            boolean debug,
            boolean flat,
            int portalCooldown,
            int seaLevel
    ) {
        public SpawnInfo {
            Objects.requireNonNull(world, "world");
            if (dimensionTypeId < 0) {
                throw new IllegalArgumentException("dimensionTypeId cannot be negative");
            }
            if (gameMode < GAME_MODE_SURVIVAL || gameMode > GAME_MODE_SPECTATOR) {
                throw new IllegalArgumentException("gameMode is outside 0..3");
            }
            if (previousGameMode < GAME_MODE_ABSENT || previousGameMode > GAME_MODE_SPECTATOR) {
                throw new IllegalArgumentException("previousGameMode is outside -1..3");
            }
            if (portalCooldown < 0) {
                throw new IllegalArgumentException("portalCooldown cannot be negative");
            }
        }
    }

    /**
     * Join Game ({@code PLAY-021}). Online mode must be true and secure-chat enforcement stays false
     * until the full signature protocol is validated ({@code PLAY-026}, {@code GATE-JAVA-776-008}).
     */
    public record JoinGame(
            int entityId,
            boolean hardcore,
            List<String> worlds,
            int maximumPlayers,
            int viewDistance,
            int simulationDistance,
            boolean reducedDebugInfo,
            boolean enableRespawnScreen,
            boolean limitedCrafting,
            SpawnInfo spawnInfo,
            boolean onlineMode,
            boolean enforcesSecureChat
    ) {
        /** EndlinkJava policy cap, far below the verified 32,767 protocol maximum ({@code PLAY-025}). */
        public static final int MAX_WORLDS = 16;

        public JoinGame {
            worlds = List.copyOf(worlds);
            if (worlds.size() > MAX_WORLDS) {
                throw new IllegalArgumentException("worlds cannot exceed " + MAX_WORLDS + " entries");
            }
            Objects.requireNonNull(spawnInfo, "spawnInfo");
            if (maximumPlayers < 0) {
                throw new IllegalArgumentException("maximumPlayers cannot be negative");
            }
            if (viewDistance < 2 || viewDistance > 32) {
                throw new IllegalArgumentException("viewDistance is outside 2..32");
            }
            if (simulationDistance < 2 || simulationDistance > 32) {
                throw new IllegalArgumentException("simulationDistance is outside 2..32");
            }
            if (!onlineMode) {
                throw new IllegalArgumentException("EndlinkJava is always online mode");
            }
            if (enforcesSecureChat) {
                throw new IllegalArgumentException("secure chat enforcement is not implemented");
            }
        }
    }

    /**
     * One tab-list entry: as much of a Java game profile as a Bedrock player list carries.
     *
     * <p>{@code name} is the profile name, which Java caps at sixteen characters and uses as an
     * identity rather than as a label. {@code displayName} is what the tab list actually draws and is
     * null for an entry that is drawn by its profile name alone - which is what lets a Bedrock
     * gamertag keep its spaces and its colours while the profile name beside it stays legal.
     */
    public record TabListEntry(UUID playerId, String name, Java776Text displayName,
                               List<ProfileProperty> properties) {
        /** {@code ByteBufCodecs.PLAYER_NAME} is a UTF string capped at sixteen characters. */
        public static final int MAX_NAME_CHARACTERS = 16;

        public TabListEntry {
            Objects.requireNonNull(playerId, "playerId");
            Objects.requireNonNull(name, "name");
            if (name.isEmpty() || name.length() > MAX_NAME_CHARACTERS) {
                throw new IllegalArgumentException(
                        "name is empty or longer than " + MAX_NAME_CHARACTERS + " characters");
            }
            if (name.chars().anyMatch(Character::isISOControl)) {
                throw new IllegalArgumentException("name contains a control character");
            }
            properties = List.copyOf(Objects.requireNonNull(properties, "properties"));
            if (properties.size() > MAX_PROPERTIES) {
                throw new IllegalArgumentException("more than " + MAX_PROPERTIES + " profile properties");
            }
        }

        /** A profile carries a handful of properties; the only one that matters is its skin. */
        public static final int MAX_PROPERTIES = 16;

        public TabListEntry(UUID playerId, String name, Java776Text displayName) {
            this(playerId, name, displayName, List.of());
        }

        public TabListEntry(UUID playerId, String name) {
            this(playerId, name, null);
        }

        /** The same entry wearing {@code skin}: a Java player's own signed {@code textures}. */
        public TabListEntry withProperties(List<ProfileProperty> skin) {
            return new TabListEntry(playerId, name, displayName, skin);
        }
    }

    public record LoginProfile(
            UUID profileId,
            String profileName,
            List<ProfileProperty> properties,
            UUID sessionId
    ) {
        public LoginProfile {
            Objects.requireNonNull(profileId, "profileId");
            Objects.requireNonNull(profileName, "profileName");
            properties = List.copyOf(properties);
            Objects.requireNonNull(sessionId, "sessionId");
        }
    }
}
