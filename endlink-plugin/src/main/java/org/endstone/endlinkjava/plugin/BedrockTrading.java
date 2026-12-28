/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.endstone.endlinkjava.protocol.latest.Java776Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Objects;

final class BedrockTrading {
    static final int PAYMENT_A = 0;
    static final int PAYMENT_B = 1;
    static final int RESULT = 2;

    private static final int MENU_SLOTS = 3;
    private static final int STACK = 64;
    private static final int ANY_DAMAGE = 32_767;

    record Offer(ItemData buyA, ItemData buyB, ItemData sell, int netId, int uses, int maxUses,
            int experience, int tier) {
        boolean exhausted() {
            return uses >= maxUses;
        }
    }

    record Offers(List<Offer> offers, int level, int experience, boolean wandering) {
        static final Offers NONE = new Offers(List.of(), 1, 0, false);
    }

    private volatile Map<String, ItemDefinition> items = Map.of();

    void learn(List<ItemDefinition> definitions) {
        if (definitions == null || definitions.isEmpty()) {
            return;
        }
        Map<String, ItemDefinition> byName = new HashMap<>(items);
        for (ItemDefinition definition : definitions) {
            byName.put(definition.getIdentifier(), definition);
        }
        items = byName;
    }

    Optional<ItemDefinition> definition(String name) {
        return Optional.ofNullable(items.get(name));
    }

    Offers read(NbtMap data, int tradeTier, boolean wandering) {
        if (data == null) {
            return Offers.NONE;
        }
        List<Offer> offers = new ArrayList<>();
        if (data.get("Recipes") instanceof List<?> recipes) {
            for (Object entry : recipes) {
                if (!(entry instanceof NbtMap recipe)) {
                    continue;
                }
                int tier = number(recipe, "tier", 0);
                if (!wandering && tier > tradeTier) {
                    continue;
                }
                ItemData buyA = item(recipe, "buyA", number(recipe, "buyCountA", 0));
                ItemData buyB = item(recipe, "buyB", number(recipe, "buyCountB", 0));
                ItemData sell = item(recipe, "sell", 0);
                if (buyA == null || sell == null) {
                    continue;
                }
                offers.add(new Offer(buyA, buyB, sell, number(recipe, "netId", 0),
                        number(recipe, "uses", 0), number(recipe, "maxUses", 0),
                        number(recipe, "traderExp", 0), tier));
            }
        }
        int experience = 0;
        if (data.get("TierExpRequirements") instanceof List<?> tiers) {
            for (Object entry : tiers) {
                if (entry instanceof NbtMap requirement) {
                    experience = number(requirement, Integer.toString(tradeTier), experience);
                }
            }
        }
        return new Offers(List.copyOf(offers), Math.max(1, Math.min(5, tradeTier + 1)), experience,
                wandering);
    }

    ItemData stored(NbtMap stack) {
        return item(NbtMap.builder().putCompound("item", stack).build(), "item", 0);
    }

    private ItemData item(NbtMap recipe, String key, int count) {
        if (!(recipe.get(key) instanceof NbtMap stack) || !(stack.get("Name") instanceof String name)) {
            return null;
        }
        ItemDefinition definition = items.get(name);
        int amount = count > 0 ? count : number(stack, "Count", 0);
        if (definition == null || "minecraft:air".equals(name) || amount <= 0) {
            return null;
        }
        return ItemData.builder()
                .definition(definition)
                .damage(number(stack, "Damage", 0))
                .count(amount)
                .tag(stack.get("tag") instanceof NbtMap tag ? tag : null)
                .build();
    }

    private static int number(NbtMap map, String key, int fallback) {
        return map.get(key) instanceof Number number ? number.intValue() : fallback;
    }

    static Java776Text title(String displayName) {
        String name = displayName == null ? "" : displayName;
        if (name.startsWith("entity.villager.")) {
            return Java776Text.translatable("entity.minecraft.villager." + name.substring(16), List.of());
        }
        if (name.startsWith("entity.wandering_trader")) {
            return Java776Text.translatable("entity.minecraft.wandering_trader", List.of());
        }
        return BedrockChatText.convert(name, null);
    }

