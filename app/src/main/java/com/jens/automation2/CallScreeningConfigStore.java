// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.preference.PreferenceManager;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Persistent configuration and runtime input builder for the Smart Call Screening RuleEngine.
 */
public final class CallScreeningConfigStore
{
	private static final String KEY_ALLOWLIST = "cs_allowlist";
	private static final String KEY_BLOCKLIST = "cs_blocklist";
	private static final String KEY_SPAM_PATTERNS = "cs_spam_patterns";
	private static final String KEY_UNKNOWN_ONLY = "cs_unknown_only";
	private static final String KEY_SCHEDULE_ENABLED = "cs_schedule_enabled";
	private static final String KEY_SCHEDULE_DAYS_MASK = "cs_schedule_days_mask";
	private static final String KEY_SCHEDULE_START_MIN = "cs_schedule_start_min";
	private static final String KEY_SCHEDULE_END_MIN = "cs_schedule_end_min";
	private static final String KEY_CALENDAR_BUSY_ONLY = "cs_calendar_busy_only";
	private static final String KEY_DND_AWARE = "cs_dnd_aware";
	private static final String KEY_REPEAT_ENABLED = "cs_repeat_enabled";
	private static final String KEY_REPEAT_THRESHOLD = "cs_repeat_threshold";
	private static final String KEY_REPEAT_WINDOW_MIN = "cs_repeat_window_min";
	private static final String KEY_REJECT_ON_SPOOF = "cs_reject_on_spoof";
	private static final String KEY_DAILY_CAP = "cs_daily_cap";
	private static final String KEY_PANIC_DISABLED = "cs_panic_disabled";
	private static final String KEY_DAILY_COUNT_DATE = "cs_daily_count_date";
	private static final String KEY_DAILY_COUNT = "cs_daily_count";
	private static final String KEY_AI_LANGUAGE = "cs_ai_language";
	private static final String KEY_AI_PERSONA = "cs_ai_persona";
	private static final String KEY_AI_GREETING = "cs_ai_greeting";
	private static final String KEY_AI_VOICE_SPEED = "cs_ai_voice_speed";
	private static final String KEY_AUTO_SMS_ENABLED = "cs_auto_sms_enabled";
	private static final String KEY_AUTO_SMS_OUTCOMES = "cs_auto_sms_outcomes";
	private static final String KEY_AUTO_SMS_TEMPLATE = "cs_auto_sms_template";
	private static final String KEY_LAST_BRIDGE_VERSION = "cs_last_bridge_version";
	private static final String KEY_WATCHDOG_NOTIFIED = "cs_watchdog_offline_notified";
	private static final String KEY_FLAG_SECURE_ENABLED = "cs_flag_secure_enabled";
	private static final String KEY_APP_LOCK_ENABLED = "cs_app_lock_enabled";
	private static final String KEY_APP_LOCK_TIMEOUT_SEC = "cs_app_lock_timeout_sec";
	private static final String KEY_LEGACY_TERMUX_MIGRATED_V1 = "cs_legacy_termux_path_migrated_v1";

	private static final RepeatCallerTracker REPEAT_TRACKER = new RepeatCallerTracker();

	private CallScreeningConfigStore() {}

	private static SharedPreferences prefs(Context ctx)
	{
		return PreferenceManager.getDefaultSharedPreferences(ctx.getApplicationContext());
	}

	public static List<String> parseMultilineList(String raw)
	{
		List<String> list = new ArrayList<>();
		if (raw == null) return list;
		for (String line : raw.split("\\r?\\n"))
		{
			String trimmed = line.trim();
			if (!trimmed.isEmpty() && !trimmed.startsWith("#"))
				list.add(trimmed);
		}
		return list;
	}

