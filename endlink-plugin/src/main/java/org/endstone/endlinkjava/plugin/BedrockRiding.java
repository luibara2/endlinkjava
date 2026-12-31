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

    private static final int DRIVING_TIMEOUT_TICKS = 5;
    private static final int HISTORY = 64;
    private static final double CORRECTION_TOLERANCE = 0.5;
    private static final double MOVE_TOLERANCE = 4.0;
    private static final double TURN_TOLERANCE = 3.0;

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
    private final float[] historyYaw = new float[HISTORY];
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

    boolean link(List<EntityLinkData> changes) {
        if (changes == null || changes.isEmpty()) {
            return false;
        }
        List<byte[]> packets = new ArrayList<>();
        boolean seatChanged;
        synchronized (entityLock) {
            long before = links.vehicleOf(localUniqueId.getAsLong());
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
        }
        if (seatChanged) {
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
            List<Long> leashed = links.leashedTo(uniqueEntityId);
            for (long vehicle : links.remove(uniqueEntityId)) {
                addPassengers(vehicle, packets);
            }
            for (long one : leashed) {
                addLeash(one, packets);
            }
            seatChanged = before != links.vehicleOf(localUniqueId.getAsLong());
        }
        if (seatChanged) {
            stopDriving();
        }
        send(packets);
        return seatChanged;
    }

    void clear() {
        synchronized (entityLock) {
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
        if (paddleLeft) {
            input.getInputData().add(PlayerAuthInputData.PADDLE_LEFT);
        }
        if (paddleRight) {
            input.getInputData().add(PlayerAuthInputData.PADDLE_RIGHT);
        }
        int slot = (int) Math.floorMod(input.getTick(), (long) HISTORY);
        historyTicks[slot] = input.getTick();
        history[slot] = drivenPosition;
        historyYaw[slot] = drivenYaw;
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
            leave.setMousePosition(Vector3f.from((float) vehicle.x(),
                    (float) (vehicle.y() + BedrockVehicles.heightOffset(vehicle.javaIdentifier())),
                    (float) vehicle.z()));
        }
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
        float yawThen;
        synchronized (this) {
            int slot = (int) Math.floorMod(correction.getTick(), (long) HISTORY);
            then = historyTicks[slot] == correction.getTick() ? history[slot] : null;
            yawThen = historyYaw[slot];
        }
        if (then == null) {
            return;
        }
        double offX = position.getX() - then[0];
        double offY = position.getY() - BedrockVehicles.heightOffset(vehicle.javaIdentifier())
                - then[1];
        double offZ = position.getZ() - then[2];
        Vector2f rotation = correction.getVehicleRotation();
        double turn = rotation == null || !BedrockVehicles.isBoat(vehicle.javaIdentifier())
                ? 0 : Math.IEEEremainder(rotation.getY() - yawThen, 360);
        if (distance(offX, offY, offZ) <= CORRECTION_TOLERANCE && Math.abs(turn) <= TURN_TOLERANCE) {
            return;
        }
        synchronized (entityLock) {
            entities.move(vehicle, vehicle.x(), vehicle.y(), vehicle.z(),
                    (float) (vehicle.yaw() + turn), null, null, vehicle.onGround());
        }
        synchronized (this) {
            Arrays.fill(historyTicks, 0);
        }
        place(vehicle, vehicle.x() + offX, vehicle.y() + offY, vehicle.z() + offZ);
    }

    private synchronized void stopDriving() {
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

    private void addPassengers(long vehicle, List<byte[]> packets) {
        int vehicleId = javaId(vehicle);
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
