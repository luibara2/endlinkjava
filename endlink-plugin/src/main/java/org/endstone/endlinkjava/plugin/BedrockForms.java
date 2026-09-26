/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A Bedrock form, read out of the JSON a backend sends, in the only shape Java can draw.
 *
 * <p>Bedrock servers ask a player questions with a form: a title, a line of text, and a list of
 * buttons, rendered by the client from JSON the server writes. It is how a Bedrock server offers any
 * choice at all - which game to join, whether to confirm, which kit to take - so a player with no
 * form is a player who cannot answer any of them.
 *
 * <p>Java asks the same question with a **dialog**, which is the same screen: a title, a line of
 * text, and a list of buttons. This reads the form; {@link org.endstone.endlinkjava.protocol.latest.Java776Dialog}
 * writes the dialog.
 *
 * <p>Only the two forms that are lists of choices are read. A {@code custom_form} - text fields,
 * sliders, dropdowns - is a dialogue rather than a menu and has no honest counterpart here; it is
 * named in the log and answered as cancelled, so the backend is not left waiting on a player who was
 * never asked.
 *
 * <p>The parser is deliberately its own: this project takes no third-party runtime dependency, and
 * the input is written by whatever server the player is on, so it is bounded in depth, in length and
 * in the number of buttons before any of it is believed.
 */
final class BedrockForms {
    /** Nesting depth a form is allowed. Real ones reach three; this is a hostile-input bound. */
    private static final int MAX_DEPTH = 16;
    /** The most buttons a form may offer. Java's largest chest window holds 54 slots. */
    static final int MAX_BUTTONS = 54;
    /** The longest form JSON that will be read at all. */
    private static final int MAX_JSON_CHARACTERS = 262_144;
    /** The longest a title, a body or one button label may be. */
    private static final int MAX_LABEL_CHARACTERS = 512;

    private BedrockForms() {
    }

    /**
     * A form that can be drawn as a menu: a title, a line of text under it, and the choices.
     *
     * <p>{@code content} is empty for a form that asks its question in the title alone.
     */
    record Menu(String title, String content, List<String> buttons) {
        Menu {
            buttons = List.copyOf(buttons);
        }
    }

    /**
     * Reads one form, or empty for one this cannot draw.
     *
     * <p>Empty covers three different things and deliberately does not distinguish them: a form of a
     * kind with no counterpart, a form with no choices in it, and JSON that is not a form at all.
     * All three end the same way - the player is not shown something made up, and the backend is
     * told the form was dismissed.
     */
    static Optional<Menu> readMenu(String json) {
        if (json == null || json.length() > MAX_JSON_CHARACTERS) {
            return Optional.empty();
        }
        Object parsed;
        try {
            parsed = new Json(json).readDocument();
        } catch (IllegalArgumentException malformed) {
            return Optional.empty();
        }
        if (!(parsed instanceof java.util.Map<?, ?> form)) {
            return Optional.empty();
        }
        String type = asString(form.get("type"));
        String title = label(form.get("title"));
        String content = label(form.get("content"));
        List<String> buttons = new ArrayList<>();
        if ("form".equals(type)) {
            // Older servers call the list buttons and fill it with plain strings; newer ones call
            // it elements and mark each entry's kind, because the same list can hold things that are
            // not buttons. Both are in the wild, and a translation that knew only one of them would
            // read half the servers there are as offering no choices at all.
            Object listed = form.get("buttons") instanceof List<?>
                    ? form.get("buttons")
                    : form.get("elements");
            if (!(listed instanceof List<?> elements)) {
                return Optional.empty();
            }
            for (Object element : elements) {
                if (!(element instanceof java.util.Map<?, ?> button)) {
                    continue;
                }
                Object kind = button.get("type");
                if (kind != null && !"button".equals(asString(kind))) {
                    continue;
                }
                buttons.add(label(button.get("text")));
                if (buttons.size() >= MAX_BUTTONS) {
                    break;
                }
            }
        } else if ("modal".equals(type)) {
            // Two named buttons rather than a list, and the answer is a boolean rather than an index
            // - which is why the caller has to know which kind it answered.
            buttons.add(label(form.get("button1")));
            buttons.add(label(form.get("button2")));
        } else {
            return Optional.empty();
        }
        if (buttons.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Menu(title, content, buttons));
    }

