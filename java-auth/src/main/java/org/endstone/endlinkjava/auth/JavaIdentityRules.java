/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

import java.util.UUID;
import java.util.regex.Pattern;

final class JavaIdentityRules {
    static final int MAX_USERNAME_CHARS = 16;
    static final int MAX_PROPERTY_COUNT = 16;
    static final int MAX_PROPERTY_NAME_CHARS = 64;
    static final int MAX_PROPERTY_VALUE_CHARS = 32_768;
    static final int MAX_PROPERTY_SIGNATURE_CHARS = 8_192;
    static final int MAX_TOTAL_PROPERTY_CHARS = 65_536;

    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final Pattern PROPERTY_NAME = Pattern.compile("[A-Za-z0-9_.-]{1,64}");
    private static final Pattern SESSION_PROFILE_UUID = Pattern.compile("[0-9a-f]{32}");
    private static final UUID NIL_UUID = new UUID(0L, 0L);

    private JavaIdentityRules() {
    }

    static String requireUsername(String username) {
        if (username == null || !USERNAME.matcher(username).matches()) {
            throw new IllegalArgumentException("Java username must contain 3-16 ASCII letters, digits, or underscores");
        }
        return username;
    }

    static UUID requireProfileId(UUID profileId) {
        if (profileId == null) {
            throw new NullPointerException("profileId");
        }
        if (NIL_UUID.equals(profileId)) {
            throw new IllegalArgumentException("profileId must not be the nil UUID");
        }
        return profileId;
    }

    static UUID parseProfileId(String text) {
        if (text == null || !SESSION_PROFILE_UUID.matcher(text).matches()) {
            throw new IllegalArgumentException("session profile id must contain exactly 32 lowercase hex digits");
        }
        String canonical = text.substring(0, 8) + "-" + text.substring(8, 12) + "-" + text.substring(12, 16)
                + "-" + text.substring(16, 20) + "-" + text.substring(20);
        return requireProfileId(UUID.fromString(canonical));
    }

    static String requirePropertyName(String name) {
        if (name == null || !PROPERTY_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("property name must contain 1-64 safe ASCII characters");
        }
        return name;
    }

    static String requireBoundedText(String value, String field, int maximum, boolean allowEmpty) {
        if (value == null) {
            throw new NullPointerException(field);
        }
        if ((!allowEmpty && value.isEmpty()) || value.length() > maximum) {
            throw new IllegalArgumentException(field + " has an invalid length");
        }
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character <= 0x1f || character == 0x7f) {
                throw new IllegalArgumentException(field + " contains a control character");
            }
            if (Character.isHighSurrogate(character)) {
                if (index + 1 >= value.length() || !Character.isLowSurrogate(value.charAt(index + 1))) {
                    throw new IllegalArgumentException(field + " contains an unpaired surrogate");
                }
                index++;
            } else if (Character.isLowSurrogate(character)) {
                throw new IllegalArgumentException(field + " contains an unpaired surrogate");
            }
        }
        return value;
    }
}
