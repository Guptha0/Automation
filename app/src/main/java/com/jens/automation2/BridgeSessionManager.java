// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.telephony.SmsManager;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.concurrent.Executors;

/**
 * Coordinates Bridge Protocol v2 AI call screening sessions:
 * POST /v2/sessions, GET /v2/sessions/{id} polling, POST handoff/end,
 * encrypted DB persistence, urgency alerts, actionable post-call notifications, and guarded auto-SMS.
 */
public final class BridgeSessionManager
{
	public static final String CHANNEL_SCREENING_ALERTS = BuildConfig.APPLICATION_ID + "_screening_alerts";
	public static final String CHANNEL_CALL_RESULTS = BuildConfig.APPLICATION_ID + "_call_results";
	private static volatile String activeSessionId = null;
	private static volatile String activeCallerNumber = "";
	private static volatile long activeLogRowId = -1;
	private static volatile boolean urgencyNotified = false;
	private static volatile SessionSnapshot latestSnapshot = null;

	private BridgeSessionManager() {}

	public static String getActiveSessionId() { return activeSessionId; }
	public static String getActiveCallerNumber() { return activeCallerNumber; }
	public static SessionSnapshot getLatestSnapshot() { return latestSnapshot; }

	public static void startSessionAsync(final Context context, final String callerNumber)
	{
		if (context == null) return;
		final Context appCtx = context.getApplicationContext();
		final String safeCaller = Miscellaneous.sanitizePhoneNumber(callerNumber);
		activeCallerNumber = safeCaller;
		urgencyNotified = false;
		latestSnapshot = null;

		Executors.newSingleThreadExecutor().execute(new Runnable()
		{
			@Override
			public void run()
			{
				String disclosure = Settings.callScreeningDisclosureEnabled
						? (Settings.callScreeningDisclosureText != null ? Settings.callScreeningDisclosureText : Settings.default_callScreeningDisclosureText)
						: "";
				int maxSec = CallScreeningManager.clampTimeoutSeconds(Settings.callScreeningFailsafeTimeoutSeconds);

				LocalBridgeAction.BridgeResponse resp = LocalBridgeAction.createSession(
						appCtx,
						safeCaller,
						CallScreeningConfigStore.getAiLanguage(appCtx),
						CallScreeningConfigStore.getAiGreeting(appCtx),
						disclosure,
						CallScreeningConfigStore.getAiPersonaName(appCtx),
						CallScreeningConfigStore.getAiVoiceSpeed(appCtx),
						maxSec
				);

				if (!resp.reachable)
				{
					Miscellaneous.logEvent("w", "BridgeSessionManager", "Failed to start /v2/sessions: " + resp.error, 2);
					return;
				}

				String sid = LocalBridgeAction.extractJsonKey(resp.body, "session_id");
				if (sid == null || sid.trim().isEmpty())
					return;

				activeSessionId = sid.trim();
				activeLogRowId = CallScreeningLogDb.getInstance(appCtx).insertFullLogAtTimestamp(
						appCtx,
						System.currentTimeMillis(),
						safeCaller,
						Miscellaneous.isNumberInContacts(appCtx, safeCaller) ? CallScreeningLogDb.CONTACT_SAVED : CallScreeningLogDb.CONTACT_UNKNOWN,
						"ON",
						CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED,
						"AI session " + activeSessionId + " active",
						"unknown",
						0,
						"",
						""
				);
			}
		});
	}

	public static class SessionSnapshot
	{
		public boolean ok;
		public String state = "unknown";
		public String intent = "unknown";
		public int urgency = 0;
		public String summary = "";
		public String formattedTranscript = "";
	}

