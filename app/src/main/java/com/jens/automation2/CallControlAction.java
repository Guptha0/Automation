// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.telecom.TelecomManager;
import android.telephony.TelephonyManager;
import android.util.Log;

import com.jens.automation2.receivers.PhoneStatusListener;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Native Android 14/15 call control and audio routing helper.
 * Handles auto-answer (TelecomManager.acceptRingingCall), call termination (TelecomManager.endCall),
 * and speakerphone routing (AudioManager.setCommunicationDevice + fallback).
 */
public class CallControlAction
{
	public static final String MODE_ANSWER = "answer";
	public static final String MODE_END = "end";
	public static final String MODE_SPEAKER_ON = "speaker_on";
	public static final String MODE_SPEAKER_OFF = "speaker_off";

	public static final int AUDIO_MODE_IN_COMMUNICATION = AudioManager.MODE_IN_COMMUNICATION;
	public static final int AUDIO_MODE_IN_CALL = AudioManager.MODE_IN_CALL;

	private static Integer savedAudioMode = null;
	private static Boolean savedSpeakerState = null;

	public static int clampDelaySeconds(int seconds)
	{
		if (seconds < 0) return 0;
		if (seconds > 10) return 10;
		return seconds;
	}

	/**
	 * Extended answer-delay range (0 to 30 seconds) used by Phase 6 CallControl UI and runtime.
	 */
	public static int clampAnswerDelaySeconds(int seconds)
	{
		if (seconds < 0) return 0;
		if (seconds > 30) return 30;
		return seconds;
	}

	@SuppressLint("MissingPermission")
	public static boolean answerIncomingCall(Context context, int delaySeconds)
	{
		if (context == null)
			return false;

		int clampedDelay = clampAnswerDelaySeconds(delaySeconds);
		if (clampedDelay > 0)
		{
			Miscellaneous.logEvent("i", "CallControlAction", "Waiting " + clampedDelay + "s before answering incoming call.", 3);
			if (!ActionSequencer.awaitInCurrentSequence(clampedDelay * 1000L))
			{
				Miscellaneous.logEvent("i", "CallControlAction", "Answer delay cancelled before answering.", 3);
				return false;
			}
		}

		// Ensure the call is still ringing before attempting to answer
		TelephonyManager telephonyManager = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
		if (PhoneStatusListener.getCurrentState() != TelephonyManager.CALL_STATE_RINGING)
		{
			Miscellaneous.logEvent("w", "CallControlAction", "Call is no longer ringing; skipping acceptRingingCall().", 3);
			return false;
		}

		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
		{
			if (!ActivityPermissions.havePermission(Manifest.permission.ANSWER_PHONE_CALLS, context))
			{
				Miscellaneous.logEvent("e", "CallControlAction", "ANSWER_PHONE_CALLS permission missing; cannot answer call.", 1);
				CallScreeningManager.recordOutcome(context, CallScreeningLogDb.OUTCOME_FAILED, "Missing ANSWER_PHONE_CALLS permission");
				return false;
			}

			try
			{
				TelecomManager telecomManager = (TelecomManager) context.getSystemService(Context.TELECOM_SERVICE);
				if (telecomManager != null)
				{
					telecomManager.acceptRingingCall();
					Miscellaneous.logEvent("i", "CallControlAction", "TelecomManager.acceptRingingCall() invoked.", 2);
					CallScreeningManager.markCallAnswered(context);
					return true;
				}
			}
			catch (SecurityException se)
			{
				Miscellaneous.logEvent("e", "CallControlAction", "SecurityException answering call: " + Log.getStackTraceString(se), 1);
				CallScreeningManager.recordOutcome(context, CallScreeningLogDb.OUTCOME_FAILED, "SecurityException: " + se.getMessage());
			}
			catch (Exception e)
			{
				Miscellaneous.logEvent("e", "CallControlAction", "Error answering call: " + Log.getStackTraceString(e), 1);
				CallScreeningManager.recordOutcome(context, CallScreeningLogDb.OUTCOME_FAILED, "Error answering call: " + e.getMessage());
			}
		}
		else
		{
			Miscellaneous.logEvent("w", "CallControlAction", "acceptRingingCall() requires Android 8.0 (API 26)+.", 2);
		}

		return false;
	}

