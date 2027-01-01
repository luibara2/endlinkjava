package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.endstone.endlinkjava.protocol.latest.EntityField;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog;
import org.endstone.endlinkjava.protocol.latest.Java776Facts;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.stream.Collectors;

final class MobLooksTests {
    private static final String LAYOUTS = """
            776 sheep 16:8 17:8 18:0
            776 wolf 16:8 17:8 18:0 19:13 20:8 21:1 22:2 23:25 24:26
            776 cat 16:8 17:8 18:0 19:13 20:21 21:8 22:8 23:1 24:22
            776 parrot 16:8 17:8 18:0 19:13 20:1
            776 nautilus 16:8 17:8 18:0 19:13 20:8
            776 zombie_nautilus 16:8 17:8 18:0 19:13 20:8 21:32
            776 horse 16:8 17:8 18:0 19:1
            776 donkey 16:8 17:8 18:0 19:8
            776 mule 16:8 17:8 18:0 19:8
            776 llama 16:8 17:8 18:0 19:8 20:1 21:1
            776 trader_llama 16:8 17:8 18:0 19:8 20:1 21:1
            776 axolotl 16:8 17:8 18:1 19:8 20:8
            776 bee 16:8 17:8 18:0 19:2
            776 cow 16:8 17:8 18:23 19:24
            776 chicken 16:8 17:8 18:30 19:31
            776 pig 16:8 17:8 18:1 19:28 20:29
            776 frog 16:8 17:8 18:27 19:19
            776 mooshroom 16:8 17:8 18:1
            776 rabbit 16:8 17:8 18:1
            776 fox 16:8 17:8 18:1 19:0 20:13 21:13
            776 goat 16:8 17:8 18:8 19:8 20:8
            776 panda 16:8 17:8 18:1 19:1 20:1 21:0 22:0 23:0
            776 armadillo 16:8 17:8 18:36
            776 strider 16:8 17:8 18:1 19:8
            776 tropical_fish 16:8 17:1
            776 pufferfish 16:8 17:1
            776 slime 16:8 17:8 18:1
            776 magma_cube 16:8 17:8 18:1
            776 sulfur_cube 16:8 17:8 18:1 19:1 20:8
            776 shulker 16:12 17:0 18:0
            776 creeper 16:1 17:8 18:8
            776 bogged 16:8
            776 snow_golem 16:0
            776 copper_golem 16:38 17:37
            776 enderman 16:15 17:8 18:8
            776 wither 16:1 17:1 18:1 19:1
            776 vex 16:0
            776 bat 16:0
            776 blaze 16:0
            776 zombie 16:8 17:1 18:8
            778 zombie 16:8 17:1 18:8 19:8
            776 husk 16:8 17:1 18:8
            778 husk 16:8 17:1 18:8 19:8
            776 skeleton 16:8
            776 villager 16:8 17:8 18:1 19:18 20:8
            776 zombie_villager 16:8 17:1 18:8 19:8 20:18 21:8
            778 zombie_villager 16:8 17:1 18:8 19:8 20:8 21:18 22:8
            776 arrow 8:0 9:0 10:8 11:1
            777 cushion 8:43
            """;

    private MobLooksTests() {
    }

    static void layouts() throws Exception {
        Java776ConfigurationCatalog catalog = Java776Facts.load().catalog();
        for (int protocol : new int[] {776, 777, 778}) {
            int mobs = 0;
            for (Map.Entry<String, Map<Integer, Integer>> layout : layoutsOf(protocol).entrySet()) {
                List<EntityField> fields = new BedrockMobLooks().fields("minecraft:" + layout.getKey(),
                        "minecraft:" + layout.getKey(), Map.of(), catalog, protocol >= 778, id -> 1);
                check(!fields.isEmpty(), layout.getKey() + " has looks");
                for (EntityField field : fields) {
                    Integer serializer = layout.getValue().get(field.index());
                    check(serializer != null && serializer == field.kind().serializer(),
                            layout.getKey() + " on " + protocol + " reads " + serializer + " where "
                                    + field + " is sent");
                }
                mobs++;
            }
            check(mobs >= 45, "the whole table is checked");
        }
    }

    private static Map<String, Map<Integer, Integer>> layoutsOf(int protocol) {
        Map<String, Map<Integer, Integer>> layouts = new java.util.TreeMap<>();
        for (String line : LAYOUTS.lines().filter(text -> !text.isBlank()).toList()) {
            String[] parts = line.trim().split(" ");
            if (Integer.parseInt(parts[0]) <= protocol) {
                layouts.put(parts[1], Arrays.stream(parts).skip(2).map(part -> part.split(":"))
                        .collect(Collectors.toMap(part -> Integer.parseInt(part[0]),
                                part -> Integer.parseInt(part[1]))));
            }
        }
        return layouts;
    }

