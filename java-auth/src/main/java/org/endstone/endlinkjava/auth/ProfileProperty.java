/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

/** One bounded, immutable property returned with an authenticated Java profile. */
public record ProfileProperty(String name, String value, String signature) {
    public ProfileProperty {
        name = JavaIdentityRules.requirePropertyName(name);
        value = JavaIdentityRules.requireBoundedText(
                value, "property value", JavaIdentityRules.MAX_PROPERTY_VALUE_CHARS, false);
        if (signature != null) {
            signature = JavaIdentityRules.requireBoundedText(
                    signature, "property signature", JavaIdentityRules.MAX_PROPERTY_SIGNATURE_CHARS, false);
        }
    }

    public ProfileProperty(String name, String value) {
        this(name, value, null);
    }

    public boolean isSigned() {
        return signature != null;
    }
}
