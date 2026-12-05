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
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/**
 * Policy & integrity engine for rules containing SENSITIVE actions
 * (Termux, SMS, LocalBridge, HTTP URL, Launch App, Send Broadcast, Executable, Open URL).
 */
public final class SensitiveActionGate
{
	private static final String PREFS_FILE = "rule_integrity_fingerprints_v1";
	private static final String KEYSTORE_PROVIDER = "AndroidKeyStore";
	private static final String FINGERPRINT_KEY_ALIAS = "automation_rule_fp_hmac_v1";

	private SensitiveActionGate() {}

	public static boolean containsSensitiveAction(@Nullable Rule rule)
	{
		if (rule == null || rule.getActionSet() == null)
			return false;
		for (Action a : rule.getActionSet())
		{
			if (a != null && a.getAction() != null && a.getAction().isSensitiveAction())
				return true;
		}
		return false;
	}

	@NonNull
	public static List<String> listSensitiveActionNames(@Nullable Rule rule)
	{
		List<String> out = new ArrayList<>();
		if (rule == null || rule.getActionSet() == null)
			return out;
		for (Action a : rule.getActionSet())
		{
			if (a != null && a.getAction() != null && a.getAction().isSensitiveAction())
				out.add(a.getAction().name());
		}
		return out;
	}

	@NonNull
	public static String buildCanonicalRuleRepresentation(@NonNull Rule rule)
	{
		StringBuilder sb = new StringBuilder();
		sb.append("name=").append(rule.getName() != null ? rule.getName() : "").append('\n');
		sb.append("active=").append(rule.isRuleActive()).append('\n');
		sb.append("toggle=").append(rule.isRuleToggle()).append('\n');
		if (rule.getTriggerSet() != null)
		{
			for (Trigger t : rule.getTriggerSet())
			{
				if (t == null) continue;
				sb.append("T|")
						.append(t.getTriggerType() != null ? t.getTriggerType().name() : "")
						.append('|').append(t.getTriggerParameter())
						.append('|').append(t.getTriggerParameter2() != null ? t.getTriggerParameter2() : "")
						.append('\n');
			}
		}
		if (rule.getActionSet() != null)
		{
			for (Action a : rule.getActionSet())
			{
				if (a == null) continue;
				sb.append("A|")
						.append(a.getAction() != null ? a.getAction().name() : "")
						.append('|').append(a.getParameter1())
						.append('|').append(a.getParameter2() != null ? a.getParameter2() : "")
						.append('|').append(a.getTimeoutMs())
						.append('|').append(a.getFailurePolicy().name())
						.append('|').append(a.isCleanupStep())
						.append('\n');
			}
		}
		return sb.toString();
	}

	/**
	 * Pure-Java HMAC-SHA256 fingerprint for JVM tests.
	 */
	@NonNull
	public static String computeRuleFingerprintWithKey(@NonNull Rule rule, @NonNull byte[] hmacKeyBytes) throws Exception
	{
		Mac mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(hmacKeyBytes, "HmacSHA256"));
		byte[] digest = mac.doFinal(buildCanonicalRuleRepresentation(rule).getBytes(StandardCharsets.UTF_8));
		return BridgeSigner.bytesToHex(digest);
	}

	public static synchronized void recordApprovedRuleFingerprint(@Nullable Context context, @Nullable Rule rule)
	{
		if (context == null || rule == null || !containsSensitiveAction(rule) || rule.getName() == null)
			return;
		try
		{
			String fp = computeWithKeystore(rule);
			SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
			prefs.edit().putString("fp_" + rule.getName(), fp).apply();
		}
		catch (Exception ignored) {}
	}

	public static synchronized boolean verifyRuleIntegrityForExecution(@Nullable Context context, @Nullable Rule rule)
	{
		if (context == null || rule == null || !containsSensitiveAction(rule) || rule.getName() == null)
			return true;
		try
		{
			SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
			String expected = prefs.getString("fp_" + rule.getName(), null);
			if (expected == null || expected.isEmpty())
			{
				// First-time baseline for rules present before Phase 8 upgrade
				recordApprovedRuleFingerprint(context, rule);
				return true;
			}
			String actual = computeWithKeystore(rule);
			boolean match = BridgeSigner.constantTimeEquals(expected, actual);
			if (!match)
			{
				SecurityEventStore.log(context, SecurityEventStore.Severity.HIGH,
						"SENSITIVE_RULE_INTEGRITY_FAILED",
						"Rule '" + rule.getName() + "' sensitive fingerprint mismatch; blocking execution.");
			}
			return match;
		}
		catch (Exception e)
		{
			return true;
		}
	}

	@NonNull
	private static String computeWithKeystore(@NonNull Rule rule) throws Exception
	{
		SecretKey key = getOrCreateFingerprintKey();
		Mac mac = Mac.getInstance("HmacSHA256");
		mac.init(key);
		byte[] digest = mac.doFinal(buildCanonicalRuleRepresentation(rule).getBytes(StandardCharsets.UTF_8));
		return BridgeSigner.bytesToHex(digest);
	}

	private static synchronized SecretKey getOrCreateFingerprintKey() throws Exception
	{
		KeyStore ks = KeyStore.getInstance(KEYSTORE_PROVIDER);
		ks.load(null);
		if (ks.containsAlias(FINGERPRINT_KEY_ALIAS))
		{
			SecretKey existing = (SecretKey) ks.getKey(FINGERPRINT_KEY_ALIAS, null);
			if (existing != null)
				return existing;
		}
		javax.crypto.KeyGenerator kg = javax.crypto.KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, KEYSTORE_PROVIDER);
		kg.init(new KeyGenParameterSpec.Builder(FINGERPRINT_KEY_ALIAS, KeyProperties.PURPOSE_SIGN).setKeySize(256).build());
		return kg.generateKey();
	}
}
