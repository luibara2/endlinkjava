package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776Facts;
import org.endstone.endlinkjava.transport.JavaPacketReader;
import org.endstone.endlinkjava.protocol.latest.JavaWireVersion;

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
        String named = new String(BedrockContainerWindow.open(3, 3, ContainerType.CONTAINER, 54,
                BedrockContainerWindow.Chestlike.CHEST, "Auction House", facts,
                new BedrockInventory(facts)).orElseThrow().title().toNbt(),
                java.nio.charset.StandardCharsets.UTF_8);
        check(named.contains("Auction House"), "a named chest keeps its name: " + named);
        String unnamed = new String(BedrockContainerWindow.open(3, 3, ContainerType.CONTAINER, 54,
                BedrockContainerWindow.Chestlike.CHEST, "", facts,
                new BedrockInventory(facts)).orElseThrow().title().toNbt(),
                java.nio.charset.StandardCharsets.UTF_8);
        check(unnamed.contains("container.chestDouble"), "and one without a name keeps the game's: " + unnamed);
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

    static void bannerItems() throws Exception {
        Java776Facts facts = Java776Facts.load();
        org.cloudburstmc.nbt.NbtMap tag = org.cloudburstmc.nbt.NbtMap.builder().putList("Patterns",
                org.cloudburstmc.nbt.NbtType.COMPOUND,
                org.cloudburstmc.nbt.NbtMap.builder().putString("Pattern", "bs").putInt("Color", 1).build(),
                org.cloudburstmc.nbt.NbtMap.builder().putString("Pattern", "unheard").putInt("Color", 1).build(),
                org.cloudburstmc.nbt.NbtMap.builder().putString("Pattern", "cre").putInt("Color", 15).build()).build();
        var extra = BedrockBlockEntities.bannerExtra(tag, facts);
        var patterns = facts.catalog();
        int stripe = patterns.entryIndex("minecraft:banner_pattern", "minecraft:stripe_bottom").getAsInt();
        int creeper = patterns.entryIndex("minecraft:banner_pattern", "minecraft:creeper").getAsInt();
        check(extra.equals(new Java776ClientboundEncoder.ItemExtra.Banner(java.util.List.of(
                new Java776ClientboundEncoder.BannerLayer(stripe, 14),
                new Java776ClientboundEncoder.BannerLayer(creeper, 0)))),
                "a red stripe, then a white creeper, and nothing for an unknown pattern: " + extra);
        check(BedrockBlockEntities.bannerExtra(null, facts) == null, "a plain banner carries nothing");
        for (String pattern : BedrockBlockEntities.BANNER_PATTERNS.values()) {
            check(patterns.entryIndex("minecraft:banner_pattern", "minecraft:" + pattern).isPresent(), pattern);
        }
        var ominous = (Java776ClientboundEncoder.ItemExtra.Banner) BedrockBlockEntities.bannerExtra(
                org.cloudburstmc.nbt.NbtMap.builder().putInt("Type", 1).build(), facts);
        check(ominous.layers().size() == 8, "the ominous banner has eight layers");
        for (int[] release : new int[][] {{776, 72}, {778, 75}}) {
            Java776ClientboundEncoder encoder = new Java776ClientboundEncoder(4096);
            JavaWireVersion wire = JavaWireVersion.forProtocol(release[0]).orElseThrow();
            encoder.useWire(wire);
            JavaPacketReader sent = new JavaPacketReader(encoder.containerSetSlot(0, 1, 5,
                    new Java776ClientboundEncoder.ItemStack(1, 1, null, java.util.List.of(), null,
                            java.util.List.of(), 0, extra)));
            sent.readVarInt();
            sent.readVarInt();
            sent.readVarInt();
            sent.readShort();
            sent.readVarInt();
            sent.readVarInt();
            check(sent.readVarInt() == 1 && sent.readVarInt() == 0, "one component added, none removed");
            check(sent.readVarInt() == release[1], "banner_patterns in protocol " + release[0]);
            check(sent.readVarInt() == 2, "two layers");
            check(sent.readVarInt() == wire.map("minecraft:banner_pattern", stripe) + 1
                    && sent.readVarInt() == 14, "a registered pattern counts from one");
            check(sent.readVarInt() == wire.map("minecraft:banner_pattern", creeper) + 1
                    && sent.readVarInt() == 0, "the second layer");
            sent.requireFullyRead();
        }
    }

    static void materialColours() throws Exception {
        for (String[] code : new String[][] {{"m", "#971607"}, {"n", "#B4684D"}}) {
            String sent = new String(BedrockItemText.styled("\u00a7" + code[0] + "fork").toNbt(),
                    java.nio.charset.StandardCharsets.ISO_8859_1);
            check(sent.contains(code[1]), code[0] + " is a colour on Bedrock");
            check(!sent.contains("strikethrough") && !sent.contains("underlined"),
                    code[0] + " draws no line through or under the text");
        }
    }

    static void undescribedChests() throws Exception {
        Java776Facts facts = Java776Facts.load();
        BedrockBlockEntities translator = new BedrockBlockEntities(facts);
        int[] blocks = new int[4096];
        blocks[2 << 8 | 3 << 4 | 4] = 9575;
        blocks[2 << 8 | 3 << 4 | 5] = 9582;
        blocks[7 << 8 | 15 << 4 | 15] = 12927;
        blocks[9 << 8] = facts.requireBlockStateId("minecraft:stone");
        var chest = translator.translate(org.cloudburstmc.nbt.NbtMap.builder().putString("id", "EnderChest")
                .putInt("x", 20).putInt("y", -46).putInt("z", 19).build()).orElseThrow();
        var all = translator.withMissing(java.util.List.of(chest), new int[][] {null, blocks}, -64);
        check(all.size() == 3 && all.get(0) == chest, "the one the backend described is not doubled: " + all.size());
        check(all.get(1).x() == 5 && all.get(1).y() == -46 && all.get(1).z() == 3
                && all.get(1).typeId() == facts.blockEntityTypeId("minecraft:ender_chest").getAsInt(),
                "an ender chest nobody described is still drawn");
        check(all.get(2).x() == 15 && all.get(2).y() == -41 && all.get(2).z() == 15
                && all.get(2).typeId() == facts.blockEntityTypeId("minecraft:banner").getAsInt(), "and a banner");
        check(translator.withMissing(java.util.List.of(), new int[][] {new int[4096]}, 0).isEmpty(), "air needs none");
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

    static void screen() throws Exception {
        java.util.Map<String, String> values = new java.util.HashMap<>(java.util.Map.of(
                "screen.press.title", "\u00a7p\u00a7r",
                "screen.press.slots", "1 2 3 4 5 6 7 - - 8 9 10 11 12 13 14 - 0 15 16 17 18 19 20 21 - -",
                "screen.press.name", "Press", "screen.press.font", "decor:screens",
                "screen.press.glyphs", "\\ue000\\ue001"));
        check(BedrockScreen.find(values, "Press", 22) == null, "only the exact title is redrawn");
        check(BedrockScreen.find(values, "\u00a7p\u00a7r", 27) == null, "and only at the size it describes");
        BedrockScreen press = BedrockScreen.find(values, "\u00a7p\u00a7r", 22);
        check(press != null && press.glyphs().equals("\ue000\ue001"), "the glyphs are read as characters");
        check(new String(press.title(true).toNbt(), java.nio.charset.StandardCharsets.ISO_8859_1).contains("decor:screens"),
                "the pack's font draws the background");
        check(!new String(press.title(false).toNbt(), java.nio.charset.StandardCharsets.ISO_8859_1)
                .contains("decor:screens"), "and is never named to a client without the pack");
        Java776Facts facts = Java776Facts.load();
        BedrockContainerWindow window = BedrockContainerWindow.openScreen(3, 3, ContainerType.CONTAINER,
                press, true, facts, new BedrockInventory(facts)).orElseThrow();
        check(window.slotCount() == 27 + 36, "three rows");
        check(window.slotAddress(17).orElseThrow().slot() == 0, "backend slot 0 sits apart at the right");
        check(window.windowSlotOfContentIndex(1).orElseThrow() == 0, "slot 1 comes first");
        check(window.windowSlotOfContentIndex(21).orElseThrow() == 24, "slot 21 ends the third row");
        for (int blank : new int[] {7, 8, 16, 25, 26}) {
            check(window.slotAddress(blank).isEmpty(), "nothing can be put in square " + blank);
        }
        check(window.firstFreeSlot(java.util.Set.of()).orElseThrow() == 17, "a quick move fills backend slot 0 first");
        window.set(17, item("minecraft:stone", 1));
        for (int content = 1; content <= 7; content++) {
            window.set(window.windowSlotOfContentIndex(content).orElseThrow(), item("minecraft:stone", 1));
        }
        check(window.firstFreeSlot(java.util.Set.of()).orElseThrow() == 9, "and steps over the blank squares");
        check(window.firstFreeSlot(java.util.Set.of(9)).orElseThrow() == 10, "and over what the click already filled");
        values.put("screen.press.slots", "0 1 1 - - - - - -");
        check(BedrockScreen.find(values, "\u00a7p\u00a7r", 2) == null, "a slot drawn twice is refused");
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

    static void buttons() throws Exception {
        org.endstone.endlinkjava.protocol.latest.Java776Font font =
                org.endstone.endlinkjava.protocol.latest.Java776Font.load();
        java.util.Map<String, String> values = java.util.Map.of("menu.button-width", "220",
                "menu.font.top", "net:top", "menu.font.bottom", "net:bottom", "menu.font.icons", "net:icons",
                "menu.icon.textures/ui/cancel", "\\ue000 15", "menu.glyph.27a5", "8");
        BedrockMenuLook look = new BedrockMenuLook(values);
        String two = "\u00a76\u00a7lTNT Run\n\u00a7f\u27a5 \u00a76Tap to Join!";
        String drawn = text(look.button(two, "textures/ui/cancel", "a:b", true, font));
        check(drawn.contains("net:top") && drawn.contains("net:bottom") && drawn.contains("net:icons")
                && drawn.contains("Tap to Join!"), "both lines and the icon are on the button");
        check(look.button(two, null, "a:b", true, font).tooltip() == null, "so nothing is left for a tooltip");
        check(look.button(two, null, "a:b", true, font).width() == 220, "at the width the pack asks for");
        check(look.button(two, "textures/ui/cancel", "a:b", false, font).tooltip() != null
                        && !text(look.button(two, "textures/ui/cancel", "a:b", false, font)).contains("net:"),
                "a client without the pack gets one line and a tooltip");
        check(look.button("a\n\u4e00", null, "a:b", true, font).tooltip() != null,
                "a character the fonts lack is not drawn as a box");
        check(look.button("a\n" + "W".repeat(60), null, "a:b", true, font).tooltip() != null,
                "a line wider than the button stays a tooltip");
        check(!text(look.button("Back", "textures/ui/unheard", "a:b", true, font)).contains("net:"),
                "an icon the pack does not name is left out");
        BedrockMenuLook swapped = new BedrockMenuLook(java.util.Map.of("menu.colours", "1:9 4:c"));
        check(swapped.recoloured("\u00a71a1\u00a7l4\u00a74b\u00a7", true).equals("\u00a79a1\u00a7l4\u00a7cb\u00a7"),
                "only the colour codes named are swapped");
        check(swapped.recoloured("\u00a71a", false).equals("\u00a71a"), "and only beside the pack");
        BedrockMenuLook plain = new BedrockMenuLook(java.util.Map.of());
        check(plain.button(two, "textures/ui/cancel", "a:b", true, font).tooltip() != null
                && plain.button("Back", null, "a:b", true, font).width() == 150, "no lines, no change");
        for (String label : java.util.List.of("Back", two, "x\ny", "\u00a7lWide bold title\nz")) {
            for (String image : new String[] {null, "textures/ui/cancel"}) {
                org.endstone.endlinkjava.protocol.latest.Java776Text built =
                        look.button(label, image, "a:b", true, font).label();
                String all = text(look.button(label, image, "a:b", true, font));
                if (all.contains("net:")) {
                    check(travel(built, image != null, label.contains("\u27a5")) == 212,
                            "every laid out label is as wide as the button inside its edge: " + label);
                }
            }
        }
    }

    static void badgeWidths() throws Exception {
        org.endstone.endlinkjava.protocol.latest.Java776Font plain =
                org.endstone.endlinkjava.protocol.latest.Java776Font.load();
        org.endstone.endlinkjava.protocol.latest.Java776Font named = plain.withAdvances(java.util.Map.of(0xe870, 41));
        check(named.advance(0xe870, false) == 41 && plain.advance(0xe870, false) != 41,
                "a pack's own picture is as wide as its line says, and only there");
        check(named.advance('a', false) == plain.advance('a', false), "letters keep their width");
        check(named.withAdvances(java.util.Map.of(0xe871, 5_000)).advance(0xe871, false) <= 64,
                "a width no glyph can have is bounded");
    }

    static void actionBarTag() {
        String tag = "<creative>";
        EndlinkJavaContent.ActionBar plain = EndlinkJavaContent.ActionBar.of("{\"text\":\"<creative>  Sky\"}", tag);
        check(plain.low() && plain.text().equals("{\"text\":\" Sky\"}"), "the tag is hidden: " + plain.text());
        EndlinkJavaContent.ActionBar escaped =
                EndlinkJavaContent.ActionBar.of("{\"text\":\"\\u003ccreative\\u003eSky\"}", tag);
        check(escaped.low() && escaped.text().equals("{\"text\":\"Sky\"}"), "escaped too: " + escaped.text());
        check(!EndlinkJavaContent.ActionBar.of("Sky", tag).low(), "without the tag the bar stays up");
        check(EndlinkJavaContent.ActionBar.of("<creative>", "").text().equals("<creative>"), "no tag named, none taken");
    }

    static void actionBarPanel() throws Exception {
        org.endstone.endlinkjava.protocol.latest.Java776Font font =
                org.endstone.endlinkjava.protocol.latest.Java776Font.load();
        java.util.List<org.endstone.endlinkjava.protocol.latest.Java776Text> rows = java.util.List.of(
                org.endstone.endlinkjava.protocol.latest.Java776Text.literal("a wider row of text"),
                org.endstone.endlinkjava.protocol.latest.Java776Text.literal("short"));
        for (boolean left : new boolean[] {true, false}) {
            String all = new String(org.endstone.endlinkjava.protocol.latest.Java776TextRows.rows(rows, font,
                    new org.endstone.endlinkjava.protocol.latest.Java776TextRows.Layout(9, false, left, 6)).toNbt(),
                    java.nio.charset.StandardCharsets.UTF_8);
            int travelled = font.width(rows.get(0)) + font.width(rows.get(1));
            for (String part : all.split("\\u0004text", -1)) {
                boolean panel = part.contains("endlinkjava:panel");
                for (char character : part.toCharArray()) {
                    if (panel && character == 0xe00f) {
                        travelled += 2;
                    } else if (panel && character >= 0xe000 && character < 0xe008) {
                        travelled += (1 << character - 0xe000) + 1;
                    } else if (character >= 0xe000 && character < 0xe00b) {
                        travelled += 1 << character - 0xe000;
                    } else if (character >= 0xe080 && character < 0xe08b) {
                        travelled -= 1 << character - 0xe080;
                    }
                }
            }
            check(travelled == font.width(rows.get(0)), "a panel adds no width: " + travelled);
        }
    }

    private static int travel(org.endstone.endlinkjava.protocol.latest.Java776Text text, boolean icon, boolean sign)
            throws Exception {
        org.endstone.endlinkjava.protocol.latest.Java776Font font =
                org.endstone.endlinkjava.protocol.latest.Java776Font.load();
        int width = font.width(text) + (icon ? 15 - font.advance(0xe000, false) : 0)
                + (sign ? 8 - font.advance(0x27a5, false) : 0);
        String all = new String(text.toNbt(), java.nio.charset.StandardCharsets.UTF_8);
        for (int bit = 0; bit < 11; bit++) {
            for (int back = 0; back < 2; back++) {
                char pad = (char) ((back == 0 ? 0xe000 : 0xe080) + bit);
                int count = (int) all.chars().filter(character -> character == pad).count();
                if (icon && pad == 0xe000) {
                    count--;
                }
                width += count * ((back == 0 ? 1 : -1) * (1 << bit) - font.advance(pad, false));
            }
        }
        return width;
    }

    private static String text(org.endstone.endlinkjava.protocol.latest.Java776Dialog.Button button) throws Exception {
        return new String(button.label().toNbt(), java.nio.charset.StandardCharsets.UTF_8);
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
