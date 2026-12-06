// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Append-only, Keystore-encrypted Security Events store.
 * Records security-relevant anomalies, authentication failures, rule tampering,
 * and privilege state changes without logging caller numbers or tokens.
 */
public final class SecurityEventStore
{
	public enum Severity
	{
		INFO,
		WARN,
		HIGH
	}

	public static final class SecurityEvent
	{
		public final long timestampMs;
		public final Severity severity;
		public final String type;
		public final String detail;

		public SecurityEvent(long timestampMs, Severity severity, String type, String detail)
		{
			this.timestampMs = timestampMs;
			this.severity = severity != null ? severity : Severity.INFO;
			this.type = type != null ? type : "EVENT";
			this.detail = detail != null ? detail : "";
		}
	}

	public interface EventSink
	{
		void record(Severity severity, String type, String detail);
	}

	public static final String CHANNEL_SECURITY_EVENTS = BuildConfig.APPLICATION_ID + "_security_events";
	private static final String PREFS_FILE = "security_events_encrypted_v1";
	private static final String KEY_ENC_EVENTS = "enc_events_json";
	private static final int MAX_EVENTS = 250;
	private static final int ALERT_NOTIFICATION_ID = 4810;

	private static final List<SecurityEvent> IN_MEMORY_FALLBACK = Collections.synchronizedList(new ArrayList<>());

	private SecurityEventStore() {}

	public static synchronized void log(Context context, Severity severity, String type, String detail)
	{
		SecurityEvent ev = new SecurityEvent(System.currentTimeMillis(), severity, type, sanitizeDetail(detail));
		if (context == null)
		{
			IN_MEMORY_FALLBACK.add(0, ev);
			return;
		}
		try
		{
			Context appCtx = context.getApplicationContext();
			List<SecurityEvent> existing = loadEventsLocked(appCtx);
			existing.add(0, ev);
			while (existing.size() > MAX_EVENTS)
				existing.remove(existing.size() - 1);
			saveEventsLocked(appCtx, existing);

			if (severity == Severity.HIGH)
			{
				notifyHighSeverity(appCtx, ev);
			}
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("w", "SecurityEventStore", "Failed persisting security event: " + e.getMessage(), 2);
		}
	}

	public static synchronized List<SecurityEvent> getRecent(Context context, int limit)
	{
		if (context == null)
		{
			int cap = Math.min(limit, IN_MEMORY_FALLBACK.size());
			return new ArrayList<>(IN_MEMORY_FALLBACK.subList(0, cap));
		}
		List<SecurityEvent> all = loadEventsLocked(context.getApplicationContext());
		int cap = Math.min(Math.max(0, limit), all.size());
		return new ArrayList<>(all.subList(0, cap));
	}

	public static void clearInMemoryForTest()
	{
		IN_MEMORY_FALLBACK.clear();
	}

	private static String sanitizeDetail(String detail)
	{
		if (detail == null) return "";
		String s = detail.trim();
		if (s.length() > 240)
			s = s.substring(0, 240);
		return s;
	}

	private static List<SecurityEvent> loadEventsLocked(Context appCtx)
	{
		List<SecurityEvent> out = new ArrayList<>();
		SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
		String enc = prefs.getString(KEY_ENC_EVENTS, null);
		if (enc == null || enc.isEmpty())
			return out;
		String rawJson = LogCryptoHelper.decryptField(enc);
		if (rawJson == null || rawJson.isEmpty())
			return out;
		try
		{
			JSONArray arr = new JSONArray(rawJson);
			for (int i = 0; i < arr.length(); i++)
			{
				JSONObject o = arr.optJSONObject(i);
				if (o == null) continue;
				Severity sev = Severity.INFO;
				try { sev = Severity.valueOf(o.optString("s", "INFO")); } catch (Exception ignored) {}
				out.add(new SecurityEvent(
						o.optLong("t", 0L),
						sev,
						o.optString("y", "EVENT"),
						o.optString("d", "")));
			}
		}
		catch (Exception ignored) {}
		return out;
	}

	private static void saveEventsLocked(Context appCtx, List<SecurityEvent> list)
	{
		try
		{
			JSONArray arr = new JSONArray();
			for (SecurityEvent ev : list)
			{
				JSONObject o = new JSONObject();
				o.put("t", ev.timestampMs);
				o.put("s", ev.severity.name());
				o.put("y", ev.type);
				o.put("d", ev.detail);
				arr.put(o);
			}
			String enc = LogCryptoHelper.encryptField(arr.toString());
			appCtx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
					.edit()
					.putString(KEY_ENC_EVENTS, enc)
					.apply();
		}
		catch (Exception ignored) {}
	}

	private static void notifyHighSeverity(Context ctx, SecurityEvent ev)
	{
		try
		{
			NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
			if (nm == null)
				return;
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL_SECURITY_EVENTS) == null)
			{
				nm.createNotificationChannel(new NotificationChannel(
						CHANNEL_SECURITY_EVENTS,
						"Security Alerts",
						NotificationManager.IMPORTANCE_HIGH));
			}
			Intent i = new Intent(ctx, ActivitySecurityPosture.class);
			PendingIntent pi = PendingIntent.getActivity(ctx, ALERT_NOTIFICATION_ID, i,
					PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
			NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CHANNEL_SECURITY_EVENTS)
					.setSmallIcon(R.drawable.ic_ops_shield)
					.setContentTitle("Security Alert: " + ev.type)
					.setContentText(ev.detail)
					.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
					.setContentIntent(pi)
					.setAutoCancel(true);
			nm.notify(ALERT_NOTIFICATION_ID, b.build());
		}
		catch (Exception ignored) {}
	}
}
