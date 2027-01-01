/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.proxy.frontend.FrontendAcceptor;
import org.endstone.endlinkjava.auth.AuthenticationAdmission;
import org.endstone.endlinkjava.auth.SessionVerifier;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.KeyPair;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Bounded blocking-I/O listener for fewer than one hundred Java clients. */
final class JavaTcpListener implements AutoCloseable {
    private static final int MAXIMUM_TRACKED_AUTH_ADDRESSES = 4_096;
    private static final long GRACEFUL_CLOSE_MILLIS = 250;
    private static final int BACKLOG = 128;
    private static final int WAITING_WORKERS = 64;
    static final int MAXIMUM_WAITING = 48;
    private static final long ACCEPT_RETRY_MILLIS = 100;

    interface Accepting {
        Socket accept(ServerSocket socket) throws IOException;
    }

    volatile Accepting accepting = ServerSocket::accept;

    private final EndlinkJavaConfig config;
    private final FrontendAcceptor frontendAcceptor;
    private final KeyPair loginKeyPair;
    private final SessionVerifier sessionVerifier;
    private final JavaAllowlist allowlist;
    private final String serverIcon;
    private final Consumer<String> logger;
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final Set<JavaClientSession> sessions = ConcurrentHashMap.newKeySet();
    private final ConnectionAdmission connectionAdmission;
    private final AuthenticationAdmission authenticationAdmission;
    private final ThreadPoolExecutor connectionWorkers;
    private final ScheduledThreadPoolExecutor deadlineScheduler;

    private final ProxyRoom room;
    private volatile ServerSocket serverSocket;
    private volatile Thread acceptThread;

    JavaTcpListener(
            EndlinkJavaConfig config,
            FrontendAcceptor frontendAcceptor,
            KeyPair loginKeyPair,
            SessionVerifier sessionVerifier,
            Consumer<String> logger
    ) {
        this(config, frontendAcceptor, loginKeyPair, sessionVerifier, null, logger);
    }

    JavaTcpListener(
            EndlinkJavaConfig config,
            FrontendAcceptor frontendAcceptor,
            KeyPair loginKeyPair,
            SessionVerifier sessionVerifier,
            JavaAllowlist allowlist,
            Consumer<String> logger
    ) {
        this(config, frontendAcceptor, loginKeyPair, sessionVerifier, allowlist, null, null, logger);
    }

