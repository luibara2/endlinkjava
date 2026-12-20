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

    static void loom() throws Exception {
        Java776Facts facts = Java776Facts.load();
        BedrockContainerWindow loom = BedrockContainerWindow.open(3, 3, ContainerType.LOOM, 4,
                BedrockContainerWindow.Chestlike.CHEST, facts, new BedrockInventory(facts)).orElseThrow();
        check(loom.loomPatterns().size() == 32, "32 patterns need no item: " + loom.loomPatterns().size());
        loom.set(0, item("minecraft:banner", 2));
        loom.set(1, item("minecraft:red_dye", 2));
        check(BedrockMenuCraft.loom(loom).isEmpty(), "nothing before a pattern is chosen");
        loom.select(loom.loomPatterns().indexOf("stripe_bottom"));
        BedrockStationCraft.Plan striped = BedrockMenuCraft.loom(loom).orElseThrow();
        check(BedrockMenuCraft.loomPattern(loom).orElseThrow().equals("bs"), "bedrock names the stripe bs");
        check(striped.result().getTag().getList("Patterns", org.cloudburstmc.nbt.NbtType.COMPOUND)
                .get(0).getInt("Color") == 1, "red is bedrock colour 1");
        loom.set(2, item("minecraft:creeper_banner_pattern", 1));
        check(BedrockMenuCraft.loom(loom).isPresent(), "a client picks a pattern item's pattern unasked");
        check(BedrockMenuCraft.loomPattern(loom).orElseThrow().equals("cre"), "the item's own pattern");
    }

    static void beacon() throws Exception {
        check(BedrockMenuCraft.beaconLevels((x, y, z) -> y >= -2, 0, 0, 0) == 2, "two layers");
        check(BedrockMenuCraft.beaconLevels((x, y, z) -> false, 0, 0, 0) == 0, "no pyramid");
        check(BedrockMenuCraft.bedrockEffect(0) == 1, "speed is bedrock 1");
        check(BedrockMenuCraft.bedrockEffect(-1) == 0, "no effect is 0");
        int[] data = BedrockMenuCraft.beaconData(4, org.cloudburstmc.nbt.NbtMap.builder().putInt("primary", 1).build());
        check(data[0] == 4 && data[1] == 1 && data[2] == 0, "menu effects count from one");
        check(BedrockMenuCraft.beaconBases(BedrockBlockMapping.load()).size() == 5, "five base blocks");
    }

    static void horse() throws Exception {
        org.cloudburstmc.nbt.NbtMap saddle = org.cloudburstmc.nbt.NbtMap.builder()
                .putInt("slotNumber", 0)
                .putList("acceptedItems", org.cloudburstmc.nbt.NbtType.COMPOUND,
                        org.cloudburstmc.nbt.NbtMap.builder().putCompound("slotItem",
                                org.cloudburstmc.nbt.NbtMap.builder().putString("Name", "minecraft:saddle").build())
                                .build())
                .build();
        BedrockHorseScreen.Layout donkey = BedrockHorseScreen.layout(org.cloudburstmc.nbt.NbtMap.builder()
                .putList("slots", org.cloudburstmc.nbt.NbtType.COMPOUND, saddle).build(), 16).orElseThrow();
        check(donkey.columns() == 5 && donkey.slots().length == 17, "a donkey has a saddle and fifteen slots");
        check(!donkey.slots()[1].addressable(), "and no armour");
        check(donkey.slots()[2].requestIndex() == 1, "its chest follows the saddle");
        BedrockHorseScreen.Layout chested = BedrockHorseScreen.layout(org.cloudburstmc.nbt.NbtMap.builder()
                .putList("slots", org.cloudburstmc.nbt.NbtType.COMPOUND,
                        org.cloudburstmc.nbt.NbtMap.builder().putInt("slotNumber", 1).build()).build(), 16)
                .orElseThrow();
        check(chested.columns() == 5 && chested.slots()[1].requestIndex() == 0
                && chested.slots()[2].requestIndex() == 1, "a chested llama's carpet comes before its chest");
        BedrockHorseScreen.Layout horse = BedrockHorseScreen.layout(null, 2).orElseThrow();
        check(horse.columns() == 0 && horse.slots()[1].addressable(), "a horse has two slots");
        BedrockHorseScreen.Layout llama = BedrockHorseScreen.layout(org.cloudburstmc.nbt.NbtMap.builder()
                .putList("slots", org.cloudburstmc.nbt.NbtType.COMPOUND,
                        org.cloudburstmc.nbt.NbtMap.builder().putInt("slotNumber", 1).build()).build(), 1)
                .orElseThrow();
        check(!llama.slots()[0].addressable() && llama.slots()[1].requestIndex() == 0
                && llama.slots()[1].contentIndex() == 0, "a llama's only slot is the one its contents list first");
        Java776Facts facts = Java776Facts.load();
        BedrockContainerWindow window = BedrockContainerWindow.openHorse(4, 4, donkey, 9, new BedrockInventory(facts));
        check(window.slotCount() == 17 + 36 && window.mount().entityId() == 9, "with the player's slots under it");
        byte[] packet = new org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder(1 << 16)
                .mountScreenOpen(4, 5, 9);
        check(java.util.Arrays.equals(packet, new byte[] {0x29, 4, 5, 0, 0, 0, 9}), "mount screen layout");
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
