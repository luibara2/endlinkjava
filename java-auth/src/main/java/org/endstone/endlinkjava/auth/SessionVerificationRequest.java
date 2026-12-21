/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

import java.net.InetAddress;
import java.math.BigInteger;
import java.util.regex.Pattern;

/** Inputs to a Java session-service {@code hasJoined} lookup. */
public record SessionVerificationRequest(String username, String serverDigest, InetAddress remoteAddress) {
    private static final Pattern SIGNED_SHA1 = Pattern.compile("-?(?:0|[1-9a-f][0-9a-f]{0,39})");
    private static final BigInteger MINIMUM_SHA1 = BigInteger.ONE.shiftLeft(159).negate();
    private static final BigInteger MAXIMUM_SHA1 = BigInteger.ONE.shiftLeft(159).subtract(BigInteger.ONE);

    private static final Pattern KEY_DIGEST = Pattern.compile("[0-9A-V]{40}");

    public SessionVerificationRequest {
        username = JavaIdentityRules.requireUsername(username);
        if (serverDigest == null || !KEY_DIGEST.matcher(serverDigest).matches()) {
            requireSignedSha1(serverDigest);
        }
    }

    private static void requireSignedSha1(String serverDigest) {
        if (serverDigest == null || !SIGNED_SHA1.matcher(serverDigest).matches()) {
            throw new IllegalArgumentException("serverDigest must be canonical signed lowercase SHA-1 hex");
        }
        BigInteger digest = new BigInteger(serverDigest, 16);
        if (!digest.toString(16).equals(serverDigest)
                || digest.compareTo(MINIMUM_SHA1) < 0
                || digest.compareTo(MAXIMUM_SHA1) > 0) {
            throw new IllegalArgumentException("serverDigest must be canonical signed lowercase SHA-1 hex");
        }
    }

    public SessionVerificationRequest(String username, String serverDigest) {
        this(username, serverDigest, null);
    }

    public boolean includesRemoteAddress() {
        return remoteAddress != null;
    }
}
