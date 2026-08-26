package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.transport.JavaPacketWriter;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.MAX_IDENTIFIER_CHARACTERS;
import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.MAX_REGISTRIES;
import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.RegistryData;
import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.RegistryEntryRef;
import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.RegistryTag;
import static org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog.RegistryTags;
import static org.endstone.endlinkjava.protocol.latest.Java776Packets.JoinGame;
import static org.endstone.endlinkjava.protocol.latest.Java776Packets.KnownPack;
import static org.endstone.endlinkjava.protocol.latest.Java776Packets.LoginProfile;
import static org.endstone.endlinkjava.protocol.latest.Java776Packets.ProfileProperty;
import static org.endstone.endlinkjava.protocol.latest.Java776Packets.SpawnInfo;
import static org.endstone.endlinkjava.protocol.latest.Java776Packets.TabListEntry;

/** Encodes the bounded clientbound packets needed by the protocol-776 foundation. */
public final class Java776ClientboundEncoder {
    public static final int PROTOCOL_VERSION = 776;
    public static final String MINECRAFT_VERSION = "26.2";
    public static final KnownPack CORE_PACK = new KnownPack("minecraft", "core", "26.2");
    public static final String VANILLA_FEATURE = "minecraft:vanilla";
    public static final String BRAND_CHANNEL = "minecraft:brand";
    public static final String BRAND = "EndlinkJava";

    private static final int MAX_CHANNEL_CHARACTERS = 256;
    private static final int MAX_PLUGIN_PAYLOAD_BYTES = 32_767;
    private static final int MAX_BRAND_CHARACTERS = 128;

    private static final Pattern PROFILE_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    /**
     * The action bits of Player Info Update, one per action in the game's own declaration order:
     * {@code ADD_PLAYER, INITIALIZE_CHAT, UPDATE_GAME_MODE, UPDATE_LISTED, UPDATE_LATENCY,
     * UPDATE_DISPLAY_NAME, UPDATE_LIST_ORDER, UPDATE_HAT}. Eight of them, so the set is one byte.
     */
    private static final int PLAYER_INFO_ADD_PLAYER = 0x01;
    private static final int PLAYER_INFO_UPDATE_LISTED = 0x08;
    private static final int PLAYER_INFO_UPDATE_DISPLAY_NAME = 0x20;

    /** A policy cap on one tab-list packet, far above the players any Endlink backend holds. */
    public static final int MAX_TAB_LIST_ENTRIES = 1024;

    /** A policy cap on one removal packet. */
    public static final int MAX_REMOVED_ENTITIES = 1024;

    private final int maxPacketBytes;

    public Java776ClientboundEncoder(int maxPacketBytes) {
        if (maxPacketBytes < 1) {
            throw new IllegalArgumentException("maxPacketBytes must be positive");
        }
        this.maxPacketBytes = maxPacketBytes;
    }

    public byte[] statusResponse(StatusSnapshot status) throws JavaProtocolException {
        Objects.requireNonNull(status, "status");
        return packet(0x00, output -> output.writeString(statusJson(status), 32_767));
    }

    public byte[] pingResponse(long payload) throws JavaProtocolException {
        return packet(0x01, output -> output.writeLong(payload));
    }

    public byte[] loginDisconnect(String reason) throws JavaProtocolException {
        return packet(0x00, output -> output.writeString(plainTextJson(reason), 32_767));
    }

    public byte[] encryptionRequest(byte[] publicKey, byte[] verifyToken) throws JavaProtocolException {
        Objects.requireNonNull(publicKey, "publicKey");
        Objects.requireNonNull(verifyToken, "verifyToken");
        if (publicKey.length == 0) {
            throw new IllegalArgumentException("publicKey cannot be empty");
        }
        if (verifyToken.length != 4) {
            throw new IllegalArgumentException("verifyToken must contain exactly four bytes");
        }
        return packet(0x01, output -> output
                .writeString("", 20)
                .writeByteArray(publicKey, 2048)
                .writeByteArray(verifyToken, 32)
                .writeBoolean(true));
    }

