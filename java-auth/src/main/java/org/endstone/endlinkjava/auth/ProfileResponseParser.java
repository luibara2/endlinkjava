/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class ProfileResponseParser {
    private ProfileResponseParser() {
    }

    static AuthenticatedProfile parse(byte[] body) throws AuthenticationException {
        try {
            Object value = StrictJsonParser.parse(body);
            Map<String, Object> profile = requireObject(value, "profile response");
            UUID profileId = JavaIdentityRules.parseProfileId(requireString(profile, "id"));
            String username = requireString(profile, "name");
            List<ProfileProperty> properties = profile.containsKey("properties")
                    ? parseProperties(profile.get("properties"))
                    : List.of();
            return new AuthenticatedProfile(profileId, username, properties);
        } catch (StrictJsonParser.JsonFormatException | IllegalArgumentException | ArithmeticException exception) {
            throw invalidResponse(exception);
        } catch (NullPointerException exception) {
            throw invalidResponse(exception);
        }
    }

    private static List<ProfileProperty> parseProperties(Object value) {
        if (value == null) {
            throw new IllegalArgumentException("properties must not be null");
        }
        if (!(value instanceof List<?> rawProperties)) {
            throw new IllegalArgumentException("properties must be an array");
        }
        if (rawProperties.size() > JavaIdentityRules.MAX_PROPERTY_COUNT) {
            throw new IllegalArgumentException("too many profile properties");
        }
        List<ProfileProperty> result = new ArrayList<>(rawProperties.size());
        for (Object rawProperty : rawProperties) {
            Map<String, Object> property = requireObject(rawProperty, "profile property");
            String signature = optionalString(property, "signature");
            result.add(new ProfileProperty(
                    requireString(property, "name"),
                    requireString(property, "value"),
                    signature));
        }
        return List.copyOf(result);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> requireObject(Object value, String field) {
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException(field + " must be an object");
        }
        return (Map<String, Object>) map;
    }

    private static String requireString(Map<String, Object> object, String key) {
        Object value = object.get(key);
        if (!(value instanceof String string)) {
            throw new IllegalArgumentException(key + " must be a string");
        }
        return string;
    }

    private static String optionalString(Map<String, Object> object, String key) {
        if (!object.containsKey(key)) {
            return null;
        }
        return requireString(object, key);
    }

    private static AuthenticationException invalidResponse(Throwable cause) {
        return new AuthenticationException(
                AuthenticationException.Reason.INVALID_RESPONSE,
                "session service returned an invalid bounded profile",
                cause);
    }
}
