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

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.jens.automation2.receivers.PhoneStatusListener;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

/**
 * Hardened device & screening utility actions (Phase 6):
 * - Flashlight torch control (no CAMERA runtime permission needed)
 * - Ringer / Do Not Disturb mode changes
 * - Volume control with automatic restore-on-cleanup
 * - Caller Allowlist (VIP) / Blocklist updates
 * - Bridge helper pause / resume
 * - Encrypted screening log entry writing
 * - Strictly HTTPS opt-in URL opening
 */
public final class AudioAndDeviceActions
{
	private static final Map<Integer, Integer> SAVED_STREAM_VOLUMES = new HashMap<>();

	private AudioAndDeviceActions() {}

	public static boolean toggleFlashlight(@Nullable Context context, boolean enable)
	{
		if (context == null) return false;
		try
		{
			CameraManager cm = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
			if (cm == null) return false;
			for (String camId : cm.getCameraIdList())
			{
				CameraCharacteristics chars = cm.getCameraCharacteristics(camId);
				Boolean hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
				Integer facing = chars.get(CameraCharacteristics.LENS_FACING);
				if (Boolean.TRUE.equals(hasFlash) && (facing == null || facing == CameraCharacteristics.LENS_FACING_BACK))
				{
					cm.setTorchMode(camId, enable);
					Miscellaneous.logEvent("i", "Flashlight", "Torch set to " + enable + " (camera " + camId + ")", 3);
					return true;
				}
			}
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("w", "Flashlight", "Torch toggle failed: " + Log.getStackTraceString(e), 2);
		}
		return false;
	}

