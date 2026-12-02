/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.packet.PlayerListPacket;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.TabListEntry;
import org.endstone.endlinkjava.protocol.latest.Java776Text;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The tab list, kept as a Java client needs to be told it rather than as the other edition sends it.
 *
 * <p>Bedrock sends one list packet per change, adding and removing by uuid, and expects its client to
 * hold the rest. Java is told the same way, so this keeps the roster only to answer two questions the
 * wire cannot: what has genuinely changed, and what the whole list is, for the client that has just
 * joined and was not there for any of the changes.
 *
 * <p>A name is the other thing that does not cross over. Java treats a profile name as an identity
 * and caps it at sixteen characters of a narrow alphabet; a Bedrock gamertag is a label, and holds
 * spaces and section codes. So each entry carries both: a legal profile name to be known by, and the
 * real name as the display name the tab list actually draws.
 */
final class BedrockTabList {
    /**
     * How many players may be listed at once. A backend that lists more than this is not a server with a
     * crowd on it, and the cap is what stops one from growing this without limit.
     */
    static final int MAX_ENTRIES = 512;

    private final Map<UUID, TabListEntry> listed = new LinkedHashMap<>();

    /** The name the backend itself gave each listed player, section codes and all. */
    private final Map<UUID, String> rawNames = new LinkedHashMap<>();

    /** What one Bedrock list packet changed, in the three shapes Java is told about it. */
    record Update(List<TabListEntry> added, List<TabListEntry> updated, List<UUID> removed) {
        static final Update NOTHING = new Update(List.of(), List.of(), List.of());

        Update(List<TabListEntry> added, List<UUID> removed) {
            this(added, List.of(), removed);
        }

        boolean isEmpty() {
            return added.isEmpty() && updated.isEmpty() && removed.isEmpty();
        }
    }

    /** Applies one backend list packet and answers with what actually changed: arrivals, renames, departures. */
    Update apply(PlayerListPacket packet) {
        if (packet.getEntries() == null) {
            return Update.NOTHING;
        }
        List<TabListEntry> added = new ArrayList<>();
        List<TabListEntry> updated = new ArrayList<>();
        List<UUID> removed = new ArrayList<>();
        for (PlayerListPacket.Entry entry : packet.getEntries()) {
            if (entry == null || entry.getUuid() == null) {
                continue;
            }
            PlayerListPacket.Action action = actionOf(packet, entry);
            if (action == null) {
                continue;
            }
            UUID playerId = entry.getUuid();
            if (action == PlayerListPacket.Action.REMOVE) {
                if (listed.remove(playerId) != null) {
                    rawNames.remove(playerId);
                    removed.add(playerId);
                }
                continue;
            }
            TabListEntry translated = translate(playerId, entry.getName());
            TabListEntry existing = listed.get(playerId);
            if (existing != null) {
                // Already listed. A backend that re-sends an entry is saying the name changed - a
                // plugin renaming a player rewrites the list entry - so a different name is an
                // update and the same one is not.
                if (!sameName(existing, translated)) {
                    // Only the drawn name changes: the profile name is the identity the client
                    // knows the player's body by, and a name tag must not rewrite it.
                    translated = new TabListEntry(playerId, existing.name(),
                            translated.displayName(), existing.properties());
                    listed.put(playerId, translated);
                    updated.add(translated);
                }
                continue;
            }
            if (listed.size() >= MAX_ENTRIES) {
                // Beyond what this session will carry. Nothing new.
                continue;
            }
            listed.put(playerId, translated);
            rawNames.put(playerId, entry.getName());
            added.add(translated);
        }
        if (added.isEmpty() && updated.isEmpty() && removed.isEmpty()) {
            return Update.NOTHING;
        }
        return new Update(List.copyOf(added), List.copyOf(updated), List.copyOf(removed));
    }

    /**
     * Whether this entry is arriving or leaving.
     *
     * <p>Since 1.26 the action is written per entry, so one packet carries arrivals and departures
     * together and the packet's own action is only the first entry's, kept for the versions that had
     * nothing else. Reading the packet and ignoring the entries would take a departure for an arrival
     * every time a backend batches the two.
     */
    @SuppressWarnings("deprecation")   // the packet-wide action, for a backend that sends only that
    private static PlayerListPacket.Action actionOf(PlayerListPacket packet, PlayerListPacket.Entry entry) {
        return entry.getAction() != null ? entry.getAction() : packet.getAction();
    }

    /**
     * Lists a player the list itself never named, and answers the entry when that was needed.
     *
     * <p>A Java client refuses to draw a player's body until its uuid is in the tab list - there is
     * no other way for it to know whose body it is - so a body that arrives before its listing would
     * simply not appear. In practice the other edition lists a player before it spawns them; this is
     * what makes the body's arrival enough on its own if it ever does not.
     */
    TabListEntry ensureListed(UUID playerId, String bedrockName) {
        TabListEntry existing = listed.get(playerId);
        if (existing != null || listed.size() >= MAX_ENTRIES) {
            return null;
        }
        TabListEntry entry = translate(playerId, bedrockName);
        listed.put(playerId, entry);
        rawNames.put(playerId, bedrockName);
        return entry;
    }

