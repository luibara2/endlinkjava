/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;

/** A bounded, fail-closed {@code hasJoined} verifier built only on JDK HTTP APIs. */
public final class JdkSessionVerifier implements SessionVerifier {
    public static final int MAX_RESPONSE_BYTES = StrictJsonParser.MAX_INPUT_BYTES;
    public static final URI MOJANG_HAS_JOINED = URI.create(
            "https://sessionserver.mojang.com/session/minecraft/hasJoined");
    private static final AtomicInteger EXECUTOR_IDS = new AtomicInteger();

    private final URI endpoint;
    private final Duration requestTimeout;
    private final HttpClient client;
    private final Semaphore permits;
    private final ThreadPoolExecutor httpExecutor;
    private final IntConsumer responseStatusObserver;
    private final AtomicBoolean closed = new AtomicBoolean();

    /** Creates a verifier for Mojang's official HTTPS session endpoint. */
    public JdkSessionVerifier(Duration connectTimeout, Duration requestTimeout, int maximumConcurrentRequests) {
        this(MOJANG_HAS_JOINED, connectTimeout, requestTimeout, maximumConcurrentRequests, false, ignored -> { });
    }

    /** Creates a verifier with conservative production defaults. */
    public JdkSessionVerifier() {
        this(Duration.ofSeconds(5), Duration.ofSeconds(8), 16);
    }

    /* Package-private HTTP endpoint injection exists only for deterministic local tests. */
    JdkSessionVerifier(
            URI endpoint,
            Duration connectTimeout,
            Duration requestTimeout,
            int maximumConcurrentRequests) {
        this(endpoint, connectTimeout, requestTimeout, maximumConcurrentRequests, true, ignored -> { });
    }

    JdkSessionVerifier(
            URI endpoint,
            Duration connectTimeout,
            Duration requestTimeout,
            int maximumConcurrentRequests,
            IntConsumer responseStatusObserver) {
        this(endpoint, connectTimeout, requestTimeout, maximumConcurrentRequests, true, responseStatusObserver);
    }

    private JdkSessionVerifier(
            URI endpoint,
            Duration connectTimeout,
            Duration requestTimeout,
            int maximumConcurrentRequests,
            boolean permitLocalHttp,
            IntConsumer responseStatusObserver) {
        this.endpoint = validateEndpoint(endpoint, permitLocalHttp);
        this.requestTimeout = requirePositiveDuration(requestTimeout, "requestTimeout");
        Duration validConnectTimeout = requirePositiveDuration(connectTimeout, "connectTimeout");
        if (maximumConcurrentRequests < 1 || maximumConcurrentRequests > 100) {
            throw new IllegalArgumentException("maximumConcurrentRequests must be between 1 and 100");
        }
        this.permits = new Semaphore(maximumConcurrentRequests, true);
        this.responseStatusObserver = java.util.Objects.requireNonNull(
                responseStatusObserver,
                "responseStatusObserver"
        );
        this.httpExecutor = createHttpExecutor(maximumConcurrentRequests);
        try {
            this.client = HttpClient.newBuilder()
                    .connectTimeout(validConnectTimeout)
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .executor(httpExecutor)
                    .build();
        } catch (RuntimeException exception) {
            httpExecutor.shutdownNow();
            throw exception;
        }
    }

