// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Persistent SQLite store for AI Call Screening execution events with field-level
 * Keystore AES-256-GCM encryption for caller numbers and sensitive details.
 */
public class CallScreeningLogDb extends SQLiteOpenHelper
{
	public static final String DATABASE_NAME = "call_screening_log.db";
	public static final int DATABASE_VERSION = 4;
	private static final String TABLE_LOGS = "screening_logs";
	private static final String TABLE_TRACES = "execution_traces";

	public static final String ACTION_LOG_UPDATED = BuildConfig.APPLICATION_ID + ".CALL_SCREENING_LOG_UPDATED";

	public static final String OUTCOME_ANSWERED_SCREENED = "Answered & Screened";
	public static final String OUTCOME_SKIPPED_TOGGLE_OFF = "Skipped - Toggle OFF";
	public static final String OUTCOME_SKIPPED_BRIDGE_OFFLINE = "Skipped - Bridge Offline";
	public static final String OUTCOME_SKIPPED_SAVED_CONTACT = "Skipped - Saved Contact";
	public static final String OUTCOME_RING_THROUGH = "Ring Through";
	public static final String OUTCOME_REJECTED = "Rejected";
	public static final String OUTCOME_FAILED = "Failed";

	public static final String CONTACT_SAVED = "Saved";
	public static final String CONTACT_UNKNOWN = "Unknown";

	private static CallScreeningLogDb instance;

	public static synchronized CallScreeningLogDb getInstance(Context context)
	{
		if (instance == null)
			instance = new CallScreeningLogDb(context.getApplicationContext());
		return instance;
	}

	/** Package/test hook to instantiate on a custom database name/in-memory context. */
	public static CallScreeningLogDb createForTest(Context context, String dbName)
	{
		return new CallScreeningLogDb(context, dbName);
	}

	private CallScreeningLogDb(Context context)
	{
		this(context, DATABASE_NAME);
	}

	private CallScreeningLogDb(Context context, String dbName)
	{
		super(context, dbName, null, DATABASE_VERSION);
	}

	@Override
	public void onConfigure(SQLiteDatabase db)
	{
		super.onConfigure(db);
		try { db.execSQL("PRAGMA secure_delete = ON;"); }
		catch (Exception ignored) {}
	}

	@Override
	public void onCreate(SQLiteDatabase db)
	{
		db.execSQL(
			"CREATE TABLE " + TABLE_LOGS + " (" +
			"id INTEGER PRIMARY KEY AUTOINCREMENT, " +
			"timestamp INTEGER NOT NULL, " +
			"caller_number TEXT, " +
			"contact_status TEXT, " +
			"bridge_state TEXT, " +
			"outcome TEXT NOT NULL, " +
			"details TEXT, " +
			"encrypted INTEGER DEFAULT 0, " +
			"intent TEXT, " +
			"urgency INTEGER DEFAULT 0, " +
			"summary TEXT, " +
			"transcript TEXT)"
		);
		db.execSQL(getCreateTracesSql());
	}

	private static String getCreateTracesSql()
	{
		return "CREATE TABLE IF NOT EXISTS " + TABLE_TRACES + " (" +
				"id INTEGER PRIMARY KEY AUTOINCREMENT, " +
				"log_id INTEGER DEFAULT 0, " +
				"rule_name TEXT, " +
				"timestamp INTEGER NOT NULL, " +
				"action_type TEXT, " +
				"status TEXT, " +
				"duration_ms INTEGER DEFAULT 0, " +
				"summary TEXT, " +
				"encrypted INTEGER DEFAULT 0)";
	}

