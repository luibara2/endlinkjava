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
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemDescriptor;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemDescriptorWithCount;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which colour each of Bedrock's sixteen banners is, worked out from the backend's own recipes.
 *
 * <p>Bedrock never flattened the banner: there is one {@code minecraft:banner} and the colour is the
 * aux value beside the count, where Java has sixteen items with the colour in the name. Every other
 * item of that shape - the bed above all - is answered in {@link BedrockItemNames} by a list of the
 * sixteen colours indexed by that value, because the two editions number the dyes the same way.
 *
 * <p><b>The banner is not numbered that way, and a list written from memory would be wrong for
 * fifteen of the sixteen.</b> So it is not written down at all. The backend states the pairing
 * itself, in the recipe list it sends at join: a banner is six wool and a stick, sixteen times over,
 * and each of those recipes names a coloured wool on one side and a banner of one aux value on the
 * other. Reading them off is the derivation, and it is the backend's own answer rather than an
 * assumption about it - a backend that renumbered them, or that has no banner recipe at all, is
 * answered correctly either way.
 *
 * <p>The wool is the colour because Bedrock's ingredient carries it in the item's <em>name</em>:
 * {@code minecraft:red_wool}. A backend that still names the wool {@code minecraft:wool} with the
 * colour in its aux value is read too, through the dye numbering that item really does follow.
 *
 * <p>What is deliberately not derived is anything else of the same shape. A pairing is only taken
 * from a recipe whose result is a banner and one of whose ingredients is a wool, so a backend's own
 * recipe for something else cannot teach this the wrong thing.
 */
final class BedrockBannerColours {
    /** Bedrock's one banner item, whose aux value this is about. */
    private static final String BEDROCK_BANNER = "minecraft:banner";
    /** The flattened wool, whose name carries its colour. */
    private static final String WOOL_SUFFIX = "_wool";
    /** The unflattened one, whose aux value carries it instead. */
    private static final String BEDROCK_WOOL = "minecraft:wool";
    /** The namespace both editions put their own items in. */
    private static final String VANILLA = "minecraft:";

    /** How many banners there are to find, which is also how many colours there are. */
    static final int COLOURS = 16;

    /** Nothing derived, which is what a backend that sends no banner recipe leaves behind. */
    static final BedrockBannerColours NONE = new BedrockBannerColours(Map.of());

    /** Bedrock aux value to the Java banner it means. */
    private final Map<Integer, String> javaNameByAux;

    private BedrockBannerColours(Map<Integer, String> javaNameByAux) {
        this.javaNameByAux = javaNameByAux;
    }

    /**
     * Read the pairing out of a backend's recipe list.
     *
     * <p>Both grids are looked at. Vanilla's banner is shaped, but a backend is free to state it
     * either way and the derivation does not depend on which.
     */
    static BedrockBannerColours read(CraftingDataPacket packet) {
        if (packet == null) {
            return NONE;
        }
        Map<Integer, String> found = new LinkedHashMap<>();
        for (ShapedRecipeData shaped : packet.getShapedData()) {
            pair(found, shaped.getIngredients(), shaped.getResults());
        }
        for (ShapelessRecipeData shapeless : packet.getShapelessData()) {
            pair(found, shapeless.getIngredients(), shapeless.getResults());
        }
        return found.isEmpty() ? NONE : new BedrockBannerColours(Map.copyOf(found));
    }

    private static void pair(Map<Integer, String> found,
            List<ItemDescriptorWithCount> ingredients, List<ItemData> results) {
        if (ingredients == null || ingredients.isEmpty() || results == null || results.size() != 1) {
            return;
        }
        ItemData result = results.get(0);
        if (result == null || result.isNull() || result.getDefinition() == null) {
            return;
        }
        if (!BEDROCK_BANNER.equals(result.getDefinition().getIdentifier())) {
            return;
        }
        int aux = result.getDamage();
        if (aux < 0 || aux >= COLOURS) {
            // An aux value outside the sixteen is not one of the base colours. The illager banner
            // is the one that lives outside them, and it is not something a player dyes.
            return;
        }
        String colour = null;
        for (ItemDescriptorWithCount ingredient : ingredients) {
            String named = colourOf(ingredient);
            if (named == null) {
                continue;
            }
            if (colour != null && !colour.equals(named)) {
                // Two different wools in one recipe is not the banner recipe, whatever else it is.
                return;
            }
            colour = named;
        }
        if (colour == null) {
            return;
        }
        // First statement wins, so a backend that says the same thing twice is not read twice, and
        // one that contradicts itself is read as it first spoke rather than as it last did.
        found.putIfAbsent(aux, VANILLA + colour + "_banner");
    }

    /** The colour of the wool an ingredient names, or null when it does not name a wool at all. */
    private static String colourOf(ItemDescriptorWithCount ingredient) {
        ItemDescriptor descriptor = ingredient == null ? null : ingredient.getDescriptor();
        if (!(descriptor instanceof DefaultDescriptor named)) {
            return null;
        }
        ItemDefinition definition = named.getItemId();
        String identifier = definition == null ? null : definition.getIdentifier();
        if (identifier == null) {
            return null;
        }
        if (BEDROCK_WOOL.equals(identifier)) {
            return BedrockItemNames.colourName(named.getAuxValue());
        }
        if (!identifier.startsWith(VANILLA) || !identifier.endsWith(WOOL_SUFFIX)) {
            return null;
        }
        String colour = identifier.substring(VANILLA.length(),
                identifier.length() - WOOL_SUFFIX.length());
        return BedrockItemNames.isColourName(colour) ? colour : null;
    }

    /**
     * The Java banner one Bedrock item means, or null for anything that is not a banner this side
     * was told the colour of.
     */
    String javaName(String backendIdentifier, int aux) {
        return BEDROCK_BANNER.equals(backendIdentifier) ? javaNameByAux.get(aux) : null;
    }

    /** How many of the sixteen the backend stated. */
    int size() {
        return javaNameByAux.size();
    }

    /** What was derived, in one line for the log. */
    String summary() {
        if (javaNameByAux.isEmpty()) {
            return "the backend named no banner colour, so a banner is drawn by its own name alone";
        }
        return "derived " + javaNameByAux.size() + " of " + COLOURS
                + " banner colours from the backend's own recipes";
    }
}
