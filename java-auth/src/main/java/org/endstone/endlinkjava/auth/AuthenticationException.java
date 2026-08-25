/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

/** A fail-closed Java online-authentication failure. */
public final class AuthenticationException extends Exception {
    private static final long serialVersionUID = 1L;

    /** A non-sensitive classification suitable for policy decisions. */
    public enum Reason {
        INVALID_INPUT,
        CRYPTOGRAPHIC_FAILURE,
        NONCE_MISMATCH,
        NOT_AUTHENTICATED,
        INVALID_RESPONSE,
        SERVICE_FAILURE,
        RATE_LIMITED,
        TIMEOUT,
        OVERLOADED,
        INTERRUPTED
    }

    private final Reason reason;

    public AuthenticationException(Reason reason, String message) {
        super(message);
        this.reason = requireReason(reason);
    }

    public AuthenticationException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = requireReason(reason);
    }

    public Reason reason() {
        return reason;
    }

    private static Reason requireReason(Reason reason) {
        if (reason == null) {
            throw new NullPointerException("reason");
        }
        return reason;
    }
}
