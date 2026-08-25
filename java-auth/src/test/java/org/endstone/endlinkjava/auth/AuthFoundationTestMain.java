/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/** Dependency-free executable tests for the Java online-authentication foundation. */
public final class AuthFoundationTestMain {
    private static final String PROFILE_ID = "0123456789abcdef0123456789abcdef";
    private static final String PROFILE_JSON = "{\"id\":\"" + PROFILE_ID
            + "\",\"name\":\"Player_1\",\"properties\":[{\"name\":\"textures\","
            + "\"value\":\"YWJj\",\"signature\":\"c2ln\"}]}";

    private int passed;

    public static void main(String[] arguments) throws Exception {
        new AuthFoundationTestMain().runAll();
    }

    private void runAll() throws Exception {
        run("signed SHA-1 vectors", this::signedSha1Vectors);
        run("RSA response and AES stream roundtrip", this::cryptoRoundTrip);
        run("one-shot login challenge", this::oneShotLoginChallenge);
        run("nonce mismatch fails closed", this::nonceMismatch);
        run("profile validation and immutability", this::profileValidation);
        run("strict malformed and oversized JSON rejection", this::jsonBounds);
        run("canonical session request validation", this::sessionRequestValidation);
        run("HTTP success and request parameters", this::httpSuccess);
        run("HTTP 204 authentication miss", this::httpNoContent);
        run("HTTP 500 fails closed", this::httpServerFailure);
        run("HTTP response-size bound", this::httpOversize);
        run("HTTP chunked response-size bound", this::httpChunkedOversize);
        run("HTTP request timeout", this::httpTimeout);
        run("HTTP concurrency bound", this::httpConcurrency);
        System.out.println("Java auth foundation tests passed: " + passed);
    }

    private void signedSha1Vectors() throws Exception {
        assertEquals(
                "4ed1f46bbe04bc756bcb17c0c7ce3e4632f06a48",
                signedSha1Of("Notch"),
                "positive signed hash vector");
        assertEquals(
                "-7c9d5b0044c130109a5d7b5fb5c317c02b4e28c1",
                signedSha1Of("jeb_"),
                "negative signed hash vector");
        assertEquals(
                "88e16a1019277b15d58faf0541e11910eb756f6",
                signedSha1Of("simon"),
                "second positive signed hash vector");
        expectThrows(IllegalArgumentException.class, () -> JavaOnlineCrypto.formatSignedSha1(new byte[19]));
    }

