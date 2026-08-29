package org.endstone.endlinkjava.protocol.latest;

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
        return packet(0x52, output -> output
                .writeVarInt(spawn.dimensionTypeId())
                .writeString(spawn.world(), MAX_IDENTIFIER_CHARACTERS)
                .writeLong(spawn.hashedSeed())
                .writeByte(spawn.gameMode())
                .writeByte(spawn.previousGameMode())
                .writeBoolean(spawn.debug())
                .writeBoolean(spawn.flat())
                .writeBoolean(false)            // No death location.
                .writeVarInt(spawn.portalCooldown())
                .writeVarInt(spawn.seaLevel())
                .writeByte(dataToKeep));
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
        return packet(0x0a, output -> output.writeVarInt(difficulty).writeBoolean(locked));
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
        return packet(0x26, output -> output.writeByte(reason).writeFloat(value));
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
        return packet(0x40, output -> output
                .writeByte(flags)
                .writeFloat(flyingSpeed)
                .writeFloat(walkingSpeed));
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
        return packet(0x04, output -> output.writeVarInt(sequence));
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
        return packet(0x3b, output -> output
                .writeVarInt(containerId)
                .writeVarInt(menuType)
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
        return packet(0x6a, output -> {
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
        return packet(0x62, output -> output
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
        return packet(0x6e, output -> {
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
        return packet(0x4f, output -> {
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
        return packet(0x11, output -> output.writeVarInt(containerId));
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
        return packet(0x75, output -> output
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
        return packet(0x8c, output -> output.writeVarInt(0).writeBytes(dialogNbt));
    }

    /** Clear Dialog {@code 0x8b}: takes the question away again, and carries nothing. */
    public byte[] clearDialog() throws JavaProtocolException {
        return packet(0x8b, output -> {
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
        return packet(0x71, output -> {
            output.writeLong(gameTime);
            output.writeVarInt(copy.size());
            for (WorldClock clock : copy) {
                output.writeVarInt(clock.registryIndex())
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
        return packet(0x12, output -> {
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
        return packet(0x4a, output -> {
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
        return packet(0x3f, output -> {
            output.writeVarInt(containerId);
            writeRecipeDisplay(output, entry);
        });
    }

    private static void writeRecipeBookEntry(JavaPacketWriter output, RecipeBookEntry entry)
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
                output.writeVarInt(itemId);
            }
        }
        // Neither a notification nor a highlight: both are for a recipe just unlocked, and every
        // entry here arrives at once at the join.
        output.writeByte(0);
    }

    /** The recipe itself: what it is made of, what it makes, and where. */
    private static void writeRecipeDisplay(JavaPacketWriter output, RecipeBookEntry entry)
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

    private static void writeRecipeSlot(JavaPacketWriter output, RecipeSlot slot)
            throws JavaProtocolException {
        int[] itemIds = slot.itemIds();
        if (itemIds.length == 0) {
            output.writeVarInt(SLOT_DISPLAY_EMPTY);
            return;
        }
        if (itemIds.length == 1) {
            output.writeVarInt(SLOT_DISPLAY_ITEM).writeVarInt(itemIds[0]);
            return;
        }
        output.writeVarInt(SLOT_DISPLAY_COMPOSITE).writeVarInt(itemIds.length);
        for (int itemId : itemIds) {
            output.writeVarInt(SLOT_DISPLAY_ITEM).writeVarInt(itemId);
        }
    }

    /**
     * Recipe Book Settings {@code 0x4c}: whether each of the book's four tabs is open and filtered.
     *
     * <p>Four pairs of booleans - crafting, furnace, blast furnace and smoker - and the client wants
     * them before it will draw the book at all. Every one is false, which is the game's own default
     * for a player who has never opened it.
     */
    public byte[] recipeBookSettings() throws JavaProtocolException {
        return packet(0x4c, output -> {
            for (int setting = 0; setting < 8; setting++) {
                output.writeBoolean(false);
            }
        });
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
        return packet(0x14, output -> {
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
        return packet(0x19, output -> output
                .writeVarInt(entityId)
                .writeVarInt(damageTypeId)
                .writeVarInt(0)      // No attacker: an optional entity id, and zero is absent.
                .writeVarInt(0)      // No projectile either.
                .writeBoolean(false));
    }

    /** Hurt Animation {@code 0x2a}: the red flash, and which way the blow came from. */
    public byte[] hurtAnimation(int entityId, float yaw) throws JavaProtocolException {
        requireEntityId(entityId);
        requireFinite(yaw, "yaw");
        return packet(0x2a, output -> output.writeVarInt(entityId).writeFloat(yaw));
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
        return packet(0x22, output -> output.writeInt(entityId).writeByte(event));
    }

    /** {@code EntityEvent.DEATH}: the dying animation. The sound is sent separately. */
    public static final int ENTITY_EVENT_DEATH = 3;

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
        return packet(0x7c, output -> output
                .writeVarInt(itemEntityId)
                .writeVarInt(takerEntityId)
                .writeVarInt(amount));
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
        return packet(0x68, output -> output
                .writeFloat(Math.max(0F, health))
                .writeVarInt(food)
                .writeFloat(Math.max(0F, saturation)));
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
        return packet(0x44, output -> output.writeVarInt(playerId).writeBytes(component));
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
        return packet(0x63, output -> {
            output.writeVarInt(entityId)
                    .writeByte(ITEM_ENTITY_STACK_INDEX)
                    .writeVarInt(ITEM_STACK_SERIALIZER);
            writeItem(output, item);
            output.writeByte(END_OF_ENTITY_DATA);
        });
    }

    /** Where {@code ItemEntity} puts its stack: the first index after the eight every entity has. */
    private static final int ITEM_ENTITY_STACK_INDEX = 8;
    /** {@code EntityDataSerializers.ITEM_STACK}, the eighth serializer registered. */
    private static final int ITEM_STACK_SERIALIZER = 7;
    /** The index that ends an entity data list, which is not an index. */
    private static final int END_OF_ENTITY_DATA = 0xFF;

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
        return packet(0x72, output -> output.writeBytes(component));
    }

    /** Set Subtitle Text {@code 0x70}: the smaller line under a title. */
    public byte[] setSubtitleText(Java776Text subtitle) throws JavaProtocolException {
        Objects.requireNonNull(subtitle, "subtitle");
        byte[] component = subtitle.toNbt();
        return packet(0x70, output -> output.writeBytes(component));
    }

    /** Set Action Bar Text {@code 0x57}: the line above the hotbar, drawn as soon as it arrives. */
    public byte[] setActionBarText(Java776Text text) throws JavaProtocolException {
        Objects.requireNonNull(text, "text");
        byte[] component = text.toNbt();
        return packet(0x57, output -> output.writeBytes(component));
    }

    /**
     * Set Titles Animation {@code 0x73}: how long a title fades in, stays and fades out, in ticks.
     *
     * <p><b>Three plain big-endian ints, not VarInts.</b> Read off the game encoding one; a VarInt
     * triple is shorter and would have been the natural guess, and would have desynchronised
     * everything after it in the stream.
     */
    public byte[] setTitlesAnimation(int fadeIn, int stay, int fadeOut) throws JavaProtocolException {
        return packet(0x73, output -> output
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
        return packet(0x0e, output -> output.writeBoolean(resetTimes));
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
        return packet(0x09, output -> output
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
        return packet(0x09, output -> output.writeUuid(barId).writeVarInt(BOSS_EVENT_REMOVE));
    }

    /** Boss Event {@code 0x09}, moving how full a bar is drawn. */
    public byte[] bossBarProgress(UUID barId, float progress) throws JavaProtocolException {
        Objects.requireNonNull(barId, "barId");
        float checked = requireProgress(progress);
        return packet(0x09, output -> output
                .writeUuid(barId)
                .writeVarInt(BOSS_EVENT_UPDATE_PROGRESS)
                .writeFloat(checked));
    }

    /** Boss Event {@code 0x09}, renaming a bar. */
    public byte[] bossBarName(UUID barId, Java776Text name) throws JavaProtocolException {
        Objects.requireNonNull(barId, "barId");
        Objects.requireNonNull(name, "name");
        byte[] component = name.toNbt();
        return packet(0x09, output -> output
                .writeUuid(barId)
                .writeVarInt(BOSS_EVENT_UPDATE_NAME)
                .writeBytes(component));
    }

    /** Boss Event {@code 0x09}, recolouring a bar or changing how it is notched. */
    public byte[] bossBarStyle(UUID barId, int colour, int overlay) throws JavaProtocolException {
        Objects.requireNonNull(barId, "barId");
        int checkedColour = requireBossBarColour(colour);
        int checkedOverlay = requireBossBarOverlay(overlay);
        return packet(0x09, output -> output
                .writeUuid(barId)
                .writeVarInt(BOSS_EVENT_UPDATE_STYLE)
                .writeVarInt(checkedColour)
                .writeVarInt(checkedOverlay));
    }

    /** Boss Event {@code 0x09}, changing the sky, the music and the fog a bar brings with it. */
    public byte[] bossBarProperties(UUID barId, int properties) throws JavaProtocolException {
        Objects.requireNonNull(barId, "barId");
        int checked = requireBossBarProperties(properties);
        return packet(0x09, output -> output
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
            return new ArgumentParser(10, new byte[0]);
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
        return packet(0x10, output -> {
            output.writeVarInt(copy.size());
            for (CommandNode node : copy) {
                writeCommandNode(output, node);
            }
            output.writeVarInt(root);
        });
    }

    private static void writeCommandNode(JavaPacketWriter output, CommandNode node)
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
            output.writeVarInt(node.parser().typeId());
            output.writeBytes(node.parser().properties());
            if (node.suggestions() != null) {
                output.writeString(node.suggestions(), MAX_IDENTIFIER_CHARACTERS);
            }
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
        return packet(0x0f, output -> {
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
        return packet(0x69, output -> output.writeVarInt(slot));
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
    private static void writeItem(JavaPacketWriter output, ItemStack item)
            throws JavaProtocolException {
        if (item == null || item.count() <= 0) {
            output.writeVarInt(0);
            return;
        }
        output.writeVarInt(item.count()).writeVarInt(item.itemId());
        if (item.customName() == null) {
            output.writeVarInt(0).writeVarInt(0);
            return;
        }
        // One component added and none removed. A patch is written as the two counts and then the
        // components themselves, each named by its registry id and followed by its own value.
        output.writeVarInt(1)
                .writeVarInt(0)
                .writeVarInt(CUSTOM_NAME_COMPONENT)
                .writeBytes(item.customName().toNbt());
    }

    /**
     * {@code minecraft:custom_name}'s index in the data-component registry, which is what names it
     * on the wire. Its value is a component in the same NBT form every other component uses.
     */
    private static final int CUSTOM_NAME_COMPONENT = 6;

    /**
     * One Java item stack: how many, of what, and what it is called.
     *
     * <p>A name is the only component this writes, and it exists for one reason: a Bedrock form's
     * buttons become slots of a window, and a slot with no name is a blank square. It is null for
     * every item that came from a backend inventory, which is nearly all of them.
     */
    public record ItemStack(int itemId, int count, Java776Text customName) {
        public ItemStack(int itemId, int count) {
            this(itemId, count, null);
        }

        public ItemStack {
            if (itemId < 0) {
                throw new IllegalArgumentException("itemId cannot be negative");
            }
            if (count < 0 || count > MAX_ITEM_COUNT) {
                throw new IllegalArgumentException("count is outside 0.." + MAX_ITEM_COUNT);
            }
        }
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
