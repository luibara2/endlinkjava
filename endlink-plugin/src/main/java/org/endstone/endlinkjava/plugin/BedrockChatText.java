/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns a Bedrock chat message into a Java text component.
 *
 * <p>Two things make a Bedrock message unreadable when it is passed through as a string. It styles
 * text with section-sign codes, which a Java 776 client does not interpret inside a component and
 * renders as {@code §r} in the middle of the sentence. And a server-generated message - a join, a
 * death, anything the client is meant to localise - arrives as a {@code rawtext} JSON document,
 * which without this comes out as its own source code.
 *
 * <p>Translation keys are kept as keys rather than resolved here. The two editions share most
 * vanilla keys, so the receiving client localises the message into the player's own language; a key
 * it does not know renders as the key, which is what vanilla Java does with an unknown key anyway.
 */
final class BedrockChatText {
    private static final char SECTION = '§';

    /**
     * Section-sign codes, indexed by the character that follows the sign. Java's own sixteen come
     * first; the codes past {@code f} are Bedrock-only material colours with no Java equivalent, and
     * they take the nearest one rather than being dropped, so the text stays readable.
     */
    private static String colorFor(char code) {
        return switch (Character.toLowerCase(code)) {
            case '0' -> "black";
            case '1' -> "dark_blue";
            case '2' -> "dark_green";
            case '3' -> "dark_aqua";
            case '4' -> "dark_red";
            case '5' -> "dark_purple";
            case '6' -> "gold";
            case '7' -> "gray";
            case '8' -> "dark_gray";
            case '9' -> "blue";
            case 'a' -> "green";
            case 'b' -> "aqua";
            case 'c' -> "red";
            case 'd' -> "light_purple";
            case 'e' -> "yellow";
            case 'f' -> "white";
            case 'g' -> "gold";          // minecoin gold
            case 'h' -> "gray";          // material quartz
            case 'i' -> "gray";          // material iron
            case 'j' -> "dark_gray";     // material netherite
            case 'p' -> "gold";          // material gold
            case 'q' -> "dark_green";    // material emerald
            case 's' -> "aqua";          // material diamond
            case 't' -> "dark_blue";     // material lapis
            case 'u' -> "dark_purple";   // material amethyst
            case 'v' -> "gold";          // material copper
            default -> null;
        };
    }

    private BedrockChatText() {
    }

    /**
     * Converts one Bedrock message, optionally spoken by {@code source}.
     *
     * @param source the speaker's name, or null/blank for a message with no speaker
     */
    static Java776Text convert(String message, String source) {
        Java776Text body = parse(message == null ? "" : message);
        if (source == null || source.isBlank()) {
            return body;
        }
        // A speaker's own name carries section codes as often as the message does.
        List<Java776Text> parts = new ArrayList<>();
        parts.add(parse(source));
        parts.add(Java776Text.literal("> "));
        parts.add(body);
        return Java776Text.literal("<").withExtra(parts);
    }

    /** One message, taken as rawtext when it is one and as styled plain text otherwise. */
    private static Java776Text parse(String message) {
        String trimmed = message.strip();
        if (trimmed.startsWith("{") && trimmed.contains("\"rawtext\"")) {
            List<Java776Text> parts = rawText(trimmed);
            if (!parts.isEmpty()) {
                return Java776Text.literal("").withExtra(parts);
            }
        }
        return styled(message);
    }

    /**
     * Flattens a {@code rawtext} document into components.
     *
     * <p>Deliberately a scanner rather than a JSON parse: this runs on text a backend controls, the
     * only shapes that matter are {@code text} and {@code translate} with {@code with}, and anything
     * it cannot make sense of falls back to showing the message as written rather than failing.
     */
    private static List<Java776Text> rawText(String json) {
        List<Java776Text> parts = new ArrayList<>();
        int at = json.indexOf("\"rawtext\"");
        if (at < 0) {
            return parts;
        }
        int arrayStart = json.indexOf('[', at);
        if (arrayStart < 0) {
            return parts;
        }
        int arrayEnd = matching(json, arrayStart, '[', ']');
        if (arrayEnd < 0) {
            return parts;
        }
        int cursor = arrayStart + 1;
        while (cursor < arrayEnd) {
            int objectStart = json.indexOf('{', cursor);
            if (objectStart < 0 || objectStart > arrayEnd) {
                break;
            }
            int objectEnd = matching(json, objectStart, '{', '}');
            if (objectEnd < 0) {
                break;
            }
            String entry = json.substring(objectStart, objectEnd + 1);
            String text = field(entry, "text");
            String translate = field(entry, "translate");
            if (text != null) {
                parts.add(styled(text));
            } else if (translate != null) {
                // Bedrock writes its keys with a leading percent sign; Java's are bare.
                String key = translate.startsWith("%") ? translate.substring(1) : translate;
                parts.add(Java776Text.translatable(key, arguments(entry)));
            }
            cursor = objectEnd + 1;
        }
        return parts;
    }

