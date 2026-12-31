package org.endstone.endlinkjava.plugin;

import java.util.List;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.AttributeValue;
import org.endstone.endlinkjava.protocol.latest.Java776Packets;

record GearAttributes(int depthStrider, int swiftSneak, int aquaAffinity, int efficiency) {
    static final GearAttributes NONE = new GearAttributes(0, 0, 0, 0);

    private static final int DEPTH_STRIDER = 7;
    private static final int AQUA_AFFINITY = 8;
    private static final int EFFICIENCY = 15;
    private static final int SWIFT_SNEAK = 37;

    static GearAttributes of(ItemData head, ItemData legs, ItemData feet, ItemData hand) {
        return new GearAttributes(level(feet, DEPTH_STRIDER), level(legs, SWIFT_SNEAK),
                level(head, AQUA_AFFINITY), level(hand, EFFICIENCY));
    }

    List<AttributeValue> values() {
        return List.of(
                new AttributeValue(Java776Packets.ATTRIBUTE_WATER_MOVEMENT_EFFICIENCY,
                        Math.min(1, depthStrider / 3.0)),
                new AttributeValue(Java776Packets.ATTRIBUTE_SNEAKING_SPEED,
                        Math.min(1, 0.3 + 0.15 * swiftSneak)),
                new AttributeValue(Java776Packets.ATTRIBUTE_SUBMERGED_MINING_SPEED,
                        0.2 * (1 + 4 * aquaAffinity)),
                new AttributeValue(Java776Packets.ATTRIBUTE_MINING_EFFICIENCY,
                        efficiency == 0 ? 0 : Math.min(1024, efficiency * efficiency + 1)));
    }

    private static int level(ItemData item, int enchantment) {
        for (BedrockEnchantments.BedrockEnchantment entry : BedrockEnchantments.raw(item)) {
            if (entry.id() == enchantment) {
                return Math.min(255, entry.level());
            }
        }
        return 0;
    }
}
