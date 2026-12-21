/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Project-owned deterministic extractor for what one Java release renumbered against another.
 *
 * <p>EndlinkJava builds every Java packet in protocol 776's numbering - its packet ids, its block
 * states, its items and entity types, its dynamic registry positions - and a client on a newer
 * release is spoken to by renumbering at the wire. This writes the renumbering and nothing else:
 * for each id space, the new id of every old id, derived by <em>name</em> from the two releases' own
 * reports. A name the newer release no longer has maps to {@code -1}.
 *
 * <p>Inputs are the official data generator's reports for both releases and the two catalogs this
 * project already generates from the same jars; no third-party mapping is read. The output carries
 * numbers and the registry and packet identifiers that key them.
 *
 * <pre>
 * java tools/GenerateJavaWireRemap.java \
 *     --from-reports &lt;26.2 generated/reports&gt; --to-reports &lt;26.3 generated/reports&gt; \
 *     --from-catalog java-protocol-latest/src/main/resources/.../java-776-catalog.txt \
 *     --to-catalog java-protocol-latest/src/main/resources/.../java-777-catalog.txt \
 *     --output java-protocol-latest/src/main/resources/.../java-777-wire.txt
 * </pre>
 */
public final class GenerateJavaWireRemap {
    /**
     * The built-in registries whose numbers the wire carries and this project writes. Anything else
     * is either never written or written by name.
     */
    private static final List<String> STATIC_REGISTRIES = List.of(
            "minecraft:item",
            "minecraft:entity_type",
            "minecraft:block_entity_type",
            "minecraft:data_component_type",
            "minecraft:command_argument_type",
            "minecraft:attribute",
            "minecraft:menu",
            "minecraft:mob_effect",
            "minecraft:particle_type",
            "minecraft:sound_event");

    private GenerateJavaWireRemap() {
    }

