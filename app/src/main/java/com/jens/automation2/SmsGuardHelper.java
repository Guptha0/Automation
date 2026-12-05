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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Defense-in-depth SMS sending guardrails:
 * - Blocks short codes (< 7 digits) and premium prefixes (090, 1900, +1900, 976)
 * - Enforces per-destination hourly cap (3 / hour)
 * - Enforces global daily SMS cap (10 / day)
 */
public final class SmsGuardHelper
{
	public static final int MAX_PER_NUMBER_PER_HOUR = 3;
	public static final int MAX_GLOBAL_PER_DAY = 10;
	public static final long ONE_HOUR_MS = 60L * 60L * 1000L;
	private static final String PREFS_NAME = "sms_guard_counters_v1";

	public static final class GuardResult
	{
		public final boolean allowed;
		public final String reason;

		public GuardResult(boolean allowed, String reason)
		{
			this.allowed = allowed;
			this.reason = reason;
		}
	}

	private static final Map<String, Deque<Long>> PER_NUMBER_TIMESTAMPS = new HashMap<>();
	private static String memDailyDate = "";
	private static int memDailyCount = 0;

	private SmsGuardHelper() {}

	public static synchronized void resetInMemoryForTest()
	{
		PER_NUMBER_TIMESTAMPS.clear();
		memDailyDate = "";
		memDailyCount = 0;
	}

	@NonNull
	public static String extractDigits(@Nullable String rawNumber)
	{
		if (rawNumber == null)
			return "";
		return rawNumber.replaceAll("[^0-9]", "");
	}

	public static boolean isShortCodeOrPremium(@Nullable String rawNumber)
	{
		String digits = extractDigits(rawNumber);
		if (digits.length() < 7)
			return true;
		if (digits.startsWith("090") || digits.startsWith("1900") || digits.startsWith("900") || digits.startsWith("976"))
			return true;
		return false;
	}

	@NonNull
	public static synchronized GuardResult checkAndRecordSms(
			@Nullable Context context,
			@Nullable String rawNumber,
			long nowMs)
	{
		String normalized = Miscellaneous.sanitizePhoneNumber(rawNumber);
		if (normalized.isEmpty())
			return new GuardResult(false, "Blocked empty SMS destination.");

		if (isShortCodeOrPremium(normalized))
			return new GuardResult(false, "Blocked short-code or premium SMS destination: " + normalized);

		String digitsKey = extractDigits(normalized);
		String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(nowMs));

		if (context != null)
		{
			SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
			String savedDate = prefs.getString("daily_date", "");
			int dailyCount = today.equals(savedDate) ? prefs.getInt("daily_count", 0) : 0;
			if (dailyCount >= MAX_GLOBAL_PER_DAY)
				return new GuardResult(false, "Blocked SMS: global daily limit (" + MAX_GLOBAL_PER_DAY + "/day) reached.");

			Deque<Long> history = getOrLoadHistory(prefs, digitsKey, nowMs);
			if (history.size() >= MAX_PER_NUMBER_PER_HOUR)
				return new GuardResult(false, "Blocked SMS: per-number hourly limit (" + MAX_PER_NUMBER_PER_HOUR + "/hr) reached.");

			history.addLast(nowMs);
			saveHistory(prefs, digitsKey, history, today, dailyCount + 1);
			return new GuardResult(true, "Allowed");
		}
		else
		{
			if (!today.equals(memDailyDate))
			{
				memDailyDate = today;
				memDailyCount = 0;
			}
			if (memDailyCount >= MAX_GLOBAL_PER_DAY)
				return new GuardResult(false, "Blocked SMS: global daily limit (" + MAX_GLOBAL_PER_DAY + "/day) reached.");

			Deque<Long> history = PER_NUMBER_TIMESTAMPS.get(digitsKey);
			if (history == null)
			{
				history = new ArrayDeque<>();
				PER_NUMBER_TIMESTAMPS.put(digitsKey, history);
			}
			pruneOlderThanOneHour(history, nowMs);
			if (history.size() >= MAX_PER_NUMBER_PER_HOUR)
				return new GuardResult(false, "Blocked SMS: per-number hourly limit (" + MAX_PER_NUMBER_PER_HOUR + "/hr) reached.");

			history.addLast(nowMs);
			memDailyCount++;
			return new GuardResult(true, "Allowed");
		}
	}

	private static void pruneOlderThanOneHour(Deque<Long> q, long nowMs)
	{
		while (!q.isEmpty() && (nowMs - q.peekFirst()) >= ONE_HOUR_MS)
			q.removeFirst();
	}

	private static Deque<Long> getOrLoadHistory(SharedPreferences prefs, String key, long nowMs)
	{
		Deque<Long> q = new ArrayDeque<>();
		String raw = prefs.getString("num_" + key, "");
		if (raw != null && !raw.isEmpty())
		{
			for (String part : raw.split(","))
			{
				try
				{
					long ts = Long.parseLong(part.trim());
					if (nowMs - ts < ONE_HOUR_MS)
						q.addLast(ts);
				}
				catch (NumberFormatException ignored) {}
			}
		}
		return q;
	}

	private static void saveHistory(SharedPreferences prefs, String key, Deque<Long> q, String today, int dailyCount)
	{
		StringBuilder sb = new StringBuilder();
		for (Long ts : q)
		{
			if (sb.length() > 0) sb.append(',');
			sb.append(ts);
		}
		prefs.edit()
				.putString("num_" + key, sb.toString())
				.putString("daily_date", today)
				.putInt("daily_count", dailyCount)
				.apply();
	}
}