    JavaTcpListener(
            EndlinkJavaConfig config,
            FrontendAcceptor frontendAcceptor,
            KeyPair loginKeyPair,
            SessionVerifier sessionVerifier,
            JavaAllowlist allowlist,
            String serverIcon,
            ProxyRoom room,
            Consumer<String> logger
    ) {
        if (config.allowlistEnabled() && allowlist == null) {
            throw new IllegalArgumentException("allowlist-enabled needs an allowlist");
        }
        this.allowlist = allowlist;
        this.serverIcon = serverIcon;
        this.room = room == null ? new ProxyRoom(this::authenticatedConnections, config.maximumPlayers()) : room;
        this.config = java.util.Objects.requireNonNull(config, "config");
        this.frontendAcceptor = java.util.Objects.requireNonNull(frontendAcceptor, "frontendAcceptor");
        this.loginKeyPair = java.util.Objects.requireNonNull(loginKeyPair, "loginKeyPair");
        this.sessionVerifier = java.util.Objects.requireNonNull(sessionVerifier, "sessionVerifier");
        this.logger = java.util.Objects.requireNonNull(logger, "logger");
        connectionAdmission = new ConnectionAdmission(config.maximumConnectionsPerAddress());
        authenticationAdmission = new AuthenticationAdmission(
                config.authenticationGlobalAttemptsPerMinute(),
                config.authenticationGlobalBurst(),
                config.authenticationAddressAttemptsPerMinute(),
                config.authenticationAddressBurst(),
                config.authenticationUpstreamBackoff(),
                MAXIMUM_TRACKED_AUTH_ADDRESSES
        );
        AtomicInteger workerNumber = new AtomicInteger();
        ThreadFactory factory = task -> {
            Thread thread = new Thread(task, "endlinkjava-client-" + workerNumber.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
        connectionWorkers = new ThreadPoolExecutor(
                0,
                config.maximumPlayers() + WAITING_WORKERS,
                30,
                TimeUnit.SECONDS,
                new SynchronousQueue<>(),
                factory,
                new ThreadPoolExecutor.AbortPolicy()
        );
        connectionWorkers.allowCoreThreadTimeOut(true);
        deadlineScheduler = new ScheduledThreadPoolExecutor(1, task -> {
            Thread thread = new Thread(task, "endlinkjava-deadline");
            thread.setDaemon(true);
            return thread;
        });
        deadlineScheduler.setRemoveOnCancelPolicy(true);
        deadlineScheduler.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
    }

    synchronized void start() throws IOException {
        if (closed.get()) {
            throw new IllegalStateException("Java listener is already closed");
        }
        if (running.get() || serverSocket != null) {
            throw new IllegalStateException("Java listener is already started");
        }
        ServerSocket socket = new ServerSocket();
        boolean bound = false;
        try {
            socket.setReuseAddress(true);
            socket.bind(config.bindAddress(), BACKLOG);
            serverSocket = socket;
            running.set(true);
            Thread thread = new Thread(this::acceptLoop, "endlinkjava-accept");
            thread.setDaemon(true);
            acceptThread = thread;
            thread.start();
            bound = true;
        } finally {
            if (!bound) {
                closeQuietly(socket);
                serverSocket = null;
                running.set(false);
            }
        }
    }

    InetSocketAddress localAddress() {
        ServerSocket socket = serverSocket;
        if (socket == null || !socket.isBound()) {
            throw new IllegalStateException("Java listener is not bound");
        }
        return (InetSocketAddress) socket.getLocalSocketAddress();
    }

    int activeConnections() {
        return sessions.size();
    }

    int authenticatedConnections() {
        return Math.toIntExact(sessions.stream().filter(JavaClientSession::admitted).count());
    }

    private void acceptLoop() {
        ServerSocket listeningSocket = serverSocket;
        int failures = 0;
        try {
            while (running.get()) {
                Socket accepted;
                try {
                    accepted = accepting.accept(listeningSocket);
                } catch (IOException exception) {
                    if (!running.get()) {
                        return;
                    }
                    if (listeningSocket.isClosed()) {
                        safeLog("Java listener stopped after an accept failure: " + concise(exception));
                        return;
                    }
                    if (failures++ % 100 == 0) {
                        safeLog("Could not accept a Java connection, trying again: " + concise(exception));
                    }
                    Thread.sleep(ACCEPT_RETRY_MILLIS);
                    continue;
                }
                accept(accepted);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } finally {
            if (running.get()) {
                close();
            }
        }
    }

    private void makeRoomForWaiting() {
        java.util.List<JavaClientSession> waiting = sessions.stream()
                .filter(session -> !session.admitted())
                .sorted(java.util.Comparator.comparingLong(JavaClientSession::openedAt))
                .toList();
        for (int index = 0; index <= waiting.size() - MAXIMUM_WAITING; index++) {
            waiting.get(index).close("Too many Java connections are waiting to log in");
        }
    }

    private void accept(Socket accepted) {
        InetAddress remoteAddress = accepted.getInetAddress();
        if (!connectionAdmission.acquire(remoteAddress)) {
            closeQuietly(accepted);
            return;
        }

        makeRoomForWaiting();
        JavaClientSession session = null;
        try {
            configure(accepted);
            session = new JavaClientSession(
                    accepted,
                    config,
                    frontendAcceptor,
                    loginKeyPair,
                    sessionVerifier,
                    allowlist,
                    serverIcon,
                    authenticationAdmission,
                    this::authenticatedConnections,
                    room,
                    deadlineScheduler,
                    logger,
                    closedSession -> {
                        sessions.remove(closedSession);
                        connectionAdmission.release(remoteAddress);
                    }
            );
            sessions.add(session);
            if (closed.get() || !running.get()) {
                session.close(JavaClientSession.RELOAD_REASON);
                return;
            }
            connectionWorkers.execute(session);
        } catch (RejectedExecutionException exception) {
            if (session == null) {
                connectionAdmission.release(remoteAddress);
                closeQuietly(accepted);
            } else {
                session.close("Java connection limit reached");
            }
        } catch (IOException | RuntimeException exception) {
            if (session == null) {
                connectionAdmission.release(remoteAddress);
                closeQuietly(accepted);
            } else {
                session.close("Java connection setup failed");
            }
            if (running.get()) {
                safeLog("Rejected one Java connection during socket setup: " + concise(exception));
            }
        }
    }

    private static void configure(Socket socket) throws IOException {
        socket.setTcpNoDelay(true);
        socket.setKeepAlive(true);
    }

    @Override
    public synchronized void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        running.set(false);
        ServerSocket socket = serverSocket;
        serverSocket = null;
        closeQuietly(socket);

        Thread thread = acceptThread;
        acceptThread = null;
        if (thread != null && thread != Thread.currentThread()) {
            try {
                thread.join(5_000);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }

        // Closing the listening socket and joining its thread establishes the normal no-late-add
        // boundary. The post-add closed check in accept(Socket) remains the fail-closed fallback if
        // an unusual socket-option call keeps that thread alive beyond the bounded join.
        Set<JavaClientSession> shutdownSessions = Set.copyOf(sessions);
        armShutdownHardClose(shutdownSessions, JavaClientSession.RELOAD_REASON);
        for (JavaClientSession session : shutdownSessions) {
            try {
                session.disconnectAndClose(JavaClientSession.RELOAD_REASON);
            } catch (RuntimeException exception) {
                safeLog("Forced one Java connection closed during shutdown: " + concise(exception));
                session.close(JavaClientSession.RELOAD_REASON);
            }
        }
        connectionWorkers.shutdownNow();
        deadlineScheduler.shutdownNow();
        try {
            connectionWorkers.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        sessions.clear();
        connectionAdmission.clear();
    }

    private void armShutdownHardClose(Set<JavaClientSession> shutdownSessions, String reason) {
        Runnable hardClose = () -> {
            // Close every TCP transport before any host callback can delay this single scheduler.
            for (JavaClientSession session : shutdownSessions) {
                session.closeTransport();
            }
            for (JavaClientSession session : shutdownSessions) {
                session.close(reason);
            }
        };
        try {
            deadlineScheduler.schedule(hardClose, GRACEFUL_CLOSE_MILLIS, TimeUnit.MILLISECONDS);
        } catch (RuntimeException exception) {
            safeLog("Could not arm Java shutdown deadline: " + concise(exception));
            hardClose.run();
        }
    }

    private void safeLog(String message) {
        try {
            logger.accept(message);
        } catch (RuntimeException ignored) {
            // Listener shutdown must not depend on a host logger that is already unavailable.
        }
    }

    private static String concise(Exception exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank() ? exception.getClass().getSimpleName() : message;
    }

    private static void closeQuietly(ServerSocket socket) {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // Best-effort listener shutdown.
            }
        }
    }

    private static void closeQuietly(Socket socket) {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // Best-effort rejected-connection shutdown.
            }
        }
    }

    /** Exact per-address accounting for sockets that have passed accept. */
    private static final class ConnectionAdmission {
        private final int maximumPerAddress;
        private final Map<java.nio.ByteBuffer, Integer> active = new HashMap<>();

        private ConnectionAdmission(int maximumPerAddress) {
            this.maximumPerAddress = maximumPerAddress;
        }

        private synchronized boolean acquire(InetAddress address) {
            if (address == null) {
                return false;
            }
            java.nio.ByteBuffer network = java.nio.ByteBuffer.wrap(AuthenticationAdmission.network(address));
            int current = active.getOrDefault(network, 0);
            if (current >= maximumPerAddress) {
                return false;
            }
            active.put(network, current + 1);
            return true;
        }

        private synchronized void release(InetAddress address) {
            java.nio.ByteBuffer network = java.nio.ByteBuffer.wrap(AuthenticationAdmission.network(address));
            Integer current = active.get(network);
            if (current == null) {
                return;
            }
            if (current == 1) {
                active.remove(network);
            } else {
                active.put(network, current - 1);
            }
        }

        private synchronized void clear() {
            active.clear();
        }
    }
}
