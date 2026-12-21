/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.interfaces.XECPublicKey;
import java.security.spec.NamedParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Random;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class JavaKeyExchange implements AutoCloseable {
    public static final String SERVER_NAME = "server";
    public static final int SIGNATURE_BYTES = 32;
    public static final int MAX_PUBLIC_KEY_BYTES = 128;

    private static final String KEY_ALGORITHM = "XDH";
    private static final String HMAC = "HmacSHA256";
    private static final String AES_TRANSFORMATION = "AES/CFB8/NoPadding";
    private static final int STREAM_KEY_BYTES = 16;
    private static final int IV_BYTES = 16;
    private static final int DIGEST_BYTES = 25;
    private static final byte SEPARATOR = '+';
    private static final byte AUTHENTICATED = 1;
    private static final String BASE_32_HEX = "0123456789ABCDEFGHIJKLMNOPQRSTUV";
    private static final byte[] FIXED_SALT = ByteBuffer.allocate(24)
            .putLong(3195254534265565831L)
            .putLong(8302438179253405948L)
            .putLong(6794457759077931664L)
            .array();
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final int protocol;
    private final long salt;
    private final KeyPair keyPair;
    private boolean consumed;

    JavaKeyExchange(int protocol, long salt, KeyPair keyPair) {
        this.protocol = protocol;
        this.salt = salt;
        this.keyPair = keyPair;
    }

    public static JavaKeyExchange create(int protocol) throws AuthenticationException {
        return new JavaKeyExchange(protocol, SECURE_RANDOM.nextLong(), generateKeyPair());
    }

    static KeyPair generateKeyPair() throws AuthenticationException {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance(KEY_ALGORITHM);
            generator.initialize(NamedParameterSpec.X25519, SECURE_RANDOM);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException exception) {
            throw failure(exception);
        }
    }

    public long salt() {
        return salt;
    }

    public byte[] publicKey() {
        return keyPair.getPublic().getEncoded();
    }

    public SessionKeys accept(String username, byte[] clientPublicKey, byte[] signature)
            throws AuthenticationException {
        if (username == null || clientPublicKey == null || clientPublicKey.length == 0
                || clientPublicKey.length > MAX_PUBLIC_KEY_BYTES
                || signature == null || signature.length != SIGNATURE_BYTES) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.INVALID_INPUT, "key response fields are malformed");
        }
        synchronized (this) {
            if (consumed) {
                throw new AuthenticationException(
                        AuthenticationException.Reason.INVALID_INPUT, "key exchange was already used or closed");
            }
            consumed = true;
        }
        PublicKey clientKey = decodePublicKey(clientPublicKey);
        SessionKeys keys = derive(protocol, salt, keyPair, clientKey, username, keyPair.getPublic(), clientKey);
        if (!MessageDigest.isEqual(keys.signature, signature)) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.NONCE_MISMATCH, "key exchange signature did not match");
        }
        return keys;
    }

    @Override
    public synchronized void close() {
        consumed = true;
    }

    static PublicKey decodePublicKey(byte[] encoded) throws AuthenticationException {
        try {
            PublicKey key = KeyFactory.getInstance(KEY_ALGORITHM).generatePublic(new X509EncodedKeySpec(encoded));
            if (!(key instanceof XECPublicKey curveKey)
                    || !(curveKey.getParams() instanceof NamedParameterSpec curve)
                    || !NamedParameterSpec.X25519.getName().equals(curve.getName())) {
                throw new AuthenticationException(
                        AuthenticationException.Reason.INVALID_INPUT, "client key is not an X25519 key");
            }
            return key;
        } catch (GeneralSecurityException exception) {
            throw failure(exception);
        }
    }

    static SessionKeys derive(int protocol, long salt, KeyPair own, PublicKey peer, String username,
            PublicKey serverKey, PublicKey clientKey) throws AuthenticationException {
        byte[] secret = null;
        byte[] extracted = null;
        try {
            KeyAgreement agreement = KeyAgreement.getInstance(KEY_ALGORITHM);
            agreement.init(own.getPrivate(), NamedParameterSpec.X25519);
            agreement.doPhase(peer, true);
            secret = agreement.generateSecret();
            extracted = hmac(ByteBuffer.allocate(Long.BYTES + FIXED_SALT.length)
                    .putLong(salt).put(FIXED_SALT).array(), secret);

            String names = "a=" + SERVER_NAME + ";b=" + username;
            String connection = names + ";protocol=" + protocol;
            byte[] serverToClient = expand(extracted, "a_to_b;" + connection, STREAM_KEY_BYTES);
            byte[] clientToServer = expand(extracted, "b_to_a;" + connection, STREAM_KEY_BYTES);
            byte[] authenticate = expand(extracted, "authenticate;" + names, SIGNATURE_BYTES);
            byte[] verify = expand(extracted, "verify;" + names, SIGNATURE_BYTES);

            byte[] serverEncoded = serverKey.getEncoded();
            byte[] clientEncoded = clientKey.getEncoded();
            byte[] separator = {SEPARATOR};
            String digest = base32Hex(Arrays.copyOf(
                    hmac(authenticate, serverEncoded, separator, clientEncoded), DIGEST_BYTES));
            byte[] signature = hmac(verify,
                    ByteBuffer.allocate(Integer.BYTES).putInt(protocol).array(), separator,
                    ByteBuffer.allocate(Long.BYTES).putLong(salt).array(), separator,
                    new byte[] {AUTHENTICATED}, separator,
                    SERVER_NAME.getBytes(StandardCharsets.UTF_8), separator, serverEncoded, separator,
                    username.getBytes(StandardCharsets.UTF_8), separator, clientEncoded);
            return new SessionKeys(serverToClient, clientToServer, digest, signature);
        } catch (GeneralSecurityException exception) {
            throw failure(exception);
        } finally {
            if (secret != null) {
                Arrays.fill(secret, (byte) 0);
            }
            if (extracted != null) {
                Arrays.fill(extracted, (byte) 0);
            }
        }
    }

    static byte[] expand(byte[] key, String info, int length) throws GeneralSecurityException {
        return Arrays.copyOf(hmac(key, info.getBytes(StandardCharsets.UTF_8), new byte[] {1}), length);
    }

    static byte[] hmac(byte[] key, byte[]... parts) throws GeneralSecurityException {
        Mac mac = Mac.getInstance(HMAC);
        mac.init(new SecretKeySpec(key, HMAC));
        for (byte[] part : parts) {
            mac.update(part);
        }
        return mac.doFinal();
    }

    static String base32Hex(byte[] bytes) {
        StringBuilder text = new StringBuilder((bytes.length * 8 + 4) / 5);
        int buffer = 0;
        int bits = 0;
        for (byte value : bytes) {
            buffer = buffer << 8 | value & 0xff;
            bits += 8;
            while (bits >= 5) {
                bits -= 5;
                text.append(BASE_32_HEX.charAt(buffer >> bits & 0x1f));
            }
            buffer &= (1 << bits) - 1;
        }
        if (bits > 0) {
            text.append(BASE_32_HEX.charAt(buffer << 5 - bits & 0x1f));
        }
        return text.toString();
    }

    private static AuthenticationException failure(GeneralSecurityException cause) {
        return new AuthenticationException(
                AuthenticationException.Reason.CRYPTOGRAPHIC_FAILURE,
                "required Java key exchange was unavailable or rejected input",
                cause);
    }

    public static final class SessionKeys {
        private final byte[] serverToClient;
        private final byte[] clientToServer;
        private final String serverDigest;
        private final byte[] signature;
        private final byte[] serverToClientIv = new byte[IV_BYTES];
        private final byte[] clientToServerIv = new byte[IV_BYTES];

        private SessionKeys(byte[] serverToClient, byte[] clientToServer, String serverDigest, byte[] signature) {
            this.serverToClient = serverToClient;
            this.clientToServer = clientToServer;
            this.serverDigest = serverDigest;
            this.signature = signature;
            Random vectors = new Random(Arrays.hashCode(signature));
            vectors.nextBytes(serverToClientIv);
            vectors.nextBytes(clientToServerIv);
        }

        public String serverDigest() {
            return serverDigest;
        }

        byte[] signature() {
            return signature.clone();
        }

        public Cipher newEncryptCipher() throws AuthenticationException {
            return cipher(Cipher.ENCRYPT_MODE, serverToClient, serverToClientIv);
        }

        public Cipher newDecryptCipher() throws AuthenticationException {
            return cipher(Cipher.DECRYPT_MODE, clientToServer, clientToServerIv);
        }

        Cipher newClientEncryptCipher() throws AuthenticationException {
            return cipher(Cipher.ENCRYPT_MODE, clientToServer, clientToServerIv);
        }

        Cipher newClientDecryptCipher() throws AuthenticationException {
            return cipher(Cipher.DECRYPT_MODE, serverToClient, serverToClientIv);
        }

        private static Cipher cipher(int mode, byte[] key, byte[] vector) throws AuthenticationException {
            try {
                Cipher cipher = Cipher.getInstance(AES_TRANSFORMATION);
                cipher.init(mode, new SecretKeySpec(key, "AES"), new IvParameterSpec(vector));
                return cipher;
            } catch (GeneralSecurityException exception) {
                throw failure(exception);
            }
        }
    }
}
