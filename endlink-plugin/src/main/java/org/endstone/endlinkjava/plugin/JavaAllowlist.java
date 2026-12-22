/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;

final class JavaAllowlist {
    static final String FILE_NAME = "allowlist.txt";
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final List<String> HEADER = List.of(
            "# Java accounts that may join while allowlist-enabled=true, one per line.",
            "# Write the name as Mojang knows it. The account id is added on the first join; from then on",
            "# only that account matches, also after a rename. Changes apply to the next join.");

    private final Path file;
    private final Consumer<String> logger;

    JavaAllowlist(Path file, Consumer<String> logger) {
        this.file = Objects.requireNonNull(file, "file");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    record Entry(String name, UUID id) {
        static Entry parse(String line) {
            String text = line.strip();
            if (text.isEmpty() || text.startsWith("#")) {
                return null;
            }
            String[] parts = text.split("\\s+");
            if (parts.length > 2 || !NAME.matcher(parts[0]).matches()) {
                return null;
            }
            if (parts.length == 1) {
                return new Entry(parts[0], null);
            }
            try {
                return new Entry(parts[0], UUID.fromString(parts[1]));
            } catch (IllegalArgumentException malformed) {
                return null;
            }
        }

        String line() {
            return id == null ? name : name + " " + id;
        }
    }

    synchronized void createIfMissing() throws IOException {
        if (Files.notExists(file)) {
            write(HEADER);
        }
    }

    synchronized boolean admits(UUID id, String name) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        List<String> lines;
        try {
            lines = read();
        } catch (IOException exception) {
            logger.accept("Java allowlist cannot be read, so nobody on Java can join: " + exception);
            return false;
        }
        int unclaimed = -1;
        for (int index = 0; index < lines.size(); index++) {
            Entry entry = Entry.parse(lines.get(index));
            if (entry == null) {
                continue;
            }
            if (id.equals(entry.id())) {
                return true;
            }
            if (unclaimed < 0 && entry.id() == null && entry.name().equalsIgnoreCase(name)) {
                unclaimed = index;
            }
        }
        if (unclaimed < 0) {
            return false;
        }
        lines.set(unclaimed, new Entry(name, id).line());
        try {
            write(lines);
        } catch (IOException exception) {
            logger.accept("Java allowlist could not save the account id of " + name
                    + ", so they were not let in: " + exception);
            return false;
        }
        logger.accept("Java allowlist: " + name + " is now tied to account " + id);
        return true;
    }

    synchronized List<Entry> entries() throws IOException {
        return read().stream().map(Entry::parse).filter(Objects::nonNull).toList();
    }

    private List<String> read() throws IOException {
        List<String> lines = new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8));
        if (!lines.isEmpty() && lines.get(0).startsWith("\uFEFF")) {
            lines.set(0, lines.get(0).substring(1));
        }
        return lines;
    }

    private void write(List<String> lines) throws IOException {
        Path next = file.resolveSibling(file.getFileName() + ".new");
        Files.write(next, lines, StandardCharsets.UTF_8);
        try {
            Files.move(next, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(next, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
