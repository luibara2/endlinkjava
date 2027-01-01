/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData;

import java.util.EnumSet;
import java.util.Set;

/**
 * Turns what a Java client is holding, and where it says that took it, into what a Bedrock client
 * would have sent.
 *
 * <p>A modern Bedrock backend does not take a position and put the player at it. It declares no
 * {@code authoritativeMovementMode} at all, which since v818 means server-with-rewind: it runs its
 * own simulation of the player from the input it is sent and rewinds that against the tick the client
 * reports. A position with no input in it is a simulation with nothing to do, so the player stands at
 * spawn however far the Java client walks - which is exactly what happened.
 *
 * <p>So the input is reconstructed, and it is reconstructed from the <em>keys</em>. A Java client
 * since 1.21.2 sends its own key state in {@code player_input} - forward, back, left, right, jump,
 * sneak and sprint, one bit each - which is the very thing a Bedrock backend simulates from. The
 * older route here inferred those keys from how far the player had moved since last time, and that
 * inference is wrong in both directions at once: it cannot see sprint, so the backend walked a
 * sprinting player and fell a block a second behind; and it reads any movement at all as a held key,
 * so a player launched off a pressure plate arrived at the backend holding full forward for the
 * whole flight. The keys are inferred now only for a client that has never sent
 * {@code player_input}.
 *
 * <p>{@link Tick#delta()} stays measured rather than pressed: it is the velocity the client actually
 * had, which is what the backend rewinds against. Nothing a Java client sends arrives exactly once a
 * tick - one standing perfectly still sends nothing at all, one that is moving sends both a position
 * and a {@code tick_end} - so the movement between two calls is divided by how many ticks' worth of
 * time has actually passed, which is right whatever the cadence and needs no cadence to be
 * guaranteed.
 */
final class BedrockMovementInput {
    /**
     * How far a player must move in one tick for it to count as holding a key, when the keys have to
     * be inferred at all. Walking covers about 0.13 blocks a tick, so this is far below any real
     * movement and above the drift of a client standing still on a slab.
     */
    private static final double MOVING_BLOCKS_PER_TICK = 0.003;

    /**
     * How far off an axis a direction must be before that axis counts as held at all.
     *
     * <p>A rotation does not come out exactly zero: walking due north at yaw -180 leaves a sideways
     * component of about 1e-16, which is nothing at all and yet is not zero, and without this the
     * player would be reported as walking backwards <em>and</em> strafing right for as long as they
     * walked in a straight line. A real diagonal is 0.707 on both axes, so this discards only noise.
     */
    private static final double AXIS_DEAD_ZONE = 0.05;

    /** One tick, in milliseconds, on both editions. */
    private static final double TICK_MILLIS = 50.0;

    /**
     * The most ticks one call may be credited with. A client that was away for a second did not
     * cross the world in one tick, and a delta that says it did is a delta a backend will refuse.
     */
    private static final int MAX_TICKS_PER_CALL = 10;

    /**
     * The vertical velocity a real Bedrock client reports while standing on the ground.
     *
     * <p>It is not zero and that is the point: a client applies gravity first and collides second, so
     * what it reports is the velocity it had before the floor took it away. Every sample of a real
     * client's own input read off this wire carries exactly this, standing or walking, and the
     * reconstructed input carried zero - the one field of the packet that did not match.
     */
    private static final double GROUNDED_FALL_VELOCITY = -0.0784;

    private static final double DEGREES_TO_RADIANS = Math.PI / 180.0;

    private boolean started;
    private double lastX;
    private double lastY;
    private double lastZ;
    private boolean lastOnGround;
    private long lastMillis;
    private boolean wasSprinting;
    private boolean wasSneaking;
    private boolean wasJumping;
    private boolean handledTeleport;
    private static final double BLOCKED = 0.0005;
    private final LadderPace ladder = new LadderPace();

    /**
     * What the Java client says it is holding, straight off its own {@code player_input} packet.
     *
     * <p>The bit for each key is the game's own, read out of {@code Input.STREAM_CODEC} in the
     * official 26.2 server jar rather than guessed: forward 1, back 2, left 4, right 8, jump 16,
     * sneak 32, sprint 64.
     */
    record Keys(
            boolean forward,
            boolean backward,
            boolean left,
            boolean right,
            boolean jump,
            boolean sneak,
            boolean sprint
    ) {
        static final int FORWARD = 0x01;
        static final int BACKWARD = 0x02;
        static final int LEFT = 0x04;
        static final int RIGHT = 0x08;
        static final int JUMP = 0x10;
        static final int SNEAK = 0x20;
        static final int SPRINT = 0x40;

        /** Whether any of the four walking keys is held, which is what a glide outlives. */
        boolean anyDirection() {
            return forward || backward || left || right;
        }

        Keys holdingOn() {
            return new Keys(forward, backward, left, right, jump, true, sprint);
        }

        Keys withoutJump() {
            return new Keys(forward, backward, left, right, false, sneak, sprint);
        }

        static Keys of(int flags) {
            return new Keys(
                    (flags & FORWARD) != 0,
                    (flags & BACKWARD) != 0,
                    (flags & LEFT) != 0,
                    (flags & RIGHT) != 0,
                    (flags & JUMP) != 0,
                    (flags & SNEAK) != 0,
                    (flags & SPRINT) != 0);
        }
    }

