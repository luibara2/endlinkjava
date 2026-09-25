/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.transport;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicLong;

/**
 * An opt-in record of one connection's packets, exactly as they crossed the frame layer.
 *
 * <p>Off unless an operator names a directory - EndlinkJava's {@code capture-directory} setting, or
 * {@value #ENVIRONMENT} in the environment for a test run - and then each stream
 * writes one file there: a line per packet, {@code C} for clientbound and {@code S} for serverbound,
 * then the packet id and payload in hex, uncompressed and decrypted. That is the form the official
 * client's own codecs read, which is the point of it: a capture replayed through them says whether
 * this side wrote a packet the way the client expects, packet by packet, without guessing from a
 * disconnect message which one it was.
 *
 * <p>A capture holds whatever the player did, chat included, so it is written only where an operator
 * explicitly pointed it and never anywhere a repository or a log collector would pick it up.
 */
final class JavaPacketCapture {
    static final String ENVIRONMENT = "ENDLINKJAVA_CAPTURE_DIR";

    private static final AtomicLong SEQUENCE = new AtomicLong();
    private static volatile Path configured;
    private static final HexFormat HEX = HexFormat.of();

    private final BufferedWriter writer;

    private JavaPacketCapture(BufferedWriter writer) {
        this.writer = writer;
    }

    /** Where later streams capture to, or null to stop; the environment is consulted only without it. */
    static void configure(Path directory) {
        configured = directory;
    }

    /** A capture for one new stream, or null when capturing is off or its file cannot be opened. */
    static JavaPacketCapture open() {
        Path folder = configured;
        if (folder == null) {
            String directory = System.getenv(ENVIRONMENT);
            if (directory == null || directory.isBlank()) {
                return null;
            }
            folder = Path.of(directory);
        }
        try {
            Files.createDirectories(folder);
            Path file = folder.resolve("capture-" + System.currentTimeMillis() + "-"
                    + SEQUENCE.incrementAndGet() + ".txt");
            return new JavaPacketCapture(Files.newBufferedWriter(file, StandardCharsets.US_ASCII));
        } catch (IOException | RuntimeException exception) {
            // A diagnostic that cannot start must never be the reason a player cannot connect.
            return null;
        }
    }

    synchronized void record(char direction, byte[] packet) {
        try {
            writer.write(direction);
            writer.write(' ');
            writer.write(HEX.formatHex(packet));
            writer.newLine();
            writer.flush();
        } catch (IOException ignored) {
            // Same reason as above: losing a capture line costs a diagnostic, not the connection.
        }
    }
}
