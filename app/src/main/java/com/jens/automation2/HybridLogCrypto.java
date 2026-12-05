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

import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.security.keystore.StrongBoxUnavailableException;
import android.security.keystore.UserNotAuthenticatedException;
import android.util.Base64;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;

/**
 * Paranoid-mode hybrid log encryption (`HYB1:`):
 * - Seals (encrypts) sensitive call-screening log fields using the Android Keystore RSA-2048
 *   public key wrapped around a fresh ephemeral 256-bit AES-GCM key. Public-key sealing works
 *   even while the device is locked (background incoming call screening).
 * - Unseals (decrypts) using the Keystore RSA private key marked with
 *   {@code setUnlockedDeviceRequired(true)} (API 28+), so reading Paranoid logs fails closed
 *   while the device is locked.
 */
public final class HybridLogCrypto
{
	public static final String PREFIX_HYB1 = "HYB1:";
	public static final String LOCKED_PLACEHOLDER = "[Locked — unlock device to view]";
	private static final String KEYSTORE_PROVIDER = "AndroidKeyStore";
	private static final String KEY_ALIAS = "automation_log_hybrid_rsa_v1";
	private static final String RSA_OAEP_TRANSFORM = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding";
	private static final String AES_GCM_TRANSFORM = "AES/GCM/NoPadding";
	private static final int GCM_IV_LEN = 12;
	private static final int GCM_TAG_BITS = 128;

	private HybridLogCrypto() {}

	public static boolean isHybridEncrypted(@Nullable String value)
	{
		return value != null && value.startsWith(PREFIX_HYB1);
	}

	@Nullable
	public static String encryptField(@Nullable String plaintext)
	{
		if (plaintext == null)
			return null;
		try
		{
			PublicKey pub = getOrCreatePublicKey();
			return sealWithPublicKey(pub, plaintext);
		}
		catch (Exception e)
		{
			return LogCryptoHelper.encryptField(plaintext);
		}
	}

	@Nullable
	public static String decryptField(@Nullable String stored)
	{
		if (stored == null)
			return null;
		if (!isHybridEncrypted(stored))
			return LogCryptoHelper.decryptField(stored);
		try
		{
			PrivateKey priv = getPrivateKey();
			if (priv == null)
				return LOCKED_PLACEHOLDER;
			return unsealWithPrivateKey(priv, stored);
		}
		catch (UserNotAuthenticatedException e)
		{
			return LOCKED_PLACEHOLDER;
		}
		catch (Exception e)
		{
			if (e.getCause() instanceof UserNotAuthenticatedException
					|| String.valueOf(e.getMessage()).toLowerCase(java.util.Locale.US).contains("locked")
					|| String.valueOf(e.getMessage()).toLowerCase(java.util.Locale.US).contains("not authenticated"))
			{
				return LOCKED_PLACEHOLDER;
			}
			return "";
		}
	}

	@NonNull
	public static String sealWithPublicKey(@NonNull PublicKey publicKey, @NonNull String plaintext)
			throws GeneralSecurityException
	{
		byte[] ephKeyBytes = new byte[32];
		new SecureRandom().nextBytes(ephKeyBytes);
		try
		{
			SecretKeySpec aesKey = new SecretKeySpec(ephKeyBytes, "AES");
			byte[] iv = new byte[GCM_IV_LEN];
			new SecureRandom().nextBytes(iv);

			Cipher aes = Cipher.getInstance(AES_GCM_TRANSFORM);
			aes.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
			byte[] ct = aes.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

			Cipher rsa = Cipher.getInstance(RSA_OAEP_TRANSFORM);
			rsa.init(Cipher.ENCRYPT_MODE, publicKey, oaepSpec());
			byte[] wrappedKey = rsa.doFinal(ephKeyBytes);

			ByteBuffer buf = ByteBuffer.allocate(2 + wrappedKey.length + GCM_IV_LEN + ct.length);
			buf.putShort((short) wrappedKey.length);
			buf.put(wrappedKey);
			buf.put(iv);
			buf.put(ct);
			return PREFIX_HYB1 + encodeBase64(buf.array());
		}
		finally
		{
			Arrays.fill(ephKeyBytes, (byte) 0);
		}
	}

