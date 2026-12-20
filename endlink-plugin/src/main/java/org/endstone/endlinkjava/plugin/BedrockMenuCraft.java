/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.TextProcessingEventOrigin;
import java.util.UUID;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.CraftLoomAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ItemStackRequestAction;
import org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog;
import org.endstone.endlinkjava.protocol.latest.Java776Facts;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.Optional;

final class BedrockMenuCraft {
    private static final String PATTERNS = "minecraft:banner_pattern";
    private static final String PATTERN_ITEM = "_banner_pattern";
    private static final String DYE = "_dye";
    private static final UUID CARTOGRAPHY_EXTEND = UUID.fromString("8b36268c-1829-483c-a0f1-993b7156a8f2");
    private static final UUID CARTOGRAPHY_CLONE = UUID.fromString("442d85ed-8272-4543-a6f1-418f90ded05d");
    private static final UUID CARTOGRAPHY_LOCK = UUID.fromString("602234e4-cac1-4353-8bb7-b1ebff70024b");

    private BedrockMenuCraft() {
    }

    static Optional<BedrockStationCraft.Plan> cartography(BedrockContainerWindow window) {
        ItemData map = window.rawItem(0);
        String additional = identifier(window.rawItem(1));
        if (!"minecraft:filled_map".equals(identifier(map))) {
            return Optional.empty();
        }
        int copies = switch (additional) {
            case "minecraft:empty_map" -> 2;
            case "minecraft:paper", "minecraft:glass_pane" -> 1;
            default -> 0;
        };
        if (copies == 0) {
            return Optional.empty();
        }
        return Optional.of(new BedrockStationCraft.Plan(0, 1, bothInputs(),
                map.toBuilder().count(copies).usingNetId(false).netId(0).build()));
    }

    static List<String> freePatterns(Java776Facts facts) {
        List<Java776ConfigurationCatalog.RegistryEntryRef> entries = facts.catalog().registries().stream()
                .filter(registry -> PATTERNS.equals(registry.registryId()))
                .findFirst()
                .map(Java776ConfigurationCatalog.RegistryData::entries)
                .orElse(List.of());
        return facts.catalog().tags().stream()
                .filter(tags -> PATTERNS.equals(tags.registryId()))
                .flatMap(tags -> tags.tags().stream())
                .filter(tag -> "minecraft:no_item_required".equals(tag.tagId()))
                .flatMapToInt(tag -> Arrays.stream(tag.entries()))
                .mapToObj(index -> entries.get(index).entryId().substring("minecraft:".length()))
                .toList();
    }

    static Optional<BedrockStationCraft.Plan> loom(BedrockContainerWindow window) {
        ItemData banner = window.rawItem(0);
        int colour = dyeColour(identifier(window.rawItem(1)));
        boolean ready = "minecraft:banner".equals(identifier(banner)) && colour >= 0;
        window.noteInput(ready ? "loom " + identifier(window.rawItem(2)) : "");
        String code = ready ? loomPattern(window).orElse(null) : null;
        if (code == null) {
            return Optional.empty();
        }
        List<NbtMap> layers = new ArrayList<>();
        if (banner.getTag() != null) {
            layers.addAll(banner.getTag().getList("Patterns", NbtType.COMPOUND));
        }
        layers.add(NbtMap.builder().putString("Pattern", code).putInt("Color", colour).build());
        NbtMapBuilder tag = banner.getTag() == null ? NbtMap.builder() : banner.getTag().toBuilder();
        tag.putList("Patterns", NbtType.COMPOUND, layers);
        return Optional.of(new BedrockStationCraft.Plan(0, 1, bothInputs(),
                banner.toBuilder().tag(tag.build()).count(1).usingNetId(false).netId(0).build()));
    }

