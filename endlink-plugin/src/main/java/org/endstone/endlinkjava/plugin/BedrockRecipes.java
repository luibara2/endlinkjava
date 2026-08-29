/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.ShapedRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.ShapelessRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.DefaultDescriptor;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.InvalidDescriptor;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemDescriptor;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemDescriptorWithCount;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemTagDescriptor;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * What the backend says can be made, and what a grid full of items makes.
 *
 * <p>A Java client works out nothing about crafting for itself. Its own server matches the grid
 * against a recipe list and sends the answer back as the contents of the result slot, and the client
 * draws whatever arrives there - so a translation that never fills that slot is a grid that makes
 * nothing, whatever is laid out in it. The matching has to happen on this side.
 *
 * <p>The list itself is the backend's, out of {@code CraftingDataPacket} at join. Nothing of Java's
 * own recipe data is used and nothing is written down here: a backend with a plugin that adds a
 * recipe, or takes one away, is answered by its own list. <b>The recipe network id is the reason
 * this class exists at all</b> - a craft is asked for by that number, it is the backend's own
 * numbering, and there is nothing a Java client sends that it could be derived from.
 *
 * <p>Only the crafting table's recipes are kept. Bedrock puts every kind in the one packet and says
 * which block each belongs to in its {@code tag} - a furnace's, a stonecutter's, a smithing table's -
 * and those are windows this side does not draw.
 *
 * <p><b>An ingredient named by a tag is not indexed.</b> Bedrock names some ingredients by an item
 * tag rather than by an item, and nothing on this wire says which items are in one: the item
 * definitions the backend sends carry no tags, and reading Java's tags instead would be asserting
 * that the two editions agree about the membership of a list neither of them sends. Those recipes
 * are counted and their tags named in the log rather than guessed at, because a result slot that
 * offers the wrong item is worse than one that offers none.
 */
final class BedrockRecipes {
    /** A recipe list before the backend has sent one, which makes nothing. */
    static final BedrockRecipes EMPTY = new BedrockRecipes(List.of(), new Counts(), List.of());

    /** The block a recipe is made at, as Bedrock's own {@code tag} names the crafting table. */
    static final String CRAFTING_TABLE = "crafting_table";

    /**
     * The damage value an ingredient uses to mean "any of them".
     *
     * <p>Bedrock's wildcard, and the reason an ingredient's damage cannot simply be compared: a
     * recipe that takes any colour of wool names the wool once with this in its damage.
     */
    private static final int ANY_DAMAGE = 32_767;

    /** The largest grid this matches into, which is a crafting table's. */
    static final int MAX_GRID = 3;

    /** How many distinct ingredient tags the log names before it stops. */
    private static final int MOST_TAGS_NAMED = 12;

    /**
     * One recipe, reduced to what a grid is matched against and what a craft is asked by.
     *
     * <p>{@code width} and {@code height} are zero for a shapeless recipe, which has no shape to
     * fit: its ingredients may stand anywhere in the grid, in any order.
     */
    record Recipe(
            int netId,
            String id,
            int width,
            int height,
            List<ItemDescriptorWithCount> ingredients,
            ItemData result,
            int priority,
            boolean shaped
    ) {
        boolean fitsIn(int gridWidth, int gridHeight) {
            return shaped
                    ? width <= gridWidth && height <= gridHeight
                    : ingredients.size() <= gridWidth * gridHeight;
        }
    }

    /** What arrived and what was made of it, which is the line the log carries. */
    private static final class Counts {
        private int shaped;
        private int shapeless;
        private int otherBlocks;
        private int taggedIngredients;
        private int unknownIngredients;
        private int noResult;
    }

    private final List<Recipe> recipes;
    private final Counts counts;
    private final List<String> tagsSeen;

    private BedrockRecipes(List<Recipe> recipes, Counts counts, List<String> tagsSeen) {
        this.recipes = recipes;
        this.counts = counts;
        this.tagsSeen = tagsSeen;
    }

