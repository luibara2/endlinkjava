/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemExtra;
import org.endstone.endlinkjava.protocol.latest.Java776BlockEntityStates;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk;
import org.endstone.endlinkjava.protocol.latest.Java776Facts;
import org.endstone.endlinkjava.protocol.latest.Java776Font;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Turns one Bedrock block entity into the Java one that draws the same thing.
 *
 * <p>A chest, an ender chest, a sign, a shulker box or a banner has an empty block model on both
 * editions and is drawn by a renderer that only runs where a block entity exists. Send the block
 * state without the block entity and the block is still there - solid, and in the way - with nothing
 * drawn where it stands.
 *
 * <p>Most of these need no data at all: a chest takes its facing, a shulker box its colour and a
 * banner its base colour from the block state, so naming the block entity is enough to make them
 * appear. A sign is the exception, because everything written on it lives only here.
 */
final class BedrockBlockEntities {
    /**
     * Bedrock block entity id to the Java block entity it draws as.
     *
     * <p>Bedrock names a trapped chest's block entity {@code Chest} like any other, so the two
     * cannot be told apart here. That costs nothing visible: a Java client builds the block entity
     * from the block state it already has, and uses the type sent here only to decide whether the
     * data belongs to it - and a chest carries no data worth applying.
     *
     * <p>Ids Bedrock has and Java does not - {@code Bed}, {@code FlowerPot}, {@code ItemFrame},
     * {@code Cauldron}, {@code NetherReactor}, {@code ChemistryTable} - are deliberately absent. Java
     * draws each of those from its block model or as a real entity, so naming a block entity for one
     * would be inventing something the client would refuse.
     *
     * <p>The spellings are Bedrock's own and are not derivable from the Java name: it writes
     * {@code Beehive} and {@code EnchantTable}, and it capitalises {@code MobSpawner} and
     * {@code PistonArm} in ways nothing else predicts. A missing or misspelt entry costs one
     * invisible block and says so in the log, which is how the two that were wrong here were found.
     */
    private static final Map<String, String> JAVA_TYPES = Map.ofEntries(
            Map.entry("Banner", "minecraft:banner"),
            Map.entry("Barrel", "minecraft:barrel"),
            Map.entry("Beacon", "minecraft:beacon"),
            Map.entry("Beehive", "minecraft:beehive"),
            Map.entry("Bell", "minecraft:bell"),
            Map.entry("BlastFurnace", "minecraft:blast_furnace"),
            Map.entry("BrewingStand", "minecraft:brewing_stand"),
            Map.entry("BrushableBlock", "minecraft:brushable_block"),
            Map.entry("CalibratedSculkSensor", "minecraft:calibrated_sculk_sensor"),
            Map.entry("Campfire", "minecraft:campfire"),
            Map.entry("Chest", "minecraft:chest"),
            Map.entry("ChiseledBookshelf", "minecraft:chiseled_bookshelf"),
            Map.entry("CommandBlock", "minecraft:command_block"),
            Map.entry("Comparator", "minecraft:comparator"),
            Map.entry("Conduit", "minecraft:conduit"),
            Map.entry("Crafter", "minecraft:crafter"),
            Map.entry("CreakingHeart", "minecraft:creaking_heart"),
            Map.entry("DaylightDetector", "minecraft:daylight_detector"),
            Map.entry("DecoratedPot", "minecraft:decorated_pot"),
            Map.entry("Dispenser", "minecraft:dispenser"),
            Map.entry("Dropper", "minecraft:dropper"),
            Map.entry("EnchantTable", "minecraft:enchanting_table"),
            Map.entry("EndGateway", "minecraft:end_gateway"),
            Map.entry("EndPortal", "minecraft:end_portal"),
            Map.entry("EnderChest", "minecraft:ender_chest"),
            Map.entry("Furnace", "minecraft:furnace"),
            Map.entry("HangingSign", "minecraft:hanging_sign"),
            Map.entry("Hopper", "minecraft:hopper"),
            Map.entry("JigsawBlock", "minecraft:jigsaw"),
            Map.entry("Jukebox", "minecraft:jukebox"),
            Map.entry("Lectern", "minecraft:lectern"),
            Map.entry("MobSpawner", "minecraft:mob_spawner"),
            Map.entry("PistonArm", "minecraft:piston"),
            Map.entry("SculkCatalyst", "minecraft:sculk_catalyst"),
            Map.entry("SculkSensor", "minecraft:sculk_sensor"),
            Map.entry("SculkShrieker", "minecraft:sculk_shrieker"),
            Map.entry("Shelf", "minecraft:shelf"),
            Map.entry("ShulkerBox", "minecraft:shulker_box"),
            Map.entry("Sign", "minecraft:sign"),
            Map.entry("Skull", "minecraft:skull"),
            Map.entry("Smoker", "minecraft:smoker"),
            Map.entry("StructureBlock", "minecraft:structure_block"),
            Map.entry("TrialSpawner", "minecraft:trial_spawner"),
            Map.entry("Vault", "minecraft:vault"));

