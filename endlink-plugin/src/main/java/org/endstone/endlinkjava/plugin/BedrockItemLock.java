/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;

enum BedrockItemLock {
    NONE,
    IN_SLOT,
    IN_INVENTORY;

    private static final String TAG = "minecraft:item_lock";

    static BedrockItemLock of(ItemData item) {
        if (item == null || item.isNull() || item.getTag() == null
                || !(item.getTag().get(TAG) instanceof Number mode)) {
            return NONE;
        }
        return switch (mode.intValue()) {
            case 1 -> IN_SLOT;
            case 2 -> IN_INVENTORY;
            default -> NONE;
        };
    }
}
