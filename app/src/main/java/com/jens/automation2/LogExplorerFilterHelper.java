// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Pure JVM filter + date-group builder for the Observability Screening Log Explorer.
 */
public final class LogExplorerFilterHelper
{
	public static final String OUTCOME_ALL = "ALL";
	public static final String OUTCOME_SCREENED = "SCREENED";
	public static final String OUTCOME_REJECTED = "REJECTED";
	public static final String OUTCOME_SKIPPED = "SKIPPED";
	public static final String OUTCOME_OFFLINE = "OFFLINE";

	public static final String INTENT_ALL = "ALL";
	public static final String CONTACT_ALL = "ALL";

	public static final class FilterCriteria
	{
		public String query = "";
		public String outcomeFilter = OUTCOME_ALL;
		public String intentFilter = INTENT_ALL;
		public int minUrgency = 0;
		public int dateRangeDays = 0; // 0 = all, 1 = 24h, 7 = 7d
		public String contactFilter = CONTACT_ALL; // ALL, UNKNOWN, SAVED

		public boolean isFiltered()
		{
			return (query != null && !query.trim().isEmpty())
					|| !OUTCOME_ALL.equals(outcomeFilter)
					|| !INTENT_ALL.equals(intentFilter)
					|| minUrgency > 0
					|| dateRangeDays > 0
					|| !CONTACT_ALL.equals(contactFilter);
		}
	}

	public static final class LogListItem
	{
		public final boolean isHeader;
		public final String dateLabel;
		public final int groupCount;
		public final CallScreeningLogDb.LogEntry entry;

		private LogListItem(boolean isHeader, String dateLabel, int groupCount, CallScreeningLogDb.LogEntry entry)
		{
			this.isHeader = isHeader;
			this.dateLabel = dateLabel;
			this.groupCount = groupCount;
			this.entry = entry;
		}

		public static LogListItem header(String dateLabel, int count)
		{
			return new LogListItem(true, dateLabel, count, null);
		}

		public static LogListItem row(CallScreeningLogDb.LogEntry entry, String dateLabel)
		{
			return new LogListItem(false, dateLabel, 0, entry);
		}
	}

	private LogExplorerFilterHelper() {}

	public static boolean matches(CallScreeningLogDb.LogEntry entry, FilterCriteria criteria, long nowMs)
	{
		if (entry == null) return false;
		if (criteria == null) return true;

		if (criteria.dateRangeDays > 0)
		{
			long cutoff = nowMs - (criteria.dateRangeDays * 86_400_000L);
			if (entry.timestamp < cutoff)
				return false;
		}

		if (criteria.minUrgency > 0 && entry.urgency < criteria.minUrgency)
			return false;

		if (!OUTCOME_ALL.equals(criteria.outcomeFilter))
		{
			String out = entry.outcome != null ? entry.outcome : "";
			if (OUTCOME_SCREENED.equals(criteria.outcomeFilter) && !CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED.equals(out))
				return false;
			if (OUTCOME_REJECTED.equals(criteria.outcomeFilter) && !CallScreeningLogDb.OUTCOME_REJECTED.equals(out))
				return false;
			if (OUTCOME_OFFLINE.equals(criteria.outcomeFilter)
					&& !CallScreeningLogDb.OUTCOME_SKIPPED_BRIDGE_OFFLINE.equals(out)
					&& !CallScreeningLogDb.OUTCOME_FAILED.equals(out))
				return false;
			if (OUTCOME_SKIPPED.equals(criteria.outcomeFilter)
					&& !CallScreeningLogDb.OUTCOME_SKIPPED_TOGGLE_OFF.equals(out)
					&& !CallScreeningLogDb.OUTCOME_SKIPPED_SAVED_CONTACT.equals(out)
					&& !CallScreeningLogDb.OUTCOME_RING_THROUGH.equals(out))
				return false;
		}

		if (!INTENT_ALL.equals(criteria.intentFilter))
		{
			String normIntent = OpsMetricsHelper.normalizeIntentLabel(entry);
			if (!criteria.intentFilter.equalsIgnoreCase(normIntent))
				return false;
		}

		if (!CONTACT_ALL.equals(criteria.contactFilter))
		{
			String cs = entry.contactStatus != null ? entry.contactStatus : "";
			if ("UNKNOWN".equals(criteria.contactFilter) && !CallScreeningLogDb.CONTACT_UNKNOWN.equalsIgnoreCase(cs))
				return false;
			if ("SAVED".equals(criteria.contactFilter) && !CallScreeningLogDb.CONTACT_SAVED.equalsIgnoreCase(cs))
				return false;
		}

		if (criteria.query != null && !criteria.query.trim().isEmpty())
		{
			String q = criteria.query.trim().toLowerCase(Locale.US);
			boolean hit = containsIgnoreCase(entry.callerNumber, q)
					|| containsIgnoreCase(entry.outcome, q)
					|| containsIgnoreCase(entry.intent, q)
					|| containsIgnoreCase(entry.summary, q)
					|| containsIgnoreCase(entry.details, q)
					|| containsIgnoreCase(entry.transcript, q);
			if (!hit) return false;
		}

		return true;
	}

	public static List<LogListItem> buildGroupedItems(List<CallScreeningLogDb.LogEntry> entries, FilterCriteria criteria, long nowMs)
	{
		List<CallScreeningLogDb.LogEntry> filtered = new ArrayList<>();
		if (entries != null)
		{
			for (CallScreeningLogDb.LogEntry e : entries)
			{
				if (matches(e, criteria, nowMs))
					filtered.add(e);
			}
		}

		List<LogListItem> out = new ArrayList<>();
		if (filtered.isEmpty())
			return out;

		String currentBucket = null;
		int headerIndex = -1;
		int count = 0;

		for (CallScreeningLogDb.LogEntry e : filtered)
		{
			String bucket = formatDateBucket(e.timestamp, nowMs);
			if (!bucket.equals(currentBucket))
			{
				if (headerIndex >= 0)
					out.set(headerIndex, LogListItem.header(currentBucket, count));
				currentBucket = bucket;
				headerIndex = out.size();
				out.add(LogListItem.header(bucket, 0));
				count = 0;
			}
			out.add(LogListItem.row(e, currentBucket));
			count++;
		}
		if (headerIndex >= 0)
			out.set(headerIndex, LogListItem.header(currentBucket, count));

		return out;
	}

	public static String formatDateBucket(long timestampMs, long nowMs)
	{
		SimpleDateFormat dayFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
		String targetDay = dayFmt.format(new Date(timestampMs));
		String todayDay = dayFmt.format(new Date(nowMs));
		if (targetDay.equals(todayDay))
			return "TODAY";

		Calendar cal = Calendar.getInstance();
		cal.setTimeInMillis(nowMs);
		cal.add(Calendar.DAY_OF_YEAR, -1);
		if (targetDay.equals(dayFmt.format(cal.getTime())))
			return "YESTERDAY";
		return targetDay;
	}

	private static boolean containsIgnoreCase(String haystack, String lowerNeedle)
	{
		return haystack != null && haystack.toLowerCase(Locale.US).contains(lowerNeedle);
	}
}
