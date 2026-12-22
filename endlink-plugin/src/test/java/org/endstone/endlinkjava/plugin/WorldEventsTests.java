/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.LevelEvent;
import org.cloudburstmc.protocol.bedrock.data.SoundEvent;
import org.cloudburstmc.protocol.bedrock.packet.LevelEventPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelSoundEventPacket;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776ParticleTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

final class WorldEventsTests {
    private WorldEventsTests() {
    }

    static void particles() throws Exception {
        check(Java776ParticleTypes.count() == 125, "26.2 has 125 particle types");
        Java776ClientboundEncoder encoder = new Java776ClientboundEncoder(1 << 16);
        for (BedrockParticles.Burst burst : BedrockParticles.all().toList()) {
            encoder.levelParticles(burst.particle(), 0, 0, 0, 0, 0, 0, 0, 1);
        }
        for (String type : List.of("RED_DUST", "MOB_SPELL", "MOB_SPELL_INSTANTANEOUS", "DRAGON_BREATH")) {
            encoder.levelParticles(BedrockParticles.forType(type, 0).orElseThrow().particle(),
                    0, 0, 0, 0, 0, 0, 0, 1);
        }
        BedrockParticles.Burst wire = BedrockParticles.forIdentifier("minecraft:redstone_wire_dust_particle").orElseThrow();
        check(wire.count() == 1 && wire.particle().argument() == 0xFFFF0000, "one red speck");
        String blue = "[{\"name\":\"variable.color\",\"value\":{\"type\":\"member_array\",\"value\":["
                + "{\"name\":\".r\",\"value\":{\"type\":\"float\",\"value\":0.0}},"
                + "{\"name\":\".g\",\"value\":{\"type\":\"float\",\"value\":0.5}},"
                + "{\"name\":\".b\",\"value\":{\"type\":\"float\",\"value\":1.0}}]}}]";
        BedrockParticles.Burst spell = BedrockParticles.forIdentifier("minecraft:mobspell_emitter").orElseThrow();
        check(BedrockParticles.with(spell, blue).particle().argument() == 0xFF0080FF, "the backend's colour");
        check(BedrockParticles.with(spell, blue.replace("variable.color", "variable.other")).equals(spell), "no colour");
        for (String bad : List.of("", "[", "{}", "[1]", "[{\"name\":1}]", "[{\"name\":\"variable.color\",\"value\":{}}]")) {
            check(BedrockParticles.with(spell, bad).equals(spell), "unreadable variables are left alone");
        }
        BedrockParticles.Burst spark = BedrockParticles.with(
                BedrockParticles.forIdentifier("minecraft:basic_crit_particle").orElseThrow(),
                blue.replace("color", "direction").replace(".r", ".x").replace(".g", ".y").replace(".b", ".z"));
        check(spark.count() == 0 && spark.spreadX() == 0F && spark.spreadY() == 0.5F && spark.spreadZ() == 1F,
                "a direction becomes the particle's motion");
        check(BedrockParticles.note(new float[] {0.35F, 0.91F, 0F}) == 0, "the first note is green");
        BedrockParticles.Burst snow = BedrockParticles.read("snowflake 168 10.44,2.32,10.44 0");
        check(snow.count() == 168 && snow.spreadY() == 2.32F && snow.spreadZ() == 10.44F, "a pack's own particle");
        byte[] simple = encoder.levelParticles(
                Java776ClientboundEncoder.Particle.of("flame"), 1, 2, 3, 0, 0, 0, 0, 1);
        check(simple[0] == 0x2f && simple.length == 1 + 2 + 24 + 16 + 4 + 1, "particle layout");
    }