    /**
     * The colour a dyed sign is written in, by the packed value Bedrock stores.
     *
     * <p>Bedrock keeps the rendered colour; Java keeps the dye that produced it. The mapping is the
     * one Java's own dyes define, and anything else - a sign coloured by something other than a dye -
     * falls back to black, which is what an undyed sign already is.
     */
    private static final Map<Integer, String> SIGN_COLOURS = Map.ofEntries(
            Map.entry(0x000000, "black"),
            Map.entry(0xFFFFFF, "white"),
            Map.entry(0xF9801D, "orange"),
            Map.entry(0xC74EBD, "magenta"),
            Map.entry(0x3AB3DA, "light_blue"),
            Map.entry(0xFED83D, "yellow"),
            Map.entry(0x80C71F, "lime"),
            Map.entry(0xF38BAA, "pink"),
            Map.entry(0x474F52, "gray"),
            Map.entry(0x9D9D97, "light_gray"),
            Map.entry(0x169C9C, "cyan"),
            Map.entry(0x8932B8, "purple"),
            Map.entry(0x3C44AA, "blue"),
            Map.entry(0x835432, "brown"),
            Map.entry(0x5E7C16, "green"),
            Map.entry(0xB02E26, "red"));

    static final List<String> DYES = List.of("white", "orange", "magenta", "light_blue",
            "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown",
            "green", "red", "black");

    static final Map<String, String> BANNER_PATTERNS = Map.ofEntries(
            Map.entry("bl", "square_bottom_left"), Map.entry("br", "square_bottom_right"),
            Map.entry("tl", "square_top_left"), Map.entry("tr", "square_top_right"),
            Map.entry("bs", "stripe_bottom"), Map.entry("ts", "stripe_top"),
            Map.entry("ls", "stripe_left"), Map.entry("rs", "stripe_right"),
            Map.entry("cs", "stripe_center"), Map.entry("ms", "stripe_middle"),
            Map.entry("drs", "stripe_downright"), Map.entry("dls", "stripe_downleft"),
            Map.entry("ss", "small_stripes"), Map.entry("cr", "cross"),
            Map.entry("sc", "straight_cross"), Map.entry("bt", "triangle_bottom"),
            Map.entry("tt", "triangle_top"), Map.entry("bts", "triangles_bottom"),
            Map.entry("tts", "triangles_top"), Map.entry("ld", "diagonal_left"),
            Map.entry("rd", "diagonal_up_right"), Map.entry("lud", "diagonal_up_left"),
            Map.entry("rud", "diagonal_right"), Map.entry("mc", "circle"),
            Map.entry("mr", "rhombus"), Map.entry("vh", "half_vertical"),
            Map.entry("hh", "half_horizontal"), Map.entry("vhr", "half_vertical_right"),
            Map.entry("hhb", "half_horizontal_bottom"), Map.entry("bo", "border"),
            Map.entry("cbo", "curly_border"), Map.entry("gra", "gradient"),
            Map.entry("gru", "gradient_up"), Map.entry("bri", "bricks"),
            Map.entry("glb", "globe"), Map.entry("cre", "creeper"), Map.entry("sku", "skull"),
            Map.entry("flo", "flower"), Map.entry("moj", "mojang"), Map.entry("pig", "piglin"),
            Map.entry("flw", "flow"), Map.entry("gus", "guster"));

