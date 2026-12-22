/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.LevelEvent;
import org.cloudburstmc.protocol.bedrock.data.LevelEventType;
import org.cloudburstmc.protocol.bedrock.data.ParticleType;
import org.cloudburstmc.protocol.bedrock.data.SoundEvent;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType;
import org.cloudburstmc.protocol.bedrock.packet.ExplodePacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelEventGenericPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelEventPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelSoundEventPacket;
import org.cloudburstmc.protocol.bedrock.packet.SpawnParticleEffectPacket;
import org.cloudburstmc.protocol.bedrock.packet.StopSoundPacket;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.Particle;

import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.IntUnaryOperator;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;

final class BedrockWorldEvents {
    interface Output {
        void write(byte[] frame) throws IOException;
    }

    static final int GAME_EVENT_START_RAINING = 1;
    static final int GAME_EVENT_STOP_RAINING = 2;
    static final int GAME_EVENT_RAIN_LEVEL = 7;
    static final int GAME_EVENT_THUNDER_LEVEL = 8;

    private static final long TICK_NANOS = 50_000_000L;
    private static final long OWN_BREAK_NANOS = 1_500_000_000L;
    private static final long OWN_USE_NANOS = 600_000_000L;
    private static final long CRACK_LIFETIME_NANOS = 90_000_000_000L;
    private static final int CLEAR_STAGE = 255;

    private static final class Crack {
        private final int breakerId;
        private final long startedAt;
        private double progress;
        private double perTick;
        private long updatedAt;
        private int sent = -1;

        private Crack(int breakerId, long now) {
            this.breakerId = breakerId;
            this.startedAt = now;
            this.updatedAt = now;
        }

        private double progressAt(long now) {
            return progress + perTick * ((now - updatedAt) / (double) TICK_NANOS);
        }
    }

    private final Java776ClientboundEncoder encoder;
    private final Output output;
    private final IntUnaryOperator javaState;
    private final BooleanSupplier hashedIds;
    private final BooleanSupplier live;
    private final LongFunction<Vector3f> entityPosition;
    private final BiConsumer<String, String> logOnce;
    private final LongSupplier clock;

    private final Map<Vector3i, Crack> cracks = new HashMap<>();
    private final Map<Vector3i, Long> ownBreaks = new HashMap<>();
    private final Map<Vector3i, Long> ownUses = new HashMap<>();
    private Vector3i mining;
    private int nextBreakerId = 0x40000000;
    private float rain;
    private float thunder;

    BedrockWorldEvents(Java776ClientboundEncoder encoder, Output output, IntUnaryOperator javaState,
            BooleanSupplier hashedIds, BooleanSupplier live, LongFunction<Vector3f> entityPosition,
            BiConsumer<String, String> logOnce, LongSupplier clock) {
        this.encoder = encoder;
        this.output = output;
        this.javaState = javaState;
        this.hashedIds = hashedIds;
        this.live = live;
        this.entityPosition = entityPosition;
        this.logOnce = logOnce;
        this.clock = clock;
    }

