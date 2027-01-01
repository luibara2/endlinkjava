/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityLinkData;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.CorrectPlayerMovePredictionPacket;
import org.cloudburstmc.protocol.bedrock.packet.InteractPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerAuthInputPacket;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

final class BedrockRiding {
    interface Output {
        void write(byte[] packet) throws IOException;
    }

    static final String CUSHION = "minecraft:cushion";
    private static final int DRIVING_TIMEOUT_TICKS = 5;
    private static final int HISTORY = 64;
    private static final double CORRECTION_TOLERANCE = 0.5;
    private static final double MOVE_TOLERANCE = 4.0;
    private static final double DRIFT = 0.1;
    private static final double PUSH = 0.05;
    private static final double MOST_PUSH = 0.15;
    private static final double STEADY = 0.05;
    private static final int STEADY_TICKS = 4;
    private static final double TOO_FAR = 2.0;
    private static final java.util.Set<PlayerAuthInputData> DIRECTIONS = java.util.EnumSet.of(
            PlayerAuthInputData.UP, PlayerAuthInputData.DOWN, PlayerAuthInputData.LEFT, PlayerAuthInputData.RIGHT,
            PlayerAuthInputData.UP_LEFT, PlayerAuthInputData.UP_RIGHT,
            PlayerAuthInputData.DOWN_LEFT, PlayerAuthInputData.DOWN_RIGHT);

    private final Object entityLock;
    private final BedrockEntityTracker entities;
    private final Java776ClientboundEncoder encoder;
    private final int localEntityId;
    private final LongSupplier localUniqueId;
    private final BooleanSupplier joined;
    private final Output output;
    private final Consumer<BedrockPacket> backend;
    private final Consumer<String> logger;
    private final BedrockEntityLinks links = new BedrockEntityLinks();

    private int idleTicks = DRIVING_TIMEOUT_TICKS + 1;
    private long drivenUniqueId;
    private float drivenPitch;
    private float drivenYaw;
    private double[] drivenPosition;
    private double drivenHeight;
    private boolean drivenBoat;
    private final BoatSteering steering = new BoatSteering();
    private boolean paddleLeft;
    private boolean paddleRight;
    private boolean sneaking;
    private final long[] historyTicks = new long[HISTORY];
    private final double[][] history = new double[HISTORY][];

    BedrockRiding(Object entityLock, BedrockEntityTracker entities,
            Java776ClientboundEncoder encoder, int localEntityId, LongSupplier localUniqueId,
            BooleanSupplier joined, Output output, Consumer<BedrockPacket> backend,
            Consumer<String> logger) {
        this.entityLock = entityLock;
        this.entities = entities;
        this.encoder = encoder;
        this.localEntityId = localEntityId;
        this.localUniqueId = localUniqueId;
        this.joined = joined;
        this.output = output;
        this.backend = backend;
        this.logger = logger;
    }

    interface Space {
        boolean free(int x, int y, int z);
    }

    private static final double HALF_WIDTH = 0.3;
    private static final double HEIGHT = 1.8;
    private static final double[][] BESIDE = {{1.3, 0}, {-1.3, 0}, {0, 1.3}, {0, -1.3}};
    private Space space = (x, y, z) -> true;
    private double[] chosenExit;
    private double[] exit;
    private static final long LEAVING_NANOS = 1_000_000_000L;
    private volatile long leftAt = System.nanoTime() - LEAVING_NANOS;

    void space(Space space) {
        this.space = space;
    }

    double[] takeExit() {
        synchronized (entityLock) {
            double[] taken = exit;
            exit = null;
            return taken;
        }
    }

    private double[] findExit(BedrockEntityTracker.Tracked vehicle) {
        double lift = BedrockVehicles.exitLift(vehicle);
        double x = vehicle.x();
        double y = vehicle.y();
        double z = vehicle.z();
        if (!BedrockVehicles.isBoat(vehicle.javaIdentifier())
                || roomy(x, z, (int) Math.floor(y) + 1, y + lift + HEIGHT)) {
            return new double[] {x, y + lift, z};
        }
        for (double[] side : BESIDE) {
            if (roomy(x + side[0], z + side[1], (int) Math.floor(y + 0.01), y + HEIGHT)) {
                return new double[] {x + side[0], y + 0.01, z + side[1]};
            }
        }
        return new double[] {x, y + 0.1, z};
    }

