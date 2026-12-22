/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

import java.net.InetAddress;
import java.time.Duration;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Thread-safe global and per-address token-bucket admission for online authentication attempts.
 *
 * <p>The address state is strictly bounded and least-recently-used. The global bucket remains the
 * authoritative bound even if a peer rotates through more addresses than the cache can retain.</p>
 */
public final class AuthenticationAdmission {
    private static final long NANOS_PER_MINUTE = 60_000_000_000L;
    private static final int MAXIMUM_CONFIGURED_RATE = 1_000_000;
    private static final int MAXIMUM_CONFIGURED_BURST = 1_000_000;
    private static final int MAXIMUM_ADDRESS_CACHE = 1_000_000;

    private final Bucket globalBucket;
    private final int addressAttemptsPerMinute;
    private final int addressBurst;
    private final long upstreamBackoffNanos;
    private final int maximumTrackedAddresses;
    private final LongSupplier nanoTime;
    private final LinkedHashMap<AddressKey, Bucket> addressBuckets = new LinkedHashMap<>(16, 0.75f, true);

    private long backoffLastUpdateNanos;
    private long backoffRemainingNanos;

    /**
     * Creates an authentication admission policy.
     *
     * @param globalAttemptsPerMinute sustained aggregate attempt rate
     * @param globalBurst aggregate bucket capacity
     * @param addressAttemptsPerMinute sustained rate for one remote address
     * @param addressBurst bucket capacity for one remote address
     * @param upstreamBackoff rejection period activated by {@link #onUpstreamRateLimited()}
     * @param maximumTrackedAddresses strict per-address cache bound
     */
    public AuthenticationAdmission(
            int globalAttemptsPerMinute,
            int globalBurst,
            int addressAttemptsPerMinute,
            int addressBurst,
            Duration upstreamBackoff,
            int maximumTrackedAddresses) {
        this(
                globalAttemptsPerMinute,
                globalBurst,
                addressAttemptsPerMinute,
                addressBurst,
                upstreamBackoff,
                maximumTrackedAddresses,
                System::nanoTime);
    }

    AuthenticationAdmission(
            int globalAttemptsPerMinute,
            int globalBurst,
            int addressAttemptsPerMinute,
            int addressBurst,
            Duration upstreamBackoff,
            int maximumTrackedAddresses,
            LongSupplier nanoTime) {
        requireRange(globalAttemptsPerMinute, "globalAttemptsPerMinute", MAXIMUM_CONFIGURED_RATE);
        requireRange(globalBurst, "globalBurst", MAXIMUM_CONFIGURED_BURST);
        requireRange(addressAttemptsPerMinute, "addressAttemptsPerMinute", MAXIMUM_CONFIGURED_RATE);
        requireRange(addressBurst, "addressBurst", MAXIMUM_CONFIGURED_BURST);
        requireRange(maximumTrackedAddresses, "maximumTrackedAddresses", MAXIMUM_ADDRESS_CACHE);
        Objects.requireNonNull(upstreamBackoff, "upstreamBackoff");
        if (upstreamBackoff.isNegative()) {
            throw new IllegalArgumentException("upstreamBackoff cannot be negative");
        }
        try {
            this.upstreamBackoffNanos = upstreamBackoff.toNanos();
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("upstreamBackoff is too large", exception);
        }
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime");
        long now = this.nanoTime.getAsLong();
        this.globalBucket = new Bucket(globalAttemptsPerMinute, globalBurst, now);
        this.addressAttemptsPerMinute = addressAttemptsPerMinute;
        this.addressBurst = addressBurst;
        this.maximumTrackedAddresses = maximumTrackedAddresses;
        this.backoffLastUpdateNanos = now;
    }

    /**
     * Atomically consumes one global and one per-address token when both are available.
     *
     * @param remoteAddress authenticated connection's direct remote address
     * @return {@code true} only when the attempt may proceed
     */
    public synchronized boolean tryAcquire(InetAddress remoteAddress) {
        Objects.requireNonNull(remoteAddress, "remoteAddress");
        long now = nanoTime.getAsLong();
        updateBackoff(now);
        if (backoffRemainingNanos > 0) {
            return false;
        }

        globalBucket.refill(now);
        if (!globalBucket.hasToken()) {
            return false;
        }

        AddressKey key = new AddressKey(network(remoteAddress));
        Bucket addressBucket = addressBuckets.get(key);
        if (addressBucket == null) {
            evictIfFull();
            addressBucket = new Bucket(addressAttemptsPerMinute, addressBurst, now);
            addressBuckets.put(key, addressBucket);
        } else {
            addressBucket.refill(now);
        }
        if (!addressBucket.hasToken()) {
            return false;
        }

        globalBucket.consume();
        addressBucket.consume();
        return true;
    }

    public static byte[] network(InetAddress address) {
        byte[] bytes = address.getAddress();
        return bytes.length == 16 ? java.util.Arrays.copyOf(bytes, 8) : bytes;
    }

    /** Activates or renews the configured global backoff after an upstream HTTP 429 response. */
    public synchronized void onUpstreamRateLimited() {
        long now = nanoTime.getAsLong();
        updateBackoff(now);
        backoffRemainingNanos = Math.max(backoffRemainingNanos, upstreamBackoffNanos);
    }

    synchronized int trackedAddressCount() {
        return addressBuckets.size();
    }

    private void updateBackoff(long now) {
        long elapsed = now - backoffLastUpdateNanos;
        if (elapsed > 0) {
            backoffRemainingNanos = Math.max(0L, backoffRemainingNanos - elapsed);
            backoffLastUpdateNanos = now;
        }
    }

    private void evictIfFull() {
        if (addressBuckets.size() < maximumTrackedAddresses) {
            return;
        }
        Iterator<Map.Entry<AddressKey, Bucket>> entries = addressBuckets.entrySet().iterator();
        if (entries.hasNext()) {
            entries.next();
            entries.remove();
        }
    }

    private static void requireRange(int value, String field, int maximum) {
        if (value < 1 || value > maximum) {
            throw new IllegalArgumentException(field + " must be between 1 and " + maximum);
        }
    }

    private static final class Bucket {
        private final int attemptsPerMinute;
        private final int capacity;
        private double tokens;
        private long lastRefillNanos;

        private Bucket(int attemptsPerMinute, int capacity, long now) {
            this.attemptsPerMinute = attemptsPerMinute;
            this.capacity = capacity;
            this.tokens = capacity;
            this.lastRefillNanos = now;
        }

        private void refill(long now) {
            long elapsed = now - lastRefillNanos;
            if (elapsed <= 0) {
                return;
            }
            double added = (double) elapsed * attemptsPerMinute / NANOS_PER_MINUTE;
            tokens = Math.min(capacity, tokens + added);
            lastRefillNanos = now;
        }

        private boolean hasToken() {
            return tokens >= 1.0d;
        }

        private void consume() {
            tokens -= 1.0d;
        }
    }

    private static final class AddressKey {
        private final byte[] bytes;
        private final int hashCode;

        private AddressKey(byte[] bytes) {
            this.bytes = bytes.clone();
            this.hashCode = Arrays.hashCode(this.bytes);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof AddressKey key && Arrays.equals(bytes, key.bytes);
        }

        @Override
        public int hashCode() {
            return hashCode;
        }
    }
}
