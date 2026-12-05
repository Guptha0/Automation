// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Classifies Android permissions into three operational tiers so AutomationService
 * stays reliably active whenever CORE permissions are held and never blocks on
 * rule-specific or restricted permissions.
 */
public final class PermissionTiers
{
	public enum Tier
	{
		CORE("Core Service"),
		RULE_SPECIFIC("Rule-Specific"),
		RESTRICTED_OPTIONAL("Restricted / Optional");

		private final String label;

		Tier(String label) { this.label = label; }
		public String getLabel() { return label; }
	}

	public interface PermissionChecker
	{
		boolean isGranted(String permission);
	}

	private static final Set<String> CORE_PERMS = new HashSet<>(Arrays.asList(
			Manifest.permission.FOREGROUND_SERVICE,
			Manifest.permission.FOREGROUND_SERVICE_SPECIAL_USE,
			Manifest.permission.POST_NOTIFICATIONS
	));

	private static final Set<String> RESTRICTED_OPTIONAL_PERMS = new HashSet<>(Arrays.asList(
			Manifest.permission.SYSTEM_ALERT_WINDOW,
			Manifest.permission.SEND_SMS,
			"android.permission.READ_SMS",
			"android.permission.RECEIVE_SMS",
			Manifest.permission.BIND_ACCESSIBILITY_SERVICE,
			Manifest.permission.BIND_DEVICE_ADMIN,
			Manifest.permission.WRITE_SECURE_SETTINGS,
			Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
	));

	private static final Set<String> SIDELOAD_RESTRICTED_SETTINGS_PERMS = new HashSet<>(Arrays.asList(
			Manifest.permission.SEND_SMS,
			"android.permission.READ_SMS",
			"android.permission.RECEIVE_SMS",
			Manifest.permission.BIND_ACCESSIBILITY_SERVICE,
			Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE
	));

	private PermissionTiers() {}

	public static Tier getTier(String permission)
	{
		if (permission == null)
			return Tier.RULE_SPECIFIC;
		if (CORE_PERMS.contains(permission))
			return Tier.CORE;
		if (RESTRICTED_OPTIONAL_PERMS.contains(permission))
			return Tier.RESTRICTED_OPTIONAL;
		return Tier.RULE_SPECIFIC;
	}

	public static List<String> getCorePermissions(int sdkInt)
	{
		List<String> list = new ArrayList<>();
		list.add(Manifest.permission.FOREGROUND_SERVICE);
		if (sdkInt >= 34)
			list.add(Manifest.permission.FOREGROUND_SERVICE_SPECIAL_USE);
		if (sdkInt >= 33)
			list.add(Manifest.permission.POST_NOTIFICATIONS);
		return Collections.unmodifiableList(list);
	}

	public static boolean areCorePermissionsGranted(int sdkInt, PermissionChecker checker)
	{
		if (checker == null)
			return false;
		for (String p : getCorePermissions(sdkInt))
		{
			if (!checker.isGranted(p))
				return false;
		}
		return true;
	}

	public static boolean areCorePermissionsGranted(Context context)
	{
		if (context == null)
			return false;
		return areCorePermissionsGranted(Build.VERSION.SDK_INT, permission -> {
			if (Manifest.permission.FOREGROUND_SERVICE.equals(permission)
					|| Manifest.permission.FOREGROUND_SERVICE_SPECIAL_USE.equals(permission))
			{
				return true; // normal manifest-declared FGS permissions
			}
			return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED;
		});
	}

	public static boolean isRestrictedSettingsCandidate(String permission, int sdkInt)
	{
		return sdkInt >= 33 && permission != null && SIDELOAD_RESTRICTED_SETTINGS_PERMS.contains(permission);
	}

	public static boolean isOptionalRestrictedPermission(String permission)
	{
		return getTier(permission) == Tier.RESTRICTED_OPTIONAL;
	}

	public static String getHumanDescription(String permission)
	{
		if (permission == null)
			return "Unknown permission";
		if (Manifest.permission.POST_NOTIFICATIONS.equals(permission))
			return "Post Notifications (service status & urgent call alerts)";
		if (Manifest.permission.READ_PHONE_STATE.equals(permission))
			return "Phone State (detect incoming/idle call transitions)";
		if (Manifest.permission.ANSWER_PHONE_CALLS.equals(permission))
			return "Answer & End Calls (call control / fail-safe hangup)";
		if (Manifest.permission.READ_CALL_LOG.equals(permission))
			return "Call Log (incoming caller number identification)";
		if (Manifest.permission.READ_CONTACTS.equals(permission))
			return "Contacts (allow saved VIP contacts to ring normally)";
		if (Manifest.permission.MODIFY_AUDIO_SETTINGS.equals(permission))
			return "Audio Settings (speakerphone route & normal audio restore)";
		if (TermuxCommandAction.PERMISSION_RUN_COMMAND.equals(permission))
			return "Termux RUN_COMMAND (execute ~/call_screener/*.sh)";
		if (Manifest.permission.READ_CALENDAR.equals(permission))
			return "Calendar (screen calls only during busy meetings)";
		if (Manifest.permission.ACCESS_NOTIFICATION_POLICY.equals(permission))
			return "Do Not Disturb Policy (sync ringer/DND automation)";
		if (Manifest.permission.BLUETOOTH_CONNECT.equals(permission))
			return "Bluetooth Connect (headset/BT device triggers)";
		if (Manifest.permission.SEND_SMS.equals(permission))
			return "Send SMS (optional rate-limited reply messages)";
		if (Manifest.permission.SYSTEM_ALERT_WINDOW.equals(permission))
			return "Display Over Other Apps (restricted background window launch)";
		if (Manifest.permission.BIND_ACCESSIBILITY_SERVICE.equals(permission))
			return "Accessibility Service (optional screenshot action)";
		return permission;
	}
}
