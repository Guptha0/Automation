// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyInfo;
import android.security.keystore.KeyProperties;
import android.security.keystore.StrongBoxUnavailableException;
import android.util.Base64;
import android.util.Log;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.ProviderException;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Direct Android Keystore AES-256-GCM token store (StrongBox when available, fallback to TEE).
 * Automatically migrates once from legacy androidx.security.crypto EncryptedSharedPreferences
 * and wipes the deprecated store. Never logs tokens.
 */
public class BridgeSecurityStore
{
	private static final String LEGACY_PREFS_FILE = "bridge_security_encrypted_prefs";
	private static final String LEGACY_KEY_BRIDGE_TOKEN = "x_bridge_token";

	private static final String V2_PREFS_FILE = "bridge_security_keystore_v2";
	private static final String KEY_ENC_TOKEN = "enc_bridge_token";
	private static final String KEY_ENC_PREV_TOKEN = "enc_bridge_token_prev";
	private static final String KEY_TOKEN_CREATED_MS = "token_created_at_ms";
	private static final String KEY_GRACE_UNTIL_MS = "token_grace_until_ms";
	private static final String KEY_ENC_EXT_TRIGGER_SECRET = "enc_ext_trigger_secret";
	public static final long GRACE_WINDOW_MS = 5L * 60L * 1000L;
	private static final String KEY_ALIAS = "automation_bridge_token_aes256";
	private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
	private static final String TRANSFORMATION = "AES/GCM/NoPadding";
	private static final int GCM_IV_LEN = 12;
	private static final int GCM_TAG_BITS = 128;

	private static volatile boolean keystoreBacked = false;
	private static volatile boolean strongBoxBacked = false;

	private static synchronized SecretKey getOrCreateKey() throws Exception
	{
		KeyStore keyStore = KeyStore.getInstance(ANDROID_KEYSTORE);
		keyStore.load(null);

		if (keyStore.containsAlias(KEY_ALIAS))
		{
			KeyStore.Entry entry = keyStore.getEntry(KEY_ALIAS, null);
			if (entry instanceof KeyStore.SecretKeyEntry)
			{
				SecretKey existingKey = ((KeyStore.SecretKeyEntry) entry).getSecretKey();
				inspectKeySecurityLevel(existingKey);
				keystoreBacked = true;
				return existingKey;
			}
		}

		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
		{
			try
			{
				SecretKey sbKey = generateAesKey(true);
				strongBoxBacked = true;
				keystoreBacked = true;
				return sbKey;
			}
			catch (ProviderException ignored)
			{
				// Device lacks StrongBox; fall back to TEE cleanly.
			}
		}

		SecretKey teeKey = generateAesKey(false);
		strongBoxBacked = false;
		keystoreBacked = true;
		return teeKey;
	}

	private static SecretKey generateAesKey(boolean tryStrongBox) throws Exception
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

	private static void inspectKeySecurityLevel(SecretKey key)
	{
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
		{
			try
			{
				SecretKeyFactory factory = SecretKeyFactory.getInstance(key.getAlgorithm(), ANDROID_KEYSTORE);
				KeyInfo keyInfo = (KeyInfo) factory.getKeySpec(key, KeyInfo.class);
				strongBoxBacked = keyInfo.getSecurityLevel() == KeyProperties.SECURITY_LEVEL_STRONGBOX;
				return;
			}
			catch (Exception ignored) {}
		}
		else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
		{
			try
			{
				SecretKeyFactory factory = SecretKeyFactory.getInstance(key.getAlgorithm(), ANDROID_KEYSTORE);
				KeyInfo keyInfo = (KeyInfo) factory.getKeySpec(key, KeyInfo.class);
				//noinspection deprecation
				strongBoxBacked = (keyInfo.isInsideSecureHardware() && strongBoxBacked);
			}
			catch (Exception ignored) {}
		}
	}

	private static String encryptWithKeystore(String plaintext) throws Exception
	{
		Cipher cipher = Cipher.getInstance(TRANSFORMATION);
		cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
		byte[] iv = cipher.getIV();
		byte[] ct = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
		byte[] combined = new byte[iv.length + ct.length];
		System.arraycopy(iv, 0, combined, 0, iv.length);
		System.arraycopy(ct, 0, combined, iv.length, ct.length);
		return Base64.encodeToString(combined, Base64.NO_WRAP);
	}