    public byte[] setCompression(int threshold) throws JavaProtocolException {
        if (threshold < 0) {
            throw new IllegalArgumentException("threshold cannot be negative");
        }
        return packet(0x03, output -> output.writeVarInt(threshold));
    }

    public byte[] loginSuccess(LoginProfile profile) throws JavaProtocolException {
        validateLoginProfile(profile);
        return packet(0x02, output -> {
            output.writeUuid(profile.profileId())
                    .writeString(profile.profileName(), 16)
                    .writeVarInt(profile.properties().size());
            for (ProfileProperty property : profile.properties()) {
                output.writeString(property.name(), 64)
                        .writeString(property.value(), 32_767)
                        .writeBoolean(property.signature() != null);
                if (property.signature() != null) {
                    output.writeString(property.signature(), 32_767);
                }
            }
            output.writeUuid(profile.sessionId());
        });
    }

    public byte[] configurationKeepAlive(long id) throws JavaProtocolException {
        return packet(0x04, output -> output.writeLong(id));
    }

    public byte[] configurationDisconnect(String reason) throws JavaProtocolException {
        return packet(0x02, output -> output.writeBytes(plainTextNbt(reason)));
    }

    public byte[] selectKnownPacks() throws JavaProtocolException {
        List<KnownPack> copy = List.of(CORE_PACK);
        return packet(0x0e, output -> {
            output.writeVarInt(copy.size());
            for (KnownPack pack : copy) {
                output.writeString(pack.namespace(), 128)
                        .writeString(pack.id(), 128)
                        .writeString(pack.version(), 128);
            }
        });
    }

    public byte[] enabledFeatures(List<String> features) throws JavaProtocolException {
        Objects.requireNonNull(features, "features");
        if (features.size() > 1024) {
            throw new IllegalArgumentException("features cannot contain more than 1024 entries");
        }
        List<String> copy = List.copyOf(features);
        if (new HashSet<>(copy).size() != copy.size()) {
            throw new IllegalArgumentException("features cannot contain duplicates");
        }
        if (!copy.contains(VANILLA_FEATURE)) {
            throw new IllegalArgumentException("features must contain minecraft:vanilla");
        }
        return packet(0x0c, output -> {
            output.writeVarInt(copy.size());
            for (String feature : copy) {
                output.writeString(feature, 128);
            }
        });
    }

    /**
     * Configuration Plugin Message ({@code CONFIG-005}, {@code CONFIG-020}). The payload is the rest
     * of the packet and carries no second length prefix.
     */
    public byte[] configurationPluginMessage(String channel, byte[] payload) throws JavaProtocolException {
        Objects.requireNonNull(channel, "channel");
        Objects.requireNonNull(payload, "payload");
        if (channel.isEmpty()) {
            throw new IllegalArgumentException("channel cannot be empty");
        }
        if (payload.length > MAX_PLUGIN_PAYLOAD_BYTES) {
            throw new IllegalArgumentException(
                    "plugin payload exceeds " + MAX_PLUGIN_PAYLOAD_BYTES + " bytes");
        }
        byte[] copy = payload.clone();
        return packet(0x01, output -> output
                .writeString(channel, MAX_CHANNEL_CHARACTERS)
                .writeBytes(copy));
    }

    /** The {@code minecraft:brand} plugin message ({@code CONFIG-021}). */
    public byte[] brandMessage(String brand) throws JavaProtocolException {
        Objects.requireNonNull(brand, "brand");
        JavaPacketWriter payload = new JavaPacketWriter(MAX_BRAND_CHARACTERS * 3 + 8);
        payload.writeString(brand, MAX_BRAND_CHARACTERS);
        return configurationPluginMessage(BRAND_CHANNEL, payload.toByteArray());
    }

