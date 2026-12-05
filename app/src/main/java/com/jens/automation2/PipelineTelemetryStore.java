// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

/**
 * Lightweight telemetry store capturing the latest AI Call Screening pipeline stage states,
 * per-stage latencies (ms), and bridge check metrics for Mission Control.
 */
public final class PipelineTelemetryStore
{
	public static final String STAGE_INCOMING = "incoming";
	public static final String STAGE_RULE_ENGINE = "rule_engine";
	public static final String STAGE_BRIDGE = "bridge";
	public static final String STAGE_ANSWER = "answer";
	public static final String STAGE_AI_SESSION = "ai_session";
	public static final String STAGE_SUMMARY = "summary";

	public static final String STATE_NA = "NA";
	public static final String STATE_SUCCESS = "SUCCESS";
	public static final String STATE_SKIPPED = "SKIPPED";
	public static final String STATE_FAILED = "FAILED";

	private static final String PREF_PREFIX = "ops_pipe_";
	private static final String KEY_BRIDGE_LAST_CHECK_MS = "ops_bridge_last_check_ms";
	private static final String KEY_BRIDGE_LATENCY_MS = "ops_bridge_latency_ms";
	private static final String KEY_WATCHDOG_LAST_OK_MS = "ops_watchdog_last_ok_ms";
	private static final String KEY_LAST_PIPELINE_RUN_MS = "ops_pipe_last_run_ms";

	public static final class StageSnapshot
	{
		public final String stage;
		public final String state;
		public final long latencyMs;

		public StageSnapshot(String stage, String state, long latencyMs)
		{
			this.stage = stage;
			this.state = state != null ? state : STATE_NA;
			this.latencyMs = latencyMs;
		}
	}

	private PipelineTelemetryStore() {}

	private static SharedPreferences prefs(Context ctx)
	{
		return PreferenceManager.getDefaultSharedPreferences(ctx.getApplicationContext());
	}

	public static void recordStage(Context ctx, String stage, String state, long latencyMs)
	{
		if (ctx == null || stage == null) return;
		prefs(ctx).edit()
				.putString(PREF_PREFIX + stage + "_state", state != null ? state : STATE_NA)
				.putLong(PREF_PREFIX + stage + "_lat", latencyMs)
				.putLong(KEY_LAST_PIPELINE_RUN_MS, System.currentTimeMillis())
				.apply();
	}

	public static StageSnapshot getStage(Context ctx, String stage)
	{
		if (ctx == null || stage == null)
			return new StageSnapshot(stage, STATE_NA, -1L);
		SharedPreferences p = prefs(ctx);
		String st = p.getString(PREF_PREFIX + stage + "_state", STATE_NA);
		long lat = p.getLong(PREF_PREFIX + stage + "_lat", -1L);
		return new StageSnapshot(stage, st, lat);
	}

	public static void resetPipelineRun(Context ctx)
	{
		if (ctx == null) return;
		String[] stages = new String[]{
				STAGE_INCOMING, STAGE_RULE_ENGINE, STAGE_BRIDGE,
				STAGE_ANSWER, STAGE_AI_SESSION, STAGE_SUMMARY
		};
		SharedPreferences.Editor ed = prefs(ctx).edit();
		for (String s : stages)
		{
			ed.putString(PREF_PREFIX + s + "_state", STATE_NA);
			ed.putLong(PREF_PREFIX + s + "_lat", -1L);
		}
		ed.putLong(KEY_LAST_PIPELINE_RUN_MS, System.currentTimeMillis());
		ed.apply();
	}

	public static long getLastPipelineRunMs(Context ctx)
	{
		if (ctx == null) return 0L;
		return prefs(ctx).getLong(KEY_LAST_PIPELINE_RUN_MS, 0L);
	}

	public static void recordBridgeCheck(Context ctx, boolean ok, long latencyMs)
	{
		if (ctx == null) return;
		long now = System.currentTimeMillis();
		SharedPreferences.Editor ed = prefs(ctx).edit();
		ed.putLong(KEY_BRIDGE_LAST_CHECK_MS, now);
		ed.putLong(KEY_BRIDGE_LATENCY_MS, latencyMs);
		if (ok)
			ed.putLong(KEY_WATCHDOG_LAST_OK_MS, now);
		ed.apply();
	}

	public static long getLastBridgeCheckMs(Context ctx)
	{
		if (ctx == null) return 0L;
		return prefs(ctx).getLong(KEY_BRIDGE_LAST_CHECK_MS, 0L);
	}

	public static long getLastBridgeLatencyMs(Context ctx)
	{
		if (ctx == null) return -1L;
		return prefs(ctx).getLong(KEY_BRIDGE_LATENCY_MS, -1L);
	}

	public static long getLastWatchdogOkMs(Context ctx)
	{
		if (ctx == null) return 0L;
		return prefs(ctx).getLong(KEY_WATCHDOG_LAST_OK_MS, 0L);
	}

	public static String formatAgeShort(long timestampMs, long nowMs)
	{
		if (timestampMs <= 0L)
			return "never";
		long diffSec = Math.max(0L, (nowMs - timestampMs) / 1000L);
		if (diffSec < 60L)
			return diffSec + "s ago";
		long min = diffSec / 60L;
		if (min < 60L)
			return min + "m ago";
		long hrs = min / 60L;
		if (hrs < 48L)
			return hrs + "h ago";
		return (hrs / 24L) + "d ago";
	}
}
