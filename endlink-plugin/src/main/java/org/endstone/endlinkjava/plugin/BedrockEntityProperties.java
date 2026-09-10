/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityProperties;
import org.cloudburstmc.protocol.bedrock.data.entity.FloatEntityProperty;
import org.cloudburstmc.protocol.bedrock.data.entity.IntEntityProperty;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The properties a backend declares for its own entity types, and the values one entity carries.
 *
 * <p>A Bedrock entity property is a number the backend sets and the client's render controllers
 * read: which tool a villager holds, which animal a rig is drawing, which glyph stands in a slot of
 * a line of text. None of it is entity data. The wire carries it in two halves - the declarations,
 * one {@code SyncEntityPropertyPacket} per entity type at join, and the values, a list of
 * {@code (index, value)} pairs on every spawn and data update - so a value means nothing without the
 * declaration it indexes, and this keeps both.
 *
 * <p><b>Which index space the pairs use is decided from the data, not assumed.</b> Either every
 * property of a type is numbered in one list in declaration order, or ints and floats are numbered
 * separately. The first reading is tried and kept only if every int lands on an int declaration and
 * every float on a float one; otherwise the second is used. A type whose properties are all ints
 * reads the same both ways.
 */
final class BedrockEntityProperties {
    /** Bedrock caps an entity type at 32 properties; this bounds a backend that does not. */
    private static final int MAX_PROPERTIES = 64;

    /** How many entity types are remembered. */
    private static final int MAX_TYPES = 4096;

    /** The Bedrock property type a float is declared with; int, bool and enum are the others. */
    private static final int FLOAT_TYPE = 1;

    private record Declared(String name, boolean floating) {
    }

    private final Map<String, List<Declared>> byType = new HashMap<>();

    /**
     * Records one entity type's declarations.
     *
     * @return the type they belong to, or null for a declaration that names none
     */
    synchronized String define(NbtMap data) {
        if (data == null) {
            return null;
        }
        String type = data.getString("type", null);
        if (type == null || type.isBlank()) {
            return null;
        }
        List<Declared> declared = new ArrayList<>();
        for (NbtMap property : data.getList("properties", NbtType.COMPOUND)) {
            if (declared.size() >= MAX_PROPERTIES) {
                break;
            }
            // A property with no name still holds its place, or every index after it would shift.
            declared.add(new Declared(property.getString("name", ""),
                    property.getInt("type", 0) == FLOAT_TYPE));
        }
        if (byType.size() < MAX_TYPES || byType.containsKey(type)) {
            byType.put(type, List.copyOf(declared));
        }
        return type;
    }

    /** Every declared property's name, in order, for the log line that says what was learnt. */
    synchronized List<String> names(String type) {
        List<Declared> declared = byType.get(type);
        if (declared == null) {
            return List.of();
        }
        List<String> names = new ArrayList<>(declared.size());
        for (Declared property : declared) {
            names.add(property.name() + (property.floating() ? ":float" : ""));
        }
        return names;
    }

    /** The values one entity carries, by property name; empty for a type never declared. */
    synchronized Map<String, Number> read(String type, EntityProperties values) {
        if (type == null || values == null) {
            return Map.of();
        }
        List<Declared> declared = byType.get(type);
        List<IntEntityProperty> ints = values.getIntProperties();
        List<FloatEntityProperty> floats = values.getFloatProperties();
        if (declared == null || declared.isEmpty() || (ints.isEmpty() && floats.isEmpty())) {
            return Map.of();
        }
        Map<String, Number> read = new HashMap<>();
        if (sharesOneList(declared, ints, floats)) {
            for (IntEntityProperty property : ints) {
                read.put(declared.get(property.getIndex()).name(), property.getValue());
            }
            for (FloatEntityProperty property : floats) {
                read.put(declared.get(property.getIndex()).name(), property.getValue());
            }
            return read;
        }
        List<String> intNames = new ArrayList<>();
        List<String> floatNames = new ArrayList<>();
        for (Declared property : declared) {
            (property.floating() ? floatNames : intNames).add(property.name());
        }
        for (IntEntityProperty property : ints) {
            if (property.getIndex() >= 0 && property.getIndex() < intNames.size()) {
                read.put(intNames.get(property.getIndex()), property.getValue());
            }
        }
        for (FloatEntityProperty property : floats) {
            if (property.getIndex() >= 0 && property.getIndex() < floatNames.size()) {
                read.put(floatNames.get(property.getIndex()), property.getValue());
            }
        }
        return read;
    }

    private static boolean sharesOneList(List<Declared> declared, List<IntEntityProperty> ints,
            List<FloatEntityProperty> floats) {
        for (IntEntityProperty property : ints) {
            int index = property.getIndex();
            if (index < 0 || index >= declared.size() || declared.get(index).floating()) {
                return false;
            }
        }
        for (FloatEntityProperty property : floats) {
            int index = property.getIndex();
            if (index < 0 || index >= declared.size() || !declared.get(index).floating()) {
                return false;
            }
        }
        return true;
    }
}
