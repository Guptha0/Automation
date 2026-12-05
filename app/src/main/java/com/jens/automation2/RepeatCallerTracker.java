// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Pure Java sliding-window call frequency tracker for Repeat-Caller Escalation.
 */
public class RepeatCallerTracker
{
	private final Map<String, Deque<Long>> history = new HashMap<>();

	public static String canonicalKey(String callerNumber)
	{
		String norm = RuleEngine.normalizeNumber(callerNumber);
		String digitsOnly = norm.replaceAll("[^0-9]", "");
		if (digitsOnly.length() >= 10)
			return digitsOnly.substring(digitsOnly.length() - 10);
		return norm;
	}

	public synchronized int recordCallAndCount(String callerNumber, int windowMinutes, long nowMs)
	{
		String key = canonicalKey(callerNumber);
		if (key.isEmpty())
			return 1;

		long windowMs = Math.max(1, windowMinutes) * 60_000L;
		Deque<Long> timestamps = history.get(key);
		if (timestamps == null)
		{
			timestamps = new ArrayDeque<>();
			history.put(key, timestamps);
		}

		pruneOld(timestamps, nowMs - windowMs);
		timestamps.addLast(nowMs);

		// Bound map size against adversarial caller spam
		if (history.size() > 256)
			evictExpiredKeys(nowMs - windowMs);

		return timestamps.size();
	}

	public synchronized int peekCount(String callerNumber, int windowMinutes, long nowMs)
	{
		String key = canonicalKey(callerNumber);
		if (key.isEmpty())
			return 0;
		Deque<Long> timestamps = history.get(key);
		if (timestamps == null)
			return 0;
		pruneOld(timestamps, nowMs - Math.max(1, windowMinutes) * 60_000L);
		return timestamps.size();
	}

	public synchronized void clear()
	{
		history.clear();
	}

	private void pruneOld(Deque<Long> q, long cutoffMs)
	{
		while (!q.isEmpty() && q.peekFirst() < cutoffMs)
			q.removeFirst();
	}

	private void evictExpiredKeys(long cutoffMs)
	{
		Iterator<Map.Entry<String, Deque<Long>>> it = history.entrySet().iterator();
		while (it.hasNext())
		{
			Map.Entry<String, Deque<Long>> e = it.next();
			pruneOld(e.getValue(), cutoffMs);
			if (e.getValue().isEmpty())
				it.remove();
		}
	}
}
