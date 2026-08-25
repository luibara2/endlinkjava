/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Immutable ordered protocol-776 configuration catalog: the Registry Data and Tags content a
 * EndlinkJava session offers between Enabled Features and Finish Configuration.
 *
 * <p>The catalog is a container with explicit bounds and deterministic order. It carries no values of
 * its own: the populated catalog comes from {@link Java776Facts}, whose resource is generated from
 * the hash-pinned official server artifact under {@code GATE-JAVA-776-001}. {@link #pendingCore()}
 * remains the empty catalog, for tests and for any path that must not assume registries exist.
 *
 * <p>Entry order is the wire contract. The client numbers entries by their position in the Registry
 * Data packets this catalog produces, so {@link #entryIndex(String, String)} is the only correct
 * source of a dimension-type id or a chunk biome id. Reordering a registry silently reinterprets
 * every chunk already encoded against the old order.
 *
 * <p>Every entry is sent with {@code data-present=false} ({@code CONFIG-017}); the client resolves it
 * from the confirmed {@code minecraft:core} pack and no registry NBT is encoded.
 *
 * <p>This type is internal to the latest-protocol module. The public protocol SPI stays
 * metadata-only until the latest path is playable.
 */
public final class Java776ConfigurationCatalog {
    /** EndlinkJava policy bound on Registry Data packets and Tags groups per configuration. */
    public static final int MAX_REGISTRIES = 64;

    /** EndlinkJava policy bound on entries in one registry. */
    public static final int MAX_ENTRIES_PER_REGISTRY = 1_024;

    /** EndlinkJava policy bound on tags in one registry. */
    public static final int MAX_TAGS_PER_REGISTRY = 1_024;

    /** EndlinkJava policy bound on numeric entries in one tag. */
    public static final int MAX_ENTRIES_PER_TAG = 4_096;

    /** EndlinkJava policy bound on a registry, entry, or tag identifier ({@code WIRE-010}). */
    public static final int MAX_IDENTIFIER_CHARACTERS = 256;

    private static final Java776ConfigurationCatalog PENDING_CORE =
            new Java776ConfigurationCatalog(List.of(), List.of());

    private final List<RegistryData> registries;
    private final List<RegistryTags> tags;

    private Java776ConfigurationCatalog(List<RegistryData> registries, List<RegistryTags> tags) {
        this.registries = List.copyOf(registries);
        this.tags = List.copyOf(tags);
        if (this.registries.size() > MAX_REGISTRIES) {
            throw new IllegalArgumentException("catalog declares more than " + MAX_REGISTRIES + " registries");
        }
        if (this.tags.size() > MAX_REGISTRIES) {
            throw new IllegalArgumentException("catalog declares more than " + MAX_REGISTRIES + " tag groups");
        }
        Map<String, Integer> entryCounts = new LinkedHashMap<>();
        for (RegistryData registry : this.registries) {
            if (entryCounts.put(registry.registryId(), registry.entries().size()) != null) {
                throw new IllegalArgumentException(
                        "catalog declares registry " + registry.registryId() + " more than once");
            }
        }
        Set<String> taggedRegistries = new HashSet<>();
        for (RegistryTags group : this.tags) {
            if (!taggedRegistries.add(group.registryId())) {
                throw new IllegalArgumentException(
                        "catalog tags registry " + group.registryId() + " more than once");
            }
            Integer declared = entryCounts.get(group.registryId());
            if (declared != null && declared != group.registryEntryCount()) {
                throw new IllegalArgumentException("tag group " + group.registryId()
                        + " indexes " + group.registryEntryCount()
                        + " entries but its Registry Data declares " + declared);
            }
        }
    }

    /**
     * The catalog sent while the vanilla registry values are still pending provenance review: no
     * Registry Data packets and an empty Tags packet. It is well formed and complete as a wire
     * message, and it is <em>not</em> sufficient for Join Game.
     */
    public static Java776ConfigurationCatalog pendingCore() {
        return PENDING_CORE;
    }

    /** Builds a catalog from reviewed registry and tag values. */
    public static Java776ConfigurationCatalog of(List<RegistryData> registries, List<RegistryTags> tags) {
        return new Java776ConfigurationCatalog(
                Objects.requireNonNull(registries, "registries"),
                Objects.requireNonNull(tags, "tags"));
    }

    /** Registry Data packets in the exact order they must be written. */
    public List<RegistryData> registries() {
        return registries;
    }

    /** Tag groups carried by the single Tags packet, in the exact order they must be written. */
    public List<RegistryTags> tags() {
        return tags;
    }

    /**
     * Whether every dynamic registry category recorded by {@code CONFIG-022} is populated. This is
     * false for {@link #pendingCore()} and remains a precondition for Join Game, never for
     * completing the configuration state.
     */
    public boolean coversEveryCategory() {
        return registries.size() == Category.values().length;
    }

    /**
     * The numeric id the client derives for one entry, which is its position in the Registry Data
     * packet this catalog produces. Join Game dimension types and chunk biome palettes must use
     * these values and no other numbering.
     */
    public OptionalInt entryIndex(String registryId, String entryId) {
        Objects.requireNonNull(registryId, "registryId");
        Objects.requireNonNull(entryId, "entryId");
        for (RegistryData registry : registries) {
            if (!registry.registryId().equals(registryId)) {
                continue;
            }
            List<RegistryEntryRef> entries = registry.entries();
            for (int index = 0; index < entries.size(); index++) {
                if (entries.get(index).entryId().equals(entryId)) {
                    return OptionalInt.of(index);
                }
            }
            return OptionalInt.empty();
        }
        return OptionalInt.empty();
    }

    /** The number of entries in one registry, used to size chunk biome palettes. */
    public OptionalInt entryCount(String registryId) {
        Objects.requireNonNull(registryId, "registryId");
        for (RegistryData registry : registries) {
            if (registry.registryId().equals(registryId)) {
                return OptionalInt.of(registry.entries().size());
            }
        }
        return OptionalInt.empty();
    }

    /**
     * The 27 dynamic registry categories the protocol-776 reference sends ({@code CONFIG-022}), in
     * the order that specification records them. These are category names, not wire identifiers.
     */
    public enum Category {
        CHAT_TYPE,
        BIOME,
        DIALOG,
        DAMAGE_TYPE,
        TRIM_MATERIAL,
        TRIM_PATTERN,
        BANNER_PATTERN,
        ENCHANTMENT,
        PAINTING_VARIANT,
        JUKEBOX_SONG,
        INSTRUMENT,
        WOLF_VARIANT,
        WOLF_SOUND_VARIANT,
        CAT_VARIANT,
        CAT_SOUND_VARIANT,
        CHICKEN_VARIANT,
        CHICKEN_SOUND_VARIANT,
        COW_VARIANT,
        COW_SOUND_VARIANT,
        FROG_VARIANT,
        PIG_VARIANT,
        PIG_SOUND_VARIANT,
        ZOMBIE_NAUTILUS_VARIANT,
        WORLD_CLOCK,
        TIMELINE,
        DIMENSION_TYPE,
        SULFUR_CUBE_ARCHETYPE
    }

    /** One Registry Data entry sent without NBT, resolved by the client's core pack. */
    public record RegistryEntryRef(String entryId) {
        public RegistryEntryRef {
            requireIdentifier(entryId, "entryId");
        }
    }

    /** One clientbound Registry Data packet: a registry identifier and its ordered entries. */
    public record RegistryData(String registryId, List<RegistryEntryRef> entries) {
        public RegistryData {
            requireIdentifier(registryId, "registryId");
            entries = List.copyOf(entries);
            if (entries.size() > MAX_ENTRIES_PER_REGISTRY) {
                throw new IllegalArgumentException(
                        registryId + " declares more than " + MAX_ENTRIES_PER_REGISTRY + " entries");
            }
            Set<String> unique = new HashSet<>();
            for (RegistryEntryRef entry : entries) {
                if (!unique.add(entry.entryId())) {
                    throw new IllegalArgumentException(
                            registryId + " declares entry " + entry.entryId() + " more than once");
                }
            }
        }
    }

    /** One tag: an identifier and the numeric registry indices it contains. */
    public record RegistryTag(String tagId, int[] entries) {
        public RegistryTag {
            requireIdentifier(tagId, "tagId");
            entries = entries.clone();
            if (entries.length > MAX_ENTRIES_PER_TAG) {
                throw new IllegalArgumentException(
                        tagId + " declares more than " + MAX_ENTRIES_PER_TAG + " entries");
            }
            for (int entry : entries) {
                if (entry < 0) {
                    throw new IllegalArgumentException(tagId + " declares a negative registry index");
                }
            }
        }

        @Override
        public int[] entries() {
            return entries.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof RegistryTag value
                    && tagId.equals(value.tagId)
                    && Arrays.equals(entries, value.entries);
        }

        @Override
        public int hashCode() {
            return 31 * tagId.hashCode() + Arrays.hashCode(entries);
        }

        @Override
        public String toString() {
            return "RegistryTag[tagId=" + tagId + ", entries=" + Arrays.toString(entries) + "]";
        }
    }

    /**
     * Every tag of one registry. {@code registryEntryCount} is the size of the registry the numeric
     * indices address, so an out-of-range index is rejected here rather than by the client. Tags may
     * address a registry that is not itself dynamic Registry Data, which is why the count is
     * declared instead of inferred; when the catalog does carry that registry, the two must agree.
     */
    public record RegistryTags(String registryId, int registryEntryCount, List<RegistryTag> tags) {
        public RegistryTags {
            requireIdentifier(registryId, "registryId");
            if (registryEntryCount < 0) {
                throw new IllegalArgumentException(registryId + " declares a negative entry count");
            }
            tags = List.copyOf(tags);
            if (tags.size() > MAX_TAGS_PER_REGISTRY) {
                throw new IllegalArgumentException(
                        registryId + " declares more than " + MAX_TAGS_PER_REGISTRY + " tags");
            }
            Set<String> unique = new HashSet<>();
            for (RegistryTag tag : tags) {
                if (!unique.add(tag.tagId())) {
                    throw new IllegalArgumentException(
                            registryId + " declares tag " + tag.tagId() + " more than once");
                }
                for (int entry : tag.entries()) {
                    if (entry >= registryEntryCount) {
                        throw new IllegalArgumentException(tag.tagId() + " indexes entry " + entry
                                + " outside " + registryId + " with " + registryEntryCount + " entries");
                    }
                }
            }
        }
    }

    private static void requireIdentifier(String value, String field) {
        Objects.requireNonNull(value, field);
        if (value.isEmpty() || value.length() > MAX_IDENTIFIER_CHARACTERS) {
            throw new IllegalArgumentException(
                    field + " is empty or longer than " + MAX_IDENTIFIER_CHARACTERS + " characters");
        }
        if (value.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(field + " contains a control character");
        }
    }
}
