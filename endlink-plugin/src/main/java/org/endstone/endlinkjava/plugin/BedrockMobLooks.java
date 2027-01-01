/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.definitions.BlockDefinition;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataType;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.endstone.endlinkjava.protocol.latest.EntityField;
import org.endstone.endlinkjava.protocol.latest.EntityField.Kind;
import org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import java.util.function.LongToIntFunction;

final class BedrockMobLooks {
    private static final List<EntityDataType<? extends Number>> NUMBERS = List.of(
            EntityDataTypes.VARIANT, EntityDataTypes.MARK_VARIANT, EntityDataTypes.COLOR,
            EntityDataTypes.COLOR_2, EntityDataTypes.TRADE_TIER, EntityDataTypes.GOAT_HORN_COUNT,
            EntityDataTypes.SHULKER_ATTACH_FACE, EntityDataTypes.SHULKER_PEEK_AMOUNT,
            EntityDataTypes.WITHER_INVULNERABLE_TICKS, EntityDataTypes.AUX_VALUE_DATA,
            EntityDataTypes.CUSTOM_DISPLAY, EntityDataTypes.TARGET_EID,
            EntityDataTypes.EVOKER_SPELL_CASTING_COLOR);
    private static final List<EntityFlag> FLAGS = List.of(
            EntityFlag.SHEARED, EntityFlag.TAMED, EntityFlag.SITTING, EntityFlag.ANGRY,
            EntityFlag.POWERED, EntityFlag.IGNITED, EntityFlag.SHAKING, EntityFlag.CHESTED,
            EntityFlag.RESTING, EntityFlag.CHARGING, EntityFlag.CHARGED, EntityFlag.SLEEPING,
            EntityFlag.PLAYING_DEAD, EntityFlag.ON_FIRE, EntityFlag.DANCING, EntityFlag.CELEBRATING,
            EntityFlag.CELEBRATING_SPECIAL, EntityFlag.USING_ITEM, EntityFlag.STANDING,
            EntityFlag.MOVING, EntityFlag.CASTING);
    @SuppressWarnings("deprecation")
    private static final List<EntityFlag> SNIFFER_STATES = List.of(EntityFlag.FEELING_HAPPY,
            EntityFlag.SCENTING, EntityFlag.SNIFFING, EntityFlag.SEARCHING, EntityFlag.DIGGING,
            EntityFlag.RISING);
    private static final Set<String> ARMED = Set.of("minecraft:zombie", "minecraft:husk",
            "minecraft:drowned", "minecraft:zombie_villager", "minecraft:zombified_piglin",
            "minecraft:skeleton", "minecraft:stray", "minecraft:bogged", "minecraft:parched",
            "minecraft:wither_skeleton", "minecraft:vindicator", "minecraft:illusioner",
            "minecraft:piglin", "minecraft:piglin_brute");
    private static final int AGGRESSIVE = 0x04;
    private static final Map<Integer, Integer> SPELLS = Map.of(
            0xFFB3B3CC, 1, 0xFF664D59, 2, 0xFFB38033, 3);
    private static final int FANGS = 2;
    private static final String[] DYES = {"black", "red", "green", "brown", "blue", "purple", "cyan",
            "light_gray", "gray", "pink", "lime", "yellow", "light_blue", "magenta", "orange", "white"};

    @SuppressWarnings("deprecation")
    private static final EntityDataType<BlockDefinition> CARRIED = EntityDataTypes.CARRY_BLOCK_STATE;

    private Integer held;

    private static final int SHEARED = 0x10;
    private static final int PUMPKIN = 0x10;
    private static final int SITTING = 0x01;
    private static final int TAMED = 0x04;
    private static final int HORSE_TAMED = 0x02;
    private static final int BEE_STUNG = 0x04;
    private static final int BEE_NECTAR = 0x08;
    private static final int FOX_SITTING = 0x01;
    private static final int FOX_SLEEPING = 0x20;
    private static final int PANDA_SITTING = 0x08;
    private static final int UNDYED_SHULKER = 16;
    private static final int MAX_CUBE_SIZE = 127;
    private static final int MAX_VILLAGER_LEVEL = 5;