    synchronized void onLevelEvent(LevelEventPacket packet) {
        LevelEventType type = packet.getType();
        Vector3f at = packet.getPosition() == null ? Vector3f.ZERO : packet.getPosition();
        int data = packet.getData();
        if (type instanceof ParticleType particle) {
            BedrockParticles.forType(particle.name(), data).ifPresentOrElse(
                    burst -> send(burst, at),
                    () -> generic(particle.name(), at, data));
            return;
        }
        if (!(type instanceof LevelEvent event)) {
            return;
        }
        Vector3i block = at.toInt();
        String name = event.name();
        if (name.startsWith("SOUND_")) {
            return;
        }
        switch (name) {
            case "PARTICLE_DESTROY_BLOCK" -> {
                int state = javaState.applyAsInt(data);
                if (state > 0 && !ownBreak(block)) {
                    write(() -> encoder.blockBreakEffect(block.getX(), block.getY(), block.getZ(), state));
                }
            }
            case "PARTICLE_DESTROY_BLOCK_NO_SOUND" -> blockDust(block, at, data, 24);
            case "PARTICLE_CRACK_BLOCK" -> blockDust(block, at, hashedIds.getAsBoolean() ? data : data & 0xFFFFFF, 3);
            case "PARTICLE_BREAK_BLOCK_DOWN", "PARTICLE_BREAK_BLOCK_UP", "PARTICLE_BREAK_BLOCK_NORTH",
                    "PARTICLE_BREAK_BLOCK_SOUTH", "PARTICLE_BREAK_BLOCK_WEST", "PARTICLE_BREAK_BLOCK_EAST" ->
                    blockDust(block, at, data, 3);
            case "BLOCK_START_BREAK" -> startCrack(block, data);
            case "BLOCK_UPDATE_BREAK" -> updateCrack(block, data);
            case "BLOCK_STOP_BREAK" -> clearCrack(block);
            case "START_RAINING" -> weather(1F, thunder);
            case "STOP_RAINING" -> weather(0F, thunder);
            case "START_THUNDERSTORM" -> weather(rain, 1F);
            case "STOP_THUNDERSTORM" -> weather(rain, 0F);
            case "PARTICLE_POTION_SPLASH" -> levelEvent(2002, block, data & 0xFFFFFF);
            case "PARTICLE_EYE_OF_ENDER_DEATH" -> levelEvent(2003, block, 0);
            case "PARTICLE_CROP_GROWTH" -> levelEvent(1505, block, 15);
            case "PARTICLE_EVAPORATE", "PARTICLE_EVAPORATE_WATER" -> levelEvent(2009, block, 0);
            case "PARTICLE_ELECTRIC_SPARK" -> levelEvent(3002, block, -1);
            case "PARTICLE_WAX_ON" -> levelEvent(3003, block, 0);
            case "PARTICLE_WAX_OFF" -> levelEvent(3004, block, 0);
            case "PARTICLE_SCRAPE" -> levelEvent(3005, block, 0);
            case "PARTICLE_SCULK_SHRIEK" -> levelEvent(3007, block, 0);
            case "ANIMATION_SPAWN_COBWEB" -> levelEvent(3018, block, 0);
            case "PARTICLE_SHOOT" -> send(BedrockParticles.burst("smoke", 0.1F, 0.02F, 10), at);
            case "PARTICLE_SHOOT_WHITE_SMOKE" -> send(BedrockParticles.burst("white_smoke", 0.1F, 0.02F, 10), at);
            case "PARTICLE_MOB_BLOCK_SPAWN" -> levelEvent(2004, block, 0);
            case "PARTICLE_DEATH_SMOKE" -> send(BedrockParticles.burst("poof", 0.4F, 0.02F, 20), at);
            case "PARTICLE_EXPLOSION", "CAULDRON_EXPLODE" ->
                    send(BedrockParticles.burst("explosion", 0F, 0F, 1), at);
            case "PARTICLE_BLOCK_EXPLOSION" -> send(BedrockParticles.burst("explosion_emitter", 0F, 0F, 1), at);
            case "PARTICLE_CRIT" -> send(BedrockParticles.burst("crit", 0.3F, 0.3F, 10), at);
            case "PARTICLE_TELEPORT", "PARTICLE_DRAGON_EGG" ->
                    send(BedrockParticles.burst("portal", 0.5F, 0.5F, 32), at);
            case "PARTICLE_TELEPORT_TRAIL" -> send(BedrockParticles.burst("reverse_portal", 0.3F, 0.1F, 16), at);
            case "PARTICLE_BUBBLES" -> send(BedrockParticles.burst("bubble", 0.4F, 0.1F, 16), at);
            case "PARTICLE_FIZZ_EFFECT" -> send(BedrockParticles.burst("large_smoke", 0.3F, 0F, 8), at);
            case "PARTICLE_DRIPSTONE_DRIP" -> send(BedrockParticles.burst("dripping_water", 0F, 0F, 1), at);
            case "PARTICLE_CROP_EATEN" -> send(BedrockParticles.burst("happy_villager", 0.3F, 0F, 4), at);
            case "PARTICLE_DESTROY_ARMOR_STAND", "PARTICLE_DESTROY_EGG", "PARTICLE_DENY_BLOCK" ->
                    send(BedrockParticles.burst("poof", 0.4F, 0.02F, 8), at);
            case "PARTICLE_TURTLE_EGG", "PARTICLE_BREAKING_EGG" ->
                    send(BedrockParticles.burst("egg_crack", 0.4F, 0F, 6), at);
            case "PARTICLE_KNOCKBACK_ROAR" -> send(BedrockParticles.burst("poof", 1.5F, 0.2F, 30), at);
            case "PARTICLE_SMASH_ATTACK_GROUND_DUST" -> levelEvent(2013, block, data > 0 ? data : 100);
            case "PARTICLE_WIND_EXPLOSION" -> send(BedrockParticles.burst("gust_emitter_small", 0F, 0F, 1), at);
            case "PARTICLE_BREEZE_WIND_EXPLOSION" ->
                    send(BedrockParticles.burst("gust_emitter_large", 0F, 0F, 1), at);
            case "SCULK_CATALYST_BLOOM" -> send(BedrockParticles.burst("sculk_soul", 0.2F, 0.02F, 2), at);
            case "SCULK_CHARGE", "SCULK_CHARGE_POP" ->
                    send(BedrockParticles.burst("sculk_charge_pop", 0.3F, 0F, 4), at);
            case "SONIC_EXPLOSION" -> send(BedrockParticles.burst("sonic_boom", 0F, 0F, 1), at);
            case "DUST_PLUME" -> send(BedrockParticles.burst("dust_plume", 0.2F, 0.02F, 7), at);
            default -> {
                if (BedrockSounds.forLevelEvent(name).isEmpty()) {
                    logOnce.accept("level event " + name, "has no Java effect for level event " + name);
                }
            }
        }
    }