    /** The {@code with} arguments of one rawtext entry, themselves rawtext or a plain array. */
    private static List<Java776Text> arguments(String entry) {
        int at = entry.indexOf("\"with\"");
        if (at < 0) {
            return List.of();
        }
        int nested = entry.indexOf('{', at);
        int array = entry.indexOf('[', at);
        if (nested >= 0 && (array < 0 || nested < array)) {
            int end = matching(entry, nested, '{', '}');
            return end < 0 ? List.of() : rawText(entry.substring(nested, end + 1));
        }
        if (array < 0) {
            return List.of();
        }
        int end = matching(entry, array, '[', ']');
        if (end < 0) {
            return List.of();
        }
        List<Java776Text> parts = new ArrayList<>();
        String body = entry.substring(array + 1, end);
        int cursor = 0;
        while (true) {
            int quote = body.indexOf('"', cursor);
            if (quote < 0) {
                break;
            }
            int close = body.indexOf('"', quote + 1);
            if (close < 0) {
                break;
            }
            parts.add(styled(body.substring(quote + 1, close)));
            cursor = close + 1;
        }
        return parts;
    }

    /** Splits plain text on its section codes, one component per styled run. */
    private static Java776Text styled(String text) {
        if (text.indexOf(SECTION) < 0) {
            return Java776Text.literal(text);
        }
        List<Java776Text> runs = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        String color = null;
        boolean bold = false;
        boolean italic = false;
        boolean underlined = false;
        boolean strikethrough = false;
        boolean obfuscated = false;
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character != SECTION || index + 1 >= text.length()) {
                current.append(character);
                continue;
            }
            char code = Character.toLowerCase(text.charAt(++index));
            if (current.length() > 0) {
                runs.add(Java776Text.literal(current.toString())
                        .withColor(color)
                        .withFormats(bold, italic, underlined, strikethrough, obfuscated));
                current.setLength(0);
            }
            switch (code) {
                case 'k' -> obfuscated = true;
                case 'l' -> bold = true;
                case 'm' -> strikethrough = true;
                case 'n' -> underlined = true;
                case 'o' -> italic = true;
                case 'r' -> {
                    color = null;
                    bold = false;
                    italic = false;
                    underlined = false;
                    strikethrough = false;
                    obfuscated = false;
                }
                default -> {
                    String resolved = colorFor(code);
                    if (resolved == null) {
                        // Not a code at all: keep both characters rather than eating them.
                        current.append(SECTION).append(text.charAt(index));
                    } else {
                        // A colour resets the formats alongside it, the way it does on both editions.
                        color = resolved;
                        bold = false;
                        italic = false;
                        underlined = false;
                        strikethrough = false;
                        obfuscated = false;
                    }
                }
            }
        }
        if (current.length() > 0) {
            runs.add(Java776Text.literal(current.toString())
                    .withColor(color)
                    .withFormats(bold, italic, underlined, strikethrough, obfuscated));
        }
        if (runs.isEmpty()) {
            return Java776Text.literal("");
        }
        if (runs.size() == 1) {
            return runs.get(0);
        }
        return Java776Text.literal("").withExtra(runs);
    }

    /**
     * One string field of {@code entry}, matched only at the entry's own level.
     *
     * <p>Depth matters: a translated message nests its arguments, so {@code {"translate":...,"with":
     * {"rawtext":[{"text":"Steve"}]}}} contains a {@code text} field that belongs to the argument
     * rather than to the entry. Matching it anywhere would read every translation as the literal
     * text of its own first argument.
     */
    private static String field(String entry, String name) {
        String quoted = '"' + name + '"';
        int at = -1;
        int depth = 0;
        boolean inString = false;
        for (int index = 0; index < entry.length(); index++) {
            char character = entry.charAt(index);
            if (inString) {
                if (character == '\\') {
                    index++;
                } else if (character == '"') {
                    inString = false;
                }
                continue;
            }
            if (character == '{' || character == '[') {
                depth++;
            } else if (character == '}' || character == ']') {
                depth--;
            } else if (character == '"') {
                if (depth == 1 && entry.startsWith(quoted, index)) {
                    at = index;
                    break;
                }
                inString = true;
            }
        }
        if (at < 0) {
            return null;
        }
        int colon = entry.indexOf(':', at + quoted.length());
        int quote = entry.indexOf('"', colon);
        if (colon < 0 || quote < 0) {
            return null;
        }
        StringBuilder value = new StringBuilder();
        for (int index = quote + 1; index < entry.length(); index++) {
            char character = entry.charAt(index);
            if (character == '\\' && index + 1 < entry.length()) {
                char escaped = entry.charAt(++index);
                value.append(switch (escaped) {
                    case 'n' -> '\n';
                    case 't' -> '\t';
                    default -> escaped;
                });
                continue;
            }
            if (character == '"') {
                return value.toString();
            }
            value.append(character);
        }
        return value.toString();
    }

    private static int matching(String text, int start, char open, char close) {
        int depth = 0;
        boolean inString = false;
        for (int index = start; index < text.length(); index++) {
            char character = text.charAt(index);
            if (inString) {
                if (character == '\\') {
                    index++;
                } else if (character == '"') {
                    inString = false;
                }
                continue;
            }
            if (character == '"') {
                inString = true;
            } else if (character == open) {
                depth++;
            } else if (character == close && --depth == 0) {
                return index;
            }
        }
        return -1;
    }
}
