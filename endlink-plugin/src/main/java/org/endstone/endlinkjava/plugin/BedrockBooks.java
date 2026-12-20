/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.packet.BookEditPacket;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemExtra;
import org.endstone.endlinkjava.protocol.latest.Java776Text;

import java.util.ArrayList;
import java.util.List;

final class BedrockBooks {
    static final String WRITTEN = "minecraft:written_book";
    static final String WRITABLE = "minecraft:writable_book";

    private static final int MAX_PAGES = 100;
    private static final int MAX_PAGE_CHARACTERS = 1024;
    private static final int MAX_TITLE_CHARACTERS = 32;

    private BedrockBooks() {
    }

    static ItemExtra extra(String identifier, ItemData item) {
        if (WRITABLE.equals(identifier)) {
            return new ItemExtra.WritableBook(pages(item).stream()
                    .map(page -> clip(page, MAX_PAGE_CHARACTERS))
                    .toList());
        }
        if (WRITTEN.equals(identifier) && item.getTag() != null) {
            NbtMap tag = item.getTag();
            List<Java776Text> pages = new ArrayList<>();
            for (String page : pages(item)) {
                pages.add(BedrockChatText.convert(page, null));
            }
            int generation = tag.get("generation") instanceof Number number ? number.intValue() : 0;
            return new ItemExtra.WrittenBook(
                    clip(text(tag, "title"), MAX_TITLE_CHARACTERS),
                    text(tag, "author"),
                    Math.max(0, Math.min(3, generation)),
                    pages);
        }
        return null;
    }

    static ItemExtra lecternExtra(NbtMap tag) {
        List<Java776Text> pages = new ArrayList<>();
        for (String page : pages(tag)) {
            pages.add(BedrockChatText.convert(page, null));
        }
        return new ItemExtra.WrittenBook(
                clip(text(tag, "title"), MAX_TITLE_CHARACTERS), text(tag, "author"), 0, pages);
    }

    static List<String> pages(NbtMap tag) {
        List<String> pages = new ArrayList<>();
        if (tag != null && tag.get("pages") instanceof List<?> list) {
            for (Object page : list) {
                if (pages.size() >= MAX_PAGES) {
                    break;
                }
                pages.add(page instanceof NbtMap map ? text(map, "text") : "");
            }
        }
        return pages;
    }

    static List<String> pages(ItemData item) {
        List<String> pages = new ArrayList<>();
        if (item != null && item.getTag() != null && item.getTag().get("pages") instanceof List<?> list) {
            for (Object page : list) {
                if (pages.size() >= MAX_PAGES) {
                    break;
                }
                pages.add(page instanceof NbtMap map ? text(map, "text") : "");
            }
        }
        return pages;
    }

    static List<BookEditPacket> edits(
            int slot, List<String> before, List<String> after, String title, String author) {
        List<BookEditPacket> edits = new ArrayList<>();
        for (int page = 0; page < after.size(); page++) {
            if (page >= before.size()) {
                edits.add(edit(BookEditPacket.Action.ADD_PAGE, slot, page, after.get(page)));
            } else if (!before.get(page).equals(after.get(page))) {
                edits.add(edit(BookEditPacket.Action.REPLACE_PAGE, slot, page, after.get(page)));
            }
        }
        for (int page = before.size() - 1; page >= after.size(); page--) {
            edits.add(edit(BookEditPacket.Action.DELETE_PAGE, slot, page, ""));
        }
        if (title != null) {
            BookEditPacket sign = edit(BookEditPacket.Action.SIGN_BOOK, slot, 0, "");
            sign.setTitle(title);
            sign.setAuthor(author);
            edits.add(sign);
        }
        return edits;
    }

    private static BookEditPacket edit(BookEditPacket.Action action, int slot, int page, String text) {
        BookEditPacket packet = new BookEditPacket();
        packet.setAction(action);
        packet.setInventorySlot(slot);
        packet.setPageNumber(page);
        packet.setText(text);
        packet.setPhotoName("");
        packet.setTitle("");
        packet.setAuthor("");
        packet.setXuid("");
        return packet;
    }

    private static String text(NbtMap map, String key) {
        return map.get(key) instanceof String value ? value : "";
    }

    private static String clip(String text, int length) {
        return text.length() <= length ? text : text.substring(0, length);
    }
}
