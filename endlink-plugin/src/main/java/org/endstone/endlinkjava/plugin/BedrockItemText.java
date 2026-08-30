/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.endstone.endlinkjava.protocol.latest.Java776Text;

import java.util.ArrayList;
import java.util.List;

/**
 * What a Bedrock item is called and what it says about itself.
 *
 * <p>Both live in the item's own NBT, under a {@code display} compound: {@code Name} is the line
 * over the stack and {@code Lore} is the list under it. Both are ordinary Bedrock text - section
 * codes and all - and both were dropped, so every renamed item a backend sent arrived on the Java
 * side as a plain one.
 *
 * <p>They matter most for an item Java has no counterpart for. That is drawn as a placeholder, and
 * the placeholder is the same object whatever it stands in for: a server's coin, its dungeon key and
 * its menu compass would be three identical sheets of paper. The name and the lore are the only
 * things that tell them apart, and they are already on the wire.
 */
final class BedrockItemText {
    /** Where Bedrock keeps both, which is the same place Java's own edition once did. */
    private static final String DISPLAY = "display";
    private static final String NAME = "Name";
    private static final String LORE = "Lore";

    /** How many lines of lore are carried, matching what the Java encoder will accept. */
    private static final int MAX_LORE_LINES = 64;

    /** How long one line may be before it is cut, well past anything meant to be read. */
    private static final int MAX_LINE_LENGTH = 512;

    private BedrockItemText() {
    }

    /** The name the backend gave this stack, or null when it gave none. */
    /**
     * The same item under a new name, which is what an anvil makes.
     *
     * <p>Needed because <b>the backend answers a rename with one word and no item</b>. Its
     * {@code ItemStackResponse} for an accepted anvil craft carries `result=OK` and not one changed
     * slot, and it says nothing about the inventory afterwards either - the corrected stack only
     * arrives with the next container it opens. So a player renamed something, took it, and went on
     * seeing the old name until they opened the anvil again, which is exactly what a live test found.
     *
     * <p>A rename is the one craft whose result this side can state exactly: it is the item that went
     * in, under the name that was typed. So it is written here rather than waited for.
     *
     * @param name the typed name, or empty to strip a name the item already had
     */
    static ItemData renamed(ItemData item, String name) {
        if (item == null || item.isNull()) {
            return item;
        }
        NbtMap tag = item.getTag();
        NbtMapBuilder display = NbtMap.builder();
        NbtMap existing = display(item);
        if (existing != null) {
            display.putAll(existing);
        }
        if (name == null || name.isEmpty()) {
            display.remove(NAME);
        } else {
            display.putString(NAME, name);
        }
        NbtMapBuilder whole = NbtMap.builder();
        if (tag != null) {
            whole.putAll(tag);
        }
        NbtMap built = display.build();
        if (built.isEmpty()) {
            whole.remove(DISPLAY);
        } else {
            whole.putCompound(DISPLAY, built);
        }
        return item.toBuilder().tag(whole.build()).build();
    }

    static Java776Text displayName(ItemData item) {
        String name = string(display(item), NAME);
        return name == null ? null : styled(name);
    }

    /** The lines under the name, or an empty list when there are none. */
    static List<Java776Text> lore(ItemData item) {
        NbtMap display = display(item);
        if (display == null) {
            return List.of();
        }
        Object stored = display.get(LORE);
        if (!(stored instanceof List<?> lines) || lines.isEmpty()) {
            return List.of();
        }
        List<Java776Text> converted = new ArrayList<>(Math.min(lines.size(), MAX_LORE_LINES));
        for (Object line : lines) {
            if (converted.size() >= MAX_LORE_LINES) {
                break;
            }
            if (line instanceof String text && !text.isEmpty()) {
                converted.add(styled(text));
            }
        }
        return List.copyOf(converted);
    }

    private static NbtMap display(ItemData item) {
        if (item == null) {
            return null;
        }
        NbtMap tag = item.getTag();
        if (tag == null) {
            return null;
        }
        Object stored = tag.get(DISPLAY);
        return stored instanceof NbtMap display ? display : null;
    }

    private static String string(NbtMap map, String key) {
        if (map == null) {
            return null;
        }
        Object stored = map.get(key);
        if (!(stored instanceof String text) || text.isBlank()) {
            return null;
        }
        return text.length() > MAX_LINE_LENGTH ? text.substring(0, MAX_LINE_LENGTH) : text;
    }

    /**
     * One line of Bedrock text as a Java component.
     *
     * <p>Through the same converter chat goes through, because it is the same text: an item named
     * with section codes on a hub is coloured the same way its chat is, and a line put through
     * unconverted shows the player the codes.
     *
     * <p>Java italicises a custom name by default and Bedrock does not, so what a Bedrock server
     * wrote comes out leaning on a Java client. Not corrected here: the fix is the
     * {@code tooltip_display} component rather than a style on the text, and a name that is right in
     * every way but the slant is not the thing standing between a player and their inventory.
     */
    private static Java776Text styled(String text) {
        return BedrockChatText.convert(text, null);
    }
}
