/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776Packets.ProfileProperty;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The signed skins of the Java players on this proxy, for the other Java players to see them in.
 *
 * <p>A Java client draws another player's skin only from a {@code textures} property Mojang signed,
 * and it refuses anything else for anyone but itself. A Bedrock backend relays a Java player to
 * everyone as a Bedrock player - with Bedrock pixels nobody signed - so on its own the translation
 * could only ever draw them as the default skin. But the property Mojang signed for them is here:
 * the session server returned it when they logged in. So a Java player seen by another Java player
 * is drawn in their real skin, signature and all, and nothing is uploaded anywhere.
 *
 * <p>Keyed by the name the backend lists them under - the name prefix and their Java name - and not
 * by their profile id, because an offline-mode backend never lists the id it was given: it makes up
 * a UUID of its own from the name (the hub lists {@code _luibara} as a version-3 UUID). The prefix
 * is what keeps that name from being a Bedrock player's: a gamertag cannot begin with it.
 *
 * <p>Process-wide because every Java session on this proxy is in this process.
 */
final class JavaProfileSkins {
    private static final Map<String, List<ProfileProperty>> SIGNED = new ConcurrentHashMap<>();

    private JavaProfileSkins() {
    }

    /** Holds a joining player's signed skin; nothing is held for a profile that has none. */
    static void register(String listedName, List<ProfileProperty> properties) {
        List<ProfileProperty> textures = properties.stream()
                .filter(property -> TEXTURES.equals(property.name()) && property.signature() != null)
                .toList();
        if (!textures.isEmpty()) {
            SIGNED.put(listedName, textures);
        }
    }

    /**
     * Lets a leaving player's skin go - unless a newer session of the same account has already
     * put its own there, which is what a reconnect that beats the old session's close looks like.
     */
    static void unregister(String listedName, List<ProfileProperty> properties) {
        SIGNED.computeIfPresent(listedName, (name, held) -> held.stream().allMatch(properties::contains)
                ? null : held);
    }

    /** The signed skin for a player the backend lists by this name, or nothing for a Bedrock player. */
    static List<ProfileProperty> of(String listedName) {
        List<ProfileProperty> textures = listedName == null ? null : SIGNED.get(listedName.strip());
        return textures == null ? List.of() : textures;
    }

    static final String TEXTURES = "textures";
}
