// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.content.Context;

import java.util.Locale;

/**
 * Read-only simulator evaluating RuleEngine against current or in-progress Smart Screening settings
 * without mutating repeat-caller counters, daily quotas, or persistent logs.
 */
public final class RuleSimulatorHelper
{
	private RuleSimulatorHelper() {}

	public static RuleEngine.Decision simulate(
			Context context,
			String callerNumber,
			boolean inContacts,
			boolean simulateSpoofFailed,
			int dayOfWeek0to6,
			int minuteOfDay,
			boolean unknownOnlyOverride,
			String allowlistRawOverride,
			String blocklistRawOverride,
			String spamPatternsRawOverride,
			boolean scheduleEnabledOverride,
			int allowedDaysMaskOverride,
			int startMinOverride,
			int endMinOverride,
			boolean rejectOnSpoofOverride,
			int dailyCapOverride,
			boolean panicDisabledOverride)
	{
		RuleEngine.ScreeningInput input = new RuleEngine.ScreeningInput();
		input.callerNumber = callerNumber != null ? callerNumber.trim() : "";
		input.inContacts = inContacts;
		input.verificationStatus = simulateSpoofFailed
				? RuleEngine.VerificationStatus.FAILED
				: RuleEngine.VerificationStatus.NOT_VERIFIED;

		input.panicDisabled = panicDisabledOverride;
		input.consentAccepted = Settings.callScreeningConsentAccepted;
		input.bridgeReachable = true;
		input.bridgeScreeningEnabled = true;

		input.unknownOnlyMode = unknownOnlyOverride;
		input.allowlist.addAll(CallScreeningConfigStore.parseMultilineList(allowlistRawOverride));
		input.blocklist.addAll(CallScreeningConfigStore.parseMultilineList(blocklistRawOverride));
		input.spamPatterns.addAll(CallScreeningConfigStore.parseMultilineList(spamPatternsRawOverride));

		input.scheduleEnabled = scheduleEnabledOverride;
		input.allowedDaysMask = allowedDaysMaskOverride;
		input.startMinuteOfDay = Math.max(0, Math.min(1439, startMinOverride));
		input.endMinuteOfDay = Math.max(0, Math.min(1439, endMinOverride));
		input.currentDayOfWeek0to6 = Math.max(0, Math.min(6, dayOfWeek0to6));
		input.currentMinuteOfDay = Math.max(0, Math.min(1439, minuteOfDay));

		input.rejectOnSpoofFailed = rejectOnSpoofOverride;
		input.dailyCap = Math.max(0, dailyCapOverride);
		input.callsScreenedToday = context != null ? CallScreeningConfigStore.getDailyScreenedCount(context) : 0;
		input.repeatCallerEscalationEnabled = false;

		return RuleEngine.evaluate(input);
	}

	public static int parseTimeToMinute(String hhmm, int fallbackMinute)
	{
		if (hhmm == null || hhmm.trim().isEmpty())
			return fallbackMinute;
		try
		{
			String[] parts = hhmm.trim().split(":");
			if (parts.length == 2)
			{
				int h = Integer.parseInt(parts[0].trim());
				int m = Integer.parseInt(parts[1].trim());
				if (h >= 0 && h <= 23 && m >= 0 && m <= 59)
					return h * 60 + m;
			}
		}
		catch (Exception ignored) {}
		return fallbackMinute;
	}

	public static String formatDecisionHeadline(RuleEngine.Decision d)
	{
		if (d == null || d.outcome == null) return "UNKNOWN";
		return d.outcome.name().replace('_', ' ').toUpperCase(Locale.US);
	}
}