    private void cryptoRoundTrip() throws Exception {
        KeyPair keyPair = JavaOnlineCrypto.generateRsaKeyPair();
        assertEquals(
                JavaOnlineCrypto.RSA_BITS,
                ((RSAPublicKey) keyPair.getPublic()).getModulus().bitLength(),
                "RSA key size");

        byte[] secretBytes = new byte[JavaOnlineCrypto.AES_SECRET_BYTES];
        for (int index = 0; index < secretBytes.length; index++) {
            secretBytes[index] = (byte) (index * 7 + 3);
        }
        byte[] nonce = {(byte) 0xa5, 0x19, 0x00, 0x7f};
        SecretKey decrypted = JavaOnlineCrypto.decryptAndValidateResponse(
                keyPair.getPrivate(),
                rsaEncrypt(keyPair, secretBytes),
                rsaEncrypt(keyPair, nonce),
                nonce.clone());
        assertArrayEquals(secretBytes, decrypted.getEncoded(), "decrypted AES secret");

        Cipher encrypt = JavaOnlineCrypto.newEncryptCipher(decrypted);
        byte[] plaintextA = "stateful ".getBytes(StandardCharsets.UTF_8);
        byte[] plaintextB = "CFB8 stream".getBytes(StandardCharsets.UTF_8);
        byte[] ciphertext = concatenate(encrypt.update(plaintextA), encrypt.doFinal(plaintextB));

        Cipher decrypt = JavaOnlineCrypto.newDecryptCipher(decrypted);
        byte[] recovered = concatenate(
                decrypt.update(ciphertext, 0, 5),
                decrypt.doFinal(ciphertext, 5, ciphertext.length - 5));
        assertArrayEquals(concatenate(plaintextA, plaintextB), recovered, "AES CFB8 stream roundtrip");

        String actualDigest = JavaOnlineCrypto.serverDigest("", decrypted, keyPair.getPublic());
        MessageDigest expected = MessageDigest.getInstance("SHA-1");
        expected.update(decrypted.getEncoded());
        expected.update(keyPair.getPublic().getEncoded());
        assertEquals(new BigInteger(expected.digest()).toString(16), actualDigest, "composed server digest");

        String latin1ServerId = "\u00e9";
        MessageDigest latin1Expected = MessageDigest.getInstance("SHA-1");
        latin1Expected.update(latin1ServerId.getBytes(StandardCharsets.ISO_8859_1));
        latin1Expected.update(decrypted.getEncoded());
        latin1Expected.update(keyPair.getPublic().getEncoded());
        assertEquals(
                new BigInteger(latin1Expected.digest()).toString(16),
                JavaOnlineCrypto.serverDigest(latin1ServerId, decrypted, keyPair.getPublic()),
                "ISO-8859-1 server id digest");
        expectAuthenticationReason(
                AuthenticationException.Reason.INVALID_INPUT,
                () -> JavaOnlineCrypto.serverDigest("\u0100", decrypted, keyPair.getPublic()));
        expectAuthenticationReason(
                AuthenticationException.Reason.INVALID_INPUT,
                () -> JavaOnlineCrypto.serverDigest("a".repeat(21), decrypted, keyPair.getPublic()));
    }

    private void oneShotLoginChallenge() throws Exception {
        KeyPair keyPair = JavaOnlineCrypto.generateRsaKeyPair();
        byte[] token = {4, 3, 2, 1};
        byte[] secret = new byte[JavaOnlineCrypto.AES_SECRET_BYTES];
        Arrays.fill(secret, (byte) 0x5a);

        JavaLoginChallenge challenge = JavaLoginChallenge.forTesting(token);
        byte[] transmitted = challenge.verifyToken();
        transmitted[0] = 99;
        assertArrayEquals(token, challenge.verifyToken(), "challenge token is defensively copied");
        SecretKey key = challenge.consume(
                keyPair.getPrivate(), rsaEncrypt(keyPair, secret), rsaEncrypt(keyPair, token));
        assertArrayEquals(secret, key.getEncoded(), "one-shot challenge returns decrypted secret");
        assertTrue(challenge.isConsumed(), "successful challenge is consumed");
        expectAuthenticationReason(AuthenticationException.Reason.INVALID_INPUT, challenge::verifyToken);
        expectAuthenticationReason(
                AuthenticationException.Reason.INVALID_INPUT,
                () -> challenge.consume(
                        keyPair.getPrivate(), rsaEncrypt(keyPair, secret), rsaEncrypt(keyPair, token)));

        JavaLoginChallenge rejected = JavaLoginChallenge.forTesting(token);
        expectAuthenticationReason(
                AuthenticationException.Reason.NONCE_MISMATCH,
                () -> rejected.consume(
                        keyPair.getPrivate(),
                        rsaEncrypt(keyPair, secret),
                        rsaEncrypt(keyPair, new byte[] {9, 8, 7, 6})));
        expectAuthenticationReason(AuthenticationException.Reason.INVALID_INPUT, rejected::verifyToken);

        JavaLoginChallenge abandoned = JavaLoginChallenge.create();
        assertEquals(JavaLoginChallenge.VERIFY_TOKEN_BYTES, abandoned.verifyToken().length, "generated token length");
        abandoned.close();
        expectAuthenticationReason(AuthenticationException.Reason.INVALID_INPUT, abandoned::verifyToken);
    }