	public static SessionSnapshot pollSessionOnce(Context context, String sessionId)
	{
		LocalBridgeAction.BridgeResponse resp = LocalBridgeAction.getSession(context, sessionId);
		if (!resp.reachable || resp.body == null)
			return new SessionSnapshot();

		SessionSnapshot snap = parseSessionSnapshotJson(resp.body);
		if (snap.ok)
		{
			if (!urgencyNotified && (snap.urgency >= 2 || "urgent".equalsIgnoreCase(snap.intent)))
			{
				urgencyNotified = true;
				postUrgencyHeadsUpNotification(context, activeCallerNumber, sessionId, snap);
			}

			if ("done".equalsIgnoreCase(snap.state) || "failed".equalsIgnoreCase(snap.state))
			{
				finalizeSession(context, sessionId, snap);
			}
		}
		return snap;
	}

	public static SessionSnapshot parseSessionSnapshotJson(String jsonBody)
	{
		SessionSnapshot snap = new SessionSnapshot();
		if (jsonBody == null || jsonBody.trim().isEmpty())
			return snap;

		try
		{
			Object parsed = new JSONTokener(jsonBody).nextValue();
			if (!(parsed instanceof JSONObject))
				return snap;
			JSONObject json = (JSONObject) parsed;
			snap.ok = true;
			snap.state = json.optString("state", "active");
			snap.intent = json.optString("intent", "unknown");
			snap.urgency = json.optInt("urgency", 0);
			snap.summary = json.optString("summary", "");

			JSONArray arr = json.optJSONArray("transcript");
			StringBuilder sb = new StringBuilder();
			if (arr != null)
			{
				for (int i = 0; i < arr.length(); i++)
				{
					JSONObject item = arr.optJSONObject(i);
					if (item == null) continue;
					String who = item.optString("who", "caller");
					String text = item.optString("text", "");
					String t = item.has("t") ? String.valueOf(item.opt("t")) : "";
					if (!t.isEmpty()) sb.append('[').append(t).append("s] ");
					sb.append(who).append(": ").append(text).append('\n');
				}
			}
			snap.formattedTranscript = sb.toString().trim();
			latestSnapshot = snap;
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("w", "BridgeSessionManager", "Parse error polling session: " + Log.getStackTraceString(e), 3);
		}
		return snap;
	}

	public static void finalizeSession(Context context, String sessionId, SessionSnapshot snap)
	{
		if (context == null || snap == null)
			return;
		latestSnapshot = snap;
		Context appCtx = context.getApplicationContext();
		String caller = activeCallerNumber;
		String finalOutcome = "failed".equalsIgnoreCase(snap.state)
				? CallScreeningLogDb.OUTCOME_FAILED
				: CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED;

		if (activeLogRowId > 0)
		{
			CallScreeningLogDb.getInstance(appCtx).updateSessionOutcome(
					appCtx,
					activeLogRowId,
					finalOutcome,
					"v2 session " + sessionId + " (" + snap.state + ")",
					snap.intent,
					snap.urgency,
					snap.summary,
					snap.formattedTranscript
			);
		}
		else
		{
			CallScreeningLogDb.getInstance(appCtx).insertFullLogAtTimestamp(
					appCtx,
					System.currentTimeMillis(),
					caller,
					Miscellaneous.isNumberInContacts(appCtx, caller) ? CallScreeningLogDb.CONTACT_SAVED : CallScreeningLogDb.CONTACT_UNKNOWN,
					"ON",
					finalOutcome,
					"v2 session " + sessionId + " (" + snap.state + ")",
					snap.intent,
					snap.urgency,
					snap.summary,
					snap.formattedTranscript
			);
		}

		postActionableSummaryNotification(appCtx, caller, snap);
		maybeSendAutoSms(appCtx, caller, snap);
		Trigger.notifyScreeningSessionFinished(appCtx, snap.intent, snap.urgency);

		if (sessionId != null && sessionId.equals(activeSessionId))
		{
			activeSessionId = null;
			activeLogRowId = -1;
		}
	}

