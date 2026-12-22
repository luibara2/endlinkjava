/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class BedrockLang {
    static final String DIRECTORY = "lang";
    private static final long MAX_FILE_BYTES = 8L << 20;
    private static final Pattern PLACEHOLDER = Pattern.compile("%(?:(\\d+)\\$)?([sd])|%%|%");

    private static volatile Map<String, String> patterns = Map.of();

    private BedrockLang() {
    }

    static int load(Path dataFolder) throws IOException {
        Path directory = dataFolder.resolve(DIRECTORY);
        Files.createDirectories(directory);
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> found = Files.newDirectoryStream(directory, "*.lang")) {
            found.forEach(files::add);
        }
        files.sort(null);
        Map<String, String> loaded = new HashMap<>();
        for (Path file : files) {
            if (Files.size(file) <= MAX_FILE_BYTES) {
                read(Files.readAllLines(file, StandardCharsets.UTF_8), loaded);
            }
        }
        patterns = Map.copyOf(loaded);
        return patterns.size();
    }

    static void read(List<String> lines, Map<String, String> into) {
        for (String line : lines) {
            String text = line.startsWith("\uFEFF") ? line.substring(1) : line;
            int equals = text.indexOf('=');
            if (equals <= 0 || text.startsWith("##")) {
                continue;
            }
            String value = text.substring(equals + 1);
            int note = value.indexOf("\t#");
            if (note >= 0) {
                value = value.substring(0, note);
            }
            into.put(text.substring(0, equals).strip(), format(value.stripTrailing()));
        }
    }

    static String format(String bedrock) {
        Matcher matcher = PLACEHOLDER.matcher(bedrock);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String replacement;
            if (matcher.group(2) != null) {
                replacement = matcher.group(1) == null ? "%s" : "%" + matcher.group(1) + "$s";
            } else {
                replacement = "%%";
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    static void use(Map<String, String> replacement) {
        patterns = Map.copyOf(replacement);
    }

    static String pattern(String key) {
        return patterns.get(key);
    }

    private static final java.util.Set<String> REWORDED = java.util.Set.of(
            "book.byAuthor",
            "commands.ban.failed",
            "commands.ban.success",
            "commands.banip.success",
            "commands.damage.success",
            "commands.deop.failed",
            "commands.kick.success",
            "commands.locate.biome.success",
            "commands.op.failed",
            "commands.particle.success",
            "commands.save.failed",
            "commands.scoreboard.players.get.success",
            "commands.setblock.success",
            "commands.setworldspawn.success",
            "commands.spawnpoint.success.single",
            "commands.spreadplayers.success.teams",
            "commands.summon.success",
            "commands.worldborder.damage.amount.success",
            "commands.worldborder.damage.buffer.success",
            "commands.worldborder.warning.distance.success",
            "commands.worldborder.warning.time.success",
            "demo.day.6",
            "selectServer.deleteWarning",
            "selectWorld.deleteWarning");

    static String key(String key) {
        return REWORDED.contains(key) ? "bedrock." + key : key;
    }
}
