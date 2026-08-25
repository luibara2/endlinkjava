/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;
import java.util.Properties;

/** Validated operator settings for the Java listener. */
record EndlinkJavaConfig(
        String listenerAddress,
        int listenerPort,
        int maximumPlayers,
        int maximumConnectionsPerAddress,
        String statusDescription,
        int compressionThreshold,
        Duration handshakeTimeout,
        Duration loginTimeout,
        Duration configurationTimeout,
        boolean verifyClientIp,
        int authenticationGlobalAttemptsPerMinute,
        int authenticationGlobalBurst,
        int authenticationAddressAttemptsPerMinute,
        int authenticationAddressBurst,
        Duration authenticationUpstreamBackoff
) {
    static final String FILE_NAME = "config.properties";
    private static final String DEFAULT_RESOURCE = "/endlinkjava.example.properties";

    /**
     * The Bedrock-facing name prefix, {@code _} unless overridden with
     * {@code -Dendlinkjava.namePrefix=}.
     *
     * <p><b>Not a free choice.</b> This ends up in the display name of the login the proxy forges for
     * the backend, and a Bedrock server validates that name: an illegal character is answered with a
     * {@code Disconnect(INVALID_NAME)} before the encryption handshake, and the join then dies as a
     * bare timeout with nothing in it that names the prefix. Swept live against BDS 1.26.44 on
     * 2026-08-25 — accepted: letters, digits, space, {@code -}, {@code _}, {@code (}, {@code )};
     * refused: {@code *}, {@code .}, {@code ~}, {@code +}, {@code #}, {@code !}, {@code ^},
     * {@code |}, {@code =}, {@code [}, {@code ]}.
     *
     * <p>{@code *} was the original choice and cannot be used. An earlier note here recorded that the
     * prefix made no difference to the backend; that was measured while a separate fault in the
     * client data was rejecting every login before the name was ever looked at, and it is wrong.
     *
     * <p>It stays a system property rather than a config key because it exists to be flipped while
     * diagnosing a backend that refuses the join. Promote it to {@link #FILE_NAME} if it ever needs
     * to be an operator setting.
     */
    String namePrefix() {
        String configured = System.getProperty("endlinkjava.namePrefix");
        return configured == null ? "_" : configured;
    }

    EndlinkJavaConfig {
        listenerAddress = requireText(listenerAddress, "listener-address", 255);
        listenerPort = range(listenerPort, 1, 65_535, "listener-port");
        maximumPlayers = range(maximumPlayers, 1, 99, "max-java-players");
        maximumConnectionsPerAddress = range(
                maximumConnectionsPerAddress,
                1,
                maximumPlayers,
                "max-connections-per-address"
        );
        statusDescription = requireText(statusDescription, "status-description", 1_024);
        compressionThreshold = range(compressionThreshold, 0, 1_048_576, "compression-threshold");
        handshakeTimeout = requireTimeout(handshakeTimeout, "handshake-timeout-seconds");
        loginTimeout = requireTimeout(loginTimeout, "login-timeout-seconds");
        configurationTimeout = requireTimeout(configurationTimeout, "configuration-timeout-seconds");
        authenticationGlobalAttemptsPerMinute = range(
                authenticationGlobalAttemptsPerMinute,
                1,
                100_000,
                "auth-global-attempts-per-minute"
        );
        authenticationGlobalBurst = range(
                authenticationGlobalBurst,
                1,
                10_000,
                "auth-global-burst"
        );
        authenticationAddressAttemptsPerMinute = range(
                authenticationAddressAttemptsPerMinute,
                1,
                10_000,
                "auth-address-attempts-per-minute"
        );
        authenticationAddressBurst = range(
                authenticationAddressBurst,
                1,
                1_000,
                "auth-address-burst"
        );
        authenticationUpstreamBackoff = requireTimeout(
                authenticationUpstreamBackoff,
                "auth-upstream-backoff-seconds"
        );
    }

    static EndlinkJavaConfig load(Path dataFolder) throws IOException {
        Objects.requireNonNull(dataFolder, "dataFolder");
        Files.createDirectories(dataFolder);
        Path configFile = dataFolder.resolve(FILE_NAME);
        if (Files.notExists(configFile)) {
            try (InputStream defaults = EndlinkJavaConfig.class.getResourceAsStream(DEFAULT_RESOURCE)) {
                if (defaults == null) {
                    throw new IOException("EndlinkJava default configuration resource is missing");
                }
                Files.copy(defaults, configFile);
            }
        }

        Properties values = new Properties();
        try (InputStream input = Files.newInputStream(configFile)) {
            values.load(input);
        }
        return new EndlinkJavaConfig(
                property(values, "listener-address"),
                integer(values, "listener-port"),
                integer(values, "max-java-players"),
                integer(values, "max-connections-per-address"),
                property(values, "status-description"),
                integer(values, "compression-threshold"),
                seconds(values, "handshake-timeout-seconds"),
                seconds(values, "login-timeout-seconds"),
                seconds(values, "configuration-timeout-seconds"),
                bool(values, "verify-client-ip"),
                integer(values, "auth-global-attempts-per-minute"),
                integer(values, "auth-global-burst"),
                integer(values, "auth-address-attempts-per-minute"),
                integer(values, "auth-address-burst"),
                seconds(values, "auth-upstream-backoff-seconds")
        );
    }

    InetSocketAddress bindAddress() {
        return new InetSocketAddress(listenerAddress, listenerPort);
    }

    private static String property(Properties values, String key) {
        String value = values.getProperty(key);
        if (value == null) {
            throw new IllegalArgumentException("Missing EndlinkJava setting: " + key);
        }
        return value.trim();
    }

    private static int integer(Properties values, String key) {
        try {
            return Integer.parseInt(property(values, key));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("EndlinkJava setting " + key + " must be an integer", exception);
        }
    }

    private static Duration seconds(Properties values, String key) {
        return Duration.ofSeconds(integer(values, key));
    }

    private static boolean bool(Properties values, String key) {
        String value = property(values, key);
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        throw new IllegalArgumentException("EndlinkJava setting " + key + " must be true or false");
    }

    private static String requireText(String value, String field, int maximum) {
        if (value == null || value.isBlank() || value.length() > maximum
                || value.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(field + " is blank, too long, or contains a control character");
        }
        return value;
    }

    private static int range(int value, int minimum, int maximum, String field) {
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException(field + " must be between " + minimum + " and " + maximum);
        }
        return value;
    }

    private static Duration requireTimeout(Duration value, String field) {
        Objects.requireNonNull(value, field);
        if (value.isZero() || value.isNegative() || value.compareTo(Duration.ofMinutes(5)) > 0) {
            throw new IllegalArgumentException(field + " must be between 1 and 300 seconds");
        }
        return value;
    }
}