    private void nonceMismatch() throws Exception {
        KeyPair keyPair = JavaOnlineCrypto.generateRsaKeyPair();
        byte[] secret = new byte[16];
        byte[] nonce = {1, 2, 3, 4};
        byte[] wrongNonce = {1, 2, 3, 5};
        expectAuthenticationReason(
                AuthenticationException.Reason.NONCE_MISMATCH,
                () -> JavaOnlineCrypto.decryptAndValidateResponse(
                        keyPair.getPrivate(),
                        rsaEncrypt(keyPair, secret),
                        rsaEncrypt(keyPair, nonce),
                        wrongNonce));
        expectAuthenticationReason(
                AuthenticationException.Reason.CRYPTOGRAPHIC_FAILURE,
                () -> JavaOnlineCrypto.decryptAndValidateResponse(
                        keyPair.getPrivate(), new byte[127], new byte[128], nonce));
    }

    private void profileValidation() throws Exception {
        List<ProfileProperty> source = new ArrayList<>();
        source.add(new ProfileProperty("textures", "YWJj", "c2ln"));
        AuthenticatedProfile profile = new AuthenticatedProfile(
                UUID.fromString("01234567-89ab-cdef-0123-456789abcdef"), "Player_1", source);
        source.clear();
        assertEquals(1, profile.properties().size(), "properties defensively copied");
        expectThrows(UnsupportedOperationException.class,
                () -> profile.properties().add(new ProfileProperty("x", "y")));

        for (String username : List.of("", "a", "ab", "seventeen_chars___", "space name", "unicode_é", "star*")) {
            expectThrows(IllegalArgumentException.class,
                    () -> new AuthenticatedProfile(UUID.randomUUID(), username, List.of()));
        }
        expectThrows(IllegalArgumentException.class,
                () -> new AuthenticatedProfile(new UUID(0, 0), "Player", List.of()));
        expectThrows(IllegalArgumentException.class, () -> new ProfileProperty("bad name", "value"));
        expectThrows(IllegalArgumentException.class, () -> new ProfileProperty("name", "bad\nvalue"));

        List<ProfileProperty> tooMany = new ArrayList<>();
        for (int count = 0; count < 17; count++) {
            tooMany.add(new ProfileProperty("p" + count, "v"));
        }
        expectThrows(IllegalArgumentException.class,
                () -> new AuthenticatedProfile(UUID.randomUUID(), "Player", tooMany));

        String maximumValue = "a".repeat(JavaIdentityRules.MAX_PROPERTY_VALUE_CHARS);
        expectThrows(IllegalArgumentException.class,
                () -> new AuthenticatedProfile(
                        UUID.randomUUID(),
                        "Player",
                        List.of(new ProfileProperty("a", maximumValue), new ProfileProperty("b", maximumValue))));
    }

    private void jsonBounds() throws Exception {
        AuthenticatedProfile parsed = ProfileResponseParser.parse(PROFILE_JSON.getBytes(StandardCharsets.UTF_8));
        assertEquals("Player_1", parsed.username(), "valid bounded profile name");
        assertEquals(1, parsed.properties().size(), "valid bounded property count");

        assertInvalidProfile("{\"id\":\"" + PROFILE_ID + "\",\"id\":\"" + PROFILE_ID
                + "\",\"name\":\"Player_1\"}");
        assertInvalidProfile("{\"id\":\"short\",\"name\":\"Player_1\"}");
        assertInvalidProfile("{\"id\":\"01234567-89ab-cdef-0123-456789abcdef\",\"name\":\"Player_1\"}");
        assertInvalidProfile("{\"id\":\"0123456789ABCDEF0123456789ABCDEF\",\"name\":\"Player_1\"}");
        AuthenticatedProfile extended = ProfileResponseParser.parse(("{\"id\":\"" + PROFILE_ID
                + "\",\"name\":\"Player_1\",\"profileActions\":[],\"future\":null}")
                .getBytes(StandardCharsets.UTF_8));
        assertEquals("Player_1", extended.username(), "bounded unknown response members are safely ignored");
        assertInvalidProfile("{\"id\":\"" + PROFILE_ID
                + "\",\"name\":\"Player_1\",\"properties\":[{\"name\":\"textures\","
                + "\"value\":\"\\uD800\"}]}");
        assertInvalidProfile("{\"id\":\"" + PROFILE_ID
                + "\",\"name\":\"Player_1\",\"properties\":[{\"name\":\"textures\",\"value\":\""
                + "a".repeat(StrictJsonParser.MAX_STRING_CHARS + 1) + "\"}]}");

        byte[] malformedUtf8 = {(byte) 0xc3, 0x28};
        expectAuthenticationReason(
                AuthenticationException.Reason.INVALID_RESPONSE,
                () -> ProfileResponseParser.parse(malformedUtf8));
        byte[] oversizedDocument = new byte[StrictJsonParser.MAX_INPUT_BYTES + 1];
        Arrays.fill(oversizedDocument, (byte) ' ');
        expectAuthenticationReason(
                AuthenticationException.Reason.INVALID_RESPONSE,
                () -> ProfileResponseParser.parse(oversizedDocument));

        String nested = "0";
        for (int depth = 0; depth < StrictJsonParser.MAX_DEPTH + 2; depth++) {
            nested = "[" + nested + "]";
        }
        String tooDeep = nested;
        expectThrows(StrictJsonParser.JsonFormatException.class,
                () -> StrictJsonParser.parse(tooDeep.getBytes(StandardCharsets.UTF_8)));
    }

