/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.command.CommandOriginData;
import org.cloudburstmc.protocol.bedrock.data.command.CommandOriginType;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import io.netty.buffer.ByteBuf;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.SubChunkData;
import org.cloudburstmc.protocol.bedrock.data.SubChunkRequestResult;
import org.cloudburstmc.protocol.bedrock.packet.SubChunkPacket;
import org.cloudburstmc.protocol.bedrock.packet.SubChunkRequestPacket;
import org.cloudburstmc.protocol.bedrock.packet.CommandRequestPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelChunkPacket;
import org.cloudburstmc.protocol.bedrock.packet.AddPlayerPacket;
import org.cloudburstmc.protocol.bedrock.packet.MoveEntityAbsolutePacket;
import org.cloudburstmc.protocol.bedrock.packet.MoveEntityDeltaPacket;
import org.cloudburstmc.protocol.bedrock.packet.MovePlayerPacket;
import org.cloudburstmc.protocol.bedrock.packet.NetworkChunkPublisherUpdatePacket;
import org.cloudburstmc.protocol.bedrock.packet.RemoveEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerListPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.cloudburstmc.protocol.bedrock.packet.TextPacket;
import org.endstone.proxy.frontend.FrontendConnection;
import org.endstone.endlinkjava.auth.AuthenticatedProfile;
import org.cloudburstmc.nbt.NbtMap;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.BlockEntity;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Column;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Dense;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Section;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Uniform;
import org.endstone.endlinkjava.protocol.latest.Java776ChunkEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776Connections;
import org.endstone.endlinkjava.protocol.latest.Java776Facts;
import org.endstone.endlinkjava.protocol.latest.Java776Light;
import org.endstone.endlinkjava.protocol.latest.Java776Packets;
import org.endstone.endlinkjava.protocol.latest.Java776Text;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ChatAcknowledgment;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ClientSettings;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ChatMessage;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ChatSessionUpdate;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ChunkBatchReceived;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.DecodedServerbound;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.EntityAction;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.JoinGame;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.KeepAlive;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.MovementStatus;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.PlayerInput;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.PlayerLoaded;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.PluginMessage;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.Position;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.PositionRotation;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.Rotation;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.SignedCommand;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.SpawnInfo;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.TabListEntry;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.TeleportConfirm;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.TickEnd;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.UnhandledPacket;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.UnsignedCommand;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * The protocol-776 play state for one authenticated Java connection.
 *
 * <p>It sends the reference-compatible join sequence ({@code PLAY-027}), then relays terrain,
 * movement and chat between the Java client and the Endlink backend.
 */
final class JavaPlaySession {
    /** The initial teleport the client must acknowledge before movement is accepted ({@code PLAY-030}). */
    private static final int SPAWN_TELEPORT_ID = 1;

    // The advertised view distance and the chunks actually sent are deliberately equal: a larger
    // advertised distance would leave the player looking at a wall of void beyond the last column.
    private static final int VIEW_DISTANCE = 5;
    private static final int SIMULATION_DISTANCE = 5;
    private static final int CHUNK_RADIUS = VIEW_DISTANCE;
    private static final int JAVA_ENTITY_ID = 1;
    private static final long KEEP_ALIVE_INTERVAL_MILLIS = TimeUnit.SECONDS.toMillis(10);
    private static final long KEEP_ALIVE_TIMEOUT_MILLIS = TimeUnit.SECONDS.toMillis(15);
    private static final int MAX_QUEUED_BEDROCK_PACKETS = 256;
    /** Blocks of height in one section, on both editions. */
    private static final int SECTION_HEIGHT = 16;
    /**
     * How many columns may be held waiting for a request slot. A view distance of
     * {@code VIEW_DISTANCE} needs a fraction of this; the headroom is for a backend that streams
     * ahead, and the cap is what stops one that never answers from growing this without limit.
     */
    private static final int MAX_PENDING_COLUMNS = 512;
    /**
     * How many sub-chunk requests may be outstanding at once.
     *
     * <p>This is not a performance tuning knob: the host's direct frontend admits a bounded number
     * of packets in flight towards the backend and <em>closes the connection</em> when that is
     * exceeded. A backend streaming a whole view at once produced one request per column in a single
     * burst, which went over that bound and took the session down a few seconds after the player
     * joined. So the burst is spread instead - a request goes out as an earlier column completes -
     * and the bound is far enough below the host's that ordinary movement and chat still fit beside
     * it.
     */
    private static final int MAX_REQUESTS_IN_FLIGHT = 64;
    private static final long BACKEND_START_TIMEOUT_MILLIS = TimeUnit.SECONDS.toMillis(20);
    private static final String DIMENSION_TYPE_REGISTRY = "minecraft:dimension_type";
    private static final String BIOME_REGISTRY = "minecraft:worldgen/biome";
    private static final String OVERWORLD = "minecraft:overworld";
    private static final String DEFAULT_BIOME = "minecraft:plains";
    /** Bedrock anchors a player at eye height where Java uses the feet ({@code MOVE-011}). */
    private static final double BEDROCK_EYE_HEIGHT = 1.62;
    /**
     * How far the backend's own idea of the player may be from the client's before it is
     * worth saying so. The publisher centre is a block position and the backend lags the
     * client by a tick or two, so anything inside a chunk is ordinary.
     */
    private static final double BACKEND_POSITION_TOLERANCE = 16.0;

    /** The Java socket operations this session borrows from its owning connection. */
    interface Channel {
        void write(byte[] packet) throws IOException;

        DecodedServerbound read() throws IOException;

        void readTimeout(long millis) throws IOException;
    }

    private final Channel channel;
    private final Java776Facts facts;
    private final Java776ClientboundEncoder encoder;
    /** How many already-sent columns are kept so a late neighbour can still settle their seams. */
    private static final int REMEMBERED_COLUMNS = 96;

    private final Java776ChunkEncoder chunkEncoder;
    private final Java776Connections joints;
    /**
     * Columns the client already has, kept until the seam on each of their four sides has been
     * settled against a delivered neighbour. One at the edge of the view never gets all four, so
     * the map is capped as well.
     */
    private final java.util.LinkedHashMap<Long, SentColumn> sentColumns =
            new java.util.LinkedHashMap<>();
    private final BedrockBlockMapping blockMapping;
    private final int airStateId;
    private final int waterStateId;
    private final int biomeId;
    private final AuthenticatedProfile profile;
    private final FrontendConnection frontend;
    private final Consumer<String> logger;
    private final int maximumPlayers;
    private final String namePrefix;