    @Override
    public AuthenticatedProfile verify(SessionVerificationRequest request) throws AuthenticationException {
        if (request == null) {
            throw new AuthenticationException(AuthenticationException.Reason.INVALID_INPUT, "request is missing");
        }
        requireOpen();
        if (!permits.tryAcquire()) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.OVERLOADED,
                    "session verification concurrency limit reached");
        }
        try {
            requireOpen();
            HttpRequest httpRequest = HttpRequest.newBuilder(buildRequestUri(request))
                    .timeout(requestTimeout)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<byte[]> response;
            AtomicInteger observedStatus = new AtomicInteger(-1);
            IntConsumer statusObserver = responseStatusObserver;
            try {
                response = client.send(httpRequest, information -> {
                    if (observedStatus.compareAndSet(-1, information.statusCode())) {
                        statusObserver.accept(information.statusCode());
                    }
                    return boundedBodySubscriber(information);
                });
            } catch (HttpTimeoutException exception) {
                if (observedStatus.get() == 429) {
                    throw new AuthenticationException(
                            AuthenticationException.Reason.RATE_LIMITED,
                            "session service rate limited authentication",
                            exception);
                }
                throw new AuthenticationException(
                        AuthenticationException.Reason.TIMEOUT, "session verification timed out", exception);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                if (observedStatus.get() == 429) {
                    throw new AuthenticationException(
                            AuthenticationException.Reason.RATE_LIMITED,
                            "session service rate limited authentication",
                            exception);
                }
                throw new AuthenticationException(
                        AuthenticationException.Reason.INTERRUPTED, "session verification was interrupted", exception);
            } catch (IOException exception) {
                ResponseTooLargeException oversized = findCause(exception, ResponseTooLargeException.class);
                if (observedStatus.get() == 429 || (oversized != null && oversized.statusCode == 429)) {
                    throw new AuthenticationException(
                            AuthenticationException.Reason.RATE_LIMITED,
                            "session service rate limited authentication",
                            exception);
                }
                if (oversized != null) {
                    throw new AuthenticationException(
                            AuthenticationException.Reason.INVALID_RESPONSE,
                            "session service response exceeded 64 KiB",
                            exception);
                }
                throw new AuthenticationException(
                        AuthenticationException.Reason.SERVICE_FAILURE,
                        "session service request failed closed",
                        exception);
            } catch (RejectedExecutionException exception) {
                AuthenticationException.Reason reason = closed.get()
                        ? AuthenticationException.Reason.SERVICE_FAILURE
                        : AuthenticationException.Reason.OVERLOADED;
                throw new AuthenticationException(reason, "session HTTP executor rejected work", exception);
            }

            int statusCode = response.statusCode();
            if (statusCode == 429) {
                throw new AuthenticationException(
                        AuthenticationException.Reason.RATE_LIMITED,
                        "session service rate limited authentication");
            }
            if (statusCode == 204) {
                throw new AuthenticationException(
                        AuthenticationException.Reason.NOT_AUTHENTICATED,
                        "session service did not authenticate this account");
            }
            if (statusCode != 200) {
                throw new AuthenticationException(
                        AuthenticationException.Reason.SERVICE_FAILURE,
                        "session service returned a non-success status");
            }
            byte[] body = response.body();
            if (body == null || body.length == 0 || body.length > MAX_RESPONSE_BYTES) {
                throw new AuthenticationException(
                        AuthenticationException.Reason.INVALID_RESPONSE,
                        "session service returned an empty or oversized profile");
            }
            AuthenticatedProfile profile = ProfileResponseParser.parse(body);
            if (!profile.username().equalsIgnoreCase(request.username())) {
                throw new AuthenticationException(
                        AuthenticationException.Reason.INVALID_RESPONSE,
                        "session service returned a different profile name");
            }
            return profile;
        } finally {
            permits.release();
        }
    }

    /** Stops plugin-owned HTTP resources. Repeated calls have no effect. */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        invokeNewerJdkShutdownNow();
        httpExecutor.shutdownNow();
        if (client instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception | LinkageError ignored) {
                // Java 17 has no HttpClient lifecycle API; newer-JDK cleanup is best effort.
            }
        }
    }

    private void requireOpen() throws AuthenticationException {
        if (closed.get()) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.SERVICE_FAILURE,
                    "session verifier is closed");
        }
    }

    boolean isHttpExecutorShutdown() {
        return httpExecutor.isShutdown();
    }

    private URI buildRequestUri(SessionVerificationRequest request) throws AuthenticationException {
        StringBuilder query = new StringBuilder(endpoint.toASCIIString());
        query.append("?username=").append(encode(request.username()));
        query.append("&serverId=").append(encode(request.serverDigest()));
        if (request.remoteAddress() != null) {
            query.append("&ip=").append(encode(request.remoteAddress().getHostAddress()));
        }
        try {
            return URI.create(query.toString());
        } catch (IllegalArgumentException exception) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.INVALID_INPUT, "session request URI could not be constructed");
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static ThreadPoolExecutor createHttpExecutor(int maximumConcurrentRequests) {
        int workerThreads = Math.max(1, Math.min(8, maximumConcurrentRequests));
        int queueCapacity = Math.max(32, maximumConcurrentRequests * 8);
        int executorId = EXECUTOR_IDS.incrementAndGet();
        AtomicInteger threadIds = new AtomicInteger();
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                workerThreads,
                workerThreads,
                30L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                task -> {
                    Thread thread = new Thread(
                            task,
                            "endlinkjava-session-http-" + executorId + "-" + threadIds.incrementAndGet());
                    thread.setDaemon(true);
                    thread.setContextClassLoader(ClassLoader.getPlatformClassLoader());
                    return thread;
                },
                new ThreadPoolExecutor.AbortPolicy());
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    private void invokeNewerJdkShutdownNow() {
        final Method shutdownNow;
        try {
            shutdownNow = HttpClient.class.getMethod("shutdownNow");
        } catch (NoSuchMethodException | SecurityException ignored) {
            return;
        }
        try {
            shutdownNow.invoke(client);
        } catch (IllegalAccessException | InvocationTargetException | RuntimeException | LinkageError ignored) {
            // The method is absent on Java 17 and lifecycle cleanup is best effort on newer JDKs.
        }
    }

    private static HttpResponse.BodySubscriber<byte[]> boundedBodySubscriber(HttpResponse.ResponseInfo information) {
        OptionalLong contentLength = information.headers().firstValueAsLong("Content-Length");
        boolean declaredOversize = contentLength.isPresent() && contentLength.getAsLong() > MAX_RESPONSE_BYTES;
        return new BoundedBodySubscriber(declaredOversize, information.statusCode());
    }

    private static URI validateEndpoint(URI endpoint, boolean permitLocalHttp) {
        if (endpoint == null) {
            throw new NullPointerException("endpoint");
        }
        String scheme = endpoint.getScheme();
        boolean secure = "https".equalsIgnoreCase(scheme);
        boolean localHttp = permitLocalHttp
                && "http".equalsIgnoreCase(scheme)
                && isLoopbackLiteral(endpoint.getHost());
        if ((!secure && !localHttp)
                || endpoint.getHost() == null
                || endpoint.getRawQuery() != null
                || endpoint.getRawFragment() != null
                || endpoint.getRawUserInfo() != null) {
            throw new IllegalArgumentException("session endpoint must be HTTPS (or a loopback HTTP test endpoint)");
        }
        return endpoint;
    }

    private static boolean isLoopbackLiteral(String host) {
        if (host == null) {
            return false;
        }
        String normalized = host.toLowerCase(Locale.ROOT);
        return "127.0.0.1".equals(normalized) || "::1".equals(normalized) || "[::1]".equals(normalized);
    }

    private static Duration requirePositiveDuration(Duration duration, String field) {
        if (duration == null) {
            throw new NullPointerException(field);
        }
        if (duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException(field + " must be positive");
        }
        return duration;
    }

    private static <T extends Throwable> T findCause(Throwable failure, Class<T> type) {
        Throwable current = failure;
        for (int depth = 0; current != null && depth < 16; depth++) {
            if (type.isInstance(current)) {
                return type.cast(current);
            }
            current = current.getCause();
        }
        return null;
    }

    private static final class BoundedBodySubscriber implements HttpResponse.BodySubscriber<byte[]> {
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream(1_024);
        private final CompletableFuture<byte[]> body = new CompletableFuture<>();
        private final AtomicBoolean subscribed = new AtomicBoolean();
        private final boolean declaredOversize;
        private final int statusCode;
        private Flow.Subscription subscription;
        private boolean done;

        private BoundedBodySubscriber(boolean declaredOversize, int statusCode) {
            this.declaredOversize = declaredOversize;
            this.statusCode = statusCode;
        }

        @Override
        public CompletionStage<byte[]> getBody() {
            return body;
        }

        @Override
        public void onSubscribe(Flow.Subscription newSubscription) {
            if (!subscribed.compareAndSet(false, true)) {
                newSubscription.cancel();
                return;
            }
            subscription = newSubscription;
            if (declaredOversize) {
                rejectOversize();
            } else {
                newSubscription.request(1);
            }
        }

        @Override
        public void onNext(List<ByteBuffer> chunks) {
            if (done) {
                return;
            }
            long incoming = 0;
            for (ByteBuffer chunk : chunks) {
                incoming += chunk.remaining();
                if (incoming > MAX_RESPONSE_BYTES || buffer.size() + incoming > MAX_RESPONSE_BYTES) {
                    rejectOversize();
                    return;
                }
            }
            for (ByteBuffer chunk : chunks) {
                int chunkLength = chunk.remaining();
                byte[] bytes = new byte[chunkLength];
                chunk.get(bytes);
                buffer.writeBytes(bytes);
            }
            subscription.request(1);
        }

        @Override
        public void onError(Throwable failure) {
            if (!done) {
                done = true;
                body.completeExceptionally(failure);
            }
        }

        @Override
        public void onComplete() {
            if (!done) {
                done = true;
                body.complete(buffer.toByteArray());
            }
        }

        private void rejectOversize() {
            if (!done) {
                done = true;
                subscription.cancel();
                body.completeExceptionally(new ResponseTooLargeException(statusCode));
            }
        }
    }

    private static final class ResponseTooLargeException extends IOException {
        private static final long serialVersionUID = 1L;
        private final int statusCode;

        private ResponseTooLargeException(int statusCode) {
            super("bounded response exceeded");
            this.statusCode = statusCode;
        }
    }
}