    private Vector3f travelled = Vector3f.ZERO;

    /** One tick of reconstructed input. */
    record Tick(Vector3f delta, Vector2f move, Set<PlayerAuthInputData> input) {
    }

    /**
     * The input for one tick, from what the client is holding and where it now says it is.
     *
     * @param yaw  the client's yaw in degrees, which is what an inferred movement is rotated against
     * @param keys what the client says it is holding, or null while it has never said
     */
    Tick next(
            double x,
            double y,
            double z,
            float yaw,
            boolean onGround,
            boolean horizontalCollision,
            Keys keys,
            long nowMillis
    ) {
        double ticks = started ? elapsedTicks(nowMillis - lastMillis) : 1;
        travelled = started ? Vector3f.from(x - lastX, y - lastY, z - lastZ) : Vector3f.ZERO;
        double deltaX = started ? (x - lastX) / ticks : 0;
        double deltaY = started ? (y - lastY) / ticks : 0;
        double deltaZ = started ? (z - lastZ) / ticks : 0;
        boolean wasOnGround = !started || lastOnGround;
        started = true;
        lastX = x;
        lastY = y;
        lastZ = z;
        lastOnGround = onGround;
        lastMillis = nowMillis;

        boolean pushing = horizontalCollision && keys != null && keys.anyDirection();
        LadderPace.Step climb =
                ladder.next(deltaX * ticks, deltaY * ticks, deltaZ * ticks, onGround, pushing,
                        keys == null || keys.jump());
        Vector2f along = null;
        if (keys != null && climb == LadderPace.Step.LET_GO) {
            along = pushing ? alongTheWall(heldMoveVector(keys), deltaX, deltaZ, yaw) : heldMoveVector(keys);
            keys = keys.withoutJump();
            horizontalCollision = false;
        } else if (keys != null && climb == LadderPace.Step.CLIMB && pushing) {
            keys = keys.withoutJump();
        } else if (keys != null && climb == LadderPace.Step.HOLD_ON) {
            keys = keys.holdingOn();
        }
        Vector2f move = keys == null
                ? inferredMoveVector(deltaX, deltaZ, yaw)
                : along != null ? along : heldMoveVector(keys);
        EnumSet<PlayerAuthInputData> input = EnumSet.noneOf(PlayerAuthInputData.class);
        // A real client sets this on every tick it sends, moving or not.
        input.add(PlayerAuthInputData.BLOCK_BREAKING_DELAY_ENABLED);
        if (onGround) {
            input.add(PlayerAuthInputData.VERTICAL_COLLISION);
        }
        if (horizontalCollision) {
            input.add(PlayerAuthInputData.HORIZONTAL_COLLISION);
        }
        if (handledTeleport) {
            // The tick that takes up a position the backend gave us says so, the way a real client
            // does, so the backend reads it as its own teleport landing rather than as a leap.
            handledTeleport = false;
            input.add(PlayerAuthInputData.HANDLE_TELEPORT);
        }
        addHeldDirections(input, move);
        if (keys == null) {
            // Inferred: the only key transition visible from a position alone is leaving the ground.
            if (wasOnGround && !onGround && deltaY > MOVING_BLOCKS_PER_TICK) {
                input.add(PlayerAuthInputData.START_JUMPING);
                input.add(PlayerAuthInputData.JUMPING);
            }
        } else {
            addHeldStates(input, keys, wasOnGround);
        }
        return new Tick(
                Vector3f.from(
                        (float) deltaX,
                        (float) (onGround && deltaY == 0 ? GROUNDED_FALL_VELOCITY : deltaY),
                        (float) deltaZ),
                move,
                input);
    }

    /**
     * Forgets where the player was, because they are no longer there.
     *
     * <p>Called when the backend puts the player somewhere - a teleport, or a correction of its own
     * simulation. Without this the next tick's delta is the whole distance the player was moved,
     * divided by one tick, and a backend told the player just travelled forty blocks in fifty
     * milliseconds refuses it and corrects again, which is a fight rather than a correction.
     */
    void resettle(double x, double y, double z) {
        started = true;
        lastX = x;
        lastY = y;
        lastZ = z;
        handledTeleport = true;
        ladder.reset();
    }