	public static String joinMultilineList(List<String> items)
	{
		if (items == null || items.isEmpty()) return "";
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < items.size(); i++)
		{
			if (i > 0) sb.append('\n');
			sb.append(items.get(i));
		}
		return sb.toString();
	}

	public static String getAllowlistRaw(Context ctx) { return prefs(ctx).getString(KEY_ALLOWLIST, ""); }
	public static void setAllowlistRaw(Context ctx, String raw) { prefs(ctx).edit().putString(KEY_ALLOWLIST, raw != null ? raw : "").apply(); }

	public static String getBlocklistRaw(Context ctx) { return prefs(ctx).getString(KEY_BLOCKLIST, ""); }
	public static void setBlocklistRaw(Context ctx, String raw) { prefs(ctx).edit().putString(KEY_BLOCKLIST, raw != null ? raw : "").apply(); }

	public static String getSpamPatternsRaw(Context ctx) { return prefs(ctx).getString(KEY_SPAM_PATTERNS, "+140*\n140*\n+91140*"); }
	public static void setSpamPatternsRaw(Context ctx, String raw) { prefs(ctx).edit().putString(KEY_SPAM_PATTERNS, raw != null ? raw : "").apply(); }

	public static boolean isUnknownOnly(Context ctx) { return prefs(ctx).getBoolean(KEY_UNKNOWN_ONLY, true); }
	public static void setUnknownOnly(Context ctx, boolean v) { prefs(ctx).edit().putBoolean(KEY_UNKNOWN_ONLY, v).apply(); }

	public static boolean isScheduleEnabled(Context ctx) { return prefs(ctx).getBoolean(KEY_SCHEDULE_ENABLED, false); }
	public static void setScheduleEnabled(Context ctx, boolean v) { prefs(ctx).edit().putBoolean(KEY_SCHEDULE_ENABLED, v).apply(); }

	public static int getAllowedDaysMask(Context ctx) { return prefs(ctx).getInt(KEY_SCHEDULE_DAYS_MASK, 0b1111111); }
	public static void setAllowedDaysMask(Context ctx, int mask) { prefs(ctx).edit().putInt(KEY_SCHEDULE_DAYS_MASK, mask).apply(); }

	public static int getStartMinute(Context ctx) { return prefs(ctx).getInt(KEY_SCHEDULE_START_MIN, 0); }
	public static void setStartMinute(Context ctx, int min) { prefs(ctx).edit().putInt(KEY_SCHEDULE_START_MIN, Math.max(0, Math.min(1439, min))).apply(); }

	public static int getEndMinute(Context ctx) { return prefs(ctx).getInt(KEY_SCHEDULE_END_MIN, 1439); }
	public static void setEndMinute(Context ctx, int min) { prefs(ctx).edit().putInt(KEY_SCHEDULE_END_MIN, Math.max(0, Math.min(1439, min))).apply(); }

	public static boolean isCalendarBusyOnly(Context ctx) { return prefs(ctx).getBoolean(KEY_CALENDAR_BUSY_ONLY, false); }
	public static void setCalendarBusyOnly(Context ctx, boolean v) { prefs(ctx).edit().putBoolean(KEY_CALENDAR_BUSY_ONLY, v).apply(); }

	public static boolean isDndAware(Context ctx) { return prefs(ctx).getBoolean(KEY_DND_AWARE, false); }
	public static void setDndAware(Context ctx, boolean v) { prefs(ctx).edit().putBoolean(KEY_DND_AWARE, v).apply(); }

	public static boolean isRepeatEscalationEnabled(Context ctx) { return prefs(ctx).getBoolean(KEY_REPEAT_ENABLED, true); }
	public static void setRepeatEscalationEnabled(Context ctx, boolean v) { prefs(ctx).edit().putBoolean(KEY_REPEAT_ENABLED, v).apply(); }

	public static int getRepeatThreshold(Context ctx) { return prefs(ctx).getInt(KEY_REPEAT_THRESHOLD, 2); }
	public static void setRepeatThreshold(Context ctx, int n) { prefs(ctx).edit().putInt(KEY_REPEAT_THRESHOLD, Math.max(1, n)).apply(); }

	public static int getRepeatWindowMinutes(Context ctx) { return prefs(ctx).getInt(KEY_REPEAT_WINDOW_MIN, 5); }
	public static void setRepeatWindowMinutes(Context ctx, int m) { prefs(ctx).edit().putInt(KEY_REPEAT_WINDOW_MIN, Math.max(1, m)).apply(); }

	public static boolean isRejectOnSpoof(Context ctx) { return prefs(ctx).getBoolean(KEY_REJECT_ON_SPOOF, false); }
	public static void setRejectOnSpoof(Context ctx, boolean v) { prefs(ctx).edit().putBoolean(KEY_REJECT_ON_SPOOF, v).apply(); }

	public static int getDailyCap(Context ctx) { return prefs(ctx).getInt(KEY_DAILY_CAP, 50); }
	public static void setDailyCap(Context ctx, int cap) { prefs(ctx).edit().putInt(KEY_DAILY_CAP, Math.max(0, cap)).apply(); }

	public static boolean isPanicDisabled(Context ctx) { return prefs(ctx).getBoolean(KEY_PANIC_DISABLED, false); }
	public static void setPanicDisabled(Context ctx, boolean disabled) { prefs(ctx).edit().putBoolean(KEY_PANIC_DISABLED, disabled).apply(); }

	public static String getAiLanguage(Context ctx) { return prefs(ctx).getString(KEY_AI_LANGUAGE, "en"); }
	public static void setAiLanguage(Context ctx, String lang) { prefs(ctx).edit().putString(KEY_AI_LANGUAGE, lang != null ? lang.trim() : "en").apply(); }

	public static String getAiPersonaName(Context ctx) { return prefs(ctx).getString(KEY_AI_PERSONA, "Aiden"); }
	public static void setAiPersonaName(Context ctx, String name) { prefs(ctx).edit().putString(KEY_AI_PERSONA, name != null ? name.trim() : "Aiden").apply(); }

	public static String getAiGreeting(Context ctx) { return prefs(ctx).getString(KEY_AI_GREETING, "Hello, this call is being answered by an automated assistant on behalf of the phone's owner."); }
	public static void setAiGreeting(Context ctx, String greeting) { prefs(ctx).edit().putString(KEY_AI_GREETING, greeting != null ? greeting.trim() : "").apply(); }

	public static float getAiVoiceSpeed(Context ctx) { return prefs(ctx).getFloat(KEY_AI_VOICE_SPEED, 1.0f); }
	public static void setAiVoiceSpeed(Context ctx, float speed) { prefs(ctx).edit().putFloat(KEY_AI_VOICE_SPEED, Math.max(0.5f, Math.min(2.0f, speed))).apply(); }

	public static boolean isAutoSmsEnabled(Context ctx) { return prefs(ctx).getBoolean(KEY_AUTO_SMS_ENABLED, false); }
	public static void setAutoSmsEnabled(Context ctx, boolean enabled) { prefs(ctx).edit().putBoolean(KEY_AUTO_SMS_ENABLED, enabled).apply(); }

	public static String getAutoSmsOutcomes(Context ctx) { return prefs(ctx).getString(KEY_AUTO_SMS_OUTCOMES, "delivery,sales,unknown"); }
	public static void setAutoSmsOutcomes(Context ctx, String csv) { prefs(ctx).edit().putString(KEY_AUTO_SMS_OUTCOMES, csv != null ? csv.trim() : "").apply(); }

	public static String getAutoSmsTemplate(Context ctx) { return prefs(ctx).getString(KEY_AUTO_SMS_TEMPLATE, "Hi, I missed your call while busy. My assistant noted: %summary%"); }
	public static void setAutoSmsTemplate(Context ctx, String tmpl) { prefs(ctx).edit().putString(KEY_AUTO_SMS_TEMPLATE, tmpl != null ? tmpl : "").apply(); }

	public static String getLastBridgeVersion(Context ctx) { return prefs(ctx).getString(KEY_LAST_BRIDGE_VERSION, ""); }
	public static void setLastBridgeVersion(Context ctx, String ver) { prefs(ctx).edit().putString(KEY_LAST_BRIDGE_VERSION, ver != null ? ver : "").apply(); }

	public static boolean isWatchdogOfflineNotified(Context ctx) { return prefs(ctx).getBoolean(KEY_WATCHDOG_NOTIFIED, false); }
	public static void setWatchdogOfflineNotified(Context ctx, boolean notified) { prefs(ctx).edit().putBoolean(KEY_WATCHDOG_NOTIFIED, notified).apply(); }

	public static boolean isFlagSecureEnabled(Context ctx) { return prefs(ctx).getBoolean(KEY_FLAG_SECURE_ENABLED, true); }
	public static void setFlagSecureEnabled(Context ctx, boolean enabled) { prefs(ctx).edit().putBoolean(KEY_FLAG_SECURE_ENABLED, enabled).apply(); }

	public static boolean isAppLockEnabled(Context ctx) { return prefs(ctx).getBoolean(KEY_APP_LOCK_ENABLED, false); }
	public static void setAppLockEnabled(Context ctx, boolean enabled) { prefs(ctx).edit().putBoolean(KEY_APP_LOCK_ENABLED, enabled).apply(); }

	public static int getAppLockTimeoutSeconds(Context ctx) { return prefs(ctx).getInt(KEY_APP_LOCK_TIMEOUT_SEC, 60); }
	public static void setAppLockTimeoutSeconds(Context ctx, int sec) { prefs(ctx).edit().putInt(KEY_APP_LOCK_TIMEOUT_SEC, Math.max(0, sec)).apply(); }

	public static boolean isLegacyTermuxPathMigrated(Context ctx) { return prefs(ctx).getBoolean(KEY_LEGACY_TERMUX_MIGRATED_V1, false); }
	public static void setLegacyTermuxPathMigrated(Context ctx, boolean done) { prefs(ctx).edit().putBoolean(KEY_LEGACY_TERMUX_MIGRATED_V1, done).apply(); }

	private static final String KEY_BRIDGE_TRUSTED = "cs_bridge_trusted";
	private static final String KEY_LAST_HANDSHAKE_MS = "cs_last_handshake_ms";
	private static final String KEY_BRIDGE_PORT = "cs_bridge_port";

	public static boolean isBridgeTrusted(Context ctx) { return ctx != null && prefs(ctx).getBoolean(KEY_BRIDGE_TRUSTED, false); }
	public static void setBridgeTrusted(Context ctx, boolean trusted) { if (ctx != null) prefs(ctx).edit().putBoolean(KEY_BRIDGE_TRUSTED, trusted).apply(); }

	public static long getLastHandshakeMs(Context ctx) { return ctx != null ? prefs(ctx).getLong(KEY_LAST_HANDSHAKE_MS, 0L) : 0L; }
	public static void setLastHandshakeMs(Context ctx, long ms) { if (ctx != null) prefs(ctx).edit().putLong(KEY_LAST_HANDSHAKE_MS, ms).apply(); }

	public static int getConfiguredOrAllocatedBridgePort(Context ctx)
	{
		if (ctx == null)
			return 5001;
		int port = prefs(ctx).getInt(KEY_BRIDGE_PORT, 0);
		if (port >= 1024 && port <= 65535)
			return port;
		int allocated = allocateRandomHighPort();
		setConfiguredBridgePort(ctx, allocated);
		return allocated;
	}

	public static void setConfiguredBridgePort(Context ctx, int port)
	{
		if (ctx != null && port >= 1024 && port <= 65535)
			prefs(ctx).edit().putInt(KEY_BRIDGE_PORT, port).apply();
	}

	public static int allocateRandomHighPort()
	{
		return 49152 + new java.security.SecureRandom().nextInt(15848);
	}

	public static void addNumberToAllowlist(Context ctx, String number)
	{
		String clean = RuleEngine.normalizeNumber(number);
		if (clean.isEmpty()) return;
		List<String> list = parseMultilineList(getAllowlistRaw(ctx));
		if (!list.contains(clean))
		{
			list.add(clean);
			setAllowlistRaw(ctx, joinMultilineList(list));
		}
	}

	public static void addNumberToBlocklist(Context ctx, String number)
	{
		String clean = RuleEngine.normalizeNumber(number);
		if (clean.isEmpty()) return;
		List<String> list = parseMultilineList(getBlocklistRaw(ctx));
		if (!list.contains(clean))
		{
			list.add(clean);
			setBlocklistRaw(ctx, joinMultilineList(list));
		}
	}

	public static void removeNumberFromBlocklist(Context ctx, String number)
	{
		String clean = RuleEngine.normalizeNumber(number);
		if (clean.isEmpty()) return;
		List<String> list = parseMultilineList(getBlocklistRaw(ctx));
		if (list.remove(clean))
			setBlocklistRaw(ctx, joinMultilineList(list));
	}

	public static int importSpamFileStream(Context ctx, InputStream is) throws Exception
	{
		List<String> imported = parseMultilineList(getSpamPatternsRaw(ctx));
		int added = 0;
		try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8)))
		{
			String line;
			while ((line = br.readLine()) != null && imported.size() < 2000)
			{
				String trimmed = line.trim();
				if (!trimmed.isEmpty() && !trimmed.startsWith("#") && !imported.contains(trimmed))
				{
					imported.add(trimmed);
					added++;
				}
			}
		}
		setSpamPatternsRaw(ctx, joinMultilineList(imported));
		return added;
	}

	public static int getDailyScreenedCount(Context ctx)
	{
		String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
		SharedPreferences p = prefs(ctx);
		if (!today.equals(p.getString(KEY_DAILY_COUNT_DATE, "")))
			return 0;
		return p.getInt(KEY_DAILY_COUNT, 0);
	}

	public static void incrementDailyScreenedCount(Context ctx)
	{
		String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
		SharedPreferences p = prefs(ctx);
		int count = today.equals(p.getString(KEY_DAILY_COUNT_DATE, "")) ? p.getInt(KEY_DAILY_COUNT, 0) : 0;
		p.edit().putString(KEY_DAILY_COUNT_DATE, today).putInt(KEY_DAILY_COUNT, count + 1).apply();
	}

	public static int recordIncomingForRepeatTracking(Context ctx, String callerNumber)
	{
		return REPEAT_TRACKER.recordCallAndCount(callerNumber, getRepeatWindowMinutes(ctx), System.currentTimeMillis());
	}

	public static int peekIncomingRepeatCount(Context ctx, String callerNumber)
	{
		return REPEAT_TRACKER.peekCount(callerNumber, getRepeatWindowMinutes(ctx), System.currentTimeMillis());
	}

	public static boolean isDeviceInDnd(Context ctx)
	{
		if (ctx == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.M)
			return false;
		try
		{
			NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
			if (nm != null)
			{
				int filter = nm.getCurrentInterruptionFilter();
				return filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY
						|| filter == NotificationManager.INTERRUPTION_FILTER_ALARMS
						|| filter == NotificationManager.INTERRUPTION_FILTER_NONE;
			}
		}
		catch (Exception ignored) {}
		return false;
	}

	public static RuleEngine.ScreeningInput buildInput(
			Context ctx,
			String callerNumber,
			boolean inContacts,
			RuleEngine.VerificationStatus verificationStatus,
			int repeatCountInWindow,
			boolean bridgeReachable,
			boolean bridgeScreeningEnabled)
	{
		RuleEngine.ScreeningInput in = new RuleEngine.ScreeningInput();
		in.callerNumber = callerNumber != null ? callerNumber : "";
		in.inContacts = inContacts;
		in.verificationStatus = verificationStatus != null ? verificationStatus : RuleEngine.VerificationStatus.NOT_VERIFIED;

		in.panicDisabled = isPanicDisabled(ctx);
		in.consentAccepted = Settings.callScreeningConsentAccepted;
		in.bridgeReachable = bridgeReachable;
		in.bridgeScreeningEnabled = bridgeScreeningEnabled;

		in.unknownOnlyMode = isUnknownOnly(ctx);
		in.allowlist.addAll(parseMultilineList(getAllowlistRaw(ctx)));
		in.blocklist.addAll(parseMultilineList(getBlocklistRaw(ctx)));
		in.spamPatterns.addAll(parseMultilineList(getSpamPatternsRaw(ctx)));

		in.scheduleEnabled = isScheduleEnabled(ctx);
		in.allowedDaysMask = getAllowedDaysMask(ctx);
		in.startMinuteOfDay = getStartMinute(ctx);
		in.endMinuteOfDay = getEndMinute(ctx);
		Calendar cal = Calendar.getInstance();
		in.currentDayOfWeek0to6 = cal.get(Calendar.DAY_OF_WEEK) - 1; // 0=Sunday..6=Saturday
		in.currentMinuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);

		in.onlyWhenCalendarBusy = isCalendarBusyOnly(ctx);
		in.calendarBusyNow = in.onlyWhenCalendarBusy && CalendarHelper.isUserBusyNow(ctx);

		in.dndAwareOnlyScreenInDnd = isDndAware(ctx);
		in.dndActiveNow = in.dndAwareOnlyScreenInDnd && isDeviceInDnd(ctx);

		in.repeatCallerEscalationEnabled = isRepeatEscalationEnabled(ctx);
		in.repeatCallCountInWindow = repeatCountInWindow;
		in.repeatCallerThreshold = getRepeatThreshold(ctx);
		in.repeatWindowMinutes = getRepeatWindowMinutes(ctx);

		in.rejectOnSpoofFailed = isRejectOnSpoof(ctx);
		in.dailyCap = getDailyCap(ctx);
		in.callsScreenedToday = getDailyScreenedCount(ctx);
		in.activeSessionCount = CallScreeningManager.isSessionActive() ? 1 : 0;

		return in;
	}
}