    /**
     * Gives a listed player a skin, and answers their new entry - or null for a player no longer
     * listed, or one who already wears these properties.
     */
    TabListEntry wear(UUID playerId, List<org.endstone.endlinkjava.protocol.latest.Java776Packets.ProfileProperty> skin) {
        TabListEntry entry = listed.get(playerId);
        if (entry == null || entry.properties().equals(skin)) {
            return null;
        }
        TabListEntry worn = entry.withProperties(skin);
        listed.put(playerId, worn);
        return worn;
    }

    /**
     * Renames a listed player from their in-game name tag, and answers their new entry - or null
     * for a player not listed, or one whose tag did not change.
     *
     * <p>A Java client draws a player's name tag from their tab list entry, not from the entity's
     * own name, so a backend that renames a player in the world - a plugin setting a custom name
     * tag - has to be answered here for the Java player to see it at all.
     */
    TabListEntry rename(UUID playerId, String bedrockName) {
        TabListEntry existing = listed.get(playerId);
        if (existing == null) {
            return null;
        }
        TabListEntry translated = translate(playerId, bedrockName);
        if (sameName(existing, translated)) {
            return null;
        }
        // Only the drawn name changes; the profile name stays the listed one.
        translated = new TabListEntry(playerId, existing.name(),
                translated.displayName(), existing.properties());
        listed.put(playerId, translated);
        return translated;
    }

    /** The name the backend itself gave this player, or null when they are not listed. */
    String rawName(UUID playerId) {
        return rawNames.get(playerId);
    }

    /** The entry this player is listed under, or null when they are not listed. */
    TabListEntry listed(UUID playerId) {
        return listed.get(playerId);
    }

    /** Whether this player is listed, and so still worth a skin arriving late. */
    boolean isListed(UUID playerId) {
        return listed.containsKey(playerId);
    }

    /** Whether two translations draw the same name: the profile name is kept, so only the drawn one counts. */
    private static boolean sameName(TabListEntry one, TabListEntry two) {
        return java.util.Arrays.equals(nbt(one.displayName()), nbt(two.displayName()));
    }

    /** The drawn name as the bytes the wire carries, so two equal names compare equal. */
    private static byte[] nbt(Java776Text displayName) {
        if (displayName == null) {
            return null;
        }
        try {
            return displayName.toNbt();
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("a drawn name cannot be serialised", exception);
        }
    }

    /** Everything listed, for a client that has only just joined. */
    List<TabListEntry> snapshot() {
        return List.copyOf(listed.values());
    }

    boolean isEmpty() {
        return listed.isEmpty();
    }

    /** One listed player: a legal profile name, and the real name to draw where it differs. */
    private static TabListEntry translate(UUID playerId, String bedrockName) {
        String raw = bedrockName == null ? "" : bedrockName;
        String name = profileName(playerId, raw);
        String drawn = raw.strip();
        // A Java player elsewhere on this proxy is drawn in their own signed skin; see JavaProfileSkins.
        return new TabListEntry(playerId, name,
                drawn.isEmpty() || drawn.equals(name) ? null : BedrockChatText.convert(drawn, null),
                JavaProfileSkins.of(raw));
    }

    /**
     * A Bedrock name as a Java profile name.
     *
     * <p>Java reads this field as a bounded string and hands it straight to a game profile, so it has
     * to be short and plain: section codes go, a space becomes an underscore the way a Java account
     * would have written it, and anything else outside the account alphabet goes the same way. A name
     * that survives none of that - one written entirely in another script - is replaced by the head of
     * the player's own uuid, which is unique, stable, and legal by construction.
     */
    static String profileName(UUID playerId, String bedrockName) {
        StringBuilder name = new StringBuilder(TabListEntry.MAX_NAME_CHARACTERS);
        String stripped = withoutSectionCodes(bedrockName).strip();
        for (int index = 0; index < stripped.length()
                && name.length() < TabListEntry.MAX_NAME_CHARACTERS; index++) {
            char character = stripped.charAt(index);
            boolean legal = character == '_'
                    || character >= '0' && character <= '9'
                    || character >= 'A' && character <= 'Z'
                    || character >= 'a' && character <= 'z';
            name.append(legal ? character : '_');
        }
        String candidate = name.toString();
        return candidate.chars().anyMatch(character -> character != '_')
                ? candidate
                : playerId.toString().substring(0, 8);
    }

    /** The text without the colour and formatting codes Bedrock writes into a name. */
    static String withoutSectionCodes(String text) {
        if (text.indexOf('§') < 0) {
            return text;
        }
        StringBuilder plain = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            if (text.charAt(index) == '§') {
                index++;    // The section sign, and the letter that names the colour.
                continue;
            }
            plain.append(text.charAt(index));
        }
        return plain.toString();
    }
}