    static boolean pays(ItemData held, ItemData wanted) {
        if (wanted == null) {
            return empty(held);
        }
        return !empty(held) && sameKind(held, wanted) && held.getCount() >= wanted.getCount();
    }

    private static boolean sameKind(ItemData held, ItemData wanted) {
        return held.getDefinition() != null
                && held.getDefinition().getIdentifier().equals(wanted.getDefinition().getIdentifier())
                && (wanted.getDamage() == ANY_DAMAGE || wanted.getDamage() == held.getDamage());
    }

    static boolean empty(ItemData item) {
        return item == null || item.isNull() || item.getCount() <= 0;
    }

    static Offer matching(List<Offer> offers, int selected, ItemData first, ItemData second) {
        if (selected >= 0 && selected < offers.size() && accepts(offers.get(selected), first, second)) {
            return offers.get(selected);
        }
        for (Offer offer : offers) {
            if (accepts(offer, first, second)) {
                return offer;
            }
        }
        return null;
    }

    private static boolean accepts(Offer offer, ItemData first, ItemData second) {
        return !offer.exhausted() && pays(first, offer.buyA()) && pays(second, offer.buyB());
    }

    static List<WindowClickPlan.Move> selectionMoves(ItemData[] window, Offer offer) {
        ItemData[] slots = window.clone();
        List<WindowClickPlan.Move> moves = new ArrayList<>();
        for (int payment = PAYMENT_A; payment <= PAYMENT_B; payment++) {
            if (!empty(slots[payment]) && !putBack(slots, payment, moves)) {
                return moves;
            }
        }
        fill(slots, PAYMENT_A, offer.buyA(), moves);
        fill(slots, PAYMENT_B, offer.buyB(), moves);
        return moves;
    }

    private static boolean putBack(ItemData[] slots, int from, List<WindowClickPlan.Move> moves) {
        for (int to = slots.length - 1; to >= MENU_SLOTS && !empty(slots[from]); to--) {
            if (!empty(slots[to]) && identical(slots[to], slots[from]) && slots[to].getCount() < STACK) {
                move(slots, from, to, Math.min(slots[from].getCount(), STACK - slots[to].getCount()), moves);
            }
        }
        for (int to = slots.length - 1; to >= MENU_SLOTS && !empty(slots[from]); to--) {
            if (empty(slots[to])) {
                move(slots, from, to, slots[from].getCount(), moves);
            }
        }
        return empty(slots[from]);
    }

    private static void fill(
            ItemData[] slots, int payment, ItemData wanted, List<WindowClickPlan.Move> moves) {
        if (wanted == null || !empty(slots[payment])) {
            return;
        }
        for (int from = MENU_SLOTS; from < slots.length; from++) {
            if (empty(slots[from]) || !sameKind(slots[from], wanted)
                    || !empty(slots[payment]) && !identical(slots[from], slots[payment])) {
                continue;
            }
            int held = empty(slots[payment]) ? 0 : slots[payment].getCount();
            int count = Math.min(slots[from].getCount(), STACK - held);
            if (count <= 0) {
                return;
            }
            move(slots, from, payment, count, moves);
        }
    }

    private static boolean identical(ItemData first, ItemData second) {
        return first.getDefinition().getIdentifier().equals(second.getDefinition().getIdentifier())
                && first.getDamage() == second.getDamage()
                && Objects.equals(first.getTag(), second.getTag());
    }

    private static void move(
            ItemData[] slots, int from, int to, int count, List<WindowClickPlan.Move> moves) {
        moves.add(new WindowClickPlan.Move(from, to, count, false));
        ItemData source = slots[from];
        int held = empty(slots[to]) ? 0 : slots[to].getCount();
        slots[to] = source.toBuilder().count(held + count).build();
        slots[from] = source.getCount() <= count
                ? null
                : source.toBuilder().count(source.getCount() - count).build();
    }
}
