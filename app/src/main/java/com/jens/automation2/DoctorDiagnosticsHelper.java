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

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.PowerManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.regex.Pattern;

/**
 * System Doctor & Privacy-Safe Redacted Diagnostic Report generator.
 * Guarantees zero bearer tokens, zero full phone numbers, and zero call transcripts leak
 * into exported/copied diagnostic bundles.
 */
public final class DoctorDiagnosticsHelper
{
	private static final Pattern PHONE_PATTERN = Pattern.compile("(\\+?\\d[\\d\\s\\-]{5,}\\d)");
	private static final Pattern HEX_SECRET_PATTERN = Pattern.compile("(?i)(token|secret|hmac|bearer|x-bridge-token)[=:\\s\"']+[^\\s\"',;]+");

	private DoctorDiagnosticsHelper() {}

	@NonNull
	public static String buildRedactedDiagnosticReport(@Nullable Context context)
	{
		if (context == null)
			return "Diagnostic report requires Context.";

		StringBuilder sb = new StringBuilder();
		sb.append("=== Automation Call Screener Diagnostic Report (REDACTED) ===\n");
		sb.append("Version: ").append(BuildConfig.VERSION_NAME)
				.append(" (").append(BuildConfig.VERSION_CODE).append(") | Flavor: ").append(BuildConfig.FLAVOR).append('\n');
		sb.append("Android SDK: ").append(Build.VERSION.SDK_INT).append(" (").append(Build.MODEL).append(")\n");
		sb.append("Hardening Mode: ").append(HardeningMode.current().getId())
				.append(" | Lockdown: ").append(LockdownManager.isLockdownActive(context))
				.append(" | Panic OFF: ").append(CallScreeningConfigStore.isPanicDisabled(context)).append('\n');
		sb.append("CallScreening Role Held: ").append(CallScreeningRoleHelper.isCallScreeningRoleHeld(context)).append('\n');
		sb.append("RuleStore Crypto: ").append(RuleStoreCrypto.getKeyBackingSummary(context))
				.append(" | Rules Total: ").append(Rule.getRuleCollection().size()).append('\n');

		sb.append("\n[Bridge & Token]\n");
		sb.append("Loopback URL: 127.0.0.1:").append(CallScreeningConfigStore.getConfiguredOrAllocatedBridgePort(context)).append('\n');
		sb.append("Bridge Keystore Backed: ").append(BridgeSecurityStore.isKeystoreBacked(context))
				.append(" | v3 Trusted: ").append(CallScreeningConfigStore.isBridgeTrusted(context))
				.append(" | Token Age: ").append(BridgeSecurityStore.getTokenAgeDays(context)).append("d\n");

		sb.append("\n[Permissions]\n");
		String[] perms = new String[]{
				Manifest.permission.READ_PHONE_STATE,
				Manifest.permission.ANSWER_PHONE_CALLS,
				Manifest.permission.READ_CONTACTS,
				Manifest.permission.SEND_SMS,
				Manifest.permission.POST_NOTIFICATIONS
		};
		for (String p : perms)
		{
			boolean declared = ActivityPermissions.isPermissionDeclaredInManifest(context, p);
			boolean granted = declared && ActivityPermissions.havePermission(p, context);
			sb.append("- ").append(p.replace("android.permission.", ""))
					.append(": declared=").append(declared).append(", granted=").append(granted).append('\n');
		}

		sb.append("\n[Termux & Power]\n");
		sb.append("Termux Installed: ").append(TermuxCommandAction.isTermuxInstalled(context))
				.append(" | RUN_COMMAND: ").append(TermuxCommandAction.hasRunCommandPermission(context)).append('\n');

		boolean ignoringDoze = false;
		try
		{
			PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
			if (pm != null)
				ignoringDoze = pm.isIgnoringBatteryOptimizations(context.getPackageName());
		}
		catch (Throwable ignored) {}
		sb.append("Ignoring Battery Optimization: ").append(ignoringDoze).append('\n');

		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
		{
			boolean autoRevokeWhitelisted = false;
			try { autoRevokeWhitelisted = context.getPackageManager().isAutoRevokeWhitelisted(); }
			catch (Throwable ignored) {}
			sb.append("Auto-Revoke Exempt: ").append(autoRevokeWhitelisted).append('\n');
		}

		sb.append("\n[Integrity]\n");
		sb.append(SecurityAuditHelper.getIntegrityReportSummary(context)).append('\n');
		sb.append("=== End Redacted Diagnostic Report ===\n");
		return redactSensitiveDiagnosticFields(sb.toString());
	}

	/**
	 * Pure helper mapping stored handshake metadata to coarse bridge status (online / untrusted / offline).
	 */
	@NonNull
	public static String describeBridgeState(boolean trusted, @Nullable String lastVersion, long lastHandshakeMs)
	{
		if (trusted && lastVersion != null && !lastVersion.trim().isEmpty())
			return "online";
		if (!trusted && lastHandshakeMs > 0L)
			return "untrusted";
		return "offline";
	}

	/**
	 * Minimal privacy-safe summary strictly for opt-in Contact Us diagnostics preview.
	 * Omits device model by default unless explicitly opted in, and never includes
	 * phone numbers, tokens, keys, call logs, transcripts, or device identifiers.
	 */
	@NonNull
	public static String buildMinimalContactDiagnosticSummary(@Nullable Context context, boolean includeDeviceModel)
	{
		if (context == null)
			return "Diagnostic summary requires Context.";

		StringBuilder sb = new StringBuilder();
		sb.append("App version: ").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE).append(")\n");
		sb.append("Flavor: ").append(BuildConfig.FLAVOR).append(" (").append(BuildConfig.BUILD_TYPE).append(")\n");
		sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
		if (includeDeviceModel)
		{
			sb.append("Device model: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
		}
		sb.append("Hardening mode: ").append(HardeningMode.current().getId())
				.append(" | Lockdown: ").append(LockdownManager.isLockdownActive(context)).append('\n');
		sb.append("Bridge state: ").append(describeBridgeState(
				CallScreeningConfigStore.isBridgeTrusted(context),
				CallScreeningConfigStore.getLastBridgeVersion(context),
				CallScreeningConfigStore.getLastHandshakeMs(context)
		)).append('\n');

		String[] corePerms = new String[]{
				Manifest.permission.READ_PHONE_STATE,
				Manifest.permission.ANSWER_PHONE_CALLS,
				Manifest.permission.READ_CONTACTS,
				Manifest.permission.POST_NOTIFICATIONS
		};
		int grantedCount = 0;
		for (String p : corePerms)
		{
			if (ActivityPermissions.isPermissionDeclaredInManifest(context, p)
					&& ActivityPermissions.havePermission(p, context))
			{
				grantedCount++;
			}
		}
		sb.append("Permissions ready: ").append(grantedCount).append('/').append(corePerms.length)
				.append(" | Role held: ").append(CallScreeningRoleHelper.isCallScreeningRoleHeld(context));
		return redactSensitiveDiagnosticFields(sb.toString());
	}

	/**
	 * Strips phone-number sequences and key/token material as a defense-in-depth safeguard.
	 */
	@NonNull
	public static String redactSensitiveDiagnosticFields(@Nullable String input)
	{
		if (input == null || input.isEmpty())
			return "";
		String out = HEX_SECRET_PATTERN.matcher(input).replaceAll("$1=<REDACTED>");
		out = PHONE_PATTERN.matcher(out).replaceAll("<REDACTED_NUMBER>");
		return out;
	}
}
