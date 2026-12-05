/*
 * Modifications Copyright (C) 2026 C V PRAJWAL GUPTHA
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 */
package com.jens.automation2;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyInfo;
import android.security.keystore.KeyProperties;
import android.security.keystore.StrongBoxUnavailableException;
import android.util.Base64;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Encrypt-then-MAC protection for the persisted XML rule store (`RULEENC1:` envelope).
 * Uses a hardware-backed Android Keystore AES-256-GCM key paired with a separate
 * Keystore HMAC-SHA256 key so any unauthorized modification or truncation of the
 * serialized rule store is deterministically detected on read.
 */
public final class RuleStoreCrypto
{
	public static final String PREFIX_V1 = "RULEENC1:";
	private static final String KEYSTORE_PROVIDER = "AndroidKeyStore";
	private static final String AES_KEY_ALIAS = "automation_rule_store_aes_v1";
	private static final String HMAC_KEY_ALIAS = "automation_rule_store_hmac_v1";
	private static final String AES_TRANSFORM = "AES/GCM/NoPadding";
	private static final String HMAC_ALG = "HmacSHA256";
	private static final int GCM_IV_LEN = 12;
	private static final int GCM_TAG_BITS = 128;
	private static final int HMAC_LEN = 32;

	private RuleStoreCrypto() {}

	public static boolean isEncryptedEnvelope(@Nullable String content)
	{
		return content != null && content.startsWith(PREFIX_V1);
	}

	@NonNull
	public static String encryptAndMac(@NonNull Context context, @NonNull String plaintextXml) throws GeneralSecurityException
	{
		SecretKey aesKey = getOrCreateAesKey(context);
		SecretKey hmacKey = getOrCreateHmacKey(context);

		Cipher cipher = Cipher.getInstance(AES_TRANSFORM);
		cipher.init(Cipher.ENCRYPT_MODE, aesKey);
		byte[] iv = cipher.getIV();
		if (iv == null || iv.length != GCM_IV_LEN)
			throw new GeneralSecurityException("Unexpected GCM IV length");

		byte[] ciphertext = cipher.doFinal(plaintextXml.getBytes(StandardCharsets.UTF_8));
		byte[] body = combineIvAndCiphertext(iv, ciphertext);
		byte[] mac = computeHmac(hmacKey, body);
		return encodeEnvelope(body, mac);
	}

	@NonNull
	public static String verifyAndDecrypt(@NonNull Context context, @NonNull String envelope) throws GeneralSecurityException
	{
		if (!isEncryptedEnvelope(envelope))
			throw new GeneralSecurityException("Missing RULEENC1 prefix");

		SecretKey aesKey = getOrCreateAesKey(context);
		SecretKey hmacKey = getOrCreateHmacKey(context);

		byte[] payload = Base64.decode(envelope.substring(PREFIX_V1.length()).trim(), Base64.NO_WRAP);
		if (payload.length < GCM_IV_LEN + 16 + HMAC_LEN)
			throw new GeneralSecurityException("Truncated RULEENC1 payload");

		int bodyLen = payload.length - HMAC_LEN;
		byte[] body = Arrays.copyOfRange(payload, 0, bodyLen);
		byte[] actualMac = Arrays.copyOfRange(payload, bodyLen, payload.length);
		byte[] expectedMac = computeHmac(hmacKey, body);
		if (!MessageDigest.isEqual(expectedMac, actualMac))
			throw new GeneralSecurityException("RULEENC1 HMAC verification failed");

		byte[] iv = Arrays.copyOfRange(body, 0, GCM_IV_LEN);
		byte[] ciphertext = Arrays.copyOfRange(body, GCM_IV_LEN, body.length);

		Cipher cipher = Cipher.getInstance(AES_TRANSFORM);
		cipher.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
		byte[] plaintext = cipher.doFinal(ciphertext);
		return new String(plaintext, StandardCharsets.UTF_8);
	}

