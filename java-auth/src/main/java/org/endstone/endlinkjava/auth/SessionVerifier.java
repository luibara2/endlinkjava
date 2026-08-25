/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

/** Injectable boundary for paid-account Java session verification. */
@FunctionalInterface
public interface SessionVerifier extends AutoCloseable {
    /**
     * Verifies a joined session or throws. Implementations must never manufacture an offline identity.
     * Callers should invoke blocking implementations away from transport event loops. A blocking
     * implementation must stop promptly when its calling thread is interrupted so the caller's
     * absolute login deadline can release authentication capacity.
     */
    AuthenticatedProfile verify(SessionVerificationRequest request) throws AuthenticationException;

    /** Releases implementation-owned resources. Stateless injected verifiers need no cleanup. */
    @Override
    default void close() {
    }
}