    /** Whether a form's answer is a button index or a yes/no, which the two kinds differ on. */
    static boolean isModal(String json) {
        if (json == null || json.length() > MAX_JSON_CHARACTERS) {
            return false;
        }
        try {
            return new Json(json).readDocument() instanceof java.util.Map<?, ?> form
                    && "modal".equals(asString(form.get("type")));
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }

    /**
     * One piece of text out of a form, which is not always a string.
     *
     * <p>Bedrock writes a label either as a plain string or as a {@code rawtext} array of pieces to
     * be run together, and both are common. Either way it comes back as the text a player should
     * read, section codes and all - turning those into a Java component is {@link BedrockChatText}'s
     * job and is done later, on the way out.
     */
    private static String label(Object value) {
        if (value instanceof String text) {
            return trim(text);
        }
        if (value instanceof java.util.Map<?, ?> object) {
            Object rawtext = object.get("rawtext");
            if (rawtext instanceof List<?> pieces) {
                StringBuilder joined = new StringBuilder();
                for (Object piece : pieces) {
                    if (piece instanceof java.util.Map<?, ?> part) {
                        String text = asString(part.get("text"));
                        if (text != null) {
                            joined.append(text);
                        }
                    }
                    if (joined.length() > MAX_LABEL_CHARACTERS) {
                        break;
                    }
                }
                return trim(joined.toString());
            }
            String text = asString(object.get("text"));
            if (text != null) {
                return trim(text);
            }
        }
        return "";
    }

    private static String trim(String text) {
        return text.length() <= MAX_LABEL_CHARACTERS
                ? text
                : text.substring(0, MAX_LABEL_CHARACTERS);
    }

    private static String asString(Object value) {
        return value instanceof String text ? text : null;
    }

    /**
     * Enough JSON to read a form, and no more.
     *
     * <p>Objects come back as {@link java.util.LinkedHashMap}, arrays as {@link ArrayList}, strings
     * as {@link String}, numbers as {@link Double}, and the three literals as themselves. Anything
     * malformed, over-deep, or trailing is an {@link IllegalArgumentException} - the caller treats
     * every one of those the same way, as a form it cannot draw.
     */
    /**
     * A JSON document read with the same small reader forms use: maps, lists, strings, doubles and
     * literals. For other Bedrock JSON this side has to read, such as a skin's geometry.
     *
     * @throws IllegalArgumentException for anything malformed or over-deep
     */
    static Object parseJson(String json) {
        return new Json(json).readDocument();
    }

    private static final class Json {
        private final String source;
        private int at;

        private Json(String source) {
            this.source = source;
        }

        private Object readDocument() {
            Object value = readValue(0);
            skipWhitespace();
            if (at != source.length()) {
                throw new IllegalArgumentException("trailing text after the document");
            }
            return value;
        }

        private Object readValue(int depth) {
            if (depth > MAX_DEPTH) {
                throw new IllegalArgumentException("too deeply nested");
            }
            skipWhitespace();
            char next = peek();
            return switch (next) {
                case '{' -> readObject(depth);
                case '[' -> readArray(depth);
                case '"' -> readString();
                case 't' -> readLiteral("true", Boolean.TRUE);
                case 'f' -> readLiteral("false", Boolean.FALSE);
                case 'n' -> readLiteral("null", null);
                default -> readNumber();
            };
        }

        private Object readObject(int depth) {
            expect('{');
            java.util.Map<String, Object> object = new java.util.LinkedHashMap<>();
            skipWhitespace();
            if (peek() == '}') {
                at++;
                return object;
            }
            while (true) {
                skipWhitespace();
                String name = readString();
                skipWhitespace();
                expect(':');
                object.put(name, readValue(depth + 1));
                skipWhitespace();
                char next = read();
                if (next == '}') {
                    return object;
                }
                if (next != ',') {
                    throw new IllegalArgumentException("expected , or } in an object");
                }
            }
        }

        private Object readArray(int depth) {
            expect('[');
            List<Object> values = new ArrayList<>();
            skipWhitespace();
            if (peek() == ']') {
                at++;
                return values;
            }
            while (true) {
                values.add(readValue(depth + 1));
                skipWhitespace();
                char next = read();
                if (next == ']') {
                    return values;
                }
                if (next != ',') {
                    throw new IllegalArgumentException("expected , or ] in an array");
                }
            }
        }

        private String readString() {
            expect('"');
            StringBuilder text = new StringBuilder();
            while (true) {
                char next = read();
                if (next == '"') {
                    return text.toString();
                }
                if (next != '\\') {
                    text.append(next);
                    continue;
                }
                char escape = read();
                switch (escape) {
                    case '"', '\\', '/' -> text.append(escape);
                    case 'b' -> text.append('\b');
                    case 'f' -> text.append('\f');
                    case 'n' -> text.append('\n');
                    case 'r' -> text.append('\r');
                    case 't' -> text.append('\t');
                    case 'u' -> {
                        if (at + 4 > source.length()) {
                            throw new IllegalArgumentException("truncated unicode escape");
                        }
                        text.append((char) Integer.parseInt(source.substring(at, at + 4), 16));
                        at += 4;
                    }
                    default -> throw new IllegalArgumentException("unknown escape");
                }
            }
        }

        private Object readNumber() {
            int start = at;
            while (at < source.length() && "+-.eE0123456789".indexOf(source.charAt(at)) >= 0) {
                at++;
            }
            if (start == at) {
                throw new IllegalArgumentException("expected a value");
            }
            try {
                return Double.valueOf(source.substring(start, at));
            } catch (NumberFormatException malformed) {
                throw new IllegalArgumentException("malformed number", malformed);
            }
        }

        private Object readLiteral(String literal, Object value) {
            if (!source.startsWith(literal, at)) {
                throw new IllegalArgumentException("expected " + literal);
            }
            at += literal.length();
            return value;
        }

        private void skipWhitespace() {
            while (at < source.length() && Character.isWhitespace(source.charAt(at))) {
                at++;
            }
        }

        private char peek() {
            if (at >= source.length()) {
                throw new IllegalArgumentException("ended early");
            }
            return source.charAt(at);
        }

        private char read() {
            char next = peek();
            at++;
            return next;
        }

        private void expect(char expected) {
            if (read() != expected) {
                throw new IllegalArgumentException("expected " + expected);
            }
        }
    }
}
