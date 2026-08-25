/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A deliberately small, bounded JSON parser used only for trusted-session response decoding. */
final class StrictJsonParser {
    static final int MAX_INPUT_BYTES = 65_536;
    static final int MAX_DEPTH = 12;
    static final int MAX_VALUES = 256;
    static final int MAX_OBJECT_MEMBERS = 256;
    static final int MAX_STRING_CHARS = 32_768;
    static final int MAX_TOTAL_STRING_CHARS = 65_536;
    static final int MAX_NUMBER_CHARS = 128;

    private final String input;
    private int offset;
    private int values;
    private int members;
    private int totalStringCharacters;

    private StrictJsonParser(String input) {
        this.input = input;
    }

    static Object parse(byte[] utf8) throws JsonFormatException {
        if (utf8 == null) {
            throw new JsonFormatException("JSON input is missing");
        }
        if (utf8.length > MAX_INPUT_BYTES) {
            throw new JsonFormatException("JSON input exceeds 64 KiB");
        }
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(utf8))
                    .toString();
        } catch (CharacterCodingException exception) {
            throw new JsonFormatException("JSON is not valid UTF-8");
        }
        StrictJsonParser parser = new StrictJsonParser(text);
        parser.skipWhitespace();
        Object result = parser.readValue(0);
        parser.skipWhitespace();
        if (parser.offset != parser.input.length()) {
            throw parser.error("trailing content");
        }
        return result;
    }

    private Object readValue(int depth) throws JsonFormatException {
        if (depth > MAX_DEPTH) {
            throw error("maximum nesting depth exceeded");
        }
        values++;
        if (values > MAX_VALUES) {
            throw error("maximum value count exceeded");
        }
        if (offset >= input.length()) {
            throw error("expected a value");
        }
        return switch (input.charAt(offset)) {
            case '{' -> readObject(depth);
            case '[' -> readArray(depth);
            case '"' -> readString();
            case 't' -> readLiteral("true", Boolean.TRUE);
            case 'f' -> readLiteral("false", Boolean.FALSE);
            case 'n' -> readLiteral("null", null);
            default -> readNumber();
        };
    }

    private Map<String, Object> readObject(int depth) throws JsonFormatException {
        offset++;
        skipWhitespace();
        Map<String, Object> result = new LinkedHashMap<>();
        if (take('}')) {
            return Collections.unmodifiableMap(result);
        }
        while (true) {
            if (offset >= input.length() || input.charAt(offset) != '"') {
                throw error("object key must be a string");
            }
            String key = readString();
            members++;
            if (members > MAX_OBJECT_MEMBERS) {
                throw error("maximum object member count exceeded");
            }
            if (result.containsKey(key)) {
                throw error("duplicate object key");
            }
            skipWhitespace();
            expect(':');
            skipWhitespace();
            result.put(key, readValue(depth + 1));
            skipWhitespace();
            if (take('}')) {
                return Collections.unmodifiableMap(result);
            }
            expect(',');
            skipWhitespace();
        }
    }

    private List<Object> readArray(int depth) throws JsonFormatException {
        offset++;
        skipWhitespace();
        List<Object> result = new ArrayList<>();
        if (take(']')) {
            return Collections.unmodifiableList(result);
        }
        while (true) {
            result.add(readValue(depth + 1));
            skipWhitespace();
            if (take(']')) {
                return Collections.unmodifiableList(result);
            }
            expect(',');
            skipWhitespace();
        }
    }

    private String readString() throws JsonFormatException {
        expect('"');
        StringBuilder result = new StringBuilder();
        while (offset < input.length()) {
            char character = input.charAt(offset++);
            if (character == '"') {
                validateSurrogates(result);
                totalStringCharacters += result.length();
                if (totalStringCharacters > MAX_TOTAL_STRING_CHARS) {
                    throw error("aggregate string limit exceeded");
                }
                return result.toString();
            }
            if (character == '\\') {
                if (offset >= input.length()) {
                    throw error("unterminated escape sequence");
                }
                char escaped = input.charAt(offset++);
                switch (escaped) {
                    case '"', '\\', '/' -> result.append(escaped);
                    case 'b' -> result.append('\b');
                    case 'f' -> result.append('\f');
                    case 'n' -> result.append('\n');
                    case 'r' -> result.append('\r');
                    case 't' -> result.append('\t');
                    case 'u' -> result.append(readUnicodeEscape());
                    default -> throw error("invalid escape sequence");
                }
            } else {
                if (character <= 0x1f) {
                    throw error("unescaped control character");
                }
                result.append(character);
            }
            if (result.length() > MAX_STRING_CHARS) {
                throw error("string limit exceeded");
            }
        }
        throw error("unterminated string");
    }

    private char readUnicodeEscape() throws JsonFormatException {
        if (offset + 4 > input.length()) {
            throw error("incomplete Unicode escape");
        }
        int value = 0;
        for (int count = 0; count < 4; count++) {
            int digit = Character.digit(input.charAt(offset++), 16);
            if (digit < 0) {
                throw error("invalid Unicode escape");
            }
            value = (value << 4) | digit;
        }
        return (char) value;
    }

    private Object readLiteral(String literal, Object value) throws JsonFormatException {
        if (!input.startsWith(literal, offset)) {
            throw error("invalid literal");
        }
        offset += literal.length();
        return value;
    }

    private BigDecimal readNumber() throws JsonFormatException {
        int start = offset;
        take('-');
        if (take('0')) {
            if (offset < input.length() && isDigit(input.charAt(offset))) {
                throw error("number has a leading zero");
            }
        } else {
            requireDigits();
        }
        if (take('.')) {
            requireDigits();
        }
        if (offset < input.length() && (input.charAt(offset) == 'e' || input.charAt(offset) == 'E')) {
            offset++;
            if (offset < input.length() && (input.charAt(offset) == '+' || input.charAt(offset) == '-')) {
                offset++;
            }
            requireDigits();
        }
        int length = offset - start;
        if (length == 0 || length > MAX_NUMBER_CHARS) {
            throw error("invalid or oversized number");
        }
        try {
            return new BigDecimal(input.substring(start, offset));
        } catch (NumberFormatException exception) {
            throw error("invalid number");
        }
    }

    private void requireDigits() throws JsonFormatException {
        int start = offset;
        while (offset < input.length() && isDigit(input.charAt(offset))) {
            offset++;
        }
        if (start == offset) {
            throw error("expected a digit");
        }
    }

    private void skipWhitespace() {
        while (offset < input.length()) {
            char character = input.charAt(offset);
            if (character != ' ' && character != '\t' && character != '\r' && character != '\n') {
                return;
            }
            offset++;
        }
    }

    private boolean take(char expected) {
        if (offset < input.length() && input.charAt(offset) == expected) {
            offset++;
            return true;
        }
        return false;
    }

    private void expect(char expected) throws JsonFormatException {
        if (!take(expected)) {
            throw error("expected '" + expected + "'");
        }
    }

    private static boolean isDigit(char character) {
        return character >= '0' && character <= '9';
    }

    private void validateSurrogates(CharSequence sequence) throws JsonFormatException {
        for (int index = 0; index < sequence.length(); index++) {
            char character = sequence.charAt(index);
            if (Character.isHighSurrogate(character)) {
                if (index + 1 >= sequence.length() || !Character.isLowSurrogate(sequence.charAt(index + 1))) {
                    throw error("unpaired high surrogate");
                }
                index++;
            } else if (Character.isLowSurrogate(character)) {
                throw error("unpaired low surrogate");
            }
        }
    }

    private JsonFormatException error(String detail) {
        return new JsonFormatException(detail + " at character " + offset);
    }

    static final class JsonFormatException extends Exception {
        private static final long serialVersionUID = 1L;

        JsonFormatException(String message) {
            super(message);
        }
    }
}
