/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.ClientPlayMode;
import org.cloudburstmc.protocol.bedrock.data.InputInteractionModel;
import org.cloudburstmc.protocol.bedrock.data.InputMode;
import org.cloudburstmc.protocol.bedrock.data.ServerboundLoadingScreenPacketType;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientCacheStatusPacket;
import org.cloudburstmc.protocol.bedrock.packet.ServerboundLoadingScreenPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayStatusPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerAuthInputPacket;
import org.cloudburstmc.protocol.bedrock.packet.RequestChunkRadiusPacket;
import org.cloudburstmc.protocol.bedrock.packet.RespawnPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackClientResponsePacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackStackPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePacksInfoPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetLocalPlayerAsInitializedPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;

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
    private volatile boolean blockNetworkIdsHashed;
    private volatile Vector3f spawnPosition = Vector3f.ZERO;
    private volatile Vector2f spawnRotation = Vector2f.ZERO;
    private volatile int dimension;
    private final BedrockMovementInput movement = new BedrockMovementInput();
    private long tick;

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
            log("Bedrock backend started: runtimeEntityId=" + runtimeEntityId
                    + " dimension=" + dimension + " hashedBlockIds=" + blockNetworkIdsHashed
                    + " movement=" + start.getAuthoritativeMovementMode()
                    + " movementRewindSize=" + start.getRewindHistorySize());
            return false;
        }
        if (packet instanceof RespawnPacket respawn) {
            // Respawning is a three-way handshake, not an announcement: the backend says it is ready
            // and waits for the client to say the same before it will let the player act. A client
            // that never answers is a player the backend holds where it put them - which is what a
            // player frozen at spawn while their own client walks away looks like from this side.
            if (respawn.getState() == RespawnPacket.State.SERVER_READY) {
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
                sendLoadingScreen(ServerboundLoadingScreenPacketType.END_LOADING_SCREEN);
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
            boolean horizontalCollision
    ) {
        if (!spawned) {
            return;
        }
        BedrockMovementInput.Tick moved =
                movement.next(x, y, z, yaw, onGround, horizontalCollision, System.currentTimeMillis());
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
        input.setPredictedVehicle(0);
        input.setTick(++tick);
        toBackend.test(input);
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

    private void sendLoadingScreen(ServerboundLoadingScreenPacketType type) {
        ServerboundLoadingScreenPacket screen = new ServerboundLoadingScreenPacket();
        screen.setType(type);
        screen.setLoadingScreenId(null);
        toBackend.test(screen);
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