    private static final String[][] OMINOUS_LAYERS = {
            {"rhombus", "cyan"}, {"stripe_bottom", "light_gray"}, {"stripe_center", "gray"},
            {"border", "light_gray"}, {"stripe_middle", "black"}, {"half_horizontal", "light_gray"},
            {"circle", "light_gray"}, {"border", "black"}};

    /** A whole NBT root that carries nothing: a bare {@code TAG_End}. */
    private static final byte[] NO_DATA = {0};

    /** How many lines a sign face has, on both editions. */
    private static final int SIGN_LINES = 4;

    private final Java776Facts facts;

    BedrockBlockEntities(Java776Facts facts) {
        this.facts = facts;
    }

    /**
     * Translates one Bedrock block entity, or returns empty when Java draws that block without one.
     *
     * @param tag the compound the chunk payload carried, holding its own absolute position
     */
    Optional<Java776Chunk.BlockEntity> translate(NbtMap tag) throws JavaProtocolException {
        String bedrockId = tag.getString("id", "");
        String javaType = JAVA_TYPES.get(bedrockId);
        if (javaType == null) {
            return Optional.empty();
        }
        OptionalInt typeId = facts.blockEntityTypeId(javaType);
        if (typeId.isEmpty()) {
            // A block entity this Java version no longer has. Sending an id it cannot resolve is
            // worse than sending nothing, so the block is left to its own model.
            return Optional.empty();
        }
        byte[] data = switch (bedrockId) {
            case "Sign", "HangingSign" -> sign(tag);
            case "Banner" -> banner(tag);
            case "DecoratedPot" -> decoratedPot(tag);
            case "Campfire" -> campfire(tag);
            case "MobSpawner" -> spawner(tag);
            default -> NO_DATA;
        };
        return Optional.of(new Java776Chunk.BlockEntity(
                tag.getInt("x", 0) & 15,
                tag.getInt("y", 0),
                tag.getInt("z", 0) & 15,
                typeId.getAsInt(),
                data));
    }

    List<Java776Chunk.BlockEntity> withMissing(
            List<Java776Chunk.BlockEntity> present, int[][] sections, int minimumY) throws JavaProtocolException {
        Java776BlockEntityStates states = Java776BlockEntityStates.load();
        Set<Integer> named = null;
        List<Java776Chunk.BlockEntity> all = present;
        for (int section = 0; section < sections.length; section++) {
            int[] blocks = sections[section];
            for (int index = 0; blocks != null && index < blocks.length; index++) {
                String type = states.drawnBy(blocks[index]);
                OptionalInt typeId = type == null ? OptionalInt.empty() : facts.blockEntityTypeId(type);
                if (typeId.isEmpty()) {
                    continue;
                }
                if (named == null) {
                    named = new HashSet<>();
                    for (Java776Chunk.BlockEntity entity : present) {
                        named.add((entity.y() - minimumY) << 8 | entity.z() << 4 | entity.x());
                    }
                    all = new ArrayList<>(present);
                }
                int x = index & 15;
                int z = index >> 4 & 15;
                int local = section << 4 | index >> 8;
                if (named.add(local << 8 | z << 4 | x)) {
                    all.add(new Java776Chunk.BlockEntity(x, local + minimumY, z, typeId.getAsInt(), NO_DATA));
                }
            }
        }
        return all;
    }

    static boolean hasData(Java776Chunk.BlockEntity entity) {
        return !Arrays.equals(entity.nbt(), NO_DATA);
    }

    record BannerLayer(String pattern, String colour) {
    }

    static List<BannerLayer> bannerLayers(NbtMap tag) {
        List<BannerLayer> layers = new ArrayList<>();
        if (tag.getInt("Type", 0) == 1) {
            for (String[] layer : OMINOUS_LAYERS) {
                layers.add(new BannerLayer("minecraft:" + layer[0], layer[1]));
            }
        } else {
            for (NbtMap stored : tag.getList("Patterns", NbtType.COMPOUND, List.of())) {
                String pattern = BANNER_PATTERNS.get(stored.getString("Pattern", ""));
                if (pattern != null) {
                    layers.add(new BannerLayer("minecraft:" + pattern,
                            DYES.get(15 - (stored.getInt("Color", 0) & 15))));
                }
            }
        }
        return layers;
    }