    public static void main(String[] arguments) throws Exception {
        Map<String, String> options = new LinkedHashMap<>();
        for (int index = 0; index + 1 < arguments.length; index += 2) {
            options.put(arguments[index], arguments[index + 1]);
        }
        Path fromReports = Path.of(require(options, "--from-reports"));
        Path toReports = Path.of(require(options, "--to-reports"));
        Catalog fromCatalog = Catalog.read(Path.of(require(options, "--from-catalog")));
        Catalog toCatalog = Catalog.read(Path.of(require(options, "--to-catalog")));
        Path output = Path.of(require(options, "--output"));

        StringBuilder text = new StringBuilder(1 << 16);
        text.append("# EndlinkJava Java wire renumbering. Generated: do not edit by hand.\n");
        text.append("# Generator: tools/GenerateJavaWireRemap.java\n");
        text.append("from ").append(fromCatalog.protocol).append(' ').append(fromCatalog.version).append('\n');
        text.append("to ").append(toCatalog.protocol).append(' ').append(toCatalog.version).append('\n');

        // Packets, by name, per protocol state and direction. The ids of a state are the order its
        // packets are registered in, so one added packet renumbers everything after it.
        Map<String, Object> fromPackets = object(Json.parse(read(fromReports.resolve("packets.json"))));
        Map<String, Object> toPackets = object(Json.parse(read(toReports.resolve("packets.json"))));
        for (String state : new TreeMap<>(toPackets).keySet()) {
            for (String direction : List.of("clientbound", "serverbound")) {
                Map<String, Integer> from = packetIds(fromPackets, state, direction);
                Map<String, Integer> to = packetIds(toPackets, state, direction);
                TreeMap<String, int[]> rows = new TreeMap<>();
                for (Map.Entry<String, Integer> packet : from.entrySet()) {
                    rows.put(packet.getKey(), new int[] {packet.getValue(), to.getOrDefault(packet.getKey(), -1)});
                }
                for (Map.Entry<String, Integer> packet : to.entrySet()) {
                    rows.putIfAbsent(packet.getKey(), new int[] {-1, packet.getValue()});
                }
                for (Map.Entry<String, int[]> row : rows.entrySet()) {
                    text.append("packet ").append(state).append(' ').append(direction).append(' ')
                            .append(row.getValue()[0]).append(' ').append(row.getValue()[1]).append(' ')
                            .append(row.getKey()).append('\n');
                }
            }
        }

        // Built-in registries, by entry name.
        Map<String, Object> fromRegistries = object(Json.parse(read(fromReports.resolve("registries.json"))));
        Map<String, Object> toRegistries = object(Json.parse(read(toReports.resolve("registries.json"))));
        for (String registry : STATIC_REGISTRIES) {
            List<String> from = staticEntries(fromRegistries, registry);
            List<String> to = staticEntries(toRegistries, registry);
            if (registry.equals("minecraft:command_argument_type")) {
                from = from.stream().map(entry -> to.contains(entry) ? entry
                        : RENAMED_ARGUMENTS.getOrDefault(entry, entry)).toList();
            }
            appendRegistry(text, registry, from, to);
            if (registry.equals("minecraft:command_argument_type")) {
                for (String split : SPLIT_ARGUMENTS) {
                    if (to.contains(split)) {
                        text.append("named ").append(registry).append(' ').append(split).append(' ')
                                .append(to.indexOf(split)).append('\n');
                    }
                }
            }
        }

        String suggestions = "minecraft:command_suggestion_type";
        if (toRegistries.containsKey(suggestions)) {
            text.append("named ").append(suggestions).append(" minecraft:ask_server ")
                    .append(staticEntries(toRegistries, suggestions).indexOf("minecraft:ask_server")).append('\n');
        }

        // Dynamic registries, by entry name. Their numbers are positions in what the configuration
        // state sent, so each side's catalog is the numbering and nothing else is.
        for (Map.Entry<String, List<String>> registry : toCatalog.registries.entrySet()) {
            List<String> from = fromCatalog.registries.getOrDefault(registry.getKey(), List.of());
            appendRegistry(text, registry.getKey(), from, registry.getValue());
        }

        // Block states, by block name and exact property set, as runs of consecutive ids: blocks are
        // added between others, and every state after an insertion moves by the same amount.
        Map<String, Integer> fromStates = blockStates(fromReports.resolve("blocks.json"));
        Map<String, Integer> toStates = blockStates(toReports.resolve("blocks.json"));
        Map<String, Integer> widened = widenedStates(toReports.resolve("blocks.json"));
        int[] map = new int[fromStates.size()];
        for (Map.Entry<String, Integer> state : fromStates.entrySet()) {
            Integer target = toStates.get(state.getKey());
            if (target == null) {
                target = widened.get(state.getKey());
            }
            map[state.getValue()] = target == null ? -1 : target;
        }
        text.append("blockstates ").append(map.length).append(' ').append(toStates.size()).append('\n');
        int start = 0;
        while (start < map.length) {
            int end = start + 1;
            while (end < map.length && map[start] >= 0 && map[end] == map[start] + (end - start)) {
                end++;
            }
            text.append("run ").append(start).append(' ').append(map[start]).append(' ').append(end - start).append('\n');
            start = end;
        }

        byte[] bytes = text.toString().getBytes(StandardCharsets.UTF_8);
        Files.createDirectories(output.toAbsolutePath().getParent());
        Files.write(output, bytes);
        System.out.println("wrote " + output);
        System.out.println("size   " + bytes.length);
        System.out.println("sha256 " + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
    }

    private static final Map<String, String> RENAMED_ARGUMENTS = Map.of(
            "brigadier:bool", "minecraft:bool",
            "brigadier:float", "minecraft:float",
            "brigadier:double", "minecraft:double",
            "brigadier:integer", "minecraft:integer",
            "brigadier:long", "minecraft:long",
            "brigadier:string", "minecraft:word");

    private static final List<String> SPLIT_ARGUMENTS = List.of("minecraft:quoted_string", "minecraft:greedy_string");

    private static Map<String, Integer> widenedStates(Path report) throws IOException {
        Map<String, Integer> states = new LinkedHashMap<>();
        for (Map.Entry<String, Object> block : object(Json.parse(read(report))).entrySet()) {
            Map<String, Object> standard = null;
            List<?> all = (List<?>) object(block.getValue()).get("states");
            for (Object state : all) {
                if (Boolean.TRUE.equals(object(state).get("default")) && object(state).get("properties") != null) {
                    standard = object(object(state).get("properties"));
                }
            }
            if (standard == null) {
                continue;
            }
            for (String added : standard.keySet()) {
                for (Object state : all) {
                    TreeMap<String, Object> properties = new TreeMap<>(object(object(state).get("properties")));
                    if (standard.get(added).equals(properties.remove(added))) {
                        String key = block.getKey() + (properties.isEmpty() ? "" : properties.toString());
                        states.put(key, ((Number) object(state).get("id")).intValue());
                    }
                }
            }
        }
        return states;
    }

    private static void appendRegistry(StringBuilder text, String registry, List<String> from, List<String> to) {
        Map<String, Integer> target = new LinkedHashMap<>();
        for (int index = 0; index < to.size(); index++) {
            target.put(to.get(index), index);
        }
        text.append("registry ").append(registry).append(' ').append(from.size()).append(' ').append(to.size()).append('\n');
        text.append("ids");
        for (String entry : from) {
            text.append(' ').append(target.getOrDefault(entry, -1));
        }
        text.append('\n');
    }

    private static Map<String, Integer> packetIds(Map<String, Object> packets, String state, String direction) {
        Map<String, Integer> ids = new TreeMap<>();
        Object phase = packets.get(state);
        if (phase == null) {
            return ids;
        }
        Object bound = object(phase).get(direction);
        if (bound == null) {
            return ids;
        }
        for (Map.Entry<String, Object> packet : object(bound).entrySet()) {
            ids.put(packet.getKey(), ((Number) object(packet.getValue()).get("protocol_id")).intValue());
        }
        return ids;
    }

    private static List<String> staticEntries(Map<String, Object> registries, String registry) {
        Object found = registries.get(registry);
        if (found == null) {
            throw new IllegalStateException("the registry report has no " + registry);
        }
        Map<String, Object> entries = object(object(found).get("entries"));
        String[] byId = new String[entries.size()];
        for (Map.Entry<String, Object> entry : entries.entrySet()) {
            byId[((Number) object(entry.getValue()).get("protocol_id")).intValue()] = entry.getKey();
        }
        return List.of(byId);
    }

    private static Map<String, Integer> blockStates(Path report) throws IOException {
        Map<String, Integer> states = new LinkedHashMap<>();
        for (Map.Entry<String, Object> block : object(Json.parse(read(report))).entrySet()) {
            for (Object state : (List<?>) object(block.getValue()).get("states")) {
                Map<String, Object> fields = object(state);
                Object properties = fields.get("properties");
                String key = block.getKey() + (properties == null ? "" : new TreeMap<>(object(properties)).toString());
                states.put(key, ((Number) fields.get("id")).intValue());
            }
        }
        return states;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> object(Object value) {
        return (Map<String, Object>) value;
    }

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String require(Map<String, String> options, String name) {
        String value = options.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("missing required option " + name);
        }
        return value;
    }

    /** The dynamic registries and release of one generated catalog. */
    private static final class Catalog {
        String version;
        int protocol;
        final Map<String, List<String>> registries = new LinkedHashMap<>();

        static Catalog read(Path path) throws IOException {
            Catalog catalog = new Catalog();
            List<String> current = null;
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                if (line.startsWith("version ")) {
                    catalog.version = line.substring(8);
                } else if (line.startsWith("protocol ")) {
                    catalog.protocol = Integer.parseInt(line.substring(9));
                } else if (line.startsWith("registry ")) {
                    current = new ArrayList<>();
                    catalog.registries.put(line.substring(9), current);
                } else if (line.startsWith("entry ") && current != null) {
                    current.add(line.substring(6));
                } else if (!line.startsWith("entry ")) {
                    current = null;
                }
            }
            return catalog;
        }
    }