	private static String decryptWithKeystore(String encoded) throws Exception
	{
		byte[] combined = Base64.decode(encoded, Base64.NO_WRAP);
		if (combined.length <= GCM_IV_LEN)
			throw new IllegalArgumentException("Invalid encrypted token blob");

		byte[] iv = new byte[GCM_IV_LEN];
		byte[] ct = new byte[combined.length - GCM_IV_LEN];
		System.arraycopy(combined, 0, iv, 0, GCM_IV_LEN);
		System.arraycopy(combined, GCM_IV_LEN, ct, 0, ct.length);

		Cipher cipher = Cipher.getInstance(TRANSFORMATION);
		cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
		return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
	}

	@SuppressWarnings("deprecation")
	private static String migrateFromLegacyEncryptedPrefs(Context appCtx)
	{
		File sharedPrefsDir = new File(appCtx.getApplicationInfo().dataDir, "shared_prefs");
		File legacyFile = new File(sharedPrefsDir, LEGACY_PREFS_FILE + ".xml");
		if (!legacyFile.exists())
			return null;

		String recovered = null;
		try
		{
			MasterKey legacyMasterKey = new MasterKey.Builder(appCtx)
					.setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
					.build();
			SharedPreferences legacyPrefs = EncryptedSharedPreferences.create(
					appCtx,
					LEGACY_PREFS_FILE,
					legacyMasterKey,
					EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
					EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
			);
			recovered = legacyPrefs.getString(LEGACY_KEY_BRIDGE_TOKEN, null);
			legacyPrefs.edit().clear().commit();
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("w", "BridgeSecurityStore", "Legacy store migration skipped: " + e.getClass().getSimpleName(), 2);
		}
		finally
		{
			try
			{
				if (legacyFile.exists() && !legacyFile.delete())
					Miscellaneous.logEvent("w", "BridgeSecurityStore", "Could not delete legacy encrypted prefs file", 2);
			}
			catch (Exception ignored) {}
		}
		return (recovered != null && !recovered.trim().isEmpty()) ? recovered.trim() : null;
	}

	public static synchronized char[] getBridgeTokenChars(Context context)
	{
		if (context == null)
			return new char[0];

		Context appCtx = context.getApplicationContext();
		SharedPreferences prefs = appCtx.getSharedPreferences(V2_PREFS_FILE, Context.MODE_PRIVATE);

		try
		{
			String encBlob = prefs.getString(KEY_ENC_TOKEN, null);
			if (encBlob != null && !encBlob.isEmpty())
			{
				String token = decryptWithKeystore(encBlob);
				if (!token.trim().isEmpty())
					return token.toCharArray();
			}

			String migrated = migrateFromLegacyEncryptedPrefs(appCtx);
			String activeToken = (migrated != null) ? migrated : generateRandomToken();
			long now = System.currentTimeMillis();
			prefs.edit()
					.putString(KEY_ENC_TOKEN, encryptWithKeystore(activeToken))
					.putLong(KEY_TOKEN_CREATED_MS, now)
					.apply();
			return activeToken.toCharArray();
		}
		catch (Exception e)
		{
			keystoreBacked = false;
			Miscellaneous.logEvent("e", "BridgeSecurityStore", "Keystore init failed: " + Log.getStackTraceString(e), 1);
			return new char[0];
		}
	}

	/**
	 * Reads active master token strictly on-demand (UI biometric reveal/copy only).
	 * Prefer getBridgeTokenChars() for cryptographic signing so callers can zero the buffer.
	 */
	public static synchronized String ensureTokenExists(Context context)
	{
		char[] chars = getBridgeTokenChars(context);
		try
		{
			return chars.length > 0 ? new String(chars) : "";
		}
		finally
		{
			BridgeSigner.zeroChars(chars);
		}
	}

	public static synchronized String getBridgeToken(Context context)
	{
		return ensureTokenExists(context);
	}

