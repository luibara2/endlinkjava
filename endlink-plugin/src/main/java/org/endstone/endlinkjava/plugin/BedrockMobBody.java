/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.AttributeData;
import org.cloudburstmc.protocol.bedrock.data.definitions.BlockDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.endstone.endlinkjava.protocol.latest.EntityField;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog;
import org.endstone.endlinkjava.protocol.latest.Java776Packets;
import org.endstone.endlinkjava.protocol.latest.JavaWireVersion;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.IntUnaryOperator;
import java.util.function.LongToIntFunction;

final class BedrockMobBody {
    private static final int SADDLE_SLOT = 7;
    private static final String ENDERMAN = "minecraft:enderman";
    private static final float BABY_SCALE = 0.5F;
    private static final float SAME_SCALE = 0.001F;
    private static final Map<String, Float> ADULT_SCALES = Map.of(
            "minecraft:cat", 0.8F, "minecraft:rabbit", 0.6F, "minecraft:pufferfish", 1.2F,
            "minecraft:tropical_fish", 1.3F, "minecraft:wither_skeleton", 1.2F);
    private static final Map<String, Float> BABY_SCALES = Map.of(
            "minecraft:armadillo", 0.6F, "minecraft:camel", 0.45F, "minecraft:cat", 0.4F,
            "minecraft:dolphin", 0.65F, "minecraft:happy_ghast", 0.2375F, "minecraft:panda", 0.4F,
            "minecraft:rabbit", 0.4F, "minecraft:sniffer", 0.45F, "minecraft:turtle", 0.16F);
    private static final float MIN_SCALE = 0.0625F;
    private static final float MAX_SCALE = 16F;

    private BedrockMobBody() {
    }

    static List<byte[]> appearance(Java776ClientboundEncoder encoder,
            BedrockEntityTracker.Tracked tracked, OptionalInt saddleItem)
            throws JavaProtocolException {
        List<byte[]> packets = new ArrayList<>(4);
        String type = tracked.javaIdentifier();
        if (tracked.backendIdentifier() != null || !BedrockVehicles.isLiving(type)) {
            return packets;
        }
        BedrockEntityAppearance appearance = tracked.appearance();
        BedrockEntityTracker.Body body = tracked.body();
        boolean baby = Boolean.TRUE.equals(appearance.baby());
        int babyIndex = BedrockVehicles.babyIndex(type);
        if (babyIndex >= 0 && baby != body.baby) {
            body.baby = baby;
            packets.add(encoder.entityBaby(tracked.entityId(), babyIndex, baby));
        }
        Float scale = appearance.scale();
        if (scale != null) {
            float drawn = scale(type, baby && babyIndex >= 0, scale);
            drawn = Math.max(MIN_SCALE, Math.min(MAX_SCALE, drawn));
            if (drawn != body.scale) {
                body.scale = drawn;
                packets.add(encoder.updateAttributes(tracked.entityId(), List.of(
                        new Java776ClientboundEncoder.AttributeValue(
                                Java776Packets.ATTRIBUTE_SCALE, drawn))));
            }
        }
        boolean saddled = Boolean.TRUE.equals(appearance.saddled());
        if (saddleItem.isPresent() && BedrockVehicles.isSaddleable(type)
                && saddled != body.saddled) {
            body.saddled = saddled;
            packets.add(encoder.setEquipment(tracked.entityId(), List.of(
                    new Java776ClientboundEncoder.Equipment(SADDLE_SLOT, saddled
                            ? new Java776ClientboundEncoder.ItemStack(saddleItem.getAsInt(), 1)
                            : null))));
        }
        return packets;
    }

    static float scale(String type, boolean baby, float scale) {
        if (!baby) {
            return scale / ADULT_SCALES.getOrDefault(type, 1F);
        }
        float usual = BABY_SCALES.getOrDefault(type, BABY_SCALE);
        if (Math.abs(scale - usual) <= SAME_SCALE) {
            return 1F;
        }
        return scale <= BABY_SCALE + SAME_SCALE ? scale / BABY_SCALE : scale;
    }

