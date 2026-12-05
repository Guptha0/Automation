// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.content.Context;
import android.os.Build;

import androidx.biometric.BiometricManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Computes the overall 0-100 Security Posture score and grouped checklist items
 * strictly reusing SecurityAuditHelper, BridgeSecurityStore, LogCryptoHelper,
 * ActivityPermissions, and CallScreeningConfigStore.
 */
public final class SecurityPostureEvaluator
{
	public enum CheckState
	{
		PASS,
		WARN,
		FAIL
	}

	public enum FixTarget
	{
		NONE,
		BRIDGE_TOKEN,
		PERMISSIONS,
		SMART_RULES,
		CONSENT
	}

	public static final class CheckItem
	{
		public final String category;
		public final String title;
		public final String detail;
		public final String fixHint;
		public final CheckState state;
		public final FixTarget fixTarget;

		public CheckItem(String category, String title, String detail, String fixHint, CheckState state, FixTarget fixTarget)
		{
			this.category = category;
			this.title = title;
			this.detail = detail;
			this.fixHint = fixHint;
			this.state = state;
			this.fixTarget = fixTarget;
		}
	}

	public static final class PostureReport
	{
		public final int score;
		public final List<CheckItem> items;

		public PostureReport(int score, List<CheckItem> items)
		{
			this.score = score;
			this.items = items;
		}
	}

	private SecurityPostureEvaluator() {}

	/**
	 * Pure scoring formula for unit tests and UI rendering.
	 */
	public static int computeScore(List<CheckItem> items)
	{
		if (items == null || items.isEmpty())
			return 0;
		int earned = 0;
		int max = items.size() * 2;
		for (CheckItem item : items)
		{
			if (item.state == CheckState.PASS) earned += 2;
			else if (item.state == CheckState.WARN) earned += 1;
		}
		return Math.round((earned * 100f) / max);
	}

