// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure Java, unit-testable Smart Call Screening decision engine.
 * Always fails OPEN (RING_THROUGH / SKIP) on missing consent, panic mode, offline bridge,
 * schedule mismatch, VIPs, or repeat urgent callers.
 */
public final class RuleEngine
{
	public enum Outcome
	{
		ANSWER_AND_SCREEN,
		RING_THROUGH,
		REJECT,
		SKIP
	}

	public enum VerificationStatus
	{
		NOT_VERIFIED,
		PASSED,
		FAILED
	}

	public static final class Decision
	{
		public final Outcome outcome;
		public final String reason;
		public final boolean spoofRisk;

		public Decision(Outcome outcome, String reason, boolean spoofRisk)
		{
			this.outcome = outcome;
			this.reason = reason != null ? reason : "";
			this.spoofRisk = spoofRisk;
		}
	}

	public static final class ScreeningInput
	{
		public String callerNumber = "";
		public boolean inContacts = false;
		public VerificationStatus verificationStatus = VerificationStatus.NOT_VERIFIED;

		public boolean panicDisabled = false;
		public boolean consentAccepted = false;
		public boolean bridgeReachable = false;
		public boolean bridgeScreeningEnabled = false;

		public boolean unknownOnlyMode = true;
		public final List<String> allowlist = new ArrayList<>();
		public final List<String> blocklist = new ArrayList<>();
		public final List<String> spamPatterns = new ArrayList<>();

		public boolean scheduleEnabled = false;
		/** Bitmask: bit 0 = Sunday .. bit 6 = Saturday (matches Calendar.DAY_OF_WEEK - 1). */
		public int allowedDaysMask = 0b1111111;
		public int startMinuteOfDay = 0;     // 0..1439
		public int endMinuteOfDay = 1439;    // 0..1439
		public int currentDayOfWeek0to6 = 0; // 0=Sunday .. 6=Saturday
		public int currentMinuteOfDay = 720;

		public boolean onlyWhenCalendarBusy = false;
		public boolean calendarBusyNow = false;

		public boolean dndAwareOnlyScreenInDnd = false;
		public boolean dndActiveNow = false;

		public boolean repeatCallerEscalationEnabled = true;
		public int repeatCallCountInWindow = 0;
		public int repeatCallerThreshold = 2;
		public int repeatWindowMinutes = 5;

		public boolean rejectOnSpoofFailed = false;

		public int dailyCap = 50; // 0 = unlimited
		public int callsScreenedToday = 0;
		public int activeSessionCount = 0;
	}

	private RuleEngine() {}

