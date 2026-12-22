/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Serves the resource packs, over HTTP, to the clients this proxy has pushed one to.
 *
 * <p>Java fetches a resource pack itself, from a URL, so a pack that ships with the proxy needs
 * somewhere to be fetched from. Asking every operator to host a file before their players can join
 * is a setup step most of them will not take, and the pack is not optional - a client without it
 * cannot draw the second line of anything. So this serves it.
 *
 * <p><b>This is a listening socket on a proxy that is otherwise only reachable through its own
 * protocol, and it is the only one EndlinkJava opens besides the game listener.</b>
 * {@code RELEASE_GATES.md} gate 7 applies to it. What that is worth is written into the shape of
 * this class rather than left to a review to notice:
 *
 * <ul>
 *   <li>It answers a fixed set of paths, each matched whole, and 404s everything else. There is no
 *       path to traverse: every route is a constant worked out before the socket opened, and nothing
 *       from a request ever reaches a file system.</li>
 *   <li>It answers {@code GET} and {@code HEAD} and nothing else.</li>
 *   <li>Every body is an immutable byte array held in memory, read before the socket was opened. No
 *       request can make it read, write, or name a file.</li>
 *   <li>A request is bounded in bytes, in lines and in time, and the connection is closed after one
 *       answer - there is no keep-alive to hold open and no second request to smuggle.</li>
 *   <li>Connections in flight are capped, and a request over the cap is closed without being read.</li>
 *   <li>Nothing from a request is echoed into a response or into the log.</li>
 * </ul>
 *
 * <p>A path carries its pack's own hash, so a changed pack is a changed URL and a client's cache can
 * never hold a stale one. That is also what keeps several packs apart: what is served is a map from
 * a hash to the bytes that hash, and a request either names one of them exactly or is refused.
 */
final class EndlinkJavaPackServer implements AutoCloseable {
    /** How long a client has to send its request line and headers before it is dropped. */
    private static final int REQUEST_TIMEOUT_MILLIS = 5_000;

    record Deadlines(long request, long download) {
    }

    private static final Deadlines DEADLINES = new Deadlines(10_000, 300_000);

    static final int MAX_PER_NETWORK = 4;

    private static final long ACCEPT_RETRY_MILLIS = 100;

    /** The most a request may be, over which it is refused rather than buffered. */
    private static final int MAX_REQUEST_BYTES = 8 * 1024;

    /** The most header lines one request may carry. */
    private static final int MAX_REQUEST_LINES = 64;

    /** How many downloads may be in flight at once. */
    private static final int MAX_CONNECTIONS = 64;

    /** How many sockets may wait to be accepted. */
    private static final int BACKLOG = 32;

    private final ServerSocket socket;
    private final Map<String, byte[]> packs;
    private final Consumer<String> logger;
    private final AtomicInteger inFlight = new AtomicInteger();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final Thread acceptor;
    private final Deadlines deadlines;
    private final Map<java.nio.ByteBuffer, Integer> perNetwork = new java.util.HashMap<>();
    private final java.util.concurrent.ScheduledThreadPoolExecutor clock;

    private EndlinkJavaPackServer(
            ServerSocket socket, Map<String, byte[]> packs, Consumer<String> logger, Deadlines deadlines) {
        this.deadlines = deadlines;
        this.clock = new java.util.concurrent.ScheduledThreadPoolExecutor(1, task -> {
            Thread thread = new Thread(task, "endlinkjava-pack-deadline");
            thread.setDaemon(true);
            return thread;
        });
        this.clock.setRemoveOnCancelPolicy(true);
        this.socket = socket;
        this.packs = packs;
        this.logger = logger;
        this.acceptor = new Thread(this::accept, "endlinkjava-pack-server");
        this.acceptor.setDaemon(true);
    }

