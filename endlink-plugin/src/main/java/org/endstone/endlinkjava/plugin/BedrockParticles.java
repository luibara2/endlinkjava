/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.Particle;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

final class BedrockParticles {
    enum Uses {
        NOTHING, DIRECTION, NOTE
    }

    record Burst(Particle particle, float spreadX, float spreadY, float spreadZ, float up, float speed, int count,
            Uses uses) {
        Burst(Particle particle, float spread, float speed, int count) {
            this(particle, spread, spread, spread, 0F, speed, count, Uses.NOTHING);
        }
    }

    private static final int RED = 0xFF0000;
    private static final int MOST_AT_ONCE = 256;
    private static final int MOST_VARIABLES = 4_096;
    private static final Set<String> COLOURED = Set.of("dust", "entity_effect", "instant_effect", "effect",
            "tinted_leaves");

    private static final String TABLE = """
            arrow_spell_emitter entity_effect 1 0.1 0 rgb=ffffff
            balloon_gas_particle end_rod 1 0 0
            basic_bubble_particle bubble 1 0 0
            basic_bubble_particle_manual bubble 1 0 0
            basic_crit_particle crit 1 0 0.1 dir
            basic_flame_particle flame 1 0.02 0
            basic_portal_particle portal 1 0 0.5
            basic_smoke_particle smoke 1 0 0
            biome_tinted_leaves_particle tinted_leaves 1 0.3,0,0.3 0 rgb=48b518
            bleach angry_villager 1 0 0 up=-0.5
            breaking_item_icon poof 1 0.1 0.02
            breeze_wind_explosion_emitter gust_emitter_large 1 0 0
            bubble_column_bubble bubble_column_up 1 0 0
            bubble_column_down_particle current_down 1 0 0
            bubble_column_up_particle bubble_column_up 1 0.1 0
            camera_shoot_explosion explosion 1 0 0
            campfire_smoke_particle campfire_cosy_smoke 1 0 0.01
            campfire_tall_smoke_particle campfire_signal_smoke 1 0 0.01
            candle_flame_particle small_flame 1 0 0
            cauldron_bubble_particle bubble_pop 1 0 0
            cauldron_explosion_emitter poof 10 0.3,0,0.3 0.02
            cauldron_spell_emitter entity_effect 10 0.3,0,0.3 0 rgb=ffffff
            cauldron_splash_particle splash 1 0 0
            cherry_leaves_particle cherry_leaves 1 0.3,0,0.3 0
            colored_flame_particle flame 1 0 0
            conduit_absorb_particle nautilus 1 0 0.5
            conduit_attack_emitter nautilus 6 0 0.5
            conduit_particle nautilus 1 0 0.5
            creaking_crumble_body block_crumble 100 0.26,0.78,0.26 0.05 block=23
            creaking_crumble_head block_crumble 20 0.26,0.78,0.26 0.05 block=23
            creaking_heart_trail dust 1 0 0 rgb=fc7812
            critical_hit_emitter crit 78 0.2 0.5
            crop_growth_area_emitter happy_villager 35 1.4,0.3,1.4 0
            crop_growth_emitter happy_villager 15 0.23 0
            death_explosion_emitter poof 20 0.3,0.5,0.3 0.02
            dolphin_move_particle dolphin 2 0.1 0
            dragon_breath_fire dragon_breath 1 0 0.02
            dragon_breath_lingering dragon_breath 12 1.2,0,1.2 0
            dragon_breath_trail dragon_breath 1 0 0
            dragon_death_explosion_emitter explosion_emitter 1 0 0
            dragon_destroy_block explosion 1 0 0
            dragon_dying_explosion explosion 1 0 0
            dust_plume dust_plume 7 0 0.05
            egg_destroy_emitter poof 20 0 0.1
            electric_spark_particle electric_spark 1 0 0.3 dir
            elephant_tooth_paste_vapor_particle cloud 1 0 0.05
            enchanting_table_particle enchant 1 0 0.8
            end_chest portal 1 0.3 0.3
            endrod end_rod 1 0 0
            evocation_fang_particle crit 1 0 0.1
            evoker_spell entity_effect 12 0.2 0 rgb=b2b266
            explosion_manual poof 1 0.3,0,0.3 0.02
            explosion_particle poof 1 0 0.05
            eye_of_ender_bubble_particle bubble 1 0 0
            eyeblossom_close dust 1 0.1 0 rgb=5f5f5f size=0.5
            eyeblossom_open dust 1 0.1 0 rgb=fc7812 size=0.5
            eyeofender_death_explode_particle portal 1 0 0.5
            falling_border_dust_particle dust 1 0 0 rgb=ff0000
            falling_dust dust 1 0 0 rgb=c0c0c0
            falling_dust_concrete_powder_particle dust 1 0 0 rgb=c0c0c0
            falling_dust_dragon_egg_particle falling_dust 1 0 0 block=9478
            falling_dust_gravel_particle falling_dust 1 0 0 block=124
            falling_dust_red_sand_particle falling_dust 1 0 0 block=123
            falling_dust_sand_particle falling_dust 1 0 0 block=118
            falling_dust_scaffolding_particle falling_dust 1 0 0 block=20737
            falling_dust_top_snow_particle falling_dust 1 0 0 block=6928
            firefly_particle firefly 1 0 0
            fish_hook_particle fishing 1 0 0
            fish_pos_particle fishing 1 0 0
            freezing_ambient snowflake 2 0.15 0.005
            freezing_emitter snowflake 2 0.15 0.005
            geyser_base cloud 31 0.15 0.15
            geyser_plume cloud 30 0.2,1.5,0.2 0.1
            geyser_poof cloud 20 0.15 0.15
            glow_particle glow 1 0 0
            green_flame_particle copper_fire_flame 1 0.02 0
            guardian_attack_particle bubble 1 0 0
            guardian_water_move_particle bubble 1 0 0
            heart_particle heart 1 0.02 0
            honey_drip_particle dripping_honey 1 0.3,0,0.3 0
            huge_explosion_emitter explosion_emitter 1 0 0
            huge_explosion_lab_misc_emitter explosion_emitter 1 0 0
            ice_evaporation_emitter poof 5 0.3 0.03 up=0.5
            infested_ambient infested 1 0 0
            infested_emitter infested 1 0 0
            ink_emitter squid_ink 30 0.1 0.1
            knockback_roar_particle poof 40 0 0.4
            lab_table_heatblock_dust_particle mycelium 1 0 0
            lab_table_misc_mystical_particle enchant 1 0 0.8
            large_explosion explosion 1 0 0
            lava_drip_particle dripping_lava 1 0 0
            lava_particle lava 1 0 0
            llama_spit_smoke spit 1 0 0.03
            magic_critical_hit_emitter enchanted_hit 78 0.2 0.5
            magnesium_salts_emitter white_smoke 1 0.15,0,0.15 0
            misc_fire_vapor_particle poof 1 0 0.05
            mob_block_spawn_emitter poof 20 0.4 0.02
            mob_portal portal 1 0 0.5
            mobflame_emitter flame 20 0.3,0.5,0.3 0.01
            mobflame_single flame 1 0.3,0.5,0.3 0.01
            mobspell_ambient entity_effect 1 0 0 rgb=ffffff
            mobspell_emitter entity_effect 1 0 0 rgb=ffffff
            mobspell_lingering entity_effect 12 1.2,0,1.2 0 rgb=ffffff
            mycelium_dust_particle mycelium 1 0 0
            nautilus_bubbles_particle bubble 2 0.1 0
            nectar_drip_particle falling_nectar 2 0.17,0,0.17 0
            note_particle note 1 0 1 note
            noxious_gas_particle noxious_gas 1 0 0
            obsidian_glow_dust_particle dust 1 0 0 rgb=ff0000
            obsidian_tear_particle dripping_obsidian_tear 1 0 0
            ominous_spawning_particle ominous_spawning 10 0 1.2
            oozing_ambient item_slime 3 0 0.05
            oozing_emitter item_slime 3 0 0.05
            orange_poplar_leaves_particle tinted_leaves 1 0.3,0,0.3 0 rgb=e07a1f
            red_poplar_leaves_particle tinted_leaves 1 0.3,0,0.3 0 rgb=b8321f
            yellow_poplar_leaves_particle tinted_leaves 1 0.3,0,0.3 0 rgb=e8c431
            pale_oak_leaves_particle pale_oak_leaves 1 0.3,0,0.3 0
            pause_mob_growth pause_mob_growth 6 0.35,0.02,0.35 0 up=0.2
            reset_mob_growth reset_mob_growth 6 0.35,0.02,0.35 0
            phantom_trail_particle mycelium 2 0.1 0
            portal_directional portal 1 0 0.5 dir
            portal_east_west portal 16 1.2,0.3,0.1 0.5 up=1.25
            portal_north_south portal 16 0.1,0.3,1.2 0.5 up=1.25
            portal_reverse_particle reverse_portal 3 0.3,0,0.3 0
            raid_omen_ambient raid_omen 1 0 0
            raid_omen_emitter raid_omen 1 0 0
            rain_splash_particle rain 1 0 0
            redstone_ore_dust_particle dust 1 0 0 rgb=ff0000
            redstone_repeater_dust_particle dust 1 0 0 rgb=ff0000
            redstone_torch_dust_particle dust 1 0 0 rgb=ff0000
            redstone_wire_dust_particle dust 1 0 0 rgb=ff0000
            rising_border_dust_particle dust 1 0 0 rgb=ff0000
            sculk_charge_particle sculk_charge 1 0 0 size=0
            sculk_charge_pop_particle sculk_charge_pop 1 0 0.02 dir
            sculk_sensor_redstone_particle dust 1 0 0 rgb=39d6e0
            sculk_soul_particle sculk_soul 2 0 0.02
            shulker_bullet end_rod 1 0 0
            silverfish_grief_emitter poof 20 0.3 0.02
            small_flame_particle small_flame 1 0.06 0.02 dir
            small_soul_fire_flame soul_fire_flame 1 0.06 0.02 dir
            sneeze sneeze 1 0 0
            snowflake_particle snowflake 1 0.12,0,0.12 0.1 up=1.2
            sonic_explosion sonic_boom 1 0 0
            soul_particle soul 1 0 0.04 dir
            sparkler_emitter electric_spark 1 0 0.05
            splash_spell_emitter instant_effect 100 0.4,0.2,0.4 0.3 rgb=385dc6
            sponge_absorb_water_particle splash 1 0 0
            spore_blossom_ambient_particle spore_blossom_air 1 6,3,6 0 up=-5
            spore_blossom_shower_particle falling_spore_blossom 1 0.15,0,0.15 0
            squid_flee_particle bubble 1 0 0
            squid_ink_bubble squid_ink 1 0 0.1
            squid_move_particle bubble 1 0 0
            stalactite_lava_drip_particle dripping_dripstone_lava 1 0 0
            stalactite_water_drip_particle dripping_dripstone_water 1 0 0
            stunned_emitter entity_effect 4 0.5,0,0.5 0 rgb=7f8392
            sulfur_bubble_particle sulfur_bubbles 2 0 0
            sulfur_cube_goo sulfur_cube_goo 1 0.15 0.05
            totem_manual totem_of_undying 1 0 0.5
            totem_particle totem_of_undying 48 0 0.5
            trial_omen_ambient trial_omen 1 0 0
            trial_omen_emitter trial_omen 1 0 0
            trial_omen_single trial_omen 1 0 0
            trial_spawner_detection trial_spawner_detection 35 0.35,0.23,0.35 0
            trial_spawner_detection_ominous trial_spawner_detection_ominous 35 0.35,0.23,0.35 0
            underwater_torch_particle bubble 1 0 0
            vault_connection_particle vault_connection 1 0 0.5
            villager_angry angry_villager 1 0 0 up=-0.5
            villager_happy happy_villager 1 0 0
            warden_dig poof 40 0.4,0,0.4 0.05
            water_drip_particle dripping_water 1 0 0
            water_evaporation_actor_emitter poof 5 0.3,0.5,0.3 0.05
            water_evaporation_bucket_emitter large_smoke 8 0.29 0 up=0.5
            water_evaporation_manual poof 1 0 0.05
            water_splash_particle splash 1 0 0.1
            water_splash_particle_manual splash 1 0 0
            water_wake_particle fishing 1 0 0.1 dir
            wax_particle wax_on 1 0 0.1 dir
            weaving_ambient item_cobweb 3 0 0.05
            weaving_emitter item_cobweb 3 0 0.05
            white_smoke_particle white_smoke 1 0.05 0
            wind_charged_ambient small_gust 2 0 0
            wind_charged_emitter small_gust 2 0 0
            wind_explosion_emitter gust_emitter_small 1 0 0
            witchspell_emitter witch 27 0.07 0 up=0.5
            wither_boss_invulnerable entity_effect 1 0 0 rgb=000000
            blue_flame_particle soul_fire_flame 1 0.02 0
            """;