	public static synchronized boolean setBridgeToken(Context context, String newToken)
	{
		if (context == null || newToken == null || newToken.trim().isEmpty())
			return false;

		String sanitized = newToken.trim().replaceAll("[\\r\\n]", "");
		try
		{
			Context appCtx = context.getApplicationContext();
			SharedPreferences prefs = appCtx.getSharedPreferences(V2_PREFS_FILE, Context.MODE_PRIVATE);
			prefs.edit()
					.putString(KEY_ENC_TOKEN, encryptWithKeystore(sanitized))
					.putLong(KEY_TOKEN_CREATED_MS, System.currentTimeMillis())
					.remove(KEY_ENC_PREV_TOKEN)
					.remove(KEY_GRACE_UNTIL_MS)
					.commit();
			return true;
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "BridgeSecurityStore", "Failed saving bridge token", 1);
			return false;
		}
	}

	public static synchronized String rotateBridgeToken(Context context)
	{
		String fresh = generateRandomToken();
		setBridgeToken(context, fresh);
		return fresh;
	}

	/**
	 * Rotates token while preserving the previous token encrypted for a 5-minute grace window
	 * so active screening sessions do not drop mid-flight during key rollover.
	 */
	public static synchronized char[] rotateBridgeTokenWithGrace(Context context)
	{
		if (context == null)
			return new char[0];
		char[] prevChars = getBridgeTokenChars(context);
		String fresh = generateRandomToken();
		try
		{
			Context appCtx = context.getApplicationContext();
			SharedPreferences prefs = appCtx.getSharedPreferences(V2_PREFS_FILE, Context.MODE_PRIVATE);
			SharedPreferences.Editor ed = prefs.edit()
					.putString(KEY_ENC_TOKEN, encryptWithKeystore(fresh))
					.putLong(KEY_TOKEN_CREATED_MS, System.currentTimeMillis());
			if (prevChars.length > 0)
			{
				ed.putString(KEY_ENC_PREV_TOKEN, encryptWithKeystore(new String(prevChars)));
				ed.putLong(KEY_GRACE_UNTIL_MS, System.currentTimeMillis() + GRACE_WINDOW_MS);
			}
			ed.commit();
			SecurityEventStore.log(appCtx, SecurityEventStore.Severity.INFO, "TOKEN_ROTATED", "Bridge master token rotated (5m grace window active).");
			return fresh.toCharArray();
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "BridgeSecurityStore", "Grace token rotation failed", 1);
			return new char[0];
		}
		finally
		{
			BridgeSigner.zeroChars(prevChars);
		}
	}

	public static synchronized char[] getPreviousTokenCharsIfInGrace(Context context)
	{
		if (context == null)
			return null;
		Context appCtx = context.getApplicationContext();
		SharedPreferences prefs = appCtx.getSharedPreferences(V2_PREFS_FILE, Context.MODE_PRIVATE);
		long until = prefs.getLong(KEY_GRACE_UNTIL_MS, 0L);
		if (until <= System.currentTimeMillis())
			return null;
		String encPrev = prefs.getString(KEY_ENC_PREV_TOKEN, null);
		if (encPrev == null || encPrev.isEmpty())
			return null;
		try
		{
			String dec = decryptWithKeystore(encPrev);
			return dec.isEmpty() ? null : dec.toCharArray();
		}
		catch (Exception e)
		{
			return null;
		}
	}

	public static long getTokenAgeDays(Context context)
	{
		if (context == null)
			return 0L;
		SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(V2_PREFS_FILE, Context.MODE_PRIVATE);
		long created = prefs.getLong(KEY_TOKEN_CREATED_MS, 0L);
		if (created <= 0L)
			return 0L;
		return Math.max(0L, (System.currentTimeMillis() - created) / (24L * 60L * 60L * 1000L));
	}

	public static boolean isTokenRotationDue(Context context, int maxAgeDays)
	{
		return getTokenAgeDays(context) >= Math.max(1, maxAgeDays);
	}

	public static boolean isKeystoreBacked(Context context)
	{
		if (!keystoreBacked && context != null)
			ensureTokenExists(context);
		return keystoreBacked;
	}

	public static boolean isStrongBoxBacked()
	{
		return strongBoxBacked;
	}

	private static String generateRandomToken()
	{
		byte[] bytes = new byte[24];
		new SecureRandom().nextBytes(bytes);
		return BridgeSigner.bytesToHex(bytes);
	}

	/**
	 * Per-install 256-bit secret gating optional external broadcast triggers.
	 * Stored encrypted in Keystore prefs; never logged.
	 */
	public static synchronized String getOrCreateExternalTriggerSecret(Context context)
	{
		if (context == null)
			return "";
		try
		{
			Context appCtx = context.getApplicationContext();
			SharedPreferences prefs = appCtx.getSharedPreferences(V2_PREFS_FILE, Context.MODE_PRIVATE);
			String enc = prefs.getString(KEY_ENC_EXT_TRIGGER_SECRET, null);
			if (enc != null && !enc.isEmpty())
			{
				String dec = decryptWithKeystore(enc);
				if (dec != null && !dec.isEmpty())
					return dec;
			}
			String fresh = generateRandomToken();
			prefs.edit().putString(KEY_ENC_EXT_TRIGGER_SECRET, encryptWithKeystore(fresh)).commit();
			return fresh;
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "BridgeSecurityStore", "Failed loading external trigger secret.", 1);
			return "";
		}
	}
}