    private boolean roomy(double x, double z, int from, double top) {
        for (int blockX = (int) Math.floor(x - HALF_WIDTH); blockX <= (int) Math.floor(x + HALF_WIDTH); blockX++) {
            for (int blockZ = (int) Math.floor(z - HALF_WIDTH); blockZ <= (int) Math.floor(z + HALF_WIDTH); blockZ++) {
                for (int blockY = from; blockY <= (int) Math.floor(top); blockY++) {
                    if (!space.free(blockX, blockY, blockZ)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private void left(BedrockEntityTracker.Tracked vehicle) {
        double[] chosen = System.nanoTime() - leftAt < LEAVING_NANOS ? chosenExit : null;
        chosenExit = null;
        exit = vehicle == null || vehicle() != null || !BedrockVehicles.movesRiderOut(vehicle) ? null
                : chosen != null ? chosen : findExit(vehicle);
    }

    boolean link(List<EntityLinkData> changes) {
        if (changes == null || changes.isEmpty()) {
            return false;
        }
        List<byte[]> packets = new ArrayList<>();
        boolean seatChanged;
        synchronized (entityLock) {
            long before = links.vehicleOf(localUniqueId.getAsLong());
            BedrockEntityTracker.Tracked ridden = vehicle();
            List<Long> changed = new ArrayList<>();
            for (EntityLinkData change : changes) {
                if (change != null) {
                    changed.addAll(links.apply(change));
                }
            }
            for (long vehicle : changed.stream().distinct().toList()) {
                addPassengers(vehicle, packets);
            }
            seatChanged = before != links.vehicleOf(localUniqueId.getAsLong());
            if (seatChanged) {
                left(ridden);
            }
        }
        if (seatChanged) {
            leftAt = System.nanoTime() - LEAVING_NANOS;
            stopDriving();
        }
        send(packets);
        return seatChanged;
    }

    void leash(long runtimeEntityId, EntityDataMap metadata) {
        if (metadata == null) {
            return;
        }
        Long holder = metadata.get(EntityDataTypes.LEASH_HOLDER);
        boolean released = metadata.isFlagPresent(EntityFlag.LEASHED)
                && !metadata.getFlag(EntityFlag.LEASHED);
        if (holder == null && !released) {
            return;
        }
        List<byte[]> packets = new ArrayList<>(1);
        synchronized (entityLock) {
            BedrockEntityTracker.Tracked tracked = entities.byRuntimeId(runtimeEntityId);
            if (tracked != null && links.leash(tracked.uniqueEntityId(),
                    released ? BedrockEntityLinks.NO_ENTITY : holder)) {
                addLeash(tracked.uniqueEntityId(), packets);
            }
        }
        send(packets);
    }

    void spawned(BedrockEntityTracker.Tracked tracked) {
        List<byte[]> packets = new ArrayList<>();
        synchronized (entityLock) {
            long unique = tracked.uniqueEntityId();
            if (!links.passengers(unique).isEmpty()) {
                addPassengers(unique, packets);
            }
            long vehicle = links.vehicleOf(unique);
            if (vehicle != BedrockEntityLinks.NO_ENTITY) {
                addPassengers(vehicle, packets);
            }
            if (links.holderOf(unique) != BedrockEntityLinks.NO_ENTITY) {
                addLeash(unique, packets);
            }
            for (long leashed : links.leashedTo(unique)) {
                addLeash(leashed, packets);
            }
        }
        send(packets);
    }

    boolean removed(long uniqueEntityId) {
        List<byte[]> packets = new ArrayList<>();
        boolean seatChanged;
        synchronized (entityLock) {
            long before = links.vehicleOf(localUniqueId.getAsLong());
            BedrockEntityTracker.Tracked ridden = vehicle();
            List<Long> leashed = links.leashedTo(uniqueEntityId);
            for (long vehicle : links.remove(uniqueEntityId)) {
                addPassengers(vehicle, packets);
            }
            for (long one : leashed) {
                addLeash(one, packets);
            }
            seatChanged = before != links.vehicleOf(localUniqueId.getAsLong());
            if (seatChanged) {
                left(ridden);
            }
        }
        if (seatChanged) {
            leftAt = System.nanoTime() - LEAVING_NANOS;
            stopDriving();
        }
        send(packets);
        return seatChanged;
    }

    void clear() {
        leftAt = System.nanoTime() - LEAVING_NANOS;
        synchronized (entityLock) {
            chosenExit = null;
            exit = null;
            links.clear();
        }
        stopDriving();
    }

    boolean mounted() {
        synchronized (entityLock) {
            return vehicle() != null;
        }
    }

    long vehicleRuntimeId() {
        synchronized (entityLock) {
            BedrockEntityTracker.Tracked vehicle = vehicle();
            return vehicle == null ? 0 : vehicle.runtimeEntityId();
        }
    }

    double[] seat() {
        synchronized (entityLock) {
            BedrockEntityTracker.Tracked vehicle = vehicle();
            return vehicle == null ? null : new double[] {vehicle.x(), vehicle.y(), vehicle.z()};
        }
    }

    void drive(double x, double y, double z, float yaw, float pitch, boolean onGround) {
        if (System.nanoTime() - leftAt < LEAVING_NANOS) {
            return;
        }
        BedrockEntityTracker.Tracked vehicle;
        synchronized (entityLock) {
            vehicle = vehicle();
            if (vehicle == null) {
                return;
            }
            entities.move(vehicle, x, y, z, yaw, pitch, yaw, onGround);
        }
        synchronized (this) {
            idleTicks = 0;
            drivenUniqueId = vehicle.uniqueEntityId();
            drivenPitch = pitch;
            drivenYaw = yaw + BedrockVehicles.yawOffset(vehicle.javaIdentifier());
            drivenPosition = new double[] {x, y, z};
            drivenHeight = BedrockVehicles.heightOffset(vehicle.javaIdentifier());
            drivenBoat = BedrockVehicles.isBoat(vehicle.javaIdentifier());
        }
    }

    synchronized void paddle(boolean left, boolean right) {
        paddleLeft = left;
        paddleRight = right;
    }

    synchronized void decorate(PlayerAuthInputPacket input) {
        if (idleTicks > DRIVING_TIMEOUT_TICKS) {
            return;
        }
        idleTicks++;
        input.getInputData().add(PlayerAuthInputData.IN_CLIENT_PREDICTED_IN_VEHICLE);
        input.setPredictedVehicle(drivenUniqueId);
        input.setVehicleRotation(Vector2f.from(drivenPitch, drivenYaw));
        input.setPosition(Vector3f.from((float) drivenPosition[0],
                (float) (drivenPosition[1] + drivenHeight), (float) drivenPosition[2]));
        if (drivenBoat) {
            steer(input);
        }
        if (paddleLeft) {
            input.getInputData().add(PlayerAuthInputData.PADDLE_LEFT);
        }
        if (paddleRight) {
            input.getInputData().add(PlayerAuthInputData.PADDLE_RIGHT);
        }
        int slot = (int) Math.floorMod(input.getTick(), (long) HISTORY);
        historyTicks[slot] = input.getTick();
        history[slot] = drivenPosition;
    }

    private void steer(PlayerAuthInputPacket input) {
        int way = (int) Math.signum(input.getMotion().getY());
        int side = steering.steer(input.getTick(), drivenYaw, way != 0);
        input.getInputData().removeAll(DIRECTIONS);
        if (way != 0) {
            input.getInputData().add(way > 0 ? PlayerAuthInputData.UP : PlayerAuthInputData.DOWN);
        }
        if (side != 0) {
            input.getInputData().add(side < 0 ? PlayerAuthInputData.LEFT : PlayerAuthInputData.RIGHT);
        }
        if (way != 0 && side != 0) {
            input.getInputData().add(way > 0
                    ? side < 0 ? PlayerAuthInputData.UP_LEFT : PlayerAuthInputData.UP_RIGHT
                    : side < 0 ? PlayerAuthInputData.DOWN_LEFT : PlayerAuthInputData.DOWN_RIGHT);
        }
        double length = Math.max(1, Math.hypot(side, way));
        Vector2f move = Vector2f.from((float) (-side / length), (float) (way / length));
        input.setMotion(move);
        input.setRawMoveVector(move);
    }

    void sneak(boolean held) {
        boolean pressed;
        synchronized (this) {
            pressed = held && !sneaking;
            sneaking = held;
        }
        if (!pressed) {
            return;
        }
        InteractPacket leave;
        synchronized (entityLock) {
            BedrockEntityTracker.Tracked vehicle = vehicle();
            if (vehicle == null) {
                return;
            }
            leave = new InteractPacket();
            leave.setAction(InteractPacket.Action.LEAVE_VEHICLE);
            leave.setRuntimeEntityId(vehicle.runtimeEntityId());
            chosenExit = findExit(vehicle);
            leave.setMousePosition(Vector3f.from((float) chosenExit[0],
                    (float) (chosenExit[1] + BedrockFeet.EYE_HEIGHT), (float) chosenExit[2]));
        }
        stopDriving();
        leftAt = System.nanoTime();
        backend.accept(leave);
    }

    boolean backendMoved(long runtimeEntityId, Double x, Double feetY, Double z) {
        if (!driving()) {
            return false;
        }
        BedrockEntityTracker.Tracked vehicle;
        double targetX;
        double targetY;
        double targetZ;
        double apart;
        synchronized (entityLock) {
            vehicle = vehicle();
            if (vehicle == null || vehicle.runtimeEntityId() != runtimeEntityId) {
                return false;
            }
            targetX = x == null ? vehicle.x() : x;
            targetY = feetY == null ? vehicle.y() : feetY;
            targetZ = z == null ? vehicle.z() : z;
            apart = distance(targetX - vehicle.x(), targetY - vehicle.y(), targetZ - vehicle.z());
        }
        if (apart > MOVE_TOLERANCE) {
            place(vehicle, targetX, targetY, targetZ);
        }
        return true;
    }

    void correct(CorrectPlayerMovePredictionPacket correction) {
        Vector3f position = correction.getPosition();
        BedrockEntityTracker.Tracked vehicle;
        synchronized (entityLock) {
            vehicle = vehicle();
        }
        if (vehicle == null || position == null) {
            return;
        }
        double[] then;
        double[] latest;
        double[] before;
        boolean steady;
        synchronized (this) {
            int slot = (int) Math.floorMod(correction.getTick(), (long) HISTORY);
            then = historyTicks[slot] == correction.getTick() ? history[slot] : null;
            Vector2f rotation = correction.getVehicleRotation();
            if (then != null && drivenBoat && rotation != null) {
                Float spin = correction.getVehicleAngularVelocity();
                steering.corrected(correction.getTick(), rotation.getY(), spin == null ? null : (double) spin);
            }
            long newest = 0;
            for (long each : historyTicks) {
                newest = Math.max(newest, each);
            }
            latest = history[(int) Math.floorMod(newest, (long) HISTORY)];
            int earlier = (int) Math.floorMod(newest - 1, (long) HISTORY);
            before = historyTicks[earlier] == newest - 1 ? history[earlier] : null;
            steady = steady(newest);
        }
        if (then == null) {
            return;
        }
        double offX = position.getX() - then[0];
        double offY = position.getY() - BedrockVehicles.heightOffset(vehicle.javaIdentifier())
                - then[1];
        double offZ = position.getZ() - then[2];
        if (BedrockVehicles.isBoat(vehicle.javaIdentifier()) && latest != null && before != null
                && distance(offX, offY, offZ) <= MOVE_TOLERANCE && Math.abs(offY) <= 1) {
            if (!steady && distance(offX, 0, offZ) <= TOO_FAR) {
                return;
            }
            push(vehicle, offX, offZ, latest[0] - before[0], latest[1] - before[1], latest[2] - before[2]);
            return;
        }
        if (distance(offX, offY, offZ) <= CORRECTION_TOLERANCE) {
            return;
        }
        synchronized (this) {
            Arrays.fill(historyTicks, 0);
        }
        place(vehicle, vehicle.x() + offX, vehicle.y() + offY, vehicle.z() + offZ);
    }

    private boolean steady(long newest) {
        double[][] seen = new double[4][];
        long[] at = {newest, newest - 1, newest - STEADY_TICKS, newest - STEADY_TICKS - 1};
        for (int i = 0; i < at.length; i++) {
            int slot = (int) Math.floorMod(at[i], (long) HISTORY);
            if (historyTicks[slot] != at[i] || history[slot] == null) {
                return true;
            }
            seen[i] = history[slot];
        }
        return distance(seen[0][0] - seen[1][0] - seen[2][0] + seen[3][0], 0,
                seen[0][2] - seen[1][2] - seen[2][2] + seen[3][2]) <= STEADY;
    }

    private void push(BedrockEntityTracker.Tracked boat, double offX, double offZ,
            double wayX, double wayY, double wayZ) {
        double off = Math.hypot(offX, offZ);
        if (off <= DRIFT) {
            return;
        }
        double share = Math.min(PUSH, MOST_PUSH / off);
        try {
            send(List.of(encoder.entityMotion(
                    boat.entityId(), wayX + offX * share, wayY, wayZ + offZ * share)));
        } catch (JavaProtocolException exception) {
            logger.accept("Could not push a boat: " + exception);
        }
    }

    private synchronized void stopDriving() {
        steering.forget();
        idleTicks = DRIVING_TIMEOUT_TICKS + 1;
        paddleLeft = false;
        paddleRight = false;
        Arrays.fill(historyTicks, 0);
        Arrays.fill(history, null);
    }

    private synchronized boolean driving() {
        return idleTicks <= DRIVING_TIMEOUT_TICKS;
    }

    private void place(BedrockEntityTracker.Tracked vehicle, double x, double y, double z) {
        synchronized (entityLock) {
            entities.move(vehicle, x, y, z, null, null, null, vehicle.onGround());
        }
        synchronized (this) {
            drivenPosition = new double[] {x, y, z};
        }
        try {
            send(List.of(encoder.moveVehicle(x, y, z, vehicle.yaw(), vehicle.pitch())));
        } catch (JavaProtocolException exception) {
            logger.accept("Could not move the vehicle: " + exception);
        }
    }

    private BedrockEntityTracker.Tracked vehicle() {
        long unique = links.vehicleOf(localUniqueId.getAsLong());
        return unique == BedrockEntityLinks.NO_ENTITY ? null : entities.byUniqueId(unique);
    }

    private int javaId(long uniqueEntityId) {
        if (uniqueEntityId == localUniqueId.getAsLong()) {
            return localEntityId;
        }
        BedrockEntityTracker.Tracked tracked = entities.byUniqueId(uniqueEntityId);
        return tracked == null ? -1 : tracked.entityId();
    }

    private int seatId(long vehicle) {
        BedrockEntityTracker.Tracked tracked = entities.byUniqueId(vehicle);
        return tracked != null && CUSHION.equals(tracked.backendIdentifier())
                && tracked.interactionEntityId() >= 0 ? tracked.interactionEntityId() : javaId(vehicle);
    }

    private void addPassengers(long vehicle, List<byte[]> packets) {
        int vehicleId = seatId(vehicle);
        if (vehicleId < 0 || !joined.getAsBoolean()) {
            return;
        }
        int[] riders = links.passengers(vehicle).stream()
                .mapToInt(this::javaId)
                .filter(id -> id >= 0)
                .toArray();
        try {
            packets.add(encoder.setPassengers(vehicleId, riders));
        } catch (JavaProtocolException exception) {
            logger.accept("Could not build the passengers: " + exception);
        }
    }

    private void addLeash(long leashed, List<byte[]> packets) {
        int source = javaId(leashed);
        if (source < 0 || !joined.getAsBoolean()) {
            return;
        }
        long holder = links.holderOf(leashed);
        int target = holder == BedrockEntityLinks.NO_ENTITY ? 0 : Math.max(0, javaId(holder));
        try {
            packets.add(encoder.setEntityLink(source, target));
        } catch (JavaProtocolException exception) {
            logger.accept("Could not build a leash: " + exception);
        }
    }

    private static double distance(double x, double y, double z) {
        return Math.sqrt(x * x + y * y + z * z);
    }

    private void send(List<byte[]> packets) {
        try {
            for (byte[] packet : packets) {
                output.write(packet);
            }
        } catch (IOException | RuntimeException exception) {
            logger.accept("Could not deliver a ride: " + exception);
        }
    }
}