    private void sessionRequestValidation() throws Exception {
        new SessionVerificationRequest("Player_1", "0");
        new SessionVerificationRequest("Player_1", "7" + "f".repeat(39));
        new SessionVerificationRequest("Player_1", "-8" + "0".repeat(39));
        for (String invalid : List.of(
                "-0",
                "+1",
                "01",
                "ABC",
                "8" + "0".repeat(39),
                "-8" + "0".repeat(38) + "1",
                "-" + "f".repeat(40))) {
            expectThrows(
                    IllegalArgumentException.class,
                    () -> new SessionVerificationRequest("Player_1", invalid));
        }
        expectThrows(
                IllegalArgumentException.class,
                () -> new JdkSessionVerifier(Duration.ofSeconds(1), Duration.ofSeconds(1), 101));
    }

    private void httpSuccess() throws Exception {
        AtomicReference<String> query = new AtomicReference<>();
        try (MockServer server = new MockServer(exchange -> {
            query.set(exchange.getRequestURI().getRawQuery());
            respond(exchange, 200, PROFILE_JSON.getBytes(StandardCharsets.UTF_8));
        })) {
            JdkSessionVerifier verifier = server.verifier(Duration.ofSeconds(2), 2);
            InetAddress address = InetAddress.getByAddress(new byte[] {(byte) 203, 0, 113, 7});
            AuthenticatedProfile profile = verifier.verify(
                    new SessionVerificationRequest("Player_1", "-123abc", address));
            assertEquals("Player_1", profile.username(), "HTTP profile username");
            assertEquals(
                    "username=Player_1&serverId=-123abc&ip=203.0.113.7",
                    query.get(),
                    "hasJoined query");
        }
    }

    private void httpNoContent() throws Exception {
        try (MockServer server = new MockServer(exchange -> respond(exchange, 204, null))) {
            expectAuthenticationReason(
                    AuthenticationException.Reason.NOT_AUTHENTICATED,
                    () -> server.verifier(Duration.ofSeconds(2), 1)
                            .verify(new SessionVerificationRequest("Player_1", "123abc")));
        }
    }

    private void httpServerFailure() throws Exception {
        try (MockServer server = new MockServer(
                exchange -> respond(exchange, 500, "failure".getBytes(StandardCharsets.UTF_8)))) {
            expectAuthenticationReason(
                    AuthenticationException.Reason.SERVICE_FAILURE,
                    () -> server.verifier(Duration.ofSeconds(2), 1)
                            .verify(new SessionVerificationRequest("Player_1", "123abc")));
        }
    }

