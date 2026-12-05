// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.security.keystore.StrongBoxUnavailableException;
import android.util.Base64;
import android.util.Log;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.ProviderException;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Field-level AES-256-GCM encryption backed by Android Keystore (StrongBox when available,
 * fallback to TEE) for sensitive call-screening log fields (phone numbers, details, transcripts).
 */
public final class LogCryptoHelper
{
	public static final String ENC_PREFIX = "ENC1:";
	private static final String KEY_ALIAS = "automation_log_field_aes256";
	private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
	private static final String TRANSFORMATION = "AES/GCM/NoPadding";
	private static final int GCM_IV_LEN = 12;
	private static final int GCM_TAG_BITS = 128;

	private static volatile boolean initialized = false;
	private static volatile boolean strongBoxBacked = false;

	private LogCryptoHelper() {}

	private static synchronized SecretKey getOrCreateKey() throws Exception
	{
		KeyStore keyStore = KeyStore.getInstance(ANDROID_KEYSTORE);
		keyStore.load(null);

		if (keyStore.containsAlias(KEY_ALIAS))
		{
			KeyStore.Entry entry = keyStore.getEntry(KEY_ALIAS, null);
			if (entry instanceof KeyStore.SecretKeyEntry)
			{
				initialized = true;
				return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
			}
		}

		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
		{
			try
			{
				SecretKey sbKey = generateKey(true);
				strongBoxBacked = true;
				initialized = true;
				return sbKey;
			}
			catch (ProviderException ignored)
			{
				// Fallback gracefully to TEE below.
			}
		}

		SecretKey teeKey = generateKey(false);
		strongBoxBacked = false;
		initialized = true;
		return teeKey;
	}

	private static SecretKey generateKey(boolean tryStrongBox) throws Exception
	{
		KeyGenerator keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
		KeyGenParameterSpec.Builder builder = new KeyGenParameterSpec.Builder(
				KEY_ALIAS,
				KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
		)
				.setBlockModes(KeyProperties.BLOCK_MODE_GCM)
				.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
				.setKeySize(256)
				.setRandomizedEncryptionRequired(true);

		if (tryStrongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
			builder.setIsStrongBoxBacked(true);

		keyGenerator.init(builder.build());
		return keyGenerator.generateKey();
	}

	public static String encryptField(String plaintext)
	{
		if (plaintext == null || plaintext.isEmpty())
			return "";
		if (plaintext.startsWith(ENC_PREFIX))
			return plaintext;
		try
		{
			return encryptWithKey(getOrCreateKey(), plaintext);
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "LogCryptoHelper", "Field encryption failed: " + Log.getStackTraceString(e), 1);
			return plaintext;
		}
	}

	public static String decryptField(String stored)
	{
		if (stored == null || stored.isEmpty())
			return "";
		if (!stored.startsWith(ENC_PREFIX))
			return stored;
		try
		{
			return decryptWithKey(getOrCreateKey(), stored);
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "LogCryptoHelper", "Field decryption failed", 2);
			return "[Encrypted entry unavailable]";
		}
	}

	/**
	 * Pure-Java testable AES-GCM field encryption helper.
	 */
	public static String encryptWithKey(SecretKey key, String plaintext) throws Exception
	{
		if (plaintext == null || plaintext.isEmpty())
			return "";
		Cipher cipher = Cipher.getInstance(TRANSFORMATION);
		cipher.init(Cipher.ENCRYPT_MODE, key);
		byte[] iv = cipher.getIV();
		byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
		byte[] combined = new byte[iv.length + ciphertext.length];
		System.arraycopy(iv, 0, combined, 0, iv.length);
		System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
		return ENC_PREFIX + base64Encode(combined);
	}

	/**
	 * Pure-Java testable AES-GCM field decryption helper.
	 */
	public static String decryptWithKey(SecretKey key, String stored) throws Exception
	{
		if (stored == null || stored.isEmpty())
			return "";
		if (!stored.startsWith(ENC_PREFIX))
			return stored;

		byte[] combined = base64Decode(stored.substring(ENC_PREFIX.length()));
		if (combined.length <= GCM_IV_LEN)
			throw new IllegalArgumentException("Ciphertext too short");

		byte[] iv = new byte[GCM_IV_LEN];
		byte[] ciphertext = new byte[combined.length - GCM_IV_LEN];
		System.arraycopy(combined, 0, iv, 0, GCM_IV_LEN);
		System.arraycopy(combined, GCM_IV_LEN, ciphertext, 0, ciphertext.length);

		Cipher cipher = Cipher.getInstance(TRANSFORMATION);
		cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
		byte[] plain = cipher.doFinal(ciphertext);
		return new String(plain, StandardCharsets.UTF_8);
	}

	public static boolean isKeyInitialized()
	{
		if (!initialized)
		{
			try
			{
				getOrCreateKey();
			}
			catch (Exception ignored) {}
		}
		return initialized;
	}

	public static boolean isStrongBoxBacked()
	{
		return strongBoxBacked;
	}

	private static String base64Encode(byte[] data)
	{
		try
		{
			return Base64.encodeToString(data, Base64.NO_WRAP);
		}
		catch (Throwable t)
		{
			return java.util.Base64.getEncoder().encodeToString(data);
		}
	}

	private static byte[] base64Decode(String b64)
	{
		try
		{
			return Base64.decode(b64, Base64.NO_WRAP);
		}
		catch (Throwable t)
		{
			return java.util.Base64.getDecoder().decode(b64);
		}
	}
}
