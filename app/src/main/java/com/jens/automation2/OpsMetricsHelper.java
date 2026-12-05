// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure JVM helper computing 7-day sparkline arrays and Mission Control KPIs from CallScreeningLogDb entries.
 */
public final class OpsMetricsHelper
{
	public static final class OverviewMetrics
	{
		public int screenedToday;
		public int screenedWeek;
		public int spamBlocked;
		public int avgScreeningSeconds; // -1 if no duration data available
		public int estimatedMinutesSaved;
		public final int[] screened7d = new int[7];
		public final int[] blocked7d = new int[7];
		public final int[] duration7d = new int[7];
		public final int[] saved7d = new int[7];
		public final List<CallScreeningLogDb.LogEntry> recentCalls = new ArrayList<>();
	}

	private OpsMetricsHelper() {}

	public static OverviewMetrics compute(List<CallScreeningLogDb.LogEntry> entries, long nowMs)
	{
		OverviewMetrics m = new OverviewMetrics();
		m.avgScreeningSeconds = -1;
		if (entries == null || entries.isEmpty())
			return m;

		long dayMs = 86_400_000L;
		long dayAgo = nowMs - dayMs;
		long weekAgo = nowMs - (7L * dayMs);

		int durSum = 0;
		int durCount = 0;
		int[] dayDurSum = new int[7];
		int[] dayDurCount = new int[7];

		for (CallScreeningLogDb.LogEntry e : entries)
		{
			if (e == null) continue;
			if (m.recentCalls.size() < 5)
				m.recentCalls.add(e);

			boolean isScreened = CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED.equals(e.outcome);
			boolean isBlocked = CallScreeningLogDb.OUTCOME_REJECTED.equals(e.outcome)
					|| "spam".equalsIgnoreCase(e.intent);

			if (isScreened)
			{
				if (e.timestamp >= dayAgo) m.screenedToday++;
				if (e.timestamp >= weekAgo) m.screenedWeek++;
			}
			if (isBlocked)
				m.spamBlocked++;
			if (isScreened || isBlocked)
				m.estimatedMinutesSaved += 2;

			int estSec = estimateSessionDurationSeconds(e);
			if (estSec > 0)
			{
				durSum += estSec;
				durCount++;
			}

			long age = nowMs - e.timestamp;
			if (age >= 0 && age < 7L * dayMs)
			{
				int daysAgo = (int) (age / dayMs); // 0 = today, 6 = 6 days ago
				int bucket = 6 - Math.max(0, Math.min(6, daysAgo));
				if (isScreened)
					m.screened7d[bucket]++;
				if (isBlocked)
					m.blocked7d[bucket]++;
				if (isScreened || isBlocked)
					m.saved7d[bucket] += 2;
				if (estSec > 0)
				{
					dayDurSum[bucket] += estSec;
					dayDurCount[bucket]++;
				}
			}
		}

		for (int i = 0; i < 7; i++)
			m.duration7d[i] = dayDurCount[i] > 0 ? Math.round((float) dayDurSum[i] / dayDurCount[i]) : 0;

		if (durCount > 0)
			m.avgScreeningSeconds = Math.round((float) durSum / durCount);

		return m;
	}

	/**
	 * Derives a conservative session duration estimate in seconds when explicit duration or transcript turns exist.
	 */
	public static int estimateSessionDurationSeconds(CallScreeningLogDb.LogEntry entry)
	{
		if (entry == null) return -1;
		if (!CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED.equals(entry.outcome))
			return -1;
		if (entry.transcript != null && !entry.transcript.trim().isEmpty())
		{
			String[] lines = entry.transcript.trim().split("\\r?\\n");
			return Math.max(8, Math.min(120, lines.length * 7));
		}
		if (entry.summary != null && !entry.summary.trim().isEmpty())
			return 18;
		return 15;
	}

	public static String normalizeIntentLabel(CallScreeningLogDb.LogEntry entry)
	{
		if (entry == null) return "UNKNOWN";
		if (entry.intent != null && !entry.intent.trim().isEmpty())
			return entry.intent.trim().toUpperCase(Locale.US);
		if (CallScreeningLogDb.OUTCOME_REJECTED.equals(entry.outcome))
			return "SPAM";
		return "UNKNOWN";
	}
}
