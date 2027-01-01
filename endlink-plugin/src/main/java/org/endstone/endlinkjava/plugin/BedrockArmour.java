/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMap;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemExtra;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.TrimIds;
import org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog;

import java.util.OptionalInt;

final class BedrockArmour {
    private static final int RGB = 0xffffff;

    private BedrockArmour() {
    }

    static ItemExtra extra(NbtMap tag, Java776ConfigurationCatalog catalog) {
        if (tag == null) {
            return null;
        }
        Integer dye = tag.containsKey("customColor") ? tag.getInt("customColor", 0) & RGB : null;
        NbtMap trim = tag.getCompound("Trim", NbtMap.EMPTY);
        OptionalInt material = entry(catalog, "minecraft:trim_material", trim.getString("Material", ""));
        OptionalInt pattern = entry(catalog, "minecraft:trim_pattern", trim.getString("Pattern", ""));
        TrimIds ids = material.isPresent() && pattern.isPresent()
                ? new TrimIds(material.getAsInt(), pattern.getAsInt()) : null;
        return dye == null && ids == null ? null : new ItemExtra.Armour(dye, ids);
    }

    private static OptionalInt entry(Java776ConfigurationCatalog catalog, String registry, String name) {
        if (name.isEmpty()) {
            return OptionalInt.empty();
        }
        return catalog.entryIndex(registry, name.indexOf(':') < 0 ? "minecraft:" + name : name);
    }
}