	@SuppressLint("MissingPermission")
	public static boolean endCall(Context context)
	{
		if (context == null)
			return false;

		boolean ended = false;
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
		{
			if (!ActivityPermissions.havePermission(Manifest.permission.ANSWER_PHONE_CALLS, context))
			{
				Miscellaneous.logEvent("e", "CallControlAction", "ANSWER_PHONE_CALLS permission missing; cannot end call.", 1);
				return false;
			}

			try
			{
				TelecomManager telecomManager = (TelecomManager) context.getSystemService(Context.TELECOM_SERVICE);
				if (telecomManager != null)
				{
					ended = telecomManager.endCall();
					Miscellaneous.logEvent("i", "CallControlAction", "TelecomManager.endCall() returned: " + ended, 2);
				}
			}
			catch (SecurityException se)
			{
				Miscellaneous.logEvent("e", "CallControlAction", "SecurityException ending call: " + Log.getStackTraceString(se), 1);
			}
			catch (Exception e)
			{
				Miscellaneous.logEvent("e", "CallControlAction", "Error ending call: " + Log.getStackTraceString(e), 1);
			}
		}
		else
		{
			try
			{
				TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
				if (tm != null)
				{
					Class<?> c = Class.forName(tm.getClass().getName());
					Method m = c.getDeclaredMethod("getITelephony");
					m.setAccessible(true);
					Object telephonyService = m.invoke(tm);
					if (telephonyService != null)
					{
						Method endMethod = telephonyService.getClass().getDeclaredMethod("endCall");
						endMethod.setAccessible(true);
						endMethod.invoke(telephonyService);
						ended = true;
					}
				}
			}
			catch (Exception e)
			{
				Miscellaneous.logEvent("e", "CallControlAction", "Legacy endCall error: " + Log.getStackTraceString(e), 2);
			}
		}

		restoreAudioRouting(context);
		return ended;
	}

	public static boolean setSpeakerphone(Context context, boolean enable, int audioMode)
	{
		return routeAudio(context, enable ? "speaker" : "off", audioMode);
	}

	public static boolean routeAudio(Context context, String targetRaw, int audioMode)
	{
		if (context == null)
			return false;

		String target = targetRaw != null ? targetRaw.trim().toLowerCase(java.util.Locale.US) : "speaker";
		if ("off".equals(target) || "restore".equals(target) || "normal".equals(target))
			return restoreAudioRouting(context);

		AudioManager audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
		if (audioManager == null)
			return false;

		try
		{
			if (savedAudioMode == null)
				savedAudioMode = audioManager.getMode();
			if (savedSpeakerState == null)
				savedSpeakerState = isSpeakerCurrentlyOn(audioManager);

			int targetMode = (audioMode == AUDIO_MODE_IN_CALL) ? AudioManager.MODE_IN_CALL : AudioManager.MODE_IN_COMMUNICATION;
			audioManager.setMode(targetMode);

			int desiredDeviceType = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
			if ("earpiece".equals(target)) desiredDeviceType = AudioDeviceInfo.TYPE_BUILTIN_EARPIECE;
			else if ("bluetooth".equals(target) || "bt".equals(target)) desiredDeviceType = AudioDeviceInfo.TYPE_BLUETOOTH_SCO;

			boolean routed = false;
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
			{
				List<AudioDeviceInfo> devices = audioManager.getAvailableCommunicationDevices();
				for (AudioDeviceInfo device : devices)
				{
					int dtype = device.getType();
					if (dtype == desiredDeviceType
							|| ("bluetooth".equals(target) && dtype == AudioDeviceInfo.TYPE_BLE_HEADSET))
					{
						routed = audioManager.setCommunicationDevice(device);
						Miscellaneous.logEvent("i", "CallControlAction", "setCommunicationDevice(" + target + ") -> " + routed + " (mode=" + targetMode + ")", 3);
						break;
					}
				}
			}

			if (!routed && desiredDeviceType == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
			{
				@SuppressWarnings("deprecation")
				boolean legacyCheck = audioManager.isSpeakerphoneOn();
				if (!legacyCheck)
				{
					@SuppressWarnings("deprecation")
					Runnable r = () -> audioManager.setSpeakerphoneOn(true);
					r.run();
				}
				routed = true;
			}
			else if (!routed && desiredDeviceType == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE)
			{
				//noinspection deprecation
				audioManager.setSpeakerphoneOn(false);
				routed = true;
			}
			return routed;
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "CallControlAction", "Error changing audio routing: " + Log.getStackTraceString(e), 2);
			return false;
		}
	}

	public static boolean restoreAudioRouting(Context context)
	{
		if (context == null)
			return false;

		AudioManager audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
		if (audioManager == null)
			return false;

		try
		{
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
				audioManager.clearCommunicationDevice();

			if (savedSpeakerState != null)
			{
				@SuppressWarnings("deprecation")
				boolean target = savedSpeakerState;
				//noinspection deprecation
				audioManager.setSpeakerphoneOn(target);
				savedSpeakerState = null;
			}
			else
			{
				//noinspection deprecation
				audioManager.setSpeakerphoneOn(false);
			}

			if (savedAudioMode != null)
			{
				audioManager.setMode(savedAudioMode);
				savedAudioMode = null;
			}
			else
			{
				audioManager.setMode(AudioManager.MODE_NORMAL);
			}

			Miscellaneous.logEvent("i", "CallControlAction", "Audio routing restored.", 3);
			return true;
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "CallControlAction", "Error restoring audio routing: " + Log.getStackTraceString(e), 2);
			return false;
		}
	}

	private static boolean isSpeakerCurrentlyOn(AudioManager audioManager)
	{
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
		{
			AudioDeviceInfo current = audioManager.getCommunicationDevice();
			if (current != null)
				return current.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
		}
		//noinspection deprecation
		return audioManager.isSpeakerphoneOn();
	}
}