    /**
     * One Registry Data packet ({@code CONFIG-016}). Every entry is written with
     * {@code data-present=false}: the client resolves them from the confirmed core pack
     * ({@code CONFIG-017}) and this encoder never invents registry NBT.
     */
    public byte[] registryData(RegistryData registry) throws JavaProtocolException {
        Objects.requireNonNull(registry, "registry");
        List<RegistryEntryRef> entries = registry.entries();
        return packet(0x07, output -> {
            output.writeString(registry.registryId(), MAX_IDENTIFIER_CHARACTERS)
                    .writeVarInt(entries.size());
            for (RegistryEntryRef entry : entries) {
                output.writeString(entry.entryId(), MAX_IDENTIFIER_CHARACTERS).writeBoolean(false);
            }
        });
    }

    /** The single Tags packet covering every tagged registry ({@code CONFIG-019}). */
    public byte[] tags(List<RegistryTags> registries) throws JavaProtocolException {
        Objects.requireNonNull(registries, "registries");
        List<RegistryTags> copy = List.copyOf(registries);
        if (copy.size() > MAX_REGISTRIES) {
            throw new IllegalArgumentException("tags cannot cover more than " + MAX_REGISTRIES + " registries");
        }
        Set<String> unique = new HashSet<>();
        for (RegistryTags group : copy) {
            if (!unique.add(group.registryId())) {
                throw new IllegalArgumentException("tags cover " + group.registryId() + " more than once");
            }
        }
        return packet(0x0d, output -> {
            output.writeVarInt(copy.size());
            for (RegistryTags group : copy) {
                output.writeString(group.registryId(), MAX_IDENTIFIER_CHARACTERS)
                        .writeVarInt(group.tags().size());
                for (RegistryTag tag : group.tags()) {
                    int[] entries = tag.entries();
                    output.writeString(tag.tagId(), MAX_IDENTIFIER_CHARACTERS).writeVarInt(entries.length);
                    for (int entry : entries) {
                        output.writeVarInt(entry);
                    }
                }
            }
        });
    }

    public byte[] finishConfiguration() throws JavaProtocolException {
        return packet(0x03, ignored -> { });
    }

    public byte[] playDisconnect(String reason) throws JavaProtocolException {
        return packet(0x20, output -> output.writeBytes(plainTextNbt(reason)));
    }

    public byte[] playKeepAlive(long id) throws JavaProtocolException {
        return packet(0x2c, output -> output.writeLong(id));
    }

    /** Join Game {@code 0x31} ({@code PLAY-021}, {@code PLAY-022}). */
    public byte[] joinGame(JoinGame join) throws JavaProtocolException {
        Objects.requireNonNull(join, "join");
        SpawnInfo spawn = join.spawnInfo();
        return packet(0x31, output -> {
            output.writeInt(join.entityId())
                    .writeBoolean(join.hardcore())
                    .writeVarInt(join.worlds().size());
            for (String world : join.worlds()) {
                output.writeString(world, MAX_IDENTIFIER_CHARACTERS);
            }
            output.writeVarInt(join.maximumPlayers())
                    .writeVarInt(join.viewDistance())
                    .writeVarInt(join.simulationDistance())
                    .writeBoolean(join.reducedDebugInfo())
                    .writeBoolean(join.enableRespawnScreen())
                    .writeBoolean(join.limitedCrafting())
                    .writeVarInt(spawn.dimensionTypeId())
                    .writeString(spawn.world(), MAX_IDENTIFIER_CHARACTERS)
                    .writeLong(spawn.hashedSeed())
                    .writeByte(spawn.gameMode())
                    .writeByte(spawn.previousGameMode())
                    .writeBoolean(spawn.debug())
                    .writeBoolean(spawn.flat())
                    .writeBoolean(false) // No death location (PLAY-024).
                    .writeVarInt(spawn.portalCooldown())
                    .writeVarInt(spawn.seaLevel())
                    .writeBoolean(join.onlineMode())
                    .writeBoolean(join.enforcesSecureChat());
        });
    }