	public static Decision evaluate(ScreeningInput in)
	{
		if (in == null)
			return new Decision(Outcome.SKIP, "Invalid input", false);

		String caller = normalizeNumber(in.callerNumber);
		boolean spoofRisk = (in.verificationStatus == VerificationStatus.FAILED);
		String spoofPrefix = spoofRisk ? "[SPOOF RISK: STIR/SHAKEN FAILED] " : "";

		if (in.panicDisabled)
			return new Decision(Outcome.SKIP, spoofPrefix + "Panic switch active (all screening disabled)", spoofRisk);

		if (!in.consentAccepted)
			return new Decision(Outcome.SKIP, spoofPrefix + "Legal disclosure consent not accepted", spoofRisk);

		if (matchesList(caller, in.allowlist))
			return new Decision(Outcome.RING_THROUGH, spoofPrefix + "VIP / Allowlist match", spoofRisk);

		if (matchesList(caller, in.blocklist))
			return new Decision(Outcome.REJECT, spoofPrefix + "Blocked number / Blocklist match", spoofRisk);

		String spamHit = findMatchingPattern(caller, in.spamPatterns);
		if (spamHit != null)
			return new Decision(Outcome.REJECT, spoofPrefix + "Offline spam pattern match (" + spamHit + ")", spoofRisk);

		if (spoofRisk && in.rejectOnSpoofFailed)
			return new Decision(Outcome.REJECT, "Spoof risk rejected (STIR/SHAKEN FAILED)", true);

		if (in.unknownOnlyMode && in.inContacts)
			return new Decision(Outcome.SKIP, spoofPrefix + "Caller in Contacts (Unknown-only mode)", spoofRisk);

		if (in.repeatCallerEscalationEnabled
				&& !caller.isEmpty()
				&& in.repeatCallerThreshold > 0
				&& in.repeatCallCountInWindow >= in.repeatCallerThreshold)
		{
			return new Decision(
					Outcome.RING_THROUGH,
					spoofPrefix + "Repeat caller escalation (" + in.repeatCallCountInWindow + " calls in " + in.repeatWindowMinutes + "m)",
					spoofRisk
			);
		}

		if (in.scheduleEnabled && !isWithinSchedule(in.allowedDaysMask, in.startMinuteOfDay, in.endMinuteOfDay, in.currentDayOfWeek0to6, in.currentMinuteOfDay))
			return new Decision(Outcome.SKIP, spoofPrefix + "Outside screening schedule window", spoofRisk);

		if (in.onlyWhenCalendarBusy && !in.calendarBusyNow)
			return new Decision(Outcome.SKIP, spoofPrefix + "Calendar not busy (screening skipped)", spoofRisk);

		if (in.dndAwareOnlyScreenInDnd && !in.dndActiveNow)
			return new Decision(Outcome.SKIP, spoofPrefix + "Device not in DND mode", spoofRisk);

		if (in.activeSessionCount >= 1)
			return new Decision(Outcome.RING_THROUGH, spoofPrefix + "Max concurrent session (1) already active", spoofRisk);

		if (in.dailyCap > 0 && in.callsScreenedToday >= in.dailyCap)
			return new Decision(Outcome.RING_THROUGH, spoofPrefix + "Daily screening cap (" + in.dailyCap + ") reached", spoofRisk);

		if (!in.bridgeReachable)
			return new Decision(Outcome.SKIP, spoofPrefix + "Bridge Offline (fail-open)", spoofRisk);

		if (!in.bridgeScreeningEnabled)
			return new Decision(Outcome.SKIP, spoofPrefix + "Bridge AI toggle OFF", spoofRisk);

		return new Decision(Outcome.ANSWER_AND_SCREEN, spoofPrefix + "All screening criteria matched", spoofRisk);
	}

	public static boolean isWithinSchedule(int allowedDaysMask, int startMin, int endMin, int currentDay0to6, int currentMin)
	{
		if (currentDay0to6 < 0 || currentDay0to6 > 6)
			return false;
		if ((allowedDaysMask & (1 << currentDay0to6)) == 0)
			return false;

		int clampedCur = Math.max(0, Math.min(1439, currentMin));
		int clampedStart = Math.max(0, Math.min(1439, startMin));
		int clampedEnd = Math.max(0, Math.min(1439, endMin));

		if (clampedStart <= clampedEnd)
			return clampedCur >= clampedStart && clampedCur <= clampedEnd;
		// Overnight wrap-around window (e.g., 22:00 to 07:00)
		return clampedCur >= clampedStart || clampedCur <= clampedEnd;
	}

	public static boolean matchesList(String normalizedCaller, List<String> entries)
	{
		return findMatchingPattern(normalizedCaller, entries) != null;
	}

	public static String findMatchingPattern(String normalizedCaller, List<String> patterns)
	{
		if (normalizedCaller == null || normalizedCaller.isEmpty() || patterns == null || patterns.isEmpty())
			return null;

		for (String raw : patterns)
		{
			if (raw == null)
				continue;
			String p = raw.trim();
			if (p.isEmpty() || p.startsWith("#"))
				continue;

			if (p.endsWith("*"))
			{
				String prefix = normalizeNumber(p.substring(0, p.length() - 1));
				if (!prefix.isEmpty() && (normalizedCaller.startsWith(prefix) || stripCountryPlus(normalizedCaller).startsWith(stripCountryPlus(prefix))))
					return p;
			}
			else if (p.startsWith("^"))
			{
				try
				{
					if (Pattern.compile(p).matcher(normalizedCaller).matches())
						return p;
				}
				catch (Exception ignored) {}
			}
			else
			{
				String normEntry = normalizeNumber(p);
				if (!normEntry.isEmpty() && (normalizedCaller.equals(normEntry) || stripCountryPlus(normalizedCaller).equals(stripCountryPlus(normEntry))))
					return p;
			}
		}
		return null;
	}

	public static String normalizeNumber(String input)
	{
		if (input == null)
			return "";
		return input.replaceAll("[^0-9+*#]", "").toLowerCase(Locale.US);
	}

	private static String stripCountryPlus(String num)
	{
		return num.startsWith("+") ? num.substring(1) : num;
	}
}