    private final BedrockClientHandshake handshake;
    private final Object bedrockLock = new Object();
    private final Deque<Java776Text> queuedMessages = new ArrayDeque<>();
    private final BedrockTabList tabList = new BedrockTabList();
    private final BedrockEntityTracker entities = new BedrockEntityTracker(JAVA_ENTITY_ID);
    private final int playerEntityType;
    private final java.util.Set<String> unhandledLogged =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    private volatile boolean joined;
    private volatile boolean terrainReady;
    private volatile long bedrockRuntimeEntityId;
    private volatile BedrockDimension dimension;
    private volatile BedrockChunkReader chunkReader;
    private final BedrockBlockEntities blockEntities;
    /**
     * Columns whose block data has been asked for but not yet delivered, keyed by packed chunk
     * coordinate. Bounded because the entries are created by the backend, not by this session.
     */
    private final Map<Long, PendingColumn> pendingColumns = new LinkedHashMap<>();
    /** Columns the backend has sent that are waiting for a request slot. */
    private final Deque<ColumnRequest> deferredColumns = new ArrayDeque<>();

    /** One column still to be asked for, once there is room in flight for it. */
    private record ColumnRequest(int chunkX, int chunkZ) {
    }

    private boolean teleportAcknowledged;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private boolean onGround;
    private boolean horizontalCollision;

    private long keepAliveId;
    private long keepAliveSentAt;
    private boolean keepAliveOutstanding;

    JavaPlaySession(
            Channel channel,
            Java776Facts facts,
            Java776ClientboundEncoder encoder,
            AuthenticatedProfile profile,
            FrontendConnection frontend,
            int maximumPlayers,
            String namePrefix,
            Consumer<String> logger
    ) throws JavaProtocolException {
        this.channel = Objects.requireNonNull(channel, "channel");
        this.facts = Objects.requireNonNull(facts, "facts");
        this.encoder = Objects.requireNonNull(encoder, "encoder");
        this.profile = Objects.requireNonNull(profile, "profile");
        this.frontend = Objects.requireNonNull(frontend, "frontend");
        this.maximumPlayers = maximumPlayers;
        this.namePrefix = Objects.requireNonNull(namePrefix, "namePrefix");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.handshake = new BedrockClientHandshake(frontend::sendToProxy, VIEW_DISTANCE, logger);

        this.biomeId = facts.catalog().entryIndex(BIOME_REGISTRY, DEFAULT_BIOME).orElseThrow(
                () -> new JavaProtocolException("generated catalog has no " + DEFAULT_BIOME + " biome"));
        int biomeCount = facts.catalog().entryCount(BIOME_REGISTRY).orElseThrow(
                () -> new JavaProtocolException("generated catalog has no biome registry"));
        this.airStateId = facts.requireBlockStateId("minecraft:air");
        this.waterStateId = facts.requireBlockStateId("minecraft:water");
        this.blockMapping = BedrockBlockMapping.load();
        this.blockEntities = new BedrockBlockEntities(facts);
        this.chunkEncoder = new Java776ChunkEncoder(
                JavaClientSession.UNCOMPRESSED_BYTES,
                airStateId,
                biomeCount,
                Java776Light.load()
        );
        this.joints = Java776Connections.load();
        this.playerEntityType = facts.requireEntityTypeId("minecraft:player");
    }

