/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;

/**
 * How worn a tool is, which Bedrock keeps in one place and states from another.
 *
 * <p><b>Two things on this wire are both called damage and they are unrelated.</b> The field beside
 * an item's count is the aux value, and it is a <em>name</em> - which bed, which banner, which wool.
 * The wear of a tool is an {@code int} called {@code Damage} inside the item's own tag. Reading the
 * first is what an earlier version of this did, and it meant a worn sword was never worn and a red
 * bed was drawn very nearly broken.
 *
 * <p><b>And the backend states it nowhere at all in the item.</b> Measured three ways against the
 * real 1.26.44 backend: at join, in a container it opens, and after each of nineteen consecutive
 * breaks, the tool arrives with no tag and a zero beside its count. What the backend sends instead
 * is a {@code durabilityCorrection} in the answer to the request that wore the tool - which is why
 * a block broken on this wire is answered by a stack response that names the held slot and carries
 * no item.
 *
 * <p>So wear is written into the item here, out of that answer, and read back out of the same place
 * when the item is drawn. A Bedrock client does the same thing for itself and states its own copy
 * back to the server in {@code MobEquipment}, which is why none of this was visible from the other
 * edition.
 */
final class BedrockItemWear {
    /** Bedrock's name for how worn a tool is, inside the item's own tag. */
    private static final String DAMAGE = "Damage";

    private BedrockItemWear() {
    }

    /** How worn the item is, or zero for one that carries no wear at all. */
    static int of(ItemData item) {
        if (item == null) {
            return 0;
        }
        NbtMap tag = item.getTag();
        if (tag == null) {
            return 0;
        }
        Object stored = tag.get(DAMAGE);
        return stored instanceof Number worn ? Math.max(0, worn.intValue()) : 0;
    }

    /**
     * The same item, worn by the amount the backend has just stated.
     *
     * <p>The number is written as the wear the item now has rather than added to what it had,
     * which is what the field's own name says - a <em>correction</em>, not a step. <b>That reading
     * is not yet measured</b>: the log line beside this one prints the first dozen corrections a
     * session sees, and a tool broken repeatedly settles it in one look - 1, 2, 3 is a correction
     * and 1, 1, 1 is a step.
     */
    static ItemData worn(ItemData item, int wear) {
        if (item == null || item.isNull() || wear < 0) {
            return item;
        }
        NbtMapBuilder tag = NbtMap.builder();
        NbtMap existing = item.getTag();
        if (existing != null) {
            tag.putAll(existing);
        }
        if (wear == 0) {
            tag.remove(DAMAGE);
        } else {
            tag.putInt(DAMAGE, wear);
        }
        NbtMap built = tag.build();
        return item.toBuilder().tag(built.isEmpty() ? null : built).build();
    }
}