    static void blockSoundHashes() throws Exception {
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        List<String> unknown = new ArrayList<>();
        BedrockBlockSounds.all().forEach((hash, block) -> {
            if (!mapping.hasNetworkId(hash)) {
                unknown.add(block.identifier() + block.states());
            }
        });
        check(unknown.isEmpty(), "block states missing from the palette: " + unknown);
        check(BedrockWorldEvents.openingSound("DOOR_OPEN", "iron").equals("minecraft:block.iron_door.open"),
                "iron door sound");
        check(BedrockWorldEvents.openingSound("FENCE_GATE_CLOSE", "")
                .equals("minecraft:block.fence_gate.close"), "gate sound");
        check(BedrockWorldEvents.openingSound("TRAPDOOR_OPEN", "wooden")
                .equals("minecraft:block.wooden_trapdoor.open"), "trapdoor sound");
    }

    static void cracksWeatherAndOwnActions() throws Exception {
        Java776ClientboundEncoder encoder = new Java776ClientboundEncoder(1 << 16);
        List<byte[]> frames = new ArrayList<>();
        AtomicLong now = new AtomicLong(1_000_000_000L);
        BedrockWorldEvents events = new BedrockWorldEvents(encoder, frames::add, id -> 1,
                () -> true, () -> true, id -> null, (key, detail) -> { }, now::get);

        events.onLevelEvent(levelEvent(LevelEvent.BLOCK_START_BREAK, 65535 / 20));
        check(frames.size() == 1 && frames.get(0)[0] == 0x05 && frames.get(0)[frames.get(0).length - 1] == 0,
                "first stage");
        now.addAndGet(500_000_000L);
        events.tick();
        check(frames.size() == 2 && frames.get(1)[frames.get(1).length - 1] == 4, "half way");
        events.tick();
        check(frames.size() == 2, "an unchanged stage is not resent");
        events.onLevelEvent(levelEvent(LevelEvent.BLOCK_STOP_BREAK, 0));
        check(frames.size() == 3 && frames.get(2)[frames.get(2).length - 1] == (byte) 255, "cleared");

        frames.clear();
        events.startBreaking(Vector3i.from(1, 2, 3));
        events.onLevelEvent(levelEvent(LevelEvent.BLOCK_START_BREAK, 100));
        events.onLevelEvent(levelEvent(LevelEvent.PARTICLE_DESTROY_BLOCK, 7));
        check(frames.isEmpty(), "the player's own breaking is not echoed");
        events.stopBreaking(Vector3i.from(1, 2, 3), true);
        now.addAndGet(5_000_000_000L);
        events.onLevelEvent(levelEvent(LevelEvent.PARTICLE_DESTROY_BLOCK, 7));
        check(frames.size() == 1 && frames.get(0)[0] == 0x2e, "another break is drawn");

        frames.clear();
        events.onLevelEvent(levelEvent(LevelEvent.START_RAINING, 65535));
        check(frames.size() == 3 && frames.get(0)[0] == 0x26 && frames.get(0)[1] == 1
                && frames.get(1)[1] == 7 && frames.get(2)[1] == 8, "rain starts");
        frames.clear();
        events.worldEntered();
        check(frames.size() == 3, "weather follows the player into a new world");
        frames.clear();
        events.onLevelEvent(levelEvent(LevelEvent.STOP_RAINING, 0));
        check(frames.get(0)[1] == 2, "rain stops");

        frames.clear();
        LevelSoundEventPacket place = new LevelSoundEventPacket();
        place.setSound(SoundEvent.PLACE);
        place.setPosition(Vector3f.from(1.5F, 2.5F, 3.5F));
        place.setExtraData(BedrockBlockHash.of("minecraft:stone", java.util.Map.of()));
        check(events.onSound(place) && frames.size() == 1, "another player's placement is heard");
        frames.clear();
        events.used(Vector3i.from(1, 1, 3), Vector3i.from(1, 2, 3));
        check(events.onSound(place) && frames.isEmpty(), "the player's own placement is not doubled");
    }

    private static LevelEventPacket levelEvent(LevelEvent type, int data) {
        LevelEventPacket packet = new LevelEventPacket();
        packet.setType(type);
        packet.setPosition(Vector3f.from(1F, 2F, 3F));
        packet.setData(data);
        return packet;
    }

    private static void check(boolean condition, String detail) {
        if (!condition) {
            throw new AssertionError(detail);
        }
    }
}
