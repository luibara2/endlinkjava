/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.MapDecoration;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundMapItemDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.MapInfoRequestPacket;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemExtra;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.MapIcon;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.MapPatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class BedrockMaps {
    static final String FILLED_MAP = "minecraft:filled_map";

    private static final int MAX_SIDE = 128;
    private static final int MAX_CACHED_COLOURS = 65_536;

    private static final int[] BASE_COLOURS = {
        0, 8368696, 16247203, 13092807, 16711680, 10526975, 10987431, 31744, 16777215, 10791096,
        9923917, 7368816, 4210943, 9402184, 16776437, 14188339, 11685080, 6724056, 15066419, 8375321,
        15892389, 5000268, 10066329, 5013401, 8339378, 3361970, 6704179, 6717235, 10040115, 1644825,
        16445005, 6085589, 4882687, 55610, 8476209, 7340544, 13742497, 10441252, 9787244, 7367818,
        12223780, 6780213, 10505550, 3746083, 8874850, 5725276, 8014168, 4996700, 4993571, 5001770,
        9321518, 2430480, 12398641, 9715553, 6035741, 1474182, 3837580, 5647422, 1356933, 6579300,
        14200723, 8365974,
    };
    private static final int[] SHADES = {180, 220, 255, 135};

    private final Map<Long, Integer> ids = new HashMap<>();
    private final List<Long> wanted = new ArrayList<>();
    private final Map<Integer, Byte> nearest = new HashMap<>();

    synchronized ItemExtra extra(String identifier, ItemData item) {
        if (!FILLED_MAP.equals(identifier) || item.getTag() == null
                || !(item.getTag().get("map_uuid") instanceof Number uuid)) {
            return null;
        }
        return new ItemExtra.Map(javaId(uuid.longValue()));
    }

    synchronized int javaId(long uuid) {
        Integer known = ids.get(uuid);
        if (known != null) {
            return known;
        }
        int next = ids.size();
        ids.put(uuid, next);
        wanted.add(uuid);
        return next;
    }

    synchronized List<MapInfoRequestPacket> requests() {
        List<MapInfoRequestPacket> requests = new ArrayList<>(wanted.size());
        for (long uuid : wanted) {
            MapInfoRequestPacket request = new MapInfoRequestPacket();
            request.setUniqueMapId(uuid);
            requests.add(request);
        }
        wanted.clear();
        return requests;
    }

    synchronized void forget() {
        ids.clear();
        wanted.clear();
    }

    synchronized MapPatch patch(ClientboundMapItemDataPacket packet) {
        int[] colours = packet.getColors();
        Integer width = packet.getWidth();
        Integer height = packet.getHeight();
        if (colours == null || width == null || height == null || width <= 0 || height <= 0
                || width > MAX_SIDE || height > MAX_SIDE || colours.length < width * height) {
            return null;
        }
        int startX = packet.getXOffset() == null ? 0 : packet.getXOffset();
        int startY = packet.getYOffset() == null ? 0 : packet.getYOffset();
        if (startX < 0 || startY < 0 || startX + width > MAX_SIDE || startY + height > MAX_SIDE) {
            return null;
        }
        byte[] pixels = new byte[width * height];
        for (int index = 0; index < pixels.length; index++) {
            pixels[index] = paletteIndex(colours[index]);
        }
        return new MapPatch(startX, startY, width, height, pixels);
    }

    byte paletteIndex(int abgr) {
        if (abgr >>> 24 < 128) {
            return 0;
        }
        int key = abgr & 0x00ff_ffff;
        Byte cached = nearest.get(key);
        if (cached != null) {
            return cached;
        }
        int red = key & 0xff;
        int green = key >> 8 & 0xff;
        int blue = key >> 16 & 0xff;
        int best = 0;
        long bestDistance = Long.MAX_VALUE;
        for (int base = 1; base < BASE_COLOURS.length; base++) {
            for (int shade = 0; shade < SHADES.length; shade++) {
                long r = red - (BASE_COLOURS[base] >> 16 & 0xff) * SHADES[shade] / 255;
                long g = green - (BASE_COLOURS[base] >> 8 & 0xff) * SHADES[shade] / 255;
                long b = blue - (BASE_COLOURS[base] & 0xff) * SHADES[shade] / 255;
                long distance = 3 * r * r + 4 * g * g + 2 * b * b;
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = base * SHADES.length + shade;
                }
            }
        }
        if (nearest.size() < MAX_CACHED_COLOURS) {
            nearest.put(key, (byte) best);
        }
        return (byte) best;
    }

    static List<MapIcon> icons(ClientboundMapItemDataPacket packet) {
        List<MapIcon> icons = new ArrayList<>();
        if (packet.getDecorations() == null) {
            return icons;
        }
        for (MapDecoration decoration : packet.getDecorations()) {
            int type = switch (decoration.getImage()) {
                case 0, 1, 2, 3, 4, 5, 6 -> decoration.getImage();
                case 13 -> 7;
                case 14 -> 8;
                case 15 -> 9;
                default -> -1;
            };
            if (type >= 0) {
                icons.add(new MapIcon(type, (byte) decoration.getXOffset(), (byte) decoration.getYOffset(),
                        decoration.getRotation() & 0x0f));
            }
        }
        return icons;
    }
}
