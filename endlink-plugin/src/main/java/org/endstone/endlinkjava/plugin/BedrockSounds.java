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
 * hand. It covers what a player hears in ordinary play - bows, doors, chests, containers, armour,
 * buckets, potions, portals, experience, damage and the interface - and it will never be complete.
 * Anything missing is silent and named once in the log, which is the list of what to add next.
 *
 * <p>Silence is the right failure. Guessing at a name gives a Java client a sound it has no file for,
 * which is silence with a warning in the client's log, or worse, the wrong sound entirely.
 *
 * <p><strong>Some Bedrock sounds cannot be translated by name at all</strong>, and are left out on
 * purpose rather than by omission. {@code STEP}, {@code BREAK}, {@code PLACE} and {@code HIT} name
 * the <em>action</em> and leave the material to the block, which Bedrock carries separately: mapping
 * them to one Java sound would make every surface in the world sound like stone. A Java client makes
 * those sounds for itself from the block it is standing on, so leaving them out costs nothing.
 *
 * <p><strong>{@code HURT} and {@code DEATH} are left out for the opposite reason</strong>: they are
 * a living thing's own voice, and Bedrock names the thing separately too - a pig and a pillager both
 * send {@code HURT}. They are made from the entity event instead, by {@link JavaEntitySounds}, which
 * knows which mob it is; taking them from here as well would be a player's grunt for every mob in
 * the world, and once the entity event makes the right one, twice over.
 *
 * <p>A resource pack's own sound can never cross either, whatever it is called: the pack that defines
 * it is a Bedrock pack and no Java client has it. Those arrive as strings.
 *
 * <p>The first table is keyed by the name of a Bedrock enum constant, so a key that names no constant
 * is not an error anywhere - it is simply an entry that never matches. Two of them were exactly that,
 * for the two sounds Bedrock has no event for at all and sends by name instead.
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

    /**
     * The sounds Bedrock sends as a <em>level event</em> rather than as a sound event.
     *
     * <p>A second table because Bedrock has two unrelated ways of asking for a noise, and only one
     * of them was read. {@code LevelEventPacket} carries a mixed enum of particles and sounds, and
     * the anvil is in it: taking a repair out of an anvil is {@code SOUND_ANVIL_USED} and nothing
     * else on the wire mentions it, which is why an anvil worked in silence.
     *
     * <p>Kept to the entries whose Java counterpart is one particular sound. The same rule as the
     * table above applies and rules several of them out: {@code SOUND_DOOR_OPEN} names the action
     * and leaves the material to the block, exactly as {@code STEP} and {@code PLACE} do, so one
     * Java name for it would make every door in the world sound like oak; {@code SOUND_CLICK} and
     * {@code SOUND_LAUNCH} are used for several unrelated things. Those are left out on purpose and
     * are named once each in the log, which is the list of what to look at next.
     */
    private static final Map<String, Sound> BY_LEVEL_EVENT = Map.ofEntries(
            Map.entry("SOUND_FUSE", new Sound("minecraft:entity.tnt.primed", BLOCKS)),
            Map.entry("SOUND_ZOMBIE_DOOR_BUMP", new Sound("minecraft:entity.zombie.attack_wooden_door", HOSTILE)),
            Map.entry("SOUND_ZOMBIE_DOOR_CRASH", new Sound("minecraft:entity.zombie.break_wooden_door", HOSTILE)),
            Map.entry("SOUND_ZOMBIE_INFECTED", new Sound("minecraft:entity.zombie.infect", HOSTILE)),
            Map.entry("SOUND_ZOMBIE_CONVERTED", new Sound("minecraft:entity.zombie_villager.converted", NEUTRAL)),
            Map.entry("SOUND_INFINITY_ARROW_PICKUP", new Sound("minecraft:entity.item.pickup", PLAYERS)),
            Map.entry("SOUND_TELEPORT_ENDERPEARL", new Sound("minecraft:entity.player.teleport", PLAYERS)),
            Map.entry("CAULDRON_EXPLODE", new Sound("minecraft:entity.generic.explode", BLOCKS)),
            Map.entry("CAULDRON_DYE_ARMOR", new Sound("minecraft:item.dye.use", BLOCKS)),
            Map.entry("CAULDRON_CLEAN_ARMOR", new Sound("minecraft:entity.generic.splash", BLOCKS)),
            Map.entry("CAULDRON_CLEAN_BANNER", new Sound("minecraft:entity.generic.splash", BLOCKS)),
            Map.entry("CAULDRON_ADD_DYE", new Sound("minecraft:item.dye.use", BLOCKS)),
            Map.entry("CAULDRON_FILL_WATER", new Sound("minecraft:item.bucket.empty", BLOCKS)),
            Map.entry("CAULDRON_TAKE_WATER", new Sound("minecraft:item.bucket.fill", BLOCKS)),
            Map.entry("CAULDRON_FILL_LAVA", new Sound("minecraft:item.bucket.empty_lava", BLOCKS)),
            Map.entry("CAULDRON_TAKE_LAVA", new Sound("minecraft:item.bucket.fill_lava", BLOCKS)),
            Map.entry("CAULDRON_FILL_POWDER_SNOW", new Sound("minecraft:item.bucket.empty_powder_snow", BLOCKS)),
            Map.entry("CAULDRON_TAKE_POWDER_SNOW", new Sound("minecraft:item.bucket.fill_powder_snow", BLOCKS)),
            Map.entry("CAULDRON_FILL_POTION", new Sound("minecraft:item.bottle.empty", BLOCKS)),
            Map.entry("CAULDRON_TAKE_POTION", new Sound("minecraft:item.bottle.fill", BLOCKS)),
            Map.entry("SOUND_ANVIL_USED", new Sound("minecraft:block.anvil.use", BLOCKS)),
            Map.entry("SOUND_ANVIL_BROKEN", new Sound("minecraft:block.anvil.destroy", BLOCKS)),
            Map.entry("SOUND_ANVIL_LAND", new Sound("minecraft:block.anvil.land", BLOCKS)),
            Map.entry("SOUND_FIZZ", new Sound("minecraft:block.fire.extinguish", BLOCKS)),
            Map.entry("SOUND_EXPERIENCE_ORB_PICKUP",
                    new Sound("minecraft:entity.experience_orb.pickup", PLAYERS)),
            Map.entry("SOUND_TOTEM_USED", new Sound("minecraft:item.totem.use", PLAYERS)),
            Map.entry("SOUND_ENDERMAN_TELEPORT",
                    new Sound("minecraft:entity.enderman.teleport", HOSTILE)),
            Map.entry("SOUND_GHAST_WARNING", new Sound("minecraft:entity.ghast.warn", HOSTILE)),
            Map.entry("SOUND_GHAST_FIREBALL", new Sound("minecraft:entity.ghast.shoot", HOSTILE)),
            Map.entry("SOUND_BLAZE_FIREBALL", new Sound("minecraft:entity.blaze.shoot", HOSTILE)),
            Map.entry("SOUND_ITEMFRAME_ITEM_ADD",
                    new Sound("minecraft:entity.item_frame.add_item", NEUTRAL)),
            Map.entry("SOUND_ITEMFRAME_ITEM_REMOVE",
                    new Sound("minecraft:entity.item_frame.remove_item", NEUTRAL)),
            Map.entry("SOUND_ITEMFRAME_ITEM_ROTATE",
                    new Sound("minecraft:entity.item_frame.rotate_item", NEUTRAL)),
            Map.entry("SOUND_ITEMFRAME_PLACE", new Sound("minecraft:entity.item_frame.place", NEUTRAL)),
            Map.entry("SOUND_ITEMFRAME_BREAK", new Sound("minecraft:entity.item_frame.break", NEUTRAL)),
            Map.entry("SOUND_ARMOR_STAND_PLACE",
                    new Sound("minecraft:entity.armor_stand.place", NEUTRAL)),
            Map.entry("SOUND_ARMOR_STAND_BREAK",
                    new Sound("minecraft:entity.armor_stand.break", NEUTRAL)),
            Map.entry("SOUND_ARMOR_STAND_HIT", new Sound("minecraft:entity.armor_stand.hit", NEUTRAL)),
            Map.entry("SOUND_ARMOR_STAND_LAND",
                    new Sound("minecraft:entity.armor_stand.fall", NEUTRAL)),
            Map.entry("SOUND_POINTED_DRIPSTONE_LAND",
                    new Sound("minecraft:block.pointed_dripstone.land", BLOCKS)),
            Map.entry("SOUND_DYE_USED", new Sound("minecraft:item.dye.use", BLOCKS)),
            Map.entry("SOUND_INK_SACE_USED", new Sound("minecraft:item.ink_sac.use", BLOCKS)),
            Map.entry("SOUND_AMETHYST_RESONATE",
                    new Sound("minecraft:block.amethyst_block.resonate", BLOCKS)));

    /**
     * The Java sound one Bedrock level event asks for, or empty for one that is not a sound at all
     * or is not named here.
     *
     * <p>Most of that enum is particles and world effects rather than noises, so an empty answer is
     * the ordinary case and not a gap.
     */
    static Optional<Sound> forLevelEvent(String event) {
        return event == null ? Optional.empty() : Optional.ofNullable(BY_LEVEL_EVENT.get(event));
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
            Map.entry("SHEAR", new Sound("minecraft:entity.sheep.shear", NEUTRAL)),
            Map.entry("MILK", new Sound("minecraft:entity.cow.milk", NEUTRAL)),
            Map.entry("SADDLE", new Sound("minecraft:entity.pig.saddle", NEUTRAL)),
            Map.entry("FIRE", new Sound("minecraft:block.fire.ambient", BLOCKS)),
            Map.entry("ADD_CHEST", new Sound("minecraft:entity.donkey.chest", NEUTRAL)),
            Map.entry("BARREL_OPEN", new Sound("minecraft:block.barrel.open", BLOCKS)),
            Map.entry("BARREL_CLOSE", new Sound("minecraft:block.barrel.close", BLOCKS)),
            Map.entry("SHULKER_OPEN", new Sound("minecraft:entity.shulker.open", HOSTILE)),
            Map.entry("SHULKER_CLOSE", new Sound("minecraft:entity.shulker.close", HOSTILE)),
            Map.entry("BELL", new Sound("minecraft:block.bell.use", BLOCKS)),
            Map.entry("COMPOSTER_EMPTY", new Sound("minecraft:block.composter.empty", BLOCKS)),
            Map.entry("COMPOSTER_FILL", new Sound("minecraft:block.composter.fill", BLOCKS)),
            Map.entry("COMPOSTER_FILL_LAYER", new Sound("minecraft:block.composter.fill_success", BLOCKS)),
            Map.entry("COMPOSTER_READY", new Sound("minecraft:block.composter.ready", BLOCKS)),
            Map.entry("UI_CARTOGRAPHY_TABLE_USE", new Sound("minecraft:ui.cartography_table.take_result", BLOCKS)),
            Map.entry("UI_STONECUTTER_USE", new Sound("minecraft:ui.stonecutter.take_result", BLOCKS)),
            Map.entry("UI_LOOM_USE", new Sound("minecraft:ui.loom.take_result", BLOCKS)),
            Map.entry("CARTOGRAPHY_TABLE_USE", new Sound("minecraft:ui.cartography_table.take_result", BLOCKS)),
            Map.entry("STONECUTTER_USE", new Sound("minecraft:ui.stonecutter.take_result", BLOCKS)),
            Map.entry("LOOM_USE", new Sound("minecraft:ui.loom.take_result", BLOCKS)),
            Map.entry("GRINDSTONE_USE", new Sound("minecraft:block.grindstone.use", BLOCKS)),
            Map.entry("SMITHING_TABLE_USE", new Sound("minecraft:block.smithing_table.use", BLOCKS)),
            Map.entry("USE_SMITHING_TABLE", new Sound("minecraft:block.smithing_table.use", BLOCKS)),
            Map.entry("ENCHANTING_TABLE_USE", new Sound("minecraft:block.enchantment_table.use", BLOCKS)),
            Map.entry("SMOKER_USE", new Sound("minecraft:block.smoker.smoke", BLOCKS)),
            Map.entry("BLAST_FURNACE_USE", new Sound("minecraft:block.blastfurnace.fire_crackle", BLOCKS)),
            Map.entry("FURNACE_USE", new Sound("minecraft:block.furnace.fire_crackle", BLOCKS)),
            Map.entry("SWEET_BERRY_BUSH_PICK", new Sound("minecraft:block.sweet_berry_bush.pick_berries", BLOCKS)),
            Map.entry("CAVE_VINES_PICK_BERRIES", new Sound("minecraft:block.cave_vines.pick_berries", BLOCKS)),
            Map.entry("BOTTLE_FILL", new Sound("minecraft:item.bottle.fill", PLAYERS)),
            Map.entry("BOTTLE_EMPTY", new Sound("minecraft:item.bottle.empty", PLAYERS)),
            Map.entry("BUCKET_FILL_POWDER_SNOW", new Sound("minecraft:item.bucket.fill_powder_snow", PLAYERS)),
            Map.entry("BUCKET_EMPTY_POWDER_SNOW", new Sound("minecraft:item.bucket.empty_powder_snow", PLAYERS)),
            Map.entry("RESPAWN_ANCHOR_CHARGE", new Sound("minecraft:block.respawn_anchor.charge", BLOCKS)),
            Map.entry("RESPAWN_ANCHOR_DEPLETE", new Sound("minecraft:block.respawn_anchor.deplete", BLOCKS)),
            Map.entry("RESPAWN_ANCHOR_SET_SPAWN", new Sound("minecraft:block.respawn_anchor.set_spawn", BLOCKS)),
            Map.entry("RESPAWN_ANCHOR_AMBIENT", new Sound("minecraft:block.respawn_anchor.ambient", BLOCKS)),
            Map.entry("AMETHYST_BLOCK_CHIME", new Sound("minecraft:block.amethyst_block.chime", BLOCKS)),
            Map.entry("CAKE_ADD_CANDLE", new Sound("minecraft:block.cake.add_candle", BLOCKS)),
            Map.entry("EXTINGUISH_CANDLE", new Sound("minecraft:block.candle.extinguish", BLOCKS)),
            Map.entry("AMBIENT_CANDLE", new Sound("minecraft:block.candle.ambient", BLOCKS)),
            Map.entry("COPPER_WAX_ON", new Sound("minecraft:item.honeycomb.wax_on", BLOCKS)),
            Map.entry("COPPER_WAX_OFF", new Sound("minecraft:item.axe.wax_off", BLOCKS)),
            Map.entry("SCRAPE", new Sound("minecraft:item.axe.scrape", BLOCKS)),
            Map.entry("SCULK_SENSOR_POWER_ON", new Sound("minecraft:block.sculk_sensor.clicking", BLOCKS)),
            Map.entry("SCULK_SENSOR_POWER_OFF", new Sound("minecraft:block.sculk_sensor.clicking_stop", BLOCKS)),
            Map.entry("SCULK_SHRIEKER_SHRIEK", new Sound("minecraft:block.sculk_shrieker.shriek", BLOCKS)),
            Map.entry("SCULK_CATALYST_BLOOM", new Sound("minecraft:block.sculk_catalyst.bloom", BLOCKS)),
            Map.entry("SHIELD_BLOCK", new Sound("minecraft:item.shield.block", PLAYERS)),
            Map.entry("LECTERN_BOOK_PLACE", new Sound("minecraft:item.book.put", BLOCKS)),
            Map.entry("BUNDLE_INSERT", new Sound("minecraft:item.bundle.insert", PLAYERS)),
            Map.entry("BUNDLE_REMOVE_ONE", new Sound("minecraft:item.bundle.remove_one", PLAYERS)),
            Map.entry("BUNDLE_DROP_CONTENTS", new Sound("minecraft:item.bundle.drop_contents", PLAYERS)),
            Map.entry("BRUSH_COMPLETED", new Sound("minecraft:item.brush.brushing.sand.complete", BLOCKS)),
            Map.entry("BRUSH", new Sound("minecraft:item.brush.brushing.generic", BLOCKS)),
            Map.entry("SHATTER_DECORATED_POT", new Sound("minecraft:block.decorated_pot.shatter", BLOCKS)),
            Map.entry("DECORATED_POT_INSERT", new Sound("minecraft:block.decorated_pot.insert", BLOCKS)),
            Map.entry("DECORATED_POT_INSERT_FAILED", new Sound("minecraft:block.decorated_pot.insert_fail", BLOCKS)),
            Map.entry("PUMPKIN_CARVE", new Sound("minecraft:block.pumpkin.carve", BLOCKS)),
            Map.entry("CRAFTER_CRAFT", new Sound("minecraft:block.crafter.craft", BLOCKS)),
            Map.entry("CRAFTER_FAILED", new Sound("minecraft:block.crafter.fail", BLOCKS)),
            Map.entry("COPPER_BULB_ON", new Sound("minecraft:block.copper_bulb.turn_on", BLOCKS)),
            Map.entry("COPPER_BULB_OFF", new Sound("minecraft:block.copper_bulb.turn_off", BLOCKS)),
            Map.entry("VAULT_OPEN_SHUTTER", new Sound("minecraft:block.vault.open_shutter", BLOCKS)),
            Map.entry("VAULT_CLOSE_SHUTTER", new Sound("minecraft:block.vault.close_shutter", BLOCKS)),
            Map.entry("VAULT_EJECT_ITEM", new Sound("minecraft:block.vault.eject_item", BLOCKS)),
            Map.entry("VAULT_INSERT_ITEM", new Sound("minecraft:block.vault.insert_item", BLOCKS)),
            Map.entry("VAULT_ACTIVATE", new Sound("minecraft:block.vault.activate", BLOCKS)),
            Map.entry("VAULT_DEACTIVATE", new Sound("minecraft:block.vault.deactivate", BLOCKS)),
            Map.entry("TRIAL_SPAWNER_OPEN_SHUTTER", new Sound("minecraft:block.trial_spawner.open_shutter", BLOCKS)),
            Map.entry("TRIAL_SPAWNER_CLOSE_SHUTTER", new Sound("minecraft:block.trial_spawner.close_shutter", BLOCKS)),
            Map.entry("TRIAL_SPAWNER_EJECT_ITEM", new Sound("minecraft:block.trial_spawner.eject_item", BLOCKS)),
            Map.entry("TRIAL_SPAWNER_DETECT_PLAYER", new Sound("minecraft:block.trial_spawner.detect_player", BLOCKS)),
            Map.entry("TRIAL_SPAWNER_SPAWN_MOB", new Sound("minecraft:block.trial_spawner.spawn_mob", BLOCKS)),
            Map.entry("CONDUIT_ACTIVATE", new Sound("minecraft:block.conduit.activate", BLOCKS)),
            Map.entry("CONDUIT_AMBIENT", new Sound("minecraft:block.conduit.ambient", BLOCKS)),
            Map.entry("CONDUIT_DEACTIVATE", new Sound("minecraft:block.conduit.deactivate", BLOCKS)),
            Map.entry("BLOCK_END_PORTAL_FRAME_FILL", new Sound("minecraft:block.end_portal_frame.fill", BLOCKS)),
            Map.entry("BLOCK_END_PORTAL_SPAWN", new Sound("minecraft:block.end_portal.spawn", BLOCKS)),
            Map.entry("CHORUS_GROW", new Sound("minecraft:block.chorus_flower.grow", BLOCKS)),
            Map.entry("CHORUS_DEATH", new Sound("minecraft:block.chorus_flower.death", BLOCKS)),
            Map.entry("RAID_HORN", new Sound("minecraft:event.raid.horn", NEUTRAL)),
            Map.entry("SONIC_BOOM", new Sound("minecraft:entity.warden.sonic_boom", HOSTILE)),
            Map.entry("WIND_CHARGE_BURST", new Sound("minecraft:entity.wind_charge.wind_burst", NEUTRAL)),
            Map.entry("MACE_SMASH_AIR", new Sound("minecraft:item.mace.smash_air", PLAYERS)),
            Map.entry("MACE_SMASH_GROUND", new Sound("minecraft:item.mace.smash_ground", PLAYERS)),
            Map.entry("MACE_SMASH_HEAVY_GROUND", new Sound("minecraft:item.mace.smash_ground_heavy", PLAYERS)),
            Map.entry("ELDERGUARDIAN_CURSE", new Sound("minecraft:entity.elder_guardian.curse", HOSTILE)),
            Map.entry("EQUIP_NETHERITE", new Sound("minecraft:item.armor.equip_netherite", PLAYERS)),
            Map.entry("EQUIP_COPPER", new Sound("minecraft:item.armor.equip_copper", PLAYERS)),
            Map.entry("EQUIP_WOLF", new Sound("minecraft:item.armor.equip_wolf", PLAYERS)),
            Map.entry("UNEQUIP_WOLF", new Sound("minecraft:item.armor.unequip_wolf", PLAYERS)),
            Map.entry("LEAD_LEASH", new Sound("minecraft:item.lead.tied", NEUTRAL)),
            Map.entry("LEAD_UNLEASH", new Sound("minecraft:item.lead.untied", NEUTRAL)),
            Map.entry("LEAD_BREAK", new Sound("minecraft:item.lead.break", NEUTRAL)),
            Map.entry("USE_SPYGLASS", new Sound("minecraft:item.spyglass.use", PLAYERS)),
            Map.entry("STOP_USING_SPYGLASS", new Sound("minecraft:item.spyglass.stop_using", PLAYERS)),
            Map.entry("POINTED_DRIPSTONE_DRIP_WATER", new Sound("minecraft:block.pointed_dripstone.drip_water", BLOCKS)),
            Map.entry("POINTED_DRIPSTONE_DRIP_LAVA", new Sound("minecraft:block.pointed_dripstone.drip_lava", BLOCKS)),
            Map.entry("BEEHIVE_ENTER", new Sound("minecraft:block.beehive.enter", BLOCKS)),
            Map.entry("BEEHIVE_EXIT", new Sound("minecraft:block.beehive.exit", BLOCKS)),
            Map.entry("BEEHIVE_DRIP", new Sound("minecraft:block.beehive.drip", BLOCKS)),
            Map.entry("BEEHIVE_SHEAR", new Sound("minecraft:block.beehive.shear", BLOCKS)),
            Map.entry("ITEM_TRIDENT_RIPTIDE_1", new Sound("minecraft:item.trident.riptide_1", PLAYERS)),
            Map.entry("ITEM_TRIDENT_RIPTIDE_2", new Sound("minecraft:item.trident.riptide_2", PLAYERS)),
            Map.entry("ITEM_TRIDENT_RIPTIDE_3", new Sound("minecraft:item.trident.riptide_3", PLAYERS)),
            Map.entry("RECORD_13", new Sound("minecraft:music_disc.13", RECORDS)),
            Map.entry("RECORD_CAT", new Sound("minecraft:music_disc.cat", RECORDS)),
            Map.entry("RECORD_BLOCKS", new Sound("minecraft:music_disc.blocks", RECORDS)),
            Map.entry("RECORD_CHIRP", new Sound("minecraft:music_disc.chirp", RECORDS)),
            Map.entry("RECORD_FAR", new Sound("minecraft:music_disc.far", RECORDS)),
            Map.entry("RECORD_MALL", new Sound("minecraft:music_disc.mall", RECORDS)),
            Map.entry("RECORD_MELLOHI", new Sound("minecraft:music_disc.mellohi", RECORDS)),
            Map.entry("RECORD_STAL", new Sound("minecraft:music_disc.stal", RECORDS)),
            Map.entry("RECORD_STRAD", new Sound("minecraft:music_disc.strad", RECORDS)),
            Map.entry("RECORD_WARD", new Sound("minecraft:music_disc.ward", RECORDS)),
            Map.entry("RECORD_11", new Sound("minecraft:music_disc.11", RECORDS)),
            Map.entry("RECORD_WAIT", new Sound("minecraft:music_disc.wait", RECORDS)),
            Map.entry("RECORD_PIGSTEP", new Sound("minecraft:music_disc.pigstep", RECORDS)),
            Map.entry("RECORD_OTHERSIDE", new Sound("minecraft:music_disc.otherside", RECORDS)),
            Map.entry("RECORD_5", new Sound("minecraft:music_disc.5", RECORDS)),
            Map.entry("RECORD_RELIC", new Sound("minecraft:music_disc.relic", RECORDS)),
            Map.entry("RECORD_CREATOR", new Sound("minecraft:music_disc.creator", RECORDS)),
            Map.entry("RECORD_CREATOR_MUSIC_BOX", new Sound("minecraft:music_disc.creator_music_box", RECORDS)),
            Map.entry("RECORD_PRECIPICE", new Sound("minecraft:music_disc.precipice", RECORDS)),
            Map.entry("RECORD_TEARS", new Sound("minecraft:music_disc.tears", RECORDS)),
            Map.entry("RECORD_LAVA_CHICKEN", new Sound("minecraft:music_disc.lava_chicken", RECORDS)),
            Map.entry("RECORD_BOUNCE", new Sound("minecraft:music_disc.bounce", RECORDS)),
            // Bows, arrows and thrown things.
            Map.entry("BOW", new Sound("minecraft:entity.arrow.shoot", PLAYERS)),
            Map.entry("SHOOT", new Sound("minecraft:entity.arrow.shoot", PLAYERS)),
            Map.entry("BOW_HIT", new Sound("minecraft:entity.arrow.hit", PLAYERS)),
            Map.entry("BULLET_HIT", new Sound("minecraft:entity.arrow.hit", PLAYERS)),
            Map.entry("CROSSBOW_LOADING_START", new Sound("minecraft:item.crossbow.loading_start", PLAYERS)),
            Map.entry("CROSSBOW_LOADING_MIDDLE", new Sound("minecraft:item.crossbow.loading_middle", PLAYERS)),
            Map.entry("CROSSBOW_LOADING_END", new Sound("minecraft:item.crossbow.loading_end", PLAYERS)),
            Map.entry("CROSSBOW_SHOOT", new Sound("minecraft:item.crossbow.shoot", PLAYERS)),
            Map.entry("CROSSBOW_QUICK_CHARGE_START", new Sound("minecraft:item.crossbow.quick_charge_1", PLAYERS)),
            Map.entry("THROW", new Sound("minecraft:entity.egg.throw", PLAYERS)),
            Map.entry("ITEM_TRIDENT_THROW", new Sound("minecraft:item.trident.throw", PLAYERS)),
            Map.entry("ITEM_TRIDENT_RETURN", new Sound("minecraft:item.trident.return", PLAYERS)),
            Map.entry("ITEM_TRIDENT_HIT", new Sound("minecraft:item.trident.hit", PLAYERS)),
            Map.entry("ITEM_TRIDENT_HIT_GROUND", new Sound("minecraft:item.trident.hit_ground", PLAYERS)),
            Map.entry("ITEM_TRIDENT_THUNDER", new Sound("minecraft:item.trident.thunder", PLAYERS)),

            // Picking things up, spending them, and being rewarded. The experience orb is not here:
            // Bedrock has no such event and sends it by name, as random.orb.
            Map.entry("POP", new Sound("minecraft:entity.item.pickup", PLAYERS)),
            Map.entry("DROP_SLOT", new Sound("minecraft:entity.item.pickup", PLAYERS)),
            Map.entry("LEVELUP", new Sound("minecraft:entity.player.levelup", PLAYERS)),
            Map.entry("EAT", new Sound("minecraft:entity.generic.eat", PLAYERS)),
            Map.entry("DRINK", new Sound("minecraft:entity.generic.drink", PLAYERS)),
            Map.entry("BURP", new Sound("minecraft:entity.player.burp", PLAYERS)),
            Map.entry("POTION_BREWED", new Sound("minecraft:block.brewing_stand.brew", BLOCKS)),
            Map.entry("BOTTLE_DRAGONBREATH", new Sound("minecraft:item.bottle.fill_dragonbreath", PLAYERS)),
            Map.entry("BUCKET_FILL_WATER", new Sound("minecraft:item.bucket.fill", PLAYERS)),
            Map.entry("BUCKET_FILL_LAVA", new Sound("minecraft:item.bucket.fill_lava", PLAYERS)),
            Map.entry("BUCKET_FILL_FISH", new Sound("minecraft:item.bucket.fill_fish", PLAYERS)),
            Map.entry("BUCKET_EMPTY_WATER", new Sound("minecraft:item.bucket.empty", PLAYERS)),
            Map.entry("BUCKET_EMPTY_LAVA", new Sound("minecraft:item.bucket.empty_lava", PLAYERS)),
            Map.entry("BUCKET_EMPTY_FISH", new Sound("minecraft:item.bucket.empty_fish", PLAYERS)),

            // Armour, which is one sound per material on both editions.
            Map.entry("ARMOR_EQUIP_GENERIC", new Sound("minecraft:item.armor.equip_generic", PLAYERS)),
            Map.entry("ARMOR_EQUIP_CHAIN", new Sound("minecraft:item.armor.equip_chain", PLAYERS)),
            Map.entry("ARMOR_EQUIP_DIAMOND", new Sound("minecraft:item.armor.equip_diamond", PLAYERS)),
            Map.entry("ARMOR_EQUIP_GOLD", new Sound("minecraft:item.armor.equip_gold", PLAYERS)),
            Map.entry("ARMOR_EQUIP_IRON", new Sound("minecraft:item.armor.equip_iron", PLAYERS)),
            Map.entry("ARMOR_EQUIP_LEATHER", new Sound("minecraft:item.armor.equip_leather", PLAYERS)),
            Map.entry("ARMOR_EQUIP_ELYTRA", new Sound("minecraft:item.armor.equip_elytra", PLAYERS)),

            // Hitting, being hit, and dying. HURT and DEATH are deliberately absent: see below.
            Map.entry("ATTACK", new Sound("minecraft:entity.player.attack.strong", PLAYERS)),
            Map.entry("ATTACK_STRONG", new Sound("minecraft:entity.player.attack.strong", PLAYERS)),
            Map.entry("ATTACK_NODAMAGE", new Sound("minecraft:entity.player.attack.nodamage", PLAYERS)),
            Map.entry("THORNS", new Sound("minecraft:enchant.thorns.hit", PLAYERS)),
            Map.entry("FALL_BIG", new Sound("minecraft:entity.player.big_fall", PLAYERS)),
            Map.entry("FALL_SMALL", new Sound("minecraft:entity.player.small_fall", PLAYERS)),
            Map.entry("SPLASH", new Sound("minecraft:entity.generic.splash", PLAYERS)),
            Map.entry("SWIM", new Sound("minecraft:entity.generic.swim", PLAYERS)),
            Map.entry("FLOP", new Sound("minecraft:entity.fish.flop", NEUTRAL)),

            // The world doing things.
            Map.entry("EXPLODE", new Sound("minecraft:entity.generic.explode", BLOCKS)),
            Map.entry("IGNITE", new Sound("minecraft:item.flintandsteel.use", BLOCKS)),
            Map.entry("FUSE", new Sound("minecraft:entity.tnt.primed", BLOCKS)),
            Map.entry("FIZZ", new Sound("minecraft:block.fire.extinguish", BLOCKS)),
            Map.entry("ITEM_FIZZ", new Sound("minecraft:block.fire.extinguish", BLOCKS)),
            Map.entry("EXTINGUISH_FIRE", new Sound("minecraft:block.fire.extinguish", BLOCKS)),
            Map.entry("CAMPFIRE_CRACKLE", new Sound("minecraft:block.campfire.crackle", BLOCKS)),
            Map.entry("THUNDER", new Sound("minecraft:entity.lightning_bolt.thunder", WEATHER)),
            Map.entry("LAVA_POP", new Sound("minecraft:block.lava.pop", BLOCKS)),
            Map.entry("LAVA", new Sound("minecraft:block.lava.ambient", BLOCKS)),
            Map.entry("GLASS", new Sound("minecraft:block.glass.break", BLOCKS)),
            Map.entry("PORTAL", new Sound("minecraft:block.portal.ambient", BLOCKS)),
            Map.entry("PORTAL_TRAVEL", new Sound("minecraft:block.portal.travel", PLAYERS)),
            Map.entry("TELEPORT", new Sound("minecraft:entity.enderman.teleport", PLAYERS)),
            Map.entry("PISTON_IN", new Sound("minecraft:block.piston.contract", BLOCKS)),
            Map.entry("PISTON_OUT", new Sound("minecraft:block.piston.extend", BLOCKS)),
            Map.entry("RANDOM_ANVIL_USE", new Sound("minecraft:block.anvil.use", BLOCKS)),
            Map.entry("BEACON_ACTIVATE", new Sound("minecraft:block.beacon.activate", BLOCKS)),
            Map.entry("BEACON_DEACTIVATE", new Sound("minecraft:block.beacon.deactivate", BLOCKS)),
            Map.entry("BEACON_POWER", new Sound("minecraft:block.beacon.power_select", BLOCKS)),
            Map.entry("BEACON_AMBIENT", new Sound("minecraft:block.beacon.ambient", BLOCKS)),

            // Containers, doors and everything a lobby is built out of.
            Map.entry("CHEST_OPEN", new Sound("minecraft:block.chest.open", BLOCKS)),
            Map.entry("CHEST_CLOSED", new Sound("minecraft:block.chest.close", BLOCKS)),
            Map.entry("ENDERCHEST_OPEN", new Sound("minecraft:block.ender_chest.open", BLOCKS)),
            Map.entry("ENDERCHEST_CLOSED", new Sound("minecraft:block.ender_chest.close", BLOCKS)),
            Map.entry("SHULKERBOX_OPEN", new Sound("minecraft:block.shulker_box.open", BLOCKS)),
            Map.entry("SHULKERBOX_CLOSED", new Sound("minecraft:block.shulker_box.close", BLOCKS)),
            Map.entry("DOOR_OPEN", new Sound("minecraft:block.wooden_door.open", BLOCKS)),
            Map.entry("DOOR_CLOSE", new Sound("minecraft:block.wooden_door.close", BLOCKS)),
            Map.entry("TRAPDOOR_OPEN", new Sound("minecraft:block.wooden_trapdoor.open", BLOCKS)),
            Map.entry("TRAPDOOR_CLOSE", new Sound("minecraft:block.wooden_trapdoor.close", BLOCKS)),
            Map.entry("FENCE_GATE_OPEN", new Sound("minecraft:block.fence_gate.open", BLOCKS)),
            Map.entry("FENCE_GATE_CLOSE", new Sound("minecraft:block.fence_gate.close", BLOCKS)),
            Map.entry("BUTTON_CLICK_ON", new Sound("minecraft:block.stone_button.click_on", BLOCKS)),
            Map.entry("BUTTON_CLICK_OFF", new Sound("minecraft:block.stone_button.click_off", BLOCKS)),
            Map.entry("PRESSURE_PLATE_CLICK_ON",
                    new Sound("minecraft:block.stone_pressure_plate.click_on", BLOCKS)),
            Map.entry("PRESSURE_PLATE_CLICK_OFF",
                    new Sound("minecraft:block.stone_pressure_plate.click_off", BLOCKS)),
            Map.entry("POWER_ON", new Sound("minecraft:block.lever.click", BLOCKS)),
            Map.entry("POWER_OFF", new Sound("minecraft:block.lever.click", BLOCKS)),

            // The interface, and the two a server uses to say yes and no. The click a menu makes is
            // not here either: Bedrock has no event for it and sends it by name, as random.click.
            Map.entry("DENY", new Sound("minecraft:block.note_block.bass", UI)),
            Map.entry("NOTE", new Sound("minecraft:block.note_block.harp", RECORDS)),

            // Fireworks, which every lobby has and no client generates for itself.
            Map.entry("LAUNCH", new Sound("minecraft:entity.firework_rocket.launch", AMBIENT)),
            Map.entry("BLAST", new Sound("minecraft:entity.firework_rocket.blast", AMBIENT)),
            Map.entry("LARGE_BLAST", new Sound("minecraft:entity.firework_rocket.large_blast", AMBIENT)),
            Map.entry("TWINKLE", new Sound("minecraft:entity.firework_rocket.twinkle", AMBIENT))
    );

    /**
     * By the name a backend sends when it names a sound outright.
     *
     * <p>Bedrock's own are dotted names of its own scheme. A resource pack's are anything at all and
     * belong to a pack no Java client has, so they are never guessed at.
     */
    private static final Map<String, Sound> BY_NAME = Map.ofEntries(
            Map.entry("random.bow", new Sound("minecraft:entity.arrow.shoot", PLAYERS)),
            Map.entry("random.levelup", new Sound("minecraft:entity.player.levelup", PLAYERS)),
            Map.entry("random.door_open", new Sound("minecraft:block.wooden_door.open", BLOCKS)),
            Map.entry("random.door_close", new Sound("minecraft:block.wooden_door.close", BLOCKS)),
            Map.entry("random.chestopen", new Sound("minecraft:block.chest.open", BLOCKS)),
            Map.entry("random.chestclosed", new Sound("minecraft:block.chest.close", BLOCKS)),
            Map.entry("random.eat", new Sound("minecraft:entity.generic.eat", PLAYERS)),
            Map.entry("random.drink", new Sound("minecraft:entity.generic.drink", PLAYERS)),
            Map.entry("random.splash", new Sound("minecraft:entity.generic.splash", PLAYERS)),
            Map.entry("random.toast", new Sound("minecraft:ui.toast.in", UI)),
            Map.entry("random.bowhit", new Sound("minecraft:entity.arrow.hit", PLAYERS)),
            Map.entry("random.pop", new Sound("minecraft:entity.item.pickup", PLAYERS)),
            Map.entry("random.orb", new Sound("minecraft:entity.experience_orb.pickup", PLAYERS)),
            Map.entry("random.click", new Sound("minecraft:ui.button.click", UI)),
            Map.entry("random.explode", new Sound("minecraft:entity.generic.explode", BLOCKS)),
            Map.entry("random.anvil_land", new Sound("minecraft:block.anvil.land", BLOCKS)),
            Map.entry("random.break", new Sound("minecraft:entity.item.break", PLAYERS)),
            Map.entry("random.burp", new Sound("minecraft:entity.player.burp", PLAYERS)),
            Map.entry("random.fizz", new Sound("minecraft:block.fire.extinguish", BLOCKS)),
            Map.entry("random.glass", new Sound("minecraft:block.glass.break", BLOCKS)),
            Map.entry("random.hurt", new Sound("minecraft:entity.player.hurt", PLAYERS)),
            Map.entry("random.enderchestopen", new Sound("minecraft:block.ender_chest.open", BLOCKS)),
            Map.entry("random.enderchestclosed", new Sound("minecraft:block.ender_chest.close", BLOCKS)),
            Map.entry("block.barrel.open", new Sound("minecraft:block.barrel.open", BLOCKS)),
            Map.entry("block.barrel.close", new Sound("minecraft:block.barrel.close", BLOCKS)),
            Map.entry("open.iron_door", new Sound("minecraft:block.iron_door.open", BLOCKS)),
            Map.entry("close.iron_door", new Sound("minecraft:block.iron_door.close", BLOCKS)),
            Map.entry("random.shulkerboxopen", new Sound("minecraft:block.shulker_box.open", BLOCKS)),
            Map.entry("random.shulkerboxclosed", new Sound("minecraft:block.shulker_box.close", BLOCKS)),
            Map.entry("armor.equip_generic", new Sound("minecraft:item.armor.equip_generic", PLAYERS)),
            Map.entry("armor.equip_leather", new Sound("minecraft:item.armor.equip_leather", PLAYERS)),
            Map.entry("armor.equip_chain", new Sound("minecraft:item.armor.equip_chain", PLAYERS)),
            Map.entry("armor.equip_iron", new Sound("minecraft:item.armor.equip_iron", PLAYERS)),
            Map.entry("armor.equip_gold", new Sound("minecraft:item.armor.equip_gold", PLAYERS)),
            Map.entry("armor.equip_diamond", new Sound("minecraft:item.armor.equip_diamond", PLAYERS)),
            Map.entry("armor.equip_netherite", new Sound("minecraft:item.armor.equip_netherite", PLAYERS)),
            Map.entry("beacon.ambient", new Sound("minecraft:block.beacon.ambient", BLOCKS)),
            Map.entry("beacon.activate", new Sound("minecraft:block.beacon.activate", BLOCKS)),
            Map.entry("beacon.deactivate", new Sound("minecraft:block.beacon.deactivate", BLOCKS)),
            Map.entry("beacon.power", new Sound("minecraft:block.beacon.power_select", BLOCKS)),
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
    static Sound note(String id) {
        return new Sound(id, RECORDS);
    }

    static Optional<Sound> forEvent(String eventName) {
        return eventName == null ? Optional.empty() : Optional.ofNullable(BY_EVENT.get(eventName));
    }

    /** The Java sound a named Bedrock sound is, or empty - which every resource pack's own is. */
    static Optional<Sound> forName(String name) {
        return name == null ? Optional.empty() : Optional.ofNullable(BY_NAME.get(name));
    }
}
