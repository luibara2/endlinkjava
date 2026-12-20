package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.endstone.endlinkjava.protocol.latest.Java776Facts;

final class MenuTests {
    private MenuTests() {
    }

    static void cartography() throws Exception {
        Java776Facts facts = Java776Facts.load();
        BedrockContainerWindow table = BedrockContainerWindow.open(3, 3, ContainerType.CARTOGRAPHY, 3,
                BedrockContainerWindow.Chestlike.CHEST, facts, new BedrockInventory(facts)).orElseThrow();
        table.set(0, item("minecraft:filled_map", 1));
        table.set(1, item("minecraft:empty_map", 5));
        BedrockStationCraft.Plan copy = BedrockMenuCraft.cartography(table).orElseThrow();
        check(copy.result().getCount() == 2, "cloning makes two maps");
        check(copy.spends().equals(java.util.Map.of(0, 1, 1, 1)), "and spends one of each input");
        table.set(1, item("minecraft:paper", 1));
        check(BedrockMenuCraft.cartography(table).orElseThrow().result().getCount() == 1, "extending makes one");
        table.set(1, item("minecraft:stick", 1));
        check(BedrockMenuCraft.cartography(table).isEmpty(), "a stick does nothing to a map");
    }

    static ItemData item(String identifier, int count) {
        return ItemData.builder()
                .definition(new SimpleItemDefinition(identifier, 1, false))
                .count(count)
                .usingNetId(true)
                .netId(7)
                .build();
    }

    static void check(boolean condition, String detail) {
        if (!condition) {
            throw new AssertionError(detail);
        }
    }
}
