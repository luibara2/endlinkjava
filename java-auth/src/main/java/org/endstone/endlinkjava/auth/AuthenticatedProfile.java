/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

import java.util.List;
import java.util.UUID;

/** A validated identity established by the Java session service. */
public record AuthenticatedProfile(UUID profileId, String username, List<ProfileProperty> properties) {
    public AuthenticatedProfile {
        profileId = JavaIdentityRules.requireProfileId(profileId);
        username = JavaIdentityRules.requireUsername(username);
        if (properties == null) {
            throw new NullPointerException("properties");
        }
        if (properties.size() > JavaIdentityRules.MAX_PROPERTY_COUNT) {
            throw new IllegalArgumentException("too many profile properties");
        }
        properties = List.copyOf(properties);
        int totalCharacters = 0;
        for (ProfileProperty property : properties) {
            if (property == null) {
                throw new NullPointerException("profile property");
            }
            totalCharacters = Math.addExact(totalCharacters, property.name().length());
            totalCharacters = Math.addExact(totalCharacters, property.value().length());
            if (property.signature() != null) {
                totalCharacters = Math.addExact(totalCharacters, property.signature().length());
            }
            if (totalCharacters > JavaIdentityRules.MAX_TOTAL_PROPERTY_CHARS) {
                throw new IllegalArgumentException("profile properties exceed the aggregate size limit");
            }
        }
    }
}
