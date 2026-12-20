/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776Light;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.OptionalInt;

final class CookingInputs {
    private CookingInputs() {
    }

    static Map<String, int[]> sets(Function<String, OptionalInt> itemId) {
        Map<String, List<Integer>> sets = new LinkedHashMap<>();
        try (InputStream table = Java776Light.class.getResourceAsStream("java-776-cooking.txt")) {
            if (table == null) {
                throw new IOException("java-776-cooking.txt is missing");
            }
            new String(table.readAllBytes(), StandardCharsets.US_ASCII).lines().forEach(line -> {
                String[] fields = line.split(" ");
                List<Integer> ids = sets.computeIfAbsent(fields[0], ignored -> new ArrayList<>());
                itemId.apply(fields[1]).ifPresent(ids::add);
            });
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        Map<String, int[]> packed = new LinkedHashMap<>();
        sets.forEach((name, ids) -> packed.put(name, ids.stream().mapToInt(Integer::intValue).sorted().toArray()));
        return packed;
    }
}