    /** Just enough JSON for Mojang's reports: objects, arrays, strings, numbers and literals. */
    private static final class Json {
        private final String text;
        private int at;

        private Json(String text) {
            this.text = text;
        }

        static Object parse(String text) {
            Json json = new Json(text);
            Object value = json.value();
            json.space();
            if (json.at != text.length()) {
                throw new IllegalStateException("trailing content at " + json.at);
            }
            return value;
        }

        private Object value() {
            space();
            char c = text.charAt(at);
            if (c == '{') {
                Map<String, Object> map = new LinkedHashMap<>();
                at++;
                space();
                if (text.charAt(at) == '}') {
                    at++;
                    return map;
                }
                while (true) {
                    space();
                    String key = string();
                    space();
                    expect(':');
                    map.put(key, value());
                    space();
                    if (text.charAt(at) == ',') {
                        at++;
                        continue;
                    }
                    expect('}');
                    return map;
                }
            }
            if (c == '[') {
                List<Object> list = new ArrayList<>();
                at++;
                space();
                if (text.charAt(at) == ']') {
                    at++;
                    return list;
                }
                while (true) {
                    list.add(value());
                    space();
                    if (text.charAt(at) == ',') {
                        at++;
                        continue;
                    }
                    expect(']');
                    return list;
                }
            }
            if (c == '"') {
                return string();
            }
            if (text.startsWith("true", at)) {
                at += 4;
                return Boolean.TRUE;
            }
            if (text.startsWith("false", at)) {
                at += 5;
                return Boolean.FALSE;
            }
            if (text.startsWith("null", at)) {
                at += 4;
                return null;
            }
            int start = at;
            while (at < text.length() && "+-0123456789.eE".indexOf(text.charAt(at)) >= 0) {
                at++;
            }
            String number = text.substring(start, at);
            return number.contains(".") || number.contains("e") || number.contains("E")
                    ? (Object) Double.parseDouble(number) : (Object) Long.parseLong(number);
        }

        private String string() {
            expect('"');
            StringBuilder out = new StringBuilder();
            while (true) {
                char c = text.charAt(at++);
                if (c == '"') {
                    return out.toString();
                }
                if (c == '\\') {
                    char escaped = text.charAt(at++);
                    switch (escaped) {
                        case 'n' -> out.append('\n');
                        case 't' -> out.append('\t');
                        case 'r' -> out.append('\r');
                        case 'b' -> out.append('\b');
                        case 'f' -> out.append('\f');
                        case 'u' -> {
                            out.append((char) Integer.parseInt(text.substring(at, at + 4), 16));
                            at += 4;
                        }
                        default -> out.append(escaped);
                    }
                } else {
                    out.append(c);
                }
            }
        }

        private void expect(char c) {
            if (text.charAt(at) != c) {
                throw new IllegalStateException("expected '" + c + "' at " + at);
            }
            at++;
        }

        private void space() {
            while (at < text.length() && Character.isWhitespace(text.charAt(at))) {
                at++;
            }
        }
    }
}