	public static void handoffActiveSession(final Context context, final String sessionId)
	{
		if (context == null) return;
		final Context appCtx = context.getApplicationContext();
		CallScreeningManager.cancelFailsafeTimer();
		CallControlAction.restoreAudioRouting(appCtx); // Turn off speakerphone and keep call open

		if (sessionId != null && !sessionId.isEmpty())
		{
			Executors.newSingleThreadExecutor().execute(new Runnable()
			{
				@Override
				public void run()
				{
					LocalBridgeAction.handoffSession(appCtx, sessionId);
				}
			});
		}
	}

	public static void endActiveSession(final Context context, final String sessionId)
	{
		if (context == null) return;
		final Context appCtx = context.getApplicationContext();
		CallScreeningManager.cancelFailsafeTimer();

		if (sessionId != null && !sessionId.isEmpty())
		{
			Executors.newSingleThreadExecutor().execute(new Runnable()
			{
				@Override
				public void run()
				{
					LocalBridgeAction.endSession(appCtx, sessionId);
				}
			});
		}
		CallControlAction.endCall(appCtx);
	}

	private static void ensureAlertChannel(Context context)
	{
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
		{
			NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
			if (nm != null)
			{
				if (nm.getNotificationChannel(CHANNEL_SCREENING_ALERTS) == null)
				{
					nm.createNotificationChannel(new NotificationChannel(
							CHANNEL_SCREENING_ALERTS,
							"Urgent Call Screening Alerts",
							NotificationManager.IMPORTANCE_HIGH
					));
				}
				if (nm.getNotificationChannel(CHANNEL_CALL_RESULTS) == null)
				{
					nm.createNotificationChannel(new NotificationChannel(
							CHANNEL_CALL_RESULTS,
							"Call Screening Summaries",
							NotificationManager.IMPORTANCE_DEFAULT
					));
				}
			}
		}
	}

	private static void postUrgencyHeadsUpNotification(Context context, String caller, String sessionId, SessionSnapshot snap)
	{
		ensureAlertChannel(context);
		int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);

		Intent transcriptIntent = new Intent(context, ActivityLiveTranscript.class);
		transcriptIntent.putExtra(ActivityLiveTranscript.EXTRA_SESSION_ID, sessionId);
		transcriptIntent.putExtra(ActivityLiveTranscript.EXTRA_CALLER, caller);
		PendingIntent pi = PendingIntent.getActivity(context, 4601, transcriptIntent, piFlags);

		String displayCaller = Miscellaneous.maskPhoneForDisplay(caller);
		NotificationCompat.Builder publicBuilder = new NotificationCompat.Builder(context, CHANNEL_SCREENING_ALERTS)
				.setSmallIcon(R.drawable.ic_ops_shield)
				.setContentTitle("Urgent Call Alert")
				.setContentText("Unlock device to view caller and details.");

		NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_SCREENING_ALERTS)
				.setSmallIcon(R.drawable.ic_ops_shield)
				.setContentTitle(context.getString(R.string.urgentScreeningAlertTitle, displayCaller))
				.setContentText(snap.summary != null && !snap.summary.isEmpty() ? snap.summary : ("Intent: " + snap.intent + " (U" + snap.urgency + ")"))
				.setPriority(NotificationCompat.PRIORITY_HIGH)
				.setCategory(NotificationCompat.CATEGORY_CALL)
				.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
				.setPublicVersion(publicBuilder.build())
				.setAutoCancel(true)
				.setContentIntent(pi);

		NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
		if (nm != null)
			nm.notify(4601, builder.build());
	}

	public static void postActionableSummaryNotification(Context context, String caller, SessionSnapshot snap)
	{
		ensureAlertChannel(context);
		int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);
		String displayCaller = Miscellaneous.maskPhoneForDisplay(caller);
		String summaryText = (snap.summary != null && !snap.summary.isEmpty())
				? snap.summary
				: ("Intent: " + snap.intent);

		NotificationCompat.Builder publicBuilder = new NotificationCompat.Builder(context, CHANNEL_CALL_RESULTS)
				.setSmallIcon(R.drawable.ic_ops_phone)
				.setContentTitle("Incoming Call Screened")
				.setContentText("Unlock device to view screening summary.");

		NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_CALL_RESULTS)
				.setSmallIcon(R.drawable.ic_ops_phone)
				.setContentTitle(displayCaller + " • " + snap.intent.toUpperCase(java.util.Locale.US))
				.setContentText(summaryText)
				.setStyle(new NotificationCompat.BigTextStyle().bigText(summaryText))
				.setPriority(NotificationCompat.PRIORITY_DEFAULT)
				.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
				.setPublicVersion(publicBuilder.build())
				.setAutoCancel(true);

		if (caller != null && !caller.isEmpty())
		{
			Intent dialIntent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + caller));
			builder.addAction(0, context.getString(R.string.actionCallBack), PendingIntent.getActivity(context, 4610, dialIntent, piFlags));

			Intent blockIntent = new Intent(context, PostCallActionReceiver.class);
			blockIntent.setAction(PostCallActionReceiver.ACTION_BLOCK_NUMBER);
			blockIntent.putExtra(PostCallActionReceiver.EXTRA_PHONE, caller);
			builder.addAction(0, context.getString(R.string.actionBlockNumber), PendingIntent.getBroadcast(context, 4611, blockIntent, piFlags));

			Intent vipIntent = new Intent(context, PostCallActionReceiver.class);
			vipIntent.setAction(PostCallActionReceiver.ACTION_ADD_VIP);
			vipIntent.putExtra(PostCallActionReceiver.EXTRA_PHONE, caller);
			builder.addAction(0, context.getString(R.string.actionAddVip), PendingIntent.getBroadcast(context, 4612, vipIntent, piFlags));

			if (ActivityPermissions.isPermissionDeclaredInManifest(context, Manifest.permission.SEND_SMS))
			{
				Intent smsIntent = new Intent(context, PostCallActionReceiver.class);
				smsIntent.setAction(PostCallActionReceiver.ACTION_SEND_SMS);
				smsIntent.putExtra(PostCallActionReceiver.EXTRA_PHONE, caller);
				smsIntent.putExtra(PostCallActionReceiver.EXTRA_SUMMARY, summaryText);
				builder.addAction(0, context.getString(R.string.actionSendSmsReply), PendingIntent.getBroadcast(context, 4613, smsIntent, piFlags));
			}
		}

		NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
		if (nm != null)
			nm.notify(4610 + ((int) (System.currentTimeMillis() & 0xFF)), builder.build());
	}

	private static void maybeSendAutoSms(Context context, String caller, SessionSnapshot snap)
	{
		if (caller == null || caller.isEmpty() || !CallScreeningConfigStore.isAutoSmsEnabled(context))
			return;
		if (!HardeningMode.current().isSmsAllowed()
				|| BuildConfig.FLAVOR.equals(AutomationService.flavor_name_googleplay)
				|| BuildConfig.FLAVOR.equals(AutomationService.flavor_name_lite))
			return;
		if (!ActivityPermissions.isPermissionDeclaredInManifest(context, Manifest.permission.SEND_SMS)
				|| !ActivityPermissions.havePermission(Manifest.permission.SEND_SMS, context))
			return;

		String allowedOutcomes = CallScreeningConfigStore.getAutoSmsOutcomes(context).toLowerCase();
		String intentKey = snap.intent != null ? snap.intent.toLowerCase() : "unknown";
		if (!allowedOutcomes.contains(intentKey))
			return;

		try
		{
			String template = CallScreeningConfigStore.getAutoSmsTemplate(context);
			String msg = template.replace("%summary%", snap.summary != null ? snap.summary : intentKey);
			if (msg.length() > 160)
				msg = msg.substring(0, 157) + "...";

			SmsManager sms = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
					? context.getSystemService(SmsManager.class)
					: SmsManager.getDefault();
			if (sms != null)
				sms.sendTextMessage(caller, null, msg, null, null);
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("w", "BridgeSessionManager", "Auto-SMS reply failed: " + e.getMessage(), 2);
		}
	}
}