    /** Difficulty {@code 0x0A} ({@code PLAY-006}). */
    public byte[] changeDifficulty(int difficulty, boolean locked) throws JavaProtocolException {
        if (difficulty < 0 || difficulty > 3) {
            throw new IllegalArgumentException("difficulty is outside 0..3");
        }
        return packet(0x0a, output -> output.writeVarInt(difficulty).writeBoolean(locked));
    }

    /** Change Game State {@code 0x26} ({@code PLAY-010}). */
    public byte[] gameEvent(int reason, float value) throws JavaProtocolException {
        if (reason < 0 || reason > 255) {
            throw new IllegalArgumentException("reason is outside 0..255");
        }
        requireFinite(value, "value");
        return packet(0x26, output -> output.writeVarInt(reason).writeFloat(value));
    }

    /** View Position {@code 0x5E} ({@code PLAY-017}). */
    public byte[] setChunkCacheCenter(int chunkX, int chunkZ) throws JavaProtocolException {
        return packet(0x5e, output -> output.writeVarInt(chunkX).writeVarInt(chunkZ));
    }

    /** View Distance {@code 0x5F} ({@code PLAY-018}). */
    public byte[] setChunkCacheRadius(int chunks) throws JavaProtocolException {
        return packet(0x5f, output -> output.writeVarInt(requireDistance(chunks)));
    }

    /** Simulation Distance {@code 0x6F} ({@code PLAY-019}). */
    public byte[] setSimulationDistance(int chunks) throws JavaProtocolException {
        return packet(0x6f, output -> output.writeVarInt(requireDistance(chunks)));
    }

    /** Chunk Batch Start {@code 0x0C} ({@code PLAY-008}). */
    public byte[] chunkBatchStart() throws JavaProtocolException {
        return packet(0x0c, ignored -> { });
    }

    /** Chunk Batch Finished {@code 0x0B} ({@code PLAY-007}, {@code CHUNK-018}). */
    public byte[] chunkBatchFinished(int batchSize) throws JavaProtocolException {
        if (batchSize < 0) {
            throw new IllegalArgumentException("batchSize cannot be negative");
        }
        return packet(0x0b, output -> output.writeVarInt(batchSize));
    }

    /**
     * Block Update {@code 0x08}.
     *
     * <p>One block, after the column holding it has already been sent. What needs it is the seam
     * between two columns: a stair corner and a fence arm are decided from the blocks around them,
     * and the column on the other side of a chunk boundary is not there yet when the first of the
     * pair is sent. When it arrives, the blocks along that seam are settled and only they are sent
     * again.
     */
    public byte[] blockUpdate(int x, int y, int z, int blockStateId) throws JavaProtocolException {
        if (blockStateId < 0) {
            throw new IllegalArgumentException("blockStateId cannot be negative");
        }
        return packet(0x08, output -> output
                .writeLong(blockPosition(x, y, z))
                .writeVarInt(blockStateId));
    }

    /** Java packs a block position into one long: 26 bits of X, 26 of Z, 12 of Y, in that order. */
    static long blockPosition(int x, int y, int z) {
        return ((long) (x & 0x3ffffff) << 38)
                | ((long) (z & 0x3ffffff) << 12)
                | (y & 0xfff);
    }

    /**
     * System Chat {@code 0x79} ({@code CHAT-008}, {@code CHAT-016}). The MVP routes every message
     * through this packet so it never has to manufacture a signed player-chat chain.
     */
    public byte[] systemChat(String message, boolean overlay) throws JavaProtocolException {
        return packet(0x79, output -> output.writeBytes(plainTextNbt(message)).writeBoolean(overlay));
    }

    /** System chat carrying a styled or translated component rather than one flat string. */
    public byte[] systemChat(Java776Text message, boolean overlay) throws JavaProtocolException {
        byte[] component = message.toNbt();
        return packet(0x79, output -> output.writeBytes(component).writeBoolean(overlay));
    }

    private static int requireDistance(int chunks) {
        if (chunks < 2 || chunks > 32) {
            throw new IllegalArgumentException("distance is outside 2..32 chunks");
        }
        return chunks;
    }