    private static final Map<String, Burst> BY_IDENTIFIER = table();

    private static Map<String, Burst> table() {
        Map<String, Burst> bursts = new HashMap<>();
        TABLE.lines().forEach(line -> {
            int space = line.indexOf(' ');
            bursts.put(line.substring(0, space), read(line.substring(space + 1)));
        });
        return Map.copyOf(bursts);
    }

    static Burst read(String line) {
        String[] parts = line.trim().split(" +");
        String[] spread = parts[2].split(",");
        float x = Float.parseFloat(spread[0]);
        float y = spread.length == 3 ? Float.parseFloat(spread[1]) : x;
        float z = spread.length == 3 ? Float.parseFloat(spread[2]) : x;
        int argument = 0;
        float size = 1F;
        float up = 0F;
        Uses uses = Uses.NOTHING;
        for (int part = 4; part < parts.length; part++) {
            String value = parts[part].substring(parts[part].indexOf('=') + 1);
            switch (parts[part].substring(0, parts[part].length() - value.length())) {
                case "rgb=" -> argument = 0xFF000000 | Integer.parseInt(value, 16);
                case "block=" -> argument = Integer.parseInt(value);
                case "size=" -> size = Float.parseFloat(value);
                case "up=" -> up = Float.parseFloat(value);
                default -> uses = value.equals("dir") ? Uses.DIRECTION : value.equals("note") ? Uses.NOTE : uses;
            }
        }
        int count = Math.max(1, Math.min(MOST_AT_ONCE, Integer.parseInt(parts[1])));
        return new Burst(new Particle(parts[0], argument, size), x, y, z, up, Float.parseFloat(parts[3]), count, uses);
    }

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
            type("WIND_EXPLOSION", "gust_emitter_small"), type("BREEZE_WIND_EXPLOSION", "gust_emitter_large"),
            type("VAULT_CONNECTION", "vault_connection"), type("GREEN_FLAME", "copper_fire_flame")
    );

    static Stream<Burst> all() {
        return Stream.concat(BY_IDENTIFIER.values().stream(), BY_TYPE.values().stream());
    }

    private BedrockParticles() {
    }

    static Optional<Burst> forIdentifier(String identifier) {
        if (identifier == null) {
            return Optional.empty();
        }
        if (!identifier.startsWith("minecraft:")) {
            String named = EndlinkJavaContent.active().particle(identifier);
            try {
                return named == null ? Optional.empty() : Optional.of(read(named));
            } catch (RuntimeException exception) {
                return Optional.empty();
            }
        }
        return Optional.ofNullable(BY_IDENTIFIER.get(identifier.substring("minecraft:".length())));
    }

    static Burst with(Burst burst, String variables) {
        if (variables == null || variables.isBlank() || variables.length() > MOST_VARIABLES) {
            return burst;
        }
        Object read;
        try {
            read = BedrockForms.parseJson(variables);
        } catch (RuntimeException exception) {
            return burst;
        }
        Particle particle = burst.particle();
        if (COLOURED.contains(particle.name())) {
            float[] colour = vector(read, "color", "r", "g", "b");
            return colour == null ? burst : new Burst(
                    new Particle(particle.name(), 0xFF000000 | rgb(colour), particle.amount()),
                    burst.spreadX(), burst.spreadY(), burst.spreadZ(), burst.up(), burst.speed(), burst.count(),
                    burst.uses());
        }
        if (burst.uses() == Uses.DIRECTION) {
            float[] way = vector(read, "direction", "x", "y", "z");
            return way == null ? burst
                    : new Burst(particle, way[0], way[1], way[2], burst.up(), burst.speed(), 0, burst.uses());
        }
        if (burst.uses() == Uses.NOTE) {
            float[] colour = vector(read, "note_color", "r", "g", "b");
            return colour == null ? burst
                    : new Burst(particle, note(colour) / 24F, 0F, 0F, burst.up(), 1F, 0, burst.uses());
        }
        return burst;
    }

    static int note(float[] colour) {
        int nearest = 0;
        double best = Double.MAX_VALUE;
        for (int note = 0; note <= 24; note++) {
            double apart = 0;
            for (int part = 0; part < 3; part++) {
                double shade = Math.max(0, Math.sin((note / 24.0 + part / 3.0) * Math.PI * 2) * 0.65 + 0.35);
                apart += (shade - colour[part]) * (shade - colour[part]);
            }
            if (apart < best) {
                best = apart;
                nearest = note;
            }
        }
        return nearest;
    }

    private static int rgb(float[] colour) {
        int packed = 0;
        for (float part : colour) {
            packed = packed << 8 | Math.round(Math.max(0F, Math.min(1F, part)) * 255F);
        }
        return packed;
    }

    private static float[] vector(Object variables, String name, String... members) {
        if (!(variables instanceof List<?> all)) {
            return null;
        }
        float[] found = new float[members.length];
        int seen = 0;
        for (Object one : all) {
            if (!(one instanceof Map<?, ?> variable) || !(variable.get("name") instanceof String called)
                    || !(variable.get("value") instanceof Map<?, ?> value)) {
                continue;
            }
            String local = called.substring(called.indexOf('.') + 1);
            if (local.equals(name) && value.get("value") instanceof List<?> parts) {
                for (Object part : parts) {
                    if (part instanceof Map<?, ?> member && member.get("name") instanceof String key
                            && member.get("value") instanceof Map<?, ?> inner) {
                        seen |= put(found, members, key.substring(key.lastIndexOf('.') + 1), inner.get("value"));
                    }
                }
            } else if (local.startsWith(name + ".")) {
                seen |= put(found, members, local.substring(name.length() + 1), value.get("value"));
            }
        }
        return seen == (1 << members.length) - 1 ? found : null;
    }

    private static int put(float[] found, String[] members, String key, Object value) {
        for (int index = 0; index < members.length; index++) {
            if (members[index].equals(key) && value instanceof Number number && Float.isFinite(number.floatValue())) {
                found[index] = Math.max(-64F, Math.min(64F, number.floatValue()));
                return 1 << index;
            }
        }
        return 0;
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

    private static Map.Entry<String, Burst> type(String type, String name) {
        return Map.entry(type, burst(name, 0F, 0F, 1));
    }
}