    Vector3f travelled() {
        return travelled;
    }

    void shift(double byX, double byY, double byZ) {
        lastX += byX;
        lastY += byY;
        lastZ += byZ;
    }

    void reseat(double x, double y, double z) {
        started = true;
        lastX = x;
        lastY = y;
        lastZ = z;
    }

    /** The two axes the keys say are held, as a unit vector, or zero for a player holding nothing. */
    static Vector2f alongTheWall(Vector2f held, double deltaX, double deltaZ, float yaw) {
        double radians = yaw * DEGREES_TO_RADIANS;
        double sin = Math.sin(radians);
        double cos = Math.cos(radians);
        double wishX = Math.abs(deltaX) <= BLOCKED ? 0 : held.getX() * cos - held.getY() * sin;
        double wishZ = Math.abs(deltaZ) <= BLOCKED ? 0 : held.getX() * sin + held.getY() * cos;
        return Vector2f.from(
                (float) deadZone(wishX * cos + wishZ * sin),
                (float) deadZone(wishZ * cos - wishX * sin));
    }

    private static Vector2f heldMoveVector(Keys keys) {
        double forward = (keys.forward() ? 1 : 0) - (keys.backward() ? 1 : 0);
        double strafe = (keys.left() ? 1 : 0) - (keys.right() ? 1 : 0);
        double length = Math.sqrt(forward * forward + strafe * strafe);
        if (length == 0) {
            return Vector2f.ZERO;
        }
        return Vector2f.from((float) (strafe / length), (float) (forward / length));
    }

    private static void addHeldDirections(EnumSet<PlayerAuthInputData> input, Vector2f move) {
        boolean forward = move.getY() > 0;
        boolean back = move.getY() < 0;
        boolean left = move.getX() > 0;
        boolean right = move.getX() < 0;
        if (forward) {
            input.add(PlayerAuthInputData.UP);
        }
        if (back) {
            input.add(PlayerAuthInputData.DOWN);
        }
        if (left) {
            input.add(PlayerAuthInputData.LEFT);
        }
        if (right) {
            input.add(PlayerAuthInputData.RIGHT);
        }
        // Bedrock names a diagonal in its own right as well as by its two axes.
        if (forward && left) {
            input.add(PlayerAuthInputData.UP_LEFT);
        }
        if (forward && right) {
            input.add(PlayerAuthInputData.UP_RIGHT);
        }
        if (back && left) {
            input.add(PlayerAuthInputData.DOWN_LEFT);
        }
        if (back && right) {
            input.add(PlayerAuthInputData.DOWN_RIGHT);
        }
    }

    /**
     * Sprint, sneak and jump, each as the state it is in and as the moment it changed.
     *
     * <p>Bedrock names both and a backend needs both: the held flag is what its simulation reads
     * every tick, and the transition is what starts and stops the state it keeps for the player.
     * Sprint is the one that was costing whole blocks - a Java client sprints at 5.6 m/s where a
     * backend that was never told simulates a 4.3 m/s walk, so the two drifted apart by more than a
     * block a second for as long as the player ran.
     *
     * <p><b>Jump is said four ways and flight depends on all of them.</b> Captured off a real
     * Bedrock client flying through this very proxy, the tick that starts a flight is
     * {@code [JUMP_DOWN, JUMPING, WANT_UP, START_FLYING, BLOCK_BREAKING_DELAY_ENABLED,
     * JUMP_PRESSED_RAW, JUMP_CURRENT_RAW]}; the tick after it drops the press edge and keeps
     * {@code JUMP_CURRENT_RAW}; and letting go sends {@code JUMP_RELEASED_RAW} on its own. This side
     * sent the first two of those and none of the rest, which is a backend that was told the player
     * had started flying and never told they wanted to be up - and it went on simulating a fall
     * underneath a client that was flying.
     *
     * <p>The sneak half is written the same way and is <b>unobserved</b>: the captured player never
     * crouched, so {@code WANT_DOWN} and the raw sneak flags are symmetry rather than a reading. If
     * descending misbehaves, that is the first place to look.
     */
    private static final EnumSet<PlayerAuthInputData> FORWARD = EnumSet.of(
            PlayerAuthInputData.UP, PlayerAuthInputData.UP_LEFT, PlayerAuthInputData.UP_RIGHT);