    public byte[] positionAndLook(
            int teleportId,
            double x,
            double y,
            double z,
            double deltaX,
            double deltaY,
            double deltaZ,
            float yaw,
            float pitch,
            int relativeFlags
    ) throws JavaProtocolException {
        if (teleportId < 0) {
            throw new IllegalArgumentException("teleportId cannot be negative");
        }
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(z, "z");
        requireFinite(deltaX, "deltaX");
        requireFinite(deltaY, "deltaY");
        requireFinite(deltaZ, "deltaZ");
        requireFinite(yaw, "yaw");
        requireFinite(pitch, "pitch");
        if ((relativeFlags & ~0x1ff) != 0) {
            throw new IllegalArgumentException("relativeFlags contains unknown bits");
        }
        return packet(0x48, output -> output
                .writeVarInt(teleportId)
                .writeDouble(x)
                .writeDouble(y)
                .writeDouble(z)
                .writeDouble(deltaX)
                .writeDouble(deltaY)
                .writeDouble(deltaZ)
                .writeFloat(yaw)
                .writeFloat(pitch)
                .writeInt(relativeFlags));
    }

    /**
     * Player Info Update {@code 0x46}: the packet that fills the tab list.
     *
     * <p>The action set is one byte, and each selected action's fields are written per entry in that
     * same declaration order. Every entry here is a listed addition with a display name:
     * {@code ADD_PLAYER | UPDATE_LISTED | UPDATE_DISPLAY_NAME}.
     *
     * <p>Every profile is written with no properties at all, which is what makes the other edition's
     * players render with the default skin. A Bedrock skin cannot become a Java one: Java wants a
     * signed property naming a texture Mojang hosts, and Bedrock sends the skin as raw pixels.
     */
    public byte[] playerInfoAdd(List<TabListEntry> entries) throws JavaProtocolException {
        Objects.requireNonNull(entries, "entries");
        List<TabListEntry> copy = List.copyOf(entries);
        if (copy.isEmpty()) {
            throw new IllegalArgumentException("entries cannot be empty");
        }
        if (copy.size() > MAX_TAB_LIST_ENTRIES) {
            throw new IllegalArgumentException(
                    "entries cannot exceed " + MAX_TAB_LIST_ENTRIES + " players");
        }
        Set<UUID> unique = new HashSet<>();
        for (TabListEntry entry : copy) {
            if (!unique.add(entry.playerId())) {
                throw new IllegalArgumentException("entries list " + entry.playerId() + " twice");
            }
        }
        return packet(0x46, output -> {
            output.writeByte(PLAYER_INFO_ADD_PLAYER
                            | PLAYER_INFO_UPDATE_LISTED
                            | PLAYER_INFO_UPDATE_DISPLAY_NAME)
                    .writeVarInt(copy.size());
            for (TabListEntry entry : copy) {
                output.writeUuid(entry.playerId())
                        .writeString(entry.name(), TabListEntry.MAX_NAME_CHARACTERS)
                        .writeVarInt(0)     // No profile properties, so no skin (see above).
                        .writeBoolean(true) // Listed.
                        .writeBoolean(entry.displayName() != null);
                if (entry.displayName() != null) {
                    output.writeBytes(entry.displayName().toNbt());
                }
            }
        });
    }

    /** Player Info Remove {@code 0x45}: a plain collection of the profiles that have left. */
    public byte[] playerInfoRemove(List<UUID> playerIds) throws JavaProtocolException {
        Objects.requireNonNull(playerIds, "playerIds");
        List<UUID> copy = List.copyOf(playerIds);
        if (copy.isEmpty()) {
            throw new IllegalArgumentException("playerIds cannot be empty");
        }
        if (copy.size() > MAX_TAB_LIST_ENTRIES) {
            throw new IllegalArgumentException(
                    "playerIds cannot exceed " + MAX_TAB_LIST_ENTRIES + " players");
        }
        return packet(0x45, output -> {
            output.writeVarInt(copy.size());
            for (UUID playerId : copy) {
                output.writeUuid(playerId);
            }
        });
    }