    /**
     * Sends Join Game once the backend has said where the player is. Terrain is not produced here:
     * it arrives from the backend and is forwarded as it comes.
     */
    void join() throws IOException {
        try {
            if (!handshake.awaitStartGame(BACKEND_START_TIMEOUT_MILLIS)) {
                throw new JavaProtocolException(
                        "Endlink backend never sent Start Game: " + handshake.progressReport());
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new JavaProtocolException("interrupted while waiting for the backend", exception);
        }

        BedrockDimension bedrockDimension = BedrockDimension.of(handshake.dimension());
        dimension = bedrockDimension;
        int dimensionTypeId = facts.catalog()
                .entryIndex(DIMENSION_TYPE_REGISTRY, bedrockDimension.javaDimensionType())
                .orElseThrow(() -> new JavaProtocolException(
                        "generated catalog has no " + bedrockDimension.javaDimensionType()));

        x = handshake.spawnPosition().getX();
        y = handshake.spawnPosition().getY() - BEDROCK_EYE_HEIGHT;
        z = handshake.spawnPosition().getZ();
        yaw = handshake.spawnRotation().getY();
        pitch = handshake.spawnRotation().getX();

        channel.write(encoder.joinGame(new JoinGame(
                JAVA_ENTITY_ID,
                false,
                List.of(bedrockDimension.javaDimensionType()),
                maximumPlayers,
                VIEW_DISTANCE,
                SIMULATION_DISTANCE,
                false,
                true,
                false,
                new SpawnInfo(
                        dimensionTypeId,
                        bedrockDimension.javaDimensionType(),
                        0L,
                        Java776Packets.GAME_MODE_SURVIVAL,
                        Java776Packets.GAME_MODE_ABSENT,
                        false,
                        false,
                        0,
                        bedrockDimension.seaLevel()
                ),
                true,
                false
        )));
        channel.write(encoder.changeDifficulty(2, false));
        channel.write(encoder.setChunkCacheRadius(VIEW_DISTANCE));
        channel.write(encoder.setSimulationDistance(SIMULATION_DISTANCE));
        channel.write(encoder.setChunkCacheCenter(chunkOf(x), chunkOf(z)));

        // An absolute initial teleport: no relative flags, zero delta (PLAY-030).
        channel.write(encoder.positionAndLook(SPAWN_TELEPORT_ID, x, y, z, 0, 0, 0, yaw, pitch, 0));
        List<TabListEntry> roster;
        List<BedrockEntityTracker.Tracked> tracked;
        synchronized (bedrockLock) {
            joined = true;
            // Taken under the same lock that sets the flag, so a player who joins the backend at this
            // moment is either in this roster or in an update that follows it, and never in both.
            roster = tabList.snapshot();
            tracked = entities.all();
        }
        flushQueuedMessages();
        sendTabListAdditions(roster);
        sendTrackedEntities(tracked);
    }

    /**
     * Forwards one backend chunk to the Java client. The client stays on its loading screen until the
     * column it is standing in arrives, so delivering that column is what releases it.
     */
    private void onLevelChunk(LevelChunkPacket packet) {
        BedrockDimension bedrockDimension = dimension;
        if (bedrockDimension == null || packet.getData() == null) {
            return;
        }
        if (packet.isCachingEnabled()) {
            logUnhandled("blob-cached chunk, which carries no inline block data");
            return;
        }
        if (packet.isRequestSubChunks()) {
            // Modern Bedrock does not put block data in this packet at all: it carries the biomes and
            // a height map, and the client is expected to ask for the sections it wants. A proxy that
            // reads only the inline sections therefore renders an empty world - a sky, a hotbar and
            // nothing to stand on - which looks like a broken chunk encoder rather than a request
            // that was never sent.
            requestSubChunks(packet.getChunkX(), packet.getChunkZ(), bedrockDimension);
            return;
        }
        try {
            ByteBuf data = packet.getData().slice();
            // Biomes and border blocks follow the sections in this payload, so what comes after
            // them is not block entity NBT and is not read as any.
            BedrockChunkReader.Column decoded = chunkReader().read(
                    data,
                    Math.min(packet.getSubChunksLength(), bedrockDimension.sections()),
                    airStateId,
                    false);

            if (decoded.unmapped() > 0) {
                logUnhandled("Bedrock block states with no Java equivalent, rendered as air");
            }
            // The same column, whichever way the backend chose to deliver it: a stair corner and a
            // fence arm still have to be worked out, and its seams still have to be settled against
            // its neighbours.
            int[][] sections = new int[bedrockDimension.sections()][];
            System.arraycopy(decoded.sections(), 0, sections, 0,
                    Math.min(decoded.sections().length, sections.length));
            sendColumn(packet.getChunkX(), packet.getChunkZ(), bedrockDimension, sections,
                    decoded.blockEntities());
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not translate a backend chunk: " + exception);
        }
    }

    /**
     * Asks the backend for every section of one column.
     *
     * <p>The whole dimension range is requested rather than the {@code subChunkLimit} the column
     * advertises: a section the backend does not have comes back with a result saying so, one entry
     * in a reply that is already being sent, while guessing that limit wrong costs terrain that
     * silently never appears.
     */
    /**
     * Asks the backend for one column's sections, or holds the column until there is room to.
     *
     * <p>A backend hands over a whole view of columns at once, and one request each would be a burst
     * the host's frontend refuses - see {@link #MAX_REQUESTS_IN_FLIGHT}. So only so many are in
     * flight at a time and the rest wait their turn, which costs nothing but the order they arrive
     * in.
     */
    private void requestSubChunks(int chunkX, int chunkZ, BedrockDimension bedrockDimension) {
        if (!frontend.isOpen()) {
            return;
        }
        boolean now;
        synchronized (pendingColumns) {
            if (pendingColumns.containsKey(columnKey(chunkX, chunkZ))) {
                return;
            }
            now = pendingColumns.size() < MAX_REQUESTS_IN_FLIGHT;
            if (now) {
                pendingColumns.put(columnKey(chunkX, chunkZ), newPendingColumn(bedrockDimension));
            } else {
                // Dropping the oldest keeps the ones nearest the player, which are the ones still
                // being delivered; a dropped column simply never renders.
                if (deferredColumns.size() >= MAX_PENDING_COLUMNS) {
                    deferredColumns.pollFirst();
                }
                deferredColumns.addLast(new ColumnRequest(chunkX, chunkZ));
            }
        }
        if (now) {
            sendSubChunkRequest(chunkX, chunkZ, bedrockDimension);
        }
    }

    /** Sends the requests that were held back, now that columns have completed. */
    private void requestDeferredColumns(BedrockDimension bedrockDimension) {
        while (frontend.isOpen()) {
            ColumnRequest next;
            synchronized (pendingColumns) {
                if (pendingColumns.size() >= MAX_REQUESTS_IN_FLIGHT) {
                    return;
                }
                next = deferredColumns.pollFirst();
                if (next == null) {
                    return;
                }
                pendingColumns.put(
                        columnKey(next.chunkX(), next.chunkZ()),
                        newPendingColumn(bedrockDimension));
            }
            sendSubChunkRequest(next.chunkX(), next.chunkZ(), bedrockDimension);
        }
    }

    private PendingColumn newPendingColumn(BedrockDimension bedrockDimension) {
        return new PendingColumn(
                new int[bedrockDimension.sections()][], bedrockDimension.sections());
    }

    private void sendSubChunkRequest(int chunkX, int chunkZ, BedrockDimension bedrockDimension) {
        int lowestSection = Math.floorDiv(bedrockDimension.minimumY(), SECTION_HEIGHT);
        SubChunkRequestPacket request = new SubChunkRequestPacket();
        request.setDimension(bedrockDimension.bedrockId());
        request.setSubChunkPosition(Vector3i.from(chunkX, 0, chunkZ));
        List<Vector3i> offsets = new ArrayList<>(bedrockDimension.sections());
        for (int index = 0; index < bedrockDimension.sections(); index++) {
            offsets.add(Vector3i.from(0, lowestSection + index, 0));
        }
        request.setPositionOffsets(offsets);
        frontend.sendToProxy(request);
    }

    /** Files one batch of sections into its column, and renders the column once they have all landed. */
    private void onSubChunk(SubChunkPacket packet) {
        BedrockDimension bedrockDimension = dimension;
        if (bedrockDimension == null || packet.getCenterPosition() == null) {
            return;
        }
        if (packet.isCacheEnabled()) {
            logUnhandled("blob-cached sub-chunk, which carries no inline block data");
            return;
        }
        int lowestSection = Math.floorDiv(bedrockDimension.minimumY(), SECTION_HEIGHT);
        // The reply carries the column in its centre and the absolute section index in each entry's
        // offset, with the centre's own Y at zero. Verified against BDS 1.26.44, which answers one
        // entry per requested section: SUCCESS with data, or SUCCESS_ALL_AIR for a section it has
        // nothing in.
        Vector3i center = packet.getCenterPosition();
        for (SubChunkData entry : packet.getSubChunks()) {
            Vector3i offset = entry.getPosition();
            if (offset == null) {
                continue;
            }
            int chunkX = center.getX() + offset.getX();
            int chunkZ = center.getZ() + offset.getZ();
            int sectionIndex = center.getY() + offset.getY() - lowestSection;
            long key = columnKey(chunkX, chunkZ);
            PendingColumn pending;
            synchronized (pendingColumns) {
                pending = pendingColumns.get(key);
            }
            if (pending == null || sectionIndex < 0 || sectionIndex >= pending.sections.length) {
                continue;
            }
            // Anything that is not a delivered section stays air: the backend is saying it has
            // nothing there, or nothing it will hand over, and either way there is no block to draw.
            if (entry.getResult() == SubChunkRequestResult.SUCCESS && entry.getData() != null) {
                try {
                    BedrockChunkReader.Column decoded =
                            chunkReader().read(entry.getData().slice(), 1, airStateId, true);
                    pending.sections[sectionIndex] = decoded.sections()[0];
                    pending.blockEntities.addAll(decoded.blockEntities());
                    if (decoded.unmapped() > 0) {
                        logUnhandled("Bedrock block states with no Java equivalent, rendered as air");
                    }
                } catch (JavaProtocolException | RuntimeException exception) {
                    safeLog("Could not translate a backend sub-chunk: " + exception);
                }
            }
            if (--pending.outstanding > 0) {
                continue;
            }
            synchronized (pendingColumns) {
                pendingColumns.remove(key);
            }
            // A completed column is a free request slot, so whatever was waiting for one goes now.
            requestDeferredColumns(bedrockDimension);
            sendColumn(chunkX, chunkZ, bedrockDimension, pending.sections, pending.blockEntities);
        }
    }

    /** Encodes one assembled column and hands it to the Java client. */
    private void sendColumn(
            int chunkX,
            int chunkZ,
            BedrockDimension bedrockDimension,
            int[][] decoded,
            List<NbtMap> bedrockBlockEntities
    ) {
        try {
            // Bedrock decides a stair's corner, and every fence, wall, pane and bar's arms, on its
            // own client from what stands around them, every time it draws. A Java client draws the
            // state it is sent, so the same decisions have to be made here or every corner in the
            // world is squared off and every fence line is a row of separate posts. Stairs go first:
            // whether a fence reaches out to a stair depends on the face that stair's corner leaves.
            StairShapes.resolve(neighbourhood(chunkX, chunkZ, decoded), facts.blockStates());
            BlockJoints.resolve(neighbourhood(chunkX, chunkZ, decoded), joints);
            List<Section> sections = new ArrayList<>(bedrockDimension.sections());
            for (int index = 0; index < bedrockDimension.sections(); index++) {
                int[] blocks = index < decoded.length ? decoded[index] : null;
                sections.add(blocks == null
                        ? new Uniform(airStateId, biomeId)
                        : new Dense(blocks, biomeId));
            }
            Column column = new Column(chunkX, chunkZ, bedrockDimension.minimumY(), sections,
                    translateBlockEntities(bedrockBlockEntities));
            channel.write(encoder.chunkBatchStart());
            channel.write(chunkEncoder.levelChunkWithLight(column));
            channel.write(encoder.chunkBatchFinished(1));
            releaseLoadingScreen(chunkX, chunkZ);
            settleSeams(chunkX, chunkZ, bedrockDimension, decoded);
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not translate a backend chunk: " + exception);
        }
    }

    /** This column, with whatever the client has already been sent of the four around it. */
    private ColumnNeighbourhood neighbourhood(int chunkX, int chunkZ, int[][] decoded) {
        synchronized (sentColumns) {
            return new ColumnNeighbourhood(
                    decoded,
                    sectionsOf(chunkX, chunkZ - 1),
                    sectionsOf(chunkX, chunkZ + 1),
                    sectionsOf(chunkX - 1, chunkZ),
                    sectionsOf(chunkX + 1, chunkZ));
        }
    }

    private int[][] sectionsOf(int chunkX, int chunkZ) {
        SentColumn sent = sentColumns.get(columnKey(chunkX, chunkZ));
        return sent == null ? null : sent.sections;
    }

    /**
     * Settles the seam between a column just sent and each neighbour the client already has.
     *
     * <p>A stair corner and a fence arm are decided from the blocks around them, and at a chunk
     * boundary one of those blocks lives in the next column. The column that arrives second can be
     * resolved against the first, but the first was already sent with a seam of blocks that had
     * nothing to reach out to. Those blocks - and only those - are worked out again here and sent as
     * single block updates, which is what lets a fence line cross a chunk boundary instead of
     * breaking every sixteen blocks.
     */
    private void settleSeams(
            int chunkX, int chunkZ, BedrockDimension bedrockDimension, int[][] decoded) {
        synchronized (sentColumns) {
            SentColumn own = new SentColumn(decoded);
            sentColumns.put(columnKey(chunkX, chunkZ), own);
            for (int side = 0; side < Java776Connections.SIDES; side++) {
                int neighbourX = chunkX + (side == Java776Connections.SIDE_WEST ? -1
                        : side == Java776Connections.SIDE_EAST ? 1 : 0);
                int neighbourZ = chunkZ + (side == Java776Connections.SIDE_NORTH ? -1
                        : side == Java776Connections.SIDE_SOUTH ? 1 : 0);
                long neighbourKey = columnKey(neighbourX, neighbourZ);
                SentColumn neighbour = sentColumns.get(neighbourKey);
                if (neighbour == null) {
                    continue;
                }
                int back = opposite(side);
                own.settled |= 1 << side;
                neighbour.settled |= 1 << back;
                settleFace(neighbourX, neighbourZ, back, bedrockDimension, neighbour.sections);
                if (neighbour.settled == (1 << Java776Connections.SIDES) - 1) {
                    // Every seam this one has is settled, so nothing in it can change again.
                    sentColumns.remove(neighbourKey);
                }
            }
            while (sentColumns.size() > REMEMBERED_COLUMNS) {
                sentColumns.remove(sentColumns.keySet().iterator().next());
            }
        }
    }

    /** Resolves one edge of an already-sent column again, and sends whatever moved. */
    private void settleFace(
            int chunkX,
            int chunkZ,
            int face,
            BedrockDimension bedrockDimension,
            int[][] sections
    ) {
        ColumnNeighbourhood column = neighbourhood(chunkX, chunkZ, sections);
        int baseX = chunkX * ColumnNeighbourhood.WIDTH;
        int baseZ = chunkZ * ColumnNeighbourhood.WIDTH;
        int baseY = bedrockDimension.minimumY();
        int[] settled = new int[1];
        BlockSink moved = (x, y, z, stateId) -> {
            try {
                channel.write(encoder.blockUpdate(baseX + x, baseY + y, baseZ + z, stateId));
                settled[0]++;
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not settle a chunk seam: " + exception);
            }
        };
        StairShapes.resolveEdge(column, facts.blockStates(), face, moved);
        BlockJoints.resolveEdge(column, joints, face, moved);
        if (settled[0] > 0) {
            // Once, so a session says whether this ran on real terrain at all rather than only in
            // its tests. A seam that settles nothing is the common case and says nothing.
            logOnce("chunk seam", "settled a chunk seam: " + settled[0]
                    + " block(s) on the " + sideName(face) + " side of " + chunkX + ", " + chunkZ);
        }
    }

    private static String sideName(int side) {
        return switch (side) {
            case Java776Connections.SIDE_NORTH -> "north";
            case Java776Connections.SIDE_SOUTH -> "south";
            case Java776Connections.SIDE_WEST -> "west";
            default -> "east";
        };
    }

    private static int opposite(int side) {
        return switch (side) {
            case Java776Connections.SIDE_NORTH -> Java776Connections.SIDE_SOUTH;
            case Java776Connections.SIDE_SOUTH -> Java776Connections.SIDE_NORTH;
            case Java776Connections.SIDE_WEST -> Java776Connections.SIDE_EAST;
            default -> Java776Connections.SIDE_WEST;
        };
    }

    /** A column the client already has, kept only until every seam it has has been settled. */
    private static final class SentColumn {
        private final int[][] sections;
        /** One bit per side whose seam has been settled against a delivered neighbour. */
        private int settled;

        private SentColumn(int[][] sections) {
            this.sections = sections;
        }
    }

    private static long columnKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
    }

