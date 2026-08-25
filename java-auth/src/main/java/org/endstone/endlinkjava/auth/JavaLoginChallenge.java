/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

import java.security.PrivateKey;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.SecretKey;

/**
 * A connection-scoped, one-shot Java login verify-token challenge.
 *
 * <p>The challenge is consumed before decryption begins. A malformed or replayed response therefore
 * cannot reuse the same token. Callers must close an abandoned challenge during connection cleanup.
 */
public final class JavaLoginChallenge implements AutoCloseable {
    public static final int VERIFY_TOKEN_BYTES = 4;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private byte[] verifyToken;
    private boolean consumed;

    private JavaLoginChallenge(byte[] verifyToken) {
        this.verifyToken = verifyToken;
    }

    /** Creates a new challenge from the platform's cryptographically secure random source. */
    public static JavaLoginChallenge create() {
        byte[] verifyToken = new byte[VERIFY_TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(verifyToken);
        return new JavaLoginChallenge(verifyToken);
    }

    static JavaLoginChallenge forTesting(byte[] verifyToken) {
        if (verifyToken == null || verifyToken.length != VERIFY_TOKEN_BYTES) {
            throw new IllegalArgumentException("verifyToken must contain exactly four bytes");
        }
        return new JavaLoginChallenge(verifyToken.clone());
    }

    /** Returns a defensive copy for the clientbound encryption request. */
    public synchronized byte[] verifyToken() throws AuthenticationException {
        requireActive();
        return verifyToken.clone();
    }

    /** Atomically consumes this challenge and validates one encrypted response. */
    public SecretKey consume(
            PrivateKey privateKey,
            byte[] encryptedSecret,
            byte[] encryptedVerifyToken) throws AuthenticationException {
        byte[] expected;
        synchronized (this) {
            requireActive();
            consumed = true;
            expected = verifyToken;
            verifyToken = null;
        }
        try {
            return JavaOnlineCrypto.decryptAndValidateResponse(
                    privateKey, encryptedSecret, encryptedVerifyToken, expected);
        } finally {
            Arrays.fill(expected, (byte) 0);
        }
    }

    public synchronized boolean isConsumed() {
        return consumed;
    }

    @Override
    public synchronized void close() {
        consumed = true;
        if (verifyToken != null) {
            Arrays.fill(verifyToken, (byte) 0);
            verifyToken = null;
        }
    }

    private void requireActive() throws AuthenticationException {
        if (consumed || verifyToken == null) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.INVALID_INPUT,
                    "login challenge has already been consumed or closed");
        }
    }
}