    /**
     * Add Entity {@code 0x01}: one entity appearing, at rest.
     *
     * <p>The movement vector is {@code Vec3.LP_STREAM_CODEC}, a quantised form new in 26.2 whose
     * whole encoding of a vector shorter than about {@code 3.05e-5} is a single zero byte. A spawn
     * needs nothing more than that: what the entity does next arrives in its own packet.
     *
     * <p>The three rotations are bytes of a turn, not degrees, and a player body's head is turned by
     * {@code rotate_head} afterwards rather than by the head yaw here.
     */
    public byte[] addEntity(
            int entityId,
            UUID entityUuid,
            int entityType,
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            float headYaw,
            int data
    ) throws JavaProtocolException {
        Objects.requireNonNull(entityUuid, "entityUuid");
        requireEntityId(entityId);
        if (entityType < 0) {
            throw new IllegalArgumentException("entityType cannot be negative");
        }
        if (data < 0) {
            throw new IllegalArgumentException("data cannot be negative");
        }
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(z, "z");
        requireFinite(yaw, "yaw");
        requireFinite(pitch, "pitch");
        requireFinite(headYaw, "headYaw");
        return packet(0x01, output -> output
                .writeVarInt(entityId)
                .writeUuid(entityUuid)
                .writeVarInt(entityType)
                .writeDouble(x)
                .writeDouble(y)
                .writeDouble(z)
                .writeByte(0)   // A movement vector of zero, in one byte (see above).
                .writeByte(degreesToTurnByte(pitch))
                .writeByte(degreesToTurnByte(yaw))
                .writeByte(degreesToTurnByte(headYaw))
                .writeVarInt(data));
    }

    /**
     * Entity Position Sync {@code 0x23}: where an entity is now, absolutely.
     *
     * <p>Absolute, so it needs no memory of what was last sent to be correct, unlike the packed
     * relative moves. Rotation here is the body and the pitch; the head follows in
     * {@link #rotateHead(int, float)}.
     */
    public byte[] entityPositionSync(
            int entityId,
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            boolean onGround
    ) throws JavaProtocolException {
        requireEntityId(entityId);
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(z, "z");
        requireFinite(yaw, "yaw");
        requireFinite(pitch, "pitch");
        return packet(0x23, output -> output
                .writeVarInt(entityId)
                .writeDouble(x)
                .writeDouble(y)
                .writeDouble(z)
                .writeDouble(0)     // Delta movement: the position above is the whole truth.
                .writeDouble(0)
                .writeDouble(0)
                .writeFloat(yaw)
                .writeFloat(pitch)
                .writeBoolean(onGround));
    }

    /** Rotate Head {@code 0x53}: which way an entity is looking, as one byte of a turn. */
    public byte[] rotateHead(int entityId, float headYaw) throws JavaProtocolException {
        requireEntityId(entityId);
        requireFinite(headYaw, "headYaw");
        return packet(0x53, output -> output
                .writeVarInt(entityId)
                .writeByte(degreesToTurnByte(headYaw)));
    }

    /** Remove Entities {@code 0x4d}: {@code writeIntIdList}, a count and one varint per entity. */
    public byte[] removeEntities(List<Integer> entityIds) throws JavaProtocolException {
        Objects.requireNonNull(entityIds, "entityIds");
        List<Integer> copy = List.copyOf(entityIds);
        if (copy.isEmpty()) {
            throw new IllegalArgumentException("entityIds cannot be empty");
        }
        if (copy.size() > MAX_REMOVED_ENTITIES) {
            throw new IllegalArgumentException(
                    "entityIds cannot exceed " + MAX_REMOVED_ENTITIES + " entities");
        }
        for (int entityId : copy) {
            requireEntityId(entityId);
        }
        return packet(0x4d, output -> {
            output.writeVarInt(copy.size());
            for (int entityId : copy) {
                output.writeVarInt(entityId);
            }
        });
    }