    static ItemExtra bannerExtra(NbtMap tag, Java776Facts facts) {
        if (tag == null) {
            return null;
        }
        List<Java776ClientboundEncoder.BannerLayer> layers = new ArrayList<>();
        for (BannerLayer layer : bannerLayers(tag)) {
            OptionalInt pattern = facts.catalog().entryIndex("minecraft:banner_pattern", layer.pattern());
            if (pattern.isPresent()) {
                layers.add(new Java776ClientboundEncoder.BannerLayer(
                        pattern.getAsInt(), DYES.indexOf(layer.colour())));
            }
        }
        return layers.isEmpty() ? null : new ItemExtra.Banner(layers);
    }

    private static byte[] banner(NbtMap tag) throws JavaProtocolException {
        List<JavaNbt> layers = new ArrayList<>();
        for (BannerLayer layer : bannerLayers(tag)) {
            layers.add(JavaNbt.compound()
                    .putString("pattern", layer.pattern()).putString("color", layer.colour()));
        }
        return JavaNbt.compound().putCompoundList("patterns", layers).toBytes();
    }

    private byte[] decoratedPot(NbtMap tag) throws JavaProtocolException {
        List<String> sherds = tag.getList("sherds", NbtType.STRING, List.of());
        if (sherds.size() != 4 || !sherds.stream().allMatch(sherd -> facts.itemId(sherd).isPresent())) {
            return NO_DATA;
        }
        return JavaNbt.compound().putStringList("sherds", sherds).toBytes();
    }

    private byte[] campfire(NbtMap tag) throws JavaProtocolException {
        List<JavaNbt> items = new ArrayList<>();
        for (int slot = 0; slot < 4; slot++) {
            String name = tag.getCompound("Item" + (slot + 1)).getString("Name", "");
            if (!name.isEmpty() && facts.itemId(name).isPresent()) {
                items.add(JavaNbt.compound()
                        .putByte("Slot", slot)
                        .putString("id", name)
                        .putInt("count", 1));
            }
        }
        return JavaNbt.compound().putCompoundList("Items", items).toBytes();
    }

    private byte[] spawner(NbtMap tag) throws JavaProtocolException {
        String entity = tag.getString("EntityIdentifier", "");
        if (entity.isEmpty() || facts.entityTypeId(entity).isEmpty()) {
            return NO_DATA;
        }
        return JavaNbt.compound()
                .putCompound("SpawnData", JavaNbt.compound()
                        .putCompound("entity", JavaNbt.compound().putString("id", entity)))
                .toBytes();
    }

    /**
     * A sign's two faces.
     *
     * <p>This is the one block entity whose whole appearance is its data: the block state gives the
     * post and which way it points, and every character on it comes from here. Bedrock keeps a
     * face's four lines as one newline-separated string, Java keeps four components, and a face with
     * fewer than four lines still needs four entries.
     */
    private static byte[] sign(NbtMap tag) throws JavaProtocolException {
        return JavaNbt.compound()
                .putCompound("front_text", signFace(tag.getCompound("FrontText")))
                .putCompound("back_text", signFace(tag.getCompound("BackText")))
                .putByte("is_waxed", tag.getBoolean("IsWaxed", false) ? 1 : 0)
                .toBytes();
    }

    private static JavaNbt signFace(NbtMap face) throws JavaProtocolException {
        String[] written = wrapSignText(face.getString("Text", ""));
        List<String> messages = new ArrayList<>(SIGN_LINES);
        for (int index = 0; index < SIGN_LINES; index++) {
            messages.add(index < written.length ? written[index] : "");
        }
        return JavaNbt.compound()
                .putStringList("messages", messages)
                .putString("color", SIGN_COLOURS.getOrDefault(
                        face.getInt("SignTextColor", 0) & 0xFFFFFF, "black"))
                .putByte("has_glowing_text", face.getBoolean("IgnoreLighting", false) ? 1 : 0);
    }