	public static boolean setRingerOrDnd(@Nullable Context context, @Nullable String modeRaw)
	{
		if (context == null || modeRaw == null) return false;
		String mode = modeRaw.trim().toLowerCase(java.util.Locale.US);
		try
		{
			AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
			NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);

			if ("normal".equals(mode) && am != null)
			{
				am.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
				return true;
			}
			if ("vibrate".equals(mode) && am != null)
			{
				am.setRingerMode(AudioManager.RINGER_MODE_VIBRATE);
				return true;
			}
			if ("silent".equals(mode) && am != null)
			{
				if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && nm != null && !nm.isNotificationPolicyAccessGranted())
				{
					Miscellaneous.logEvent("w", "RingerDnd", "Notification Policy access missing for silent mode.", 2);
					return false;
				}
				am.setRingerMode(AudioManager.RINGER_MODE_SILENT);
				return true;
			}
			if (("dnd_on".equals(mode) || "dnd_off".equals(mode)) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && nm != null)
			{
				if (!nm.isNotificationPolicyAccessGranted())
				{
					Miscellaneous.logEvent("w", "RingerDnd", "Notification Policy access missing for DND.", 2);
					return false;
				}
				nm.setInterruptionFilter("dnd_on".equals(mode)
						? NotificationManager.INTERRUPTION_FILTER_PRIORITY
						: NotificationManager.INTERRUPTION_FILTER_ALL);
				return true;
			}
		}
		catch (SecurityException se)
		{
			Miscellaneous.logEvent("w", "RingerDnd", "Permission denied changing ringer/DND: " + se.getMessage(), 2);
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "RingerDnd", Log.getStackTraceString(e), 2);
		}
		return false;
	}

	/**
	 * Adjusts stream volume. Parameter2 format: "stream;percent" where stream is ring/media/call and percent is 0..100,
	 * OR "restore" when param1 is false.
	 */
	public static synchronized boolean setVolumeLevel(@Nullable Context context, boolean restorePrevious, @Nullable String param2)
	{
		if (context == null) return false;
		AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
		if (am == null) return false;

		try
		{
			if (restorePrevious || "restore".equalsIgnoreCase(param2 != null ? param2.trim() : ""))
			{
				return restoreSavedVolumes(context);
			}
			String streamName = "ring";
			int pct = 50;
			if (param2 != null && !param2.trim().isEmpty())
			{
				String[] parts = param2.split(Action.actionParameter2Split, -1);
				if (parts.length == 1) parts = param2.split(";", -1);
				streamName = parts[0].trim().toLowerCase(java.util.Locale.US);
				if (parts.length > 1)
				{
					try { pct = Math.max(0, Math.min(100, Integer.parseInt(parts[1].trim()))); }
					catch (NumberFormatException ignored) {}
				}
			}

			int stream = AudioManager.STREAM_RING;
			if ("media".equals(streamName) || "music".equals(streamName)) stream = AudioManager.STREAM_MUSIC;
			else if ("call".equals(streamName) || "voice".equals(streamName)) stream = AudioManager.STREAM_VOICE_CALL;
			else if ("alarm".equals(streamName)) stream = AudioManager.STREAM_ALARM;

			if (!SAVED_STREAM_VOLUMES.containsKey(stream))
				SAVED_STREAM_VOLUMES.put(stream, am.getStreamVolume(stream));

			int max = am.getStreamMaxVolume(stream);
			int target = Math.round((pct / 100f) * max);
			am.setStreamVolume(stream, target, 0);
			return true;
		}
		catch (SecurityException se)
		{
			Miscellaneous.logEvent("w", "SetVolume", "DND/Notification Policy blocked volume change: " + se.getMessage(), 2);
			return false;
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "SetVolume", Log.getStackTraceString(e), 2);
			return false;
		}
	}

	public static synchronized boolean restoreSavedVolumes(@Nullable Context context)
	{
		if (context == null || SAVED_STREAM_VOLUMES.isEmpty()) return true;
		AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
		if (am == null) return false;
		try
		{
			for (Map.Entry<Integer, Integer> entry : SAVED_STREAM_VOLUMES.entrySet())
				am.setStreamVolume(entry.getKey(), entry.getValue(), 0);
			SAVED_STREAM_VOLUMES.clear();
			return true;
		}
		catch (Exception e)
		{
			return false;
		}
	}

	/**
	 * Adds or removes caller number from Blocklist or VIP/Allowlist.
	 * param2 format: "BLOCKLIST" | "ALLOWLIST" | "UNBLOCK" optionally followed by ";number".
	 */
	public static boolean modifyCallerList(@Nullable Context context, @Nullable String param2)
	{
		if (context == null) return false;
		String mode = "BLOCKLIST";
		String rawNumber = PhoneStatusListener.getLastPhoneNumber();
		if (param2 != null && !param2.trim().isEmpty())
		{
			String[] parts = param2.split(Action.actionParameter2Split, -1);
			if (parts.length == 1) parts = param2.split(";", -1);
			mode = parts[0].trim().toUpperCase(java.util.Locale.US);
			if (parts.length > 1 && !parts[1].trim().isEmpty())
				rawNumber = ActionSequencer.substitutePlaceholders(parts[1].trim(), ActionSequencer.currentExecutionContext());
		}

		String number = Miscellaneous.sanitizePhoneNumber(rawNumber);
		if (number.isEmpty())
			return false;

		if ("ALLOWLIST".equals(mode) || "VIP".equals(mode))
			CallScreeningConfigStore.addNumberToAllowlist(context, number);
		else if ("UNBLOCK".equals(mode))
			CallScreeningConfigStore.removeNumberFromBlocklist(context, number);
		else
			CallScreeningConfigStore.addNumberToBlocklist(context, number);

		CallScreeningWidgetProvider.broadcastRefresh(context);
		return true;
	}

	public static boolean toggleBridgeHelper(@Nullable Context context, boolean pauseScreening)
	{
		if (context == null) return false;
		Context appCtx = context.getApplicationContext();
		CallScreeningConfigStore.setPanicDisabled(appCtx, pauseScreening);
		LocalBridgeAction.setCallScreeningEnabled(appCtx, !pauseScreening);
		CallScreeningWidgetProvider.broadcastRefresh(appCtx);
		AutomationService.updateNotification();
		ActivityMainScreen.updateMainScreen();
		return true;
	}

	public static boolean writeLogEntry(@Nullable Context context, @Nullable String param2)
	{
		if (context == null) return false;
		String rendered = ActionSequencer.substitutePlaceholders(
				param2 != null ? param2 : "Rule action logged",
				ActionSequencer.currentExecutionContext());
		String caller = PhoneStatusListener.getLastPhoneNumber();
		CallScreeningLogDb.getInstance(context).insertLog(
				context,
				caller != null ? caller : "",
				Miscellaneous.isNumberInContacts(context, caller) ? CallScreeningLogDb.CONTACT_SAVED : CallScreeningLogDb.CONTACT_UNKNOWN,
				"Rule",
				"Rule Log Entry",
				rendered
		);
		return true;
	}

	public static boolean isHttpsOpenUrlAllowed(
			@Nullable String urlString,
			boolean userOptInEnabled,
			@NonNull HardeningMode mode)
	{
		if (!userOptInEnabled || mode == HardeningMode.PARANOID || urlString == null)
			return false;
		String trimmed = urlString.trim();
		if (trimmed.isEmpty() || trimmed.length() > 2048)
			return false;
		for (int i = 0; i < trimmed.length(); i++)
		{
			char c = trimmed.charAt(i);
			if (c <= 0x20 || c == 0x7F)
				return false;
		}
		try
		{
			URI uri = new URI(trimmed);
			if (!"https".equalsIgnoreCase(uri.getScheme()))
				return false;
			if (uri.getRawUserInfo() != null)
				return false;
			String host = uri.getHost();
			return host != null && !host.trim().isEmpty();
		}
		catch (Exception e)
		{
			return false;
		}
	}

	public static boolean openHttpsUrl(@Nullable Context context, @Nullable String rawUrl)
	{
		if (context == null) return false;
		String url = ActionSequencer.substitutePlaceholders(rawUrl, ActionSequencer.currentExecutionContext()).trim();
		if (!isHttpsOpenUrlAllowed(url, Settings.allowOpenUrlAction, HardeningMode.current()))
		{
			SecurityEventStore.log(context, SecurityEventStore.Severity.WARN,
					"OPEN_URL_BLOCKED",
					"Blocked openUrl (HTTPS-only & opt-in required): " + url);
			return false;
		}
		try
		{
			Intent viewIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
			viewIntent.addCategory(Intent.CATEGORY_BROWSABLE);
			viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
			context.startActivity(viewIntent);
			return true;
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("w", "openUrl", "Failed opening URL: " + e.getMessage(), 2);
			return false;
		}
	}
}
