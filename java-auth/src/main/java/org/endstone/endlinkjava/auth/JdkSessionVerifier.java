/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

/** A bounded, fail-closed {@code hasJoined} verifier built only on JDK HTTP APIs. */
public final class JdkSessionVerifier implements SessionVerifier {
    public static final int MAX_RESPONSE_BYTES = StrictJsonParser.MAX_INPUT_BYTES;
    public static final URI MOJANG_HAS_JOINED = URI.create(
            "https://sessionserver.mojang.com/session/minecraft/hasJoined");

    private final URI endpoint;
    private final Duration requestTimeout;
    private final HttpClient client;
    private final Semaphore permits;

    /** Creates a verifier for Mojang's official HTTPS session endpoint. */
    public JdkSessionVerifier(Duration connectTimeout, Duration requestTimeout, int maximumConcurrentRequests) {
        this(MOJANG_HAS_JOINED, connectTimeout, requestTimeout, maximumConcurrentRequests, false);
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
        this(endpoint, connectTimeout, requestTimeout, maximumConcurrentRequests, true);
    }

    private JdkSessionVerifier(
            URI endpoint,
            Duration connectTimeout,
            Duration requestTimeout,
            int maximumConcurrentRequests,
            boolean permitLocalHttp) {
        this.endpoint = validateEndpoint(endpoint, permitLocalHttp);
        this.requestTimeout = requirePositiveDuration(requestTimeout, "requestTimeout");
        Duration validConnectTimeout = requirePositiveDuration(connectTimeout, "connectTimeout");
        if (maximumConcurrentRequests < 1 || maximumConcurrentRequests > 100) {
            throw new IllegalArgumentException("maximumConcurrentRequests must be between 1 and 100");
        }
        this.permits = new Semaphore(maximumConcurrentRequests, true);
        this.client = HttpClient.newBuilder()
                .connectTimeout(validConnectTimeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public AuthenticatedProfile verify(SessionVerificationRequest request) throws AuthenticationException {
        if (request == null) {
            throw new AuthenticationException(AuthenticationException.Reason.INVALID_INPUT, "request is missing");
        }
        if (!permits.tryAcquire()) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.OVERLOADED,
                    "session verification concurrency limit reached");
        }
        try {
            HttpRequest httpRequest = HttpRequest.newBuilder(buildRequestUri(request))
                    .timeout(requestTimeout)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<byte[]> response;
            try {
                response = client.send(httpRequest, JdkSessionVerifier::boundedBodySubscriber);
            } catch (HttpTimeoutException exception) {
                throw new AuthenticationException(
                        AuthenticationException.Reason.TIMEOUT, "session verification timed out", exception);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new AuthenticationException(
                        AuthenticationException.Reason.INTERRUPTED, "session verification was interrupted", exception);
            } catch (IOException exception) {
                if (hasCause(exception, ResponseTooLargeException.class)) {
                    throw new AuthenticationException(
                            AuthenticationException.Reason.INVALID_RESPONSE,
                            "session service response exceeded 64 KiB",
                            exception);
                }
                throw new AuthenticationException(
                        AuthenticationException.Reason.SERVICE_FAILURE,
                        "session service request failed closed",
                        exception);
            }

            int statusCode = response.statusCode();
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

    private static HttpResponse.BodySubscriber<byte[]> boundedBodySubscriber(HttpResponse.ResponseInfo information) {
        OptionalLong contentLength = information.headers().firstValueAsLong("Content-Length");
        boolean declaredOversize = contentLength.isPresent() && contentLength.getAsLong() > MAX_RESPONSE_BYTES;
        return new BoundedBodySubscriber(declaredOversize);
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

    private static boolean hasCause(Throwable failure, Class<? extends Throwable> type) {
        Throwable current = failure;
        for (int depth = 0; current != null && depth < 16; depth++) {
            if (type.isInstance(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static final class BoundedBodySubscriber implements HttpResponse.BodySubscriber<byte[]> {
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream(1_024);
        private final CompletableFuture<byte[]> body = new CompletableFuture<>();
        private final AtomicBoolean subscribed = new AtomicBoolean();
        private final boolean declaredOversize;
        private Flow.Subscription subscription;
        private boolean done;

        private BoundedBodySubscriber(boolean declaredOversize) {
            this.declaredOversize = declaredOversize;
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
                body.completeExceptionally(new ResponseTooLargeException());
            }
        }
    }

    private static final class ResponseTooLargeException extends IOException {
        private static final long serialVersionUID = 1L;

        private ResponseTooLargeException() {
            super("bounded response exceeded");
        }
    }
}
