/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776Text;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

record BedrockScreen(int[] contentSlots, int size, String name, String colour, String font, String glyphs) {
    static final int BLANK = -1;
    private static final String PREFIX = "screen.";

    static BedrockScreen find(Map<String, String> values, String title, int size) {
        if (title == null || title.isEmpty()) {
            return null;
        }
        for (Map.Entry<String, String> entry : values.entrySet()) {
            String key = entry.getKey();
            if (key.startsWith(PREFIX) && key.endsWith(".title") && entry.getValue().equals(title)) {
                BedrockScreen screen = read(values, key.substring(0, key.length() - "title".length()));
                if (screen != null && screen.size() == size) {
                    return screen;
                }
            }
        }
        return null;
    }

    private static BedrockScreen read(Map<String, String> values, String prefix) {
        String[] words = values.getOrDefault(prefix + "slots", "").trim().split("\\s+");
        if (words.length % 9 != 0 || words.length > BedrockContainerWindow.MAX_CONTAINER_SLOTS) {
            return null;
        }
        int[] slots = new int[words.length];
        Set<Integer> named = new HashSet<>();
        for (int index = 0; index < words.length; index++) {
            if (words[index].equals("-")) {
                slots[index] = BLANK;
                continue;
            }
            try {
                slots[index] = Integer.parseInt(words[index]);
            } catch (NumberFormatException exception) {
                return null;
            }
            if (slots[index] < 0 || slots[index] >= words.length || !named.add(slots[index])) {
                return null;
            }
        }
        for (int slot = 0; slot < named.size(); slot++) {
            if (!named.contains(slot)) {
                return null;
            }
        }
        return new BedrockScreen(slots, named.size(), values.getOrDefault(prefix + "name", ""),
                values.get(prefix + "colour"), values.get(prefix + "font"),
                unescape(values.getOrDefault(prefix + "glyphs", "")));
    }

    Java776Text title(boolean packsLoaded) {
        List<Java776Text> parts = new ArrayList<>(2);
        if (packsLoaded && font != null && !glyphs.isEmpty()) {
            parts.add(Java776Text.literal(glyphs).withFont(font).withColor("white"));
        }
        parts.add(Java776Text.literal(name).withColor(colour));
        return Java776Text.literal("").withExtra(parts);
    }

    private static String unescape(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            if (text.startsWith("\\u", index) && index + 6 <= text.length()) {
                try {
                    out.append((char) Integer.parseInt(text.substring(index + 2, index + 6), 16));
                    index += 5;
                    continue;
                } catch (NumberFormatException exception) {
                    return "";
                }
            }
            out.append(text.charAt(index));
        }
        return out.toString();
    }
}
