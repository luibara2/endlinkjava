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
            776 bogged 15:0 16:8
            776 snow_golem 16:0
            776 copper_golem 16:38 17:37
            776 enderman 16:15 17:8 18:8
            776 wither 16:1 17:1 18:1 19:1
            776 vex 16:0
            776 bat 16:0
            776 blaze 16:0
            776 zombie 15:0 16:8 17:1 18:8
            778 zombie 15:0 16:8 17:1 18:8 19:8
            776 husk 15:0 16:8 17:1 18:8
            778 husk 15:0 16:8 17:1 18:8 19:8
            776 skeleton 15:0 16:8
            776 villager 16:8 17:8 18:1 19:18 20:8
            776 zombie_villager 15:0 16:8 17:1 18:8 19:8 20:18 21:8
            778 zombie_villager 15:0 16:8 17:1 18:8 19:8 20:8 21:18 22:8
            776 drowned 15:0 16:8 17:1 18:8
            776 zombified_piglin 15:0 16:8 17:1 18:8
            776 stray 15:0
            776 parched 15:0
            776 wither_skeleton 15:0
            776 piglin_brute 15:0 16:8
            776 piglin 15:0 16:8 17:8 18:8 19:8
            776 pillager 15:0 16:8 17:8
            776 vindicator 15:0 16:8
            776 evoker 15:0 16:8 17:0
            776 illusioner 15:0 16:8 17:0
            776 witch 15:0 16:8 17:8
            776 guardian 15:0 16:8 17:1
            776 elder_guardian 15:0 16:8 17:1
            776 polar_bear 15:0 16:8 17:8 18:8
            776 ghast 15:0 16:8
            776 allay 15:0 16:8 17:8
            776 sniffer 15:0 16:8 17:8 18:35 19:1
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
                        "minecraft:" + layout.getKey(), Map.of(), catalog, protocol >= 778, id -> 1, id -> 7);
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
        check(field("arrow", data(EntityDataTypes.CUSTOM_DISPLAY, (byte) 26), 11) == 0xff87a363,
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
        check(BedrockMobBody.looks(encoder, wolf, catalog, id -> 0, id -> 7) != null, "a new wolf is drawn");
        check(BedrockMobBody.looks(encoder, wolf, catalog, id -> 0, id -> 7) == null, "nothing is said twice");
        EntityDataMap tamed = data(EntityDataTypes.COLOR, (byte) 11);
        tamed.setFlag(EntityFlag.TAMED, true);
        check(wolf.looks().absorb(tamed) && !wolf.looks().absorb(tamed), "only news counts");
        check(Arrays.equals(BedrockMobBody.looks(encoder, wolf, catalog, id -> 0, id -> 7),
                encoder.entityFields(wolf.entityId(), List.of(
                        new EntityField(18, EntityField.Kind.BYTE, 4),
                        new EntityField(21, EntityField.Kind.INT, 11)))), "a tamed wolf gets its collar");
        wolf.redraw();
        check(BedrockMobBody.looks(encoder, wolf, catalog, id -> 0, id -> 7) != null, "a redrawn wolf is told again");
        wolf.setBackendIdentifier("server:guard");
        wolf.redraw();
        check(BedrockMobBody.looks(encoder, wolf, catalog, id -> 0, id -> 7) == null, "a stand-in has no looks");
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

    static void states() throws Exception {
        EntityDataMap target = data(EntityDataTypes.TARGET_EID, -4294967289L);
        check(field("guardian", target, 17) == 7, "a guardian aims at the entity the backend names");
        check(field("guardian", new EntityDataMap(), 17) == 0, "a calm guardian aims at nothing");
        check(field("skeleton", target, 15) == 4, "a skeleton with a target raises its bow");
        check(field("sniffer", flag(EntityFlag.DIGGING), 18) == 5, "a digging sniffer digs");
        check(field("polar_bear", flag(EntityFlag.STANDING), 18) == 1, "a polar bear stands up");
        check(field("pillager", flag(EntityFlag.USING_ITEM), 17) == 1, "a pillager loads its crossbow");
        check(field("piglin", flag(EntityFlag.DANCING), 19) == 1, "a piglin dances");
        EntityDataMap vex = flag(EntityFlag.CASTING);
        vex.putType(EntityDataTypes.EVOKER_SPELL_CASTING_COLOR, -5000244);
        check(field("evoker", vex, 17) == 1, "an evoker summoning vexes casts that spell");
        check("minecraft:red_wool".equals(BedrockMobLooks.cushionWool(data(EntityDataTypes.VARIANT, 1))),
                "a cushion keeps its colour on a client without cushions");
        check("minecraft:poplar_boat".equals(BedrockVehicles.javaBoat("minecraft:boat",
                data(EntityDataTypes.VARIANT, 10))), "the eleventh boat is poplar");
        check("minecraft:birch_chest_boat".equals(BedrockVehicles.olderBoat("minecraft:poplar_chest_boat")),
                "an older client sees birch");
        org.cloudburstmc.protocol.bedrock.packet.BossEventPacket bar =
                new org.cloudburstmc.protocol.bedrock.packet.BossEventPacket();
        bar.setAction(org.cloudburstmc.protocol.bedrock.packet.BossEventPacket.Action.CREATE);
        bar.setTitle("entity.wither.name");
        BedrockBossBars.BarAdded added = (BedrockBossBars.BarAdded) new BedrockBossBars().apply(bar).get(0);
        Java776ClientboundEncoder encoder = new Java776ClientboundEncoder(2_097_152);
        check(Arrays.equals(encoder.bossBarName(added.barId(), added.name()),
                        encoder.bossBarName(added.barId(), org.endstone.endlinkjava.protocol.latest.Java776Text
                                .translatable("entity.minecraft.wither", List.of()))),
                "a boss is named in the player's own language");
        check(BedrockMobBody.shownSlot("minecraft:sulfur_cube", Java776ClientboundEncoder.EQUIPMENT_MAIN_HAND)
                == Java776ClientboundEncoder.EQUIPMENT_BODY, "a cube wears what it holds");
        check(BedrockMobBody.shownSlot("minecraft:fox", 0) == 0, "a fox keeps it in its mouth");
        BedrockEntityTracker.Tracked enderman = new BedrockEntityTracker(1).spawn(
                31, 301, UUID.randomUUID(), 5, 64, 5, 0F, 0F, 0F, 1, "minecraft:enderman");
        enderman.equip(0, org.cloudburstmc.protocol.bedrock.data.inventory.ItemData.builder()
                .definition(new org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition(
                        "minecraft:tnt", 46, false)).count(1).blockDefinition(() -> 77).build());
        check(BedrockMobBody.carries(enderman) && !BedrockMobBody.carries(enderman), "it lifts one block once");
        check(enderman.looks().fields("minecraft:enderman", "minecraft:enderman", Map.of(), null, false,
                id -> id == 77 ? 5 : 0, id -> 0).contains(
                new EntityField(16, EntityField.Kind.OPTIONAL_BLOCK_STATE, 5)), "the block is in its arms");
        enderman.equip(0, null);
        check(BedrockMobBody.carries(enderman), "and puts it down");
        check(BedrockPotions.arrowColour(26) >>> 24 == 0xff && BedrockPotions.arrowColour(0) == -1,
                "the trail of a tipped arrow can be seen");
        BedrockBossBars bars = new BedrockBossBars();
        check(bars.apply(bar).size() == 1 && bars.apply(bar).isEmpty(), "a repeated bar is not drawn again");
        bar.setHealthPercentage(0.5F);
        check(bars.apply(bar).get(0) instanceof BedrockBossBars.BarProgress, "only its health moves");
        check(bars.remove(bar.getBossUniqueEntityId()).size() == 1, "the bar goes with the boss");
    }

    private static EntityDataMap flag(EntityFlag flag) {
        EntityDataMap data = new EntityDataMap();
        data.setFlag(flag, true);
        return data;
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
                Java776Facts.load().catalog(), false, id -> 1, id -> 7);
    }

    private static void check(boolean holds, String what) {
        if (!holds) {
            throw new AssertionError(what);
        }
    }
}
