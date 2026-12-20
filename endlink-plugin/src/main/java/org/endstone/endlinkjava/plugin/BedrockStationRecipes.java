/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.ShapelessRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.SmithingTransformRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.SmithingTrimRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.DefaultDescriptor;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemDescriptor;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemDescriptorWithCount;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemTagDescriptor;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemStack;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.StonecutterEntry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.Function;

record BedrockStationRecipes(List<Cut> cuts, List<Smith> smithing) {
    static final BedrockStationRecipes NONE = new BedrockStationRecipes(List.of(), List.of());

    private static final String STONECUTTER = "stonecutter";
    private static final int ANY_DAMAGE = 32_767;

    record Cost(ItemDefinition item, int damage, int[] javaItemIds) {
        boolean matches(ItemData held, Function<ItemData, Optional<ItemStack>> translate) {
            if (BedrockTrading.empty(held) || held.getDefinition() == null) {
                return false;
            }
            if (item != null) {
                return item.getIdentifier().equals(held.getDefinition().getIdentifier())
                        && (damage == ANY_DAMAGE || damage < 0 || damage == held.getDamage());
            }
            return translate.apply(held)
                    .map(stack -> Arrays.binarySearch(javaItemIds, stack.itemId()) >= 0)
                    .orElse(false);
        }

        int[] javaIds(Function<ItemData, Optional<ItemStack>> translate) {
            if (item == null) {
                return javaItemIds;
            }
            ItemData named = ItemData.builder()
                    .definition(item)
                    .damage(damage == ANY_DAMAGE || damage < 0 ? 0 : damage)
                    .count(1)
                    .build();
            return translate.apply(named).map(stack -> new int[] {stack.itemId()}).orElse(new int[0]);
        }
    }

    record Cut(int netId, Cost input, ItemData result) {
    }

    record Smith(int netId, Cost template, Cost base, Cost addition, ItemData result) {
    }

    static BedrockStationRecipes read(CraftingDataPacket packet, BedrockRecipes.JavaItemTags tags) {
        List<Cut> cuts = new ArrayList<>();
        for (ShapelessRecipeData data : packet.getShapelessData()) {
            if (!STONECUTTER.equals(data.getTag()) || data.getIngredients().size() != 1
                    || data.getResults().isEmpty()) {
                continue;
            }
            Cost input = cost(data.getIngredients().get(0), tags);
            ItemData result = data.getResults().get(0);
            if (input != null && result.getDefinition() != null) {
                cuts.add(new Cut(data.getNetId(), input, result));
            }
        }
        cuts.sort(Comparator.comparingInt(Cut::netId));
        List<Smith> smithing = new ArrayList<>();
        for (SmithingTransformRecipeData data : packet.getSmithingTransformData()) {
            add(smithing, data.getNetId(), cost(data.getTemplate(), tags), cost(data.getBase(), tags),
                    cost(data.getAddition(), tags), data.getResult());
        }
        for (SmithingTrimRecipeData data : packet.getSmithingTrimData()) {
            add(smithing, data.getNetId(), cost(data.getTemplate(), tags), cost(data.getBase(), tags),
                    cost(data.getAddition(), tags), null);
        }
        return new BedrockStationRecipes(List.copyOf(cuts), List.copyOf(smithing));
    }

    private static void add(
            List<Smith> into, int netId, Cost template, Cost base, Cost addition, ItemData result) {
        if (template != null && base != null && addition != null) {
            into.add(new Smith(netId, template, base, addition, result));
        }
    }

    private static Cost cost(ItemDescriptorWithCount counted, BedrockRecipes.JavaItemTags tags) {
        ItemDescriptor descriptor = counted == null ? null : counted.getDescriptor();
        if (descriptor instanceof ItemTagDescriptor tag) {
            return tags.members(tag.getItemTag()).map(members -> {
                int[] sorted = members.clone();
                Arrays.sort(sorted);
                return new Cost(null, 0, sorted);
            }).orElse(null);
        }
        if (descriptor instanceof DefaultDescriptor named && named.getItemId() != null) {
            return new Cost(named.getItemId(), named.getAuxValue(), null);
        }
        return null;
    }

    private Optional<StonecutterEntry> entry(Cut cut, Function<ItemData, Optional<ItemStack>> translate) {
        int[] input = cut.input().javaIds(translate);
        Optional<ItemStack> result = translate.apply(cut.result());
        return input.length == 0 || result.isEmpty()
                ? Optional.empty()
                : Optional.of(new StonecutterEntry(input, result.get()));
    }

    List<StonecutterEntry> entries(Function<ItemData, Optional<ItemStack>> translate) {
        List<StonecutterEntry> entries = new ArrayList<>(cuts.size());
        for (Cut cut : cuts) {
            entry(cut, translate).ifPresent(entries::add);
        }
        return entries;
    }

    List<Cut> cutsFor(ItemData input, Function<ItemData, Optional<ItemStack>> translate) {
        List<Cut> matching = new ArrayList<>();
        for (Cut cut : cuts) {
            if (cut.input().matches(input, translate) && entry(cut, translate).isPresent()) {
                matching.add(cut);
            }
        }
        return matching;
    }

    Map<String, int[]> propertySets(Function<ItemData, Optional<ItemStack>> translate) {
        TreeSet<Integer> templates = new TreeSet<>();
        TreeSet<Integer> bases = new TreeSet<>();
        TreeSet<Integer> additions = new TreeSet<>();
        for (Smith recipe : smithing) {
            collect(templates, recipe.template(), translate);
            collect(bases, recipe.base(), translate);
            collect(additions, recipe.addition(), translate);
        }
        Map<String, int[]> sets = new LinkedHashMap<>();
        sets.put("minecraft:smithing_template", toArray(templates));
        sets.put("minecraft:smithing_base", toArray(bases));
        sets.put("minecraft:smithing_addition", toArray(additions));
        return sets;
    }

    private static void collect(
            TreeSet<Integer> into, Cost cost, Function<ItemData, Optional<ItemStack>> translate) {
        for (int id : cost.javaIds(translate)) {
            into.add(id);
        }
    }

    private static int[] toArray(TreeSet<Integer> ids) {
        return ids.stream().mapToInt(Integer::intValue).toArray();
    }
}