    /** One column of sections while the backend is still delivering them. */
    private static final class PendingColumn {
        private final int[][] sections;
        /** Every section's block entities, gathered as the sections land. */
        private final List<NbtMap> blockEntities = new ArrayList<>();
        private int outstanding;

        private PendingColumn(int[][] sections, int outstanding) {
            this.sections = sections;
            this.outstanding = outstanding;
        }
    }

    /**
     * Translates the column's block entities, keeping the ones Java draws with a renderer of its own.
     *
     * <p>A block entity that cannot be translated is left out rather than guessed at: the block
     * itself still renders from its state, and naming a type the client cannot resolve would cost
     * the whole column.
     */
    private List<BlockEntity> translateBlockEntities(List<NbtMap> tags) {
        if (tags.isEmpty()) {
            return List.of();
        }
        List<BlockEntity> translated = new ArrayList<>(tags.size());
        for (NbtMap tag : tags) {
            try {
                Optional<BlockEntity> entity = blockEntities.translate(tag);
                if (entity.isPresent()) {
                    translated.add(entity.get());
                } else {
                    // Naming the id is what makes the next invisible block a five-minute problem
                    // rather than a hunt: it is either a block entity Java draws from its model, or
                    // one nothing here knows about yet.
                    logUnhandled("Bedrock block entity " + tag.getString("id", "with no id"));
                }
            } catch (JavaProtocolException | RuntimeException exception) {
                logUnhandled("Bedrock block entity that would not translate: " + exception);
            }
        }
        return translated;
    }

