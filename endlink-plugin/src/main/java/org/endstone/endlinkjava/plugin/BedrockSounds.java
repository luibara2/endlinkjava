/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.Map;
import java.util.Optional;

/**
 * What a Bedrock sound is called on the other edition.
 *
 * <p>The two editions name their sounds completely differently. Bedrock sends most of them as a
 * number out of an enum of six hundred - {@code BOW}, {@code POP}, {@code LEVELUP} - and a few as a
 * string a resource pack defines. Java names every one of them with a registry identifier that reads
 * like a sentence: {@code minecraft:entity.arrow.shoot}.
 *
 * <p>There is no rule between the two and no table anywhere that states it, so this is written by
 * hand and deliberately short. It covers what a player actually hears in a lobby and in ordinary
 * play - a bow, a footstep, a door, a chest, an experience orb, a click - and nothing else. Anything
 * missing is silent and named once in the log, which is the list of what would be worth adding next.
 *
 * <p>Silence is the right failure. Guessing at a name gives a Java client a sound it has no file for,
 * which is silence with a warning in the client's log, or worse, the wrong sound entirely.
 *
 * <p>A sound with no Java counterpart at all - a resource pack's own, which a hub is full of - can
 * never be translated, because the pack that defines it is a Bedrock pack. Those are the strings.
 */
final class BedrockSounds {
    /** {@code SoundSource} ordinals, which is how Java says which volume slider governs a sound. */
    static final int MASTER = 0;
    static final int RECORDS = 2;
    static final int WEATHER = 3;
    static final int BLOCKS = 4;
    static final int HOSTILE = 5;
    static final int NEUTRAL = 6;
    static final int PLAYERS = 7;
    static final int AMBIENT = 8;
    static final int UI = 10;

    /** One Java sound: what it is called and which slider governs it. */
    record Sound(String id, int source) {
    }

    private BedrockSounds() {
    }

    /**
     * By the name of Bedrock's own {@code SoundEvent} constant.
     *
     * <p>Keyed by name rather than by ordinal on purpose: the enum is a vendored upstream file whose
     * numbering moves when Mojang inserts a sound, and a table keyed by position would then be
     * silently wrong rather than merely incomplete.
     */
    private static final Map<String, Sound> BY_EVENT = Map.ofEntries(
            // Bows and arrows, which is what sent this looking.
            Map.entry("BOW", new Sound("minecraft:entity.arrow.shoot", PLAYERS)),
            Map.entry("SHOOT", new Sound("minecraft:entity.arrow.shoot", PLAYERS)),
            Map.entry("BOW_HIT", new Sound("minecraft:entity.arrow.hit", PLAYERS)),
            Map.entry("CROSSBOW_LOADING_START", new Sound("minecraft:item.crossbow.loading_start", PLAYERS)),
            Map.entry("CROSSBOW_SHOOT", new Sound("minecraft:item.crossbow.shoot", PLAYERS)),

            // Picking things up and putting them down.
            Map.entry("POP", new Sound("minecraft:entity.item.pickup", PLAYERS)),
            Map.entry("THROW", new Sound("minecraft:entity.egg.throw", PLAYERS)),
            Map.entry("ORB", new Sound("minecraft:entity.experience_orb.pickup", PLAYERS)),
            Map.entry("LEVELUP", new Sound("minecraft:entity.player.levelup", PLAYERS)),

            // Hitting, being hit, and dying.
            Map.entry("ATTACK", new Sound("minecraft:entity.player.attack.strong", PLAYERS)),
            Map.entry("ATTACK_STRONG", new Sound("minecraft:entity.player.attack.strong", PLAYERS)),
            Map.entry("ATTACK_NODAMAGE", new Sound("minecraft:entity.player.attack.nodamage", PLAYERS)),
            Map.entry("HURT", new Sound("minecraft:entity.player.hurt", PLAYERS)),
            Map.entry("DEATH", new Sound("minecraft:entity.player.death", PLAYERS)),
            Map.entry("FALL_BIG", new Sound("minecraft:entity.player.big_fall", PLAYERS)),
            Map.entry("FALL_SMALL", new Sound("minecraft:entity.player.small_fall", PLAYERS)),
            Map.entry("SPLASH", new Sound("minecraft:entity.generic.splash", PLAYERS)),
            Map.entry("BURP", new Sound("minecraft:entity.player.burp", PLAYERS)),
            Map.entry("EAT", new Sound("minecraft:entity.generic.eat", PLAYERS)),
            Map.entry("DRINK", new Sound("minecraft:entity.generic.drink", PLAYERS)),

            // The world doing things.
            Map.entry("EXPLODE", new Sound("minecraft:entity.generic.explode", BLOCKS)),
            Map.entry("IGNITE", new Sound("minecraft:item.flintandsteel.use", BLOCKS)),
            Map.entry("FIZZ", new Sound("minecraft:block.fire.extinguish", BLOCKS)),
            // Named by the hub on its first evening, which is what the log is for.
            Map.entry("CAMPFIRE_CRACKLE", new Sound("minecraft:block.campfire.crackle", BLOCKS)),
            Map.entry("THUNDER", new Sound("minecraft:entity.lightning_bolt.thunder", WEATHER)),
            Map.entry("TELEPORT", new Sound("minecraft:entity.enderman.teleport", PLAYERS)),

            // Containers and doors, which a lobby is made of.
            Map.entry("CHEST_OPEN", new Sound("minecraft:block.chest.open", BLOCKS)),
            Map.entry("CHEST_CLOSED", new Sound("minecraft:block.chest.close", BLOCKS)),
            Map.entry("DOOR_OPEN", new Sound("minecraft:block.wooden_door.open", BLOCKS)),
            Map.entry("DOOR_CLOSE", new Sound("minecraft:block.wooden_door.close", BLOCKS)),
            Map.entry("TRAPDOOR_OPEN", new Sound("minecraft:block.wooden_trapdoor.open", BLOCKS)),
            Map.entry("TRAPDOOR_CLOSE", new Sound("minecraft:block.wooden_trapdoor.close", BLOCKS)),
            Map.entry("FENCE_GATE_OPEN", new Sound("minecraft:block.fence_gate.open", BLOCKS)),
            Map.entry("FENCE_GATE_CLOSE", new Sound("minecraft:block.fence_gate.close", BLOCKS)),
            Map.entry("BUTTON_CLICK_ON", new Sound("minecraft:block.stone_button.click_on", BLOCKS)),
            Map.entry("BUTTON_CLICK_OFF", new Sound("minecraft:block.stone_button.click_off", BLOCKS)),

            // The interface.
            Map.entry("CLICK", new Sound("minecraft:ui.button.click", UI)),
            Map.entry("NOTE", new Sound("minecraft:block.note_block.harp", RECORDS))
    );