	@NonNull
	public static String unsealWithPrivateKey(@NonNull PrivateKey privateKey, @NonNull String envelope)
			throws GeneralSecurityException
	{
		if (!isHybridEncrypted(envelope))
			throw new GeneralSecurityException("Missing HYB1 prefix");
		byte[] payload = decodeBase64(envelope.substring(PREFIX_HYB1.length()).trim());
		if (payload.length < 4 + GCM_IV_LEN + 16)
			throw new GeneralSecurityException("Truncated HYB1 payload");

		ByteBuffer buf = ByteBuffer.wrap(payload);
		int wrappedLen = buf.getShort() & 0xFFFF;
		if (wrappedLen <= 0 || wrappedLen > payload.length - 2 - GCM_IV_LEN - 16)
			throw new GeneralSecurityException("Invalid wrapped key length");

		byte[] wrappedKey = new byte[wrappedLen];
		buf.get(wrappedKey);
		byte[] iv = new byte[GCM_IV_LEN];
		buf.get(iv);
		byte[] ct = new byte[buf.remaining()];
		buf.get(ct);

		Cipher rsa = Cipher.getInstance(RSA_OAEP_TRANSFORM);
		rsa.init(Cipher.DECRYPT_MODE, privateKey, oaepSpec());
		byte[] ephKeyBytes = rsa.doFinal(wrappedKey);
		try
		{
			if (ephKeyBytes.length != 32)
				throw new GeneralSecurityException("Invalid unwrapped key length");
			SecretKeySpec aesKey = new SecretKeySpec(ephKeyBytes, "AES");
			Cipher aes = Cipher.getInstance(AES_GCM_TRANSFORM);
			aes.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
			byte[] pt = aes.doFinal(ct);
			return new String(pt, StandardCharsets.UTF_8);
		}
		finally
		{
			Arrays.fill(ephKeyBytes, (byte) 0);
		}
	}

	private static OAEPParameterSpec oaepSpec()
	{
		return new OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT);
	}

	private static String encodeBase64(byte[] bytes)
	{
		try
		{
			return Base64.encodeToString(bytes, Base64.NO_WRAP);
		}
		catch (Throwable t)
		{
			return java.util.Base64.getEncoder().encodeToString(bytes);
		}
	}

	private static byte[] decodeBase64(String b64)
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

	@NonNull
	private static synchronized PublicKey getOrCreatePublicKey() throws GeneralSecurityException
	{
		try
		{
			KeyStore ks = KeyStore.getInstance(KEYSTORE_PROVIDER);
			ks.load(null);
			if (ks.containsAlias(KEY_ALIAS))
			{
				PublicKey pub = ks.getCertificate(KEY_ALIAS).getPublicKey();
				if (pub != null)
					return pub;
			}
			KeyPairGenerator kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, KEYSTORE_PROVIDER);
			KeyGenParameterSpec.Builder builder = new KeyGenParameterSpec.Builder(
					KEY_ALIAS,
					KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
					.setKeySize(2048)
					.setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA1)
					.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP);
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
				builder.setUnlockedDeviceRequired(true);

			try
			{
				kpg.initialize(builder.build());
				KeyPair kp = kpg.generateKeyPair();
				return kp.getPublic();
			}
			catch (StrongBoxUnavailableException | IllegalStateException e)
			{
				KeyGenParameterSpec.Builder fallback = new KeyGenParameterSpec.Builder(
						KEY_ALIAS,
						KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
						.setKeySize(2048)
						.setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA1)
						.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP);
				kpg.initialize(fallback.build());
				KeyPair kp = kpg.generateKeyPair();
				return kp.getPublic();
			}
		}
		catch (GeneralSecurityException e)
		{
			throw e;
		}
		catch (Exception e)
		{
			throw new GeneralSecurityException("Failed to initialize HYB1 keypair", e);
		}
	}

	@Nullable
	private static PrivateKey getPrivateKey() throws GeneralSecurityException
	{
		try
		{
			KeyStore ks = KeyStore.getInstance(KEYSTORE_PROVIDER);
			ks.load(null);
			if (!ks.containsAlias(KEY_ALIAS))
				return null;
			return (PrivateKey) ks.getKey(KEY_ALIAS, null);
		}
		catch (GeneralSecurityException e)
		{
			throw e;
		}
		catch (Exception e)
		{
			throw new GeneralSecurityException("Failed to load HYB1 private key", e);
		}
	}
}
