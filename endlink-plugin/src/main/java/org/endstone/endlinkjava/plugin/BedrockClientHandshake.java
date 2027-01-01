/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.ClientPlayMode;
import org.cloudburstmc.protocol.bedrock.data.GameType;
import org.cloudburstmc.protocol.bedrock.data.InputInteractionModel;
import org.cloudburstmc.protocol.bedrock.data.InputMode;
import org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData;
import org.cloudburstmc.protocol.bedrock.data.ServerboundLoadingScreenPacketType;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientCacheStatusPacket;
import org.cloudburstmc.protocol.bedrock.packet.NetworkStackLatencyPacket;
import org.cloudburstmc.protocol.bedrock.packet.ServerboundLoadingScreenPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayStatusPacket;
import org.cloudburstmc.protocol.bedrock.data.PlayerActionType;
import org.cloudburstmc.protocol.bedrock.data.PlayerBlockActionData;
import org.cloudburstmc.protocol.bedrock.packet.PlayerActionPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerAuthInputPacket;
import org.cloudburstmc.protocol.bedrock.packet.RequestChunkRadiusPacket;
import org.cloudburstmc.protocol.bedrock.packet.RespawnPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackClientResponsePacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackStackPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePacksInfoPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetLocalPlayerAsInitializedPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Plays the Bedrock <em>client</em> half of the join sequence against the Endlink backend.
 *
 * <p>Endlink relays a real Bedrock client's handshake; a direct frontend has no such client, so
 * EndlinkJava has to produce those packets itself. Skipping them is not cosmetic: a backend that never
 * receives {@link SetLocalPlayerAsInitializedPacket} keeps the player in a loading state, ignores
 * their chat, and eventually drops the connection for being unresponsive.
 *
 * <p>The sequence is: answer both resource-pack exchanges, request a chunk radius once Start Game
 * arrives, mark the player initialized on {@code PLAYER_SPAWN}, and from then on send
 * {@link PlayerAuthInputPacket} continuously, which is how a modern client reports movement under
 * server-authoritative movement.
 */
final class BedrockClientHandshake {
    private static final int MAX_OBSERVED_TYPES = 64;

    /**
     * The largest chunk radius this will ever ask a backend for.
     *
     * <p>The radius actually asked for is the one the session renders, because every column the
     * backend streams costs a sub-chunk request back to it, and asking for terrain that is never
     * drawn is a burst of requests spent on nothing.
     */
    private static final int MAX_CHUNK_RADIUS = 16;

    /**
     * How many ticks of reported positions are remembered: ten seconds.
     *
     * <p>The backend's own rewind history is forty ticks, but its corrections have been measured
     * arriving three seconds after the tick they name, so remembering only what it remembers
     * would leave every one of them unmatched.
     */
    private static final int REPORTED_HISTORY = 200;

    /**
     * How many block actions may wait for one tick.
     *
     * <p>A real client sends one or two. The cap exists because the queue is filled by the Java
     * client and drained by the movement relay, and a client that sent block actions faster than the
     * relay ticks would otherwise grow it without bound.
     */
    private static final int MAX_PENDING_BLOCK_ACTIONS = 32;

    private final Predicate<BedrockPacket> toBackend;
    private final int chunkRadius;
    private final Consumer<String> logger;

