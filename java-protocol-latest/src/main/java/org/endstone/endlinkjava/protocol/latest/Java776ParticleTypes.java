/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public final class Java776ParticleTypes {
    static final String RESOURCE = "java-776-particles.txt";

    private static final Map<String, Type> TYPES = load();

    public record Type(int id, boolean options) {
    }

    private Java776ParticleTypes() {
    }

    public static Type byName(String name) {
        return TYPES.get(name);
    }

    public static int count() {
        return TYPES.size();
    }

    private static Map<String, Type> load() {
        Map<String, Type> types = new HashMap<>();
        try (InputStream stream = Java776ParticleTypes.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("Java particle types resource is missing");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                String[] parts = line.split(" ");
                types.put(parts[0], new Type(types.size(), parts[1].equals("options")));
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return Map.copyOf(types);
    }
}
