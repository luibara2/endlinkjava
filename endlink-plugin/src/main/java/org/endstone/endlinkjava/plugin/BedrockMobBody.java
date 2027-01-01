/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.AttributeData;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776Packets;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

final class BedrockMobBody {
    private static final int SADDLE_SLOT = 7;
    private static final int SHEARED = 0x10;
    private static final float BABY_SCALE = 0.5F;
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
        if ("minecraft:sheep".equals(type)) {
            int wool = (appearance.color() == null ? 0 : appearance.color() & 0x0F)
                    | (Boolean.TRUE.equals(appearance.sheared()) ? SHEARED : 0);
            if (wool != body.wool) {
                body.wool = wool;
                packets.add(encoder.sheepWool(tracked.entityId(), wool));
            }
        }
        Float scale = appearance.scale();
        if (scale != null) {
            float drawn = baby && babyIndex >= 0 && scale <= BABY_SCALE + 0.001F
                    ? scale / BABY_SCALE : scale;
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
