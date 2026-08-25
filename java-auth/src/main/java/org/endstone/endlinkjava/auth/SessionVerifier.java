/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

/** Injectable boundary for paid-account Java session verification. */
@FunctionalInterface
public interface SessionVerifier {
    /**
     * Verifies a joined session or throws. Implementations must never manufacture an offline identity.
     * Callers should invoke blocking implementations away from transport event loops.
     */
    AuthenticatedProfile verify(SessionVerificationRequest request) throws AuthenticationException;
}