    static byte[] looks(Java776ClientboundEncoder encoder, BedrockEntityTracker.Tracked tracked,
            Java776ConfigurationCatalog catalog, IntUnaryOperator javaBlock, LongToIntFunction javaEntity)
            throws JavaProtocolException {
        if (tracked.backendIdentifier() != null) {
            return null;
        }
        List<EntityField> changed = new ArrayList<>();
        for (EntityField field : tracked.looks().fields(tracked.javaIdentifier(), tracked.bedrockType(),
                tracked.properties(), catalog,
                encoder.wire().atLeast(JavaWireVersion.PROTOCOL_778), javaBlock, javaEntity)) {
            if (!field.equals(tracked.body().looks.put(field.index(), field))) {
                changed.add(field);
            }
        }
        return changed.isEmpty() ? null : encoder.entityFields(tracked.entityId(), changed);
    }

    static boolean carries(BedrockEntityTracker.Tracked tracked) {
        if (tracked.backendIdentifier() != null || !ENDERMAN.equals(tracked.javaIdentifier())) {
            return false;
        }
        ItemData item = tracked.equipment(Java776ClientboundEncoder.EQUIPMENT_MAIN_HAND);
        BlockDefinition block = item == null || item.getCount() <= 0 ? null : item.getBlockDefinition();
        return tracked.looks().hold(block == null ? null : block.getRuntimeId());
    }

    static int shownSlot(String type, int slot) {
        if (ENDERMAN.equals(type)) {
            return slot == Java776ClientboundEncoder.EQUIPMENT_MAIN_HAND ? -1 : slot;
        }
        if (!"minecraft:sulfur_cube".equals(type)) {
            return slot;
        }
        return slot == Java776ClientboundEncoder.EQUIPMENT_MAIN_HAND
                ? Java776ClientboundEncoder.EQUIPMENT_BODY : -1;
    }

    static byte[] flower(Java776ClientboundEncoder encoder, BedrockEntityTracker.Tracked tracked,
            OptionalInt poppy) throws JavaProtocolException {
        if (tracked.backendIdentifier() != null || poppy.isEmpty()
                || !"minecraft:copper_golem".equals(tracked.javaIdentifier())) {
            return null;
        }
        Number worn = tracked.properties().get("minecraft:has_flower");
        boolean flower = worn != null && worn.intValue() != 0;
        if (flower == tracked.body().flower) {
            return null;
        }
        tracked.body().flower = flower;
        return encoder.setEquipment(tracked.entityId(), List.of(
                new Java776ClientboundEncoder.Equipment(SADDLE_SLOT, flower
                        ? new Java776ClientboundEncoder.ItemStack(poppy.getAsInt(), 1) : null)));
    }

    static boolean remember(BedrockEntityTracker.Tracked tracked, List<AttributeData> attributes) {
        boolean changed = false;
        BedrockEntityTracker.Body body = tracked.body();
        for (AttributeData attribute : attributes) {
            float value = attribute.getValue();
            if (!Float.isFinite(value) || value < 0) {
                continue;
            }
            if ("minecraft:movement".equals(attribute.getName()) && body.speed != value) {
                body.speed = value;
                changed = true;
            } else if ("minecraft:horse.jump_strength".equals(attribute.getName())
                    && body.jumpStrength != value) {
                body.jumpStrength = value;
                changed = true;
            }
        }
        return changed;
    }

    static byte[] movement(Java776ClientboundEncoder encoder, BedrockEntityTracker.Tracked tracked)
            throws JavaProtocolException {
        if (tracked.backendIdentifier() != null
                || !BedrockVehicles.isSaddleable(tracked.javaIdentifier())) {
            return null;
        }
        BedrockEntityTracker.Body body = tracked.body();
        List<Java776ClientboundEncoder.AttributeValue> values = new ArrayList<>(2);
        if (body.speed >= 0) {
            values.add(new Java776ClientboundEncoder.AttributeValue(
                    Java776Packets.ATTRIBUTE_MOVEMENT_SPEED, body.speed));
        }
        if (body.jumpStrength >= 0) {
            values.add(new Java776ClientboundEncoder.AttributeValue(
                    Java776Packets.ATTRIBUTE_JUMP_STRENGTH, body.jumpStrength));
        }
        return values.isEmpty() ? null : encoder.updateAttributes(tracked.entityId(), values);
    }
}
