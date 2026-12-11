// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Authenticated AES-256-GCM encryption helper using per-message random salts (PBKDF2-HMAC-SHA256)
 * and random 96-bit GCM IVs (`GCM1:` envelope).
 */
public final class AESCrypt
{
    private static final String TAG = "AESCrypt";
    private static final String AES_MODE = "AES/GCM/NoPadding";
    private static final String KDF_ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final String PREFIX_GCM_V1 = "GCM1:";
    private static final int PBKDF2_ITERATIONS = 100_000;
    private static final int KEY_LENGTH_BITS = 256;
    private static final int SALT_LENGTH_BYTES = 16;
    private static final int GCM_IV_LENGTH_BYTES = 12;
    private static final int GCM_TAG_LENGTH_BITS = 128;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    public static boolean DEBUG_LOG_ENABLED = false;

    private AESCrypt() {}

    private static SecretKeySpec deriveKey(final String password, final byte[] salt) throws GeneralSecurityException
    {
        if (password == null || salt == null || salt.length != SALT_LENGTH_BYTES)
            throw new GeneralSecurityException("Invalid password or salt");

        SecretKeyFactory factory = SecretKeyFactory.getInstance(KDF_ALGORITHM);
        KeySpec spec = new PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS);
        SecretKey tmp = factory.generateSecret(spec);
        byte[] keyBytes = tmp.getEncoded();
        try
        {
            return new SecretKeySpec(keyBytes, "AES");
        }
        finally
        {
            Arrays.fill(keyBytes, (byte) 0);
        }
    }

    /**
     * Encrypt and authenticate a UTF-8 message using PBKDF2-derived AES-256-GCM.
     */
    public static String encrypt(final String password, final String message)
            throws GeneralSecurityException
    {
        if (message == null)
            throw new GeneralSecurityException("Null plaintext");

        byte[] salt = new byte[SALT_LENGTH_BYTES];
        byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
        SECURE_RANDOM.nextBytes(salt);
        SECURE_RANDOM.nextBytes(iv);

        final SecretKeySpec key = deriveKey(password, salt);
        byte[] cipherText = encrypt(key, iv, message.getBytes(StandardCharsets.UTF_8));

        byte[] envelope = new byte[SALT_LENGTH_BYTES + GCM_IV_LENGTH_BYTES + cipherText.length];
        System.arraycopy(salt, 0, envelope, 0, SALT_LENGTH_BYTES);
        System.arraycopy(iv, 0, envelope, SALT_LENGTH_BYTES, GCM_IV_LENGTH_BYTES);
        System.arraycopy(cipherText, 0, envelope, SALT_LENGTH_BYTES + GCM_IV_LENGTH_BYTES, cipherText.length);
        return PREFIX_GCM_V1 + Base64.getEncoder().encodeToString(envelope);
    }

    /**
     * Encrypt raw bytes using AES-256-GCM with an explicit random 12-byte IV.
     */
    public static byte[] encrypt(final SecretKeySpec key, final byte[] iv, final byte[] message)
            throws GeneralSecurityException
    {
        if (key == null || iv == null || iv.length != GCM_IV_LENGTH_BYTES || message == null || isAllZero(iv))
            throw new GeneralSecurityException("Invalid AES-GCM key, IV, or message");

        final Cipher cipher = Cipher.getInstance(AES_MODE);
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
        byte[] cipherText = cipher.doFinal(message);
        return cipherText;
    }

    /**
     * Verify authentication tag and decrypt a `GCM1:` AES-256-GCM envelope.
     */
    public static String decrypt(final String password, final String encodedEnvelope)
            throws GeneralSecurityException
    {
        if (encodedEnvelope == null || !encodedEnvelope.startsWith(PREFIX_GCM_V1))
            throw new GeneralSecurityException("Unsupported or legacy ciphertext format");

        byte[] envelope = Base64.getDecoder().decode(encodedEnvelope.substring(PREFIX_GCM_V1.length()));
        if (envelope.length <= SALT_LENGTH_BYTES + GCM_IV_LENGTH_BYTES + 16)
            throw new GeneralSecurityException("Truncated GCM1 ciphertext");

        byte[] salt = Arrays.copyOfRange(envelope, 0, SALT_LENGTH_BYTES);
        byte[] iv = Arrays.copyOfRange(envelope, SALT_LENGTH_BYTES, SALT_LENGTH_BYTES + GCM_IV_LENGTH_BYTES);
        byte[] cipherText = Arrays.copyOfRange(envelope, SALT_LENGTH_BYTES + GCM_IV_LENGTH_BYTES, envelope.length);

        final SecretKeySpec key = deriveKey(password, salt);
        byte[] decryptedBytes = decrypt(key, iv, cipherText);
        return new String(decryptedBytes, StandardCharsets.UTF_8);
    }

    /**
     * Decrypt and verify raw bytes using AES-256-GCM.
     */
    public static byte[] decrypt(final SecretKeySpec key, final byte[] iv, final byte[] decodedCipherText)
            throws GeneralSecurityException
    {
        if (key == null || iv == null || iv.length != GCM_IV_LENGTH_BYTES || decodedCipherText == null || isAllZero(iv))
            throw new GeneralSecurityException("Invalid AES-GCM decrypt parameters");

        final Cipher cipher = Cipher.getInstance(AES_MODE);
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
        byte[] decryptedBytes = cipher.doFinal(decodedCipherText);
        return decryptedBytes;
    }

    private static boolean isAllZero(byte[] bytes)
    {
        int acc = 0;
        for (byte b : bytes)
            acc |= (b & 0xFF);
        return acc == 0;
    }
}
