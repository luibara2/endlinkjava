/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The noise a Java entity makes when it is hurt and when it dies.
 *
 * <p><strong>Why this has to exist at all.</strong> A Java client is told an entity was damaged by
 * {@code damage_event}, and told it died by {@code entity_event 3}, and both of its handlers do ask
 * the entity for its hurt or death sound and play it. But they play it through
 * {@code Entity.playSound}, which hands the sound to {@code ClientLevel.playSeededSound} with a null
 * player - and that method plays nothing at all unless the player it is given is the client's own.
 * So the events animate the mob and are silent, and every mob sound a Java player hears is one their
 * <em>server</em> sent them. {@code LocalPlayer} is the single exception: it overrides
 * {@code playSound} to play locally, which is why a Java player hears their own grunt from the
 * damage event and nothing else does.
 *
 * <p>Bedrock's side of it is the mirror image: its client makes a mob's sounds itself, from the
 * entity events its server sends, so there is no sound on that wire to translate. The sound belongs
 * to neither side and is made here, from the event, out of this table.
 *
 * <p><strong>The naming is a rule with four exceptions.</strong> Java calls a mob's cry
 * {@code entity.<name>.hurt} and {@code entity.<name>.death} for every mob that has one, so nothing
 * has to be written out per entity except the list of which mobs have a voice - a wrong name is not
 * a wrong sound but a missing file, which is silence and a warning in the client's own log. That
 * list is {@link #VOICED}, and it is every entity type of Java 26.2 for which
 * {@code entity.<name>.hurt} exists in the client's own {@code sounds.json}. The exceptions are the
 * four that inherit another mob's voice rather than having their own, and they are inheritance in
 * the client's code rather than a naming quirk: a cave spider is a {@code Spider}, a mooshroom is a
 * {@code Cow}, a trader llama is a {@code Llama}, and a pufferfish's sounds were registered under
 * {@code puffer_fish} while the entity is {@code pufferfish}.
 *
 * <p>{@link #HOSTILE} is which volume slider governs the sound rather than which sound it is: Java's
 * {@code Monster.getSoundSource} answers {@code HOSTILE} and everything else answers
 * {@code NEUTRAL}, so a player who has turned hostile mobs down hears the right thing turned down.
 * Getting one wrong is inaudible unless that slider has been moved.
 */
final class JavaEntitySounds {
    /** What one entity kind sounds like: its cry, its last cry, and which slider governs both. */
    record Voice(String hurt, String death, int source) {
    }

    private JavaEntitySounds() {
    }

    /**
     * The mobs that borrow another's voice, because in the client they <em>are</em> the other.
     *
     * <p>Each of these has no {@code getHurtSound} of its own: a cave spider, a mooshroom and a
     * trader llama inherit theirs from the class they extend. The pufferfish is the one that is
     * merely spelt differently - its sounds are registered under {@code puffer_fish}.
     */
    private static final Map<String, String> SPEAKS_AS = Map.of(
            "cave_spider", "spider",
            "mooshroom", "cow",
            "trader_llama", "llama",
            "pufferfish", "puffer_fish");

    /**
     * Every voice Java 26.2 has, which is every name for which {@code entity.<name>.hurt} is a real
     * sound event in the client's own {@code sounds.json}.
     *
     * <p>Anything not here is silent on purpose. Most of what is missing has no voice in Java either
     * - boats, arrows, item frames, displays and the rest - and the few that are alive and quiet,
     * the giant among them, are quiet in a vanilla game too.
     */
    private static final Set<String> VOICED = Set.of(
            "allay", "armadillo", "axolotl", "bat", "bee", "blaze", "bogged", "breeze", "camel",
            "camel_husk", "cat", "chicken", "cod", "copper_golem", "cow", "creeper", "dolphin",
            "donkey", "drowned", "elder_guardian", "ender_dragon", "enderman", "endermite", "evoker",
            "fox", "frog", "ghast", "glow_squid", "goat", "guardian", "happy_ghast", "hoglin",
            "horse", "husk", "illusioner", "iron_golem", "llama", "magma_cube", "mule", "nautilus",
            "ocelot", "panda", "parched", "parrot", "phantom", "pig", "piglin", "piglin_brute",
            "pillager", "player", "polar_bear", "puffer_fish", "rabbit", "ravager", "salmon",
            "sheep", "shulker", "shulker_bullet", "silverfish", "skeleton", "skeleton_horse",
            "slime", "sniffer", "snow_golem", "spider", "squid", "stray", "strider", "sulfur_cube",
            "tadpole", "tropical_fish", "turtle", "vex", "villager", "vindicator", "wandering_trader",
            "warden", "witch", "wither", "wither_skeleton", "wolf", "zoglin", "zombie",
            "zombie_horse", "zombie_nautilus", "zombie_villager", "zombified_piglin");

    /**
     * The one voice with no death of its own.
     *
     * <p>A shulker bullet is hit and destroyed rather than killed, so {@code entity.shulker_bullet.hurt}
     * exists and {@code entity.shulker_bullet.death} does not.
     */
    private static final Set<String> NO_DEATH = Set.of("shulker_bullet");

    /**
     * Everything Java plays through the hostile slider rather than the neutral one.
     *
     * <p>This is {@code Monster} and its subclasses, plus the six that are not monsters in the
     * client's class hierarchy and answer {@code HOSTILE} anyway. A rabbit is deliberately absent:
     * only the killer bunny answers hostile, and nothing on this wire says which rabbit it is.
     */
    private static final Set<String> HOSTILE = Set.of(
            "blaze", "bogged", "breeze", "cave_spider", "creeper", "drowned", "elder_guardian",
            "ender_dragon", "enderman", "endermite", "evoker", "ghast", "guardian", "hoglin", "husk",
            "illusioner", "magma_cube", "parched", "phantom", "piglin", "piglin_brute", "pillager",
            "ravager", "shulker", "shulker_bullet", "silverfish", "skeleton", "slime", "spider",
            "stray", "sulfur_cube", "vex", "vindicator", "warden", "witch", "wither",
            "wither_skeleton", "zoglin", "zombie", "zombie_villager", "zombified_piglin");

    /**
     * What an entity of this kind sounds like, or empty for one with no voice in Java.
     *
     * @param javaEntityId the Java entity identifier, namespaced or not
     */
    static Optional<Voice> of(String javaEntityId) {
        if (javaEntityId == null) {
            return Optional.empty();
        }
        int colon = javaEntityId.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : javaEntityId.substring(0, colon);
        if (!"minecraft".equals(namespace)) {
            // A voice can only be one the client already has a file for, and nothing outside the
            // vanilla namespace is.
            return Optional.empty();
        }
        String path = colon < 0 ? javaEntityId : javaEntityId.substring(colon + 1);
        String voice = SPEAKS_AS.getOrDefault(path, path);
        if (!VOICED.contains(voice)) {
            return Optional.empty();
        }
        int source = HOSTILE.contains(path)
                ? BedrockSounds.HOSTILE
                : "player".equals(path) ? BedrockSounds.PLAYERS : BedrockSounds.NEUTRAL;
        String death = NO_DEATH.contains(voice) ? null : "minecraft:entity." + voice + ".death";
        return Optional.of(new Voice("minecraft:entity." + voice + ".hurt", death, source));
    }
}