    /**
     * The width of one sign line, in font pixels - the face width Bedrock wraps at.
     *
     * <p>Bedrock wraps a sign's text itself when the player never pressed enter; Java draws each
     * stored line as-is and never wraps, so a Bedrock-wrapped line has to be broken here or the
     * Java client shows it as one long line running off the sign.
     */
    private static final int SIGN_LINE_WIDTH_PX = 90;

    /**
     * Splits a sign face's text the way Bedrock lays it out: explicit newlines are hard breaks, and
     * each of those is then word-wrapped at {@link #SIGN_LINE_WIDTH_PX} so a line the player typed
     * without an enter still starts a new row, as it does on Bedrock.
     *
     * <p><b>Formatting survives the wrap.</b> Bedrock keeps one string, so a {@code §} colour or
     * style code stays in force across its automatic line breaks until a {@code §r} or another code
     * changes it. Java draws each sign line as its own component, so a continuation line has to
     * re-open with the codes that were active where the break happened, or the wrapped part loses
     * its colour and style - which is what a one-line red sign wrapping to three looked like.
     */
    static String[] wrapSignText(String text) throws JavaProtocolException {
        Java776Font font = Java776Font.load();
        List<String> lines = new ArrayList<>();
        String carried = "";
        for (String hard : text.split("\n", -1)) {
            String rest = carried + hard;
            while (visibleWidth(rest, font) > SIGN_LINE_WIDTH_PX && rest.length() > 1) {
                int cut = fittingPrefix(rest, font);
                int space = rest.lastIndexOf(' ', cut);
                if (space > 0) {
                    cut = space + 1;
                }
                lines.add(rest.substring(0, cut).stripTrailing());
                rest = activeFormatCodes(rest.substring(0, cut)) + rest.substring(cut).stripLeading();
            }
            lines.add(rest);
            // Bedrock's face is one string, so the codes in force at an explicit newline carry to
            // the next line too - not only across the automatic wraps above. Accumulated over the
            // carried prefix as well, so a colour survives several plain lines in a row.
            carried = activeFormatCodes(carried + hard);
        }
        return lines.toArray(new String[0]);
    }

    /** The width of {@code text} as drawn, ignoring {@code §} formatting codes, which draw nothing. */
    private static int visibleWidth(String text, Java776Font font) {
        int width = 0;
        for (int index = 0; index < text.length(); ) {
            if (text.charAt(index) == '§' && index + 1 < text.length()) {
                index += 2;
                continue;
            }
            int codepoint = text.codePointAt(index);
            width += font.width(new String(Character.toChars(codepoint)), false);
            index += Character.charCount(codepoint);
        }
        return width;
    }

    /** The longest prefix of {@code text} that still fits a sign line, at least one character. */
    private static int fittingPrefix(String text, Java776Font font) {
        int cut = 0;
        int width = 0;
        for (int index = 0; index < text.length(); ) {
            if (text.charAt(index) == '§' && index + 1 < text.length()) {
                cut = index + 2;
                index += 2;
                continue;
            }
            int codepoint = text.codePointAt(index);
            int advance = font.width(new String(Character.toChars(codepoint)), false);
            if (width + advance > SIGN_LINE_WIDTH_PX) {
                break;
            }
            width += advance;
            index += Character.charCount(codepoint);
            cut = index;
        }
        return Math.max(cut, 1);
    }

    /**
     * The {@code §} codes in force at the end of {@code text}: the last colour, plus every style
     * code still set, with {@code §r} clearing all of them - the same state Bedrock's renderer is in
     * at that point, which the next sign line must re-open with.
     */
    private static String activeFormatCodes(String text) {
        StringBuilder active = new StringBuilder();
        char colour = 0;
        for (int index = 0; index + 1 < text.length(); index++) {
            if (text.charAt(index) != '§') {
                continue;
            }
            char code = Character.toLowerCase(text.charAt(index + 1));
            index++;
            if (code == 'r') {
                active.setLength(0);
                colour = 0;
            } else if ((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f')) {
                colour = code;
            } else if (code >= 'k' && code <= 'o') {
                if (active.indexOf("§" + code) < 0) {
                    active.append('§').append(code);
                }
            }
        }
        return (colour == 0 ? "" : "§" + colour) + active;
    }
}