    /**
     * Reads a backend's recipe list.
     *
     * <p>Every list the packet carries is counted, whether or not anything is made of it, because
     * the failure this guards against is silent: a list that arrives empty and a list that is read
     * and thrown away are the same empty result slot to a player, and neither says anything anywhere
     * unless the number is written down.
     */
    static BedrockRecipes read(CraftingDataPacket packet) {
        Counts counts = new Counts();
        Map<String, Integer> tags = new TreeMap<>();
        List<Recipe> recipes = new ArrayList<>();
        for (ShapedRecipeData shaped : packet.getShapedData()) {
            counts.shaped++;
            index(recipes, counts, tags, shaped.getTag(), shaped.getNetId(), shaped.getId(),
                    shaped.getWidth(), shaped.getHeight(), shaped.getIngredients(),
                    shaped.getResults(), shaped.getPriority(), true);
        }
        for (ShapelessRecipeData shapeless : packet.getShapelessData()) {
            counts.shapeless++;
            index(recipes, counts, tags, shapeless.getTag(), shapeless.getNetId(), shapeless.getId(),
                    0, 0, shapeless.getIngredients(), shapeless.getResults(),
                    shapeless.getPriority(), false);
        }
        // A recipe of lower priority wins, which is the order the backend's own list is graded in,
        // and the net id settles a tie so the same grid always makes the same thing.
        recipes.sort((left, right) -> left.priority() != right.priority()
                ? Integer.compare(left.priority(), right.priority())
                : Integer.compare(left.netId(), right.netId()));
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, Integer> tag : tags.entrySet()) {
            if (names.size() >= MOST_TAGS_NAMED) {
                break;
            }
            names.add(tag.getKey() + " x" + tag.getValue());
        }
        return new BedrockRecipes(List.copyOf(recipes), counts, List.copyOf(names));
    }

    private static void index(
            List<Recipe> recipes,
            Counts counts,
            Map<String, Integer> tags,
            String block,
            int netId,
            String id,
            int width,
            int height,
            List<ItemDescriptorWithCount> ingredients,
            List<ItemData> results,
            int priority,
            boolean shaped
    ) {
        if (!CRAFTING_TABLE.equals(block)) {
            counts.otherBlocks++;
            return;
        }
        if (ingredients == null || ingredients.isEmpty()) {
            counts.unknownIngredients++;
            return;
        }
        if (shaped && (width <= 0 || height <= 0 || width > MAX_GRID || height > MAX_GRID
                || ingredients.size() != width * height)) {
            // A grid this side never draws. A crafting table is the largest one there is.
            counts.otherBlocks++;
            return;
        }
        ItemData result = results == null || results.isEmpty() ? null : results.get(0);
        if (result == null || result.isNull() || result.getDefinition() == null
                || result.getCount() <= 0) {
            counts.noResult++;
            return;
        }
        boolean tagged = false;
        for (ItemDescriptorWithCount ingredient : ingredients) {
            ItemDescriptor descriptor = ingredient == null ? null : ingredient.getDescriptor();
            if (descriptor instanceof ItemTagDescriptor tag) {
                tags.merge(tag.getItemTag(), 1, Integer::sum);
                tagged = true;
                continue;
            }
            if (descriptor instanceof InvalidDescriptor) {
                continue;
            }
            if (!(descriptor instanceof DefaultDescriptor named) || named.getItemId() == null) {
                // A Molang expression, a deferred name, or an item this session's definitions do
                // not carry. None of the three is a name this side can compare a grid against.
                counts.unknownIngredients++;
                return;
            }
        }
        if (tagged) {
            counts.taggedIngredients++;
            return;
        }
        recipes.add(new Recipe(netId, id, width, height, List.copyOf(ingredients), result, priority,
                shaped));
    }

    /** How many crafting-table recipes are matchable, which is what a grid is checked against. */
    int size() {
        return recipes.size();
    }

    /** The recipes as they are held, in the order they are matched in. */
    List<Recipe> recipes() {
        return recipes;
    }

    /** What arrived, in one line, for the log. */
    String summary() {
        StringBuilder text = new StringBuilder()
                .append("read ").append(recipes.size())
                .append(" crafting table recipes from the backend (")
                .append(counts.shaped).append(" shaped and ")
                .append(counts.shapeless).append(" shapeless sent, ")
                .append(counts.otherBlocks).append(" for another block or grid, ")
                .append(counts.taggedIngredients).append(" named an ingredient by tag, ")
                .append(counts.unknownIngredients).append(" named one this side cannot read, ")
                .append(counts.noResult).append(" carried no result)");
        if (!tagsSeen.isEmpty()) {
            text.append("; ingredient tags: ").append(String.join(", ", tagsSeen));
        }
        return text.toString();
    }

    /**
     * What a grid makes, or empty for a grid that makes nothing.
     *
     * <p>The grid is read row by row from its top left corner, {@code null} for an empty square, and
     * holds the backend's own {@link ItemData} rather than a translation of it - the match is
     * against the backend's item ids, which is the only pair of names known to mean the same thing.
     */
    Optional<Recipe> match(ItemData[] grid, int width, int height) {
        if (grid == null || width <= 0 || height <= 0 || grid.length < width * height) {
            return Optional.empty();
        }
        int filled = 0;
        for (int index = 0; index < width * height; index++) {
            if (!isEmpty(grid[index])) {
                filled++;
            }
        }
        if (filled == 0) {
            return Optional.empty();
        }
        for (Recipe recipe : recipes) {
            if (!recipe.fitsIn(width, height)) {
                continue;
            }
            boolean matched = recipe.shaped()
                    ? matchesShaped(recipe, grid, width, height)
                    : recipe.ingredients().size() == filled
                            && matchesShapeless(recipe, grid, width, height);
            if (matched) {
                return Optional.of(recipe);
            }
        }
        return Optional.empty();
    }

    /**
     * A shaped recipe laid anywhere in the grid, and either way round.
     *
     * <p>Both halves are the game's own rule rather than a liberty taken here. A shape smaller than
     * the grid may stand anywhere in it - a stick made in the top two squares of a crafting table is
     * the same stick - and a shape is matched mirrored as well as straight, which is why a recipe
     * drawn the other way round still makes what it makes.
     */
    private static boolean matchesShaped(Recipe recipe, ItemData[] grid, int width, int height) {
        for (int offsetY = 0; offsetY + recipe.height() <= height; offsetY++) {
            for (int offsetX = 0; offsetX + recipe.width() <= width; offsetX++) {
                if (matchesAt(recipe, grid, width, height, offsetX, offsetY, false)
                        || matchesAt(recipe, grid, width, height, offsetX, offsetY, true)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesAt(
            Recipe recipe,
            ItemData[] grid,
            int width,
            int height,
            int offsetX,
            int offsetY,
            boolean mirrored
    ) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int withinX = x - offsetX;
                int withinY = y - offsetY;
                ItemData item = grid[y * width + x];
                if (withinX < 0 || withinY < 0
                        || withinX >= recipe.width() || withinY >= recipe.height()) {
                    // Outside the shape, so it has to be empty: a plank standing beside a finished
                    // shape is an ingredient the recipe never asked for.
                    if (!isEmpty(item)) {
                        return false;
                    }
                    continue;
                }
                int column = mirrored ? recipe.width() - 1 - withinX : withinX;
                if (!matches(recipe.ingredients().get(withinY * recipe.width() + column), item)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * A shapeless recipe, which is every ingredient present once and nothing else in the grid.
     *
     * <p>Paired by search rather than in order: two ingredients may both be satisfied by the same
     * square, and taking the first pairing that fits can leave a later ingredient with nothing left,
     * so a pairing that fails is undone and another tried. Nine squares at the very most.
     */
    private static boolean matchesShapeless(Recipe recipe, ItemData[] grid, int width, int height) {
        List<ItemData> present = new ArrayList<>();
        for (int index = 0; index < width * height; index++) {
            if (!isEmpty(grid[index])) {
                present.add(grid[index]);
            }
        }
        if (present.size() != recipe.ingredients().size()) {
            return false;
        }
        return pair(recipe.ingredients(), 0, present, new boolean[present.size()]);
    }

    private static boolean pair(
            List<ItemDescriptorWithCount> ingredients,
            int index,
            List<ItemData> present,
            boolean[] taken
    ) {
        if (index == ingredients.size()) {
            return true;
        }
        for (int candidate = 0; candidate < present.size(); candidate++) {
            if (taken[candidate] || !matches(ingredients.get(index), present.get(candidate))) {
                continue;
            }
            taken[candidate] = true;
            if (pair(ingredients, index + 1, present, taken)) {
                return true;
            }
            taken[candidate] = false;
        }
        return false;
    }

    /** Whether one square of the grid satisfies one ingredient. */
    private static boolean matches(ItemDescriptorWithCount ingredient, ItemData item) {
        ItemDescriptor descriptor = ingredient == null ? null : ingredient.getDescriptor();
        if (descriptor == null || descriptor instanceof InvalidDescriptor) {
            return isEmpty(item);
        }
        if (!(descriptor instanceof DefaultDescriptor named) || isEmpty(item)) {
            return false;
        }
        ItemDefinition wanted = named.getItemId();
        if (wanted == null || !sameItem(wanted, item.getDefinition())) {
            return false;
        }
        if (named.getAuxValue() != ANY_DAMAGE && named.getAuxValue() != item.getDamage()) {
            return false;
        }
        return item.getCount() >= Math.max(1, ingredient.getCount());
    }

    /**
     * Whether two item definitions name the same item.
     *
     * <p>The identifier decides it wherever both carry one, because it is the item's own name and
     * not a number a session hands out. The runtime id answers the rest: a definition looked up in
     * a registry that has no name for it carries the number alone, and one that carries neither
     * matches nothing.
     */
    private static boolean sameItem(ItemDefinition wanted, ItemDefinition held) {
        if (held == null) {
            return false;
        }
        String wantedName = wanted.getIdentifier();
        String heldName = held.getIdentifier();
        if (wantedName != null && !wantedName.isEmpty() && heldName != null && !heldName.isEmpty()) {
            return wantedName.equals(heldName);
        }
        return wanted.getRuntimeId() != 0 && wanted.getRuntimeId() == held.getRuntimeId();
    }

    private static boolean isEmpty(ItemData item) {
        return item == null || item.isNull() || item.getCount() <= 0 || item.getDefinition() == null;
    }
}