	@Override
	public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion)
	{
		// Non-destructive migrations preserving all historical rows cleanly.
		for (String sql : getMigrationStatements(oldVersion))
		{
			try { db.execSQL(sql); }
			catch (Exception ignored) {}
		}
	}

	public static List<String> getMigrationStatements(int oldVersion)
	{
		List<String> stmts = new ArrayList<>();
		if (oldVersion < 2)
			stmts.add("ALTER TABLE " + TABLE_LOGS + " ADD COLUMN encrypted INTEGER DEFAULT 0");
		if (oldVersion < 3)
		{
			stmts.add("ALTER TABLE " + TABLE_LOGS + " ADD COLUMN intent TEXT");
			stmts.add("ALTER TABLE " + TABLE_LOGS + " ADD COLUMN urgency INTEGER DEFAULT 0");
			stmts.add("ALTER TABLE " + TABLE_LOGS + " ADD COLUMN summary TEXT");
			stmts.add("ALTER TABLE " + TABLE_LOGS + " ADD COLUMN transcript TEXT");
		}
		if (oldVersion < 4)
		{
			stmts.add(getCreateTracesSql());
		}
		return stmts;
	}

	public static boolean isTimestampExpired(long timestampMs, int retentionDays, long nowMs)
	{
		if (retentionDays <= 0)
			return false;
		long cutoffMs = nowMs - (retentionDays * 86400_000L);
		return timestampMs < cutoffMs;
	}

	public static class LogEntry
	{
		public long id;
		public long timestamp;
		public String callerNumber;
		public String contactStatus;
		public String bridgeState;
		public String outcome;
		public String details;
		public boolean encrypted;
		public String intent;
		public int urgency;
		public String summary;
		public String transcript;

		public String getFormattedTimestamp()
		{
			SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
			return sdf.format(new Date(timestamp));
		}

		public JSONObject toJson()
		{
			JSONObject obj = new JSONObject();
			try
			{
				obj.put("id", id);
				obj.put("timestamp", timestamp);
				obj.put("formatted_time", getFormattedTimestamp());
				obj.put("caller_number", callerNumber != null ? callerNumber : "");
				obj.put("contact_status", contactStatus != null ? contactStatus : "");
				obj.put("bridge_state", bridgeState != null ? bridgeState : "");
				obj.put("outcome", outcome != null ? outcome : "");
				obj.put("details", details != null ? details : "");
				obj.put("intent", intent != null ? intent : "");
				obj.put("urgency", urgency);
				obj.put("summary", summary != null ? summary : "");
				obj.put("transcript", transcript != null ? transcript : "");
			}
			catch (Exception ignored) {}
			return obj;
		}
	}

	public synchronized long insertLog(Context context, String callerNumber, String contactStatus, String bridgeState, String outcome, String details)
	{
		return insertLogAtTimestamp(context, System.currentTimeMillis(), callerNumber, contactStatus, bridgeState, outcome, details);
	}

	public synchronized long insertLogAtTimestamp(Context context, long timestampMs, String callerNumber, String contactStatus, String bridgeState, String outcome, String details)
	{
		return insertFullLogAtTimestamp(context, timestampMs, callerNumber, contactStatus, bridgeState, outcome, details, "", 0, "", "");
	}

	private static String encryptSensitiveField(String value)
	{
		if (value == null)
			return "";
		if (HardeningMode.current().isHybridLogEncryptionRequired())
			return HybridLogCrypto.encryptField(value);
		return LogCryptoHelper.encryptField(value);
	}

	private static String decryptSensitiveField(String value)
	{
		if (value == null)
			return null;
		return HybridLogCrypto.decryptField(value);
	}

	public synchronized long insertFullLogAtTimestamp(
			Context context,
			long timestampMs,
			String callerNumber,
			String contactStatus,
			String bridgeState,
			String outcome,
			String details,
			String intent,
			int urgency,
			String summary,
			String transcript)
	{
		long rowId = -1;
		try
		{
			String normalizedNum = (callerNumber == null || callerNumber.trim().isEmpty()) ? "Private / Unknown" : callerNumber.trim();
			String rawDetails = details != null ? details : "";
			String encNum = encryptSensitiveField(normalizedNum);
			String encDetails = encryptSensitiveField(rawDetails);
			String encSummary = (summary != null && !summary.isEmpty()) ? encryptSensitiveField(summary) : "";
			String encTranscript = (transcript != null && !transcript.isEmpty()) ? encryptSensitiveField(transcript) : "";
			boolean isEnc = (encNum != null && (encNum.startsWith(LogCryptoHelper.ENC_PREFIX) || encNum.startsWith(HybridLogCrypto.PREFIX_HYB1)));

			SQLiteDatabase db = getWritableDatabase();
			ContentValues values = new ContentValues();
			values.put("timestamp", timestampMs);
			values.put("caller_number", encNum);
			values.put("contact_status", contactStatus != null ? contactStatus : CONTACT_UNKNOWN);
			values.put("bridge_state", bridgeState != null ? bridgeState : "Unknown");
			values.put("outcome", outcome != null ? outcome : OUTCOME_FAILED);
			values.put("details", encDetails);
			values.put("encrypted", isEnc ? 1 : 0);
			values.put("intent", intent != null ? intent : "");
			values.put("urgency", urgency);
			values.put("summary", encSummary);
			values.put("transcript", encTranscript);
			rowId = db.insert(TABLE_LOGS, null, values);
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "CallScreeningLogDb", "Failed inserting log: " + Log.getStackTraceString(e), 2);
		}

		if (context != null)
		{
			Intent updateIntent = new Intent(ACTION_LOG_UPDATED);
			updateIntent.setPackage(context.getPackageName());
			context.sendBroadcast(updateIntent);
		}
		return rowId;
	}

	public synchronized void updateSessionOutcome(Context context, long rowId, String outcome, String details, String intent, int urgency, String summary, String transcript)
	{
		if (rowId <= 0) return;
		try
		{
			ContentValues values = new ContentValues();
			if (outcome != null) values.put("outcome", outcome);
			if (details != null) values.put("details", encryptSensitiveField(details));
			if (intent != null) values.put("intent", intent);
			values.put("urgency", urgency);
			if (summary != null) values.put("summary", summary.isEmpty() ? "" : encryptSensitiveField(summary));
			if (transcript != null) values.put("transcript", transcript.isEmpty() ? "" : encryptSensitiveField(transcript));
			getWritableDatabase().update(TABLE_LOGS, values, "id = ?", new String[]{String.valueOf(rowId)});
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "CallScreeningLogDb", "Failed updating session row: " + Log.getStackTraceString(e), 2);
		}
		if (context != null)
		{
			Intent updateIntent = new Intent(ACTION_LOG_UPDATED);
			updateIntent.setPackage(context.getPackageName());
			context.sendBroadcast(updateIntent);
		}
	}

	public synchronized List<LogEntry> getAllLogs(int limit)
	{
		List<LogEntry> entries = new ArrayList<>();
		String query = "SELECT id, timestamp, caller_number, contact_status, bridge_state, outcome, details, encrypted, intent, urgency, summary, transcript FROM " +
				TABLE_LOGS + " ORDER BY timestamp DESC, id DESC" + (limit > 0 ? " LIMIT " + limit : "");
		try (Cursor cursor = getReadableDatabase().rawQuery(query, null))
		{
			while (cursor.moveToNext())
			{
				entries.add(readCursorRow(cursor));
			}
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "CallScreeningLogDb", "Failed reading logs: " + Log.getStackTraceString(e), 2);
		}
		return entries;
	}

	public synchronized LogEntry getLogById(long id)
	{
		if (id <= 0) return null;
		String query = "SELECT id, timestamp, caller_number, contact_status, bridge_state, outcome, details, encrypted, intent, urgency, summary, transcript FROM " +
				TABLE_LOGS + " WHERE id = ? LIMIT 1";
		try (Cursor cursor = getReadableDatabase().rawQuery(query, new String[]{String.valueOf(id)}))
		{
			if (cursor.moveToFirst())
				return readCursorRow(cursor);
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "CallScreeningLogDb", "Failed reading log by id: " + Log.getStackTraceString(e), 2);
		}
		return null;
	}

	private LogEntry readCursorRow(Cursor cursor)
	{
		LogEntry entry = new LogEntry();
		entry.id = cursor.getLong(0);
		entry.timestamp = cursor.getLong(1);
		entry.callerNumber = decryptSensitiveField(cursor.getString(2));
		entry.contactStatus = cursor.getString(3);
		entry.bridgeState = cursor.getString(4);
		entry.outcome = cursor.getString(5);
		entry.details = decryptSensitiveField(cursor.getString(6));
		entry.encrypted = cursor.getInt(7) == 1;
		entry.intent = cursor.isNull(8) ? "" : cursor.getString(8);
		entry.urgency = cursor.isNull(9) ? 0 : cursor.getInt(9);
		entry.summary = cursor.isNull(10) ? "" : decryptSensitiveField(cursor.getString(10));
		entry.transcript = cursor.isNull(11) ? "" : decryptSensitiveField(cursor.getString(11));
		return entry;
	}

	public static class TraceEntry
	{
		public long id;
		public long logId;
		public String ruleName;
		public long timestamp;
		public String actionType;
		public String status;
		public long durationMs;
		public String summary;
		public boolean encrypted;
	}

	public synchronized long insertExecutionTrace(
			long logId,
			String ruleName,
			long timestampMs,
			String actionType,
			String status,
			long durationMs,
			String summary)
	{
		try
		{
			String encSummary = (summary != null && !summary.isEmpty()) ? encryptSensitiveField(summary) : "";
			boolean isEnc = encSummary != null && (encSummary.startsWith(LogCryptoHelper.ENC_PREFIX) || encSummary.startsWith(HybridLogCrypto.PREFIX_HYB1));
			ContentValues cv = new ContentValues();
			cv.put("log_id", logId);
			cv.put("rule_name", ruleName != null ? ruleName : "");
			cv.put("timestamp", timestampMs);
			cv.put("action_type", actionType != null ? actionType : "");
			cv.put("status", status != null ? status : "");
			cv.put("duration_ms", durationMs);
			cv.put("summary", encSummary);
			cv.put("encrypted", isEnc ? 1 : 0);
			return getWritableDatabase().insert(TABLE_TRACES, null, cv);
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "CallScreeningLogDb", "Failed inserting trace: " + Log.getStackTraceString(e), 2);
			return -1;
		}
	}

	public synchronized List<TraceEntry> getExecutionTraces(long logId, int limit)
	{
		List<TraceEntry> out = new ArrayList<>();
		String selection = logId > 0 ? " WHERE log_id = ?" : "";
		String[] args = logId > 0 ? new String[]{String.valueOf(logId)} : null;
		String sql = "SELECT id, log_id, rule_name, timestamp, action_type, status, duration_ms, summary, encrypted FROM "
				+ TABLE_TRACES + selection + " ORDER BY timestamp DESC, id DESC" + (limit > 0 ? " LIMIT " + limit : "");
		try (Cursor c = getReadableDatabase().rawQuery(sql, args))
		{
			while (c.moveToNext())
			{
				TraceEntry te = new TraceEntry();
				te.id = c.getLong(0);
				te.logId = c.getLong(1);
				te.ruleName = c.getString(2);
				te.timestamp = c.getLong(3);
				te.actionType = c.getString(4);
				te.status = c.getString(5);
				te.durationMs = c.getLong(6);
				te.summary = c.isNull(7) ? "" : decryptSensitiveField(c.getString(7));
				te.encrypted = c.getInt(8) == 1;
				out.add(te);
			}
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "CallScreeningLogDb", "Failed reading traces: " + Log.getStackTraceString(e), 2);
		}
		return out;
	}

	public synchronized int purgeOlderThanDays(Context context, int retentionDays, long nowMs)
	{
		if (retentionDays <= 0)
			return 0;
		long cutoffMs = nowMs - (retentionDays * 86400_000L);
		int deleted = 0;
		try
		{
			SQLiteDatabase db = getWritableDatabase();
			deleted = db.delete(TABLE_LOGS, "timestamp < ?", new String[]{String.valueOf(cutoffMs)});
			int tracesDeleted = db.delete(TABLE_TRACES, "timestamp < ?", new String[]{String.valueOf(cutoffMs)});
			if (deleted > 0 || tracesDeleted > 0)
			{
				try { db.execSQL("VACUUM"); } catch (Exception ignored) {}
			}
			if (deleted > 0 && context != null)
			{
				Intent updateIntent = new Intent(ACTION_LOG_UPDATED);
				updateIntent.setPackage(context.getPackageName());
				context.sendBroadcast(updateIntent);
			}
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "CallScreeningLogDb", "Retention purge failed: " + Log.getStackTraceString(e), 2);
		}
		return deleted;
	}

	public synchronized void clearLogs(Context context)
	{
		try
		{
			SQLiteDatabase db = getWritableDatabase();
			db.delete(TABLE_LOGS, null, null);
			db.delete(TABLE_TRACES, null, null);
			try { db.execSQL("VACUUM"); } catch (Exception ignored) {}
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "CallScreeningLogDb", "Failed clearing logs: " + Log.getStackTraceString(e), 2);
		}
		if (context != null)
		{
			Intent updateIntent = new Intent(ACTION_LOG_UPDATED);
			updateIntent.setPackage(context.getPackageName());
			context.sendBroadcast(updateIntent);
		}
	}

	public synchronized String exportAsJson(int limit)
	{
		return exportAsJson(limit, HardeningMode.current().shouldRedactNumbersInUi());
	}

	public synchronized String exportAsJson(int limit, boolean redactNumbers)
	{
		JSONArray array = new JSONArray();
		for (LogEntry entry : getAllLogs(limit))
		{
			JSONObject obj = entry.toJson();
			if (redactNumbers)
			{
				try { obj.put("caller_number", Miscellaneous.maskPhoneSafe(entry.callerNumber)); }
				catch (Exception ignored) {}
			}
			array.put(obj);
		}
		return array.toString();
	}

	public synchronized String exportAsCsv(int limit)
	{
		return exportAsCsv(limit, HardeningMode.current().shouldRedactNumbersInUi());
	}

	public synchronized String exportAsCsv(int limit, boolean redactNumbers)
	{
		StringBuilder sb = new StringBuilder();
		sb.append("id,timestamp,formatted_time,caller_number,contact_status,bridge_state,outcome,intent,urgency,summary,details\n");
		for (LogEntry e : getAllLogs(limit))
		{
			String callerCol = redactNumbers ? Miscellaneous.maskPhoneSafe(e.callerNumber) : e.callerNumber;
			sb.append(e.id).append(',')
					.append(e.timestamp).append(',')
					.append(csvEscape(e.getFormattedTimestamp())).append(',')
					.append(csvEscape(callerCol)).append(',')
					.append(csvEscape(e.contactStatus)).append(',')
					.append(csvEscape(e.bridgeState)).append(',')
					.append(csvEscape(e.outcome)).append(',')
					.append(csvEscape(e.intent)).append(',')
					.append(e.urgency).append(',')
					.append(csvEscape(e.summary)).append(',')
					.append(csvEscape(e.details)).append('\n');
		}
		return sb.toString();
	}

	public static class DashboardStats
	{
		public int screenedToday;
		public int screenedWeek;
		public int spamBlocked;
		public int estimatedMinutesSaved;
		public final List<LogEntry> recentCalls = new ArrayList<>();
	}

	public synchronized DashboardStats getDashboardStats(long nowMs)
	{
		return computeDashboardStats(getAllLogs(200), nowMs);
	}

	public static DashboardStats computeDashboardStats(List<LogEntry> entries, long nowMs)
	{
		DashboardStats stats = new DashboardStats();
		if (entries == null)
			return stats;
		long dayAgo = nowMs - 86400_000L;
		long weekAgo = nowMs - (7L * 86400_000L);
		for (LogEntry e : entries)
		{
			boolean isScreened = OUTCOME_ANSWERED_SCREENED.equals(e.outcome);
			boolean isBlocked = OUTCOME_REJECTED.equals(e.outcome) || "spam".equalsIgnoreCase(e.intent);
			if (isScreened)
			{
				if (e.timestamp >= dayAgo) stats.screenedToday++;
				if (e.timestamp >= weekAgo) stats.screenedWeek++;
			}
			if (isBlocked)
			{
				stats.spamBlocked++;
			}
			if (isScreened || isBlocked)
			{
				stats.estimatedMinutesSaved += 2;
			}
			if (stats.recentCalls.size() < 5)
				stats.recentCalls.add(e);
		}
		return stats;
	}

	private static String csvEscape(String value)
	{
		if (value == null)
			return "\"\"";
		String escaped = value.replace("\"", "\"\"").replace('\r', ' ').replace('\n', ' ');
		return "\"" + escaped + "\"";
	}
}
