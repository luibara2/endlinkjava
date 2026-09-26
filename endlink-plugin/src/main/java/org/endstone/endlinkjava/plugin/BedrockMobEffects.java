/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.AttributeModifier;
import org.endstone.endlinkjava.protocol.latest.Java776Packets;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The player's own effects, as the Java client is to be told them.
 *
 * <p>They were dropped, so a Java player with speed walked at walking pace, jumped no higher with
 * jump boost, and stayed blind in the dark with night vision - while the backend, which applies them
 * all, disagreed with where they were. Most effects need nothing but naming: the Java client applies
 * them itself once it knows. Speed and slowness are the two it does not, which is what
 * {@link #movementModifiers} is for.
 *
 * <p>Held here rather than passed through because a Java client forgets every effect at a respawn -
 * which is how it changes world - and a Bedrock backend changing the player's dimension does not
 * send them again. So they are kept, with when they were given, and restated after each respawn with
 * what is left of them.
 *
 * <p>Not thread-safe; the session calls it under its own lock.
 */
final class BedrockMobEffects {
    /**
     * Bedrock's effects by their id, which is their position here: id 1 is speed.
     *
     * <p>The order is Endstone's {@code EffectType}, which mirrors the server's own registry, and
     * every id was checked against what BDS 1.26.51 sends for {@code /effect}. Bedrock has no
     * glowing, luck, bad luck or dolphin's grace, and one Java has no name for - fatal poison, the
     * poison that can kill - which Java draws as poison, because that is how it looks and acts.
     */
    private static final String[] BEDROCK = {
            null,
            "speed", "slowness", "haste", "mining_fatigue", "strength", "instant_health",
            "instant_damage", "jump_boost", "nausea", "regeneration", "resistance",
            "fire_resistance", "water_breathing", "invisibility", "blindness", "night_vision",
            "hunger", "weakness", "poison", "wither", "health_boost", "absorption", "saturation",
            "levitation", "poison", "conduit_power", "slow_falling", "bad_omen",
            "hero_of_the_village", "darkness", "trial_omen", "wind_charged", "weaving", "oozing",
            "infested", "raid_omen", "breath_of_the_nautilus"
    };

    /**
     * Java's {@code minecraft:mob_effect} registry in id order, from the 26.2 and 26.3 server jars'
     * own {@code registries.json} report, which agree.
     */
    private static final List<String> JAVA = List.of(
            "speed", "slowness", "haste", "mining_fatigue", "strength", "instant_health",
            "instant_damage", "jump_boost", "nausea", "regeneration", "resistance",
            "fire_resistance", "water_breathing", "invisibility", "blindness", "night_vision",
            "hunger", "weakness", "poison", "wither", "health_boost", "absorption", "saturation",
            "glowing", "levitation", "luck", "unluck", "slow_falling", "conduit_power",
            "dolphins_grace", "bad_omen", "hero_of_the_village", "darkness", "trial_omen",
            "raid_omen", "wind_charged", "weaving", "oozing", "infested", "breath_of_the_nautilus");

    private static final int JAVA_SPEED = JAVA.indexOf("speed");
    private static final int JAVA_SLOWNESS = JAVA.indexOf("slowness");

    /**
     * What each changes a Java player's speed by for every level, from the server jar's
     * {@code MobEffects}: both are {@code ADD_MULTIPLIED_TOTAL}, times the amplifier plus one.
     */
    private static final double SPEED_PER_LEVEL = 0.2;
    private static final double SLOWNESS_PER_LEVEL = -0.15;
    /** Java's own sprint modifier, from {@code LivingEntity}; see {@link #movementModifiers}. */
    private static final double SPRINT = 0.3;

    /** How many effects are held, which is well past the registry. */
    private static final int MAX_ACTIVE = 64;

    private static final long NANOS_PER_TICK = 50_000_000L;

    /** One effect as last stated, and when, so what is left of it can be worked out later. */
    record Active(int javaId, int amplifier, int durationTicks, boolean ambient, boolean particles,
                  long givenAtNanos) {
        /** Ticks left at {@code nowNanos}, or -1 for an effect that does not run out. */
        int remainingTicks(long nowNanos) {
            if (durationTicks < 0) {
                return -1;
            }
            long elapsed = Math.max(0, (nowNanos - givenAtNanos) / NANOS_PER_TICK);
            return (int) Math.max(0, durationTicks - elapsed);
        }

        int flags(boolean blend) {
            int flags = Java776ClientboundEncoder.EFFECT_SHOW_ICON;
            if (ambient) {
                flags |= Java776ClientboundEncoder.EFFECT_AMBIENT;
            }
            if (particles) {
                flags |= Java776ClientboundEncoder.EFFECT_VISIBLE;
            }
            if (blend) {
                flags |= Java776ClientboundEncoder.EFFECT_BLEND;
            }
            return flags;
        }
    }

    /** Keyed by the Bedrock id, because two Bedrock effects can be one Java one. */
    private final Map<Integer, Active> active = new LinkedHashMap<>();

    /** Java's effect id for a Bedrock one, or -1 when Java has none. */
    static int javaId(int bedrockId) {
        if (bedrockId <= 0 || bedrockId >= BEDROCK.length) {
            return -1;
        }
        return JAVA.indexOf(BEDROCK[bedrockId]);
    }

    /** Bedrock's name for an id, for the log. */
    static String bedrockName(int bedrockId) {
        return bedrockId > 0 && bedrockId < BEDROCK.length ? BEDROCK[bedrockId] : "#" + bedrockId;
    }

    /**
     * Records an effect given or changed, and returns it, or null when Java has no such effect or
     * too many are held already.
     */
    Active give(int bedrockId, int amplifier, int durationTicks, boolean ambient, boolean particles,
                long nowNanos) {
        int javaId = javaId(bedrockId);
        if (javaId < 0 || (!active.containsKey(bedrockId) && active.size() >= MAX_ACTIVE)) {
            return null;
        }
        Active effect = new Active(javaId, amplifier, durationTicks, ambient, particles, nowNanos);
        active.put(bedrockId, effect);
        return effect;
    }

    /**
     * Records an effect taken away. Returns what the Java client should be told instead: the
     * remaining Bedrock effect that is the same Java one, or null when the Java effect goes too.
     */
    Active take(int bedrockId) {
        Active gone = active.remove(bedrockId);
        if (gone == null) {
            return null;
        }
        for (Active other : active.values()) {
            if (other.javaId() == gone.javaId()) {
                return other;
            }
        }
        return null;
    }

    /** Whether any effect held is this Bedrock one. */
    boolean has(int bedrockId) {
        return active.containsKey(bedrockId);
    }

    /** Every effect held, for restating after a respawn. */
    List<Active> all() {
        return List.copyOf(active.values());
    }

    boolean isEmpty() {
        return active.isEmpty();
    }

    /** Forgets them all: a death, or a backend that is not the one that gave them. */
    void clear() {
        active.clear();
    }

    /** Whether this Bedrock effect changes how fast a Java player moves. */
    static boolean changesSpeed(int bedrockId) {
        int javaId = javaId(bedrockId);
        return javaId == JAVA_SPEED || javaId == JAVA_SLOWNESS;
    }

    /** Whether any effect held changes how fast a Java player moves. */
    boolean changesSpeed() {
        for (Active effect : active.values()) {
            if (effect.javaId() == JAVA_SPEED || effect.javaId() == JAVA_SLOWNESS) {
                return true;
            }
        }
        return false;
    }

    /**
     * The modifiers a vanilla Java server would put on this player's {@code movement_speed}.
     *
     * <p>A Java client replaces every modifier on the attribute with the ones it is sent, and that
     * includes the sprint it put there itself - so a player sprinting when speed arrives would drop
     * to a walk until they sprinted again. The sprint is therefore stated along with the effects,
     * exactly as a Java server states it.
     */
    List<AttributeModifier> movementModifiers(boolean sprinting) {
        List<AttributeModifier> modifiers = new ArrayList<>(3);
        if (sprinting) {
            modifiers.add(new AttributeModifier("minecraft:sprinting", SPRINT,
                    Java776Packets.MODIFIER_ADD_MULTIPLIED_TOTAL));
        }
        int speed = strongest(JAVA_SPEED);
        if (speed >= 0) {
            modifiers.add(new AttributeModifier("minecraft:effect.speed",
                    SPEED_PER_LEVEL * (speed + 1), Java776Packets.MODIFIER_ADD_MULTIPLIED_TOTAL));
        }
        int slowness = strongest(JAVA_SLOWNESS);
        if (slowness >= 0) {
            modifiers.add(new AttributeModifier("minecraft:effect.slowness",
                    SLOWNESS_PER_LEVEL * (slowness + 1), Java776Packets.MODIFIER_ADD_MULTIPLIED_TOTAL));
        }
        return modifiers;
    }

    /** The highest amplifier held of one Java effect, or -1 when none is. */
    private int strongest(int javaId) {
        int strongest = -1;
        for (Active effect : active.values()) {
            if (effect.javaId() == javaId) {
                strongest = Math.max(strongest, effect.amplifier());
            }
        }
        return strongest;
    }
}
