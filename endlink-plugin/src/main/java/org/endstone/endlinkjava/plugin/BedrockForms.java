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
    record Menu(String title, String content, List<String> buttons, List<String> images) {
        Menu {
            buttons = List.copyOf(buttons);
            images = List.copyOf(images);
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
    enum Kind { NOTE, TEXT, TOGGLE, CHOICE, RANGE, FIXED }

    static final int MAX_ELEMENTS = 100;
    static final int MAX_OPTIONS = 512;
    static final int MAX_TEXT_CHARACTERS = 1_024;

    record Element(Kind kind, String label, String hint, List<String> options, Object initial,
            float start, float end, float step) {
        Element {
            options = List.copyOf(options);
        }

        static Element note(String label) {
            return new Element(Kind.NOTE, label, "", List.of(), null, 0, 0, 0);
        }

        static Element fixed(String label, Object value) {
            return new Element(Kind.FIXED, label, "", List.of(), value, 0, 0, 0);
        }
    }

    record CustomForm(String title, String submit, List<Element> elements) {
        CustomForm {
            elements = List.copyOf(elements);
        }

        String answer(java.util.Map<String, Object> given) {
            StringBuilder json = new StringBuilder("[");
            for (int index = 0; index < elements.size(); index++) {
                if (index > 0) {
                    json.append(',');
                }
                appendAnswer(json, elements.get(index), given.get(key(index)));
            }
            return json.append(']').toString();
        }

        static String key(int index) {
            return "e" + index;
        }
    }

    private static void appendAnswer(StringBuilder json, Element element, Object given) {
        Object initial = element.initial();
        switch (element.kind()) {
            case NOTE -> json.append("null");
            case FIXED -> json.append(number(((Number) initial).doubleValue()));
            case TEXT -> {
                String text = given instanceof String typed ? typed : (String) initial;
                appendString(json, text.length() <= MAX_TEXT_CHARACTERS
                        ? text : text.substring(0, MAX_TEXT_CHARACTERS));
            }
            case TOGGLE -> json.append(given instanceof Number flag
                    ? flag.intValue() != 0 : given instanceof String word
                    ? Boolean.parseBoolean(word) : (Boolean) initial);
            case CHOICE -> {
                int chosen = (Integer) initial;
                if (given instanceof String id && id.length() <= 4 && !id.isEmpty()
                        && id.chars().allMatch(digit -> digit >= '0' && digit <= '9')
                        && Integer.parseInt(id) < element.options().size()) {
                    chosen = Integer.parseInt(id);
                }
                json.append(chosen);
            }
            case RANGE -> {
                float value = given instanceof Number number && Float.isFinite(number.floatValue())
                        ? number.floatValue() : (Float) initial;
                double steps = Math.round((Math.max(element.start(), Math.min(element.end(), value))
                        - element.start()) / (double) element.step());
                json.append(number(Math.min(element.end(), element.start() + steps * element.step())));
            }
        }
    }

    private static String number(double value) {
        double rounded = Math.round(value * 10_000.0) / 10_000.0;
        return rounded == Math.rint(rounded) && Math.abs(rounded) < 1e15
                ? Long.toString((long) rounded) : Double.toString(rounded);
    }

    private static void appendString(StringBuilder json, String text) {
        json.append('"');
        for (int at = 0; at < text.length(); at++) {
            char next = text.charAt(at);
            if (next == '"' || next == '\\') {
                json.append('\\').append(next);
            } else if (next < 0x20 || next == 0x7f || Character.isSurrogate(next)) {
                json.append(String.format("\\u%04x", (int) next));
            } else {
                json.append(next);
            }
        }
        json.append('"');
    }

    static Optional<CustomForm> readCustomForm(String json) {
        if (json == null || json.length() > MAX_JSON_CHARACTERS) {
            return Optional.empty();
        }
        Object parsed;
        try {
            parsed = new Json(json).readDocument();
        } catch (IllegalArgumentException malformed) {
            return Optional.empty();
        }
        if (!(parsed instanceof java.util.Map<?, ?> form) || !"custom_form".equals(asString(form.get("type")))
                || !(form.get("content") instanceof List<?> content) || content.size() > MAX_ELEMENTS) {
            return Optional.empty();
        }
        List<Element> elements = new ArrayList<>(content.size());
        for (Object entry : content) {
            elements.add(entry instanceof java.util.Map<?, ?> fields ? readElement(fields) : Element.note(""));
        }
        String submit = label(form.get("submit"));
        return Optional.of(new CustomForm(label(form.get("title")), submit.isBlank() ? "Submit" : submit,
                elements));
    }

    private static Element readElement(java.util.Map<?, ?> fields) {
        String type = String.valueOf(asString(fields.get("type")));
        String text = label(fields.get("text"));
        Object chosen = fields.get("default");
        return switch (type) {
            case "input" -> new Element(Kind.TEXT, text, label(fields.get("placeholder")), List.of(),
                    chosen == null ? "" : label(chosen), 0, 0, 0);
            case "toggle" -> new Element(Kind.TOGGLE, text, "", List.of(), Boolean.TRUE.equals(chosen), 0, 0, 0);
            case "dropdown", "step_slider" -> {
                List<String> options = new ArrayList<>();
                Object listed = fields.get(type.equals("dropdown") ? "options" : "steps");
                if (listed instanceof List<?> values) {
                    for (Object value : values) {
                        if (options.size() < MAX_OPTIONS) {
                            options.add(label(value));
                        }
                    }
                }
                int initial = chosen instanceof Number number ? number.intValue() : 0;
                yield options.isEmpty()
                        ? Element.fixed(text, 0)
                        : new Element(Kind.CHOICE, text, "", options,
                                initial < 0 || initial >= options.size() ? 0 : initial, 0, 0, 0);
            }
            case "slider" -> {
                float start = decimal(fields.get("min"), 0F);
                float end = decimal(fields.get("max"), 100F);
                float step = decimal(fields.get("step"), 1F);
                if (!(start < end)) {
                    yield Element.fixed(text, start);
                }
                yield new Element(Kind.RANGE, text, "", List.of(),
                        Math.max(start, Math.min(end, decimal(chosen, start))), start, end,
                        step > 0 ? Math.min(step, end - start) : 1F);
            }
            default -> Element.note(text);
        };
    }

    private static float decimal(Object value, float otherwise) {
        return value instanceof Number number && Float.isFinite(number.floatValue())
                ? number.floatValue() : otherwise;
    }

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
        List<String> images = new ArrayList<>();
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
                    String note = label(button.get("text"));
                    if (!note.isBlank()) {
                        content = content.isBlank() ? note : content + "\n" + note;
                    }
                    continue;
                }
                buttons.add(label(button.get("text")));
                images.add(button.get("image") instanceof java.util.Map<?, ?> image
                        && "path".equals(asString(image.get("type")))
                        && asString(image.get("data")) != null ? asString(image.get("data")) : "");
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
        return Optional.of(new Menu(title, content, buttons, images));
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
    record NpcButton(int index, String name, int mode) {
        static final int PRESSED = 0;
        static final int ON_CLOSE = 1;
    }

    static java.util.List<NpcButton> readNpcButtons(String json) {
        java.util.List<NpcButton> buttons = new java.util.ArrayList<>();
        if (json == null || json.isBlank()) {
            return buttons;
        }
        Object read;
        try {
            read = parseJson(json);
        } catch (IllegalArgumentException exception) {
            return buttons;
        }
        if (read instanceof java.util.List<?> all) {
            for (int index = 0; index < all.size() && index < 256; index++) {
                if (all.get(index) instanceof java.util.Map<?, ?> action) {
                    buttons.add(new NpcButton(index,
                            action.get("button_name") instanceof String name ? name : "",
                            action.get("mode") instanceof Number mode ? mode.intValue() : 0));
                }
            }
        }
        return buttons;
    }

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