    private void httpOversize() throws Exception {
        byte[] oversized = new byte[JdkSessionVerifier.MAX_RESPONSE_BYTES + 1];
        Arrays.fill(oversized, (byte) 'x');
        try (MockServer server = new MockServer(exchange -> respond(exchange, 200, oversized))) {
            expectAuthenticationReason(
                    AuthenticationException.Reason.INVALID_RESPONSE,
                    () -> server.verifier(Duration.ofSeconds(2), 1)
                            .verify(new SessionVerificationRequest("Player_1", "123abc")));
        }
    }

    private void httpChunkedOversize() throws Exception {
        byte[] oversized = new byte[JdkSessionVerifier.MAX_RESPONSE_BYTES + 1];
        Arrays.fill(oversized, (byte) 'x');
        try (MockServer server = new MockServer(exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, 0);
                exchange.getResponseBody().write(oversized);
            }
        })) {
            expectAuthenticationReason(
                    AuthenticationException.Reason.INVALID_RESPONSE,
                    () -> server.verifier(Duration.ofSeconds(2), 1)
                            .verify(new SessionVerificationRequest("Player_1", "123abc")));
        }
    }

    private void httpTimeout() throws Exception {
        CountDownLatch handlerEntered = new CountDownLatch(1);
        CountDownLatch releaseHandler = new CountDownLatch(1);
        AtomicInteger requests = new AtomicInteger();
        try (MockServer server = new MockServer(exchange -> {
            handlerEntered.countDown();
            try {
                if (requests.incrementAndGet() == 1) {
                    releaseHandler.await(3, TimeUnit.SECONDS);
                }
                respond(exchange, 200, PROFILE_JSON.getBytes(StandardCharsets.UTF_8));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } catch (IOException ignored) {
                // The timed-out client is expected to close before this test handler responds.
            }
        })) {
            JdkSessionVerifier verifier = server.verifier(Duration.ofMillis(100), 1);
            try {
                expectAuthenticationReason(
                        AuthenticationException.Reason.TIMEOUT,
                        () -> verifier.verify(new SessionVerificationRequest("Player_1", "123abc")));
                assertTrue(handlerEntered.await(1, TimeUnit.SECONDS), "timeout request reached mock server");
            } finally {
                releaseHandler.countDown();
            }
            assertEquals(
                    "Player_1",
                    verifier.verify(new SessionVerificationRequest("Player_1", "123abc")).username(),
                    "permit is reusable after timeout");
        }
    }

    private void httpConcurrency() throws Exception {
        CountDownLatch handlerEntered = new CountDownLatch(1);
        CountDownLatch releaseHandler = new CountDownLatch(1);
        AtomicInteger activeHandlers = new AtomicInteger();
        AtomicInteger maximumHandlers = new AtomicInteger();
        try (MockServer server = new MockServer(exchange -> {
            int active = activeHandlers.incrementAndGet();
            maximumHandlers.accumulateAndGet(active, Math::max);
            handlerEntered.countDown();
            try {
                releaseHandler.await(3, TimeUnit.SECONDS);
                respond(exchange, 200, PROFILE_JSON.getBytes(StandardCharsets.UTF_8));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } finally {
                activeHandlers.decrementAndGet();
            }
        })) {
            JdkSessionVerifier verifier = server.verifier(Duration.ofSeconds(3), 1);
            ExecutorService caller = Executors.newSingleThreadExecutor();
            Future<AuthenticatedProfile> first = caller.submit(
                    () -> verifier.verify(new SessionVerificationRequest("Player_1", "123abc")));
            try {
                assertTrue(handlerEntered.await(2, TimeUnit.SECONDS), "first request reached mock server");
                expectAuthenticationReason(
                        AuthenticationException.Reason.OVERLOADED,
                        () -> verifier.verify(new SessionVerificationRequest("Player_1", "123abc")));
                releaseHandler.countDown();
                assertEquals("Player_1", get(first).username(), "first bounded request completes");
                assertEquals(1, maximumHandlers.get(), "only one request reached server concurrently");
            } finally {
                releaseHandler.countDown();
                caller.shutdownNow();
            }
        }
    }

    private static String signedSha1Of(String value) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-1").digest(value.getBytes(StandardCharsets.ISO_8859_1));
        return JavaOnlineCrypto.formatSignedSha1(digest);
    }

    private static byte[] rsaEncrypt(KeyPair pair, byte[] value) throws Exception {
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, pair.getPublic());
        return cipher.doFinal(value);
    }

    private static byte[] concatenate(byte[] first, byte[] second) {
        byte[] safeFirst = first == null ? new byte[0] : first;
        byte[] safeSecond = second == null ? new byte[0] : second;
        byte[] result = Arrays.copyOf(safeFirst, safeFirst.length + safeSecond.length);
        System.arraycopy(safeSecond, 0, result, safeFirst.length, safeSecond.length);
        return result;
    }

    private static void assertInvalidProfile(String json) throws Exception {
        expectAuthenticationReason(
                AuthenticationException.Reason.INVALID_RESPONSE,
                () -> ProfileResponseParser.parse(json.getBytes(StandardCharsets.UTF_8)));
    }

    private static AuthenticatedProfile get(Future<AuthenticatedProfile> future) throws Exception {
        try {
            return future.get(5, TimeUnit.SECONDS);
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof Exception checked) {
                throw checked;
            }
            throw exception;
        } catch (TimeoutException exception) {
            throw new AssertionError("background verification did not complete", exception);
        }
    }

    private void run(String name, ThrowingRunnable test) throws Exception {
        try {
            test.run();
            passed++;
        } catch (Throwable failure) {
            throw new AssertionError("Test failed: " + name, failure);
        }
    }

    private static void expectAuthenticationReason(
            AuthenticationException.Reason expected,
            ThrowingRunnable operation) throws Exception {
        try {
            operation.run();
        } catch (AuthenticationException exception) {
            assertEquals(expected, exception.reason(), "authentication failure reason");
            return;
        }
        throw new AssertionError("expected AuthenticationException with reason " + expected);
    }

    private static <T extends Throwable> void expectThrows(Class<T> expected, ThrowingRunnable operation)
            throws Exception {
        try {
            operation.run();
        } catch (Throwable failure) {
            if (expected.isInstance(failure)) {
                return;
            }
            throw new AssertionError("expected " + expected.getName() + " but caught " + failure, failure);
        }
        throw new AssertionError("expected " + expected.getName());
    }

    private static void assertEquals(Object expected, Object actual, String detail) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(detail + ": expected " + expected + " but was " + actual);
        }
    }

    private static void assertArrayEquals(byte[] expected, byte[] actual, String detail) {
        if (!Arrays.equals(expected, actual)) {
            throw new AssertionError(detail + ": byte arrays differ");
        }
    }

    private static void assertTrue(boolean condition, String detail) {
        if (!condition) {
            throw new AssertionError(detail);
        }
    }

    private static void respond(HttpExchange exchange, int status, byte[] body) throws IOException {
        try (exchange) {
            if (body == null) {
                exchange.sendResponseHeaders(status, -1);
                return;
            }
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static final class MockServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;

        private MockServer(HttpHandler handler) throws IOException {
            InetAddress loopback = InetAddress.getByAddress(new byte[] {127, 0, 0, 1});
            server = HttpServer.create(new InetSocketAddress(loopback, 0), 0);
            executor = Executors.newCachedThreadPool(task -> {
                Thread thread = new Thread(task, "endlinkjava-auth-mock");
                thread.setDaemon(true);
                return thread;
            });
            server.setExecutor(executor);
            server.createContext("/hasJoined", handler);
            server.start();
        }

        private JdkSessionVerifier verifier(Duration requestTimeout, int concurrency) {
            return new JdkSessionVerifier(
                    java.net.URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/hasJoined"),
                    Duration.ofSeconds(1),
                    requestTimeout,
                    concurrency);
        }

        @Override
        public void close() {
            server.stop(0);
            executor.shutdownNow();
        }
    }
}
