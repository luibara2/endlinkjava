/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776Dialog;
import org.endstone.endlinkjava.protocol.latest.Java776Font;
import org.endstone.endlinkjava.protocol.latest.Java776Text;
import org.endstone.endlinkjava.protocol.latest.Java776TextRows;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class BedrockMenuLook {
    static final String PREFIX = "menu.";
    private static final int EDGE = 4;
    private static final int ICON_SIZE = 16;
    private static final int TEXT_LEFT = EDGE + ICON_SIZE + 4;

    private final Map<String, String> values;
    private final String topFont;
    private final String bottomFont;
    private final String iconFont;
    private final int width;

    BedrockMenuLook(Map<String, String> values) {
        this.values = values;
        topFont = values.get(PREFIX + "font.top");
        bottomFont = values.get(PREFIX + "font.bottom");
        iconFont = values.get(PREFIX + "font.icons");
        width = readWidth(values.get(PREFIX + "button-width"));
    }

    private static int readWidth(String value) {
        try {
            return value == null ? Java776Dialog.BUTTON_WIDTH
                    : Math.max(100, Math.min(300, Integer.parseInt(value.trim())));
        } catch (NumberFormatException exception) {
            return Java776Dialog.BUTTON_WIDTH;
        }
    }

    Java776Dialog.Button button(String label, String image, String actionId, boolean packsLoaded,
            Java776Font font) {
        String text = label == null || label.isBlank() ? " " : recoloured(label, packsLoaded);
        List<Java776Text> lines = BedrockChatText.convert(text.strip(), null).lines();
        Java776Text first = lines.get(0);
        Java776Text rest = null;
        if (lines.size() > 1) {
            List<Java776Text> joined = new ArrayList<>();
            for (Java776Text line : lines.subList(1, lines.size())) {
                if (!joined.isEmpty()) {
                    joined.add(Java776Text.literal(" "));
                }
                joined.add(line);
            }
            rest = joined.size() == 1 ? joined.get(0) : Java776Text.literal("").withExtra(joined);
        }
        String icon = packsLoaded && iconFont != null && image != null ? icon(image) : null;
        boolean stacked = rest != null && packsLoaded && font != null && topFont != null && bottomFont != null
                && drawable(text, font);
        int left = icon == null ? EDGE : TEXT_LEFT;
        int room = width - EDGE - left;
        String[] halves = text.strip().split("\\r?\\n", 2);
        int above = font == null ? 0 : measure(halves[0], first, font);
        int below = stacked ? measure(halves[1], rest, font) : 0;
        if (stacked && Math.max(above, below) <= room) {
            return new Java776Dialog.Button(
                    place(icon, left, List.of(first.withFont(topFont), rest.withFont(bottomFont)),
                            new int[] {above, below}),
                    null, actionId, width);
        }
        boolean iconed = icon != null && font != null && above <= room && drawable(halves[0], font);
        return new Java776Dialog.Button(
                iconed ? place(icon, left, List.of(first), new int[] {above}) : first,
                rest, actionId, width);
    }

    private Java776Text place(String icon, int left, List<Java776Text> rows, int[] widths) {
        List<Java776Text> parts = new ArrayList<>();
        int at = EDGE;
        if (icon != null) {
            int space = icon.indexOf(' ');
            parts.add(Java776Text.literal(icon.substring(0, space)).withFont(iconFont).withColor("white"));
            at += Integer.parseInt(icon.substring(space + 1));
        }
        for (int row = 0; row < rows.size(); row++) {
            int start = Math.min(Math.max(left, (width - widths[row]) / 2), width - EDGE - widths[row]);
            move(parts, start - at);
            parts.add(rows.get(row));
            at = start + widths[row];
        }
        move(parts, width - EDGE - at);
        return Java776Text.literal("").withExtra(parts);
    }

    private static void move(List<Java776Text> parts, int pixels) {
        Java776Text pad = Java776TextRows.pad(pixels);
        if (pad != null) {
            parts.add(pad);
        }
    }

    private String icon(String image) {
        String named = values.get(PREFIX + "icon." + image);
        if (named == null) {
            return null;
        }
        String[] words = named.trim().split("\\s+");
        if (words.length != 2 || !words[1].matches("[1-9][0-9]?")) {
            return null;
        }
        String glyph = BedrockScreen.unescape(words[0]);
        return glyph.isEmpty() ? null : glyph + " " + words[1];
    }

    String recoloured(String text, boolean packsLoaded) {
        String named = packsLoaded && text != null ? values.get(PREFIX + "colours") : null;
        if (named == null || text.indexOf('\u00a7') < 0) {
            return text;
        }
        StringBuilder out = new StringBuilder(text);
        for (int index = 0; index + 1 < out.length(); index++) {
            if (out.charAt(index) == '\u00a7') {
                index++;
                for (String pair : named.trim().split("\\s+")) {
                    if (pair.length() == 3 && pair.charAt(1) == ':' && pair.charAt(0) == out.charAt(index)) {
                        out.setCharAt(index, pair.charAt(2));
                        break;
                    }
                }
            }
        }
        return out.toString();
    }

    private int measure(String text, Java776Text drawn, Java776Font font) {
        int width = font.width(drawn);
        for (int index = 0; index < text.length(); ) {
            int codepoint = text.codePointAt(index);
            index += Character.charCount(codepoint);
            int own = glyph(codepoint);
            if (own > 0) {
                width += own - font.advance(codepoint, false);
            }
        }
        return width;
    }

    private int glyph(int codepoint) {
        String named = codepoint < 0x80 ? null : values.get(PREFIX + "glyph." + String.format("%04x", codepoint));
        return named != null && named.trim().matches("[1-9][0-9]?") ? Integer.parseInt(named.trim()) : 0;
    }

    private boolean drawable(String text, Java776Font font) {
        for (int index = 0; index < text.length(); ) {
            int codepoint = text.codePointAt(index);
            index += Character.charCount(codepoint);
            if (codepoint == '\u00a7') {
                index = Math.min(text.length(), index + 1);
            } else if (codepoint != '\n' && codepoint != '\r'
                    && font.cell(codepoint) == null && !font.spaces().containsKey(codepoint)
                    && glyph(codepoint) == 0) {
                return false;
            }
        }
        return true;
    }
}
