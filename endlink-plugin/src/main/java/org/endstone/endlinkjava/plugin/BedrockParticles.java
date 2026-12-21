/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.Particle;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

final class BedrockParticles {
    record Burst(Particle particle, float spread, float speed, int count) {
    }

    private static final int RED = 0xFF0000;

    private static final Map<String, Burst> BY_IDENTIFIER = Map.ofEntries(
            entry("arrow_spell_emitter", "witch", 0.3F, 0F, 8),
            entry("balloon_gas_particle", "poof", 0.2F, 0.02F, 3),
            entry("basic_bubble_particle", "bubble_pop", 0.1F, 0F, 1),
            entry("basic_crit_particle", "crit", 0.1F, 0.1F, 1),
            entry("basic_flame_particle", "flame", 0F, 0F, 1),
            entry("basic_portal_particle", "portal", 0.3F, 0.5F, 4),
            entry("basic_smoke_particle", "smoke", 0F, 0F, 1),
            entry("bleach_particle", "poof", 0.1F, 0F, 2),
            entry("blue_flame_particle", "soul_fire_flame", 0F, 0F, 1),
            entry("breaking_item_icon", "poof", 0.2F, 0.02F, 4),
            entry("breeze_wind_explosion_emitter", "gust_emitter_small", 0F, 0F, 1),
            entry("camera_shoot_explosion", "explosion", 0F, 0F, 1),
            entry("campfire_smoke_particle", "campfire_cosy_smoke", 0F, 0F, 1),
            entry("campfire_tall_smoke_particle", "campfire_signal_smoke", 0F, 0F, 1),
            entry("candle_flame_particle", "small_flame", 0F, 0F, 1),
            entry("cauldron_explosion_emitter", "explosion", 0F, 0F, 1),
            entry("cherry_leaves_particle", "cherry_leaves", 0F, 0F, 1),
            entry("colored_flame_particle", "flame", 0F, 0F, 1),
            entry("conduit_particle", "nautilus", 0.2F, 0.2F, 4),
            entry("critical_hit_emitter", "crit", 0.3F, 0.4F, 16),
            entry("crop_growth_area_emitter", "happy_villager", 0.5F, 0F, 12),
            entry("crop_growth_emitter", "happy_villager", 0.3F, 0F, 8),
            entry("dragon_death_explosion_emitter", "explosion_emitter", 0F, 0F, 1),
            entry("dragon_destroy_block", "explosion", 0.3F, 0F, 2),
            entry("egg_destroy_emitter", "egg_crack", 0.3F, 0F, 6),
            entry("electric_spark_particle", "electric_spark", 0.3F, 0.2F, 6),
            entry("elephant_tooth_paste_vapor_particle", "cloud", 0.2F, 0.02F, 4),
            entry("enchanting_table_particle", "enchant", 0.3F, 0.5F, 6),
            entry("end_chest", "portal", 0.4F, 0.3F, 6),
            entry("endrod", "end_rod", 0F, 0F, 1),
            entry("evaporation_elephant_toothpaste", "cloud", 0.3F, 0.02F, 6),
            entry("evocation_fang_particle", "crit", 0.3F, 0.1F, 6),
            entry("evoker_spell", "witch", 0.3F, 0F, 8),
            entry("explosion_particle", "poof", 0.3F, 0.05F, 6),
            entry("eyeblossom_open", "happy_villager", 0.2F, 0F, 3),
            entry("falling_border_dust_particle", "ash", 0.3F, 0F, 3),
            entry("falling_dust_concrete_powder_particle", "poof", 0.3F, 0F, 3),
            entry("falling_dust_dragon_egg_particle", "portal", 0.3F, 0F, 3),
            entry("falling_dust_gravel_particle", "poof", 0.3F, 0F, 3),
            entry("falling_dust_red_sand_particle", "poof", 0.3F, 0F, 3),
            entry("falling_dust_sand_particle", "poof", 0.3F, 0F, 3),
            entry("fish_hook_particle", "fishing", 0.1F, 0F, 3),
            entry("fish_pos_particle", "fishing", 0.1F, 0F, 3),
            entry("glow_particle", "glow", 0.3F, 0F, 4),
            entry("green_flame_particle", "copper_fire_flame", 0F, 0F, 1),
            entry("heart_particle", "heart", 0.3F, 0F, 1),
            entry("honey_drip_particle", "dripping_honey", 0F, 0F, 1),
            entry("huge_explosion_emitter", "explosion_emitter", 0F, 0F, 1),
            entry("huge_explosion_lab_misc_emitter", "explosion_emitter", 0F, 0F, 1),
            entry("ice_evaporation_emitter", "cloud", 0.3F, 0.02F, 6),
            entry("ink_emitter", "squid_ink", 0.2F, 0.05F, 10),
            entry("knockback_roar_particle", "poof", 1.5F, 0.2F, 30),
            entry("large_explosion", "explosion", 0F, 0F, 1),
            entry("lava_drip_particle", "dripping_lava", 0F, 0F, 1),
            entry("lava_particle", "lava", 0.2F, 0F, 1),
            entry("llama_spit_smoke", "spit", 0.1F, 0.05F, 4),
            entry("magic_critical_hit_emitter", "enchanted_hit", 0.3F, 0.4F, 16),
            entry("mob_block_spawn_emitter", "poof", 0.5F, 0.02F, 10),
            entry("mob_portal", "portal", 0.5F, 0.5F, 16),
            entry("mobflame_emitter", "flame", 0.4F, 0.01F, 6),
            entry("mobflame_single", "flame", 0F, 0F, 1),
            entry("mycelium_dust_particle", "mycelium", 0.3F, 0F, 3),
            entry("nectar_drip_particle", "falling_nectar", 0F, 0F, 1),
            entry("note_particle", "note", 0F, 1F, 1),
            entry("obsidian_glow_dust_particle", "dripping_obsidian_tear", 0F, 0F, 1),
            entry("obsidian_tear_particle", "dripping_obsidian_tear", 0F, 0F, 1),
            entry("portal_directional", "portal", 0.3F, 0.5F, 4),
            entry("portal_reverse_particle", "reverse_portal", 0.3F, 0.1F, 8),
            entry("rain_splash_particle", "rain", 0.2F, 0F, 3),
            entry("redstone_ore_dust_particle", "dust", RED, 0.3F, 0F, 4),
            entry("redstone_repeater_dust_particle", "dust", RED, 0.1F, 0F, 1),
            entry("redstone_torch_dust_particle", "dust", RED, 0.1F, 0F, 1),
            entry("redstone_wire_dust_particle", "dust", RED, 0.2F, 0F, 1),
            entry("rising_border_dust_particle", "ash", 0.3F, 0F, 3),
            entry("sculk_charge_pop_particle", "sculk_charge_pop", 0.3F, 0F, 3),
            entry("sculk_soul_particle", "sculk_soul", 0F, 0F, 1),
            entry("shulker_bullet", "end_rod", 0.1F, 0F, 1),
            entry("silverfish_grief_emitter", "poof", 0.4F, 0.02F, 8),
            entry("snowflake_particle", "snowflake", 0.2F, 0F, 3),
            entry("sonic_explosion", "sonic_boom", 0F, 0F, 1),
            entry("soul_particle", "soul", 0.2F, 0F, 2),
            entry("sparkler_emitter", "electric_spark", 0.1F, 0.1F, 3),
            entry("splash_spell_emitter", "witch", 0.6F, 0F, 30),
            entry("sponge_absorb_water_particle", "splash", 0.4F, 0F, 8),
            entry("spore_blossom_shower_particle", "falling_spore_blossom", 0.5F, 0F, 4),
            entry("stalactite_lava_drip_particle", "dripping_dripstone_lava", 0F, 0F, 1),
            entry("stalactite_water_drip_particle", "dripping_dripstone_water", 0F, 0F, 1),
            entry("stunned_emitter", "witch", 0.4F, 0F, 6),
            entry("totem_particle", "totem_of_undying", 0.4F, 0.4F, 30),
            entry("villager_angry", "angry_villager", 0.3F, 0F, 3),
            entry("villager_happy", "happy_villager", 0.3F, 0F, 6),
            entry("water_drip_particle", "dripping_water", 0F, 0F, 1),
            entry("water_evaporation_actor_emitter", "cloud", 0.3F, 0.02F, 8),
            entry("water_evaporation_bucket_emitter", "large_smoke", 0.3F, 0.01F, 8),
            entry("water_splash_particle", "splash", 0.3F, 0F, 6),
            entry("water_wake_particle", "fishing", 0.2F, 0F, 3),
            entry("wax_particle", "wax_on", 0.5F, 0.1F, 6),
            entry("white_smoke_particle", "white_smoke", 0F, 0F, 1),
            entry("wind_explosion_emitter", "gust_emitter_small", 0F, 0F, 1),
            entry("wither_boss_invulnerable", "witch", 0.6F, 0F, 6),
            entry("wolf_armor_break", "poof", 0.3F, 0.02F, 8),
            entry("mobspell_emitter", "entity_effect", 0xFFFF2020, 0.3F, 0F, 2),
            entry("totem_manual", "totem_of_undying", 0.4F, 0.2F, 4),
            entry("falling_dust_scaffolding_particle", "ash", 0.3F, 0F, 2),
            entry("falling_dust_anvil_particle", "ash", 0.3F, 0F, 2),
            entry("sneeze", "sneeze", 0F, 0F, 1),
            entry("dust_plume", "dust_plume", 0.2F, 0.02F, 5),
            entry("trial_spawner_detection", "trial_spawner_detection", 0.3F, 0F, 6),
            entry("trial_spawner_detection_ominous", "trial_spawner_detection_ominous", 0.3F, 0F, 6),
            entry("vault_connection_particle", "vault_connection", 0.3F, 0F, 2),
            entry("trail_omen_single", "trial_omen", 0.2F, 0F, 1),
            entry("raid_omen_emitter", "raid_omen", 0.4F, 0F, 6)
    );

