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

    /** What Bedrock puts in front of a translation key, and the character every key is built around. */
    private static final char KEY_MARK = '%';
    private static final char KEY_SEPARATOR = '.';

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
        return build(message, source, null);
    }

    /**
     * Converts one Bedrock message that the receiving client is meant to localise.
     *
     * <p>A join notice, a death, a refused command: Bedrock sends these as a key with a percent sign
     * in front of it, inside an otherwise ordinary styled string, and its own client substitutes the
     * translation where the key stands. A Java client does not, so passing the string through shows
     * the player {@code %multiplayer.player.joined} where the sentence should be.
     *
     * @param parameters the packet's own arguments, empty when it carries none
     */
    static Java776Text convert(String message, String source, List<String> parameters) {
        List<Java776Text> arguments = new ArrayList<>(parameters.size());
        for (String parameter : parameters) {
            arguments.add(argument(parameter));
        }
        return build(message, source, arguments);
    }

    /**
     * The message, and the speaker in front of it.
     *
     * <p>{@code arguments} is null for a message that is text rather than something to localise, and
     * that distinction runs all the way down: it is what keeps a percent sign in ordinary chat from
     * being read as a key.
     */
    private static Java776Text build(String message, String source, List<Java776Text> arguments) {
        Java776Text body = parse(message == null ? "" : message, arguments);
        if (source == null || source.isBlank()) {
            return body;
        }
        // A speaker's own name carries section codes as often as the message does.
        List<Java776Text> parts = new ArrayList<>();
        parts.add(parse(source, null));
        parts.add(Java776Text.literal("> "));
        parts.add(body);
        return Java776Text.literal("<").withExtra(parts);
    }

    /** One message, taken as rawtext when it is one and as styled plain text otherwise. */
    private static Java776Text parse(String message, List<Java776Text> arguments) {
        String trimmed = message.strip();
        if (trimmed.startsWith("{") && trimmed.contains("\"rawtext\"")) {
            List<Java776Text> parts = rawText(trimmed, false);
            if (!parts.isEmpty()) {
                return Java776Text.literal("").withExtra(parts);
            }
        }
        if (arguments != null && isBareKey(trimmed)) {
            return translated(trimmed, arguments);
        }
        return styled(message, arguments);
    }

    private static Java776Text argument(String text) {
        return styled(text, text.startsWith("%") ? List.of() : null);
    }

    private static boolean isBareKey(String message) {
        return keyEnd(message, 0) == message.length()
                && (BedrockLang.pattern(message) != null || message.startsWith("death."));
    }

    /**
     * Flattens a {@code rawtext} document into components.
     *
     * <p>Deliberately a scanner rather than a JSON parse: this runs on text a backend controls, the
     * only shapes that matter are {@code text} and {@code translate} with {@code with}, and anything
     * it cannot make sense of falls back to showing the message as written rather than failing.
     */
    private static List<Java776Text> rawText(String json, boolean asArguments) {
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
        Style style = new Style();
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
                parts.add(asArguments ? argument(text) : styled(text, null, style));
            } else if (translate != null) {
                // The key is not always the whole field: a backend writes its colour in front of it,
                // as "\u00a7e%multiplayer.player.joined", and Bedrock's own client styles the line and
                // translates what follows the percent sign. Read whole, that becomes a key nothing
                // can resolve, and the player is shown the key.
                List<Java776Text> arguments = arguments(entry);
                String pattern = BedrockLang.pattern(translate);
                if (pattern != null && arguments.isEmpty() && pattern.indexOf(SECTION) >= 0) {
                    parts.add(styled(pattern.replace("%%", "%"), null, style));
                    cursor = objectEnd + 1;
                    continue;
                }
                parts.add(translate.indexOf(KEY_MARK) >= 0 || translate.indexOf(SECTION) >= 0
                        ? styled(translate, arguments, style)
                        : style.apply(translated(translate, arguments)));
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
            return end < 0 ? List.of() : rawText(entry.substring(nested, end + 1), true);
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
            parts.add(argument(body.substring(quote + 1, close)));
            cursor = close + 1;
        }
        return parts;
    }

    /** Splits plain text on its section codes, one component per styled run. */
    private static Java776Text styled(String text, List<Java776Text> arguments) {
        return styled(text, arguments, new Style());
    }

    private static final class Style {
        private String color;
        private boolean bold;
        private boolean italic;
        private boolean underlined;
        private boolean strikethrough;
        private boolean obfuscated;

        private boolean plain() {
            return color == null && !bold && !italic && !underlined && !strikethrough && !obfuscated;
        }

        private Java776Text apply(Java776Text text) {
            return plain() ? text
                    : text.withColor(color).withFormats(bold, italic, underlined, strikethrough, obfuscated);
        }
    }

    private static Java776Text styled(String text, List<Java776Text> arguments, Style style) {
        if (text.indexOf(SECTION) < 0 && arguments == null && style.plain()) {
            return Java776Text.literal(text);
        }
        List<Java776Text> runs = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        String color = style.color;
        boolean bold = style.bold;
        boolean italic = style.italic;
        boolean underlined = style.underlined;
        boolean strikethrough = style.strikethrough;
        boolean obfuscated = style.obfuscated;
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character != SECTION || index + 1 >= text.length()) {
                current.append(character);
                continue;
            }
            char code = Character.toLowerCase(text.charAt(++index));
            if (current.length() > 0) {
                addRun(runs, current.toString(), arguments,
                        color, bold, italic, underlined, strikethrough, obfuscated);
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
                        color = resolved;
                    }
                }
            }
        }
        if (current.length() > 0) {
            addRun(runs, current.toString(), arguments,
                    color, bold, italic, underlined, strikethrough, obfuscated);
        }
        style.color = color;
        style.bold = bold;
        style.italic = italic;
        style.underlined = underlined;
        style.strikethrough = strikethrough;
        style.obfuscated = obfuscated;
        if (runs.isEmpty()) {
            return Java776Text.literal("");
        }
        if (runs.size() == 1) {
            return runs.get(0);
        }
        return Java776Text.literal("").withExtra(runs);
    }

    /**
     * Adds one styled run, splitting out the translation keys inside it.
     *
     * <p>A null {@code arguments} means the message is not one the client localises, and the run
     * stays a literal whatever it contains - which matters, because an ordinary chat line may hold a
     * percent sign and must not have part of it read as a key.
     *
     * <p>A key is a percent sign followed by letters, digits, dots, dashes or underscores, and only
     * when it contains a dot: every key the two editions share is dotted, and requiring one keeps a
     * percentage inside a localised sentence from swallowing the word after it.
     */
    private static void addRun(
            List<Java776Text> runs,
            String text,
            List<Java776Text> arguments,
            String color,
            boolean bold,
            boolean italic,
            boolean underlined,
            boolean strikethrough,
            boolean obfuscated
    ) {
        if (arguments == null) {
            runs.add(Java776Text.literal(text)
                    .withColor(color)
                    .withFormats(bold, italic, underlined, strikethrough, obfuscated));
            return;
        }
        int cursor = 0;
        while (cursor < text.length()) {
            int percent = text.indexOf(KEY_MARK, cursor);
            int end = percent < 0 ? -1 : keyEnd(text, percent + 1);
            if (end < 0) {
                break;
            }
            if (percent > cursor) {
                runs.add(Java776Text.literal(text.substring(cursor, percent))
                        .withColor(color)
                        .withFormats(bold, italic, underlined, strikethrough, obfuscated));
            }
            runs.add(translated(text.substring(percent + 1, end), arguments)
                    .withColor(color)
                    .withFormats(bold, italic, underlined, strikethrough, obfuscated));
            cursor = end;
        }
        if (cursor < text.length()) {
            runs.add(Java776Text.literal(text.substring(cursor))
                    .withColor(color)
                    .withFormats(bold, italic, underlined, strikethrough, obfuscated));
        }
    }

    static Java776Text translated(String key, List<Java776Text> arguments) {
        Java776Text text = Java776Text.translatable(BedrockLang.key(key), arguments);
        String pattern = BedrockLang.pattern(key);
        return pattern == null ? text : text.withFallback(pattern);
    }

    /** The end of a translation key starting at {@code from}, or -1 when there is no key there. */
    private static int keyEnd(String text, int from) {
        int index = from;
        boolean dotted = false;
        while (index < text.length()) {
            char character = text.charAt(index);
            if (character == KEY_SEPARATOR) {
                dotted = true;
            } else if (!Character.isLetterOrDigit(character) && character != '_' && character != '-') {
                break;
            }
            index++;
        }
        // A trailing dot ends a sentence rather than a key, so it is not part of one.
        while (index > from && text.charAt(index - 1) == KEY_SEPARATOR) {
            index--;
        }
        return dotted && index > from ? index : -1;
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
                if (escaped == 'u' && index + 4 < entry.length()) {
                    try {
                        value.append((char) Integer.parseUnsignedInt(entry, index + 1, index + 5, 16));
                        index += 4;
                        continue;
                    } catch (NumberFormatException malformed) {
                        value.append(escaped);
                        continue;
                    }
                }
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