    private final CountDownLatch startGameArrived = new CountDownLatch(1);
    /** Distinct backend packet types seen, so a stall can name what did and did not arrive. */
    private final java.util.Set<String> observed =
            java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<>());

    private volatile boolean cacheStatusSent;
    private volatile boolean packInfoAnswered;
    private volatile boolean packStackAnswered;
    private volatile long runtimeEntityId;
    private volatile boolean started;
    private volatile boolean spawned;
    /**
     * Whether a loading screen has been declared to the backend and not yet withdrawn.
     *
     * <p>The pair is what a backend waits on before it will simulate the player, and it is a pair:
     * declaring one and never ending it leaves the player standing where the backend put them, with
     * their input arriving and being acted on by nothing.
     */
    private volatile boolean loadingScreenOutstanding;
    private volatile boolean blockNetworkIdsHashed;
    private volatile Vector3f spawnPosition = Vector3f.ZERO;
    private volatile Vector2f spawnRotation = Vector2f.ZERO;
    private volatile int dimension;
    private volatile GameType playerGameType = GameType.SURVIVAL;
    private volatile GameType levelGameType = GameType.SURVIVAL;
    private final BedrockMovementInput movement = new BedrockMovementInput();
    private long tick;
    /**
     * Where the player was reported to be on each of the last {@link #REPORTED_HISTORY} ticks,
     * indexed by tick modulo that, so a correction can be measured against the tick it names
     * rather than against wherever the player has walked to since.
     *
     * <p>The backend answers about a tick that is already seconds old. Comparing its answer with
     * where the player is <em>now</em> measures the disagreement plus every step taken in the
     * meantime, which is a disagreement even when there is none.
     */
    private final Vector3f[] reported = new Vector3f[REPORTED_HISTORY];
    private final long[] reportedTicks = new long[REPORTED_HISTORY];
    private final Vector3f[] reportedDeltas = new Vector3f[REPORTED_HISTORY];
    private final boolean[] reportedStanding = new boolean[REPORTED_HISTORY];
    private static final double OUT_OF_STEP = 0.06;
    /** How fast the last reported tick had the player going, in blocks per tick. */
    private volatile double reportedSpeed;
    /**
     * Block actions waiting for the next input tick to carry them.
     *
     * <p>Breaking a block is the one thing a real client does <em>not</em> send its own packet for:
     * it hangs the action off the {@code PlayerAuthInputPacket} it is already sending every tick and
     * raises {@code PERFORM_BLOCK_ACTIONS} on that tick. Read off a real client on this wire:
     * {@code input=[PERFORM_BLOCK_ACTIONS, ...] blockActions=[START_BREAK@(0, 97, 0)/1]}.
     */
    private final List<PlayerBlockActionData> pendingBlockActions = new ArrayList<>();
    /**
     * Input flags that belong to one tick rather than to a state.
     *
     * <p>{@code START_USING_ITEM} is the example: a real client raises it on the single tick the use
     * begins, beside the {@code InventoryTransactionPacket} that carries the use itself.
     */
    private final Set<PlayerAuthInputData> pendingInputFlags =
            EnumSet.noneOf(PlayerAuthInputData.class);

    BedrockClientHandshake(Predicate<BedrockPacket> toBackend, int chunkRadius, Consumer<String> logger) {
        if (chunkRadius < 1 || chunkRadius > MAX_CHUNK_RADIUS) {
            throw new IllegalArgumentException("chunkRadius is outside 1.." + MAX_CHUNK_RADIUS);
        }
        this.toBackend = toBackend;
        this.chunkRadius = chunkRadius;
        this.logger = logger;
    }

    long runtimeEntityId() {
        return runtimeEntityId;
    }

    /** True once the backend has confirmed the player is spawned and input may flow. */
    boolean spawned() {
        return spawned;
    }

    boolean started() {
        return started;
    }

    /**
     * Waits for the backend's Start Game, which carries the dimension and spawn the Java client has
     * to be told about before it can be sent Join Game.
     */
    boolean awaitStartGame(long timeoutMillis) throws InterruptedException {
        return startGameArrived.await(timeoutMillis, TimeUnit.MILLISECONDS);
    }

    /**
     * Describes how far the backend handshake got. A stall is almost always one missing reply, so
     * naming the stage and what the backend actually sent turns a silent timeout into a diagnosis.
     */
    String progressReport() {
        return "packInfoAnswered=" + packInfoAnswered
                + " packStackAnswered=" + packStackAnswered
                + " startGame=" + started
                + " spawned=" + spawned
                + " backendPacketsSeen=" + observed;
    }

    Vector3f spawnPosition() {
        return spawnPosition;
    }

    Vector2f spawnRotation() {
        return spawnRotation;
    }

    int dimension() {
        return dimension;
    }

    /**
     * The mode Start Game says the player is in.
     *
     * <p>Read here because this is where Start Game is read, and the Java join is written from what
     * this knows: a hub in adventure mode was being drawn as survival because the field was in the
     * packet and in nothing that outlived it.
     */
    GameType playerGameType() {
        return playerGameType;
    }

    /**
     * The mode the world itself is in, which is the only thing that resolves a player whose own mode
     * is {@code DEFAULT}.
     *
     * <p>Not hypothetical: {@code survival} states exactly that pair - {@code gameType=DEFAULT
     * levelGameType=SURVIVAL} - so the answer to what DEFAULT means is in the same packet.
     */
    GameType levelGameType() {
        return levelGameType;
    }

    /** Whether the backend's chunk block ids are hashes rather than palette indices. */
    boolean blockNetworkIdsHashed() {
        return blockNetworkIdsHashed;
    }

    /**
     * Advances the handshake for one backend packet.
     *
     * @return true when the packet was part of the handshake and needs no further translation
     */
    @SuppressWarnings("deprecation")   // the movement mode, which is what this has to know
    boolean handle(BedrockPacket packet) {
        if (observed.size() < MAX_OBSERVED_TYPES) {
            observed.add(packet.getClass().getSimpleName());
        }
        sendCacheStatusOnce();
        if (packet instanceof ResourcePacksInfoPacket) {
            // The pack exchange has two stages and a backend will not advance if they are collapsed.
            // A client answers the pack list with HAVE_ALL_PACKS - EndlinkJava downloads nothing, so it
            // always has everything it intends to have - and only answers the later stack with
            // COMPLETED. Replying COMPLETED here leaves the backend waiting and Start Game never comes.
            sendPackResponse(ResourcePackClientResponsePacket.Status.HAVE_ALL_PACKS);
            packInfoAnswered = true;
            return true;
        }
        if (packet instanceof ResourcePackStackPacket) {
            sendPackResponse(ResourcePackClientResponsePacket.Status.COMPLETED);
            packStackAnswered = true;
            return true;
        }
        if (packet instanceof StartGamePacket start) {
            runtimeEntityId = start.getRuntimeEntityId();
            blockNetworkIdsHashed = start.isBlockNetworkIdsHashed();
            dimension = start.getDimensionId();
            if (start.getPlayerGameType() != null) {
                playerGameType = start.getPlayerGameType();
            }
            if (start.getLevelGameType() != null) {
                levelGameType = start.getLevelGameType();
            }
            if (start.getPlayerPosition() != null) {
                spawnPosition = start.getPlayerPosition();
            }
            if (start.getRotation() != null) {
                spawnRotation = start.getRotation();
            }
            started = true;
            startGameArrived.countDown();

            RequestChunkRadiusPacket radius = new RequestChunkRadiusPacket();
            radius.setRadius(chunkRadius);
            radius.setMaxRadius(MAX_CHUNK_RADIUS);
            toBackend.test(radius);
            sendLoadingScreen(ServerboundLoadingScreenPacketType.START_LOADING_SCREEN);
            loadingScreenOutstanding = true;
            log("Bedrock backend started: runtimeEntityId=" + runtimeEntityId
                    + " dimension=" + dimension + " gameType=" + playerGameType
                    + " levelGameType=" + levelGameType
                    + " hashedBlockIds=" + blockNetworkIdsHashed
                    + " movement=" + start.getAuthoritativeMovementMode()
                    + " movementRewindSize=" + start.getRewindHistorySize());
            return false;
        }
        if (packet instanceof RespawnPacket respawn) {
            // Respawning is a three-way handshake, not an announcement: the backend says it is ready
            // and waits for the client to say the same before it will let the player act. A client
            // that never answers is a player the backend holds where it put them - which is what a
            // player frozen at spawn while their own client walks away looks like from this side.
            //
            // It has two shapes and they end differently, which a capture beside a real client on
            // this backend settled. Arriving somewhere - a join, a backend switch - is answered with
            // CLIENT_READY. Coming back from a death is not: the button has already sent
            // CLIENT_READY to ask for it (see requestRespawn), and what answers SERVER_READY there
            // is PlayerAction RESPAWN.
            if (respawn.getState() == RespawnPacket.State.SERVER_READY) {
                if (respawnRequested) {
                    respawnRequested = false;
                    PlayerActionPacket done = new PlayerActionPacket();
                    done.setAction(PlayerActionType.RESPAWN);
                    done.setRuntimeEntityId(runtimeEntityId);
                    done.setBlockPosition(Vector3i.ZERO);
                    done.setResultPosition(Vector3i.ZERO);
                    // Minus one, which is what a real client sends: there is no face, and zero is a
                    // face.
                    done.setFace(-1);
                    toBackend.test(done);
                    log("Took the backend's respawn at " + respawn.getPosition());
                    return true;
                }
                RespawnPacket ready = new RespawnPacket();
                ready.setState(RespawnPacket.State.CLIENT_READY);
                ready.setPosition(respawn.getPosition() == null ? Vector3f.ZERO : respawn.getPosition());
                ready.setRuntimeEntityId(runtimeEntityId);
                toBackend.test(ready);
                log("Answered a backend respawn at " + ready.getPosition());
            }
            return true;
        }
        if (packet instanceof PlayStatusPacket status
                && status.getStatus() == PlayStatusPacket.Status.PLAYER_SPAWN) {
            if (!spawned && runtimeEntityId != 0) {
                // This order is the order a real client uses, read off the wire: the loading screen
                // is reported gone and only then is the player declared initialized, which is the
                // last thing it sends before it is simply playing. The pack exchange already taught
                // this project that a backend cares which of two things arrives first, and being
                // told a player is ready while it still believes them to be loading is exactly that
                // shape of mistake.
                endLoadingScreen();
                SetLocalPlayerAsInitializedPacket initialized = new SetLocalPlayerAsInitializedPacket();
                initialized.setRuntimeEntityId(runtimeEntityId);
                toBackend.test(initialized);
                spawned = true;
                log("Bedrock backend spawned the player; input relay is live");
            }
            return true;
        }
        return false;
    }

    /**
     * Sends one movement tick. Under server-authoritative movement this is the only movement input a
     * backend accepts, and it also serves as the liveness signal that keeps the session open.
     *
     * <p>The backend does not read the position and put the player there: it simulates them from the
     * input and rewinds that against the reported tick. So the input is reconstructed from where the
     * Java client says it has moved to - see {@link BedrockMovementInput}.
     */
    void sendInput(
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            boolean onGround,
            boolean horizontalCollision,
            BedrockMovementInput.Keys keys
    ) {
        if (!spawned) {
            return;
        }
        BedrockMovementInput.Tick moved = movement.next(
                x, y, z, yaw, onGround, horizontalCollision, keys, System.currentTimeMillis());
        PlayerAuthInputPacket input = new PlayerAuthInputPacket();
        input.setPosition(Vector3f.from((float) x, (float) y, (float) z));
        input.setRotation(Vector3f.from(pitch, yaw, yaw));
        input.setMotion(moved.move());
        input.setInputMode(InputMode.MOUSE);
        input.setPlayMode(ClientPlayMode.NORMAL);
        // Every one of these was read off a real client's own input on this wire rather than chosen.
        // A keyboard client leaves the analogue stick at zero and puts the same vector in motion and
        // rawMoveVector; it repeats its rotation in interactRotation; it sends its look direction as
        // a unit vector rather than nothing, which matters because movement is resolved against the
        // camera and a camera pointing nowhere carries a player nowhere; and it reports TOUCH as its
        // interaction model even while its input mode is MOUSE.
        input.setInputInteractionModel(InputInteractionModel.TOUCH);
        input.setInteractRotation(Vector2f.from(pitch, yaw));
        input.setAnalogMoveVector(Vector2f.ZERO);
        input.setRawMoveVector(moved.move());
        input.setCameraOrientation(lookDirection(yaw, pitch));
        input.setVehicleRotation(Vector2f.ZERO);
        input.setDelta(moved.delta());
        input.getInputData().addAll(moved.input());
        synchronized (pendingBlockActions) {
            if (!pendingBlockActions.isEmpty()) {
                input.getPlayerActions().addAll(pendingBlockActions);
                input.getInputData().add(PlayerAuthInputData.PERFORM_BLOCK_ACTIONS);
                pendingBlockActions.clear();
            }
            if (!pendingInputFlags.isEmpty()) {
                input.getInputData().addAll(pendingInputFlags);
                pendingInputFlags.clear();
            }
        }
        input.setPredictedVehicle(0);
        input.setTick(++tick);
        vehicleInput.accept(input);
        int slot = Math.floorMod(tick, REPORTED_HISTORY);
        reported[slot] = input.getPosition();
        reportedTicks[slot] = tick;
        Vector3f velocity = moved.delta();
        reportedDeltas[slot] = movement.travelled();
        reportedStanding[slot] = onGround;
        reportedSpeed = Math.sqrt(velocity.getX() * velocity.getX()
                + velocity.getY() * velocity.getY()
                + velocity.getZ() * velocity.getZ());
        toBackend.test(input);
    }

    /**
     * How fast the player was going on the last tick reported, in blocks per tick.
     *
     * <p>This is the velocity that went on the wire, so it is the player's own measured movement
     * rather than anything inferred: about 0.13 walking, 0.28 sprinting, 0.6 at the top of a
     * sprint-jump, and 2.7 off one of the hub's plates. It exists so that how far the two editions
     * are allowed to disagree can depend on how fast the player is going, which is what the
     * disagreement itself depends on.
     */
    double reportedSpeed() {
        return reportedSpeed;
    }

    /**
     * Puts one block action on the next input tick.
     *
     * <p>Starting, continuing and giving up on breaking a block all arrive this way. They are queued
     * rather than sent because there is no packet of their own to send: the tick that carries them is
     * the next one the movement relay produces, which is at most fifty milliseconds away.
     */
    void queueBlockAction(PlayerActionType action, Vector3i blockPosition, int face) {
        PlayerBlockActionData data = new PlayerBlockActionData();
        data.setAction(action);
        data.setBlockPosition(blockPosition);
        data.setFace(face);
        synchronized (pendingBlockActions) {
            if (pendingBlockActions.size() < MAX_PENDING_BLOCK_ACTIONS) {
                pendingBlockActions.add(data);
            }
        }
    }

    /** Raises one input flag on the next tick, for the things a client only ever says once. */
    void queueInputFlag(PlayerAuthInputData flag) {
        synchronized (pendingBlockActions) {
            pendingInputFlags.add(flag);
        }
    }

    /**
     * Where the player was reported to be on one tick, or null when that tick is too old to be
     * remembered - or never happened.
     *
     * <p>The position is the one that went on the wire, so it carries Bedrock's eye anchor and can
     * be compared with a backend's answer without moving either of them.
     */
    Vector3f reportedPositionAt(long atTick) {
        if (atTick <= settledTick || atTick > tick || tick - atTick >= REPORTED_HISTORY) {
            return null;
        }
        int slot = Math.floorMod(atTick, REPORTED_HISTORY);
        return reportedTicks[slot] == atTick ? reported[slot] : null;
    }

    Vector3f reportedDeltaAt(long atTick) {
        return reportedPositionAt(atTick) == null ? null : reportedDeltas[Math.floorMod(atTick, REPORTED_HISTORY)];
    }

    boolean inStep(long atTick, double backendRise) {
        Vector3f went = reportedDeltaAt(atTick);
        if (went == null) {
            return true;
        }
        boolean stood = reportedStanding[Math.floorMod(atTick, REPORTED_HISTORY)];
        double rise = ((stood ? 0 : went.getY()) - 0.08) * 0.98;
        return Math.abs(backendRise - rise) < OUT_OF_STEP;
    }

    long inputTick() {
        return tick;
    }

    long ticksSince(long atTick) {
        return tick - atTick;
    }

    /**
     * Asks the backend to bring a dead player back, which is what the respawn button does.
     *
     * <p>Read off a real Bedrock client dying on this backend, because the order is not the one it
     * looks like from the packet names. The backend announces the death with {@code SERVER_SEARCHING}
     * carrying the position they died at and then waits. The button sends <b>{@code CLIENT_READY},
     * and its position is (0, 0, 0)</b> - it is a request, not a report, and there is nothing yet to
     * report. Only then does the backend search for real, saying so with a second
     * {@code SERVER_SEARCHING} at the sentinel (0, 32767, 0), and answer {@code SERVER_READY} with
     * the place it has chosen. The client's last word is {@code PlayerAction RESPAWN}, sent after
     * that answer rather than before it.
     *
     * <p>Sending those two the other way round is what left a respawned player unable to move: the
     * backend answered a request it had not been asked for, never finished the respawn, and went on
     * simulating the player lying where they were killed - so its corrections pinned the client to
     * its own corpse. Sending only the action, which is what a Java client's button most resembles,
     * left the backend saying nothing at all.
     */
    void requestRespawn() {
        respawnRequested = true;
        RespawnPacket asking = new RespawnPacket();
        asking.setState(RespawnPacket.State.CLIENT_READY);
        // Not where they died and not where they will be: a real client sends the origin here.
        asking.setPosition(Vector3f.ZERO);
        asking.setRuntimeEntityId(runtimeEntityId);
        toBackend.test(asking);
        log("Asked the backend to bring the player back");
    }

    /** Whether a death is waiting on the backend, which decides how SERVER_READY is answered. */
    private boolean respawnRequested;

    /**
     * Tells the input relay the player is no longer where it last saw them.
     *
     * <p>Sent when the backend repositions the player - a teleport, or a correction of its own
     * simulation. The next tick's delta is then measured from where they now are rather than from
     * where they were, and it carries {@code HANDLE_TELEPORT} the way a real client's does.
     */
    void reseat(double x, double y, double z) {
        movement.reseat(x, y, z);
    }

    void vehicleInput(java.util.function.Consumer<PlayerAuthInputPacket> decorator) {
        vehicleInput = decorator;
    }

    private volatile long settledTick;
    private volatile java.util.function.Consumer<PlayerAuthInputPacket> vehicleInput = input -> {
    };

    void resettle(double x, double y, double z) {
        settle();
        movement.resettle(x, y, z);
    }

    void settle() {
        settledTick = tick;
    }

    void shift(double x, double y, double z) {
        movement.shift(x, y, z);
    }

    /**
     * Where the player is looking, as the unit vector a real client reports.
     *
     * <p>Yaw turns about the vertical axis with zero facing {@code +Z}, and pitch is positive
     * looking down, which is why the vertical component is negated.
     */
    private static Vector3f lookDirection(float yaw, float pitch) {
        double yawRadians = Math.toRadians(yaw);
        double pitchRadians = Math.toRadians(pitch);
        double horizontal = Math.cos(pitchRadians);
        return Vector3f.from(
                (float) (-Math.sin(yawRadians) * horizontal),
                (float) -Math.sin(pitchRadians),
                (float) (Math.cos(yawRadians) * horizontal));
    }

    /**
     * Declares that this client keeps no blob cache, which a real client does before anything else.
     *
     * <p>It is not only politeness: a backend that is never told assumes nothing, and one that
     * decides to use the cache sends chunks as blob hashes with no block data in them, which this
     * cannot read at all.
     */
    private void sendCacheStatusOnce() {
        if (cacheStatusSent) {
            return;
        }
        cacheStatusSent = true;
        ClientCacheStatusPacket status = new ClientCacheStatusPacket();
        status.setSupported(false);
        toBackend.test(status);
    }

    /**
     * The player's own world has arrived, so the loading screen this declared is over.
     *
     * <p>On the first join the spawn status says this and this says nothing. It exists for every
     * join after it - a backend switch - where the spawn status is consumed by the host's own
     * handover and never reaches this. Read off a real Bedrock client on this wire: it sends
     * {@code START_LOADING_SCREEN} while the handover is running and {@code END_LOADING_SCREEN}
     * once it is over and its world has drawn, and the second of those is the one the new backend
     * is waiting on. Without it the backend holds the player at the spawn it put them at: their
     * input arrives, their own client walks away, their body does not, and nothing they stand on
     * fires.
     */
    void reportTerrainLoaded() {
        endLoadingScreen();
    }

    /** Withdraws the loading screen once, if one was declared and has not been withdrawn. */
    private void endLoadingScreen() {
        if (!loadingScreenOutstanding) {
            return;
        }
        loadingScreenOutstanding = false;
        sendLoadingScreen(ServerboundLoadingScreenPacketType.END_LOADING_SCREEN);
    }

    private void sendLoadingScreen(ServerboundLoadingScreenPacketType type) {
        ServerboundLoadingScreenPacket screen = new ServerboundLoadingScreenPacket();
        screen.setType(type);
        screen.setLoadingScreenId(null);
        toBackend.test(screen);
    }

    void answerLatency(long timestamp) {
        NetworkStackLatencyPacket answer = new NetworkStackLatencyPacket();
        answer.setTimestamp(timestamp);
        answer.setFromServer(false);
        toBackend.test(answer);
    }

    private void sendPackResponse(ResourcePackClientResponsePacket.Status status) {
        ResourcePackClientResponsePacket response = new ResourcePackClientResponsePacket();
        response.setStatus(status);
        toBackend.test(response);
    }

    private void log(String message) {
        try {
            logger.accept(message);
        } catch (RuntimeException ignored) {
            // The handshake must not depend on the host logger still accepting messages.
        }
    }
}