    private void generic(String type, Vector3f at, int data) {
        switch (type) {
            case "TERRAIN", "BLOCK_FORCE_FIELD", "FALLING_DUST" -> blockDust(at.toInt(), at, data, 8);
            default -> logOnce.accept("particle type " + type, "has no Java particle for " + type);
        }
    }

    synchronized void onGeneric(LevelEventGenericPacket packet) {
        String type = String.valueOf(packet.getType());
        String keys = packet.getTag() instanceof NbtMap tag
                ? tag.keySet().toString() : String.valueOf(packet.getTag());
        logOnce.accept("generic level event " + type,
                "has no Java effect for generic level event " + type + " " + keys);
    }

    void onParticleEffect(SpawnParticleEffectPacket packet) {
        Vector3f at = packet.getPosition() == null ? Vector3f.ZERO : packet.getPosition();
        if (packet.getUniqueEntityId() != -1) {
            Vector3f anchor = entityPosition.apply(packet.getUniqueEntityId());
            if (anchor == null) {
                return;
            }
            at = anchor.add(at);
        }
        Vector3f position = at;
        if ("minecraft:shriek_particle".equals(packet.getIdentifier())) {
            levelEvent(3007, position.toInt(), 0);
            return;
        }
        BedrockParticles.forIdentifier(packet.getIdentifier()).ifPresentOrElse(
                burst -> {
                    logOnce.accept("particle sent " + packet.getIdentifier(), "draws particle "
                            + packet.getIdentifier() + " molang " + packet.getMolangVariablesJson() + " as " + burst.particle().name()
                            + " x" + burst.count());
                    send(BedrockParticles.with(burst, packet.getMolangVariablesJson().orElse(null)), position);
                },
                () -> logOnce.accept("particle " + packet.getIdentifier(),
                        "has no Java particle for " + packet.getIdentifier()));
    }

    synchronized void onExplode(ExplodePacket packet) {
        Vector3f at = packet.getPosition();
        if (at != null) {
            send(BedrockParticles.burst(packet.getRadius() >= 2F ? "explosion_emitter" : "explosion",
                    0F, 0F, 1), at);
        }
    }

    private static final int SOURCE_MUSIC = 1;

    private static final int SOURCE_RECORDS = 2;

    synchronized void onStopSound(StopSoundPacket packet) {
        if (packet.isStoppingAllSound()) {
            write(() -> encoder.stopSound(null, SOURCE_MUSIC));
            write(() -> encoder.stopSound(null, SOURCE_RECORDS));
            return;
        }
        BedrockSounds.forName(packet.getSoundName()).ifPresent(
                sound -> write(() -> encoder.stopSound(sound.id(), -1)));
    }