    private static final Map<String, Burst> BY_TYPE = Map.ofEntries(
            type("BUBBLE", "bubble"), type("BUBBLE_MANUAL", "bubble"), type("CRIT", "crit"),
            type("SMOKE", "smoke"), type("EXPLODE", "poof"), type("EVAPORATION", "cloud"),
            type("FLAME", "flame"), type("LAVA", "lava"), type("LARGE_SMOKE", "large_smoke"),
            type("SNOWBALL_POOF", "item_snowball"), type("LARGE_EXPLODE", "explosion"),
            type("HUGE_EXPLOSION", "explosion_emitter"), type("MOB_FLAME", "flame"), type("HEART", "heart"),
            type("TOWN_AURA", "mycelium"), type("PORTAL", "portal"), type("MOB_PORTAL", "portal"),
            type("WATER_SPLASH", "splash"), type("WATER_SPLASH_MANUAL", "splash"), type("WATER_WAKE", "fishing"),
            type("DRIP_WATER", "dripping_water"), type("DRIP_LAVA", "dripping_lava"),
            type("DRIP_HONEY", "dripping_honey"), type("STALACTITE_DRIP_WATER", "dripping_dripstone_water"),
            type("STALACTITE_DRIP_LAVA", "dripping_dripstone_lava"), type("INK", "squid_ink"),
            type("SLIME", "item_slime"), type("RAIN_SPLASH", "rain"), type("VILLAGER_ANGRY", "angry_villager"),
            type("VILLAGER_HAPPY", "happy_villager"), type("ENCHANTING_TABLE", "enchant"), type("NOTE", "note"),
            type("WITCH_SPELL", "witch"), type("END_ROD", "end_rod"), type("SPIT", "spit"),
            type("TOTEM", "totem_of_undying"), type("FIREWORKS", "firework"), type("BALLOON_GAS", "poof"),
            type("COLORED_FLAME", "flame"), type("SPARKLER", "electric_spark"), type("CONDUIT", "nautilus"),
            type("BUBBLE_COLUMN_UP", "bubble_column_up"), type("BUBBLE_COLUMN_DOWN", "current_down"),
            type("SNEEZE", "sneeze"), type("BLEACH", "poof"), type("MYCELIUM_DUST", "mycelium"),
            type("CAMPFIRE_SMOKE", "campfire_cosy_smoke"), type("CAMPFIRE_SMOKE_TALL", "campfire_signal_smoke"),
            type("BLUE_FLAME", "soul_fire_flame"), type("SOUL", "soul"),
            type("OBSIDIAN_TEAR", "dripping_obsidian_tear"), type("PORTAL_REVERSE", "reverse_portal"),
            type("SNOWFLAKE", "snowflake"), type("WAX", "wax_on"), type("ELECTRIC_SPARK", "electric_spark"),
            type("CANDLE_FLAME", "small_flame"), type("SCULK_SOUL", "sculk_soul"),
            type("SONIC_EXPLOSION", "sonic_boom"), type("CHERRY_LEAVES", "cherry_leaves"),
            type("DUST_PLUME", "dust_plume"), type("WHITE_SMOKE", "white_smoke"),
            type("WIND_EXPLOSION", "gust_emitter_small"), type("BREEZE_WIND_EXPLOSION", "gust_emitter_small"),
            type("VAULT_CONNECTION", "vault_connection"), type("GREEN_FLAME", "copper_fire_flame")
    );