    /**
     * An angle in degrees as the byte Java carries it in: one turn in 256 steps.
     *
     * <p>The wrap is what makes it safe for any angle at all - a body that has spun past 360 degrees,
     * or one the other edition reports as negative - because the remainder is taken before the cast.
     */
    static int degreesToTurnByte(float degrees) {
        return (int) (long) Math.floor(degrees * 256.0F / 360.0F) & 0xff;
    }

    private static void requireEntityId(int entityId) {
        if (entityId < 0) {
            throw new IllegalArgumentException("entityId cannot be negative");
        }
    }

    private byte[] packet(int packetId, FieldEncoder fields) throws JavaProtocolException {
        JavaPacketWriter output = new JavaPacketWriter(maxPacketBytes);
        output.writeVarInt(packetId);
        fields.write(output);
        return output.toByteArray();
    }

    private static String statusJson(StatusSnapshot status) {
        return "{\"version\":{\"name\":\"" + jsonEscape(MINECRAFT_VERSION)
                + "\",\"protocol\":" + PROTOCOL_VERSION
                + "},\"players\":{\"max\":" + status.maximumPlayers()
                + ",\"online\":" + status.onlinePlayers()
                + "},\"description\":{\"text\":\"" + jsonEscape(status.description())
                + "\"},\"enforcesSecureChat\":false}";
    }

    private static String plainTextJson(String reason) {
        requireReason(reason);
        return "{\"text\":\"" + jsonEscape(reason) + "\"}";
    }

    private static byte[] plainTextNbt(String reason) throws JavaProtocolException {
        requireReason(reason);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(reason.length() + 32);
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeByte(10); // unnamed root compound
            output.writeByte(8);
            output.writeUTF("type");
            output.writeUTF("text");
            output.writeByte(8);
            output.writeUTF("text");
            output.writeUTF(reason);
            output.writeByte(0);
        } catch (IOException exception) {
            throw new JavaProtocolException("Unable to encode plain NBT text component", exception);
        }
        return bytes.toByteArray();
    }

    private static void requireReason(String reason) {
        Objects.requireNonNull(reason, "reason");
        if (reason.length() > 4096 || reason.chars().anyMatch(character -> character == 0)) {
            throw new IllegalArgumentException("reason is too long or contains NUL");
        }
    }

    private static String jsonEscape(String value) {
        StringBuilder escaped = new StringBuilder(value.length() + 16);
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\b' -> escaped.append("\\b");
                case '\f' -> escaped.append("\\f");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (character < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) character));
                    } else {
                        escaped.append(character);
                    }
                }
            }
        }
        return escaped.toString();
    }

    private static void validateLoginProfile(LoginProfile profile) {
        Objects.requireNonNull(profile, "profile");
        if (!PROFILE_NAME.matcher(profile.profileName()).matches()) {
            throw new IllegalArgumentException("profileName has invalid Java account syntax");
        }
        if (profile.properties().size() > 1024) {
            throw new IllegalArgumentException("profile has more than 1024 properties");
        }
        for (ProfileProperty property : profile.properties()) {
            if (property.name().isEmpty() || property.name().length() > 64) {
                throw new IllegalArgumentException("profile property name is invalid");
            }
            if (property.value().length() > 32_767
                    || property.signature() != null && property.signature().length() > 32_767) {
                throw new IllegalArgumentException("profile property value or signature is too long");
            }
        }
    }

    private static void requireFinite(double value, String name) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
    }

    public record StatusSnapshot(String description, int maximumPlayers, int onlinePlayers) {
        public StatusSnapshot {
            Objects.requireNonNull(description, "description");
            if (description.length() > 4096 || description.chars().anyMatch(character -> character == 0)) {
                throw new IllegalArgumentException("description is too long or contains NUL");
            }
            if (maximumPlayers < 0 || onlinePlayers < 0) {
                throw new IllegalArgumentException("player counts cannot be negative");
            }
        }
    }

    @FunctionalInterface
    private interface FieldEncoder {
        void write(JavaPacketWriter output) throws JavaProtocolException;
    }
}
