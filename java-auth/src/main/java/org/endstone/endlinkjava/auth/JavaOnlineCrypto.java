/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.auth;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.interfaces.RSAKey;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** JCA-only primitives required by Java's encrypted online-mode login. */
public final class JavaOnlineCrypto {
    public static final int RSA_BITS = 1024;
    public static final int AES_SECRET_BYTES = 16;
    public static final int SHA1_BYTES = 20;

    private static final String RSA_TRANSFORMATION = "RSA/ECB/PKCS1Padding";
    private static final String AES_TRANSFORMATION = "AES/CFB8/NoPadding";

    private JavaOnlineCrypto() {
    }

    public static KeyPair generateRsaKeyPair() throws AuthenticationException {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(RSA_BITS, new SecureRandom());
            return generator.generateKeyPair();
        } catch (GeneralSecurityException exception) {
            throw cryptographicFailure(exception);
        }
    }

    /**
     * Decrypts both encrypted login fields and verifies the nonce before returning the AES key.
     */
    public static SecretKey decryptAndValidateResponse(
            PrivateKey privateKey,
            byte[] encryptedSecret,
            byte[] encryptedNonce,
            byte[] expectedNonce) throws AuthenticationException {
        if (privateKey == null || encryptedSecret == null || encryptedNonce == null || expectedNonce == null) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.INVALID_INPUT, "encryption response fields must be present");
        }
        if (expectedNonce.length == 0 || expectedNonce.length > 32) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.INVALID_INPUT, "verify nonce has an invalid length");
        }

        int ciphertextLength = rsaCiphertextLength(privateKey);
        if (encryptedSecret.length != ciphertextLength || encryptedNonce.length != ciphertextLength) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.CRYPTOGRAPHIC_FAILURE, "invalid encrypted login response");
        }

        byte[] secretBytes = null;
        byte[] nonceBytes = null;
        try {
            secretBytes = decryptPkcs1(privateKey, encryptedSecret);
            nonceBytes = decryptPkcs1(privateKey, encryptedNonce);
            if (secretBytes.length != AES_SECRET_BYTES) {
                throw new AuthenticationException(
                        AuthenticationException.Reason.CRYPTOGRAPHIC_FAILURE, "invalid encrypted login response");
            }
            if (!MessageDigest.isEqual(expectedNonce, nonceBytes)) {
                throw new AuthenticationException(
                        AuthenticationException.Reason.NONCE_MISMATCH, "encrypted login nonce did not match");
            }
            return new SecretKeySpec(secretBytes, "AES");
        } catch (GeneralSecurityException exception) {
            throw cryptographicFailure(exception);
        } finally {
            if (secretBytes != null) {
                Arrays.fill(secretBytes, (byte) 0);
            }
            if (nonceBytes != null) {
                Arrays.fill(nonceBytes, (byte) 0);
            }
        }
    }

    public static String serverDigest(String serverId, SecretKey sharedSecret, PublicKey publicKey)
            throws AuthenticationException {
        if (serverId == null || sharedSecret == null || publicKey == null) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.INVALID_INPUT, "server digest fields must be present");
        }
        if (serverId.chars().anyMatch(character -> character > 0xff)) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.INVALID_INPUT, "server id is not ISO-8859-1 text");
        }
        byte[] serverIdBytes = serverId.getBytes(StandardCharsets.ISO_8859_1);
        if (serverIdBytes.length > 20) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.INVALID_INPUT, "server id exceeds 20 ISO-8859-1 bytes");
        }
        byte[] secretBytes = sharedSecret.getEncoded();
        byte[] publicKeyBytes = publicKey.getEncoded();
        if (secretBytes == null || secretBytes.length != AES_SECRET_BYTES || publicKeyBytes == null) {
            if (secretBytes != null) {
                Arrays.fill(secretBytes, (byte) 0);
            }
            throw new AuthenticationException(
                    AuthenticationException.Reason.INVALID_INPUT, "digest key material is invalid");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            digest.update(serverIdBytes);
            digest.update(secretBytes);
            digest.update(publicKeyBytes);
            return formatSignedSha1(digest.digest());
        } catch (GeneralSecurityException exception) {
            throw cryptographicFailure(exception);
        } finally {
            Arrays.fill(secretBytes, (byte) 0);
        }
    }

    /** Formats a 20-byte SHA-1 value as Java's signed two's-complement hexadecimal integer. */
    public static String formatSignedSha1(byte[] digest) {
        if (digest == null || digest.length != SHA1_BYTES) {
            throw new IllegalArgumentException("digest must contain exactly 20 bytes");
        }
        return new BigInteger(digest).toString(16);
    }

    /** Returns a fresh, stateful encrypting stream cipher. Do not reuse it for another connection. */
    public static Cipher newEncryptCipher(SecretKey sharedSecret) throws AuthenticationException {
        return newStreamCipher(Cipher.ENCRYPT_MODE, sharedSecret);
    }

    /** Returns a fresh, stateful decrypting stream cipher. Do not reuse it for another connection. */
    public static Cipher newDecryptCipher(SecretKey sharedSecret) throws AuthenticationException {
        return newStreamCipher(Cipher.DECRYPT_MODE, sharedSecret);
    }

    private static Cipher newStreamCipher(int mode, SecretKey sharedSecret) throws AuthenticationException {
        if (sharedSecret == null) {
            throw new AuthenticationException(AuthenticationException.Reason.INVALID_INPUT, "AES key is missing");
        }
        byte[] keyBytes = sharedSecret.getEncoded();
        if (keyBytes == null || keyBytes.length != AES_SECRET_BYTES) {
            if (keyBytes != null) {
                Arrays.fill(keyBytes, (byte) 0);
            }
            throw new AuthenticationException(
                    AuthenticationException.Reason.INVALID_INPUT, "AES key must contain exactly 16 bytes");
        }
        try {
            SecretKeySpec key = new SecretKeySpec(keyBytes, "AES");
            Cipher cipher = Cipher.getInstance(AES_TRANSFORMATION);
            cipher.init(mode, key, new IvParameterSpec(keyBytes));
            return cipher;
        } catch (GeneralSecurityException exception) {
            throw cryptographicFailure(exception);
        } finally {
            Arrays.fill(keyBytes, (byte) 0);
        }
    }

    private static byte[] decryptPkcs1(PrivateKey key, byte[] ciphertext) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(RSA_TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, key);
        return cipher.doFinal(ciphertext);
    }

    private static int rsaCiphertextLength(Key key) throws AuthenticationException {
        if (!(key instanceof RSAKey rsaKey) || rsaKey.getModulus().bitLength() != RSA_BITS) {
            throw new AuthenticationException(
                    AuthenticationException.Reason.INVALID_INPUT, "login key must be a 1024-bit RSA key");
        }
        return (rsaKey.getModulus().bitLength() + 7) / 8;
    }

    private static AuthenticationException cryptographicFailure(GeneralSecurityException cause) {
        return new AuthenticationException(
                AuthenticationException.Reason.CRYPTOGRAPHIC_FAILURE,
                "required Java login cryptography was unavailable or rejected input",
                cause);
    }
}