    /** Ends the Java client's loading screen once the column it spawned in has been delivered. */
    private void releaseLoadingScreen(int chunkX, int chunkZ) throws IOException {
        if (terrainReady || chunkX != chunkOf(x) || chunkZ != chunkOf(z)) {
            return;
        }
        terrainReady = true;
        channel.write(encoder.gameEvent(Java776Packets.GAME_EVENT_LEVEL_CHUNKS_LOADED, 0));
        sendSystemMessage("EndlinkJava: connected as " + prefixedName() + ".");
    }

    private BedrockChunkReader chunkReader() {
        BedrockChunkReader reader = chunkReader;
        if (reader == null) {
            reader = new BedrockChunkReader(blockMapping, handshake.blockNetworkIdsHashed(),
                    facts.blockStates(), waterStateId);
            chunkReader = reader;
        }
        return reader;
    }

    private static int chunkOf(double coordinate) {
        return Math.floorDiv((int) Math.floor(coordinate), 16);
    }

    /** Runs the play loop until the client leaves or the connection fails. */
    void run() throws IOException {
        channel.readTimeout(KEEP_ALIVE_TIMEOUT_MILLIS);
        keepAliveSentAt = System.nanoTime();
        while (true) {
            maintainKeepAlive();
            DecodedServerbound decoded = channel.read();
            handle(decoded);
        }
    }

