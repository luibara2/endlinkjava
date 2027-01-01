/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import java.util.Arrays;

public record EntityField(int index, Kind kind, long... values) {
    public enum Kind {
        BYTE(0, null),
        INT(1, null),
        LONG(2, null),
        BOOLEAN(8, null),
        DIRECTION(12, null),
        OPTIONAL_BLOCK_STATE(15, null),
        VILLAGER_DATA(18, null),
        CAT_VARIANT(21, "minecraft:cat_variant"),
        COW_VARIANT(23, "minecraft:cow_variant"),
        WOLF_VARIANT(25, "minecraft:wolf_variant"),
        FROG_VARIANT(27, "minecraft:frog_variant"),
        PIG_VARIANT(28, "minecraft:pig_variant"),
        CHICKEN_VARIANT(30, "minecraft:chicken_variant"),
        ZOMBIE_NAUTILUS_VARIANT(32, "minecraft:zombie_nautilus_variant"),
        SNIFFER_STATE(35, null),
        ARMADILLO_STATE(36, null),
        COPPER_GOLEM_STATE(37, null),
        WEATHERING_COPPER_STATE(38, null),
        DYE_COLOR(43, null);

        private final int serializer;
        private final String registry;

        Kind(int serializer, String registry) {
            this.serializer = serializer;
            this.registry = registry;
        }

        public int serializer() {
            return serializer;
        }

        public String registry() {
            return registry;
        }
    }

    public EntityField {
        if (index < 0 || index > 0xfe) {
            throw new IllegalArgumentException("index must be an entity data index");
        }
        if (values.length != (kind == Kind.VILLAGER_DATA ? 3 : 1)) {
            throw new IllegalArgumentException("wrong number of values for " + kind);
        }
        values = values.clone();
    }

    public static EntityField of(int index, boolean value) {
        return new EntityField(index, Kind.BOOLEAN, value ? 1 : 0);
    }

    public int number() {
        return (int) values[0];
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof EntityField field && field.index == index && field.kind == kind
                && Arrays.equals(field.values, values);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * index + kind.hashCode()) + Arrays.hashCode(values);
    }

    @Override
    public String toString() {
        return index + ":" + kind + Arrays.toString(values);
    }
}