    private void addHeldStates(EnumSet<PlayerAuthInputData> input, Keys keys, boolean wasOnGround) {
        if (keys.sprint()) {
            input.add(PlayerAuthInputData.SPRINTING);
            input.add(PlayerAuthInputData.SPRINT_DOWN);
        }
        if (keys.sprint() != wasSprinting) {
            input.add(keys.sprint()
                    ? PlayerAuthInputData.START_SPRINTING
                    : PlayerAuthInputData.STOP_SPRINTING);
            if (!keys.sprint()) {
                input.removeAll(FORWARD);
            }
        }
        wasSprinting = keys.sprint();

        if (keys.sneak()) {
            input.add(PlayerAuthInputData.SNEAKING);
            input.add(PlayerAuthInputData.SNEAK_DOWN);
            // What a flying player crouching means, which is "go down".
            input.add(PlayerAuthInputData.WANT_DOWN);
            input.add(PlayerAuthInputData.SNEAK_CURRENT_RAW);
            if (!wasSneaking) {
                input.add(PlayerAuthInputData.SNEAK_PRESSED_RAW);
            }
        } else if (wasSneaking) {
            input.add(PlayerAuthInputData.SNEAK_RELEASED_RAW);
        }
        if (keys.sneak() != wasSneaking) {
            input.add(keys.sneak()
                    ? PlayerAuthInputData.START_SNEAKING
                    : PlayerAuthInputData.STOP_SNEAKING);
        }
        wasSneaking = keys.sneak();

        if (keys.jump()) {
            input.add(PlayerAuthInputData.JUMPING);
            input.add(PlayerAuthInputData.JUMP_DOWN);
            // The one the flight needed: held jump is a player asking to be higher, whether they
            // are jumping off the ground or flying upward. A real client sends it on every such
            // tick and this side sent it on none.
            input.add(PlayerAuthInputData.WANT_UP);
            input.add(PlayerAuthInputData.JUMP_CURRENT_RAW);
            if (!wasJumping) {
                input.add(PlayerAuthInputData.JUMP_PRESSED_RAW);
            }
            // Only the tick a held jump can act on says so, which is the tick it is still standing.
            if (!wasJumping && wasOnGround) {
                input.add(PlayerAuthInputData.START_JUMPING);
            }
        } else if (wasJumping) {
            // Letting go is its own tick, and it carries nothing else.
            input.add(PlayerAuthInputData.JUMP_RELEASED_RAW);
        }
        wasJumping = keys.jump();
    }

    /**
     * World movement as the two axes a player would have held to produce it: {@code (x)} left and
     * right, {@code (y)} forward and back, each in {@code -1..1}.
     *
     * <p>Only used for a client that has never sent {@code player_input}. Both editions build world
     * movement the same way - {@code worldX = strafe*cos(yaw) - forward*sin(yaw)},
     * {@code worldZ = forward*cos(yaw) + strafe*sin(yaw)} - and that is a rotation, so undoing it is
     * the same rotation the other way. Positive strafe is to the player's left, the same sense both
     * editions give it.
     */
    static Vector2f inferredMoveVector(double deltaX, double deltaZ, float yaw) {
        double radians = yaw * DEGREES_TO_RADIANS;
        double sin = Math.sin(radians);
        double cos = Math.cos(radians);
        double forward = deltaZ * cos - deltaX * sin;
        double strafe = deltaX * cos + deltaZ * sin;
        double length = Math.sqrt(forward * forward + strafe * strafe);
        if (length < MOVING_BLOCKS_PER_TICK) {
            return Vector2f.ZERO;
        }
        // The axes are what is held, not how fast it carried the player, so the length goes.
        return Vector2f.from((float) deadZone(strafe / length), (float) deadZone(forward / length));
    }

    private static double deadZone(double axis) {
        return Math.abs(axis) < AXIS_DEAD_ZONE ? 0 : axis;
    }

    /**
     * How many whole ticks a gap between two calls is worth, at least one and at most a short pause.
     *
     * <p><b>Whole ticks, not the milliseconds that were measured.</b> This is called once per
     * {@code tick_end} and {@code tick_end} is once per client tick, so the movement between two
     * calls is one tick's worth of movement whatever the wire did to the packet on the way here.
     * Dividing by the measured time instead makes the reported velocity a function of network
     * jitter, and asymmetrically so: a packet that arrives early is clamped back up to one tick,
     * while one that arrives ten milliseconds late has its velocity divided by 1.2. Over a link with
     * any jitter at all that is a systematic <em>under</em>-report of how fast the player is going -
     * a backend simulating a slower player than the one walking about, falling behind them, and
     * correcting - and the faster the player moves the further each such tick puts the two apart.
     * Rounding removes the jitter entirely and still credits a genuinely skipped tick, which is the
     * only thing the division was ever needed for.
     */
    private static double elapsedTicks(long millis) {
        long ticks = Math.round(millis / TICK_MILLIS);
        return Math.min(MAX_TICKS_PER_CALL, Math.max(1, ticks));
    }
}
