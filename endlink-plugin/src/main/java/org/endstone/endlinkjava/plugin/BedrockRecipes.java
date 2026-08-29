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
import java.util.Arrays;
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
 * <p><b>An ingredient named by a tag is answered by Java's tag of the same name.</b> Bedrock names
 * some ingredients by an item tag and nothing on this wire says what is in one - the item
 * definitions the backend sends carry no tags, and the backend's own data ships no membership
 * either - while sixty-six of this backend's recipes name one, among them the stick, every wooden
 * tool, the crafting table and the chest. So the tag is resolved through the generated Java catalog,
 * which carries every vanilla tag flattened to numeric item ids.
 *
 * <p>That is an assumption and it is worth naming: it says the two editions agree about the
 * membership of a list neither of them sends. It is the same assumption the item translation
 * already rests on one item at a time, applied to a set - and it is bounded on both sides. A tag
 * whose name Java does not carry is left unresolved, counted and named in the log rather than
 * guessed at; and the backend validates every craft, so a membership that really does differ costs
 * a refused request that is undone and resent, not an item made out of nothing.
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

    /**
     * Where the membership of an item tag comes from.
     *
     * <p>{@code Java776Facts::itemTagMembers} at runtime. It is passed in rather than reached for so
     * that what a grid matches can be decided without loading the generated catalog.
     */
    @FunctionalInterface
    interface JavaItemTags {
        /** The Java item ids one item tag holds, or empty when there is no tag of that name. */
        Optional<int[]> members(String tagId);
    }

    /**
     * One square of a recipe: what may stand in it, and how many of it.
     *
     * <p>Two ways of naming what may stand there and they are exclusive. An ingredient named by an
     * item carries the backend's own {@link ItemDefinition} and the damage value that goes with it;
     * one named by a tag carries the Java item ids of everything in that tag, sorted, because a tag
     * is the one case where the Bedrock name alone does not decide it. An ingredient that is neither
     * is a square the recipe wants empty.
     */
    record Ingredient(ItemDefinition item, int damage, int[] javaItemIds, int count) {
        /** A square the shape leaves empty. */
        static final Ingredient NONE = new Ingredient(null, 0, null, 0);

        boolean wantsNothing() {
            return item == null && javaItemIds == null;
        }

        /**
         * The ingredient as one item, for translating the name it is drawn under.
         *
         * <p>Only meaningful for an ingredient named by an item. The wildcard damage becomes zero:
         * it means the recipe takes any of them, and the book has to draw one of them rather than a
         * value no item really has.
         */
        ItemData asItem() {
            return item == null
                    ? null
                    : ItemData.builder()
                            .definition(item)
                            .damage(damage == ANY_DAMAGE ? 0 : damage)
                            .count(1)
                            .build();
        }
    }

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
            List<Ingredient> ingredients,
            ItemData result,
            int priority,
            boolean shaped
    ) {
        boolean fitsIn(int gridWidth, int gridHeight) {
            return shaped
                    ? width <= gridWidth && height <= gridHeight
                    : ingredients.size() <= gridWidth * gridHeight;
        }

        /**
         * Whether one item satisfies one square of this recipe.
         *
         * <p>What the recipe book needs when it lays a recipe out: the grid is being filled from the
         * pack rather than matched against, so the question runs the other way round - not "does
         * this grid make something" but "will this stack do for that square".
         */
        boolean satisfies(int square, ItemData item, int javaItemId) {
            return square >= 0 && square < ingredients.size()
                    && matches(ingredients.get(square), item, javaItemId);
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
    static BedrockRecipes read(CraftingDataPacket packet, JavaItemTags tags) {
        Counts counts = new Counts();
        Map<String, Integer> unresolved = new TreeMap<>();
        List<Recipe> recipes = new ArrayList<>();
        for (ShapedRecipeData shaped : packet.getShapedData()) {
            counts.shaped++;
            index(recipes, counts, tags, unresolved, shaped.getTag(), shaped.getNetId(),
                    shaped.getId(), shaped.getWidth(), shaped.getHeight(), shaped.getIngredients(),
                    shaped.getResults(), shaped.getPriority(), true);
        }
        for (ShapelessRecipeData shapeless : packet.getShapelessData()) {
            counts.shapeless++;
            index(recipes, counts, tags, unresolved, shapeless.getTag(), shapeless.getNetId(),
                    shapeless.getId(), 0, 0, shapeless.getIngredients(), shapeless.getResults(),
                    shapeless.getPriority(), false);
        }
        // A recipe of lower priority wins, which is the order the backend's own list is graded in,
        // and the net id settles a tie so the same grid always makes the same thing.
        recipes.sort((left, right) -> left.priority() != right.priority()
                ? Integer.compare(left.priority(), right.priority())
                : Integer.compare(left.netId(), right.netId()));
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, Integer> tag : unresolved.entrySet()) {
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
            JavaItemTags tags,
            Map<String, Integer> unresolved,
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
        List<Ingredient> squares = new ArrayList<>(ingredients.size());
        boolean tagged = false;
        for (ItemDescriptorWithCount ingredient : ingredients) {
            ItemDescriptor descriptor = ingredient == null ? null : ingredient.getDescriptor();
            int count = ingredient == null ? 0 : ingredient.getCount();
            if (descriptor instanceof ItemTagDescriptor tag) {
                Optional<int[]> members = tags.members(tag.getItemTag());
                if (members.isEmpty()) {
                    // A tag Java has no list of. Counted and named rather than treated as matching
                    // nothing in silence, because the whole recipe goes with it.
                    unresolved.merge(tag.getItemTag(), 1, Integer::sum);
                    tagged = true;
                    continue;
                }
                int[] javaItemIds = members.get();
                Arrays.sort(javaItemIds);
                squares.add(new Ingredient(null, 0, javaItemIds, count));
                continue;
            }
            if (descriptor instanceof InvalidDescriptor) {
                squares.add(Ingredient.NONE);
                continue;
            }
            if (!(descriptor instanceof DefaultDescriptor named) || named.getItemId() == null) {
                // A Molang expression, a deferred name, or an item this session's definitions do
                // not carry. None of the three is a name this side can compare a grid against.
                counts.unknownIngredients++;
                return;
            }
            squares.add(new Ingredient(named.getItemId(), named.getAuxValue(), null, count));
        }
        if (tagged) {
            counts.taggedIngredients++;
            return;
        }
        recipes.add(new Recipe(netId, id, width, height, List.copyOf(squares), result, priority,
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
                .append(counts.taggedIngredients)
                .append(" named an ingredient by a tag with no membership here, ")
                .append(counts.unknownIngredients).append(" named one this side cannot read, ")
                .append(counts.noResult).append(" carried no result)");
        if (!tagsSeen.isEmpty()) {
            text.append("; unresolved ingredient tags: ").append(String.join(", ", tagsSeen));
        }
        return text.toString();
    }

    /**
     * What a grid makes, or empty for a grid that makes nothing.
     *
     * <p>The grid is read row by row from its top left corner, {@code null} for an empty square, and
     * holds the backend's own {@link ItemData} rather than a translation of it - an ingredient named
     * by an item is matched against the backend's own item ids, which is the only pair of names
     * known to mean the same thing.
     *
     * <p>{@code javaItemIds} is what each square is drawn as on the Java side, in the same order,
     * and is only read for an ingredient named by a tag: a tag's membership is a list of Java item
     * ids, so that is the side the comparison has to happen on. A square Java has no item for
     * carries {@link #NO_JAVA_ITEM} and satisfies no tag.
     */
    Optional<Recipe> match(ItemData[] grid, int[] javaItemIds, int width, int height) {
        if (grid == null || javaItemIds == null || width <= 0 || height <= 0
                || grid.length < width * height || javaItemIds.length < width * height) {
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
                    ? matchesShaped(recipe, grid, javaItemIds, width, height)
                    : recipe.ingredients().size() == filled
                            && matchesShapeless(recipe, grid, javaItemIds, width, height);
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
    private static boolean matchesShaped(
            Recipe recipe, ItemData[] grid, int[] javaItemIds, int width, int height) {
        for (int offsetY = 0; offsetY + recipe.height() <= height; offsetY++) {
            for (int offsetX = 0; offsetX + recipe.width() <= width; offsetX++) {
                if (matchesAt(recipe, grid, javaItemIds, width, height, offsetX, offsetY, false)
                        || matchesAt(recipe, grid, javaItemIds, width, height, offsetX, offsetY,
                                true)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesAt(
            Recipe recipe,
            ItemData[] grid,
            int[] javaItemIds,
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
                if (!matches(recipe.ingredients().get(withinY * recipe.width() + column), item,
                        javaItemIds[y * width + x])) {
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
    private static boolean matchesShapeless(
            Recipe recipe, ItemData[] grid, int[] javaItemIds, int width, int height) {
        List<ItemData> present = new ArrayList<>();
        List<Integer> presentJavaIds = new ArrayList<>();
        for (int index = 0; index < width * height; index++) {
            if (!isEmpty(grid[index])) {
                present.add(grid[index]);
                presentJavaIds.add(javaItemIds[index]);
            }
        }
        if (present.size() != recipe.ingredients().size()) {
            return false;
        }
        return pair(recipe.ingredients(), 0, present, presentJavaIds, new boolean[present.size()]);
    }

    private static boolean pair(
            List<Ingredient> ingredients,
            int index,
            List<ItemData> present,
            List<Integer> presentJavaIds,
            boolean[] taken
    ) {
        if (index == ingredients.size()) {
            return true;
        }
        for (int candidate = 0; candidate < present.size(); candidate++) {
            if (taken[candidate] || !matches(ingredients.get(index), present.get(candidate),
                    presentJavaIds.get(candidate))) {
                continue;
            }
            taken[candidate] = true;
            if (pair(ingredients, index + 1, present, presentJavaIds, taken)) {
                return true;
            }
            taken[candidate] = false;
        }
        return false;
    }

    /** Whether one square of the grid satisfies one ingredient. */
    private static boolean matches(Ingredient ingredient, ItemData item, int javaItemId) {
        if (ingredient == null || ingredient.wantsNothing()) {
            return isEmpty(item);
        }
        if (isEmpty(item) || item.getCount() < Math.max(1, ingredient.count())) {
            return false;
        }
        if (ingredient.javaItemIds() != null) {
            return javaItemId != NO_JAVA_ITEM
                    && Arrays.binarySearch(ingredient.javaItemIds(), javaItemId) >= 0;
        }
        return sameItem(ingredient.item(), item.getDefinition())
                && (ingredient.damage() == ANY_DAMAGE || ingredient.damage() == item.getDamage());
    }

    /** What a square Java has no item for is named by, which satisfies no tag. */
    static final int NO_JAVA_ITEM = -1;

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
