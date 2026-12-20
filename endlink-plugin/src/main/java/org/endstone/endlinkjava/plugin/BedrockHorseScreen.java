/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.packet.UpdateEquipPacket;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

final class BedrockHorseScreen {
    private static final int SADDLE = 0;
    private static final int BODY = 1;
    private static final int EQUIPMENT = 2;
    private static final int ROWS = 3;
    private static final int MAX_COLUMNS = 5;

    record Layout(BedrockContainerWindow.Address[] slots, int columns) {
    }

    record Ready(int containerId, long uniqueEntityId, Layout layout, List<ItemData> contents) {
    }

    private UpdateEquipPacket equipment;
    private int contentsId = -1;
    private List<ItemData> contents;

    void equipment(UpdateEquipPacket packet) {
        equipment = packet;
    }

    void contents(int containerId, List<ItemData> items) {
        contentsId = containerId;
        contents = List.copyOf(items);
    }

    Optional<Ready> take() {
        if (equipment == null || contents == null || (equipment.getWindowId() & 0xff) != contentsId) {
            return Optional.empty();
        }
        Optional<Ready> ready = Optional.of(new Ready(contentsId, equipment.getUniqueEntityId(),
                layout(equipment.getTag(), contents.size()).orElse(null), contents));
        clear();
        return ready;
    }

    void clear() {
        equipment = null;
        contents = null;
        contentsId = -1;
    }

    static Optional<Layout> layout(NbtMap tag, int size) {
        int[] equipped = {-1, -1};
        int[] requested = {-1, -1};
        if (tag != null) {
            for (NbtMap slot : tag.getList("slots", NbtType.COMPOUND, List.of())) {
                int number = slot.getInt("slotNumber", -1);
                int index = number < size ? number : size == 1 ? 0 : -1;
                if (number >= 0 && index >= 0) {
                    int kind = acceptsSaddle(slot) ? SADDLE : BODY;
                    equipped[kind] = index;
                    requested[kind] = number;
                }
            }
        }
        if (equipped[SADDLE] < 0 && equipped[BODY] < 0) {
            equipped[SADDLE] = 0;
            equipped[BODY] = size == EQUIPMENT ? 1 : -1;
            requested[SADDLE] = equipped[SADDLE];
            requested[BODY] = equipped[BODY];
        }
        List<Integer> chest = new ArrayList<>();
        for (int index = 0; index < size; index++) {
            if (index != equipped[SADDLE] && index != equipped[BODY]) {
                chest.add(index);
            }
        }
        int columns = chest.size() / ROWS;
        if (chest.size() % ROWS != 0 || columns > MAX_COLUMNS) {
            return Optional.empty();
        }
        BedrockContainerWindow.Address[] slots = new BedrockContainerWindow.Address[EQUIPMENT + chest.size()];
        Arrays.fill(slots, BedrockContainerWindow.Address.drawnOnly(BedrockContainerWindow.Address.NOT_SENT));
        for (int slot = 0; slot < EQUIPMENT; slot++) {
            if (equipped[slot] >= 0) {
                slots[slot] = new BedrockContainerWindow.Address(
                        ContainerSlotType.HORSE_EQUIP, requested[slot], equipped[slot]);
            }
        }
        for (int index = 0; index < chest.size(); index++) {
            slots[EQUIPMENT + index] = new BedrockContainerWindow.Address(
                    ContainerSlotType.LEVEL_ENTITY, chest.get(index), chest.get(index));
        }
        return Optional.of(new Layout(slots, columns));
    }

    private static boolean acceptsSaddle(NbtMap slot) {
        return slot.getList("acceptedItems", NbtType.COMPOUND, List.of()).stream()
                .anyMatch(accepted -> "minecraft:saddle".equals(
                        accepted.getCompound("slotItem").getString("Name")));
    }
}
