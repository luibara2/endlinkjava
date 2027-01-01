package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.transport.JavaConnectionPhase;
import org.endstone.endlinkjava.transport.JavaPacketWriter;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
    /** The whole vanilla clock registry is two entries; the bound is for a backend, not for us. */
    private static final int MAX_WORLD_CLOCKS = 64;
    /** A Java player inventory is 46 slots and the largest vanilla container is well inside this. */
    public static final int MAX_CONTAINER_SLOTS = 256;
    /** Java's own hard ceiling on a stack, which a backend value is clamped to rather than trusted. */
    public static final int MAX_ITEM_COUNT = 99;

    private final int maxPacketBytes;

    /**
     * The release this connection's client speaks. 776 until the handshake says otherwise, which is
     * also the only thing a status ping or a refused login is ever written in.
     */
    private volatile JavaWireVersion wire = JavaWireVersion.V776;

    public Java776ClientboundEncoder(int maxPacketBytes) {
        if (maxPacketBytes < 1) {
            throw new IllegalArgumentException("maxPacketBytes must be positive");
        }
        this.maxPacketBytes = maxPacketBytes;
    }

    /**
     * Speaks {@code version} from the next packet on. Set once the handshake has named the client's
     * protocol, before anything that depends on it is written.
     */
    public void useWire(JavaWireVersion version) {
        wire = Objects.requireNonNull(version, "version");
    }

    private volatile boolean packContent = true;

    public void usePackContent(boolean available) {
        packContent = available;
    }

    private boolean drawable(String identifier) {
        return identifier != null && (packContent || identifier.startsWith("minecraft:"));
    }

    /** The release this connection speaks. */
    public JavaWireVersion wire() {
        return wire;
    }

    public byte[] statusResponse(StatusSnapshot status) throws JavaProtocolException {
        Objects.requireNonNull(status, "status");
        return packet(JavaConnectionPhase.STATUS, 0x00, output -> output.writeString(statusJson(status), 32_767));
    }

    public byte[] pingResponse(long payload) throws JavaProtocolException {
        return packet(JavaConnectionPhase.STATUS, 0x01, output -> output.writeLong(payload));
    }

    public byte[] loginDisconnect(String reason) throws JavaProtocolException {
        return packet(JavaConnectionPhase.LOGIN, 0x00, output -> output.writeString(plainTextJson(reason), 32_767));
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
        return packet(JavaConnectionPhase.LOGIN, 0x01, output -> output
                .writeString("", 20)
                .writeByteArray(publicKey, 2048)
                .writeByteArray(verifyToken, 32)
                .writeBoolean(true));
    }

    public static final int OPTION_ENCRYPTION = 0x01;
    public static final int OPTION_COMPRESSION = 0x02;

    public byte[] keyRequest(long salt, String serverName, byte[] publicKey) throws JavaProtocolException {
        return named(JavaConnectionPhase.LOGIN, "minecraft:key", output -> output
                .writeLong(salt)
                .writeString(serverName, 20)
                .writeByteArray(publicKey, 128)
                .writeBoolean(true));
    }

    public byte[] applyOptions(int options) throws JavaProtocolException {
        return named(JavaConnectionPhase.LOGIN, "minecraft:apply_options", output -> output.writeByte(options));
    }

    private byte[] named(JavaConnectionPhase phase, String name, FieldEncoder fields) throws JavaProtocolException {
        JavaPacketWriter output = new JavaPacketWriter(maxPacketBytes);
        output.writeVarInt(wire.clientboundId(phase, name));
        fields.write(output);
        return output.toByteArray();
    }

    public byte[] setCompression(int threshold) throws JavaProtocolException {
        if (threshold < 0) {
            throw new IllegalArgumentException("threshold cannot be negative");
        }
        if (wire.atLeast(JavaWireVersion.PROTOCOL_778)) {
            return named(JavaConnectionPhase.LOGIN, "minecraft:setup_compression",
                    output -> output.writeVarInt(threshold));
        }
        return packet(JavaConnectionPhase.LOGIN, 0x03, output -> output.writeVarInt(threshold));
    }

    public byte[] loginSuccess(LoginProfile profile) throws JavaProtocolException {
        validateLoginProfile(profile);
        return packet(JavaConnectionPhase.LOGIN, 0x02, output -> {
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
            if (wire.atLeast(JavaWireVersion.PROTOCOL_778)) {
                output.writeByte(OPTION_COMPRESSION);
            }
        });
    }

    public byte[] configurationKeepAlive(long id) throws JavaProtocolException {
        return packet(JavaConnectionPhase.CONFIGURATION, 0x04, output -> output.writeLong(id));
    }

    public byte[] configurationDisconnect(String reason) throws JavaProtocolException {
        return packet(JavaConnectionPhase.CONFIGURATION, 0x02, output -> output.writeBytes(plainTextNbt(reason)));
    }

    public byte[] selectKnownPacks() throws JavaProtocolException {
        List<KnownPack> copy = List.of(wire.corePack());
        return packet(JavaConnectionPhase.CONFIGURATION, 0x0e, output -> {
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
        return packet(JavaConnectionPhase.CONFIGURATION, 0x0c, output -> {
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
        return packet(JavaConnectionPhase.CONFIGURATION, 0x01, output -> output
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
        return packet(JavaConnectionPhase.CONFIGURATION, 0x07, output -> {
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
        return packet(JavaConnectionPhase.CONFIGURATION, 0x0d, output -> {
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
        return packet(JavaConnectionPhase.CONFIGURATION, 0x03, ignored -> { });
    }

    public byte[] configurationDisconnect(Java776Text reason) throws JavaProtocolException {
        byte[] text = reason.toNbt();
        return packet(JavaConnectionPhase.CONFIGURATION, 0x02, output -> output.writeBytes(text));
    }

    public byte[] playDisconnect(Java776Text reason) throws JavaProtocolException {
        byte[] text = reason.toNbt();
        return packet(JavaConnectionPhase.PLAY, 0x20, output -> output.writeBytes(text));
    }

    public byte[] playDisconnect(String reason) throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x20, output -> output.writeBytes(plainTextNbt(reason)));
    }

    public byte[] playKeepAlive(long id) throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x2c, output -> output.writeLong(id));
    }

    /** Join Game {@code 0x31} ({@code PLAY-021}, {@code PLAY-022}). */
    public byte[] joinGame(JoinGame join) throws JavaProtocolException {
        Objects.requireNonNull(join, "join");
        SpawnInfo spawn = join.spawnInfo();
        return packet(JavaConnectionPhase.PLAY, 0x31, output -> {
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
                    .writeVarInt(wire.map("minecraft:dimension_type", spawn.dimensionTypeId()))
                    .writeString(spawn.world(), MAX_IDENTIFIER_CHARACTERS);
            writeWorldKind(output, spawn);
            output.writeBoolean(false) // No death location (PLAY-024).
                    .writeVarInt(spawn.portalCooldown())
                    .writeVarInt(spawn.seaLevel())
                    .writeBoolean(join.onlineMode())
                    .writeBoolean(join.enforcesSecureChat());
        });
    }

    /**
     * Respawn {@code 0x52}: puts the player in another world, or in this one again.
     *
     * <p>It carries exactly the spawn block Join Game carries and a byte saying what survives. The
     * client tears its whole level down and builds a new one from it, which is what makes this the
     * packet a backend switch needs: the terrain, the entities and the block entities of the world
     * being left all go with it, and nothing has to be unsent one packet at a time.
     *
     * <p>The client then waits on a loading screen for the chunk it is standing in, exactly as it
     * does after Join Game, so the same {@code LEVEL_CHUNKS_LOADED} event has to follow.
     *
     * @param dataToKeep {@link #KEEP_ALL_DATA} for a world change, zero for a death
     */
    public byte[] respawn(SpawnInfo spawn, int dataToKeep) throws JavaProtocolException {
        Objects.requireNonNull(spawn, "spawn");
        if ((dataToKeep & ~KEEP_ALL_DATA) != 0) {
            throw new IllegalArgumentException("dataToKeep contains unknown bits");
        }
        return packet(JavaConnectionPhase.PLAY, 0x52, output -> {
            output.writeVarInt(wire.map("minecraft:dimension_type", spawn.dimensionTypeId()))
                    .writeString(spawn.world(), MAX_IDENTIFIER_CHARACTERS);
            writeWorldKind(output, spawn);
            output.writeBoolean(false)            // No death location.
                    .writeVarInt(spawn.portalCooldown())
                    .writeVarInt(spawn.seaLevel())
                    .writeByte(dataToKeep);
        });
    }

    private void writeWorldKind(JavaPacketWriter output, SpawnInfo spawn) throws JavaProtocolException {
        boolean older = !wire.atLeast(JavaWireVersion.PROTOCOL_778);
        if (older) {
            output.writeLong(spawn.hashedSeed());
        }
        writeGameModes(output, spawn);
        if (older) {
            output.writeBoolean(spawn.debug());
        }
        output.writeBoolean(spawn.flat());
    }

    /**
     * The game mode and the one before it, which is the only part of the spawn block that changed
     * shape at 26.3.
     *
     * <p>26.2 writes both as a byte, the previous one as {@code -1} for none. 26.3 writes the mode
     * through {@code GameType.STREAM_CODEC}, an id-mapped VarInt that is the same byte for every mode
     * there is, and the previous one through {@code GameType.OPTIONAL_STREAM_CODEC}, which is
     * {@code ByteBufCodecs.OPTIONAL_VAR_INT}: zero for none and the mode plus one otherwise. So a
     * player with no previous mode is {@code ff} on one and {@code 00} on the other, and every
     * other value is one higher. Read out of both pinned client jars.
     */
    private void writeGameModes(JavaPacketWriter output, SpawnInfo spawn) throws JavaProtocolException {
        if (!wire.atLeast(JavaWireVersion.PROTOCOL_777)) {
            output.writeByte(spawn.gameMode()).writeByte(spawn.previousGameMode());
            return;
        }
        output.writeVarInt(spawn.gameMode())
                .writeVarInt(spawn.previousGameMode() < 0 ? 0 : spawn.previousGameMode() + 1);
    }

    /** {@code ClientboundRespawnPacket.KEEP_ATTRIBUTE_MODIFIERS}. */
    public static final int KEEP_ATTRIBUTE_MODIFIERS = 0x01;
    /** {@code ClientboundRespawnPacket.KEEP_ENTITY_DATA}. */
    public static final int KEEP_ENTITY_DATA = 0x02;
    /**
     * Everything a world change keeps, which is what a Bedrock backend switch means.
     *
     * <p>A death respawn is the other caller and keeps nothing; this is not that.
     */
    public static final int KEEP_ALL_DATA = KEEP_ATTRIBUTE_MODIFIERS | KEEP_ENTITY_DATA;

    /** Difficulty {@code 0x0A} ({@code PLAY-006}). */
    public byte[] changeDifficulty(int difficulty, boolean locked) throws JavaProtocolException {
        if (difficulty < 0 || difficulty > 3) {
            throw new IllegalArgumentException("difficulty is outside 0..3");
        }
        return packet(JavaConnectionPhase.PLAY, 0x0a, output -> output.writeVarInt(difficulty).writeBoolean(locked));
    }

    /**
     * Change Game State {@code 0x26} ({@code PLAY-010}): one reason, and a float that means whatever
     * that reason says it means.
     *
     * <p><b>The reason is one unsigned byte, not a VarInt.</b> Every reason the game declares is
     * below thirteen, so the two are the same bytes for all of them and this was a VarInt here
     * without ever being wrong; asking the pinned jar to encode a reason of 200 writes {@code c8}
     * where a VarInt would have written {@code c8 01}, so the bound this already had was a range it
     * could not really encode.
     */
    public byte[] gameEvent(int reason, float value) throws JavaProtocolException {
        if (reason < 0 || reason > 255) {
            throw new IllegalArgumentException("reason is outside 0..255");
        }
        requireFinite(value, "value");
        return packet(JavaConnectionPhase.PLAY, 0x26, output -> output.writeByte(reason).writeFloat(value));
    }

    /**
     * Player Abilities {@code 0x40}: what the player may do, and how fast they do it.
     *
     * <p>One byte of flags and two plain big-endian floats, which is what the game's own encoder
     * writes. The first float is the flying speed and the second is the walking speed the client
     * also draws its field of view from, so a server that changes it changes both at once.
     *
     * <p>The two editions happen to agree on the numbers: an untouched player flies at {@code 0.05}
     * and walks at {@code 0.1} on both, so neither speed is scaled on the way across.
     *
     * <p>{@code mayBuild} has no bit here. The game holds one and its packet does not write it, so a
     * player who may not build is told so by their game mode and by nothing else.
     */
    public byte[] playerAbilities(int flags, float flyingSpeed, float walkingSpeed)
            throws JavaProtocolException {
        if ((flags & ~Java776Packets.ABILITY_BITS) != 0) {
            throw new IllegalArgumentException("flags contains a bit Player Abilities has no field for");
        }
        requireFinite(flyingSpeed, "flyingSpeed");
        requireFinite(walkingSpeed, "walkingSpeed");
        if (flyingSpeed < 0 || walkingSpeed < 0) {
            throw new IllegalArgumentException("a speed cannot be negative");
        }
        return packet(JavaConnectionPhase.PLAY, 0x40, output -> output
                .writeByte(flags)
                .writeFloat(flyingSpeed)
                .writeFloat(walkingSpeed));
    }

    public byte[] levelEvent(int type, int x, int y, int z, int data, boolean global)
            throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x2e, output -> output
                .writeInt(type)
                .writeLong(blockPosition(x, y, z))
                .writeInt(data)
                .writeBoolean(global));
    }

    public byte[] blockBreakEffect(int x, int y, int z, int blockStateId) throws JavaProtocolException {
        return levelEvent(LEVEL_EVENT_DESTROY_BLOCK, x, y, z, wire.blockState(blockStateId), false);
    }

    public static final int LEVEL_EVENT_DESTROY_BLOCK = 2001;

    public byte[] blockDestruction(int breakerId, int x, int y, int z, int stage)
            throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x05, output -> output
                .writeVarInt(breakerId)
                .writeLong(blockPosition(x, y, z))
                .writeByte(stage));
    }

    private static final int PARTICLE_RANDOMIZATION_DEFAULT = 0;

    public byte[] levelParticles(Particle particle, double x, double y, double z,
            float spreadX, float spreadY, float spreadZ, float speed, int count)
            throws JavaProtocolException {
        Java776ParticleTypes.Type type = Java776ParticleTypes.byName(particle.name());
        if (type == null) {
            throw new IllegalArgumentException("unknown particle " + particle.name());
        }
        if (particle.name().equals("item_snowball") && wire.atLeast(JavaWireVersion.PROTOCOL_778)) {
            type = Java776ParticleTypes.byName("item");
        }
        int typeId = wire.map("minecraft:particle_type", type.id());
        if (typeId < 0) {
            throw new IllegalArgumentException("particle " + particle.name() + " does not exist in protocol "
                    + wire.protocol());
        }
        FieldEncoder option = particleOption(particle, type);
        return packet(JavaConnectionPhase.PLAY, 0x2f, output -> {
            if (wire.atLeast(JavaWireVersion.PROTOCOL_777)) {
                output.writeVarInt(typeId);
                option.write(output);
                output.writeBoolean(false)
                        .writeBoolean(false)
                        .writeDouble(x)
                        .writeDouble(y)
                        .writeDouble(z)
                        .writeFloat(spreadX)
                        .writeFloat(spreadY)
                        .writeFloat(spreadZ)
                        .writeFloat(speed)
                        .writeFloat(speed)
                        .writeFloat(speed)
                        .writeVarInt(count)
                        .writeVarInt(PARTICLE_RANDOMIZATION_DEFAULT);
                return;
            }
            output.writeBoolean(false)
                    .writeBoolean(false)
                    .writeDouble(x)
                    .writeDouble(y)
                    .writeDouble(z)
                    .writeFloat(spreadX)
                    .writeFloat(spreadY)
                    .writeFloat(spreadZ)
                    .writeFloat(speed)
                    .writeInt(count)
                    .writeVarInt(typeId);
            option.write(output);
        });
    }

    private FieldEncoder particleOption(Particle particle, Java776ParticleTypes.Type type) {
        return switch (particle.name()) {
            case "block", "block_marker", "falling_dust", "dust_pillar", "block_crumble" ->
                    output -> output.writeVarInt(wire.blockState(particle.argument()));
            case "dust", "effect", "instant_effect" ->
                    output -> output.writeInt(particle.argument()).writeFloat(particle.amount());
            case "entity_effect", "tinted_leaves", "flash" -> output -> output.writeInt(particle.argument());
            case "dragon_breath", "sculk_charge" -> output -> output.writeFloat(particle.amount());
            case "shriek" -> output -> output.writeVarInt(particle.argument());
            case "item" -> output -> writeParticleItem(output, particle.argument());
            case "bubble_column_up", "current_down" -> wire.atLeast(JavaWireVersion.PROTOCOL_778)
                    ? output -> output.writeFloat(0.5F)
                    : output -> { };
            case "item_snowball" -> wire.atLeast(JavaWireVersion.PROTOCOL_778)
                    ? output -> writeParticleItem(output, SNOWBALL_ITEM)
                    : output -> { };
            default -> {
                if (type.options()) {
                    throw new IllegalArgumentException("unsupported particle options " + particle.name());
                }
                yield output -> { };
            }
        };
    }

    private static final int SNOWBALL_ITEM = 1044;

    private void writeParticleItem(JavaPacketWriter output, int itemId) throws JavaProtocolException {
        output.writeVarInt(wire.item(itemId)).writeVarInt(1).writeVarInt(0).writeVarInt(0);
    }

    public record Particle(String name, int argument, float amount) {
        public static Particle of(String name) {
            return new Particle(name, 0, 1F);
        }
    }

    public byte[] stopSound(String soundId, int source) throws JavaProtocolException {
        if (source > MAX_SOUND_SOURCE) {
            throw new IllegalArgumentException("source is outside 0.." + MAX_SOUND_SOURCE);
        }
        int flags = (source >= 0 ? 1 : 0) | (soundId != null ? 2 : 0);
        return packet(JavaConnectionPhase.PLAY, 0x77, output -> {
            output.writeByte(flags);
            if (source >= 0) {
                output.writeVarInt(source);
            }
            if (soundId != null) {
                output.writeString(soundId, MAX_IDENTIFIER_CHARACTERS);
            }
        });
    }

    /** View Position {@code 0x5E} ({@code PLAY-017}). */
    public byte[] setChunkCacheCenter(int chunkX, int chunkZ) throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x5e, output -> output.writeVarInt(chunkX).writeVarInt(chunkZ));
    }

    /** View Distance {@code 0x5F} ({@code PLAY-018}). */
    public byte[] setChunkCacheRadius(int chunks) throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x5f, output -> output.writeVarInt(requireDistance(chunks)));
    }

    public byte[] forgetLevelChunk(int chunkX, int chunkZ) throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x25,
                output -> output.writeLong((long) chunkZ << 32 | chunkX & 0xFFFFFFFFL));
    }

    /** Simulation Distance {@code 0x6F} ({@code PLAY-019}). */
    public byte[] setSimulationDistance(int chunks) throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x6f, output -> output.writeVarInt(requireDistance(chunks)));
    }

    /** Chunk Batch Start {@code 0x0C} ({@code PLAY-008}). */
    public byte[] chunkBatchStart() throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x0c, ignored -> { });
    }

    /** Chunk Batch Finished {@code 0x0B} ({@code PLAY-007}, {@code CHUNK-018}). */
    public byte[] chunkBatchFinished(int batchSize) throws JavaProtocolException {
        if (batchSize < 0) {
            throw new IllegalArgumentException("batchSize cannot be negative");
        }
        return packet(JavaConnectionPhase.PLAY, 0x0b, output -> output.writeVarInt(batchSize));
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
        return packet(JavaConnectionPhase.PLAY, 0x08, output -> output
                .writeLong(blockPosition(x, y, z))
                .writeVarInt(wire.blockState(blockStateId)));
    }

    public byte[] sectionBlocksUpdate(int sectionX, int sectionY, int sectionZ,
            java.util.Map<Integer, Integer> blocks) throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x54, output -> {
            output.writeLong((sectionX & 0x3FFFFFL) << 42 | (sectionZ & 0x3FFFFFL) << 20
                    | sectionY & 0xFFFFFL);
            output.writeVarInt(blocks.size());
            for (java.util.Map.Entry<Integer, Integer> block : blocks.entrySet()) {
                output.writeVarLong((long) wire.blockState(block.getValue()) << 12 | block.getKey());
            }
        });
    }

    public byte[] blockEntityData(int x, int y, int z, int typeId, byte[] nbt) throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x06, output -> output
                .writeLong(blockPosition(x, y, z))
                .writeVarInt(wire.blockEntityType(typeId))
                .writeBytes(nbt));
    }

    public byte[] blockEvent(int x, int y, int z, int action, int parameter) throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x07, output -> output
                .writeLong(blockPosition(x, y, z))
                .writeByte(action)
                .writeByte(parameter)
                .writeVarInt(0));
    }

    public byte[] openSignEditor(int x, int y, int z, boolean front) throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x3c, output -> output
                .writeLong(blockPosition(x, y, z))
                .writeBoolean(front));
    }

    /**
     * Block Changed Ack {@code 0x04}: the answer to a sequence the client attached to an interaction.
     *
     * <p>A Java client predicts the result of every block interaction locally and holds that
     * prediction until the server answers the sequence it sent with it. Nothing else unblocks it, so
     * a translation that never answers leaves the client stuck after its very first click - which
     * looks exactly like the click having been ignored.
     */
    public byte[] blockChangedAck(int sequence) throws JavaProtocolException {
        if (sequence < 0) {
            throw new IllegalArgumentException("sequence cannot be negative");
        }
        return packet(JavaConnectionPhase.PLAY, 0x04, output -> output.writeVarInt(sequence));
    }

    /**
     * Open Screen {@code 0x3b}: puts a window in front of the player.
     *
     * <p>Used for one thing here, and it is not a chest: a Bedrock form is a list of choices with no
     * Java packet behind it, and a chest window is the only screen Java has whose contents a server
     * decides outright. So the form's buttons become its slots.
     *
     * @param menuType the index of a {@code minecraft:menu} entry: {@code generic_9x1} is 0 and each
     *                 further row is one more, up to {@code generic_9x6} at 5
     */
    public byte[] mountScreenOpen(int containerId, int columns, int entityId) throws JavaProtocolException {
        if (containerId <= 0 || columns < 0) {
            throw new IllegalArgumentException("a mount screen needs a container and columns");
        }
        return packet(JavaConnectionPhase.PLAY, 0x29, output -> output
                .writeVarInt(containerId)
                .writeVarInt(columns)
                .writeInt(entityId));
    }

    public byte[] openScreen(int containerId, int menuType, Java776Text title)
            throws JavaProtocolException {
        if (containerId <= 0) {
            // Zero is the player's own window, which is always open and is never opened.
            throw new IllegalArgumentException("a container id is positive");
        }
        if (menuType < 0) {
            throw new IllegalArgumentException("menuType cannot be negative");
        }
        byte[] component = title.toNbt();
        return packet(JavaConnectionPhase.PLAY, 0x3b, output -> output
                .writeVarInt(containerId)
                .writeVarInt(wire.map("minecraft:menu", menuType))
                .writeBytes(component));
    }

    /** How long an objective's or an entry's name may be, which is a Java string bound, not a rule. */
    public static final int MAX_SCOREBOARD_NAME_CHARACTERS = 32_767;

    /** Set Objective {@code 0x6a}, method 0: declares an objective and what it is called. */
    public static final int OBJECTIVE_ADD = 0;
    /** Set Objective {@code 0x6a}, method 1: takes the objective away, and carries nothing else. */
    public static final int OBJECTIVE_REMOVE = 1;
    /** Set Objective {@code 0x6a}, method 2: the same fields as an add, for one already declared. */
    public static final int OBJECTIVE_CHANGE = 2;

    /** {@code ObjectiveCriteria.RenderType.INTEGER}, the only one a Bedrock objective can mean. */
    private static final int RENDER_TYPE_INTEGER = 0;

    /**
     * {@code minecraft:fixed} in the number-format registry, whose id the wire carries.
     *
     * <p>A fixed format is a component written where the number would go, which is what lets the
     * score a Java client is <em>told</em> - the one it sorts the sidebar by - differ from the one
     * it draws. The other edition sorts by its own rule and Java always sorts descending, so the
     * two only agree when this side is free to choose the sort key.
     */
    private static final int NUMBER_FORMAT_FIXED = 2;

    /**
     * Set Objective {@code 0x6a}: declares, renames or removes one objective.
     *
     * <p>The name is the objective's identity and never drawn; {@code displayName} is what the
     * sidebar puts at its top. A removal carries neither the name nor the render type, which is why
     * the component is only read for the two methods that have one.
     */
    public byte[] setObjective(String objectiveName, int method, Java776Text displayName)
            throws JavaProtocolException {
        Objects.requireNonNull(objectiveName, "objectiveName");
        if (method != OBJECTIVE_ADD && method != OBJECTIVE_REMOVE && method != OBJECTIVE_CHANGE) {
            throw new IllegalArgumentException("method is not one of add, remove or change");
        }
        if (method != OBJECTIVE_REMOVE) {
            Objects.requireNonNull(displayName, "displayName");
        }
        byte[] component = method == OBJECTIVE_REMOVE ? null : displayName.toNbt();
        return packet(JavaConnectionPhase.PLAY, 0x6a, output -> {
            output.writeString(objectiveName, MAX_SCOREBOARD_NAME_CHARACTERS).writeByte(method);
            if (component != null) {
                output.writeBytes(component)
                        .writeVarInt(RENDER_TYPE_INTEGER)
                        .writeBoolean(false);   // no number format for the objective as a whole
            }
        });
    }

    /**
     * Set Display Objective {@code 0x62}: puts an objective in one of the three places it can show.
     *
     * @param slot {@code DisplaySlot}: 0 is the tab list, 1 the sidebar, 2 under the name
     */
    public byte[] setDisplayObjective(int slot, String objectiveName) throws JavaProtocolException {
        Objects.requireNonNull(objectiveName, "objectiveName");
        if (slot < 0 || slot > MAX_DISPLAY_SLOT) {
            throw new IllegalArgumentException("slot is not a display slot");
        }
        return packet(JavaConnectionPhase.PLAY, 0x62, output -> output
                .writeVarInt(slot)
                .writeString(objectiveName, MAX_SCOREBOARD_NAME_CHARACTERS));
    }

    /** The last {@code DisplaySlot}, {@code TEAM_WHITE}; the first three are the ones that matter. */
    private static final int MAX_DISPLAY_SLOT = 18;

    /**
     * Set Score {@code 0x6e}: one line of an objective.
     *
     * <p>Three separable things ride here. {@code owner} is the line's identity - a player's name
     * where the score belongs to a player, and otherwise any string, because it is never drawn when
     * a display component is given. {@code value} is what the client sorts by. {@code display} and
     * {@code drawnValue} are what it draws in the two halves of the line.
     *
     * @param drawnValue the number to draw where {@code value} would otherwise appear, or null to
     *                   draw {@code value} itself
     */
    public byte[] setScore(
            String owner,
            String objectiveName,
            int value,
            Java776Text display,
            Java776Text drawnValue
    ) throws JavaProtocolException {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(objectiveName, "objectiveName");
        byte[] displayComponent = display == null ? null : display.toNbt();
        byte[] valueComponent = drawnValue == null ? null : drawnValue.toNbt();
        return packet(JavaConnectionPhase.PLAY, 0x6e, output -> {
            output.writeString(owner, MAX_SCOREBOARD_NAME_CHARACTERS)
                    .writeString(objectiveName, MAX_SCOREBOARD_NAME_CHARACTERS)
                    .writeVarInt(value)
                    .writeBoolean(displayComponent != null);
            if (displayComponent != null) {
                output.writeBytes(displayComponent);
            }
            output.writeBoolean(valueComponent != null);
            if (valueComponent != null) {
                output.writeVarInt(NUMBER_FORMAT_FIXED).writeBytes(valueComponent);
            }
        });
    }

    /**
     * Reset Score {@code 0x4f}: takes one line away, from one objective or from all of them.
     *
     * @param objectiveName the objective to take it from, or null for every objective at once
     */
    public byte[] resetScore(String owner, String objectiveName) throws JavaProtocolException {
        Objects.requireNonNull(owner, "owner");
        return packet(JavaConnectionPhase.PLAY, 0x4f, output -> {
            output.writeString(owner, MAX_SCOREBOARD_NAME_CHARACTERS)
                    .writeBoolean(objectiveName != null);
            if (objectiveName != null) {
                output.writeString(objectiveName, MAX_SCOREBOARD_NAME_CHARACTERS);
            }
        });
    }

    /** Container Close {@code 0x11}: takes the window away again. */
    public byte[] containerClose(int containerId) throws JavaProtocolException {
        if (containerId < 0) {
            throw new IllegalArgumentException("containerId cannot be negative");
        }
        return packet(JavaConnectionPhase.PLAY, 0x11, output -> output.writeVarInt(containerId));
    }

    public byte[] setDefaultSpawnPosition(String dimension, int x, int y, int z, float yaw, float pitch)
            throws JavaProtocolException {
        Objects.requireNonNull(dimension, "dimension");
        return packet(JavaConnectionPhase.PLAY, 0x61, output -> output
                .writeString(dimension, MAX_IDENTIFIER_CHARACTERS)
                .writeLong(blockPosition(x, y, z))
                .writeFloat(yaw)
                .writeFloat(pitch));
    }

    public byte[] cooldown(String group, int ticks) throws JavaProtocolException {
        Objects.requireNonNull(group, "group");
        return packet(JavaConnectionPhase.PLAY, 0x16, output -> output
                .writeString(group, MAX_IDENTIFIER_CHARACTERS)
                .writeVarInt(Math.max(0, ticks)));
    }

    /**
     * Sound {@code 0x75}: one sound, at a place in the world.
     *
     * <p>The sound is written <em>inline</em> rather than as a registry index, which is the whole
     * reason this needs no generated sound table. A {@code Holder} is a varint of {@code id + 1} for
     * something in the registry, or a zero followed by the thing itself - and for a sound event the
     * thing itself is its name and an optional fixed range. Naming it costs a few bytes over an index
     * and saves an entire generated artifact, its provenance manifest and its regeneration.
     *
     * <p>The position is fixed-point in eighths of a block, which is
     * {@code ClientboundSoundPacket.LOCATION_ACCURACY}.
     *
     * @param source the {@code SoundSource} ordinal: 0 master, 4 blocks, 7 players, 10 ui
     * @param seed   picks between the variants a sound has; a sound with one variant ignores it
     */
    public byte[] sound(
            String soundId,
            int source,
            double x,
            double y,
            double z,
            float volume,
            float pitch,
            long seed
    ) throws JavaProtocolException {
        Objects.requireNonNull(soundId, "soundId");
        if (source < 0 || source > MAX_SOUND_SOURCE) {
            throw new IllegalArgumentException("source is outside 0.." + MAX_SOUND_SOURCE);
        }
        if (!Float.isFinite(volume) || !Float.isFinite(pitch)) {
            throw new IllegalArgumentException("volume and pitch must be finite");
        }
        return packet(JavaConnectionPhase.PLAY, 0x75, output -> output
                .writeVarInt(0)
                .writeString(soundId, MAX_IDENTIFIER_CHARACTERS)
                .writeBoolean(false)
                .writeVarInt(source)
                .writeInt(soundPosition(x))
                .writeInt(soundPosition(y))
                .writeInt(soundPosition(z))
                .writeFloat(volume)
                .writeFloat(pitch)
                .writeLong(seed));
    }

    /** {@code SoundSource.UI}, the last of the eleven a sound may belong to. */
    private static final int MAX_SOUND_SOURCE = 10;
    /** A sound's name is a resource identifier, which is bounded like any other. */
    private static final int MAX_IDENTIFIER_CHARACTERS = 256;
    /** Eighths of a block: {@code ClientboundSoundPacket.LOCATION_ACCURACY}. */
    private static final double SOUND_POSITION_ACCURACY = 8.0;

    private static int soundPosition(double coordinate) {
        double scaled = coordinate * SOUND_POSITION_ACCURACY;
        if (!Double.isFinite(scaled)) {
            return 0;
        }
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, Math.floor(scaled)));
    }

    /**
     * Show Dialog {@code 0x8c}: puts a question in front of the player.
     *
     * <p>The dialog is written inline rather than named out of the dialog registry - a zero where the
     * registry index would be, then the whole thing as NBT. That is what lets a proxy with no
     * datapack of its own ask anything at all; see {@link Java776Dialog}.
     */
    public byte[] showDialog(byte[] dialogNbt) throws JavaProtocolException {
        Objects.requireNonNull(dialogNbt, "dialogNbt");
        return packet(JavaConnectionPhase.PLAY, 0x8c, output -> output.writeVarInt(0).writeBytes(dialogNbt));
    }

    /** Clear Dialog {@code 0x8b}: takes the question away again, and carries nothing. */
    public byte[] clearDialog() throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x8b, output -> {
        });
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
        return packet(JavaConnectionPhase.PLAY, 0x79, output -> output.writeBytes(plainTextNbt(message)).writeBoolean(overlay));
    }

    /** System chat carrying a styled or translated component rather than one flat string. */
    public byte[] systemChat(Java776Text message, boolean overlay) throws JavaProtocolException {
        byte[] component = overlay ? message.toNbt() : message.toNbtWithLinks();
        return packet(JavaConnectionPhase.PLAY, 0x79, output -> output.writeBytes(component).writeBoolean(overlay));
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
        return packet(JavaConnectionPhase.PLAY, 0x48, output -> output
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
     * <p>A profile's properties are its skin. A Java client draws another player's skin only when
     * Mojang signed the {@code textures} property naming it ({@code SkinManager} drops an unsigned
     * one for anyone but the local player), so only a Java player's own property - which Mojang's
     * session server handed over, signed, when they logged in - can be written here. A Bedrock
     * player sends raw pixels that nobody has signed, and is written with none, which draws the
     * default skin.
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
        return packet(JavaConnectionPhase.PLAY, 0x46, output -> {
            output.writeByte(PLAYER_INFO_ADD_PLAYER
                            | PLAYER_INFO_UPDATE_LISTED
                            | PLAYER_INFO_UPDATE_DISPLAY_NAME)
                    .writeVarInt(copy.size());
            for (TabListEntry entry : copy) {
                output.writeUuid(entry.playerId())
                        .writeString(entry.name(), TabListEntry.MAX_NAME_CHARACTERS)
                        .writeVarInt(entry.properties().size());
                for (ProfileProperty property : entry.properties()) {
                    output.writeString(property.name(), 64)
                            .writeString(property.value(), 32_767)
                            .writeBoolean(property.signature() != null);
                    if (property.signature() != null) {
                        output.writeString(property.signature(), MAX_PROPERTY_SIGNATURE);
                    }
                }
                output.writeBoolean(true) // Listed.
                        .writeBoolean(entry.displayName() != null);
                if (entry.displayName() != null) {
                    output.writeBytes(entry.displayName().toNbt());
                }
            }
        });
    }

    /** {@code ByteBufCodecs.GAME_PROFILE_PROPERTIES} reads a signature of at most this many characters. */
    private static final int MAX_PROPERTY_SIGNATURE = 1_024;

    /**
     * Set Equipment {@code 0x66}: what an entity holds and wears, which is what other players see of it.
     *
     * <p>A list of (slot, item) where the slot is {@code EquipmentSlot}'s ordinal and its top bit says
     * another entry follows - so the last entry is the one without it. An empty slot is an item of
     * count zero, which is how a sword put away is taken out of a hand.
     */
    public byte[] setEquipment(int entityId, List<Equipment> equipment) throws JavaProtocolException {
        requireEntityId(entityId);
        List<Equipment> copy = List.copyOf(Objects.requireNonNull(equipment, "equipment"));
        if (copy.isEmpty() || copy.size() > EQUIPMENT_SLOTS) {
            throw new IllegalArgumentException("equipment must name 1.." + EQUIPMENT_SLOTS + " slots");
        }
        return packet(JavaConnectionPhase.PLAY, 0x66, output -> {
            output.writeVarInt(entityId);
            for (int index = 0; index < copy.size(); index++) {
                Equipment entry = copy.get(index);
                boolean more = index < copy.size() - 1;
                output.writeByte(more ? entry.slot() | 0x80 : entry.slot());
                writeItem(output, entry.item());
            }
        });
    }

    /** {@code EquipmentSlot}: main hand, off hand, feet, legs, chest, head, body, saddle. */
    public static final int EQUIPMENT_MAIN_HAND = 0;
    public static final int EQUIPMENT_OFF_HAND = 1;
    public static final int EQUIPMENT_FEET = 2;
    public static final int EQUIPMENT_LEGS = 3;
    public static final int EQUIPMENT_CHEST = 4;
    public static final int EQUIPMENT_HEAD = 5;
    public static final int EQUIPMENT_BODY = 6;
    public static final int EQUIPMENT_SLOTS = 8;

    /** One slot of {@link #setEquipment}; a null item is the slot emptied. */
    public record Equipment(int slot, ItemStack item) {
        public Equipment {
            if (slot < 0 || slot >= EQUIPMENT_SLOTS) {
                throw new IllegalArgumentException("slot must be 0.." + (EQUIPMENT_SLOTS - 1));
            }
        }
    }

    /**
     * Animate {@code 0x02}: an entity swinging an arm, waking, or struck critically. A VarInt entity
     * and one unsigned byte of {@code ANIMATE_*}.
     */
    public byte[] animate(int entityId, int action) throws JavaProtocolException {
        requireEntityId(entityId);
        if (action != ANIMATE_SWING_MAIN_HAND && action != ANIMATE_WAKE_UP
                && action != ANIMATE_SWING_OFF_HAND && action != ANIMATE_CRITICAL_HIT
                && action != ANIMATE_MAGIC_CRITICAL_HIT) {
            throw new IllegalArgumentException("unknown animation " + action);
        }
        if (wire.atLeast(JavaWireVersion.PROTOCOL_777)) {
            return animate777(entityId, action);
        }
        return packet(JavaConnectionPhase.PLAY, 0x02, output -> output
                .writeVarInt(entityId)
                .writeByte(action));
    }

    private static final int ANIMATE_777_WAKE_UP = 0;
    private static final int ANIMATE_777_CRITICAL_HIT = 1;
    private static final int ANIMATE_777_MAGIC_CRITICAL_HIT = 2;
    private static final int MAIN_HAND = 0;
    private static final int OFF_HAND = 1;
    private static final int SWING_WHACK = 1;
    private static final int SWING_TICKS = 6;

    private byte[] animate777(int entityId, int action) throws JavaProtocolException {
        if (action == ANIMATE_SWING_MAIN_HAND || action == ANIMATE_SWING_OFF_HAND) {
            JavaPacketWriter output = new JavaPacketWriter(maxPacketBytes);
            output.writeVarInt(wire.clientboundId(JavaConnectionPhase.PLAY, "minecraft:swing_animation"))
                    .writeVarInt(entityId)
                    .writeVarInt(action == ANIMATE_SWING_MAIN_HAND ? MAIN_HAND : OFF_HAND)
                    .writeVarInt(SWING_WHACK)
                    .writeVarInt(SWING_TICKS);
            return output.toByteArray();
        }
        int renumbered = switch (action) {
            case ANIMATE_WAKE_UP -> ANIMATE_777_WAKE_UP;
            case ANIMATE_CRITICAL_HIT -> ANIMATE_777_CRITICAL_HIT;
            default -> ANIMATE_777_MAGIC_CRITICAL_HIT;
        };
        return packet(JavaConnectionPhase.PLAY, 0x02, output -> output
                .writeVarInt(entityId)
                .writeByte(renumbered));
    }

    /** {@code ClientboundAnimatePacket}'s own constants. One is not used: it has no animation. */
    public static final int ANIMATE_SWING_MAIN_HAND = 0;
    public static final int ANIMATE_WAKE_UP = 2;
    public static final int ANIMATE_SWING_OFF_HAND = 3;
    public static final int ANIMATE_CRITICAL_HIT = 4;
    public static final int ANIMATE_MAGIC_CRITICAL_HIT = 5;

    /**
     * Set Entity Motion {@code 0x65}: an entity thrown - knocked back, launched, shot - in blocks a
     * tick, which is the unit on both editions. A VarInt entity and the velocity as
     * {@code Vec3.LP_STREAM_CODEC}; see {@link #writeLowPrecisionVector}.
     */
    public byte[] entityMotion(int entityId, double velocityX, double velocityY, double velocityZ)
            throws JavaProtocolException {
        requireEntityId(entityId);
        return packet(JavaConnectionPhase.PLAY, 0x65, output -> {
            output.writeVarInt(entityId);
            writeLowPrecisionVector(output, velocityX, velocityY, velocityZ);
        });
    }

    /**
     * Java's low-precision vector, written the way the game's own {@code LpVec3.write} writes it.
     *
     * <p>A vector whose largest component is under {@code 3.05e-5} is one zero byte. Otherwise the
     * scale is that component rounded up; its low two bits sit in bits 0-1, bit 2 says the rest of
     * it follows as a VarInt, and each component, as a fraction of the scale mapped onto 0..32766,
     * takes fifteen bits at 3, 18 and 33. The 48 bits go out as two bytes, low byte first, and then
     * a big-endian int - the mirror of what {@code Java776ServerboundDecoder} reads.
     */
    static void writeLowPrecisionVector(JavaPacketWriter output, double x, double y, double z)
            throws JavaProtocolException {
        double sx = sanitizeLowPrecision(x);
        double sy = sanitizeLowPrecision(y);
        double sz = sanitizeLowPrecision(z);
        double largest = Math.max(Math.abs(sx), Math.max(Math.abs(sy), Math.abs(sz)));
        if (largest < LOW_PRECISION_ZERO) {
            output.writeByte(0);
            return;
        }
        long scale = (long) Math.ceil(largest);
        boolean continued = (scale & 3L) != scale;
        long word = (continued ? (scale & 3L) | 4L : scale)
                | packLowPrecision(sx / scale) << 3
                | packLowPrecision(sy / scale) << 18
                | packLowPrecision(sz / scale) << 33;
        output.writeByte((int) (word & 0xFF))
                .writeByte((int) ((word >> 8) & 0xFF))
                .writeInt((int) (word >> 16));
        if (continued) {
            output.writeVarInt((int) (scale >> 2));
        }
    }

    /** Below this the game writes the vector as nothing: {@code LpVec3}'s own threshold. */
    private static final double LOW_PRECISION_ZERO = 3.051944088384301E-5;
    /** The game clamps each component to this before packing. */
    private static final double LOW_PRECISION_LIMIT = 1.7179869183E10;

    private static double sanitizeLowPrecision(double value) {
        return Double.isNaN(value) ? 0.0 : Math.max(-LOW_PRECISION_LIMIT, Math.min(LOW_PRECISION_LIMIT, value));
    }

    private static long packLowPrecision(double fraction) {
        return Math.round((fraction * 0.5 + 0.5) * 32_766.0);
    }

    /**
     * Player Info Update {@code 0x46}, display names only: what a tab-list entry draws when only
     * the drawn name changed - a backend renaming a player rewrites the entry, and the profile
     * name beside it stays whatever it already was.
     *
     * <p>Each entry is the uuid and then, because only {@code PLAYER_INFO_UPDATE_DISPLAY_NAME}
     * is set, the optional display name: a boolean and, when present, the chat component as NBT.
     */
    public byte[] playerInfoUpdateDisplayNames(List<TabListEntry> entries) throws JavaProtocolException {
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
        return packet(JavaConnectionPhase.PLAY, 0x46, output -> {
            output.writeByte(PLAYER_INFO_UPDATE_DISPLAY_NAME)
                    .writeVarInt(copy.size());
            for (TabListEntry entry : copy) {
                output.writeUuid(entry.playerId())
                        .writeBoolean(entry.displayName() != null);
                if (entry.displayName() != null) {
                    output.writeBytes(entry.displayName().toNbt());
                }
            }
        });
    }

    /** Set Player Team {@code 0x6D} methods. */
    private static final int TEAM_CREATE = 0;
    private static final int TEAM_REMOVE = 1;
    private static final int TEAM_UPDATE = 2;
    private static final int TEAM_ADD_PLAYERS = 3;
    private static final int TEAM_REMOVE_PLAYERS = 4;

    /** {@code String(16)} caps a team name, and the member list a Java team may name at once. */
    private static final int MAX_TEAM_NAME_CHARACTERS = 16;
    private static final int MAX_TEAM_PLAYERS = 64;

    /**
     * Set Player Team {@code 0x6D}, creating a team: its rules, its prefix and suffix, and the
     * players in it.
     *
     * <p>A Java client draws a player's name tag as the team's prefix, the player's profile name
     * and the team's suffix - the display name from the tab list is not drawn above a player's
     * head - so this is what carries a backend's name tag over the head. The member list names
     * profile names, not uuids.
     */
    public byte[] createTeam(String teamName, Java776Text prefix, Java776Text suffix,
            List<String> players) throws JavaProtocolException {
        return teamPacket(teamName, TEAM_CREATE, prefix, suffix, players, -1);
    }

    public byte[] createTeam(String teamName, Java776Text prefix, Java776Text suffix,
            List<String> players, int colour) throws JavaProtocolException {
        return teamPacket(teamName, TEAM_CREATE, prefix, suffix, players, colour);
    }

    public byte[] updateTeam(String teamName, Java776Text prefix, Java776Text suffix, int colour)
            throws JavaProtocolException {
        return teamPacket(teamName, TEAM_UPDATE, prefix, suffix, null, colour);
    }

    /** Set Player Team {@code 0x6D}, updating a team's prefix and suffix. */
    public byte[] updateTeam(String teamName, Java776Text prefix, Java776Text suffix)
            throws JavaProtocolException {
        return teamPacket(teamName, TEAM_UPDATE, prefix, suffix, null, -1);
    }

    /** Set Player Team {@code 0x6D}, removing a team altogether. */
    public byte[] removeTeam(String teamName) throws JavaProtocolException {
        return teamPacket(teamName, TEAM_REMOVE, null, null, null, -1);
    }

    /** Set Player Team {@code 0x6D}, adding players to a team by profile name. */
    public byte[] teamAddPlayers(String teamName, List<String> players) throws JavaProtocolException {
        return teamPacket(teamName, TEAM_ADD_PLAYERS, null, null, players, -1);
    }

    /** Set Player Team {@code 0x6D}, taking players out of a team by profile name. */
    public byte[] teamRemovePlayers(String teamName, List<String> players) throws JavaProtocolException {
        return teamPacket(teamName, TEAM_REMOVE_PLAYERS, null, null, players, -1);
    }

    private byte[] teamPacket(String teamName, int method, Java776Text prefix, Java776Text suffix,
            List<String> players, int colour) throws JavaProtocolException {
        Objects.requireNonNull(teamName, "teamName");
        if (teamName.isEmpty() || teamName.length() > MAX_TEAM_NAME_CHARACTERS) {
            throw new IllegalArgumentException(
                    "teamName is empty or longer than " + MAX_TEAM_NAME_CHARACTERS + " characters");
        }
        List<String> members = players == null ? null : List.copyOf(players);
        if (members != null) {
            if (members.isEmpty() || members.size() > MAX_TEAM_PLAYERS) {
                throw new IllegalArgumentException(
                        "players must name 1.." + MAX_TEAM_PLAYERS + " members");
            }
            for (String member : members) {
                Objects.requireNonNull(member, "member");
                if (member.isEmpty() || member.length() > MAX_TEAM_NAME_CHARACTERS) {
                    throw new IllegalArgumentException("a member name is empty or too long");
                }
            }
        }
        byte[] prefixNbt = prefix == null ? null : prefix.toNbt();
        byte[] suffixNbt = suffix == null ? null : suffix.toNbt();
        byte[] displayNbt = Java776Text.literal("").toNbt();
        return packet(JavaConnectionPhase.PLAY, 0x6D, output -> {
            output.writeString(teamName, MAX_TEAM_NAME_CHARACTERS).writeByte(method);
            if (method == TEAM_CREATE || method == TEAM_UPDATE) {
                output.writeBytes(displayNbt)
                        .writeBytes(prefixNbt)
                        .writeBytes(suffixNbt)
                        .writeVarInt(0)                           // name tag visibility: always
                        .writeVarInt(1)                           // collision rule: never
                        .writeBoolean(colour >= 0);
                if (colour >= 0) {
                    output.writeVarInt(colour);
                }
                output.writeByte(0);
            }
            if (method == TEAM_CREATE || method == TEAM_ADD_PLAYERS || method == TEAM_REMOVE_PLAYERS) {
                output.writeVarInt(members.size());
                for (String member : members) {
                    output.writeString(member, MAX_TEAM_NAME_CHARACTERS);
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
        return packet(JavaConnectionPhase.PLAY, 0x45, output -> {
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
        return packet(JavaConnectionPhase.PLAY, 0x01, output -> output
                .writeVarInt(entityId)
                .writeUuid(entityUuid)
                .writeVarInt(wire.entityType(entityType))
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
        return entityPositionSync(entityId, x, y, z, yaw, pitch, yaw, onGround);
    }

    public byte[] entityPositionSync(
            int entityId,
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            float headYaw,
            boolean onGround
    ) throws JavaProtocolException {
        requireEntityId(entityId);
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(z, "z");
        requireFinite(yaw, "yaw");
        requireFinite(pitch, "pitch");
        requireFinite(headYaw, "headYaw");
        if (wire.atLeast(JavaWireVersion.PROTOCOL_777)) {
            // 26.3 replaced the position and delta pair with a PositionPath: a type - LINEAR is 0,
            // an id-mapped VarInt - and for a linear path only where it ends. The delta is gone from
            // this packet altogether, and yaw and pitch follow as before. Read out of
            // ClientboundEntityPositionSyncPacket and PositionPath in the pinned 26.3 client.
            return packet(JavaConnectionPhase.PLAY, 0x23, output -> {
                output.writeVarInt(entityId)
                    .writeVarInt(POSITION_PATH_LINEAR)
                    .writeDouble(x)
                    .writeDouble(y)
                    .writeDouble(z)
                    .writeFloat(yaw)
                    .writeFloat(pitch);
                if (wire.atLeast(JavaWireVersion.PROTOCOL_778)) {
                    output.writeFloat(headYaw);
                }
                output.writeBoolean(onGround);
            });
        }
        return packet(JavaConnectionPhase.PLAY, 0x23, output -> output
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

    /** {@code PositionPath.Type.LINEAR}: straight to one end position. */
    private static final int POSITION_PATH_LINEAR = 0;

    /** Rotate Head {@code 0x53}: which way an entity is looking, as one byte of a turn. */
    public byte[] setPassengers(int vehicleId, int[] passengerIds) throws JavaProtocolException {
        requireEntityId(vehicleId);
        int[] riders = passengerIds.clone();
        return packet(JavaConnectionPhase.PLAY, 0x6b, output -> {
            output.writeVarInt(vehicleId).writeVarInt(riders.length);
            for (int rider : riders) {
                output.writeVarInt(rider);
            }
        });
    }

    public byte[] setEntityLink(int leashedId, int holderId) throws JavaProtocolException {
        requireEntityId(leashedId);
        return packet(JavaConnectionPhase.PLAY, 0x64, output -> output
                .writeInt(leashedId)
                .writeInt(holderId));
    }

    public byte[] moveVehicle(double x, double y, double z, float yaw, float pitch)
            throws JavaProtocolException {
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(z, "z");
        requireFinite(yaw, "yaw");
        requireFinite(pitch, "pitch");
        return packet(JavaConnectionPhase.PLAY, 0x39, output -> output
                .writeDouble(x)
                .writeDouble(y)
                .writeDouble(z)
                .writeFloat(yaw)
                .writeFloat(pitch));
    }

    public byte[] waypoint(int operation, UUID id, int color, int x, int y, int z) throws JavaProtocolException {
        Objects.requireNonNull(id, "id");
        if (operation < 0 || operation > 2) {
            throw new IllegalArgumentException("operation");
        }
        return packet(JavaConnectionPhase.PLAY, 0x8a, output -> {
            output.writeVarInt(operation).writeBoolean(true).writeUuid(id)
                    .writeString("minecraft:default", 32767)
                    .writeBoolean(color >= 0);
            if (color >= 0) {
                output.writeByte(color >> 16 & 0xff).writeByte(color >> 8 & 0xff).writeByte(color & 0xff);
            }
            output.writeVarInt(1).writeVarInt(x).writeVarInt(y).writeVarInt(z);
        });
    }

    public byte[] entityBaby(int entityId, int index, boolean baby) throws JavaProtocolException {
        requireEntityId(entityId);
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> {
            output.writeVarInt(entityId);
            writeBooleanField(output, index, baby);
            output.writeByte(END_OF_ENTITY_DATA);
        });
    }

    public byte[] entityFields(int entityId, List<EntityField> fields) throws JavaProtocolException {
        requireEntityId(entityId);
        List<EntityField> copy = List.copyOf(fields);
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> {
            output.writeVarInt(entityId);
            for (EntityField field : copy) {
                output.writeByte(field.index()).writeVarInt(field.kind().serializer());
                switch (field.kind()) {
                    case BYTE, BOOLEAN -> output.writeByte(field.number() & 0xff);
                    case LONG -> output.writeVarLong(field.values()[0]);
                    case OPTIONAL_BLOCK_STATE ->
                            output.writeVarInt(field.number() == 0 ? 0 : wire.blockState(field.number()));
                    case VILLAGER_DATA -> {
                        for (long value : field.values()) {
                            output.writeVarInt((int) value);
                        }
                    }
                    default -> output.writeVarInt(field.kind().registry() == null
                            ? field.number() : wire.map(field.kind().registry(), field.number()));
                }
            }
            output.writeByte(END_OF_ENTITY_DATA);
        });
    }

    public byte[] rotateHead(int entityId, float headYaw) throws JavaProtocolException {
        requireEntityId(entityId);
        requireFinite(headYaw, "headYaw");
        return packet(JavaConnectionPhase.PLAY, 0x53, output -> output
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
        return packet(JavaConnectionPhase.PLAY, 0x4d, output -> {
            output.writeVarInt(copy.size());
            for (int entityId : copy) {
                output.writeVarInt(entityId);
            }
        });
    }

    /**
     * Set Time {@code 0x71}: the world clocks, which is how a Java client is told what hour it is.
     *
     * <p>This is not the old {@code (gameTime, dayTime, doDaylightCycle)} packet. 26.2 replaced it
     * with a map of named clocks, each carrying its own total ticks and the <em>rate</em> it runs
     * at, and a client that is never sent one runs its own clock forward from zero - which is why a
     * Java player who joined an always-day server watched night fall anyway.
     *
     * <p>A rate of zero is a stopped clock, which is exactly what an always-day server has, and it
     * is the only thing that makes the Java client hold the hour it was given.
     *
     * <pre>
     * long    game time
     * varint  clock count
     * per clock:
     *   varint   the clock's index in minecraft:world_clock, written as it is
     *   varlong  total ticks
     *   float    partial tick
     *   float    rate
     * </pre>
     *
     * <p><b>The clock index is written as it is, not with one added to it</b> - the same fact as the
     * item id in {@link #writeItem}, and the same mistake was made twice. {@code WorldClock.STREAM_CODEC}
     * is {@code ByteBufCodecs.holderRegistry}, which writes the plain id. Adding one silently names the
     * <em>next</em> clock in the registry: the overworld's stopped clock arrived as the End's, the
     * overworld's own kept running, and the sky went on to night exactly as before.
     */
    public byte[] setTime(long gameTime, List<WorldClock> clocks) throws JavaProtocolException {
        Objects.requireNonNull(clocks, "clocks");
        List<WorldClock> copy = List.copyOf(clocks);
        if (copy.size() > MAX_WORLD_CLOCKS) {
            throw new IllegalArgumentException("clocks cannot exceed " + MAX_WORLD_CLOCKS);
        }
        return packet(JavaConnectionPhase.PLAY, 0x71, output -> {
            output.writeLong(gameTime);
            output.writeVarInt(copy.size());
            for (WorldClock clock : copy) {
                output.writeVarInt(wire.map("minecraft:world_clock", clock.registryIndex()))
                        .writeVarLong(clock.totalTicks())
                        .writeFloat(clock.partialTick())
                        .writeFloat(clock.rate());
            }
        });
    }

    /** One world clock in {@link #setTime(long, List)}. A rate of zero is a stopped clock. */
    public record WorldClock(int registryIndex, long totalTicks, float partialTick, float rate) {
        public WorldClock {
            if (registryIndex < 0) {
                throw new IllegalArgumentException("registryIndex cannot be negative");
            }
            if (totalTicks < 0) {
                throw new IllegalArgumentException("totalTicks cannot be negative");
            }
            if (!Float.isFinite(partialTick) || !Float.isFinite(rate)) {
                throw new IllegalArgumentException("a clock rate must be finite");
            }
        }
    }

    /**
     * Container Set Content {@code 0x12}: every slot of one container at once.
     *
     * <p>Container zero is the player's own inventory and is always open, which is what makes this
     * the packet that fills the hotbar as well as the four rows above it.
     */
    public byte[] containerSetContent(int containerId, int stateId, List<ItemStack> items,
            ItemStack carried) throws JavaProtocolException {
        Objects.requireNonNull(items, "items");
        // Not List.copyOf: an empty slot is a null, and a window is mostly empty slots.
        List<ItemStack> copy = Collections.unmodifiableList(new ArrayList<>(items));
        if (containerId < 0 || stateId < 0) {
            throw new IllegalArgumentException("a container id and state id cannot be negative");
        }
        if (copy.size() > MAX_CONTAINER_SLOTS) {
            throw new IllegalArgumentException("items cannot exceed " + MAX_CONTAINER_SLOTS + " slots");
        }
        return packet(JavaConnectionPhase.PLAY, 0x12, output -> {
            output.writeVarInt(containerId).writeVarInt(stateId).writeVarInt(copy.size());
            for (ItemStack item : copy) {
                writeItem(output, item);
            }
            writeItem(output, carried);
        });
    }

    /**
     * How the recipe book draws one square of a recipe: nothing, one item, or any of several.
     *
     * <p>Java calls this a slot display and has eleven kinds of them; three are enough for a
     * crafting recipe and the rest name things this side never sends - a potion, a smithing trim, a
     * fuel. An empty run of ids is the empty square a shape leaves blank.
     */
    public record RecipeSlot(int[] itemIds) {
        public RecipeSlot {
            Objects.requireNonNull(itemIds, "itemIds");
            itemIds = itemIds.clone();
        }

        @Override
        public int[] itemIds() {
            return itemIds.clone();
        }

        /** A square the shape leaves blank. */
        public static RecipeSlot empty() {
            return new RecipeSlot(new int[0]);
        }

        public static RecipeSlot of(int itemId) {
            return new RecipeSlot(new int[]{itemId});
        }
    }

    /**
     * One recipe as the book lists it.
     *
     * <p>{@code displayId} is this side's own numbering and is what a click on the entry names back
     * in {@code place_recipe} - it is not the backend's recipe network id, which the Java client
     * never sees.
     *
     * <p>{@code width} and {@code height} are read only for a shaped recipe. {@code category} is the
     * numeric id of a {@code minecraft:recipe_book_category}, which decides which tab of the book
     * the entry appears under.
     *
     * <p>{@code group} is {@link #NO_GROUP} for an entry drawn on its own, and otherwise a number
     * shared with every entry drawn beside it: the book draws a group as one icon cycling through
     * its recipes. The number itself means nothing to the client beyond which entries share it.
     */
    public record RecipeBookEntry(
            int displayId,
            boolean shaped,
            int width,
            int height,
            List<RecipeSlot> ingredients,
            RecipeSlot result,
            RecipeSlot craftingStation,
            int category,
            int group
    ) {
        public RecipeBookEntry {
            ingredients = List.copyOf(ingredients);
            Objects.requireNonNull(result, "result");
            Objects.requireNonNull(craftingStation, "craftingStation");
        }
    }

    /** {@code minecraft:recipe_display} - the two kinds of crafting recipe a table has. */
    private static final int RECIPE_DISPLAY_CRAFTING_SHAPELESS = 0;
    private static final int RECIPE_DISPLAY_CRAFTING_SHAPED = 1;

    /** {@code minecraft:slot_display} - the three kinds a crafting recipe needs. */
    private static final int SLOT_DISPLAY_EMPTY = 0;
    private static final int SLOT_DISPLAY_ITEM = 4;
    private static final int SLOT_DISPLAY_COMPOSITE = 10;

    /**
     * {@code minecraft:recipe_book_category} - which tab of the book an entry appears under.
     *
     * <p>Every entry this side sends is filed under the miscellaneous crafting tab. Java decides the
     * tab from its own recipe definitions, which name a category per recipe; a Bedrock backend sends
     * no such thing, and sorting the list by guessing at what each result is would put things in the
     * wrong tab rather than in one honest one. The book's search tab lists every entry whatever its
     * category, so nothing is hidden by this.
     */
    public static final int RECIPE_BOOK_CRAFTING_MISC = 3;

    /** What {@link RecipeBookEntry#group()} carries for an entry drawn on its own. */
    public static final int NO_GROUP = -1;

    /** How many recipes one Recipe Book Add packet carries before the next one starts. */
    public static final int MAX_RECIPE_BOOK_ENTRIES = 512;

    /**
     * Recipe Book Add {@code 0x4a}: the entries the book lists.
     *
     * <p>A Java client's recipe book is entirely the server's: the client lists what it has been
     * given here and nothing else, works out no recipe of its own, and answers a click on an entry
     * with {@code place_recipe} rather than by filling the grid itself. A translation that never
     * sends this is the book the player opens to find empty, however much the grid itself works.
     *
     * <p>Each entry carries its ingredients twice over, and both are wanted. The slot displays are
     * what the book <em>draws</em> - the animating item in each square. The crafting requirements
     * are what it <em>greys out</em>: the client matches them against what the player is carrying to
     * decide which entries are craftable now, and an entry that sends none is never shown as
     * craftable.
     *
     * @param replace whether this replaces the book's contents rather than adding to it
     */
    public byte[] recipeBookAdd(List<RecipeBookEntry> entries, boolean replace)
            throws JavaProtocolException {
        Objects.requireNonNull(entries, "entries");
        List<RecipeBookEntry> copy = List.copyOf(entries);
        if (copy.size() > MAX_RECIPE_BOOK_ENTRIES) {
            throw new IllegalArgumentException(
                    "a recipe book packet cannot carry more than " + MAX_RECIPE_BOOK_ENTRIES);
        }
        return packet(JavaConnectionPhase.PLAY, 0x4a, output -> {
            output.writeVarInt(copy.size());
            for (RecipeBookEntry entry : copy) {
                writeRecipeBookEntry(output, entry);
            }
            output.writeBoolean(replace);
        });
    }

    /**
     * Place Ghost Recipe {@code 0x3f}: the recipe drawn faintly in the grid rather than put in it.
     *
     * <p>What a Java player sees when they click a recipe they have not got the makings of. The
     * client draws each square's item faded and marks the ones the player is missing, which is the
     * whole point of it - and it draws none of that on its own: like everything else about the book,
     * the ghost is the server's to send.
     *
     * <p>It carries the same recipe display a book entry does, and nothing else but the window it is
     * about.
     */
    public byte[] placeGhostRecipe(int containerId, RecipeBookEntry entry)
            throws JavaProtocolException {
        Objects.requireNonNull(entry, "entry");
        if (containerId < 0) {
            throw new IllegalArgumentException("a container id cannot be negative");
        }
        return packet(JavaConnectionPhase.PLAY, 0x3f, output -> {
            output.writeVarInt(containerId);
            writeRecipeDisplay(output, entry);
        });
    }

    private void writeRecipeBookEntry(JavaPacketWriter output, RecipeBookEntry entry)
            throws JavaProtocolException {
        output.writeVarInt(entry.displayId());
        writeRecipeDisplay(output, entry);
        // The group, written as a varint where zero is no group at all and any other value is
        // the group plus one - so group zero and no group are different bytes.
        output.writeVarInt(entry.group() == NO_GROUP ? 0 : entry.group() + 1);
        output.writeVarInt(entry.category());
        // The crafting requirements, which is what the client greys an entry out by. One per square
        // that wants something, in the same order, each a set of the items that satisfy it.
        List<RecipeSlot> wanted = new ArrayList<>(entry.ingredients().size());
        for (RecipeSlot ingredient : entry.ingredients()) {
            if (ingredient.itemIds().length > 0) {
                wanted.add(ingredient);
            }
        }
        output.writeBoolean(true).writeVarInt(wanted.size());
        for (RecipeSlot ingredient : wanted) {
            int[] itemIds = ingredient.itemIds();
            // A holder set: the count plus one, and then the members. Zero would mean a named tag
            // followed by its identifier, which is a list the client would have to already hold.
            output.writeVarInt(itemIds.length + 1);
            for (int itemId : itemIds) {
                output.writeVarInt(wire.item(itemId));
            }
        }
        // Neither a notification nor a highlight: both are for a recipe just unlocked, and every
        // entry here arrives at once at the join.
        output.writeByte(0);
    }

    /** The recipe itself: what it is made of, what it makes, and where. */
    private void writeRecipeDisplay(JavaPacketWriter output, RecipeBookEntry entry)
            throws JavaProtocolException {
        output.writeVarInt(entry.shaped()
                ? RECIPE_DISPLAY_CRAFTING_SHAPED
                : RECIPE_DISPLAY_CRAFTING_SHAPELESS);
        if (entry.shaped()) {
            output.writeVarInt(entry.width()).writeVarInt(entry.height());
        }
        output.writeVarInt(entry.ingredients().size());
        for (RecipeSlot ingredient : entry.ingredients()) {
            writeRecipeSlot(output, ingredient);
        }
        writeRecipeSlot(output, entry.result());
        writeRecipeSlot(output, entry.craftingStation());
    }

    private void writeRecipeSlot(JavaPacketWriter output, RecipeSlot slot)
            throws JavaProtocolException {
        int[] itemIds = slot.itemIds();
        if (itemIds.length == 0) {
            output.writeVarInt(SLOT_DISPLAY_EMPTY);
            return;
        }
        if (itemIds.length == 1) {
            output.writeVarInt(SLOT_DISPLAY_ITEM).writeVarInt(wire.item(itemIds[0]));
            return;
        }
        output.writeVarInt(SLOT_DISPLAY_COMPOSITE).writeVarInt(itemIds.length);
        for (int itemId : itemIds) {
            output.writeVarInt(SLOT_DISPLAY_ITEM).writeVarInt(wire.item(itemId));
        }
    }

    private static final int SLOT_DISPLAY_ITEM_STACK = 5;

    public record MerchantEntry(ItemStack costA, ItemStack costB, ItemStack result, int uses, int maxUses,
            int experience) {
        public MerchantEntry {
            Objects.requireNonNull(costA, "costA");
            Objects.requireNonNull(result, "result");
        }
    }

    public byte[] merchantOffers(int containerId, List<MerchantEntry> offers, int level, int experience,
            boolean showProgress, boolean canRestock) throws JavaProtocolException {
        List<MerchantEntry> copy = List.copyOf(offers);
        return packet(JavaConnectionPhase.PLAY, 0x34, output -> {
            output.writeVarInt(containerId).writeVarInt(copy.size());
            for (MerchantEntry offer : copy) {
                writeItemCost(output, offer.costA());
                writeItem(output, offer.result());
                output.writeBoolean(offer.costB() != null);
                if (offer.costB() != null) {
                    writeItemCost(output, offer.costB());
                }
                output.writeBoolean(offer.uses() >= offer.maxUses())
                        .writeInt(offer.uses())
                        .writeInt(offer.maxUses())
                        .writeInt(offer.experience())
                        .writeInt(0)
                        .writeFloat(0)
                        .writeInt(0);
            }
            output.writeVarInt(level).writeVarInt(experience)
                    .writeBoolean(showProgress).writeBoolean(canRestock);
        });
    }

    private void writeItemCost(JavaPacketWriter output, ItemStack cost) throws JavaProtocolException {
        output.writeVarInt(wire.item(cost.itemId())).writeVarInt(Math.max(1, cost.count())).writeVarInt(0);
    }

    public record StonecutterEntry(int[] inputItemIds, ItemStack result) {
        public StonecutterEntry {
            inputItemIds = inputItemIds.clone();
            Objects.requireNonNull(result, "result");
        }
    }

    public byte[] updateRecipes(Map<String, int[]> propertySets, List<StonecutterEntry> stonecutter)
            throws JavaProtocolException {
        Objects.requireNonNull(propertySets, "propertySets");
        List<StonecutterEntry> cuts = List.copyOf(stonecutter);
        return packet(JavaConnectionPhase.PLAY, 0x85, output -> {
            output.writeVarInt(propertySets.size());
            for (Map.Entry<String, int[]> set : propertySets.entrySet()) {
                output.writeString(set.getKey(), MAX_IDENTIFIER_CHARACTERS).writeVarInt(set.getValue().length);
                for (int itemId : set.getValue()) {
                    output.writeVarInt(wire.item(itemId));
                }
            }
            output.writeVarInt(cuts.size());
            for (StonecutterEntry cut : cuts) {
                output.writeVarInt(cut.inputItemIds.length + 1);
                for (int itemId : cut.inputItemIds) {
                    output.writeVarInt(wire.item(itemId));
                }
                output.writeVarInt(SLOT_DISPLAY_ITEM_STACK)
                        .writeVarInt(wire.item(cut.result().itemId()))
                        .writeVarInt(cut.result().count())
                        .writeVarInt(0)
                        .writeVarInt(0);
            }
        });
    }

    /**
     * Recipe Book Settings {@code 0x4c}: whether each of the book's four tabs is open and filtered.
     *
     * <p>Four pairs of booleans - crafting, furnace, blast furnace and smoker - and the client wants
     * them before it will draw the book at all. Every one is false, which is the game's own default
     * for a player who has never opened it.
     */
    public byte[] recipeBookSettings() throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x4c, output -> {
            for (int setting = 0; setting < 8; setting++) {
                output.writeBoolean(false);
            }
        });
    }

    /**
     * Container Set Data {@code 0x13}: one numbered property of the open window.
     *
     * <p>This is the half of a window that is not slots: a furnace's fire and its arrow, a beacon's
     * level, an anvil's cost in levels, a brewing stand's bubbles. A Java client draws every one of
     * them from a small array of shorts belonging to the menu, and draws nothing at all where it has
     * not been told - which is why a furnace that really was smelting drew a cold fire and a still
     * arrow, and why a beacon with a payment in it kept its buttons greyed out.
     *
     * <p>The id and the value are each a short and are the menu's own numbering, not Bedrock's. See
     * {@link org.endstone.endlinkjava.plugin.BedrockContainerWindow} for the join between the two,
     * which is different for every kind of window.
     *
     * <p>The shape is the game's own: the container id is written as a VarInt and both the id and
     * the value as shorts, read out of {@code ClientboundContainerSetDataPacket.write} in the pinned
     * client. The packet id is the game's own registration order, which reproduces
     * {@code container_close} 0x11, {@code container_set_content} 0x12 and
     * {@code container_set_slot} 0x14 - three ids this project already knew were right.
     */
    public byte[] containerSetData(int containerId, int id, int value) throws JavaProtocolException {
        if (containerId < 0) {
            throw new IllegalArgumentException("a container id cannot be negative");
        }
        return packet(JavaConnectionPhase.PLAY, 0x13, output ->
                output.writeVarInt(containerId).writeShort(id).writeShort(value));
    }

    /** Container Set Slot {@code 0x14}: one slot. The slot index is a short, not a varint. */
    public byte[] containerSetSlot(int containerId, int stateId, int slot, ItemStack item)
            throws JavaProtocolException {
        if (containerId < 0 || stateId < 0) {
            throw new IllegalArgumentException("a container id and state id cannot be negative");
        }
        if (slot < 0 || slot > MAX_CONTAINER_SLOTS) {
            throw new IllegalArgumentException("slot is outside 0.." + MAX_CONTAINER_SLOTS);
        }
        return packet(JavaConnectionPhase.PLAY, 0x14, output -> {
            output.writeVarInt(containerId).writeVarInt(stateId).writeShort(slot);
            writeItem(output, item);
        });
    }

    /**
     * Damage Event {@code 0x19}: something was hurt, and by what.
     *
     * <p>This is where a hurt <em>sound</em> comes from on this edition, which is the whole reason
     * it is here. Bedrock's client makes a mob's sounds itself - its ambience, its footsteps, its
     * cry when it is hit - so a backend sends none of them and there is nothing to translate. Java's
     * client makes them too, but only when it is told the thing was damaged, and this is what tells
     * it: the client reads the damage type and plays that entity's own hurt sound.
     *
     * <p>The two optional entity ids are the attacker and the projectile. Neither is known here -
     * Bedrock's event names only the thing that was hurt - and both are honestly absent rather than
     * guessed at, which costs the knockback direction and nothing else.
     */
    public byte[] damageEvent(int entityId, int damageTypeId) throws JavaProtocolException {
        requireEntityId(entityId);
        if (damageTypeId < 0) {
            throw new IllegalArgumentException("damageTypeId cannot be negative");
        }
        return packet(JavaConnectionPhase.PLAY, 0x19, output -> output
                .writeVarInt(entityId)
                .writeVarInt(wire.map("minecraft:damage_type", damageTypeId))
                .writeVarInt(0)      // No attacker: an optional entity id, and zero is absent.
                .writeVarInt(0)      // No projectile either.
                .writeBoolean(false));
    }

    /** Hurt Animation {@code 0x2a}: the red flash, and which way the blow came from. */
    public byte[] hurtAnimation(int entityId, float yaw) throws JavaProtocolException {
        requireEntityId(entityId);
        requireFinite(yaw, "yaw");
        return packet(JavaConnectionPhase.PLAY, 0x2a, output -> output.writeVarInt(entityId).writeFloat(yaw));
    }

    /**
     * Entity Event {@code 0x22}: one byte that means something different per entity.
     *
     * <p>Used for one of them here - {@link #ENTITY_EVENT_DEATH} - because it is what starts an
     * entity's dying animation, which arrives from the other edition as nothing at all.
     *
     * <p><strong>It does not carry the sound.</strong> The client's handler asks the entity for its
     * death sound and then plays it through {@code Entity.playSound}, which on a client hands the
     * sound to {@code ClientLevel.playSeededSound} with a null player - and that method plays
     * nothing unless the player it is given is the client's own. So a dying mob is animated by this
     * packet and heard only because the server sends the sound itself. See {@link #sound}.
     */
    public byte[] entityEvent(int entityId, int event) throws JavaProtocolException {
        requireEntityId(entityId);
        return packet(JavaConnectionPhase.PLAY, 0x22, output -> output.writeInt(entityId).writeByte(event));
    }

    /** {@code EntityEvent.DEATH}: the dying animation. The sound is sent separately. */
    public static final int ENTITY_EVENT_DEATH = 3;
    public static final int ENTITY_EVENT_FINISHED_USING_ITEM = 9;

    /**
     * Take Item Entity {@code 0x7c}: a stack on the ground was picked up by somebody.
     *
     * <p>This is the whole of picking something up on this side, and it is worth saying why it is
     * not a sound. A Java client answers this packet itself: it flies the item into the entity that
     * took it, shrinks the stack by {@code amount}, and <em>plays the pickup sound locally</em> -
     * {@code entity.experience_orb.pickup} for an orb and {@code entity.item.pickup} for anything
     * else, at the volume and the randomised pitch its own handler chooses. So a server that sends
     * this packet needs to send no sound at all, and one that sends no packet is silent however
     * complete its sound table is.
     *
     * <p>The item must still exist on the client when this arrives - the handler does nothing at all
     * for an id it cannot find - so it belongs before the removal that follows it.
     *
     * @param itemEntityId  the stack being taken, in this side's own entity ids
     * @param takerEntityId who took it; a client falls back to itself when it does not know them
     * @param amount        how many were taken, which is what the client shrinks the stack by
     */
    public byte[] takeItemEntity(int itemEntityId, int takerEntityId, int amount)
            throws JavaProtocolException {
        requireEntityId(itemEntityId);
        requireEntityId(takerEntityId);
        if (amount < 0) {
            throw new IllegalArgumentException("amount cannot be negative");
        }
        return packet(JavaConnectionPhase.PLAY, 0x7c, output -> output
                .writeVarInt(itemEntityId)
                .writeVarInt(takerEntityId)
                .writeVarInt(amount));
    }

    /**
     * Set Experience {@code 0x67}: the green bar, the number over it, and the total behind both.
     *
     * <p>Bedrock has no such packet. The level and the progress towards the next one are two more
     * named entries of {@code UpdateAttributesPacket} - {@code player.level} and
     * {@code player.experience} - so a translation that reads no attributes leaves a Java player
     * with no bar and no number at all, however much a backend has given them. That is not only a
     * missing decoration: an enchanting table states its three costs in levels, so a player who
     * cannot see their level cannot read the only number the table offers them.
     *
     * <p>The order on the wire is not the order the fields are declared in, which is the kind of
     * thing only the codec says: {@code write} puts the progress first, then the <em>level</em>,
     * then the total, while the class declares progress, total, level. Read out of
     * {@code ClientboundSetExperiencePacket.write} in the pinned client jar.
     *
     * <p>The total is what the {@code /xp} readout and the death drop are counted from, and Bedrock
     * does not send it either - {@code player.experience} is the fraction of the current level, not
     * a running count. What is sent here is the total implied by the level and the fraction, which
     * is the same number a vanilla server would have.
     *
     * @param progress how far across the bar, 0..1
     * @param level    the number drawn over the bar
     * @param total    every point earned since the last death
     */
    public byte[] setExperience(float progress, int level, int total) throws JavaProtocolException {
        if (!Float.isFinite(progress)) {
            throw new IllegalArgumentException("progress must be finite");
        }
        if (level < 0) {
            throw new IllegalArgumentException("level cannot be negative");
        }
        if (total < 0) {
            throw new IllegalArgumentException("total cannot be negative");
        }
        float bounded = Math.max(0F, Math.min(1F, progress));
        return packet(JavaConnectionPhase.PLAY, 0x67, output -> output
                .writeFloat(bounded)
                .writeVarInt(level)
                .writeVarInt(total));
    }

    /**
     * Set Health {@code 0x68}: the hearts, the hunger bar and the saturation behind it.
     *
     * <p>Bedrock does not send this. Health is an <em>attribute</em> there - one entry of
     * {@code UpdateAttributesPacket}, beside hunger and saturation and thirty others - so a
     * translation that reads no attributes shows a Java player twenty hearts however much damage
     * they take, right up to the moment the server kills them.
     *
     * <p>Zero health is also what puts a Java client in the state where the death screen belongs,
     * so this is half of dying; {@link #playerCombatKill} is the other half.
     */
    public byte[] setHealth(float health, int food, float saturation) throws JavaProtocolException {
        if (!Float.isFinite(health) || !Float.isFinite(saturation)) {
            throw new IllegalArgumentException("health and saturation must be finite");
        }
        if (food < 0 || food > 20) {
            throw new IllegalArgumentException("food is 0..20");
        }
        return packet(JavaConnectionPhase.PLAY, 0x68, output -> output
                .writeFloat(Math.max(0F, health))
                .writeVarInt(food)
                .writeFloat(Math.max(0F, saturation)));
    }

    /**
     * Update Attributes {@code 0x83}: the numbers behind the bars, of which the hearts is one.
     *
     * <p>{@link #setHealth} says how much health a player has; this says how much they may have.
     * Java draws half a heart for every point of {@code minecraft:max_health} and clamps the health
     * bar to it, so on a backend that raises a player's maximum - which is the whole premise of
     * some of them - a translation that never sends this draws ten hearts and a bar that stops
     * filling, whatever the backend says. Bedrock carries the same number, but not in a packet of
     * its own: the maximum is the {@code maximum} field of the {@code minecraft:health} attribute
     * beside the value, so nothing new has to be read off the wire to know it.
     *
     * <p>The layout is an entity, then a count, then that many of: the attribute's id in
     * {@code minecraft:attribute}, its base as a <em>double</em>, and its modifiers. <b>The id is
     * written as it is</b> - it is not the holder form that writes one more than the id and keeps
     * zero to mean an inline value - which is worth stating because the item id further down this
     * file is the same shape and is not the same rule.
     *
     * <p>Modifiers are written only where the Java client needs them to move right. A modifier is
     * Java's way of saying that something a player is wearing or drinking changed a number, and a
     * Bedrock backend sends the number it arrived at rather than how - so for the bars the base is
     * the whole of it. Speed is the exception: a Java client works its own speed out from
     * {@code movement_speed} and never applies an effect's modifier itself, and it replaces every
     * modifier on the attribute - its own sprint included - with the list in this packet.
     */
    public byte[] updateAttributes(int entityId, List<AttributeValue> attributes)
            throws JavaProtocolException {
        requireEntityId(entityId);
        Objects.requireNonNull(attributes, "attributes");
        List<AttributeValue> copy = List.copyOf(attributes);
        if (copy.isEmpty()) {
            throw new IllegalArgumentException("attributes cannot be empty");
        }
        if (copy.size() > MAX_ATTRIBUTES) {
            throw new IllegalArgumentException(
                    "attributes cannot exceed " + MAX_ATTRIBUTES + " entries");
        }
        return packet(JavaConnectionPhase.PLAY, 0x83, output -> {
            output.writeVarInt(entityId).writeVarInt(copy.size());
            for (AttributeValue attribute : copy) {
                output.writeVarInt(wire.map("minecraft:attribute", attribute.attributeId()))
                        .writeDouble(attribute.base())
                        .writeVarInt(attribute.modifiers().size());
                for (AttributeModifier modifier : attribute.modifiers()) {
                    output.writeString(modifier.id(), MAX_IDENTIFIER_CHARACTERS)
                            .writeDouble(modifier.amount())
                            .writeVarInt(modifier.operation());
                }
            }
        });
    }

    /**
     * Update Mob Effect {@code 0x84}: an effect the entity has, or has again with new numbers.
     *
     * <p>Most effects are the Java client's own to act on once it knows of them - jump boost, slow
     * falling and levitation are applied by its movement, night vision, blindness, darkness and
     * nausea by its renderer, haste and mining fatigue by its digging. What it does not do for
     * itself is change an attribute: speed and slowness only move the player through
     * {@link #updateAttributes}.
     *
     * <p>The layout is the entity, the effect's id in {@code minecraft:mob_effect}, the amplifier,
     * the duration in ticks ({@code -1} for one that does not run out) and a byte of
     * {@code EFFECT_*} flags.
     */
    public byte[] updateMobEffect(int entityId, int effectId, int amplifier, int durationTicks, int flags)
            throws JavaProtocolException {
        requireEntityId(entityId);
        if (effectId < 0) {
            throw new IllegalArgumentException("effectId cannot be negative");
        }
        return packet(JavaConnectionPhase.PLAY, 0x84, output -> output
                .writeVarInt(entityId)
                .writeVarInt(wire.map("minecraft:mob_effect", effectId))
                .writeVarInt(Math.max(0, Math.min(MAX_EFFECT_AMPLIFIER, amplifier)))
                .writeVarInt(durationTicks < 0 ? INFINITE_EFFECT_DURATION : durationTicks)
                .writeByte(flags & (EFFECT_AMBIENT | EFFECT_VISIBLE | EFFECT_SHOW_ICON | EFFECT_BLEND)));
    }

    /** Remove Mob Effect {@code 0x4e}: the entity and the effect's id in {@code minecraft:mob_effect}. */
    public byte[] removeMobEffect(int entityId, int effectId) throws JavaProtocolException {
        requireEntityId(entityId);
        if (effectId < 0) {
            throw new IllegalArgumentException("effectId cannot be negative");
        }
        return packet(JavaConnectionPhase.PLAY, 0x4e, output -> output
                .writeVarInt(entityId)
                .writeVarInt(wire.map("minecraft:mob_effect", effectId)));
    }

    /** The effect came from a beacon or a conduit, and is drawn with fainter particles. */
    public static final int EFFECT_AMBIENT = 1;
    /** The effect's particles are drawn at all. */
    public static final int EFFECT_VISIBLE = 2;
    /** The effect has an icon in the corner of the screen. */
    public static final int EFFECT_SHOW_ICON = 4;
    /** The effect fades in, which darkness is drawn with; set when an effect is first given. */
    public static final int EFFECT_BLEND = 8;
    /** The duration Java reads as "never runs out". */
    public static final int INFINITE_EFFECT_DURATION = -1;
    /** The largest amplifier Java keeps, which is its byte-sized limit. */
    private static final int MAX_EFFECT_AMPLIFIER = 255;

    /** How many attributes one packet may carry, which is more than the registry holds. */
    private static final int MAX_ATTRIBUTES = 64;

    /**
     * One attribute of one entity: which attribute, and what it is before any modifier.
     *
     * <p>The id is a position in {@code minecraft:attribute}, a registry the game builds for itself
     * rather than one this side sends, so the number is the same for every client on this protocol.
     * {@link Java776Packets} names the ones translated.
     */
    public record AttributeValue(int attributeId, double base, List<AttributeModifier> modifiers) {
        public AttributeValue {
            if (attributeId < 0) {
                throw new IllegalArgumentException("attributeId cannot be negative");
            }
            if (!Double.isFinite(base)) {
                throw new IllegalArgumentException("base must be finite");
            }
            modifiers = List.copyOf(Objects.requireNonNull(modifiers, "modifiers"));
            if (modifiers.size() > MAX_ATTRIBUTES) {
                throw new IllegalArgumentException(
                        "modifiers cannot exceed " + MAX_ATTRIBUTES + " entries");
            }
        }

        /** An attribute with nothing changing it, which is every attribute but speed. */
        public AttributeValue(int attributeId, double base) {
            this(attributeId, base, List.of());
        }
    }

    /**
     * One change to an attribute: its id, how much, and how it is applied - the ordinal of Java's
     * {@code AttributeModifier.Operation}, of which {@link Java776Packets#MODIFIER_ADD_MULTIPLIED_TOTAL}
     * is the one speed uses.
     */
    public record AttributeModifier(String id, double amount, int operation) {
        public AttributeModifier {
            Objects.requireNonNull(id, "id");
            if (!Double.isFinite(amount)) {
                throw new IllegalArgumentException("amount must be finite");
            }
            if (operation < 0 || operation > 2) {
                throw new IllegalArgumentException("operation must be 0, 1 or 2");
            }
        }
    }

    /**
     * Player Combat Kill {@code 0x44}: what actually opens the death screen.
     *
     * <p>Health reaching zero is not enough on its own - a Java client draws an empty heart bar and
     * goes on playing. This is the packet {@code ClientPacketListener.handlePlayerCombatKill} turns
     * into the screen, and it draws it only when the id is the client's own player, which is why
     * that id is not decoration.
     *
     * <p>Nothing happens after it until the client answers with {@code client_command
     * PERFORM_RESPAWN}, which is exactly the shape the other edition wants too: a Bedrock backend
     * sends {@code RespawnPacket SERVER_SEARCHING} and then waits, holding the player dead, until
     * the client asks to come back.
     */
    public byte[] playerCombatKill(int playerId, Java776Text message) throws JavaProtocolException {
        Objects.requireNonNull(message, "message");
        byte[] component = message.toNbt();
        return packet(JavaConnectionPhase.PLAY, 0x44, output -> output.writeVarInt(playerId).writeBytes(component));
    }

    /**
     * Set Entity Data {@code 0x63}, carrying the one field an item entity is nothing without.
     *
     * <p>A dropped item is an entity whose whole appearance is a data field: spawned and left alone
     * it is an item entity holding nothing, which draws as nothing at all. That is a dropped stack
     * that can be walked over and picked up and never seen, which is exactly what a survival player
     * reported.
     *
     * <p>The wire form is a list terminated by {@code 0xFF}: an index, the id of the serializer that
     * reads it, and the value. Both numbers here are read out of the server's own bytecode rather
     * than assumed - {@code EntityDataSerializers} registers {@code ITEM_STACK} eighth, and
     * {@code Entity} defines eight fields of its own before {@code ItemEntity} adds this one.
     */
    public byte[] entityItem(int entityId, ItemStack item) throws JavaProtocolException {
        requireEntityId(entityId);
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> {
            output.writeVarInt(entityId)
                    .writeByte(ITEM_ENTITY_STACK_INDEX)
                    .writeVarInt(ITEM_STACK_SERIALIZER);
            writeItem(output, item);
            output.writeByte(END_OF_ENTITY_DATA);
        });
    }

    public byte[] painting(int entityId, int direction, int variant) throws JavaProtocolException {
        requireEntityId(entityId);
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> output
                .writeVarInt(entityId)
                .writeByte(HANGING_DIRECTION_INDEX)
                .writeVarInt(DIRECTION_SERIALIZER)
                .writeVarInt(direction)
                .writeByte(PAINTING_VARIANT_INDEX)
                .writeVarInt(PAINTING_VARIANT_SERIALIZER)
                .writeVarInt(variant + 1)
                .writeByte(END_OF_ENTITY_DATA));
    }

    public byte[] fishingBite(int entityId, boolean biting) throws JavaProtocolException {
        requireEntityId(entityId);
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> output
                .writeVarInt(entityId)
                .writeByte(FISHING_BITING_INDEX)
                .writeVarInt(BOOLEAN_SERIALIZER)
                .writeBoolean(biting)
                .writeByte(END_OF_ENTITY_DATA));
    }

    private static final int FISHING_BITING_INDEX = 9;
    private static final int HANGING_DIRECTION_INDEX = 8;
    private static final int PAINTING_VARIANT_INDEX = 9;
    private static final int DIRECTION_SERIALIZER = 12;
    private static final int PAINTING_VARIANT_SERIALIZER = 34;

    public byte[] itemFrame(int entityId, ItemStack item, int rotation) throws JavaProtocolException {
        requireEntityId(entityId);
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> {
            output.writeVarInt(entityId)
                    .writeByte(ITEM_FRAME_STACK_INDEX)
                    .writeVarInt(ITEM_STACK_SERIALIZER);
            writeItem(output, item);
            output.writeByte(ITEM_FRAME_ROTATION_INDEX)
                    .writeVarInt(INT_SERIALIZER)
                    .writeVarInt(Math.floorMod(rotation, 8))
                    .writeByte(END_OF_ENTITY_DATA);
        });
    }

    public byte[] armorStandArms(int entityId) throws JavaProtocolException {
        requireEntityId(entityId);
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> output
                .writeVarInt(entityId)
                .writeByte(ARMOR_STAND_FLAGS_INDEX)
                .writeVarInt(BYTE_SERIALIZER)
                .writeByte(ARMOR_STAND_SHOW_ARMS)
                .writeByte(END_OF_ENTITY_DATA));
    }

    public byte[] playerSkinParts(int entityId, int parts) throws JavaProtocolException {
        requireEntityId(entityId);
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> output
                .writeVarInt(entityId)
                .writeByte(PLAYER_SKIN_PARTS_INDEX)
                .writeVarInt(BYTE_SERIALIZER)
                .writeByte(parts & ALL_SKIN_PARTS)
                .writeByte(END_OF_ENTITY_DATA));
    }

    public static final int ALL_SKIN_PARTS = 0x7f;
    private static final int PLAYER_SKIN_PARTS_INDEX = 16;
    private static final int ITEM_FRAME_STACK_INDEX = 9;
    private static final int ITEM_FRAME_ROTATION_INDEX = 10;
    private static final int ARMOR_STAND_FLAGS_INDEX = 15;
    private static final int ARMOR_STAND_SHOW_ARMS = 0x04;

    /**
     * The box a player can actually point at, which is what a display entity has not got.
     *
     * <p>Java's display entities are drawn and nothing else: they have no interaction shape at all,
     * so a crosshair passes straight through one and the client never sends anything about it. A
     * backend's shopkeeper drawn as an item display is therefore a shopkeeper nobody can talk to -
     * which is what happened the moment the models arrived, because the armour stand it used to be
     * drawn as had a body to click.
     *
     * <p>{@code minecraft:interaction} is the game's own answer: an entity that is nothing but a
     * box, invisible, with a width and a height and no appearance of its own. One of these beside
     * the display gives the model back the click it lost. Its three fields are all it has -
     * {@code DATA_WIDTH_ID} 8, {@code DATA_HEIGHT_ID} 9 and {@code DATA_RESPONSE_ID} 10, read off
     * {@code Interaction}'s own accessors rather than counted, which also cross-checks the boolean
     * serializer this file already uses at 8.
     *
     * <p>The response flag is what makes the client play the arm swing and the hit sound for a click
     * on it; without it a player gets no feedback that they touched anything at all.
     */
    public byte[] interaction(int entityId, float width, float height, boolean response)
            throws JavaProtocolException {
        requireEntityId(entityId);
        if (!Float.isFinite(width) || !Float.isFinite(height)) {
            throw new IllegalArgumentException("width and height must be finite");
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("width and height must be positive");
        }
        if (width > MAX_INTERACTION_SIZE || height > MAX_INTERACTION_SIZE) {
            throw new IllegalArgumentException(
                    "width and height cannot exceed " + MAX_INTERACTION_SIZE);
        }
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> output
                .writeVarInt(entityId)
                .writeByte(INTERACTION_WIDTH_INDEX)
                .writeVarInt(FLOAT_SERIALIZER)
                .writeFloat(width)
                .writeByte(INTERACTION_HEIGHT_INDEX)
                .writeVarInt(FLOAT_SERIALIZER)
                .writeFloat(height)
                .writeByte(INTERACTION_RESPONSE_INDEX)
                .writeVarInt(BOOLEAN_SERIALIZER)
                .writeBoolean(response)
                .writeByte(END_OF_ENTITY_DATA));
    }

    /** {@code Interaction.DATA_WIDTH_ID}, the first index after the eight every entity has. */
    private static final int INTERACTION_WIDTH_INDEX = 8;
    /** {@code Interaction.DATA_HEIGHT_ID}. */
    private static final int INTERACTION_HEIGHT_INDEX = 9;
    /** {@code Interaction.DATA_RESPONSE_ID}: whether a click on it swings the arm and makes a noise. */
    private static final int INTERACTION_RESPONSE_INDEX = 10;
    /** Larger than any model a pack can carry; a bound on a number that arrives from a mapping. */
    private static final float MAX_INTERACTION_SIZE = 64F;

    /** Where {@code ItemEntity} puts its stack: the first index after the eight every entity has. */
    private static final int ITEM_ENTITY_STACK_INDEX = 8;
    /** {@code EntityDataSerializers.ITEM_STACK}, the eighth serializer registered. */
    private static final int ITEM_STACK_SERIALIZER = 7;
    /** The index that ends an entity data list, which is not an index. */
    private static final int END_OF_ENTITY_DATA = 0xFF;

    // The rest of the entity data indices and serializer ids this writes. Every one was read out of
    // the pinned 26.2 client jar with `javap -c` rather than assumed, and two of them would have
    // been wrong if they had been: `Entity` defines its eight fields in one order, and
    // `EntityDataSerializers` *registers* its serializers in an order that is not the order it
    // declares them in, so BOOLEAN is 8 and not the 10 its field position suggests. ITEM_STACK
    // above, at 7, is the same derivation and is already known correct on the wire, which is what
    // says the derivation is right.

    /** {@code EntityDataSerializers.BYTE}, the first registered. */
    private static final int BYTE_SERIALIZER = 0;
    /** {@code EntityDataSerializers.COMPONENT}, the sixth registered. */
    private static final int COMPONENT_SERIALIZER = 5;
    /** {@code EntityDataSerializers.OPTIONAL_COMPONENT}, the seventh registered. */
    private static final int OPTIONAL_COMPONENT_SERIALIZER = 6;
    /** {@code EntityDataSerializers.BOOLEAN}, registered ninth though it is declared eleventh. */
    private static final int BOOLEAN_SERIALIZER = 8;
    /** {@code EntityDataSerializers.VECTOR3}: three floats. */
    private static final int VECTOR3_SERIALIZER = 39;

    /** {@code Entity.DATA_SHARED_FLAGS_ID}: on fire, crouching, sprinting, swimming, invisible. */
    private static final int ENTITY_SHARED_FLAGS_INDEX = 0;
    /** {@code Entity.DATA_CUSTOM_NAME}. */
    private static final int ENTITY_CUSTOM_NAME_INDEX = 2;
    /** {@code Entity.DATA_CUSTOM_NAME_VISIBLE}. */
    private static final int ENTITY_CUSTOM_NAME_VISIBLE_INDEX = 3;
    /** {@code Entity.DATA_SILENT}. */
    private static final int ENTITY_SILENT_INDEX = 4;
    /** {@code Entity.DATA_NO_GRAVITY}. */
    private static final int ENTITY_NO_GRAVITY_INDEX = 5;

    private static final int ENTITY_POSE_INDEX = 6;
    private static final int POSE_SERIALIZER = 20;
    public static final int POSE_STANDING = 0;
    public static final int POSE_GLIDING = 1;
    public static final int POSE_SLEEPING = 2;
    public static final int POSE_SWIMMING = 3;
    public static final int POSE_CROUCHING = 5;

    private static final int LIVING_SLEEPING_POSITION_INDEX = 14;
    private static final int OPTIONAL_BLOCK_POSITION_SERIALIZER = 11;

    public byte[] sleepingIn(int entityId, int x, int y, int z) throws JavaProtocolException {
        requireEntityId(entityId);
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> output
                .writeVarInt(entityId)
                .writeByte(ENTITY_POSE_INDEX)
                .writeVarInt(POSE_SERIALIZER)
                .writeVarInt(POSE_SLEEPING)
                .writeByte(LIVING_SLEEPING_POSITION_INDEX)
                .writeVarInt(OPTIONAL_BLOCK_POSITION_SERIALIZER)
                .writeBoolean(true)
                .writeLong(blockPosition(x, y, z))
                .writeByte(END_OF_ENTITY_DATA));
    }

    public byte[] outOfBed(int entityId) throws JavaProtocolException {
        requireEntityId(entityId);
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> output
                .writeVarInt(entityId)
                .writeByte(ENTITY_POSE_INDEX)
                .writeVarInt(POSE_SERIALIZER)
                .writeVarInt(POSE_STANDING)
                .writeByte(LIVING_SLEEPING_POSITION_INDEX)
                .writeVarInt(OPTIONAL_BLOCK_POSITION_SERIALIZER)
                .writeBoolean(false)
                .writeByte(END_OF_ENTITY_DATA));
    }

    public byte[] entityPose(int entityId, int pose) throws JavaProtocolException {
        requireEntityId(entityId);
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> output
                .writeVarInt(entityId)
                .writeByte(ENTITY_POSE_INDEX)
                .writeVarInt(POSE_SERIALIZER)
                .writeVarInt(pose)
                .writeByte(END_OF_ENTITY_DATA));
    }

    /** {@code Display.DATA_SCALE_ID}, the fifth field {@code Display} adds after {@code Entity}'s eight. */
    private static final int DISPLAY_SCALE_INDEX = 12;
    /** {@code Display.DATA_BILLBOARD_RENDER_CONSTRAINTS_ID}. */
    private static final int DISPLAY_BILLBOARD_INDEX = 15;
    /** {@code Display.DATA_VIEW_RANGE_ID}, in units of sixty-four blocks. */
    private static final int DISPLAY_VIEW_RANGE_INDEX = 17;
    /** {@code Display$TextDisplay.DATA_TEXT_ID}, the first index after {@code Display}'s fifteen. */
    private static final int TEXT_DISPLAY_TEXT_INDEX = 23;
    /** {@code Display$TextDisplay.DATA_LINE_WIDTH_ID}. */
    private static final int TEXT_DISPLAY_LINE_WIDTH_INDEX = 24;

    /** {@code Display.BillboardConstraints.CENTER}: the text turns to face whoever reads it. */
    public static final int BILLBOARD_CENTER = 3;

    /**
     * Set Entity Data {@code 0x63}, carrying what an entity looks like rather than where it is.
     *
     * <p>This is the packet a Bedrock backend's {@code SetEntityDataPacket} becomes. A null argument
     * is a field the backend said nothing about and is left out of the list entirely, which matters:
     * these packets are deltas, and writing a default for a field the backend did not mention turns
     * every unrelated update into an instruction to forget something.
     *
     * <p>Returns null when there is nothing to say, so a caller never sends an empty list.
     */
    public byte[] entityAppearance(
            int entityId,
            Integer sharedFlags,
            Java776Text customName,
            boolean nameKnown,
            Boolean customNameVisible,
            Boolean silent,
            Boolean noGravity
    ) throws JavaProtocolException {
        requireEntityId(entityId);
        if (sharedFlags == null && !nameKnown && customNameVisible == null
                && silent == null && noGravity == null) {
            return null;
        }
        byte[] name = customName == null ? null : customName.toNbt();
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> {
            output.writeVarInt(entityId);
            if (sharedFlags != null) {
                output.writeByte(ENTITY_SHARED_FLAGS_INDEX)
                        .writeVarInt(BYTE_SERIALIZER)
                        .writeByte(sharedFlags);
            }
            if (nameKnown) {
                // An optional component: whether there is one, and then the one there is. A backend
                // that takes a name off an entity has to be able to take it off, and absent is not
                // the same as blank - which is why this is a flag rather than a null check.
                output.writeByte(ENTITY_CUSTOM_NAME_INDEX)
                        .writeVarInt(OPTIONAL_COMPONENT_SERIALIZER)
                        .writeBoolean(name != null);
                if (name != null) {
                    output.writeBytes(name);
                }
            }
            writeBooleanField(output, ENTITY_CUSTOM_NAME_VISIBLE_INDEX, customNameVisible);
            writeBooleanField(output, ENTITY_SILENT_INDEX, silent);
            writeBooleanField(output, ENTITY_NO_GRAVITY_INDEX, noGravity);
            output.writeByte(END_OF_ENTITY_DATA);
        });
    }

    /**
     * Set Entity Data {@code 0x63} for a text display: the words, how wide, how big and which way it
     * faces.
     *
     * <p>A text display spawned and left alone draws nothing at all - its text defaults to empty -
     * exactly as an item entity with no item does. So this is not decoration: it is what makes the
     * entity exist on the screen.
     *
     * <p>The billboard is {@link #BILLBOARD_CENTER} because a name tag always turns to face the
     * reader, and this stands in for one. Fixed text would be invisible edge-on, which is what a
     * plaza's signage would be from three of its four sides.
     *
     * <p>Nothing reaches this by itself: a text display is what an operator asks for by name in
     * {@code mappings/}, because which of a backend's entities are lines of floating text is the
     * operator's knowledge and not something this side can read off the wire.
     *
     * @param scale     the size the backend asked for, applied on all three axes
     * @param lineWidth where the text wraps, in pixels
     */
    public byte[] textDisplay(int entityId, Java776Text text, float scale, int lineWidth)
            throws JavaProtocolException {
        return textDisplay(entityId, text, scale, lineWidth, BILLBOARD_CENTER,
                TEXT_DISPLAY_BACKGROUND, (byte) 0);
    }

    /** {@code Display.BillboardConstraints.FIXED}: the text faces the way the entity does. */
    public static final int BILLBOARD_FIXED = 0;

    /** {@code Display$TextDisplay.FLAG_SHADOW}, the first bit of the style byte. */
    private static final byte TEXT_DISPLAY_SHADOW = 0x01;

    /**
     * The same, for signage that stands still: fixed in the entity's own facing, on no background,
     * with the text's shadow - what a Java server's own holograms draw.
     *
     * <p>For a line of text a backend draws as part of the world, where turning to face every
     * reader would be wrong: a sign on a wall does not follow you round the room.
     */
    public byte[] fixedTextDisplay(int entityId, Java776Text text, float scale, int lineWidth)
            throws JavaProtocolException {
        return fixedTextDisplay(entityId, text, scale, lineWidth, 0F, 0F);
    }

    /**
     * The same, turned within its own frame: {@code turn} degrees about the vertical, then tilted
     * {@code tilt} degrees about its width.
     *
     * <p>Written as the display's left rotation rather than the entity's facing, so the entity keeps
     * the yaw the backend gives it and every later movement of it can go on saying so. A line of
     * signage that is to be read from the far side is the same line turned half way round.
     */
    public byte[] fixedTextDisplay(int entityId, Java776Text text, float scale, int lineWidth,
            float turn, float tilt) throws JavaProtocolException {
        return textDisplay(entityId, text, scale, lineWidth, BILLBOARD_FIXED, 0, TEXT_DISPLAY_SHADOW,
                turn, tilt);
    }

    private byte[] textDisplay(int entityId, Java776Text text, float scale, int lineWidth,
            int billboard, int background, byte style) throws JavaProtocolException {
        return textDisplay(entityId, text, scale, lineWidth, billboard, background, style, 0F, 0F);
    }

    private byte[] textDisplay(int entityId, Java776Text text, float scale, int lineWidth,
            int billboard, int background, byte style, float turn, float tilt)
            throws JavaProtocolException {
        requireEntityId(entityId);
        if (!Float.isFinite(turn) || !Float.isFinite(tilt)) {
            throw new IllegalArgumentException("turn and tilt must be finite");
        }
        boolean turned = Math.floorMod(Math.round(turn), 360) != 0 || tilt != 0F;
        // The turn about y, then the tilt about x: the product of the two, written x, y, z, w.
        double halfTurn = Math.toRadians(turn) / 2;
        double halfTilt = Math.toRadians(tilt) / 2;
        float rotationX = (float) (Math.cos(halfTurn) * Math.sin(halfTilt));
        float rotationY = (float) (Math.sin(halfTurn) * Math.cos(halfTilt));
        float rotationZ = (float) (-Math.sin(halfTurn) * Math.sin(halfTilt));
        float rotationW = (float) (Math.cos(halfTurn) * Math.cos(halfTilt));
        Objects.requireNonNull(text, "text");
        if (!Float.isFinite(scale) || scale <= 0) {
            throw new IllegalArgumentException("scale must be a positive, finite number");
        }
        if (lineWidth <= 0) {
            throw new IllegalArgumentException("lineWidth must be positive");
        }
        byte[] component = text.toNbt();
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> {
            output.writeVarInt(entityId)
                    .writeByte(TEXT_DISPLAY_TEXT_INDEX)
                    .writeVarInt(COMPONENT_SERIALIZER)
                    .writeBytes(component)
                    .writeByte(TEXT_DISPLAY_LINE_WIDTH_INDEX)
                    .writeVarInt(INT_SERIALIZER)
                    .writeVarInt(lineWidth)
                    // The three below are written at the values the game itself defines them at,
                    // rather than left to the client's own defaults. They cost nine bytes and they
                    // remove "the client started from a different default" from the list of things
                    // that can be wrong with a display that draws nothing.
                    .writeByte(TEXT_DISPLAY_BACKGROUND_COLOUR_INDEX)
                    .writeVarInt(INT_SERIALIZER)
                    .writeVarInt(background)
                    .writeByte(TEXT_DISPLAY_OPACITY_INDEX)
                    .writeVarInt(BYTE_SERIALIZER)
                    .writeByte(TEXT_DISPLAY_OPAQUE)
                    .writeByte(TEXT_DISPLAY_STYLE_FLAGS_INDEX)
                    .writeVarInt(BYTE_SERIALIZER)
                    .writeByte(style)
                    .writeByte(DISPLAY_SCALE_INDEX)
                    .writeVarInt(VECTOR3_SERIALIZER)
                    .writeFloat(scale)
                    .writeFloat(scale)
                    .writeFloat(scale)
                    .writeByte(DISPLAY_BILLBOARD_INDEX)
                    .writeVarInt(BYTE_SERIALIZER)
                    .writeByte(billboard)
                    .writeByte(DISPLAY_VIEW_RANGE_INDEX)
                    .writeVarInt(FLOAT_SERIALIZER)
                    .writeFloat(TEXT_DISPLAY_VIEW_RANGE);
            if (turned) {
                output.writeByte(DISPLAY_LEFT_ROTATION_INDEX)
                        .writeVarInt(QUATERNION_SERIALIZER)
                        .writeFloat(rotationX)
                        .writeFloat(rotationY)
                        .writeFloat(rotationZ)
                        .writeFloat(rotationW);
            }
            output.writeByte(END_OF_ENTITY_DATA);
        });
    }

    /**
     * Set Entity Data {@code 0x63} for an item display: a model of the operator's own, in the world.
     *
     * <p>What this is for is a backend's own entity - a statue, a sign, a prop, a shopkeeper - none
     * of which Java has a type for and none of which a resource pack can add one for. What a pack
     * <em>can</em> do is give an item any model at all, and Java's item display is an entity whose
     * whole appearance is one item. So the model goes in the pack, the item names it, and this puts
     * that item in the world where the backend put its entity.
     *
     * <p>The item itself is only a carrier: {@code minecraft:item_model} replaces its model outright,
     * so which item it is never shows. It has to be a real one all the same, because an empty stack
     * draws nothing.
     *
     * <p>The billboard is left at the game's own default, which is the one that does not turn: a
     * statue that swung to face every passing player would be worse than one facing the wrong way,
     * and the backend's own yaw is already carried by the packets that move it.
     *
     * @param scale the size the model is drawn at, which is how a model too large for Java's own
     *              element bounds is fitted into them and then grown back
     */
    public byte[] itemDisplay(int entityId, int itemId, String itemModel, float scale)
            throws JavaProtocolException {
        return itemDisplay(entityId, itemId, itemModel, scale, 0);
    }

    /**
     * The same, turned about the vertical.
     *
     * <p>A backend's block is very often the same shape facing one of four ways, and on the other
     * edition that is a permutation of one geometry rather than four geometries. Turning the display
     * keeps it that way: one model serves all four, where baking the turn into the model would need
     * four copies of it - Java allows an element to rotate about one axis by one of five angles, and
     * ninety degrees is not among them.
     *
     * <p>The rotation is a quaternion about y, written x, y, z then w. Read off the game's own
     * {@code Display.DATA_LEFT_ROTATION_ID} and checked against the bytes its codec writes: a
     * quarter turn is {@code (0, 0.7071, 0, 0.7071)} and a half turn is {@code (0, 1, 0, ~0)}.
     */
    public byte[] itemDisplay(int entityId, int itemId, String itemModel, float scale, int yaw)
            throws JavaProtocolException {
        requireEntityId(entityId);
        Objects.requireNonNull(itemModel, "itemModel");
        if (!Float.isFinite(scale) || scale <= 0) {
            throw new IllegalArgumentException("scale must be a positive, finite number");
        }
        int turn = Math.floorMod(yaw, 360);
        boolean turned = turn != 0;
        double radians = Math.toRadians(turn);
        float turnY = (float) Math.sin(radians / 2);
        float turnW = (float) Math.cos(radians / 2);
        ItemStack carrier = new ItemStack(itemId, 1, null, List.of(), itemModel);
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> {
            output.writeVarInt(entityId)
                    .writeByte(ITEM_DISPLAY_ITEM_INDEX)
                    .writeVarInt(ITEM_STACK_SERIALIZER);
            writeItem(output, carrier);
            output.writeByte(ITEM_DISPLAY_CONTEXT_INDEX)
                    .writeVarInt(BYTE_SERIALIZER)
                    .writeByte(ITEM_DISPLAY_CONTEXT_FIXED)
                    .writeByte(DISPLAY_SCALE_INDEX)
                    .writeVarInt(VECTOR3_SERIALIZER)
                    .writeFloat(scale)
                    .writeFloat(scale)
                    .writeFloat(scale)
                    ;
            if (turned) {
                // Written only when there is a turn. An untouched display is already the identity
                // rotation, so saying so again is sixteen bytes per block to say nothing - and on a
                // backend whose every decoration is a display, that is most of them.
                output.writeByte(DISPLAY_LEFT_ROTATION_INDEX)
                        .writeVarInt(QUATERNION_SERIALIZER)
                        .writeFloat(0F)
                        .writeFloat(turnY)
                        .writeFloat(0F)
                        .writeFloat(turnW);
            }
            output.writeByte(DISPLAY_VIEW_RANGE_INDEX)
                    .writeVarInt(FLOAT_SERIALIZER)
                    .writeFloat(ITEM_DISPLAY_VIEW_RANGE)
                    .writeByte(END_OF_ENTITY_DATA);
        });
    }

    /**
     * An item display placed by a whole transformation: moved, turned and sized within its own frame.
     *
     * <p>For a backend's rig whose own animation turns, lifts or grows it as a whole - which the
     * entity's facing and position cannot say. The entity keeps the yaw and position the backend
     * gives it; this is everything the rig's animation adds on top.
     *
     * @param translation x, y, z in blocks, applied last
     * @param rotation    a quaternion x, y, z, w, applied before the translation
     * @param scale       x, y, z, applied first
     */
    public byte[] itemDisplay(int entityId, int itemId, String itemModel, float[] translation,
            float[] rotation, float[] scale, int turnTicks) throws JavaProtocolException {
        requireEntityId(entityId);
        Objects.requireNonNull(itemModel, "itemModel");
        if (translation.length != 3 || rotation.length != 4 || scale.length != 3) {
            throw new IllegalArgumentException("a translation, a quaternion and a scale are needed");
        }
        for (float value : translation) {
            requireFinite(value, "translation");
        }
        for (float value : rotation) {
            requireFinite(value, "rotation");
        }
        for (float value : scale) {
            requireFinite(value, "scale");
        }
        ItemStack carrier = new ItemStack(itemId, 1, null, List.of(), itemModel);
        boolean moved = translation[0] != 0F || translation[1] != 0F || translation[2] != 0F;
        boolean turned = rotation[0] != 0F || rotation[1] != 0F || rotation[2] != 0F;
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> {
            output.writeVarInt(entityId)
                    .writeByte(ITEM_DISPLAY_ITEM_INDEX)
                    .writeVarInt(ITEM_STACK_SERIALIZER);
            writeItem(output, carrier);
            output.writeByte(ITEM_DISPLAY_CONTEXT_INDEX)
                    .writeVarInt(BYTE_SERIALIZER)
                    .writeByte(ITEM_DISPLAY_CONTEXT_FIXED);
            if (turnTicks > 0) {
                output.writeByte(DISPLAY_TURN_DURATION_INDEX).writeVarInt(INT_SERIALIZER).writeVarInt(turnTicks);
            }
            if (moved) {
                output.writeByte(ITEM_DISPLAY_TRANSLATION_INDEX)
                        .writeVarInt(VECTOR3_SERIALIZER)
                        .writeFloat(translation[0])
                        .writeFloat(translation[1])
                        .writeFloat(translation[2]);
            }
            output.writeByte(DISPLAY_SCALE_INDEX)
                    .writeVarInt(VECTOR3_SERIALIZER)
                    .writeFloat(scale[0])
                    .writeFloat(scale[1])
                    .writeFloat(scale[2]);
            if (turned) {
                output.writeByte(DISPLAY_LEFT_ROTATION_INDEX)
                        .writeVarInt(QUATERNION_SERIALIZER)
                        .writeFloat(rotation[0])
                        .writeFloat(rotation[1])
                        .writeFloat(rotation[2])
                        .writeFloat(rotation[3]);
            }
            output.writeByte(DISPLAY_VIEW_RANGE_INDEX)
                    .writeVarInt(FLOAT_SERIALIZER)
                    .writeFloat(ITEM_DISPLAY_VIEW_RANGE)
                    .writeByte(END_OF_ENTITY_DATA);
        });
    }

    public byte[] moveDisplay(int entityId, float[] translation, float[] rotation, float[] scale, int ticks)
            throws JavaProtocolException {
        requireEntityId(entityId);
        if (translation.length != 3 || rotation.length != 4 || scale.length != 3 || ticks < 0) {
            throw new IllegalArgumentException("a translation, a quaternion, a scale and a time are needed");
        }
        for (float[] part : new float[][] {translation, rotation, scale}) {
            for (float value : part) {
                requireFinite(value, "display");
            }
        }
        return packet(JavaConnectionPhase.PLAY, 0x63, output -> {
            output.writeVarInt(entityId)
                    .writeByte(DISPLAY_INTERPOLATION_DELAY_INDEX).writeVarInt(INT_SERIALIZER).writeVarInt(0)
                    .writeByte(DISPLAY_INTERPOLATION_DURATION_INDEX).writeVarInt(INT_SERIALIZER).writeVarInt(ticks)
                    .writeByte(ITEM_DISPLAY_TRANSLATION_INDEX).writeVarInt(VECTOR3_SERIALIZER);
            for (float value : translation) {
                output.writeFloat(value);
            }
            output.writeByte(DISPLAY_SCALE_INDEX).writeVarInt(VECTOR3_SERIALIZER);
            for (float value : scale) {
                output.writeFloat(value);
            }
            output.writeByte(DISPLAY_LEFT_ROTATION_INDEX).writeVarInt(QUATERNION_SERIALIZER);
            for (float value : rotation) {
                output.writeFloat(value);
            }
            output.writeByte(END_OF_ENTITY_DATA);
        });
    }

    private static final int DISPLAY_INTERPOLATION_DELAY_INDEX = 8;
    private static final int DISPLAY_INTERPOLATION_DURATION_INDEX = 9;
    private static final int DISPLAY_TURN_DURATION_INDEX = 10;

    /** {@code Display.DATA_TRANSLATION_ID}, which moves the model after it is turned and scaled. */
    private static final int ITEM_DISPLAY_TRANSLATION_INDEX = 11;

    /** {@code Display.DATA_LEFT_ROTATION_ID}, which turns the model before it is scaled. */
    private static final int DISPLAY_LEFT_ROTATION_INDEX = 13;
    /** {@code EntityDataSerializers.QUATERNION}: four floats, x, y, z then w. */
    private static final int QUATERNION_SERIALIZER = 40;

    /** {@code Display$ItemDisplay.DATA_ITEM_STACK_ID}, the first index after {@code Display}'s fifteen. */
    private static final int ITEM_DISPLAY_ITEM_INDEX = 23;
    /** {@code Display$ItemDisplay.DATA_ITEM_DISPLAY_ID}. */
    private static final int ITEM_DISPLAY_CONTEXT_INDEX = 24;
    /** {@code ItemDisplayContext.FIXED}, the ninth: the way an item frame draws what is in it. */
    private static final int ITEM_DISPLAY_CONTEXT_FIXED = 8;
    /**
     * How far an item display is drawn from, in units of sixty-four blocks.
     *
     * <p>The same as a text display's and for the same reason: a plaza's statues and signage are
     * looked at from across the plaza, and Java's own default of one would take them away at
     * sixty-four blocks where a Bedrock client still draws them.
     */
    private static final float ITEM_DISPLAY_VIEW_RANGE = 4.0f;

    /** {@code Display$TextDisplay.DATA_BACKGROUND_COLOR_ID}. */
    private static final int TEXT_DISPLAY_BACKGROUND_COLOUR_INDEX = 25;
    /** {@code Display$TextDisplay.DATA_TEXT_OPACITY_ID}. */
    private static final int TEXT_DISPLAY_OPACITY_INDEX = 26;
    /** {@code Display$TextDisplay.DATA_STYLE_FLAGS_ID}. */
    private static final int TEXT_DISPLAY_STYLE_FLAGS_INDEX = 27;
    /** {@code Display$TextDisplay.INITIAL_BACKGROUND}: a quarter-opaque black panel. */
    private static final int TEXT_DISPLAY_BACKGROUND = 1_073_741_824;
    /** The opacity the game starts a text display at, where anything negative means fully opaque. */
    private static final int TEXT_DISPLAY_OPAQUE = -1;

    /** {@code EntityDataSerializers.INT}, the second registered. */
    private static final int INT_SERIALIZER = 1;
    /** {@code EntityDataSerializers.FLOAT}, the fourth registered. */
    private static final int FLOAT_SERIALIZER = 3;

    /**
     * How far a text display is drawn from, in units of sixty-four blocks.
     *
     * <p>Java's default is one, so a hologram vanishes at sixty-four blocks. Bedrock's floating text
     * is a name tag, which its client draws far further than that, and a plaza's signage read from
     * across the plaza is the whole point of it.
     */
    private static final float TEXT_DISPLAY_VIEW_RANGE = 4.0F;

    private static void writeBooleanField(JavaPacketWriter output, int index, Boolean value)
            throws JavaProtocolException {
        if (value != null) {
            output.writeByte(index).writeVarInt(BOOLEAN_SERIALIZER).writeBoolean(value);
        }
    }

    /**
     * Resource Pack Push {@code 0x51}: where a pack is, and what it should hash to.
     *
     * <p>Java's own pack handling is a URL <em>the client fetches for itself</em>. Nothing is served
     * from this side and no socket is opened for it - which is the whole reason this route was built
     * before the one where the proxy hosts the file, because a listening socket on a proxy is a
     * security question and an address is not.
     *
     * <p>The hash is what stops a client re-downloading the pack at every join. It may be empty, and
     * an empty one costs the player the download each time rather than failing.
     *
     * @param packId   names the pack so it can be replaced or popped later
     * @param required whether a client that refuses it is disconnected
     * @param prompt   the line shown in the accept dialog, or null for the client's own wording
     */
    public byte[] resourcePackPush(
            UUID packId, String url, String hash, boolean required, Java776Text prompt)
            throws JavaProtocolException {
        Objects.requireNonNull(packId, "packId");
        Objects.requireNonNull(url, "url");
        String checksum = hash == null ? "" : hash;
        if (checksum.length() > MAX_PACK_HASH_LENGTH) {
            throw new IllegalArgumentException(
                    "a pack hash is longer than " + MAX_PACK_HASH_LENGTH + " characters");
        }
        byte[] message = prompt == null ? null : prompt.toNbt();
        return packet(JavaConnectionPhase.PLAY, 0x51, output -> {
            output.writeUuid(packId)
                    .writeString(url, MAX_PACK_URL_LENGTH)
                    .writeString(checksum, MAX_PACK_HASH_LENGTH)
                    .writeBoolean(required)
                    .writeBoolean(message != null);
            if (message != null) {
                output.writeBytes(message);
            }
        });
    }

    /** Resource Pack Pop {@code 0x50}: forget one pack, or every pack when none is named. */
    public byte[] resourcePackPop(UUID packId) throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x50, output -> {
            output.writeBoolean(packId != null);
            if (packId != null) {
                output.writeUuid(packId);
            }
        });
    }

    /** {@code ClientboundResourcePackPushPacket.MAX_HASH_LENGTH}: a SHA-1 in hex and nothing longer. */
    private static final int MAX_PACK_HASH_LENGTH = 40;

    /** A URL is a string like any other; this is the bound rather than a rule about addresses. */
    private static final int MAX_PACK_URL_LENGTH = 32_767;

    /**
     * Set Title Text {@code 0x72}: the large line across the middle of the screen, and the packet
     * that makes a title appear.
     *
     * <p>The three that follow are one component and nothing else, and each is a different place on
     * the screen rather than a different kind of message. A subtitle on its own draws nothing - it
     * is held until a title is set, and both are then drawn with whatever animation was last given.
     */
    public byte[] setTitleText(Java776Text title) throws JavaProtocolException {
        Objects.requireNonNull(title, "title");
        byte[] component = title.toNbt();
        return packet(JavaConnectionPhase.PLAY, 0x72, output -> output.writeBytes(component));
    }

    /** Set Subtitle Text {@code 0x70}: the smaller line under a title. */
    public byte[] setSubtitleText(Java776Text subtitle) throws JavaProtocolException {
        Objects.requireNonNull(subtitle, "subtitle");
        byte[] component = subtitle.toNbt();
        return packet(JavaConnectionPhase.PLAY, 0x70, output -> output.writeBytes(component));
    }

    /** Set Action Bar Text {@code 0x57}: the line above the hotbar, drawn as soon as it arrives. */
    public byte[] setActionBarText(Java776Text text) throws JavaProtocolException {
        Objects.requireNonNull(text, "text");
        byte[] component = text.toNbt();
        return packet(JavaConnectionPhase.PLAY, 0x57, output -> output.writeBytes(component));
    }

    /**
     * Set Titles Animation {@code 0x73}: how long a title fades in, stays and fades out, in ticks.
     *
     * <p><b>Three plain big-endian ints, not VarInts.</b> Read off the game encoding one; a VarInt
     * triple is shorter and would have been the natural guess, and would have desynchronised
     * everything after it in the stream.
     */
    public byte[] setTitlesAnimation(int fadeIn, int stay, int fadeOut) throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x73, output -> output
                .writeInt(fadeIn)
                .writeInt(stay)
                .writeInt(fadeOut));
    }

    /**
     * Clear Titles {@code 0x0e}: takes down whatever title is on screen.
     *
     * <p>{@code resetTimes} also puts the animation back to the client's defaults, which is the
     * difference between the other edition's own clear and its reset.
     */
    public byte[] clearTitles(boolean resetTimes) throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x0e, output -> output.writeBoolean(resetTimes));
    }

    /**
     * The operations of Boss Event {@code 0x09}, in the order the game's own enum declares them,
     * which is what their numbering means on the wire.
     */
    public static final int BOSS_EVENT_ADD = 0;
    public static final int BOSS_EVENT_REMOVE = 1;
    public static final int BOSS_EVENT_UPDATE_PROGRESS = 2;
    public static final int BOSS_EVENT_UPDATE_NAME = 3;
    public static final int BOSS_EVENT_UPDATE_STYLE = 4;
    public static final int BOSS_EVENT_UPDATE_PROPERTIES = 5;

    /** Java's bar colours: pink, blue, red, green, yellow, purple, white. Seven of them. */
    public static final int BOSS_BAR_COLOURS = 7;
    /** Java's bar overlays: whole, then notched into 6, 10, 12 and 20. */
    public static final int BOSS_BAR_OVERLAYS = 5;

    /** The property bits of a boss bar, one byte of them. */
    public static final int BOSS_BAR_DARKEN_SCREEN = 0x01;
    public static final int BOSS_BAR_PLAY_MUSIC = 0x02;
    public static final int BOSS_BAR_CREATE_FOG = 0x04;

    /**
     * Boss Event {@code 0x09}, adding a bar.
     *
     * <p>Every operation is the bar's own id and an operation number, and then only the fields that
     * operation changes - so a bar is created once and then nudged, rather than restated.
     *
     * @param progress how full the bar is drawn, {@code 0..1}
     * @param colour one of {@link #BOSS_BAR_COLOURS}
     * @param overlay one of {@link #BOSS_BAR_OVERLAYS}
     * @param properties the darken, music and fog bits
     */
    public byte[] bossBarAdd(
            UUID barId,
            Java776Text name,
            float progress,
            int colour,
            int overlay,
            int properties
    ) throws JavaProtocolException {
        Objects.requireNonNull(barId, "barId");
        Objects.requireNonNull(name, "name");
        byte[] component = name.toNbt();
        int checkedColour = requireBossBarColour(colour);
        int checkedOverlay = requireBossBarOverlay(overlay);
        int checkedProperties = requireBossBarProperties(properties);
        float checkedProgress = requireProgress(progress);
        return packet(JavaConnectionPhase.PLAY, 0x09, output -> output
                .writeUuid(barId)
                .writeVarInt(BOSS_EVENT_ADD)
                .writeBytes(component)
                .writeFloat(checkedProgress)
                .writeVarInt(checkedColour)
                .writeVarInt(checkedOverlay)
                .writeByte(checkedProperties));
    }

    /** Boss Event {@code 0x09}, taking a bar down. */
    public byte[] bossBarRemove(UUID barId) throws JavaProtocolException {
        Objects.requireNonNull(barId, "barId");
        return packet(JavaConnectionPhase.PLAY, 0x09, output -> output.writeUuid(barId).writeVarInt(BOSS_EVENT_REMOVE));
    }

    /** Boss Event {@code 0x09}, moving how full a bar is drawn. */
    public byte[] bossBarProgress(UUID barId, float progress) throws JavaProtocolException {
        Objects.requireNonNull(barId, "barId");
        float checked = requireProgress(progress);
        return packet(JavaConnectionPhase.PLAY, 0x09, output -> output
                .writeUuid(barId)
                .writeVarInt(BOSS_EVENT_UPDATE_PROGRESS)
                .writeFloat(checked));
    }

    /** Boss Event {@code 0x09}, renaming a bar. */
    public byte[] bossBarName(UUID barId, Java776Text name) throws JavaProtocolException {
        Objects.requireNonNull(barId, "barId");
        Objects.requireNonNull(name, "name");
        byte[] component = name.toNbt();
        return packet(JavaConnectionPhase.PLAY, 0x09, output -> output
                .writeUuid(barId)
                .writeVarInt(BOSS_EVENT_UPDATE_NAME)
                .writeBytes(component));
    }

    /** Boss Event {@code 0x09}, recolouring a bar or changing how it is notched. */
    public byte[] bossBarStyle(UUID barId, int colour, int overlay) throws JavaProtocolException {
        Objects.requireNonNull(barId, "barId");
        int checkedColour = requireBossBarColour(colour);
        int checkedOverlay = requireBossBarOverlay(overlay);
        return packet(JavaConnectionPhase.PLAY, 0x09, output -> output
                .writeUuid(barId)
                .writeVarInt(BOSS_EVENT_UPDATE_STYLE)
                .writeVarInt(checkedColour)
                .writeVarInt(checkedOverlay));
    }

    /** Boss Event {@code 0x09}, changing the sky, the music and the fog a bar brings with it. */
    public byte[] bossBarProperties(UUID barId, int properties) throws JavaProtocolException {
        Objects.requireNonNull(barId, "barId");
        int checked = requireBossBarProperties(properties);
        return packet(JavaConnectionPhase.PLAY, 0x09, output -> output
                .writeUuid(barId)
                .writeVarInt(BOSS_EVENT_UPDATE_PROPERTIES)
                .writeByte(checked));
    }

    private static int requireBossBarColour(int colour) {
        if (colour < 0 || colour >= BOSS_BAR_COLOURS) {
            throw new IllegalArgumentException("a bar colour is 0.." + (BOSS_BAR_COLOURS - 1));
        }
        return colour;
    }

    private static int requireBossBarOverlay(int overlay) {
        if (overlay < 0 || overlay >= BOSS_BAR_OVERLAYS) {
            throw new IllegalArgumentException("a bar overlay is 0.." + (BOSS_BAR_OVERLAYS - 1));
        }
        return overlay;
    }

    private static int requireBossBarProperties(int properties) {
        int known = BOSS_BAR_DARKEN_SCREEN | BOSS_BAR_PLAY_MUSIC | BOSS_BAR_CREATE_FOG;
        if ((properties & ~known) != 0) {
            throw new IllegalArgumentException("a bar property bit outside the three known ones");
        }
        return properties;
    }

    private static float requireProgress(float progress) {
        if (!Float.isFinite(progress) || progress < 0f || progress > 1f) {
            throw new IllegalArgumentException("bar progress is outside 0..1");
        }
        return progress;
    }

    /** The kinds of node a command tree is built from, numbered as the low two bits of its flags. */
    public static final int COMMAND_NODE_ROOT = 0;
    public static final int COMMAND_NODE_LITERAL = 1;
    public static final int COMMAND_NODE_ARGUMENT = 2;

    /** The flag bits above the node kind, each read off the game encoding a tree that has it. */
    private static final int COMMAND_NODE_EXECUTABLE = 0x04;
    private static final int COMMAND_NODE_REDIRECT = 0x08;
    private static final int COMMAND_NODE_SUGGESTIONS = 0x10;

    /** A policy cap on one tree. Vanilla's own is about a thousand nodes with no enums expanded. */
    public static final int MAX_COMMAND_NODES = 32_768;

    /** The suggestion provider that asks the server what may go here, rather than deciding alone. */
    public static final String ASK_SERVER = "minecraft:ask_server";

    /** {@code StringArgumentType}'s three kinds, in the order its own enum declares them. */
    public static final int STRING_WORD = 0;
    public static final int STRING_QUOTABLE = 1;
    public static final int STRING_GREEDY = 2;

    /**
     * One argument parser: which one, and the properties that parser carries.
     *
     * <p>Both halves came out of the game encoding a node that uses the parser - the id from its
     * {@code minecraft:command_argument_type} registry, the properties from the bytes that followed
     * it - so a parser here is one that was seen written rather than one that was reasoned about.
     * That matters because the properties are per parser and have no shared shape: an integer
     * carries a flag byte and its bounds, an entity carries one bit-packed byte, and a message
     * carries nothing at all.
     */
    public record ArgumentParser(int typeId, byte[] properties) {
        public ArgumentParser {
            if (typeId < 0) {
                throw new IllegalArgumentException("typeId cannot be negative");
            }
            properties = properties.clone();
        }

        @Override
        public byte[] properties() {
            return properties.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof ArgumentParser parser
                    && typeId == parser.typeId
                    && Arrays.equals(properties, parser.properties);
        }

        @Override
        public int hashCode() {
            return 31 * typeId + Arrays.hashCode(properties);
        }

        @Override
        public String toString() {
            return "ArgumentParser[typeId=" + typeId + ", properties="
                    + properties.length + " bytes]";
        }

        private static final int STRING_TYPE = 5;
        private static final int POSITION_TYPE = 10;

        /** {@code brigadier:bool}, which carries no properties. */
        public static ArgumentParser bool() {
            return new ArgumentParser(0, new byte[0]);
        }

        /** {@code brigadier:float}, unbounded. */
        public static ArgumentParser floatNumber() {
            return new ArgumentParser(1, new byte[] {0});
        }

        /** {@code brigadier:double}, unbounded. */
        public static ArgumentParser doubleNumber() {
            return new ArgumentParser(2, new byte[] {0});
        }

        /** {@code brigadier:integer}, unbounded. */
        public static ArgumentParser integer() {
            return new ArgumentParser(3, new byte[] {0});
        }

        /** {@code brigadier:string}, one of {@link #STRING_WORD}, quotable or greedy. */
        public static ArgumentParser string(int kind) {
            if (kind < STRING_WORD || kind > STRING_GREEDY) {
                throw new IllegalArgumentException("a string kind is 0..2");
            }
            return new ArgumentParser(5, new byte[] {(byte) kind});
        }

        /**
         * {@code minecraft:entity}: a selector, or a name.
         *
         * <p>One byte of two bits: whether it may name only one, and whether it may name only
         * players.
         */
        public static ArgumentParser entity(boolean single, boolean playersOnly) {
            int flags = (single ? 0x01 : 0) | (playersOnly ? 0x02 : 0);
            return new ArgumentParser(6, new byte[] {(byte) flags});
        }

        /** {@code minecraft:block_pos}: three coordinates, each of which may be relative. */
        public static ArgumentParser blockPosition() {
            return new ArgumentParser(8, new byte[0]);
        }

        /** {@code minecraft:vec3}: the same, but not rounded to a block. */
        public static ArgumentParser position() {
            return new ArgumentParser(POSITION_TYPE, new byte[0]);
        }

        /** {@code minecraft:message}: the rest of the line, with selectors in it resolved. */
        public static ArgumentParser message() {
            return new ArgumentParser(20, new byte[0]);
        }

        /**
         * Whether this parser eats the rest of the line, and so may have nothing after it.
         *
         * <p>A node after a greedy one can never be reached, and a client that meets one draws the
         * argument help for a command it can never complete.
         */
        public boolean isGreedy() {
            return typeId == 20
                    || typeId == 5 && properties.length == 1 && properties[0] == STRING_GREEDY;
        }
    }

    /**
     * One node of a Java command tree.
     *
     * <p>Java's commands are a graph rather than a list: a root whose children are the command
     * words, each of those with the arguments that may follow it, and a node may point at another
     * instead of repeating it. {@code children} and {@code redirect} are indices into the same list
     * this node is in.
     *
     * @param kind root, literal or argument
     * @param name the word, or the argument's own name; null for the root
     * @param executable whether the command may be run with nothing after this node
     * @param redirect the node this one continues at, or {@code -1}
     * @param parser what an argument node parses; null for the other two kinds
     * @param suggestions the provider that completes an argument, or null to leave it to the client
     */
    public record CommandNode(
            int kind,
            String name,
            boolean executable,
            int redirect,
            List<Integer> children,
            ArgumentParser parser,
            String suggestions
    ) {
        public CommandNode {
            if (kind < COMMAND_NODE_ROOT || kind > COMMAND_NODE_ARGUMENT) {
                throw new IllegalArgumentException("a node kind is 0..2");
            }
            if (kind == COMMAND_NODE_ROOT) {
                if (name != null) {
                    throw new IllegalArgumentException("the root has no name");
                }
            } else if (name == null || name.isEmpty()) {
                throw new IllegalArgumentException("a named node needs a name");
            }
            if (kind == COMMAND_NODE_ARGUMENT) {
                Objects.requireNonNull(parser, "parser");
            } else if (parser != null) {
                throw new IllegalArgumentException("only an argument node parses anything");
            }
            if (suggestions != null && kind != COMMAND_NODE_ARGUMENT) {
                throw new IllegalArgumentException("only an argument node is completed");
            }
            children = List.copyOf(children);
        }

        public static CommandNode root(List<Integer> children) {
            return new CommandNode(COMMAND_NODE_ROOT, null, false, -1, children, null, null);
        }

        public static CommandNode literal(String word, boolean executable, List<Integer> children) {
            return new CommandNode(COMMAND_NODE_LITERAL, word, executable, -1, children, null, null);
        }

        /**
         * A second word for the same command, which continues at the node it points to rather than
         * repeating everything under it.
         */
        public static CommandNode alias(String word, boolean executable, int target) {
            if (target < 0) {
                throw new IllegalArgumentException("an alias points at a node");
            }
            return new CommandNode(
                    COMMAND_NODE_LITERAL, word, executable, target, List.of(), null, null);
        }

        public static CommandNode argument(
                String name,
                boolean executable,
                List<Integer> children,
                ArgumentParser parser,
                String suggestions) {
            return new CommandNode(
                    COMMAND_NODE_ARGUMENT, name, executable, -1, children, parser, suggestions);
        }
    }

    /**
     * Commands {@code 0x10}: the whole command tree, sent once per backend.
     *
     * <p>The nodes are written in order and then the index of the root, because a node names its
     * children by index and the root is not required to be the first of them.
     */
    public byte[] commands(List<CommandNode> nodes) throws JavaProtocolException {
        Objects.requireNonNull(nodes, "nodes");
        List<CommandNode> copy = List.copyOf(nodes);
        if (copy.isEmpty()) {
            throw new IllegalArgumentException("a command tree needs at least its root");
        }
        if (copy.size() > MAX_COMMAND_NODES) {
            throw new IllegalArgumentException(
                    "a command tree cannot hold more than " + MAX_COMMAND_NODES + " nodes");
        }
        int rootIndex = -1;
        for (int index = 0; index < copy.size(); index++) {
            CommandNode node = copy.get(index);
            if (node.kind() == COMMAND_NODE_ROOT) {
                if (rootIndex >= 0) {
                    throw new IllegalArgumentException("a command tree has one root");
                }
                rootIndex = index;
            }
            for (int child : node.children()) {
                requireNodeIndex(child, copy.size(), "child");
            }
            if (node.redirect() >= 0) {
                requireNodeIndex(node.redirect(), copy.size(), "redirect");
            }
        }
        if (rootIndex < 0) {
            throw new IllegalArgumentException("a command tree has a root");
        }
        int root = rootIndex;
        return packet(JavaConnectionPhase.PLAY, 0x10, output -> {
            output.writeVarInt(copy.size());
            for (CommandNode node : copy) {
                writeCommandNode(output, node);
            }
            output.writeVarInt(root);
        });
    }

    private void writeCommandNode(JavaPacketWriter output, CommandNode node)
            throws JavaProtocolException {
        int flags = node.kind();
        if (node.executable()) {
            flags |= COMMAND_NODE_EXECUTABLE;
        }
        if (node.redirect() >= 0) {
            flags |= COMMAND_NODE_REDIRECT;
        }
        if (node.suggestions() != null) {
            flags |= COMMAND_NODE_SUGGESTIONS;
        }
        output.writeByte(flags);
        output.writeVarInt(node.children().size());
        for (int child : node.children()) {
            output.writeVarInt(child);
        }
        // The redirect sits between the children and the name, which is not where reading the
        // fields off a node in declaration order would put it.
        if (node.redirect() >= 0) {
            output.writeVarInt(node.redirect());
        }
        if (node.kind() != COMMAND_NODE_ROOT) {
            output.writeString(node.name(), 32_767);
        }
        if (node.kind() == COMMAND_NODE_ARGUMENT) {
            writeParser(output, node.parser());
            if (node.suggestions() != null) {
                if (wire.atLeast(JavaWireVersion.PROTOCOL_778)) {
                    output.writeVarInt(wire.registryId("minecraft:command_suggestion_type", node.suggestions()));
                } else {
                    output.writeString(node.suggestions(), MAX_IDENTIFIER_CHARACTERS);
                }
            }
        }
    }

    private void writeParser(JavaPacketWriter output, ArgumentParser parser) throws JavaProtocolException {
        String registry = "minecraft:command_argument_type";
        if (parser.typeId() == ArgumentParser.STRING_TYPE && wire.atLeast(JavaWireVersion.PROTOCOL_778)) {
            output.writeVarInt(switch (parser.properties()[0]) {
                case STRING_WORD -> wire.map(registry, parser.typeId());
                case STRING_GREEDY -> wire.registryId(registry, "minecraft:greedy_string");
                default -> wire.registryId(registry, "minecraft:quoted_string");
            });
            return;
        }
        output.writeVarInt(wire.map(registry, parser.typeId()));
        output.writeBytes(parser.properties());
        if (parser.typeId() == ArgumentParser.POSITION_TYPE && wire.atLeast(JavaWireVersion.PROTOCOL_778)) {
            output.writeBoolean(true);
        }
    }

    private static void requireNodeIndex(int index, int size, String what) {
        if (index < 0 || index >= size) {
            throw new IllegalArgumentException("a command node " + what + " is outside the tree");
        }
    }

    /** A policy cap on one completion answer, well above what a list can usefully draw. */
    public static final int MAX_COMMAND_SUGGESTIONS = 1024;

    /** One completion: what to put there, and the note drawn beside it. */
    public record CommandSuggestion(String text, Java776Text tooltip) {
        public CommandSuggestion {
            Objects.requireNonNull(text, "text");
        }

        public CommandSuggestion(String text) {
            this(text, null);
        }
    }

    /**
     * Command Suggestions {@code 0x0f}: the answer to one completion request.
     *
     * <p>{@code transactionId} is the client's own number for the request, and the answer is
     * discarded if it does not match the request still outstanding. {@code start} and {@code length}
     * say which characters of what the player typed the suggestions replace.
     */
    public byte[] commandSuggestions(
            int transactionId, int start, int length, List<CommandSuggestion> suggestions)
            throws JavaProtocolException {
        Objects.requireNonNull(suggestions, "suggestions");
        if (start < 0 || length < 0) {
            throw new IllegalArgumentException("a completion range cannot be negative");
        }
        List<CommandSuggestion> copy = List.copyOf(suggestions);
        if (copy.size() > MAX_COMMAND_SUGGESTIONS) {
            throw new IllegalArgumentException(
                    "more than " + MAX_COMMAND_SUGGESTIONS + " completions");
        }
        List<byte[]> tooltips = new ArrayList<>(copy.size());
        for (CommandSuggestion suggestion : copy) {
            tooltips.add(suggestion.tooltip() == null ? null : suggestion.tooltip().toNbt());
        }
        return packet(JavaConnectionPhase.PLAY, 0x0f, output -> {
            output.writeVarInt(transactionId).writeVarInt(start).writeVarInt(length)
                    .writeVarInt(copy.size());
            for (int index = 0; index < copy.size(); index++) {
                output.writeString(copy.get(index).text(), 32_767);
                byte[] tooltip = tooltips.get(index);
                output.writeBoolean(tooltip != null);
                if (tooltip != null) {
                    output.writeBytes(tooltip);
                }
            }
        });
    }

    /** Set Held Slot {@code 0x69}: which of the nine hotbar slots the player is holding. */
    public byte[] setHeldSlot(int slot) throws JavaProtocolException {
        if (slot < 0 || slot > 8) {
            throw new IllegalArgumentException("a hotbar slot is 0..8");
        }
        return packet(JavaConnectionPhase.PLAY, 0x69, output -> output.writeVarInt(slot));
    }

    /**
     * One item stack, in the optional form every inventory packet uses.
     *
     * <p>An empty stack is a single {@code 0} and nothing else. A stack is its count, then the item
     * as its plain registry id, then its data components: an added count and a removed count, both
     * zero here, which is a stack with nothing changed about it.
     *
     * <p><b>The id is written as it is, not with one added to it.</b> {@code Item.STREAM_CODEC} is
     * {@code ByteBufCodecs.holderRegistry}, whose name suggests the {@code id + 1} form where zero
     * would mean an inline value - and it is not that: it delegates to {@code registry(...)}, which
     * writes {@code IdMap.getIdOrThrow} as a plain VarInt. The {@code +1} belongs to the codecs that
     * really can carry an inline holder. Getting it wrong costs nothing visible on the wire and is
     * plain on screen: every item is drawn as the next one in the registry, so a bow became an
     * arrow, a compass a recovery compass and a diamond sword a diamond shovel.
     */
    private void writeItem(JavaPacketWriter output, ItemStack item)
            throws JavaProtocolException {
        if (item == null || item.count() <= 0) {
            output.writeVarInt(0);
            return;
        }
        output.writeVarInt(item.count()).writeVarInt(wire.item(item.itemId()));
        String model = drawable(item.itemModel()) ? item.itemModel() : null;
        ItemExtra extra = item.extra() instanceof ItemExtra.Equippable worn
                && !drawable(worn.asset() != null ? worn.asset() : item.itemModel() != null ? item.itemModel() : "minecraft:")
                ? null : item.extra();
        int added = (item.customName() == null ? 0 : 1)
                + (item.lore().isEmpty() ? 0 : 1)
                + (model == null ? 0 : 1)
                + (item.enchantments().isEmpty() ? 0 : 1)
                + (item.damage() == 0 ? 0 : 1)
                + (extra == null ? 0 : extra.components());
        if (added == 0) {
            output.writeVarInt(0).writeVarInt(0);
            return;
        }
        // A patch is written as the two counts - added, then removed - and then the components
        // themselves, each named by its registry id and followed by its own value.
        output.writeVarInt(added).writeVarInt(0);
        if (item.customName() != null) {
            output.writeVarInt(component(CUSTOM_NAME_COMPONENT)).writeBytes(
                    item.uprightName() ? item.customName().toNbtUpright() : item.customName().toNbt());
        }
        if (model != null) {
            output.writeVarInt(component(ITEM_MODEL_COMPONENT))
                    .writeString(model, MAX_IDENTIFIER_CHARACTERS);
        }
        if (!item.lore().isEmpty()) {
            output.writeVarInt(component(LORE_COMPONENT)).writeVarInt(item.lore().size());
            for (Java776Text line : item.lore()) {
                output.writeBytes(line.toNbt());
            }
        }
        if (item.damage() != 0) {
            output.writeVarInt(component(DAMAGE_COMPONENT)).writeVarInt(item.damage());
        }
        if (extra != null) {
            writeExtra(output, extra);
        }
        if (!item.enchantments().isEmpty()) {
            output.writeVarInt(component(ENCHANTMENTS_COMPONENT)).writeVarInt(item.enchantments().size());
            for (ItemEnchantment enchantment : item.enchantments()) {
                output.writeVarInt(wire.map("minecraft:enchantment", enchantment.enchantmentId()))
                        .writeVarInt(enchantment.level());
            }
        }
    }

    private static final int MAP_ID_COMPONENT = 46;
    private static final int WRITABLE_BOOK_COMPONENT = 54;
    private static final int WRITTEN_BOOK_COMPONENT = 55;

    public sealed interface ItemExtra {
        default int components() {
            return 1;
        }

        record Armour(Integer dye, TrimIds trim) implements ItemExtra {
            public Armour {
                if (dye == null && trim == null) {
                    throw new IllegalArgumentException("armour with neither a dye nor a trim");
                }
            }

            @Override
            public int components() {
                return (dye == null ? 0 : 1) + (trim == null ? 0 : 1);
            }
        }

        record Map(int id) implements ItemExtra {
        }

        record Equippable(int slot, String asset) implements ItemExtra {
        }

        record Glint() implements ItemExtra {
        }

        record Potion(int potionId) implements ItemExtra {
        }

        record Banner(List<BannerLayer> layers) implements ItemExtra {
            public Banner {
                layers = List.copyOf(layers);
            }
        }

        record WritableBook(List<String> pages) implements ItemExtra {
            public WritableBook {
                pages = List.copyOf(pages);
            }
        }

        record WrittenBook(String title, String author, int generation, List<Java776Text> pages)
                implements ItemExtra {
            public WrittenBook {
                pages = List.copyOf(pages);
            }
        }
    }

    public record BannerLayer(int pattern, int dye) {
    }

    public record TrimIds(int material, int pattern) {
    }

    private static final int DYED_COLOR_COMPONENT = 44;
    private static final int TRIM_COMPONENT = 56;

    private static final int BANNER_PATTERNS_COMPONENT = 72;
    private static final int GLINT_COMPONENT = 21;
    private static final int EQUIPPABLE_COMPONENT = 32;

    private static void writeSound(JavaPacketWriter output, String name) throws JavaProtocolException {
        output.writeVarInt(0).writeString(name, MAX_IDENTIFIER_CHARACTERS).writeBoolean(false);
    }

    private void writeWornSound(JavaPacketWriter output, String name) throws JavaProtocolException {
        if (wire.atLeast(JavaWireVersion.PROTOCOL_778)) {
            output.writeBoolean(true);
        }
        writeSound(output, name);
    }

    private void writeExtra(JavaPacketWriter output, ItemExtra extra) throws JavaProtocolException {
        if (extra instanceof ItemExtra.Map map) {
            output.writeVarInt(component(MAP_ID_COMPONENT)).writeVarInt(map.id());
        } else if (extra instanceof ItemExtra.Armour armour) {
            if (armour.dye() != null) {
                output.writeVarInt(component(DYED_COLOR_COMPONENT)).writeInt(armour.dye());
            }
            if (armour.trim() != null) {
                output.writeVarInt(component(TRIM_COMPONENT))
                        .writeVarInt(wire.map("minecraft:trim_material", armour.trim().material()) + 1)
                        .writeVarInt(wire.map("minecraft:trim_pattern", armour.trim().pattern()) + 1);
            }
        } else if (extra instanceof ItemExtra.Equippable worn) {
            output.writeVarInt(component(EQUIPPABLE_COMPONENT)).writeVarInt(worn.slot());
            writeWornSound(output, "minecraft:item.armor.equip_generic");
            output.writeBoolean(worn.asset() != null);
            if (worn.asset() != null) {
                output.writeString(worn.asset(), MAX_IDENTIFIER_CHARACTERS);
            }
            output.writeBoolean(false).writeBoolean(false)
                    .writeBoolean(true).writeBoolean(true).writeBoolean(true)
                    .writeBoolean(false).writeBoolean(false);
            writeWornSound(output, "minecraft:item.shears.snip");
        } else if (extra instanceof ItemExtra.Glint) {
            output.writeVarInt(component(GLINT_COMPONENT)).writeBoolean(true);
        } else if (extra instanceof ItemExtra.Potion potion) {
            output.writeVarInt(component(POTION_CONTENTS_COMPONENT))
                    .writeBoolean(true)
                    .writeVarInt(wire.map("minecraft:potion", potion.potionId()))
                    .writeBoolean(false)
                    .writeVarInt(0)
                    .writeBoolean(false);
        } else if (extra instanceof ItemExtra.Banner banner) {
            output.writeVarInt(component(BANNER_PATTERNS_COMPONENT)).writeVarInt(banner.layers().size());
            for (BannerLayer layer : banner.layers()) {
                output.writeVarInt(wire.map("minecraft:banner_pattern", layer.pattern()) + 1)
                        .writeVarInt(layer.dye());
            }
        } else if (extra instanceof ItemExtra.WritableBook book) {
            output.writeVarInt(component(WRITABLE_BOOK_COMPONENT)).writeVarInt(book.pages().size());
            for (String page : book.pages()) {
                output.writeString(page, 1024).writeBoolean(false);
            }
        } else if (extra instanceof ItemExtra.WrittenBook book) {
            output.writeVarInt(component(WRITTEN_BOOK_COMPONENT))
                    .writeString(book.title(), 32)
                    .writeBoolean(false)
                    .writeString(book.author(), MAX_IDENTIFIER_CHARACTERS)
                    .writeVarInt(book.generation())
                    .writeVarInt(book.pages().size());
            for (Java776Text page : book.pages()) {
                output.writeBytes(page.toNbt()).writeBoolean(false);
            }
            output.writeBoolean(true);
        }
    }

    public record MapIcon(int type, byte x, byte y, int rotation) {
    }

    public record MapPatch(int startX, int startY, int width, int height, byte[] pixels) {
        public MapPatch {
            pixels = pixels.clone();
        }

        @Override
        public byte[] pixels() {
            return pixels.clone();
        }
    }

    public byte[] mapItemData(int mapId, int scale, boolean locked, List<MapIcon> icons, MapPatch patch)
            throws JavaProtocolException {
        List<MapIcon> copy = List.copyOf(icons);
        return packet(JavaConnectionPhase.PLAY, 0x33, output -> {
            output.writeVarInt(mapId).writeByte(scale).writeBoolean(locked).writeBoolean(true)
                    .writeVarInt(copy.size());
            for (MapIcon icon : copy) {
                output.writeVarInt(wire.map("minecraft:map_decoration_type", icon.type()))
                        .writeByte(icon.x() & 0xff)
                        .writeByte(icon.y() & 0xff)
                        .writeByte(icon.rotation())
                        .writeBoolean(false);
            }
            if (patch == null) {
                output.writeByte(0);
                return;
            }
            byte[] pixels = patch.pixels();
            output.writeByte(patch.width()).writeByte(patch.height())
                    .writeByte(patch.startX()).writeByte(patch.startY())
                    .writeVarInt(pixels.length).writeBytes(pixels);
        });
    }

    public byte[] openBook(int hand) throws JavaProtocolException {
        return packet(JavaConnectionPhase.PLAY, 0x3a, output -> output.writeVarInt(hand));
    }

    /** A data component's 776 id as this connection's release numbers it. */
    private int component(int id) {
        return wire.map("minecraft:data_component_type", id);
    }

    /**
     * {@code minecraft:damage}, the fourth component registered: how worn a tool is, as a VarInt.
     *
     * <p><b>How much wear it takes to break is not sent with it, and does not need to be.</b> Java
     * keeps {@code max_damage} on the item itself and draws the bar as one over the other, so an
     * item's own maximum is already right on the client for every vanilla tool; and an item that
     * has no maximum - a banner, a stack of paper - draws no bar at all whatever damage it is
     * given, because {@code ItemStack.isDamageableItem} asks for the maximum first. So a value that
     * turns out not to be wear is inert rather than wrong, which is what makes it safe to forward
     * the field without a table of every damageable item in the game.
     */
    private static final int DAMAGE_COMPONENT = 3;

    private static final int POTION_CONTENTS_COMPONENT = 51;

    /**
     * {@code minecraft:custom_name}'s index in the data-component registry, which is what names it
     * on the wire. Its value is a component in the same NBT form every other component uses.
     */
    private static final int CUSTOM_NAME_COMPONENT = 6;

    /**
     * {@code minecraft:item_model}, the eleventh component registered.
     *
     * <p>A namespaced id naming the model a resource pack supplies. It is what makes an operator's
     * pack able to draw a backend's own item as itself rather than as the placeholder it stands in
     * as, and it is written as a plain identifier string.
     */
    private static final int ITEM_MODEL_COMPONENT = 10;

    /**
     * {@code minecraft:lore}, the twelfth component registered: a length-prefixed list of components.
     *
     * <p>Both these ids come from the order {@code DataComponents} declares its fields in, read out
     * of the pinned client jar. {@code custom_name} lands on 6 by the same count, which is the id
     * this file already had and knew to be right.
     */
    private static final int LORE_COMPONENT = 11;

    /**
     * {@code minecraft:enchantments}, the fourteenth component registered.
     *
     * <p>Its value is a map written as a count and then that many pairs of an enchantment and a
     * level. The enchantment is a registry reference into {@code minecraft:enchantment} - a
     * <em>dynamic</em> registry, so the number is a position in the list this side itself sent the
     * client at join, and {@code Java776Facts.enchantmentId} is the only place that knows it.
     *
     * <p>The id 13 is counted the same way {@code custom_name} 6, {@code item_model} 10 and
     * {@code lore} 11 were - the order {@code DataComponents} declares its fields in, read out of
     * the pinned client jar - and the three this file already had right are what make the fourth
     * checked rather than hoped for.
     *
     * <p>There is no "show in tooltip" flag beside it any more: that moved into
     * {@code tooltip_display} and is not part of this component's shape, which is exactly the kind
     * of thing a remembered wire format gets wrong. {@code ItemEnchantments.STREAM_CODEC} is one
     * map and nothing else.
     */
    private static final int ENCHANTMENTS_COMPONENT = 13;

    /** One enchantment on an item: the registry index of the enchantment and the level of it. */
    public record ItemEnchantment(int enchantmentId, int level) {
        public ItemEnchantment {
            if (enchantmentId < 0) {
                throw new IllegalArgumentException("enchantmentId cannot be negative");
            }
            if (level < 1 || level > MAX_ENCHANTMENT_LEVEL) {
                throw new IllegalArgumentException("level is 1.." + MAX_ENCHANTMENT_LEVEL);
            }
        }
    }

    /**
     * The highest level an enchantment may carry, which is the game's own bound.
     *
     * <p>{@code ItemEnchantments.LEVEL_CODEC} is {@code Codec.intRange(1, 255)}, so a level outside
     * it is a stack a vanilla server could never have made and one this side will not forward.
     */
    public static final int MAX_ENCHANTMENT_LEVEL = 255;

    /** More enchantments than any item in the game carries; a bound on a list from the wire. */
    public static final int MAX_ENCHANTMENTS = 64;

    /**
     * One Java item stack: how many, of what, what it is called, what it says, and what draws it.
     *
     * <p>The name and the lore are how a Bedrock item that Java has never heard of is still something
     * a player can tell apart: the placeholder is the same piece of paper for a server's coin and its
     * dungeon key, and the item's own name and description are the only things that separate them.
     * Bedrock sends both in the item's NBT and a backend that names an ordinary item - a compass
     * called "Server Selector" - is answered the same way.
     *
     * <p>{@code itemModel} is an operator's doing rather than a backend's: it names a model in a
     * resource pack the operator serves, and with one the placeholder stops looking like a
     * placeholder.
     */
    public record ItemStack(
            int itemId,
            int count,
            Java776Text customName,
            List<Java776Text> lore,
            String itemModel,
            List<ItemEnchantment> enchantments,
            int damage,
            ItemExtra extra,
            boolean uprightName) {
        public ItemStack(
                int itemId,
                int count,
                Java776Text customName,
                List<Java776Text> lore,
                String itemModel,
                List<ItemEnchantment> enchantments,
                int damage,
                ItemExtra extra) {
            this(itemId, count, customName, lore, itemModel, enchantments, damage, extra, false);
        }

        public ItemStack(
                int itemId,
                int count,
                Java776Text customName,
                List<Java776Text> lore,
                String itemModel,
                List<ItemEnchantment> enchantments,
                int damage) {
            this(itemId, count, customName, lore, itemModel, enchantments, damage, null, false);
        }

        public ItemStack(int itemId, int count) {
            this(itemId, count, null, List.of(), null, List.of(), 0);
        }

        public ItemStack(int itemId, int count, Java776Text customName) {
            this(itemId, count, customName, List.of(), null, List.of(), 0);
        }

        public ItemStack(
                int itemId,
                int count,
                Java776Text customName,
                List<Java776Text> lore,
                String itemModel) {
            this(itemId, count, customName, lore, itemModel, List.of(), 0);
        }

        public ItemStack(
                int itemId,
                int count,
                Java776Text customName,
                List<Java776Text> lore,
                String itemModel,
                List<ItemEnchantment> enchantments) {
            this(itemId, count, customName, lore, itemModel, enchantments, 0);
        }

        public ItemStack {
            if (itemId < 0) {
                throw new IllegalArgumentException("itemId cannot be negative");
            }
            if (count < 0 || count > MAX_ITEM_COUNT) {
                throw new IllegalArgumentException("count is outside 0.." + MAX_ITEM_COUNT);
            }
            lore = lore == null ? List.of() : List.copyOf(lore);
            if (lore.size() > MAX_LORE_LINES) {
                throw new IllegalArgumentException("lore is longer than " + MAX_LORE_LINES + " lines");
            }
            enchantments = enchantments == null ? List.of() : List.copyOf(enchantments);
            if (enchantments.size() > MAX_ENCHANTMENTS) {
                throw new IllegalArgumentException(
                        "an item cannot carry more than " + MAX_ENCHANTMENTS + " enchantments");
            }
            if (damage < 0) {
                throw new IllegalArgumentException("damage cannot be negative");
            }
        }
    }

    /** How many lines of lore one stack may carry, which is far past anything a player reads. */
    public static final int MAX_LORE_LINES = 64;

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

    /**
     * One packet, its id in 776's numbering renumbered for the release this connection speaks.
     *
     * <p>The phase is not decoration: every phase numbers its packets from zero, so an id alone does
     * not say which packet it is, and a release that adds one packet to play renumbers every play
     * packet after it without touching the rest.
     */
    private byte[] packet(JavaConnectionPhase phase, int packetId, FieldEncoder fields)
            throws JavaProtocolException {
        JavaPacketWriter output = new JavaPacketWriter(maxPacketBytes);
        output.writeVarInt(wire.clientbound(phase, packetId));
        fields.write(output);
        return output.toByteArray();
    }

    private String statusJson(StatusSnapshot status) {
        // The version the client itself announced when this build speaks it, and the newest one
        // otherwise - which is what makes a server list mark every supported release compatible and
        // tell anyone else the one to move to.
        JavaWireVersion shown = wire;
        return "{\"version\":{\"name\":\"" + jsonEscape(shown.minecraftVersion())
                + "\",\"protocol\":" + shown.protocol()
                + "},\"players\":{\"max\":" + status.maximumPlayers()
                + ",\"online\":" + status.onlinePlayers()
                + "},\"description\":{\"text\":\"" + jsonEscape(status.description())
                + "\"}" + (status.icon() == null ? "" : ",\"favicon\":\"" + jsonEscape(status.icon()) + "\"")
                + ",\"enforcesSecureChat\":false}";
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

    public record StatusSnapshot(String description, int maximumPlayers, int onlinePlayers, String icon) {
        public StatusSnapshot(String description, int maximumPlayers, int onlinePlayers) {
            this(description, maximumPlayers, onlinePlayers, null);
        }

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