    static Stream<Burst> all() {
        return Stream.concat(BY_IDENTIFIER.values().stream(), BY_TYPE.values().stream());
    }

    private BedrockParticles() {
    }

    static Optional<Burst> forIdentifier(String identifier) {
        if (identifier == null || !identifier.startsWith("minecraft:")) {
            return Optional.empty();
        }
        return Optional.ofNullable(BY_IDENTIFIER.get(identifier.substring("minecraft:".length())));
    }

    static Optional<Burst> forType(String type, int data) {
        return switch (type) {
            case "RED_DUST", "FALLING_BORDER_DUST", "RISING_BORDER_DUST" ->
                    Optional.of(burst("dust", data == 0 ? RED : data & 0xFFFFFF, 0F, 0F, 1));
            case "MOB_SPELL", "MOB_SPELL_AMBIENT" ->
                    Optional.of(burst("entity_effect", 0xFF000000 | (data & 0xFFFFFF), 0F, 0F, 1));
            case "MOB_SPELL_INSTANTANEOUS" ->
                    Optional.of(burst("instant_effect", 0xFF000000 | (data & 0xFFFFFF), 0F, 0F, 1));
            case "DRAGON_BREATH", "DRAGON_BREATH_FIRE", "DRAGON_BREATH_TRAIL" ->
                    Optional.of(burst("dragon_breath", 0, 0F, 0F, 1));
            default -> Optional.ofNullable(BY_TYPE.get(type));
        };
    }

    static Burst burst(String name, int argument, float spread, float speed, int count) {
        return new Burst(new Particle(name, argument, 1F), spread, speed, count);
    }

    static Burst burst(String name, float spread, float speed, int count) {
        return burst(name, 0, spread, speed, count);
    }

    private static Map.Entry<String, Burst> entry(String identifier, String name,
            float spread, float speed, int count) {
        return Map.entry(identifier, burst(name, spread, speed, count));
    }

    private static Map.Entry<String, Burst> entry(String identifier, String name, int argument,
            float spread, float speed, int count) {
        return Map.entry(identifier, burst(name, argument, spread, speed, count));
    }

    private static Map.Entry<String, Burst> type(String type, String name) {
        return Map.entry(type, burst(name, 0F, 0F, 1));
    }
}