    /**
     * By the name a backend sends when it names a sound outright.
     *
     * <p>Bedrock's own are dotted names of its own scheme. A resource pack's are anything at all and
     * belong to a pack no Java client has, so they are never guessed at.
     */
    private static final Map<String, Sound> BY_NAME = Map.ofEntries(
            Map.entry("random.bow", new Sound("minecraft:entity.arrow.shoot", PLAYERS)),
            Map.entry("random.bowhit", new Sound("minecraft:entity.arrow.hit", PLAYERS)),
            Map.entry("random.pop", new Sound("minecraft:entity.item.pickup", PLAYERS)),
            Map.entry("random.orb", new Sound("minecraft:entity.experience_orb.pickup", PLAYERS)),
            Map.entry("random.levelup", new Sound("minecraft:entity.player.levelup", PLAYERS)),
            Map.entry("random.click", new Sound("minecraft:ui.button.click", UI)),
            Map.entry("random.explode", new Sound("minecraft:entity.generic.explode", BLOCKS)),
            Map.entry("random.anvil_land", new Sound("minecraft:block.anvil.land", BLOCKS)),
            Map.entry("random.break", new Sound("minecraft:entity.item.break", PLAYERS)),
            Map.entry("random.burp", new Sound("minecraft:entity.player.burp", PLAYERS)),
            Map.entry("random.fizz", new Sound("minecraft:block.fire.extinguish", BLOCKS)),
            Map.entry("random.glass", new Sound("minecraft:block.glass.break", BLOCKS)),
            Map.entry("random.hurt", new Sound("minecraft:entity.player.hurt", PLAYERS)),
            Map.entry("mob.enderdragon.growl", new Sound("minecraft:entity.ender_dragon.growl", HOSTILE)),
            Map.entry("mob.endermen.portal", new Sound("minecraft:entity.enderman.teleport", NEUTRAL)),
            Map.entry("note.harp", new Sound("minecraft:block.note_block.harp", RECORDS)),
            Map.entry("ambient.weather.thunder",
                    new Sound("minecraft:entity.lightning_bolt.thunder", WEATHER)),
            Map.entry("firework.blast", new Sound("minecraft:entity.firework_rocket.blast", AMBIENT)),
            Map.entry("firework.launch", new Sound("minecraft:entity.firework_rocket.launch", AMBIENT)),
            Map.entry("firework.twinkle", new Sound("minecraft:entity.firework_rocket.twinkle", AMBIENT))
    );

    /** The Java sound one of Bedrock's own events is, or empty for one with no counterpart here. */
    static Optional<Sound> forEvent(String eventName) {
        return eventName == null ? Optional.empty() : Optional.ofNullable(BY_EVENT.get(eventName));
    }

    /** The Java sound a named Bedrock sound is, or empty - which every resource pack's own is. */
    static Optional<Sound> forName(String name) {
        return name == null ? Optional.empty() : Optional.ofNullable(BY_NAME.get(name));
    }
}
