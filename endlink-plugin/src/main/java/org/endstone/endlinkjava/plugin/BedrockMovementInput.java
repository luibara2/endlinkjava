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
 * Turns where a Java client says it is into what a Bedrock client would have pressed to get there.
 *
 * <p>A modern Bedrock backend does not take a position and put the player at it. It declares no
 * {@code authoritativeMovementMode} at all, which since v818 means server-with-rewind: it runs its
 * own simulation of the player from the input it is sent and rewinds that against the tick the client
 * reports. A position with no input in it is a simulation with nothing to do, so the player stands at
 * spawn however far the Java client walks - which is exactly what happened.
 *
 * <p>So the input is reconstructed. A real client's own packet, read off the wire beside this one,
 * carries three things this has to produce:
 *
 * <ul>
 *   <li>{@code delta}, its own velocity for the tick, which here is simply where it moved to less
 *       where it was;</li>
 *   <li>a move vector, its two analogue axes, which is that movement rotated out of the world and
 *       into the player's own frame;</li>
 *   <li>an input set - {@code UP} while walking forward, {@code VERTICAL_COLLISION} while standing
 *       on something, and {@code BLOCK_BREAKING_DELAY_ENABLED} always, which a real client sets on
 *       every tick it sends.</li>
 * </ul>
 *
 * <p>The delta is per tick, and nothing a Java client sends arrives exactly once a tick: a client
 * standing perfectly still sends nothing at all, and one that is moving sends both a position and a
 * {@code tick_end}. So the movement between two calls is divided by how many ticks' worth of time
 * has actually passed, which is right whatever the cadence and needs no cadence to be guaranteed.
 */
final class BedrockMovementInput {
    /**
     * How far a player must move in one tick for it to count as holding a key. Walking covers about
     * 0.13 blocks a tick, so this is far below any real movement and above the drift of a client
     * standing still on a slab.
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

    /** One tick of reconstructed input. */
    record Tick(Vector3f delta, Vector2f move, Set<PlayerAuthInputData> input) {
    }

    /**
     * The input for one tick, from where the client now says it is.
     *
     * @param yaw the client's yaw in degrees, which is what the movement is rotated against
     */
    Tick next(
            double x,
            double y,
            double z,
            float yaw,
            boolean onGround,
            boolean horizontalCollision,
            long nowMillis
    ) {
        double ticks = started ? elapsedTicks(nowMillis - lastMillis) : 1;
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

        Vector2f move = moveVector(deltaX, deltaZ, yaw);
        EnumSet<PlayerAuthInputData> input = EnumSet.noneOf(PlayerAuthInputData.class);
        // A real client sets this on every tick it sends, moving or not.
        input.add(PlayerAuthInputData.BLOCK_BREAKING_DELAY_ENABLED);
        if (onGround) {
            input.add(PlayerAuthInputData.VERTICAL_COLLISION);
        }
        if (horizontalCollision) {
            input.add(PlayerAuthInputData.HORIZONTAL_COLLISION);
        }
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
        if (wasOnGround && !onGround && deltaY > MOVING_BLOCKS_PER_TICK) {
            // Leaving the ground upwards is a jump, and only the tick it starts on says so.
            input.add(PlayerAuthInputData.START_JUMPING);
            input.add(PlayerAuthInputData.JUMPING);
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
     * World movement as the two axes a player holds: {@code (x)} left and right, {@code (y)} forward
     * and back, each in {@code -1..1}.
     *
     * <p>Both editions build world movement the same way - {@code worldX = strafe·cos(yaw) -
     * forward·sin(yaw)}, {@code worldZ = forward·cos(yaw) + strafe·sin(yaw)} - and that is a rotation,
     * so undoing it is the same rotation the other way. Positive strafe is to the player's left, the
     * same sense both editions give it.
     */
    static Vector2f moveVector(double deltaX, double deltaZ, float yaw) {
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

    /** How many ticks a gap between two calls is worth, at least one and at most a short pause. */
    private static double elapsedTicks(long millis) {
        double ticks = millis / TICK_MILLIS;
        return Math.min(MAX_TICKS_PER_CALL, Math.max(1, ticks));
    }
}
