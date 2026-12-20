/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMapBuilder;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemStack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

final class BedrockStationCraft {
    private static final int STACK = 64;

    record Plan(int recipeNetId, int times, Map<Integer, Integer> spends, ItemData result) {
    }

    private BedrockStationCraft() {
    }

    static Optional<Plan> plan(BedrockContainerWindow window, BedrockStationRecipes recipes,
            Function<ItemData, Optional<ItemStack>> translate, boolean all) {
        BedrockContainerWindow.Combiner combiner = window.combiner();
        if (combiner == null) {
            return Optional.empty();
        }
        return switch (combiner.craft()) {
            case ANVIL -> Optional.empty();
            case GRINDSTONE -> grindstone(window);
            case SMITHING -> smithing(window, recipes, translate);
            case STONECUTTER -> stonecutter(window, recipes, translate, all);
            case TRADE -> trade(window);
            case CARTOGRAPHY -> BedrockMenuCraft.cartography(window);
            case LOOM -> BedrockMenuCraft.loom(window);
        };
    }

    static Plan fitting(Plan plan, int alreadyThere) {
        int perCraft = Math.max(1, plan.result().getCount());
        int times = Math.max(1, Math.min(plan.times(), (STACK - alreadyThere) / perCraft));
        if (times == plan.times()) {
            return plan;
        }
        Map<Integer, Integer> spends = new LinkedHashMap<>();
        plan.spends().forEach((slot, count) -> spends.put(slot, count / plan.times() * times));
        return new Plan(plan.recipeNetId(), times, spends, plan.result());
    }

    private static Optional<Plan> grindstone(BedrockContainerWindow window) {
        ItemData first = window.rawItem(0);
        ItemData second = window.rawItem(1);
        Map<Integer, Integer> spends = new LinkedHashMap<>();
        if (!BedrockTrading.empty(first)) {
            spends.put(0, 1);
        }
        if (!BedrockTrading.empty(second)) {
            spends.put(1, 1);
        }
        if (spends.isEmpty()) {
            return Optional.empty();
        }
        ItemData base = BedrockTrading.empty(first) ? second : first;
        return Optional.of(new Plan(base.getNetId(), 1, spends, disenchanted(base)));
    }

    private static ItemData disenchanted(ItemData item) {
        ItemData.Builder builder = item.toBuilder().count(1).usingNetId(false).netId(0);
        if (item.getTag() != null && item.getTag().containsKey("ench")) {
            NbtMapBuilder tag = item.getTag().toBuilder();
            tag.remove("ench");
            builder.tag(tag.isEmpty() ? null : tag.build());
        }
        return builder.build();
    }

    private static Optional<Plan> smithing(BedrockContainerWindow window, BedrockStationRecipes recipes,
            Function<ItemData, Optional<ItemStack>> translate) {
        ItemData template = window.rawItem(0);
        ItemData base = window.rawItem(1);
        ItemData addition = window.rawItem(2);
        for (BedrockStationRecipes.Smith recipe : recipes.smithing()) {
            if (!recipe.template().matches(template, translate) || !recipe.base().matches(base, translate)
                    || !recipe.addition().matches(addition, translate)) {
                continue;
            }
            ItemData result = recipe.result() == null
                    ? base.toBuilder().count(1).usingNetId(false).netId(0).build()
                    : recipe.result().toBuilder().tag(base.getTag()).damage(base.getDamage()).count(1)
                            .usingNetId(false).netId(0).build();
            Map<Integer, Integer> spends = new LinkedHashMap<>();
            spends.put(0, 1);
            spends.put(1, 1);
            spends.put(2, 1);
            return Optional.of(new Plan(recipe.netId(), 1, spends, result));
        }
        return Optional.empty();
    }

    private static Optional<Plan> stonecutter(BedrockContainerWindow window, BedrockStationRecipes recipes,
            Function<ItemData, Optional<ItemStack>> translate, boolean all) {
        ItemData input = window.rawItem(0);
        String kind = BedrockTrading.empty(input) || input.getDefinition() == null
                ? ""
                : input.getDefinition().getIdentifier() + ':' + input.getDamage();
        window.noteInput(kind);
        if (kind.isEmpty()) {
            return Optional.empty();
        }
        List<BedrockStationRecipes.Cut> cuts = recipes.cutsFor(input, translate);
        int selected = window.selected();
        if (selected < 0 || selected >= cuts.size()) {
            return Optional.empty();
        }
        BedrockStationRecipes.Cut cut = cuts.get(selected);
        int perCraft = Math.max(1, cut.result().getCount());
        int times = all ? Math.max(1, Math.min(input.getCount(), STACK / perCraft)) : 1;
        return Optional.of(new Plan(cut.netId(), times, Map.of(0, times),
                cut.result().toBuilder().usingNetId(false).netId(0).build()));
    }

    private static Optional<Plan> trade(BedrockContainerWindow window) {
        ItemData first = window.rawItem(BedrockTrading.PAYMENT_A);
        ItemData second = window.rawItem(BedrockTrading.PAYMENT_B);
        BedrockTrading.Offer offer = BedrockTrading.matching(
                window.offers().offers(), window.selected(), first, second);
        if (offer == null) {
            return Optional.empty();
        }
        Map<Integer, Integer> spends = new LinkedHashMap<>();
        spends.put(BedrockTrading.PAYMENT_A, offer.buyA().getCount());
        if (offer.buyB() != null) {
            spends.put(BedrockTrading.PAYMENT_B, offer.buyB().getCount());
        }
        return Optional.of(new Plan(offer.netId(), 1, spends,
                offer.sell().toBuilder().usingNetId(false).netId(0).build()));
    }
}