    synchronized boolean onSound(LevelSoundEventPacket packet) {
        SoundEvent event = packet.getSound();
        if (event == null) {
            return false;
        }
        Vector3f at = packet.getPosition() == null ? Vector3f.ZERO : packet.getPosition();
        Vector3i block = at.toInt();
        String name = event.name();
        BedrockBlockSounds.Block known = hashedIds.getAsBoolean()
                ? BedrockBlockSounds.of(packet.getExtraData()) : null;
        switch (name) {
            case "PLACE" -> {
                if (ownUse(block)) {
                    return true;
                }
                if (known == null) {
                    logOnce.accept("place sound " + packet.getExtraData(),
                            "has no Java place sound for backend block " + packet.getExtraData());
                } else {
                    play("minecraft:block." + known.material() + ".place", BedrockSounds.BLOCKS, at, 1F, 0.8F);
                }
                return true;
            }
            case "DOOR_OPEN", "DOOR_CLOSE", "TRAPDOOR_OPEN", "TRAPDOOR_CLOSE",
                    "FENCE_GATE_OPEN", "FENCE_GATE_CLOSE" -> {
                if (ownUse(block)) {
                    return true;
                }
                if (known == null) {
                    return false;
                }
                play(openingSound(name, known.door()), BedrockSounds.BLOCKS, at, 1F, 1F);
                return true;
            }
            case "BUTTON_CLICK_ON", "BUTTON_CLICK_OFF", "POWER_ON", "POWER_OFF" -> {
                return ownUse(block);
            }
            case "STOP_RECORD" -> {
                write(() -> encoder.stopSound(null, BedrockSounds.RECORDS));
                return true;
            }
            case "BREAK", "BREAK_BLOCK", "HIT", "ITEM_USE_ON" -> {
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    static String openingSound(String event, String door) {
        String action = event.endsWith("_OPEN") ? ".open" : ".close";
        if (event.startsWith("FENCE_GATE")) {
            return "minecraft:block." + (door.isEmpty() || door.equals("wooden") ? "" : door + "_")
                    + "fence_gate" + action;
        }
        String kind = event.startsWith("TRAPDOOR") ? "_trapdoor" : "_door";
        return "minecraft:block." + (door.isEmpty() ? "wooden" : door) + kind + action;
    }

    static OptionalInt entityStatus(EntityEventType type) {
        int status = switch (type.name()) {
            case "JUMP" -> 1;
            case "ATTACK_START" -> 4;
            case "ATTACK_STOP" -> 5;
            case "TAME_FAILED" -> 6;
            case "TAME_SUCCEEDED" -> 7;
            case "SHAKE_WETNESS" -> 8;
            case "EAT_GRASS" -> 10;
            case "GOLEM_FLOWER_OFFER" -> 11;
            case "LOVE_PARTICLES" -> 12;
            case "VILLAGER_ANGRY" -> 13;
            case "VILLAGER_HAPPY" -> 14;
            case "WITCH_HAT_MAGIC" -> 15;
            case "ZOMBIE_VILLAGER_CURE" -> 16;
            case "FIREWORK_EXPLODE" -> 17;
            case "IN_LOVE_HEARTS" -> 18;
            case "SILVERFISH_MERGE_WITH_STONE" -> 20;
            case "GUARDIAN_ATTACK_ANIMATION" -> 21;
            case "GOLEM_FLOWER_WITHDRAW" -> 34;
            case "CONSUME_TOTEM" -> 35;
            case "SHAKE_WETNESS_STOP" -> 56;
            case "DEATH_SMOKE_CLOUD" -> 60;
            default -> -1;
        };
        return status < 0 ? OptionalInt.empty() : OptionalInt.of(status);
    }

    synchronized void startBreaking(Vector3i block) {
        mining = block;
        ownBreaks.put(block, clock.getAsLong() + OWN_BREAK_NANOS);
        clearCrack(block);
    }

    synchronized void stopBreaking(Vector3i block, boolean finished) {
        if (block.equals(mining)) {
            mining = null;
        }
        if (finished) {
            ownBreaks.put(block, clock.getAsLong() + OWN_BREAK_NANOS);
        } else {
            ownBreaks.remove(block);
        }
    }

    synchronized void used(Vector3i clicked, Vector3i adjacent) {
        long until = clock.getAsLong() + OWN_USE_NANOS;
        ownUses.put(clicked, until);
        ownUses.put(adjacent, until);
    }

    synchronized void blockChanged(int x, int y, int z) {
        if (!cracks.isEmpty()) {
            clearCrack(Vector3i.from(x, y, z));
        }
    }

    synchronized void weatherFromStart(float rainLevel, float lightningLevel) {
        weather(rainLevel > 0F ? 1F : 0F, lightningLevel > 0F ? 1F : 0F);
    }

    synchronized void worldEntered() {
        cracks.clear();
        ownBreaks.clear();
        ownUses.clear();
        mining = null;
        if (rain > 0F || thunder > 0F) {
            sendWeather();
        }
    }

    synchronized void tick() {
        if (cracks.isEmpty()) {
            return;
        }
        long now = clock.getAsLong();
        for (Iterator<Map.Entry<Vector3i, Crack>> iterator = cracks.entrySet().iterator(); iterator.hasNext();) {
            Map.Entry<Vector3i, Crack> entry = iterator.next();
            Crack crack = entry.getValue();
            if (now - crack.startedAt > CRACK_LIFETIME_NANOS) {
                sendStage(entry.getKey(), crack, CLEAR_STAGE);
                iterator.remove();
                continue;
            }
            int stage = stage(crack.progressAt(now));
            if (stage != crack.sent) {
                crack.sent = stage;
                sendStage(entry.getKey(), crack, stage);
            }
        }
    }

    static int stage(double progress) {
        return Math.max(0, Math.min(9, (int) (progress * 10)));
    }

    private void startCrack(Vector3i block, int data) {
        if (block.equals(mining)) {
            return;
        }
        long now = clock.getAsLong();
        Crack existing = cracks.get(block);
        Crack crack = new Crack(existing == null ? nextBreakerId++ : existing.breakerId, now);
        crack.perTick = Math.max(0, data) / 65535.0;
        crack.sent = 0;
        cracks.put(block, crack);
        sendStage(block, crack, 0);
    }

    private void updateCrack(Vector3i block, int data) {
        Crack crack = cracks.get(block);
        if (crack == null) {
            return;
        }
        long now = clock.getAsLong();
        crack.progress = crack.progressAt(now);
        crack.updatedAt = now;
        crack.perTick = Math.max(0, data) / 65535.0;
    }

    private void clearCrack(Vector3i block) {
        Crack crack = cracks.remove(block);
        if (crack != null) {
            sendStage(block, crack, CLEAR_STAGE);
        }
    }

    private void sendStage(Vector3i block, Crack crack, int stage) {
        write(() -> encoder.blockDestruction(
                crack.breakerId, block.getX(), block.getY(), block.getZ(), stage));
    }

    private boolean ownBreak(Vector3i block) {
        long now = clock.getAsLong();
        ownBreaks.values().removeIf(until -> until - now < 0);
        return block.equals(mining) || ownBreaks.containsKey(block);
    }

    private boolean ownUse(Vector3i block) {
        long now = clock.getAsLong();
        ownUses.values().removeIf(until -> until - now < 0);
        return ownUses.containsKey(block);
    }

    private void blockDust(Vector3i block, Vector3f at, int runtimeId, int count) {
        int state = javaState.applyAsInt(runtimeId);
        if (state > 0 && !ownBreak(block)) {
            send(new BedrockParticles.Burst(new Particle("block", state, 1F), 0.25F, 0.05F, count), at);
        }
    }

    private void weather(float newRain, float newThunder) {
        boolean changed = newRain != rain || newThunder != thunder;
        rain = newRain;
        thunder = newThunder;
        if (changed) {
            sendWeather();
        }
    }

    private void sendWeather() {
        if (!live.getAsBoolean()) {
            return;
        }
        boolean wet = rain > 0F;
        write(() -> encoder.gameEvent(wet ? GAME_EVENT_START_RAINING : GAME_EVENT_STOP_RAINING, 0F));
        write(() -> encoder.gameEvent(GAME_EVENT_RAIN_LEVEL, rain));
        write(() -> encoder.gameEvent(GAME_EVENT_THUNDER_LEVEL, thunder));
    }

    private void levelEvent(int type, Vector3i block, int data) {
        write(() -> encoder.levelEvent(type, block.getX(), block.getY(), block.getZ(), data, false));
    }

    private void send(BedrockParticles.Burst burst, Vector3f at) {
        write(() -> encoder.levelParticles(burst.particle(), at.getX(), at.getY() + burst.up(), at.getZ(),
                burst.spreadX(), burst.spreadY(), burst.spreadZ(), burst.speed(), burst.count()));
    }

    private void play(String sound, int source, Vector3f at, float volume, float pitch) {
        write(() -> encoder.sound(sound, source, at.getX(), at.getY(), at.getZ(), volume, pitch,
                ThreadLocalRandom.current().nextLong()));
    }

    private interface Frame {
        byte[] encode() throws IOException;
    }

    private void write(Frame frame) {
        try {
            output.write(frame.encode());
        } catch (IOException | RuntimeException exception) {
            logOnce.accept("world event write", "could not deliver a world event: " + exception);
        }
    }
}