    static Optional<String> loomPattern(BedrockContainerWindow window) {
        int selected = window.selected();
        String item = identifier(window.rawItem(2));
        String pattern = null;
        if (item.isEmpty()) {
            List<String> free = window.loomPatterns();
            pattern = selected >= 0 && selected < free.size() ? free.get(selected) : null;
        } else if (item.endsWith(PATTERN_ITEM)) {
            String named = item.substring("minecraft:".length(), item.length() - PATTERN_ITEM.length());
            pattern = switch (named) {
                case "field_masoned" -> "bricks";
                case "bordure_indented" -> "curly_border";
                default -> named;
            };
        }
        String wanted = pattern;
        return BedrockBlockEntities.BANNER_PATTERNS.entrySet().stream()
                .filter(entry -> entry.getValue().equals(wanted))
                .map(Map.Entry::getKey)
                .findFirst();
    }

    private static int dyeColour(String identifier) {
        if (!identifier.endsWith(DYE)) {
            return -1;
        }
        int java = BedrockBlockEntities.DYES.indexOf(
                identifier.substring("minecraft:".length(), identifier.length() - DYE.length()));
        return java < 0 ? -1 : BedrockBlockEntities.DYES.size() - 1 - java;
    }

    static int bedrockEffect(int javaEffectId) {
        for (int bedrockId = 1; javaEffectId >= 0 && bedrockId < 64; bedrockId++) {
            if (BedrockMobEffects.javaId(bedrockId) == javaEffectId) {
                return bedrockId;
            }
        }
        return 0;
    }

    static int[] beaconData(int levels, NbtMap tag) {
        return new int[] {levels, menuEffect(tag, "primary"), menuEffect(tag, "secondary")};
    }

    private static int menuEffect(NbtMap tag, String key) {
        int javaId = tag == null ? -1 : BedrockMobEffects.javaId(tag.getInt(key, 0));
        return javaId + 1;
    }

    static int beaconLevels(BlockPredicate base, int x, int y, int z) {
        for (int level = 1; level <= 4; level++) {
            for (int dx = -level; dx <= level; dx++) {
                for (int dz = -level; dz <= level; dz++) {
                    if (!base.test(x + dx, y - level, z + dz)) {
                        return level - 1;
                    }
                }
            }
        }
        return 4;
    }

    interface BlockPredicate {
        boolean test(int x, int y, int z);
    }

    static Set<Integer> beaconBases(BedrockBlockMapping mapping) {
        return Stream.of("iron_block", "gold_block", "diamond_block", "emerald_block", "netherite_block")
                .map(name -> BedrockBlockHash.of("minecraft:" + name, Map.of()))
                .map(mapping::javaStateForNetworkId)
                .filter(state -> state != BedrockBlockMapping.UNMAPPED)
                .collect(Collectors.toSet());
    }

    static ItemStackRequestAction action(
            BedrockContainerWindow window, Map<UUID, Integer> multiRecipes) {
        if (window.combiner().craft() == BedrockContainerWindow.Craft.LOOM) {
            return new CraftLoomAction(loomPattern(window).orElseThrow(), 1);
        }
        UUID recipe = switch (identifier(window.rawItem(1))) {
            case "minecraft:empty_map" -> CARTOGRAPHY_CLONE;
            case "minecraft:glass_pane" -> CARTOGRAPHY_LOCK;
            default -> CARTOGRAPHY_EXTEND;
        };
        return BedrockItemActions.craftRecipeOptional(multiRecipes.getOrDefault(recipe, 0), 0);
    }

    static TextProcessingEventOrigin textOrigin(BedrockContainerWindow.Craft craft) {
        return craft == BedrockContainerWindow.Craft.CARTOGRAPHY
                ? TextProcessingEventOrigin.CARTOGRAPHY_TEXT : null;
    }

    private static Map<Integer, Integer> bothInputs() {
        Map<Integer, Integer> spends = new LinkedHashMap<>();
        spends.put(0, 1);
        spends.put(1, 1);
        return spends;
    }

    private static String identifier(ItemData item) {
        return BedrockTrading.empty(item) || item.getDefinition() == null
                ? ""
                : item.getDefinition().getIdentifier();
    }
}