    private void maintainKeepAlive() throws IOException {
        long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - keepAliveSentAt);
        if (keepAliveOutstanding) {
            if (elapsed > KEEP_ALIVE_TIMEOUT_MILLIS) {
                throw new JavaProtocolException("Java client stopped answering keepalive");
            }
            return;
        }
        if (elapsed < KEEP_ALIVE_INTERVAL_MILLIS) {
            return;
        }
        keepAliveId = System.nanoTime();
        keepAliveOutstanding = true;
        keepAliveSentAt = System.nanoTime();
        channel.write(encoder.playKeepAlive(keepAliveId));
    }

    private void handle(DecodedServerbound decoded) throws IOException {
        Object packet = decoded.packet();
        if (packet instanceof TeleportConfirm confirm) {
            if (confirm.teleportId() != SPAWN_TELEPORT_ID && !teleportAcknowledged) {
                throw new JavaProtocolException("Java client confirmed an unknown teleport");
            }
            teleportAcknowledged = true;
        } else if (packet instanceof KeepAlive alive) {
            // One outstanding id, exact echo required (LEAVE-003).
            if (!keepAliveOutstanding || alive.id() != keepAliveId) {
                throw new JavaProtocolException("Java client answered an unexpected keepalive");
            }
            keepAliveOutstanding = false;
            keepAliveSentAt = System.nanoTime();
        } else if (packet instanceof PositionRotation move) {
            updatePosition(move.x(), move.y(), move.z(), move.yaw(), move.pitch(),
                    move.onGround(), move.horizontalCollision());
        } else if (packet instanceof Position move) {
            updatePosition(move.x(), move.y(), move.z(), yaw, pitch,
                    move.onGround(), move.horizontalCollision());
        } else if (packet instanceof Rotation move) {
            updatePosition(x, y, z, move.yaw(), move.pitch(),
                    move.onGround(), move.horizontalCollision());
        } else if (packet instanceof MovementStatus status) {
            onGround = status.onGround();
            horizontalCollision = status.horizontalCollision();
        } else if (packet instanceof ChatMessage chat) {
            sendChatToBackend(chat.message());
        } else if (packet instanceof UnsignedCommand command) {
            sendCommandToBackend(command.command());
        } else if (packet instanceof SignedCommand command) {
            sendCommandToBackend(command.command());
        } else if (packet instanceof TickEnd) {
            sendMovementToBackend();
        } else if (packet instanceof PlayerLoaded
                || packet instanceof ChunkBatchReceived
                || packet instanceof ChatAcknowledgment
                || packet instanceof ChatSessionUpdate
                || packet instanceof PlayerInput
                || packet instanceof EntityAction
                || packet instanceof ClientSettings) {
            // Accepted, bounded, and not yet translated. They are parsed so hostile values still fail.
            return;
        } else if (packet instanceof PluginMessage message) {
            logUnhandled("play plugin message on " + message.channel());
        } else if (packet instanceof UnhandledPacket unhandled) {
            // A vanilla client sends far more than the MVP translates. Refusing the first swing or
            // inventory click would end the session, so untranslated ids are logged once and dropped.
            logUnhandled("play packet 0x" + Integer.toHexString(unhandled.packetId()));
        } else {
            throw new JavaProtocolException(
                    "Unsupported play packet 0x" + Integer.toHexString(decoded.packetId()));
        }
    }

    private void logUnhandled(String detail) {
        if (unhandledLogged.add(detail)) {
            safeLog("EndlinkJava ignored an untranslated " + detail);
        }
    }

    /** Says something once per session, for what is otherwise true thousands of times or not at all. */
    private void logOnce(String key, String detail) {
        if (unhandledLogged.add(key)) {
            safeLog("EndlinkJava " + detail);
        }
    }

    private void updatePosition(double newX, double newY, double newZ, float newYaw, float newPitch,
            boolean ground, boolean collided) {
        if (!teleportAcknowledged) {
            // Movement before the spawn teleport is confirmed is stale (PLAY-030).
            return;
        }
        x = newX;
        y = newY;
        z = newZ;
        yaw = newYaw;
        pitch = newPitch;
        onGround = ground;
        horizontalCollision = collided;

        sendMovementToBackend();
    }

    /**
     * Reports the player to the backend as one authoritative input tick. Modern Bedrock servers accept
     * movement only through this packet, and its absence also reads as an unresponsive client, so it
     * is sent on every Java client tick rather than only when the position changes.
     *
     * <p>Sent from every movement packet and from {@code tick_end}, because neither arrives reliably
     * once a tick on its own: a client standing perfectly still sends no movement packet at all, and
     * one that is moving sends both. The cadence therefore varies, which is why the movement it
     * carries is divided by the time that actually passed rather than assumed to be one tick's worth.
     */
    private void sendMovementToBackend() {
        if (!frontend.isOpen()) {
            return;
        }
        // Java Y is the feet position; Bedrock's player anchor sits at eye height (MOVE-011).
        handshake.sendInput(x, y + BEDROCK_EYE_HEIGHT, z, yaw, pitch, onGround, horizontalCollision);
    }

    private void sendChatToBackend(String message) {
        if (message.isBlank() || !frontend.isOpen()) {
            return;
        }
        TextPacket text = new TextPacket();
        text.setType(TextPacket.Type.CHAT);
        text.setNeedsTranslation(false);
        text.setSourceName(prefixedName());
        text.setMessage(message);
        text.setXuid("");
        text.setPlatformChatId("");
        frontend.sendToProxy(text);
    }

    private void sendCommandToBackend(String command) {
        if (command.isBlank() || !frontend.isOpen()) {
            return;
        }
        CommandRequestPacket request = new CommandRequestPacket();
        request.setCommand("/" + command);
        request.setCommandOriginData(new CommandOriginData(
                CommandOriginType.PLAYER,
                profile.profileId(),
                "",
                0L
        ));
        request.setInternal(false);
        request.setVersion(0);
        frontend.sendToProxy(request);
    }

    /** Consumes one canonical Bedrock packet handed over by Endlink. */
    void onBedrockPacket(BedrockPacket packet) {
        if (handshake.handle(packet)) {
            return;
        }
        if (packet instanceof StartGamePacket) {
            bedrockRuntimeEntityId = handshake.runtimeEntityId();
            return;
        }
        if (packet instanceof MovePlayerPacket move) {
            if (move.getRuntimeEntityId() == bedrockRuntimeEntityId) {
                // Which of these is which matters: a backend that keeps repositioning the player is
                // one that disagrees with where they say they are, and a NORMAL one is dropped on
                // the floor below. Said once, because it is otherwise thousands of identical lines.
                logOnce("backend reposition " + move.getMode(),
                        "was repositioned by the backend, mode=" + move.getMode());
                onBackendTeleport(move);
            } else {
                onEntityMoved(move.getRuntimeEntityId(), move.getPosition(), move.getRotation(),
                        move.isOnGround());
            }
            return;
        }
        if (packet instanceof AddPlayerPacket add) {
            onAddPlayer(add);
            return;
        }
        if (packet instanceof MoveEntityAbsolutePacket move) {
            onEntityMoved(move.getRuntimeEntityId(), move.getPosition(), move.getRotation(),
                    move.isOnGround());
            return;
        }
        if (packet instanceof MoveEntityDeltaPacket move) {
            onEntityDelta(move);
            return;
        }
        if (packet instanceof RemoveEntityPacket remove) {
            onRemoveEntity(remove);
            return;
        }
        if (packet instanceof NetworkChunkPublisherUpdatePacket publisher) {
            checkBackendAgreesWhereThePlayerIs(publisher);
            return;
        }
        if (packet instanceof PlayerListPacket list) {
            onPlayerList(list);
            return;
        }
        if (packet instanceof LevelChunkPacket chunk) {
            onLevelChunk(chunk);
            return;
        }
        if (packet instanceof SubChunkPacket subChunk) {
            onSubChunk(subChunk);
            return;
        }
        if (packet instanceof TextPacket text) {
            // A message the backend marks for translation carries a key, not a sentence. Passing it
            // through unresolved puts "%multiplayer.player.joined" in the chat where the sentence
            // belongs, because a Java client substitutes nothing of its own.
            deliverSystemMessage(localised(text)
                    ? BedrockChatText.convert(text.getMessage(), text.getSourceName(),
                            text.getParameters() == null ? List.of() : text.getParameters())
                    : BedrockChatText.convert(text.getMessage(), text.getSourceName()));
            return;
        }
        logUnhandled("backend packet " + packet.getClass().getSimpleName());
    }

    /**
     * Whether the receiving client is meant to localise this message rather than print it.
     *
     * <p>The flag is the packet's own answer, but a backend that sets the type and leaves the flag
     * alone still means it: the types below carry a key, never a sentence, so trusting the flag by
     * itself puts "%multiplayer.player.joined" in the chat.
     */
    private static boolean localised(TextPacket text) {
        return text.isNeedsTranslation()
                || text.getType() == TextPacket.Type.TRANSLATION
                || text.getType() == TextPacket.Type.POPUP
                || text.getType() == TextPacket.Type.JUKEBOX_POPUP;
    }

    /**
     * Says so, once, if the backend has the player somewhere else entirely.
     *
     * <p>The backend centres the chunks it publishes on where <em>it</em> thinks the player is,
     * so this packet is the only thing on the wire that carries the backend's own answer. Under
     * server-with-rewind that answer comes out of the backend's simulation of the input it is
     * sent, which is what makes a large disagreement the symptom of input the backend cannot act
     * on rather than of a lost packet. It is worth one line, because the alternative is finding
     * out by standing beside the player on the other edition and squinting.
     */
    private void checkBackendAgreesWhereThePlayerIs(NetworkChunkPublisherUpdatePacket publisher) {
        Vector3i centre = publisher.getPosition();
        if (centre == null || !teleportAcknowledged) {
            return;
        }
        double apart = Math.hypot(centre.getX() - x, centre.getZ() - z);
        if (apart <= BACKEND_POSITION_TOLERANCE) {
            return;
        }
        logOnce("backend disagrees", String.format(
                "and the backend disagree about where the player is: backend (%d, %d), client"
                        + " (%.1f, %.1f), %.0f blocks apart",
                centre.getX(), centre.getZ(), x, z, apart));
    }

    /**
     * Forwards one backend player-list change to the Java client.
     *
     * <p>Bedrock sends the list as changes and expects its client to hold the rest, so the roster is
     * kept here: a client that joins halfway through needs the whole list at once, and every change
     * after that is only what is genuinely new.
     */
    private void onPlayerList(PlayerListPacket packet) {
        BedrockTabList.Update update;
        synchronized (bedrockLock) {
            update = tabList.apply(packet);
            if (!joined) {
                // Nothing can be sent before Join Game; the roster is delivered whole by join().
                return;
            }
        }
        if (update.isEmpty()) {
            return;
        }
        try {
            if (!update.removed().isEmpty()) {
                channel.write(encoder.playerInfoRemove(update.removed()));
            }
            if (!update.added().isEmpty()) {
                channel.write(encoder.playerInfoAdd(update.added()));
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not forward a tab list change: " + exception);
        }
    }

    /**
     * Draws another player's body.
     *
     * <p>Their uuid has to be in the tab list before the body arrives or the client refuses to draw
     * it, so a player the list never named is listed here first. Their height is the other thing:
     * Bedrock anchors a player at the eyes and Java at the feet ({@code MOVE-011}), the same offset
     * the local player already crosses.
     */
    private void onAddPlayer(AddPlayerPacket packet) {
        Vector3f position = packet.getPosition();
        if (packet.getUuid() == null || position == null) {
            return;
        }
        if (packet.getRuntimeEntityId() == bedrockRuntimeEntityId
                || profile.profileId().equals(packet.getUuid())) {
            // A Java client draws its own player from Join Game and refuses a second body for it.
            return;
        }
        Vector3f rotation = packet.getRotation();
        float yaw = rotation == null ? 0F : rotation.getY();
        float pitch = rotation == null ? 0F : rotation.getX();
        float headYaw = rotation == null ? yaw : rotation.getZ();

        BedrockEntityTracker.Tracked tracked;
        TabListEntry listing;
        synchronized (bedrockLock) {
            tracked = entities.spawn(
                    packet.getRuntimeEntityId(),
                    packet.getUniqueEntityId(),
                    packet.getUuid(),
                    position.getX(),
                    position.getY() - BEDROCK_EYE_HEIGHT,
                    position.getZ(),
                    yaw,
                    pitch,
                    headYaw,
                    playerEntityType);
            if (tracked == null) {
                logOnce("entity cap", "is drawing as many entities as it will (" + entities.size() + ")");
                return;
            }
            listing = tabList.ensureListed(packet.getUuid(), packet.getUsername());
            if (!joined) {
                // Nothing can be sent before Join Game; join() draws everything tracked by then.
                return;
            }
        }
        if (listing != null) {
            sendTabListAdditions(List.of(listing));
        }
        sendSpawn(tracked);
    }

    private void sendSpawn(BedrockEntityTracker.Tracked tracked) {
        try {
            channel.write(encoder.addEntity(
                    tracked.entityId(),
                    tracked.entityUuid(),
                    tracked.entityType(),
                    tracked.x(),
                    tracked.y(),
                    tracked.z(),
                    tracked.yaw(),
                    tracked.pitch(),
                    tracked.headYaw(),
                    0));
            // A body spawns facing where its own head already points, and Java is told the two apart.
            channel.write(encoder.rotateHead(tracked.entityId(), tracked.headYaw()));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not draw an entity: " + exception);
        }
    }

    /** Everything already tracked when the client finally joined, drawn at once. */
    private void sendTrackedEntities(List<BedrockEntityTracker.Tracked> tracked) {
        for (BedrockEntityTracker.Tracked entity : tracked) {
            sendSpawn(entity);
        }
    }

    /** One entity moved, with every field of its new position given. */
    private void onEntityMoved(long runtimeEntityId, Vector3f position, Vector3f rotation,
            boolean onGround) {
        if (position == null) {
            return;
        }
        onEntityMoved(
                runtimeEntityId,
                (double) position.getX(),
                position.getY() - BEDROCK_EYE_HEIGHT,
                (double) position.getZ(),
                rotation == null ? null : rotation.getY(),
                rotation == null ? null : rotation.getX(),
                rotation == null ? null : rotation.getZ(),
                onGround);
    }

    /**
     * One entity moved, in the delta form that names only what changed.
     *
     * <p>An axis the other edition leaves out has not changed and its client is expected to remember
     * the rest; Java's position sync is absolute, so the tracker remembers it instead and every
     * packet sent carries all three.
     */
    private void onEntityDelta(MoveEntityDeltaPacket packet) {
        Set<MoveEntityDeltaPacket.Flag> flags = packet.getFlags();
        onEntityMoved(
                packet.getRuntimeEntityId(),
                flags.contains(MoveEntityDeltaPacket.Flag.HAS_X) ? (double) packet.getX() : null,
                flags.contains(MoveEntityDeltaPacket.Flag.HAS_Y)
                        ? packet.getY() - BEDROCK_EYE_HEIGHT : null,
                flags.contains(MoveEntityDeltaPacket.Flag.HAS_Z) ? (double) packet.getZ() : null,
                flags.contains(MoveEntityDeltaPacket.Flag.HAS_YAW) ? packet.getYaw() : null,
                flags.contains(MoveEntityDeltaPacket.Flag.HAS_PITCH) ? packet.getPitch() : null,
                flags.contains(MoveEntityDeltaPacket.Flag.HAS_HEAD_YAW) ? packet.getHeadYaw() : null,
                packet.isOnGround());
    }

    private void onEntityMoved(
            long runtimeEntityId,
            Double x,
            Double feetY,
            Double z,
            Float yaw,
            Float pitch,
            Float headYaw,
            boolean onGround
    ) {
        BedrockEntityTracker.Tracked tracked;
        boolean moved;
        boolean turned;
        synchronized (bedrockLock) {
            tracked = entities.byRuntimeId(runtimeEntityId);
            if (tracked == null) {
                return;
            }
            moved = entities.move(tracked, x, feetY, z, yaw, pitch, headYaw, onGround);
            turned = entities.turnHead(tracked, headYaw);
            if (!joined) {
                return;
            }
        }
        try {
            if (moved) {
                channel.write(encoder.entityPositionSync(
                        tracked.entityId(),
                        tracked.x(),
                        tracked.y(),
                        tracked.z(),
                        tracked.yaw(),
                        tracked.pitch(),
                        tracked.onGround()));
            }
            if (turned) {
                channel.write(encoder.rotateHead(tracked.entityId(), tracked.headYaw()));
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not move an entity: " + exception);
        }
    }

    /** One entity leaving. The removal names the unique id, where movement names the runtime one. */
    private void onRemoveEntity(RemoveEntityPacket packet) {
        int entityId;
        synchronized (bedrockLock) {
            entityId = entities.remove(packet.getUniqueEntityId());
            if (entityId < 0 || !joined) {
                return;
            }
        }
        try {
            channel.write(encoder.removeEntities(List.of(entityId)));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not remove an entity: " + exception);
        }
    }

    private void sendTabListAdditions(List<TabListEntry> entries) {
        if (entries.isEmpty()) {
            return;
        }
        try {
            channel.write(encoder.playerInfoAdd(entries));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the tab list: " + exception);
        }
    }

    private void onBackendTeleport(MovePlayerPacket move) {
        Vector3f position = move.getPosition();
        if (position == null || move.getMode() == MovePlayerPacket.Mode.NORMAL) {
            return;
        }
        try {
            // Bedrock sends the eye anchor; Java expects feet (MOVE-011).
            channel.write(encoder.positionAndLook(
                    SPAWN_TELEPORT_ID,
                    position.getX(),
                    position.getY() - BEDROCK_EYE_HEIGHT,
                    position.getZ(),
                    0, 0, 0,
                    move.getRotation() == null ? yaw : move.getRotation().getY(),
                    move.getRotation() == null ? pitch : move.getRotation().getX(),
                    0));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not forward a backend teleport: " + exception);
        }
    }

    private void deliverSystemMessage(String message) {
        deliverSystemMessage(Java776Text.literal(trimmed(message)));
    }

    private void deliverSystemMessage(Java776Text message) {
        synchronized (bedrockLock) {
            if (!joined) {
                if (queuedMessages.size() < MAX_QUEUED_BEDROCK_PACKETS) {
                    queuedMessages.addLast(message);
                }
                return;
            }
        }
        sendSystemMessage(message);
    }

    private void flushQueuedMessages() {
        while (true) {
            Java776Text message;
            synchronized (bedrockLock) {
                message = queuedMessages.pollFirst();
            }
            if (message == null) {
                return;
            }
            sendSystemMessage(message);
        }
    }

    private void sendSystemMessage(String message) {
        sendSystemMessage(Java776Text.literal(trimmed(message)));
    }

    private void sendSystemMessage(Java776Text message) {
        try {
            channel.write(encoder.systemChat(message, false));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a chat message to the Java client: " + exception);
        }
    }

    /** The name this player carries on the Bedrock side, prefix included. */
    private String prefixedName() {
        return namePrefix + profile.username();
    }

    private static String trimmed(String message) {
        String value = message == null ? "" : message;
        return value.length() <= 1_024 ? value : value.substring(0, 1_024);
    }

    private void safeLog(String message) {
        try {
            logger.accept(message);
        } catch (RuntimeException ignored) {
            // Play relay must not depend on the host logger still accepting messages.
        }
    }
}