    static void colours() throws Exception {
        check(field("sheep", data(EntityDataTypes.COLOR, (byte) 15), 18) == 15, "a black sheep");
        check(field("shulker", data(EntityDataTypes.VARIANT, 16), 18) == 16, "a plain shulker");
        check(field("shulker", data(EntityDataTypes.VARIANT, 1), 18) == 14, "a red shulker");
        check(field("cushion", data(EntityDataTypes.VARIANT, 1), 8) == 14, "a red cushion");
        check(field("axolotl", data(EntityDataTypes.VARIANT, 1), 18) == 3, "a cyan axolotl");
        check(field("cat", data(EntityDataTypes.VARIANT, 9), 20) == 0, "an all black cat");
        check(field("cat", data(EntityDataTypes.VARIANT, 1), 20) == 1, "a tuxedo cat");
        check(field("wolf", data(EntityDataTypes.VARIANT, 0), 23) == 3, "a pale wolf");
        check(field("frog", data(EntityDataTypes.VARIANT, 1), 18) == 0, "a cold frog");
        check(field("creeper", new EntityDataMap(), 16) == -1, "a calm creeper");
        check(field("slime", new EntityDataMap(), 18) == 1, "a slime is never nothing at all");
        check(field("arrow", data(EntityDataTypes.CUSTOM_DISPLAY, (byte) 0), 11) == -1, "a plain arrow");
        check(field("arrow", data(EntityDataTypes.CUSTOM_DISPLAY, (byte) 26), 11) == 0x87a363,
                "an arrow of poison");
        EntityDataMap horse = data(EntityDataTypes.VARIANT, 4);
        horse.putType(EntityDataTypes.MARK_VARIANT, 2);
        check(field("horse", horse, 19) == (4 | 2 << 8), "a black horse with white fields");
        EntityDataMap fish = data(EntityDataTypes.VARIANT, 1);
        fish.putType(EntityDataTypes.MARK_VARIANT, 5);
        fish.putType(EntityDataTypes.COLOR, (byte) 14);
        fish.putType(EntityDataTypes.COLOR_2, (byte) 4);
        check(field("tropical_fish", fish, 17) == (1 | 5 << 8 | 14 << 16 | 4 << 24), "a tropical fish");
        EntityDataMap librarian = data(EntityDataTypes.VARIANT, 5);
        librarian.putType(EntityDataTypes.MARK_VARIANT, 1);
        librarian.putType(EntityDataTypes.TRADE_TIER, 4);
        check(Arrays.equals(fields("villager", "minecraft:villager_v2", librarian, Map.of()).stream()
                .filter(field -> field.index() == 19).findFirst().orElseThrow().values(),
                new long[] {0, 9, 5}), "a master librarian of the desert");
        check(fields("cow", "minecraft:cow", new EntityDataMap(), Map.of("minecraft:climate_variant", 2))
                .get(0).number() == 0, "a cold cow");
        check(fields("copper_golem", "minecraft:copper_golem", new EntityDataMap(),
                Map.of("minecraft:oxidation_level", 3)).get(0).number() == 3, "an oxidized golem");
        check(field("parrot", data(EntityDataTypes.VARIANT, 900), 20) == 0, "nonsense is the first kind");
    }

    static void changes() throws Exception {
        Java776ClientboundEncoder encoder = new Java776ClientboundEncoder(2_097_152);
        Java776ConfigurationCatalog catalog = Java776Facts.load().catalog();
        BedrockEntityTracker.Tracked wolf = new BedrockEntityTracker(1).spawn(
                30, 300, UUID.randomUUID(), 5, 64, 5, 0F, 0F, 0F, 1, "minecraft:wolf");
        check(BedrockMobBody.looks(encoder, wolf, catalog, id -> 0) != null, "a new wolf is drawn");
        check(BedrockMobBody.looks(encoder, wolf, catalog, id -> 0) == null, "nothing is said twice");
        EntityDataMap tamed = data(EntityDataTypes.COLOR, (byte) 11);
        tamed.setFlag(EntityFlag.TAMED, true);
        check(wolf.looks().absorb(tamed) && !wolf.looks().absorb(tamed), "only news counts");
        check(Arrays.equals(BedrockMobBody.looks(encoder, wolf, catalog, id -> 0),
                encoder.entityFields(wolf.entityId(), List.of(
                        new EntityField(18, EntityField.Kind.BYTE, 4),
                        new EntityField(21, EntityField.Kind.INT, 11)))), "a tamed wolf gets its collar");
        wolf.redraw();
        check(BedrockMobBody.looks(encoder, wolf, catalog, id -> 0) != null, "a redrawn wolf is told again");
        wolf.setBackendIdentifier("server:guard");
        wolf.redraw();
        check(BedrockMobBody.looks(encoder, wolf, catalog, id -> 0) == null, "a stand-in has no looks");
    }