    private static final int[] AXOLOTLS = {0, 3, 2, 1, 4};
    private static final int[] ARMADILLO_STATES = {0, 2, 2, 2, 3};
    private static final int[] VILLAGER_TYPES = {2, 0, 1, 3, 4, 5, 6};
    private static final int[] PROFESSIONS = {0, 5, 6, 12, 7, 9, 3, 4, 1, 14, 13, 2, 8, 10, 11};
    private static final int[] OLD_PROFESSIONS = {5, 9, 4, 1, 2};
    private static final String[] CATS = {"white", "black", "red", "siamese", "british_shorthair",
            "calico", "persian", "ragdoll", "tabby", "all_black", "jellie"};
    private static final String[] WOLVES = {"pale", "ashen", "black", "chestnut", "rusty", "snowy",
            "spotted", "striped", "woods"};
    private static final String[] FROGS = {"temperate", "cold", "warm"};
    private static final String[] CLIMATES = {"temperate", "warm", "cold"};
    private static final String[] NAUTILUSES = {"temperate", "warm"};

    private final Map<EntityDataType<?>, Long> numbers = new HashMap<>();
    private final Map<EntityFlag, Boolean> flags = new EnumMap<>(EntityFlag.class);

    boolean absorb(EntityDataMap metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return false;
        }
        boolean changed = false;
        for (EntityDataType<? extends Number> type : NUMBERS) {
            Number value = metadata.get(type);
            if (value != null) {
                changed |= !Long.valueOf(value.longValue()).equals(numbers.put(type, value.longValue()));
            }
        }
        BlockDefinition carried = metadata.get(CARRIED);
        if (carried != null) {
            changed |= !Long.valueOf(carried.getRuntimeId()).equals(
                    numbers.put(CARRIED, (long) carried.getRuntimeId()));
        }
        changed |= absorb(FLAGS, metadata);
        return absorb(SNIFFER_STATES, metadata) || changed;
    }

    boolean hold(Integer block) {
        boolean changed = !java.util.Objects.equals(held, block);
        held = block;
        return changed;
    }

    private boolean absorb(List<EntityFlag> wanted, EntityDataMap metadata) {
        boolean changed = false;
        for (EntityFlag flag : wanted) {
            if (metadata.isFlagPresent(flag)) {
                Boolean value = metadata.getFlag(flag);
                changed |= !value.equals(flags.put(flag, value));
            }
        }
        return changed;
    }

    int number(EntityDataType<?> type, int otherwise) {
        return (int) target(type, otherwise);
    }

    private long target(EntityDataType<?> type, long otherwise) {
        return numbers.getOrDefault(type, otherwise);
    }

    static String cushionWool(EntityDataMap metadata) {
        Integer variant = metadata == null ? null : metadata.get(EntityDataTypes.VARIANT);
        return "minecraft:" + DYES[within(variant == null ? DYES.length - 1 : variant,
                DYES.length - 1)] + "_wool";
    }

    private int number(EntityDataType<?> type) {
        return number(type, 0);
    }

    private boolean flag(EntityFlag flag) {
        return flags.getOrDefault(flag, false);
    }

    List<EntityField> fields(String type, String bedrockType, Map<String, Number> properties,
            Java776ConfigurationCatalog catalog, boolean laterZombies, IntUnaryOperator javaBlock,
            LongToIntFunction javaEntity) {
        List<EntityField> fields = new ArrayList<>(5);
        long enemy = target(EntityDataTypes.TARGET_EID, 0);
        if (ARMED.contains(type)) {
            bits(fields, 15, enemy != 0 || flag(EntityFlag.ANGRY) ? AGGRESSIVE : 0);
        }
        int variant = number(EntityDataTypes.VARIANT);
        switch (type) {
            case "minecraft:sheep" -> bits(fields, 18, number(EntityDataTypes.COLOR) & 0x0f
                    | (flag(EntityFlag.SHEARED) ? SHEARED : 0));
            case "minecraft:wolf" -> {
                pet(fields);
                integer(fields, 21, number(EntityDataTypes.COLOR) & 0x0f);
                anger(fields, 22);
                named(fields, 23, Kind.WOLF_VARIANT, catalog, WOLVES, variant);
            }
            case "minecraft:cat" -> {
                pet(fields);
                named(fields, 20, Kind.CAT_VARIANT, catalog, CATS, variant);
                integer(fields, 23, number(EntityDataTypes.COLOR) & 0x0f);
            }
            case "minecraft:parrot" -> {
                pet(fields);
                integer(fields, 20, within(variant, 4));
            }
            case "minecraft:nautilus" -> pet(fields);
            case "minecraft:zombie_nautilus" -> {
                pet(fields);
                named(fields, 21, Kind.ZOMBIE_NAUTILUS_VARIANT, catalog, NAUTILUSES,
                        property(properties, "minecraft:variant"));
            }
            case "minecraft:horse" -> {
                mount(fields);
                integer(fields, 19, within(variant, 6)
                        | within(number(EntityDataTypes.MARK_VARIANT), 4) << 8);
            }
            case "minecraft:donkey", "minecraft:mule" -> {
                mount(fields);
                fields.add(EntityField.of(19, flag(EntityFlag.CHESTED)));
            }
            case "minecraft:llama", "minecraft:trader_llama" -> {
                mount(fields);
                fields.add(EntityField.of(19, flag(EntityFlag.CHESTED)));
                integer(fields, 21, within(variant, 3));
            }
            case "minecraft:axolotl" -> {
                integer(fields, 18, AXOLOTLS[within(variant, AXOLOTLS.length - 1)]);
                fields.add(EntityField.of(19, flag(EntityFlag.PLAYING_DEAD)));
            }
            case "minecraft:bee" -> {
                bits(fields, 18, (property(properties, "minecraft:has_nectar") != 0 ? BEE_NECTAR : 0)
                        | (number(EntityDataTypes.MARK_VARIANT) != 0 ? BEE_STUNG : 0));
                anger(fields, 19);
            }
            case "minecraft:cow" -> named(fields, 18, Kind.COW_VARIANT, catalog, CLIMATES,
                    property(properties, "minecraft:climate_variant"));
            case "minecraft:chicken" -> named(fields, 18, Kind.CHICKEN_VARIANT, catalog, CLIMATES,
                    property(properties, "minecraft:climate_variant"));
            case "minecraft:pig" -> named(fields, 19, Kind.PIG_VARIANT, catalog, CLIMATES,
                    property(properties, "minecraft:climate_variant"));
            case "minecraft:frog" -> named(fields, 18, Kind.FROG_VARIANT, catalog, FROGS, variant);
            case "minecraft:mooshroom" -> integer(fields, 18, within(variant, 1));
            case "minecraft:rabbit" -> integer(fields, 18, within(variant, 5));
            case "minecraft:fox" -> {
                integer(fields, 18, within(variant, 1));
                bits(fields, 19, (flag(EntityFlag.SITTING) ? FOX_SITTING : 0)
                        | (flag(EntityFlag.SLEEPING) ? FOX_SLEEPING : 0));
            }
            case "minecraft:goat" -> {
                int horns = number(EntityDataTypes.GOAT_HORN_COUNT, 2);
                fields.add(EntityField.of(19, horns > 0));
                fields.add(EntityField.of(20, horns > 1));
            }
            case "minecraft:panda" -> {
                bits(fields, 21, within(variant, 6));
                bits(fields, 22, within(variant, 6));
                bits(fields, 23, flag(EntityFlag.SITTING) ? PANDA_SITTING : 0);
            }
            case "minecraft:armadillo" -> fields.add(new EntityField(18, Kind.ARMADILLO_STATE,
                    ARMADILLO_STATES[within(property(properties, "minecraft:armadillo_state"),
                            ARMADILLO_STATES.length - 1)]));
            case "minecraft:strider" -> fields.add(EntityField.of(19, flag(EntityFlag.SHAKING)));
            case "minecraft:tropical_fish" -> integer(fields, 17, within(variant, 1)
                    | within(number(EntityDataTypes.MARK_VARIANT), 5) << 8
                    | (number(EntityDataTypes.COLOR) & 0x0f) << 16
                    | (number(EntityDataTypes.COLOR_2) & 0x0f) << 24);
            case "minecraft:pufferfish" -> integer(fields, 17, within(variant, 2));
            case "minecraft:slime", "minecraft:magma_cube", "minecraft:sulfur_cube" ->
                    integer(fields, 18, Math.max(1, within(variant, MAX_CUBE_SIZE)));
            case "minecraft:shulker" -> {
                fields.add(new EntityField(16, Kind.DIRECTION,
                        within(number(EntityDataTypes.SHULKER_ATTACH_FACE), 5)));
                bits(fields, 17, within(number(EntityDataTypes.SHULKER_PEEK_AMOUNT), 100));
                bits(fields, 18, variant >= 0 && variant < UNDYED_SHULKER
                        ? 15 - variant : UNDYED_SHULKER);
            }
            case "minecraft:creeper" -> {
                integer(fields, 16, flag(EntityFlag.IGNITED) ? 1 : -1);
                fields.add(EntityField.of(17, flag(EntityFlag.POWERED)));
            }
            case "minecraft:bogged" -> fields.add(EntityField.of(16, flag(EntityFlag.SHEARED)));
            case "minecraft:snow_golem" -> bits(fields, 16, flag(EntityFlag.SHEARED) ? 0 : PUMPKIN);
            case "minecraft:copper_golem" -> {
                fields.add(new EntityField(16, Kind.WEATHERING_COPPER_STATE,
                        within(property(properties, "minecraft:oxidation_level"), 3)));
                fields.add(new EntityField(17, Kind.COPPER_GOLEM_STATE,
                        within(property(properties, "minecraft:chest_interaction"), 4)));
            }
            case "minecraft:piglin" -> {
                fields.add(EntityField.of(18, flag(EntityFlag.USING_ITEM)));
                fields.add(EntityField.of(19, flag(EntityFlag.DANCING)
                        || flag(EntityFlag.CELEBRATING_SPECIAL)));
            }
            case "minecraft:pillager" -> {
                fields.add(EntityField.of(16, flag(EntityFlag.CELEBRATING)));
                fields.add(EntityField.of(17, flag(EntityFlag.USING_ITEM)));
            }
            case "minecraft:vindicator" -> fields.add(EntityField.of(16, flag(EntityFlag.CELEBRATING)));
            case "minecraft:evoker", "minecraft:illusioner" -> {
                fields.add(EntityField.of(16, flag(EntityFlag.CELEBRATING)));
                bits(fields, 17, flag(EntityFlag.CASTING) ? SPELLS.getOrDefault(
                        number(EntityDataTypes.EVOKER_SPELL_CASTING_COLOR), FANGS) : 0);
            }
            case "minecraft:witch" -> fields.add(EntityField.of(17, flag(EntityFlag.USING_ITEM)));
            case "minecraft:guardian", "minecraft:elder_guardian" -> {
                fields.add(EntityField.of(16, flag(EntityFlag.MOVING)));
                integer(fields, 17, enemy == 0 ? 0 : javaEntity.applyAsInt(enemy));
            }
            case "minecraft:polar_bear" -> fields.add(EntityField.of(18, flag(EntityFlag.STANDING)));
            case "minecraft:ghast" -> fields.add(EntityField.of(16, flag(EntityFlag.CHARGED)
                    || flag(EntityFlag.CHARGING)));
            case "minecraft:allay" -> fields.add(EntityField.of(16, flag(EntityFlag.DANCING)));
            case "minecraft:sniffer" -> {
                int state = 0;
                for (int index = 0; index < SNIFFER_STATES.size(); index++) {
                    if (flag(SNIFFER_STATES.get(index))) {
                        state = index + 1;
                    }
                }
                fields.add(new EntityField(18, Kind.SNIFFER_STATE, state));
            }
            case "minecraft:enderman" -> {
                int state = held != null ? javaBlock.applyAsInt(held)
                        : numbers.containsKey(CARRIED) ? javaBlock.applyAsInt(number(CARRIED)) : 0;
                fields.add(new EntityField(16, Kind.OPTIONAL_BLOCK_STATE, Math.max(0, state)));
                fields.add(EntityField.of(17, flag(EntityFlag.ANGRY)));
            }
            case "minecraft:wither" -> integer(fields, 19,
                    Math.max(0, number(EntityDataTypes.WITHER_INVULNERABLE_TICKS)));
            case "minecraft:vex" -> bits(fields, 16, flag(EntityFlag.CHARGING) ? 1 : 0);
            case "minecraft:bat" -> bits(fields, 16, flag(EntityFlag.RESTING) ? 1 : 0);
            case "minecraft:blaze" -> bits(fields, 16,
                    flag(EntityFlag.ON_FIRE) || flag(EntityFlag.CHARGED) ? 1 : 0);
            case "minecraft:zombie", "minecraft:husk" ->
                    fields.add(EntityField.of(18, flag(EntityFlag.SHAKING)));
            case "minecraft:skeleton" -> fields.add(EntityField.of(16, flag(EntityFlag.SHAKING)));
            case "minecraft:villager" -> fields.add(villager(19, bedrockType));
            case "minecraft:zombie_villager" -> {
                int first = laterZombies ? 20 : 19;
                fields.add(EntityField.of(first, flag(EntityFlag.SHAKING)));
                fields.add(villager(first + 1, bedrockType));
            }
            case "minecraft:arrow" -> integer(fields, 11,
                    BedrockPotions.arrowColour(number(EntityDataTypes.CUSTOM_DISPLAY) & 0xff));
            case "minecraft:cushion" -> fields.add(new EntityField(8, Kind.DYE_COLOR,
                    15 - within(variant, 15)));
            default -> {
            }
        }
        return fields;
    }

    private EntityField villager(int index, String bedrockType) {
        int variant = number(EntityDataTypes.VARIANT);
        int[] professions = bedrockType != null && bedrockType.endsWith("_v2")
                ? PROFESSIONS : OLD_PROFESSIONS;
        return new EntityField(index, Kind.VILLAGER_DATA,
                VILLAGER_TYPES[within(number(EntityDataTypes.MARK_VARIANT), VILLAGER_TYPES.length - 1)],
                professions[within(variant, professions.length - 1)],
                1 + within(number(EntityDataTypes.TRADE_TIER), MAX_VILLAGER_LEVEL - 1));
    }

    private void pet(List<EntityField> fields) {
        bits(fields, 18, (flag(EntityFlag.SITTING) ? SITTING : 0)
                | (flag(EntityFlag.TAMED) ? TAMED : 0));
    }

    private void mount(List<EntityField> fields) {
        bits(fields, 18, flag(EntityFlag.TAMED) ? HORSE_TAMED : 0);
    }

    private void anger(List<EntityField> fields, int index) {
        fields.add(new EntityField(index, Kind.LONG, flag(EntityFlag.ANGRY) ? Long.MAX_VALUE : 0));
    }

    private static void bits(List<EntityField> fields, int index, int value) {
        fields.add(new EntityField(index, Kind.BYTE, value));
    }

    private static void integer(List<EntityField> fields, int index, int value) {
        fields.add(new EntityField(index, Kind.INT, value));
    }

    private static void named(List<EntityField> fields, int index, Kind kind,
            Java776ConfigurationCatalog catalog, String[] names, int variant) {
        catalog.entryIndex(kind.registry(), "minecraft:" + names[within(variant, names.length - 1)])
                .ifPresent(id -> fields.add(new EntityField(index, kind, id)));
    }

    private static int property(Map<String, Number> properties, String name) {
        Number value = properties.get(name);
        return value == null ? 0 : value.intValue();
    }

    private static int within(int value, int highest) {
        return value < 0 || value > highest ? 0 : value;
    }
}