	/**
	 * Pure-Java Encrypt-then-MAC helper for JVM unit tests (without Android Keystore).
	 */
	@NonNull
	public static String encryptAndMacWithRawKeys(
			@NonNull byte[] aesKeyBytes,
			@NonNull byte[] hmacKeyBytes,
			@NonNull byte[] iv12,
			@NonNull String plaintextXml) throws GeneralSecurityException
	{
		if (aesKeyBytes.length != 32 || iv12.length != GCM_IV_LEN || hmacKeyBytes.length < 16)
			throw new GeneralSecurityException("Invalid raw key/IV length");

		SecretKeySpec aesKey = new SecretKeySpec(aesKeyBytes, "AES");
		SecretKeySpec hmacKey = new SecretKeySpec(hmacKeyBytes, HMAC_ALG);

		Cipher cipher = Cipher.getInstance(AES_TRANSFORM);
		cipher.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_BITS, iv12));
		byte[] ciphertext = cipher.doFinal(plaintextXml.getBytes(StandardCharsets.UTF_8));
		byte[] body = combineIvAndCiphertext(iv12, ciphertext);
		byte[] mac = computeHmac(hmacKey, body);
		return encodeEnvelope(body, mac);
	}

	/**
	 * Pure-Java verification & decryption helper for JVM unit tests.
	 */
	@NonNull
	public static String verifyAndDecryptWithRawKeys(
			@NonNull byte[] aesKeyBytes,
			@NonNull byte[] hmacKeyBytes,
			@NonNull String envelope) throws GeneralSecurityException
	{
		if (!isEncryptedEnvelope(envelope))
			throw new GeneralSecurityException("Missing RULEENC1 prefix");

		byte[] payload = java.util.Base64.getDecoder().decode(envelope.substring(PREFIX_V1.length()).trim());
		if (payload.length < GCM_IV_LEN + 16 + HMAC_LEN)
			throw new GeneralSecurityException("Truncated RULEENC1 payload");

		int bodyLen = payload.length - HMAC_LEN;
		byte[] body = Arrays.copyOfRange(payload, 0, bodyLen);
		byte[] actualMac = Arrays.copyOfRange(payload, bodyLen, payload.length);
		SecretKeySpec hmacKey = new SecretKeySpec(hmacKeyBytes, HMAC_ALG);
		byte[] expectedMac = computeHmac(hmacKey, body);
		if (!MessageDigest.isEqual(expectedMac, actualMac))
			throw new GeneralSecurityException("RULEENC1 HMAC verification failed");

		byte[] iv = Arrays.copyOfRange(body, 0, GCM_IV_LEN);
		byte[] ciphertext = Arrays.copyOfRange(body, GCM_IV_LEN, body.length);
		SecretKeySpec aesKey = new SecretKeySpec(aesKeyBytes, "AES");
		Cipher cipher = Cipher.getInstance(AES_TRANSFORM);
		cipher.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
		byte[] plaintext = cipher.doFinal(ciphertext);
		return new String(plaintext, StandardCharsets.UTF_8);
	}

	@NonNull
	public static String getKeyBackingSummary(@NonNull Context context)
	{
		try
		{
			SecretKey aesKey = getOrCreateAesKey(context);
			SecretKeyFactory factory = SecretKeyFactory.getInstance(aesKey.getAlgorithm(), KEYSTORE_PROVIDER);
			KeyInfo info = (KeyInfo) factory.getKeySpec(aesKey, KeyInfo.class);
			if (Build.VERSION.SDK_INT >= 31)
			{
				int level = info.getSecurityLevel();
				if (level == KeyProperties.SECURITY_LEVEL_STRONGBOX)
					return "StrongBox";
				if (level == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT)
					return "TEE";
				return "Software";
			}
			return info.isInsideSecureHardware() ? "TEE/Hardware" : "Software";
		}
		catch (Exception e)
		{
			return "Unavailable";
		}
	}

	private static byte[] combineIvAndCiphertext(byte[] iv, byte[] ciphertext)
	{
		byte[] out = new byte[iv.length + ciphertext.length];
		System.arraycopy(iv, 0, out, 0, iv.length);
		System.arraycopy(ciphertext, 0, out, iv.length, ciphertext.length);
		return out;
	}

	private static byte[] computeHmac(SecretKey key, byte[] body) throws GeneralSecurityException
	{
		Mac mac = Mac.getInstance(HMAC_ALG);
		mac.init(key);
		mac.update(PREFIX_V1.getBytes(StandardCharsets.US_ASCII));
		return mac.doFinal(body);
	}

	private static String encodeEnvelope(byte[] body, byte[] mac)
	{
		ByteBuffer buf = ByteBuffer.allocate(body.length + mac.length);
		buf.put(body);
		buf.put(mac);
		String b64;
		try
		{
			b64 = Base64.encodeToString(buf.array(), Base64.NO_WRAP);
		}
		catch (Throwable t)
		{
			b64 = java.util.Base64.getEncoder().encodeToString(buf.array());
		}
		return PREFIX_V1 + b64;
	}

	@NonNull
	private static synchronized SecretKey getOrCreateAesKey(@NonNull Context context) throws GeneralSecurityException
	{
		try
		{
			KeyStore ks = KeyStore.getInstance(KEYSTORE_PROVIDER);
			ks.load(null);
			if (ks.containsAlias(AES_KEY_ALIAS))
			{
				SecretKey existing = (SecretKey) ks.getKey(AES_KEY_ALIAS, null);
				if (existing != null)
					return existing;
			}
			KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER);
			boolean tryStrongBox = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
					&& context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE);
			KeyGenParameterSpec.Builder builder = new KeyGenParameterSpec.Builder(
					AES_KEY_ALIAS,
					KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
					.setBlockModes(KeyProperties.BLOCK_MODE_GCM)
					.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
					.setKeySize(256)
					.setRandomizedEncryptionRequired(true);
			if (tryStrongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
			{
				try
				{
					builder.setIsStrongBoxBacked(true);
					kg.init(builder.build());
					return kg.generateKey();
				}
				catch (StrongBoxUnavailableException ignored)
				{
					builder = new KeyGenParameterSpec.Builder(
							AES_KEY_ALIAS,
							KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
							.setBlockModes(KeyProperties.BLOCK_MODE_GCM)
							.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
							.setKeySize(256)
							.setRandomizedEncryptionRequired(true);
				}
			}
			kg.init(builder.build());
			return kg.generateKey();
		}
		catch (GeneralSecurityException e)
		{
			throw e;
		}
		catch (Exception e)
		{
			throw new GeneralSecurityException("Failed to initialize RULEENC1 AES key", e);
		}
	}

	@NonNull
	private static synchronized SecretKey getOrCreateHmacKey(@NonNull Context context) throws GeneralSecurityException
	{
		try
		{
			KeyStore ks = KeyStore.getInstance(KEYSTORE_PROVIDER);
			ks.load(null);
			if (ks.containsAlias(HMAC_KEY_ALIAS))
			{
				SecretKey existing = (SecretKey) ks.getKey(HMAC_KEY_ALIAS, null);
				if (existing != null)
					return existing;
			}
			KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, KEYSTORE_PROVIDER);
			boolean tryStrongBox = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
					&& context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE);
			KeyGenParameterSpec.Builder builder = new KeyGenParameterSpec.Builder(
					HMAC_KEY_ALIAS,
					KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
					.setKeySize(256);
			if (tryStrongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
			{
				try
				{
					builder.setIsStrongBoxBacked(true);
					kg.init(builder.build());
					return kg.generateKey();
				}
				catch (StrongBoxUnavailableException ignored)
				{
					builder = new KeyGenParameterSpec.Builder(
							HMAC_KEY_ALIAS,
							KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
							.setKeySize(256);
				}
			}
			kg.init(builder.build());
			return kg.generateKey();
		}
		catch (GeneralSecurityException e)
		{
			throw e;
		}
		catch (Exception e)
		{
			throw new GeneralSecurityException("Failed to initialize RULEENC1 HMAC key", e);
		}
	}
}
