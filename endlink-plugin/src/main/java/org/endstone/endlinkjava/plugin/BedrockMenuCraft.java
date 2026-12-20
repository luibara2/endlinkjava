/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

final class BedrockMenuCraft {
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

    static String[] filterStrings(BedrockContainerWindow.Craft craft) {
        return craft == BedrockContainerWindow.Craft.CARTOGRAPHY ? new String[] {""} : new String[0];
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
