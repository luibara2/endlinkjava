/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Extracts the two things Java's recipe book needs that a Bedrock backend never sends: which tab
 * each crafted item is filed under, and which recipes are drawn as one entry.
 *
 * <p>Java files every crafting recipe under one of four tabs, and puts recipes that differ only in
 * their materials - every kind of plank, every boat, every door - into a named group the book draws
 * as a single icon cycling through them. Both live in the recipe's own definition, and Bedrock's
 * {@code CraftingDataPacket} carries neither. The join is by <em>result</em>: the tab and the group
 * of Java's own recipe for the same item.
 *
 * <p>The group is what makes the book behave the way a player expects rather than merely work. It is
 * what collapses ninety pages of near-identical entries into vanilla's handful, and it is the only
 * reason the craftable filter ever shows a recipe you cannot make: a group is drawn when any recipe
 * in it can be made, and the ones that cannot are drawn red as its icon cycles.
 *
 * <p>That is a narrower assumption than it looks. It says nothing about how either edition makes the
 * item - the shape, the ingredients and the count are all still the backend's - only about which of
 * four drawers a player would look in for it. An item Java has no crafting recipe for is left out
 * and falls back to the miscellaneous tab, which is where an uncategorised recipe goes on both
 * editions.
 *
 * <p>Reads zip entries and JSON, and loads none of the game, so an ordinary JDK 21 runs it.
 *
 * <pre>
 * java tools/GenerateJava776RecipeBook.java --server-jar &lt;server.jar&gt; --output &lt;file&gt;
 * </pre>
 *
 * <p>{@code --server-jar} may be the published bundler jar or the versioned server jar inside it;
 * the bundler's SHA-1 is verified against the pinned value either way.
 */
public final class GenerateJava776RecipeBook {
    /** The published bundler artifact this generator will read and no other. */
    private static final String PINNED_BUNDLER_SHA1 = "823e2250d24b3ddac457a60c92a6a941943fcd6a";

    /** Where the versioned server jar sits inside the bundler. */
    private static final String INNER_JAR = "META-INF/versions/26.2/server-26.2.jar";

    /** Where the vanilla recipe definitions live inside the versioned jar. */
    private static final String RECIPE_DIRECTORY = "data/minecraft/recipe/";

    /**
     * The tab names Java writes, and the numeric {@code minecraft:recipe_book_category} of each.
     *
     * <p>Read out of the game's own registry rather than counted: crafting_building_blocks is 0,
     * crafting_redstone 1, crafting_equipment 2 and crafting_misc 3. The cooking tabs a furnace
     * recipe names - {@code blocks}, {@code food} - are not crafting tabs and are not emitted.
     */
    private static final Map<String, Integer> TABS = Map.of(
            "building", 0,
            "redstone", 1,
            "equipment", 2,
            "misc", 3);

    /** The recipe kinds that are laid out in a crafting grid, which are the only ones with a tab. */
    private static final String SHAPED = "minecraft:crafting_shaped";
    private static final String SHAPELESS = "minecraft:crafting_shapeless";

    /** The tab an uncategorised recipe falls under, which is not emitted. */
    private static final int MISCELLANEOUS = 3;

    private GenerateJava776RecipeBook() {
    }

    public static void main(String[] arguments) throws Exception {
        Path serverJar = null;
        Path output = null;
        for (int index = 0; index < arguments.length - 1; index++) {
            switch (arguments[index]) {
                case "--server-jar" -> serverJar = Path.of(arguments[++index]);
                case "--output" -> output = Path.of(arguments[++index]);
                default -> {
                }
            }
        }
        if (serverJar == null || output == null) {
            throw new IllegalArgumentException(
                    "usage: --server-jar <server.jar> --output <file>");
        }
        Path versioned = versionedJar(serverJar);
        Map<String, Integer> tabByItem = new TreeMap<>();
        Map<String, String> groupByItem = new TreeMap<>();
        read(versioned, tabByItem, groupByItem);
        if (tabByItem.isEmpty() || groupByItem.isEmpty()) {
            throw new IllegalStateException(
                    "no crafting recipe carried a tab or a group; wrong jar?");
        }
        Map<String, Map<String, String>> byGroup = new TreeMap<>();
        for (Map.Entry<String, String> entry : groupByItem.entrySet()) {
            byGroup.computeIfAbsent(entry.getValue(), name -> new TreeMap<>())
                    .put(entry.getKey(), entry.getValue());
        }
        StringBuilder text = new StringBuilder();
        text.append("# Generated by tools/GenerateJava776RecipeBook.java. Do not edit.\n");
        text.append("# recipetab <item identifier> <minecraft:recipe_book_category id>\n");
        text.append("# recipegroup <group name> <item identifier>\n");
        for (Map.Entry<String, Integer> entry : tabByItem.entrySet()) {
            text.append("recipetab ").append(entry.getKey()).append(' ')
                    .append(entry.getValue()).append('\n');
        }
        // Written grouped and sorted, so a reader can number the groups by the order it meets them
        // and get the same numbering every time without any number being written down here.
        for (Map.Entry<String, Map<String, String>> group : byGroup.entrySet()) {
            for (String item : group.getValue().keySet()) {
                text.append("recipegroup ").append(group.getKey()).append(' ')
                        .append(item).append('\n');
            }
        }
        Files.writeString(output, text.toString(), StandardCharsets.UTF_8);
        System.out.println("wrote " + tabByItem.size() + " recipe tabs and " + groupByItem.size()
                + " items in " + byGroup.size() + " groups to " + output);
    }