    static void sizes() {
        check(close(BedrockMobBody.scale("minecraft:cat", false, 0.8F), 1F), "a cat");
        check(close(BedrockMobBody.scale("minecraft:rabbit", true, 0.4F), 1F), "a young rabbit");
        check(close(BedrockMobBody.scale("minecraft:turtle", true, 0.16F), 1F), "a young turtle");
        check(close(BedrockMobBody.scale("minecraft:cow", true, 0.5F), 1F), "a calf");
        check(close(BedrockMobBody.scale("minecraft:cow", false, 2F), 2F), "a giant cow");
        check(close(BedrockMobBody.scale("minecraft:salmon", false, 1.5F), 1.5F), "a large salmon");
    }

    static void armour() throws Exception {
        Java776ConfigurationCatalog catalog = Java776Facts.load().catalog();
        check(BedrockArmour.extra(null, catalog) == null
                && BedrockArmour.extra(NbtMap.EMPTY, catalog) == null, "plain armour");
        NbtMap worn = NbtMap.builder().putInt("customColor", 0xff112233).putCompound("Trim",
                NbtMap.builder().putString("Material", "minecraft:gold")
                        .putString("Pattern", "minecraft:sentry").build()).build();
        Java776ClientboundEncoder.ItemExtra extra = BedrockArmour.extra(worn, catalog);
        OptionalInt gold = catalog.entryIndex("minecraft:trim_material", "minecraft:gold");
        OptionalInt sentry = catalog.entryIndex("minecraft:trim_pattern", "minecraft:sentry");
        check(new Java776ClientboundEncoder.ItemExtra.Armour(0x112233,
                new Java776ClientboundEncoder.TrimIds(gold.orElseThrow(), sentry.orElseThrow()))
                .equals(extra) && extra.components() == 2, "dyed and trimmed");
    }

    static void laterItems() throws Exception {
        org.cloudburstmc.protocol.bedrock.data.inventory.ItemData cushion =
                org.cloudburstmc.protocol.bedrock.data.inventory.ItemData.builder()
                        .definition(new org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition(
                                "minecraft:red_cushion", 900, false)).count(1).build();
        BedrockInventory inventory = new BedrockInventory(Java776Facts.load());
        check("minecraft:red_carpet".equals(inventory.translateForDisplay(cushion).orElseThrow().itemModel()),
                "a client without cushions sees a carpet");
        Java776Facts later = Java776Facts.forWire(org.endstone.endlinkjava.protocol.latest.JavaWireVersion
                .forProtocol(777).orElseThrow());
        inventory.knowsLaterItems(identifier -> later.itemId(identifier).isPresent());
        check("minecraft:red_cushion".equals(inventory.translateForDisplay(cushion).orElseThrow().itemModel()),
                "one that has them sees the cushion");
    }

    private static boolean close(float one, float other) {
        return Math.abs(one - other) < 1.0E-4F;
    }

    private static <T> EntityDataMap data(
            org.cloudburstmc.protocol.bedrock.data.entity.EntityDataType<T> type, T value) {
        EntityDataMap data = new EntityDataMap();
        data.putType(type, value);
        return data;
    }

    private static int field(String type, EntityDataMap data, int index) throws Exception {
        return fields(type, "minecraft:" + type, data, Map.of()).stream()
                .filter(field -> field.index() == index).findFirst().orElseThrow().number();
    }

    private static List<EntityField> fields(String type, String bedrockType, EntityDataMap data,
            Map<String, Number> properties) throws Exception {
        BedrockMobLooks looks = new BedrockMobLooks();
        looks.absorb(data);
        return looks.fields("minecraft:" + type, bedrockType, properties,
                Java776Facts.load().catalog(), false, id -> 1);
    }

    private static void check(boolean holds, String what) {
        if (!holds) {
            throw new AssertionError(what);
        }
    }
}