    /**
     * Opens the server and starts answering.
     *
     * @param bindAddress the address to listen on, or blank for every address
     * @param port        the port to listen on
     * @param packs       route to bytes, which are never read from disk again
     */
    static EndlinkJavaPackServer start(
            String bindAddress, int port, Map<String, byte[]> packs, Consumer<String> logger)
            throws IOException {
        return start(bindAddress, port, packs, logger, DEADLINES);
    }

    static EndlinkJavaPackServer start(
            String bindAddress, int port, Map<String, byte[]> packs, Consumer<String> logger,
            Deadlines deadlines) throws IOException {
        if (packs == null || packs.isEmpty()) {
            throw new IOException("there is no pack to serve");
        }
        Map<String, byte[]> held = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> entry : packs.entrySet()) {
            if (entry.getValue() == null || entry.getValue().length == 0) {
                throw new IOException("there are no bytes for " + entry.getKey());
            }
            held.put(entry.getKey(), entry.getValue().clone());
        }
        ServerSocket serverSocket = new ServerSocket();
        boolean started = false;
        try {
            serverSocket.setReuseAddress(true);
            serverSocket.bind(bindAddress == null || bindAddress.isBlank()
                    ? new InetSocketAddress(port)
                    : new InetSocketAddress(InetAddress.getByName(bindAddress), port), BACKLOG);
            EndlinkJavaPackServer server = new EndlinkJavaPackServer(
                    serverSocket, Map.copyOf(held), logger, deadlines);
            server.acceptor.start();
            started = true;
            return server;
        } finally {
            if (!started) {
                try {
                    serverSocket.close();
                } catch (IOException ignored) {
                    // Nothing can be done about a socket that will not close on a failed start.
                }
            }
        }
    }

    /** The one path this answers, which carries the pack's hash so a new pack is a new address. */
    static String routeFor(String sha1) {
        String hash = sha1 == null ? "" : sha1.toLowerCase(Locale.ROOT);
        return "/endlinkjava-" + (hash.matches("[0-9a-f]{40}") ? hash : "pack") + ".zip";
    }

    /** The port it actually bound to, which is the configured one unless that was zero. */
    int port() {
        return socket.getLocalPort();
    }

    /** The paths it answers, each to be put after the host in the address clients are given. */
    java.util.Set<String> routes() {
        return packs.keySet();
    }

    private synchronized boolean enter(java.nio.ByteBuffer network) {
        if (perNetwork.getOrDefault(network, 0) >= MAX_PER_NETWORK) {
            return false;
        }
        perNetwork.merge(network, 1, Integer::sum);
        return true;
    }

    private synchronized void leave(java.nio.ByteBuffer network) {
        perNetwork.computeIfPresent(network, (key, held) -> held <= 1 ? null : held - 1);
    }

    private void accept() {
        boolean told = false;
        while (!closed.get()) {
            Socket connection;
            try {
                connection = socket.accept();
            } catch (IOException exception) {
                if (closed.get() || socket.isClosed()) {
                    return;
                }
                if (!told) {
                    told = true;
                    safeLog("The resource pack server could not accept a connection, trying again: " + exception);
                }
                try {
                    Thread.sleep(ACCEPT_RETRY_MILLIS);
                } catch (InterruptedException interrupted) {
                    return;
                }
                continue;
            }
            java.nio.ByteBuffer network = java.nio.ByteBuffer.wrap(
                    org.endstone.endlinkjava.auth.AuthenticationAdmission.network(connection.getInetAddress()));
            if (inFlight.get() >= MAX_CONNECTIONS) {
                // Closed without being read: that many at once is something trying to hold sockets open.
                closeQuietly(connection);
                continue;
            }
            if (!enter(network)) {
                closeQuietly(connection);
                continue;
            }
            inFlight.incrementAndGet();
            Thread worker = new Thread(() -> {
                try {
                    answer(connection);
                } finally {
                    inFlight.decrementAndGet();
                    leave(network);
                }
            }, "endlinkjava-pack-request");
            worker.setDaemon(true);
            worker.start();
        }
    }

    private void answer(Socket connection) {
        java.util.concurrent.ScheduledFuture<?> deadline = null;
        try (Socket open = connection) {
            deadline = clock.schedule(() -> closeQuietly(open), deadlines.request(),
                    java.util.concurrent.TimeUnit.MILLISECONDS);
            open.setSoTimeout(REQUEST_TIMEOUT_MILLIS);
            open.setTcpNoDelay(true);
            String requestLine = readRequestLine(open.getInputStream());
            boolean head = requestLine != null && requestLine.startsWith("HEAD ");
            boolean get = requestLine != null && requestLine.startsWith("GET ");
            byte[] pack = head || get ? packs.get(pathOf(requestLine)) : null;
            deadline.cancel(false);
            deadline = clock.schedule(() -> closeQuietly(open), deadlines.download(),
                    java.util.concurrent.TimeUnit.MILLISECONDS);
            OutputStream out = open.getOutputStream();
            if (pack == null) {
                // Nothing of the request is repeated back. A 404 says only that this is not it.
                out.write(header(404, "Not Found", 0));
                out.flush();
                return;
            }
            out.write(header(200, "OK", pack.length));
            if (!head) {
                out.write(pack);
            }
            out.flush();
        } catch (IOException | RuntimeException exception) {
            // A client that hangs up mid-download is ordinary and is not worth a line each time.
            closeQuietly(connection);
        } finally {
            if (deadline != null) {
                deadline.cancel(false);
            }
        }
    }

    /** The request line, or null when the request was too big, too long or malformed. */
    private static String readRequestLine(InputStream input) throws IOException {
        String first = null;
        int lines = 0;
        int read = 0;
        StringBuilder line = new StringBuilder();
        while (read < MAX_REQUEST_BYTES && lines < MAX_REQUEST_LINES) {
            int next = input.read();
            if (next < 0) {
                return first;
            }
            read++;
            if (next == '\n') {
                String finished = line.toString().stripTrailing();
                line.setLength(0);
                if (first == null) {
                    first = finished;
                }
                if (finished.isEmpty()) {
                    return first;    // the blank line that ends the headers
                }
                lines++;
                continue;
            }
            if (next != '\r') {
                line.append((char) next);
            }
        }
        return null;
    }

    /** The path of a request line, without its method or its version. */
    private static String pathOf(String requestLine) {
        int start = requestLine.indexOf(' ');
        if (start < 0) {
            return "";
        }
        int end = requestLine.indexOf(' ', start + 1);
        String path = end < 0 ? requestLine.substring(start + 1) : requestLine.substring(start + 1, end);
        int query = path.indexOf('?');
        return query < 0 ? path : path.substring(0, query);
    }

    private static byte[] header(int status, String reason, int length) {
        return ("HTTP/1.1 " + status + " " + reason + "\r\n"
                + "Content-Type: application/zip\r\n"
                + "Content-Length: " + length + "\r\n"
                // One answer per connection: there is no second request to smuggle in behind this.
                + "Connection: close\r\n"
                // The address carries the pack's own hash, so what is at it can never change.
                + "Cache-Control: public, max-age=31536000, immutable\r\n"
                + "X-Content-Type-Options: nosniff\r\n"
                + "\r\n").getBytes(StandardCharsets.US_ASCII);
    }

    private void safeLog(String detail) {
        try {
            logger.accept("[EndlinkJava] " + detail);
        } catch (RuntimeException ignored) {
            // A logger that throws must not take the accept loop down with it.
        }
    }

    private static void closeQuietly(Socket connection) {
        try {
            connection.close();
        } catch (IOException ignored) {
            // Already gone, which is the outcome wanted.
        }
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        try {
            socket.close();
        } catch (IOException ignored) {
            // The accept loop reads the closed flag and stops either way.
        }
        acceptor.interrupt();
        clock.shutdownNow();
    }
}
