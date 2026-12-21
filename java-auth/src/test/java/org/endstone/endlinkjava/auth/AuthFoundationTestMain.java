/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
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
import java.util.HexFormat;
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
import java.util.concurrent.atomic.AtomicLong;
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
        run("26.4 key exchange agrees with the official client", this::keyExchangeVector);
        run("26.4 key exchange refuses tampering, replay and foreign keys", this::keyExchangeRefusals);
        run("nonce mismatch fails closed", this::nonceMismatch);
        run("profile validation and immutability", this::profileValidation);
        run("strict malformed and oversized JSON rejection", this::jsonBounds);
        run("canonical session request validation", this::sessionRequestValidation);
        run("authentication admission saturates and refills", this::admissionSaturationAndRefill);
        run("authentication admission isolates addresses and bounds globally", this::admissionAddressAndGlobalBounds);
        run("authentication admission applies upstream backoff", this::admissionUpstreamBackoff);
        run("authentication admission bounds its address cache", this::admissionCacheBound);
        run("authentication admission is thread safe", this::admissionConcurrency);
        run("HTTP success and request parameters", this::httpSuccess);
        run("HTTP 204 authentication miss", this::httpNoContent);
        run("HTTP 429 is classified as rate limited", this::httpRateLimited);
        run("HTTP 429 remains rate limited when its body is truncated", this::httpTruncatedRateLimit);
        run("observed HTTP 429 survives caller interruption", this::httpInterruptedRateLimit);
        run("HTTP 500 fails closed", this::httpServerFailure);
        run("HTTP response-size bound", this::httpOversize);
        run("HTTP chunked response-size bound", this::httpChunkedOversize);
        run("HTTP request timeout", this::httpTimeout);
        run("HTTP concurrency bound", this::httpConcurrency);
        run("session verifier closes idempotently", this::verifierClose);
        System.out.println("Java auth foundation tests passed: " + passed);
    }

    private void signedSha1Vectors() throws Exception {
        InputStream resource = AuthFoundationTestMain.class.getResourceAsStream("signed-sha1-vectors.tsv");
        if (resource == null) {
            throw new AssertionError("signed SHA-1 vector resource is missing");
        }
        int vectors = 0;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource, StandardCharsets.UTF_8))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] fields = line.split("\\t", -1);
                assertEquals(2, fields.length, "signed SHA-1 vector field count");
                byte[] digest = HexFormat.of().parseHex(fields[0]);
                assertEquals(fields[1], JavaOnlineCrypto.formatSignedSha1(digest),
                        "signed SHA-1 representation for " + fields[0]);
                vectors++;
            }
        }
        assertEquals(4, vectors, "signed SHA-1 vector count");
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

    private static final long VECTOR_SALT = 0x0123456789abcdefL;
    private static final String VECTOR_CLIENT_KEY =
            "302a300506032b656e03210092ef4fc4936670270bf39339b1ce182beccee066be250b6cfa7b0533d1c3a958";
    private static final String VECTOR_SIGNATURE =
            "6dd534c70cd490377ca65803f933ee87d9210a62da191d67504036cc702480c3";

    private static JavaKeyExchange vectorExchange() throws Exception {
        java.security.KeyFactory keys = java.security.KeyFactory.getInstance("XDH");
        KeyPair pair = new KeyPair(
                keys.generatePublic(new java.security.spec.X509EncodedKeySpec(HexFormat.of().parseHex(
                        "302a300506032b656e0321003441f3871d63363df5d2237b897f364bb17479d5bad3bc8a48239a7d2fdd6955"))),
                keys.generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(HexFormat.of().parseHex(
                        "302e020100300506032b656e042204201782ceb2099711dd5ac90f2709246f7cddf4e197c36acae73cadb58c897006f7"))));
        return new JavaKeyExchange(779, VECTOR_SALT, pair);
    }

    private void keyExchangeVector() throws Exception {
        HexFormat hex = HexFormat.of();
        JavaKeyExchange.SessionKeys keys = vectorExchange().accept(
                "Player_1", hex.parseHex(VECTOR_CLIENT_KEY), hex.parseHex(VECTOR_SIGNATURE));
        assertEquals("1LP5743B0T6NKQTLBGLDA0TLB2KF7NRT7GALU8IS", keys.serverDigest(), "session server digest");
        new SessionVerificationRequest("Player_1", keys.serverDigest());
        assertEquals("fdd4d7a79b1473d2b6a7996c", hex.formatHex(keys.newEncryptCipher().update(
                "hello client".getBytes(StandardCharsets.UTF_8))), "server to client stream");
        assertEquals("hello server", new String(keys.newDecryptCipher().update(
                hex.parseHex("71cc0e81778e11e20f1aeb95")), StandardCharsets.UTF_8), "client to server stream");
    }

    private void keyExchangeRefusals() throws Exception {
        HexFormat hex = HexFormat.of();
        byte[] key = hex.parseHex(VECTOR_CLIENT_KEY);
        byte[] signature = hex.parseHex(VECTOR_SIGNATURE);
        byte[] changed = signature.clone();
        changed[0] ^= 1;
        expectAuthenticationReason(AuthenticationException.Reason.NONCE_MISMATCH,
                () -> vectorExchange().accept("Player_1", key, changed));
        expectAuthenticationReason(AuthenticationException.Reason.NONCE_MISMATCH,
                () -> vectorExchange().accept("Player_2", key, signature));
        JavaKeyExchange once = vectorExchange();
        once.accept("Player_1", key, signature);
        expectAuthenticationReason(AuthenticationException.Reason.INVALID_INPUT,
                () -> once.accept("Player_1", key, signature));
        byte[] lowOrder = key.clone();
        Arrays.fill(lowOrder, lowOrder.length - 32, lowOrder.length, (byte) 0);
        expectAuthenticationReason(AuthenticationException.Reason.CRYPTOGRAPHIC_FAILURE,
                () -> vectorExchange().accept("Player_1", lowOrder, signature));
        expectAuthenticationReason(AuthenticationException.Reason.CRYPTOGRAPHIC_FAILURE,
                () -> vectorExchange().accept("Player_1", new byte[] {1, 2, 3}, signature));
        expectAuthenticationReason(AuthenticationException.Reason.INVALID_INPUT,
                () -> vectorExchange().accept("Player_1", java.security.KeyPairGenerator.getInstance("X448")
                        .generateKeyPair().getPublic().getEncoded(), signature));
        expectAuthenticationReason(AuthenticationException.Reason.INVALID_INPUT,
                () -> vectorExchange().accept("Player_1", key, new byte[31]));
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
                "8" + "0".repeat(38) + "a",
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

    private void admissionSaturationAndRefill() throws Exception {
        AtomicLong clock = new AtomicLong();
        AuthenticationAdmission admission = new AuthenticationAdmission(
                600,
                10,
                60,
                2,
                Duration.ofSeconds(5),
                16,
                clock::get);
        InetAddress address = address(10, 0, 0, 1);
        assertTrue(admission.tryAcquire(address), "first address burst token");
        assertTrue(admission.tryAcquire(address), "second address burst token");
        assertTrue(!admission.tryAcquire(address), "address burst saturates");
        clock.addAndGet(Duration.ofMillis(999).toNanos());
        assertTrue(!admission.tryAcquire(address), "fractional refill below one token remains rejected");
        clock.addAndGet(Duration.ofMillis(1).toNanos());
        assertTrue(admission.tryAcquire(address), "one address token refills after its interval");
    }

    private void admissionAddressAndGlobalBounds() throws Exception {
        AtomicLong clock = new AtomicLong();
        AuthenticationAdmission independent = new AuthenticationAdmission(
                600,
                10,
                1,
                1,
                Duration.ofSeconds(1),
                16,
                clock::get);
        InetAddress first = address(10, 0, 0, 1);
        InetAddress second = address(10, 0, 0, 2);
        assertTrue(independent.tryAcquire(first), "first address admitted");
        assertTrue(!independent.tryAcquire(first), "first address independently saturated");
        assertTrue(independent.tryAcquire(second), "second address has an independent bucket");

        AuthenticationAdmission globallyBounded = new AuthenticationAdmission(
                1,
                2,
                600,
                10,
                Duration.ofSeconds(1),
                16,
                clock::get);
        assertTrue(globallyBounded.tryAcquire(first), "first global burst token");
        assertTrue(globallyBounded.tryAcquire(second), "second global burst token");
        assertTrue(!globallyBounded.tryAcquire(address(10, 0, 0, 3)), "global burst rejects another address");
        clock.addAndGet(Duration.ofMinutes(1).toNanos());
        assertTrue(globallyBounded.tryAcquire(address(10, 0, 0, 3)), "global token refills deterministically");
    }

    private void admissionUpstreamBackoff() throws Exception {
        AtomicLong clock = new AtomicLong();
        AuthenticationAdmission admission = new AuthenticationAdmission(
                600,
                10,
                600,
                10,
                Duration.ofSeconds(5),
                16,
                clock::get);
        InetAddress address = address(192, 0, 2, 1);
        admission.onUpstreamRateLimited();
        assertTrue(!admission.tryAcquire(address), "upstream backoff rejects immediately");
        clock.addAndGet(Duration.ofSeconds(4).toNanos());
        assertTrue(!admission.tryAcquire(address), "upstream backoff remains active");
        admission.onUpstreamRateLimited();
        clock.addAndGet(Duration.ofSeconds(4).toNanos());
        assertTrue(!admission.tryAcquire(address), "a repeated upstream signal renews full backoff");
        clock.addAndGet(Duration.ofSeconds(1).toNanos());
        assertTrue(admission.tryAcquire(address), "renewed upstream backoff expires");
    }

    private void admissionCacheBound() throws Exception {
        AtomicLong clock = new AtomicLong();
        AuthenticationAdmission admission = new AuthenticationAdmission(
                10_000,
                100,
                10_000,
                10,
                Duration.ofSeconds(1),
                3,
                clock::get);
        for (int index = 0; index < 64; index++) {
            assertTrue(admission.tryAcquire(address(198, 51, 100, index)), "rotating address admitted");
            assertTrue(admission.trackedAddressCount() <= 3, "address cache never exceeds its bound");
        }
        assertEquals(3, admission.trackedAddressCount(), "address cache reaches but does not exceed bound");
    }

    private void admissionConcurrency() throws Exception {
        AtomicLong clock = new AtomicLong();
        AuthenticationAdmission admission = new AuthenticationAdmission(
                1,
                25,
                1_000,
                100,
                Duration.ofSeconds(1),
                8,
                clock::get);
        InetAddress address = address(203, 0, 113, 9);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger admitted = new AtomicInteger();
        ExecutorService callers = Executors.newFixedThreadPool(16);
        List<Future<?>> attempts = new ArrayList<>();
        try {
            for (int count = 0; count < 100; count++) {
                attempts.add(callers.submit(() -> {
                    start.await();
                    if (admission.tryAcquire(address)) {
                        admitted.incrementAndGet();
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> attempt : attempts) {
                attempt.get(5, TimeUnit.SECONDS);
            }
        } finally {
            callers.shutdownNow();
        }
        assertEquals(25, admitted.get(), "concurrent callers cannot exceed the global burst");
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

    private void httpRateLimited() throws Exception {
        try (MockServer server = new MockServer(
                exchange -> respond(exchange, 429, "rate limited".getBytes(StandardCharsets.UTF_8)))) {
            expectAuthenticationReason(
                    AuthenticationException.Reason.RATE_LIMITED,
                    () -> server.verifier(Duration.ofSeconds(2), 1)
                            .verify(new SessionVerificationRequest("Player_1", "123abc")));
        }
        byte[] oversizedRateLimitBody = new byte[JdkSessionVerifier.MAX_RESPONSE_BYTES + 1];
        try (MockServer server = new MockServer(exchange -> respond(exchange, 429, oversizedRateLimitBody))) {
            expectAuthenticationReason(
                    AuthenticationException.Reason.RATE_LIMITED,
                    () -> server.verifier(Duration.ofSeconds(2), 1)
                            .verify(new SessionVerificationRequest("Player_1", "123abc")));
        }
    }

    private void httpTruncatedRateLimit() throws Exception {
        try (MockServer server = new MockServer(exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(429, 64);
                exchange.getResponseBody().write('x');
            }
        })) {
            expectAuthenticationReason(
                    AuthenticationException.Reason.RATE_LIMITED,
                    () -> server.verifier(Duration.ofSeconds(2), 1)
                            .verify(new SessionVerificationRequest("Player_1", "123abc")));
        }
    }

    private void httpInterruptedRateLimit() throws Exception {
        CountDownLatch releaseBody = new CountDownLatch(1);
        CountDownLatch statusObserved = new CountDownLatch(1);
        try (MockServer server = new MockServer(exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(429, 64);
                exchange.getResponseBody().write('x');
                exchange.getResponseBody().flush();
                releaseBody.await(3, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        })) {
            JdkSessionVerifier verifier = server.verifier(
                    Duration.ofSeconds(5),
                    1,
                    ignored -> statusObserved.countDown()
            );
            AtomicReference<AuthenticationException> authenticationFailure = new AtomicReference<>();
            AtomicReference<Throwable> unexpected = new AtomicReference<>();
            AtomicReference<Boolean> interruptPreserved = new AtomicReference<>(false);
            Thread caller = new Thread(() -> {
                try {
                    verifier.verify(new SessionVerificationRequest("Player_1", "123abc"));
                    unexpected.set(new AssertionError("interrupted 429 verification unexpectedly succeeded"));
                } catch (AuthenticationException exception) {
                    authenticationFailure.set(exception);
                    interruptPreserved.set(Thread.currentThread().isInterrupted());
                } catch (Throwable failure) {
                    unexpected.set(failure);
                }
            }, "endlinkjava-auth-interrupted-429");
            caller.setDaemon(true);
            caller.start();
            try {
                assertTrue(statusObserved.await(2, TimeUnit.SECONDS), "429 status reached the verifier");
                caller.interrupt();
                caller.join(2_000);
                assertTrue(!caller.isAlive(), "interrupted 429 verifier returned promptly");
                if (unexpected.get() != null) {
                    throw new AssertionError("interrupted 429 verifier failed unexpectedly", unexpected.get());
                }
                assertEquals(
                        AuthenticationException.Reason.RATE_LIMITED,
                        authenticationFailure.get().reason(),
                        "observed 429 takes precedence over interruption"
                );
                assertTrue(Boolean.TRUE.equals(interruptPreserved.get()), "caller interrupt status is preserved");
            } finally {
                releaseBody.countDown();
            }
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

    private void verifierClose() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        try (MockServer server = new MockServer(exchange -> {
            requests.incrementAndGet();
            respond(exchange, 200, PROFILE_JSON.getBytes(StandardCharsets.UTF_8));
        })) {
            JdkSessionVerifier verifier = server.verifier(Duration.ofSeconds(2), 1);
            assertEquals(
                    "Player_1",
                    verifier.verify(new SessionVerificationRequest("Player_1", "123abc")).username(),
                    "verifier works before close");
            verifier.close();
            verifier.close();
            assertTrue(verifier.isHttpExecutorShutdown(), "close shuts down the plugin-owned HTTP executor");
            expectAuthenticationReason(
                    AuthenticationException.Reason.SERVICE_FAILURE,
                    () -> verifier.verify(new SessionVerificationRequest("Player_1", "123abc")));
            assertEquals(1, requests.get(), "closed verifier rejects before contacting upstream");
        }

        AuthenticatedProfile injectedProfile = new AuthenticatedProfile(
                UUID.fromString("01234567-89ab-cdef-0123-456789abcdef"), "Player_1", List.of());
        SessionVerifier injected = ignored -> injectedProfile;
        injected.close();
        assertEquals(injectedProfile,
                injected.verify(new SessionVerificationRequest("Player_1", "123abc")),
                "default close preserves functional injected verifiers");
    }

    private static InetAddress address(int first, int second, int third, int fourth) throws IOException {
        return InetAddress.getByAddress(new byte[] {
                (byte) first,
                (byte) second,
                (byte) third,
                (byte) fourth
        });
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
        private final List<JdkSessionVerifier> verifiers = new ArrayList<>();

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

        private synchronized JdkSessionVerifier verifier(Duration requestTimeout, int concurrency) {
            return verifier(requestTimeout, concurrency, ignored -> { });
        }

        private synchronized JdkSessionVerifier verifier(
                Duration requestTimeout,
                int concurrency,
                java.util.function.IntConsumer responseStatusObserver) {
            JdkSessionVerifier verifier = new JdkSessionVerifier(
                    java.net.URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/hasJoined"),
                    Duration.ofSeconds(1),
                    requestTimeout,
                    concurrency,
                    responseStatusObserver);
            verifiers.add(verifier);
            return verifier;
        }

        @Override
        public synchronized void close() {
            for (JdkSessionVerifier verifier : verifiers) {
                verifier.close();
            }
            verifiers.clear();
            server.stop(0);
            executor.shutdownNow();
        }
    }
}