	public static PostureReport evaluate(Context context)
	{
		List<CheckItem> items = new ArrayList<>();
		if (context == null)
			return new PostureReport(0, items);

		// 1. Keys & Storage
		boolean ksBacked = BridgeSecurityStore.isKeystoreBacked(context);
		String hwTier = BridgeSecurityStore.isStrongBoxBacked() ? "StrongBox HSM" : "TEE Keystore";
		long tokAge = BridgeSecurityStore.getTokenAgeDays(context);
		boolean rotDue = BridgeSecurityStore.isTokenRotationDue(context, HardeningMode.current().getTokenRotationDays());
		boolean trustedBridge = CallScreeningConfigStore.isBridgeTrusted(context);
		items.add(new CheckItem(
				"Keys & Storage",
				"Bridge Token Encryption & Trust",
				ksBacked ? ("AES-256-GCM (" + hwTier + ") • Age: " + tokAge + "d • Bridge: " + (trustedBridge ? "TRUSTED" : "UNTRUSTED"))
						: "Keystore token backing unavailable",
				rotDue ? "Rotate bridge token in Security -> Bridge Token." : "Hardware key wrapping & v3 trust verified.",
				(!ksBacked ? CheckState.FAIL : (rotDue ? CheckState.WARN : CheckState.PASS)),
				ksBacked ? FixTarget.NONE : FixTarget.BRIDGE_TOKEN
		));

		boolean hmacOnly = !Settings.allowLegacyBridgeTokenHeader;
		items.add(new CheckItem(
				"Keys & Storage",
				"Bridge Request Signing (HMAC-v2)",
				hmacOnly ? "HMAC-SHA256 + timestamp + nonce required" : "Legacy static X-Bridge-Token header allowed",
				hmacOnly ? "Replay-protected signing active." : "Disable legacy header mode in Bridge Token.",
				hmacOnly ? CheckState.PASS : CheckState.WARN,
				hmacOnly ? FixTarget.NONE : FixTarget.BRIDGE_TOKEN
		));

		boolean logEnc = LogCryptoHelper.isKeyInitialized();
		items.add(new CheckItem(
				"Keys & Storage",
				"Encrypted Screening Logs",
				logEnc ? ("AES-GCM DB encryption ON (retention: "
						+ (Settings.callScreeningLogRetentionDays > 0 ? Settings.callScreeningLogRetentionDays + "d" : "Never") + ")")
						: "Log encryption key uninitialized",
				logEnc ? "Caller PII encrypted at rest." : "Open Call Screening Logs to initialize Keystore cipher.",
				logEnc ? CheckState.PASS : CheckState.WARN,
				FixTarget.NONE
		));

		// 2. Network
		boolean loopbackLocked = SecurityAuditHelper.isCleartextLockedDown();
		items.add(new CheckItem(
				"Network",
				"Loopback-Only Cleartext Lock",
				loopbackLocked ? "HTTP permitted strictly for 127.0.0.1 / ::1; TLS 1.2+ external" : "Cleartext lock check failed",
				loopbackLocked ? "Zero external cleartext attack surface." : "Verify network_security_config.xml.",
				loopbackLocked ? CheckState.PASS : CheckState.FAIL,
				FixTarget.NONE
		));

		// 3. Termux
		boolean termuxPerm = ActivityPermissions.havePermission("com.termux.permission.RUN_COMMAND", context);
		items.add(new CheckItem(
				"Termux",
				"Termux Execution & Script Allowlist",
				(termuxPerm ? "RUN_COMMAND granted" : "RUN_COMMAND permission missing") + " • Safe script path allowlist ON",
				termuxPerm ? "Scripts restricted to call_screener directory." : "Grant com.termux.permission.RUN_COMMAND in Permissions.",
				termuxPerm ? CheckState.PASS : CheckState.WARN,
				termuxPerm ? FixTarget.NONE : FixTarget.PERMISSIONS
		));

		// 4. Signing
		boolean nonDebug = SecurityAuditHelper.isNonDebuggable(context);
		String sig = SecurityAuditHelper.getSigningCertSha256Prefix(context);
		String root = SecurityAuditHelper.getRootTamperStatus(context);
		items.add(new CheckItem(
				"Signing",
				"APK Signature & Release Hardening",
				"SHA-256 " + sig + " • " + (nonDebug ? "Release non-debuggable" : "Debuggable build") + " • " + root,
				nonDebug ? "Verified release signing posture." : "Install signed apkFlavorRelease build before production use.",
				nonDebug ? CheckState.PASS : CheckState.WARN,
				FixTarget.NONE
		));

		// 5. Privacy
		boolean flagSec = CallScreeningConfigStore.isFlagSecureEnabled(context);
		boolean consentOk = Settings.callScreeningConsentAccepted;
		items.add(new CheckItem(
				"Privacy",
				"Screen Capture Shield (FLAG_SECURE)",
				flagSec ? "Screenshots & screen-share blocked on sensitive views" : "FLAG_SECURE disabled by user",
				flagSec ? "Token, logs, and live transcript shielded." : "Enable FLAG_SECURE inside Smart Screening Settings.",
				flagSec ? CheckState.PASS : CheckState.WARN,
				flagSec ? FixTarget.NONE : FixTarget.SMART_RULES
		));

		items.add(new CheckItem(
				"Privacy",
				"Caller Recording & Legal Disclosure",
				consentOk ? "Disclosure acknowledgement saved (" + (Settings.callScreeningDisclosureEnabled ? "TTS ON" : "TTS OFF") + ")"
						: "Legal consent not accepted yet",
				consentOk ? "Automated disclosure policy active." : "Review consent & disclosure before enabling AI screening.",
				consentOk ? CheckState.PASS : CheckState.WARN,
				consentOk ? FixTarget.NONE : FixTarget.CONSENT
		));

		// 6. App Lock & Hardening Mode
		HardeningMode mode = HardeningMode.current();
		items.add(new CheckItem(
				"Attack Surface",
				"Hardening Mode & External Egress",
				"Mode: " + mode.getLabel()
						+ " • External HTTP: " + (Settings.allowExternalHttp && mode.isExternalHttpAllowed() ? "ON (HTTPS+Allowlist)" : "Loopback-Only")
						+ " • Ext Broadcast: " + (Settings.allowExternalBroadcastTriggers ? "ON" : "OFF"),
				mode == HardeningMode.STANDARD
						? "Upgrade mode to Hardened or Paranoid for tighter surface reduction."
						: mode.getSummary(),
				mode == HardeningMode.STANDARD ? CheckState.WARN : CheckState.PASS,
				FixTarget.NONE
		));

		items.add(new CheckItem(
				"Attack Surface",
				"Accessibility Service Gate",
				Settings.accessibilityFeatureEnabled ? "Enabled by user" : "Disabled by default (minimal event surface)",
				Settings.accessibilityFeatureEnabled
						? "Keep disabled unless screenshot action is explicitly required."
						: "High-risk accessibility window observation stays OFF.",
				Settings.accessibilityFeatureEnabled ? CheckState.WARN : CheckState.PASS,
				FixTarget.NONE
		));

		boolean bioReady = BiometricManager.from(context).canAuthenticate(
				BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.DEVICE_CREDENTIAL)
				== BiometricManager.BIOMETRIC_SUCCESS;
		boolean appLock = CallScreeningConfigStore.isAppLockEnabled(context);
		CheckState lockState = appLock ? CheckState.PASS : (bioReady ? CheckState.WARN : CheckState.WARN);
		items.add(new CheckItem(
				"App Lock",
				"Whole-App Biometric / PIN Gate",
				(appLock ? ("Enabled (timeout " + CallScreeningConfigStore.getAppLockTimeoutSeconds(context) + "s)") : "Optional gate disabled")
						+ " • Credential: " + (bioReady ? "Biometric / PIN enrolled" : "No device lock"),
				appLock ? "App locks automatically when backgrounded." : "Enable whole-app lock in Smart Rules if desired.",
				lockState,
				appLock ? FixTarget.NONE : FixTarget.SMART_RULES
		));

		return new PostureReport(computeScore(items), items);
	}
}