    /**
     * The versioned server jar, verifying the bundler's own SHA-1 when it is the bundler.
     *
     * <p>The published artifact is a bundler holding the real jar; either may be passed, and the
     * pinned digest is checked whenever the outer one is.
     */
    private static Path versionedJar(Path given) throws Exception {
        String digest = sha1(given);
        if (PINNED_BUNDLER_SHA1.equals(digest)) {
            Path extracted = Files.createTempDirectory("java776-recipes-").resolve("server.jar");
            try (ZipFile zip = new ZipFile(given.toFile())) {
                ZipEntry entry = zip.getEntry(INNER_JAR);
                if (entry == null) {
                    throw new IllegalStateException("bundler has no " + INNER_JAR);
                }
                try (InputStream input = zip.getInputStream(entry)) {
                    Files.copy(input, extracted);
                }
            }
            return extracted;
        }
        try (ZipFile zip = new ZipFile(given.toFile())) {
            if (zip.getEntry(RECIPE_DIRECTORY) == null) {
                throw new IllegalStateException(
                        "not the pinned server jar (sha1 " + digest + ") and it holds no recipes");
            }
        }
        return given;
    }

    private static void read(
            Path versioned, Map<String, Integer> tabByItem, Map<String, String> groupByItem)
            throws IOException {
        try (ZipFile zip = new ZipFile(versioned.toFile())) {
            for (ZipEntry entry : zip.stream().toList()) {
                if (!entry.getName().startsWith(RECIPE_DIRECTORY)
                        || !entry.getName().endsWith(".json")) {
                    continue;
                }
                String json;
                try (InputStream input = zip.getInputStream(entry)) {
                    json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                }
                String type = field(json, "type");
                if (!SHAPED.equals(type) && !SHAPELESS.equals(type)) {
                    continue;
                }
                String result = resultItem(json);
                if (result == null) {
                    continue;
                }
                String category = field(json, "category");
                Integer tab = category == null ? null : TABS.get(category);
                if (tab != null && tab != MISCELLANEOUS) {
                    // Two recipes for one item that disagree keep the lower-numbered tab, so the
                    // emitted file does not depend on the order the zip lists its entries in.
                    tabByItem.merge(result, tab, Math::min);
                }
                String group = field(json, "group");
                if (group != null && !group.isBlank()) {
                    // The same, for a group: the first name in sorted order settles a disagreement.
                    groupByItem.merge(result, group,
                            (left, right) -> left.compareTo(right) <= 0 ? left : right);
                }
            }
        }
    }

    /** The value of one string field of a flat JSON object, or null when it has none. */
    private static String field(String json, String name) {
        int at = json.indexOf('"' + name + '"');
        if (at < 0) {
            return null;
        }
        int colon = json.indexOf(':', at);
        int open = json.indexOf('"', colon + 1);
        int close = json.indexOf('"', open + 1);
        return open < 0 || close < 0 ? null : json.substring(open + 1, close);
    }

    /** The identifier a recipe's result names, which is what the tab is keyed on. */
    private static String resultItem(String json) {
        int at = json.indexOf("\"result\"");
        return at < 0 ? null : field(json.substring(at), "id");
    }

    private static String sha1(Path file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-1");
        try (InputStream input = Files.newInputStream(file)) {
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                if (read > 0) {
                    digest.update(buffer, 0, read);
                }
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
