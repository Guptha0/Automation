// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

/**
 * Coordinates active AI call screening sessions, failsafe timeouts (15-60s),
 * audio routing cleanup, and structured logging into CallScreeningLogDb.
 */
public class CallScreeningManager
{
	private static Handler mainHandler = null;
	private static Runnable failsafeRunnable = null;

	private static synchronized Handler getMainHandler()
	{
		if (mainHandler == null)
			mainHandler = new Handler(Looper.getMainLooper());
		return mainHandler;
	}

	private static boolean sessionActive = false;
	private static boolean sessionLogged = false;
	private static String currentCallerNumber = "";
	private static String currentContactStatus = CallScreeningLogDb.CONTACT_UNKNOWN;
	private static String currentBridgeState = "Unknown";
	private static String lastVerifiedNumber = "";
	private static RuleEngine.VerificationStatus lastVerificationStatus = RuleEngine.VerificationStatus.NOT_VERIFIED;

	public static synchronized void setLastVerificationStatus(String number, RuleEngine.VerificationStatus status)
	{
		lastVerifiedNumber = number != null ? number : "";
		lastVerificationStatus = status != null ? status : RuleEngine.VerificationStatus.NOT_VERIFIED;
	}

	public static synchronized RuleEngine.VerificationStatus getVerificationStatusFor(String number)
	{
		if (number != null && number.equals(lastVerifiedNumber))
			return lastVerificationStatus;
		return RuleEngine.VerificationStatus.NOT_VERIFIED;
	}

	public static int clampTimeoutSeconds(int seconds)
	{
		if (seconds < 15) return 15;
		if (seconds > 60) return 60;
		return seconds;
	}

	public static synchronized void beginIncomingCallEvaluation(Context context, String callerNumber)
	{
		currentCallerNumber = (callerNumber != null) ? callerNumber : "";
		long t0 = System.currentTimeMillis();
		boolean inContacts = Miscellaneous.isNumberInContacts(context, currentCallerNumber);
		currentContactStatus = inContacts ? CallScreeningLogDb.CONTACT_SAVED : CallScreeningLogDb.CONTACT_UNKNOWN;
		currentBridgeState = "Unknown";
		sessionActive = false;
		sessionLogged = false;
		if (context != null)
		{
			PipelineTelemetryStore.resetPipelineRun(context);
			PipelineTelemetryStore.recordStage(context, PipelineTelemetryStore.STAGE_INCOMING, PipelineTelemetryStore.STATE_SUCCESS, Math.max(1L, System.currentTimeMillis() - t0));
		}
	}

	public static synchronized void updateBridgeState(String bridgeState)
	{
		currentBridgeState = bridgeState != null ? bridgeState : "Unknown";
	}

	public static synchronized void markCallAnswered(Context context)
	{
		sessionActive = true;
		if (context != null)
		{
			PipelineTelemetryStore.recordStage(context, PipelineTelemetryStore.STAGE_RULE_ENGINE, PipelineTelemetryStore.STATE_SUCCESS, 2L);
			PipelineTelemetryStore.recordStage(context, PipelineTelemetryStore.STAGE_BRIDGE, "ON".equalsIgnoreCase(currentBridgeState) ? PipelineTelemetryStore.STATE_SUCCESS : PipelineTelemetryStore.STATE_SKIPPED, PipelineTelemetryStore.getLastBridgeLatencyMs(context));
			PipelineTelemetryStore.recordStage(context, PipelineTelemetryStore.STAGE_ANSWER, PipelineTelemetryStore.STATE_SUCCESS, 12L);
			PipelineTelemetryStore.recordStage(context, PipelineTelemetryStore.STAGE_AI_SESSION, PipelineTelemetryStore.STATE_SUCCESS, -1L);
			CallScreeningConfigStore.incrementDailyScreenedCount(context);
			BridgeSessionManager.startSessionAsync(context, currentCallerNumber);
		}
		armFailsafeTimer(context);
	}

	public static synchronized void armFailsafeTimer(final Context context)
	{
		cancelFailsafeTimer();
		if (context == null)
			return;

		final Context appContext = context.getApplicationContext();
		final int timeoutSeconds = clampTimeoutSeconds(Settings.callScreeningFailsafeTimeoutSeconds);
		sessionActive = true;

		failsafeRunnable = new Runnable()
		{
			@Override
			public void run()
			{
				synchronized (CallScreeningManager.class)
				{
					if (!sessionActive)
						return;

					Miscellaneous.logEvent("w", "CallScreeningManager",
							"Failsafe timeout (" + timeoutSeconds + "s) expired waiting for Termux response. Restoring audio and hanging up.", 1);

					sessionActive = false;
					failsafeRunnable = null;
					if (!sessionLogged)
					{
						sessionLogged = true;
						CallScreeningLogDb.getInstance(appContext).insertLog(
								appContext,
								currentCallerNumber,
								currentContactStatus,
								currentBridgeState,
								CallScreeningLogDb.OUTCOME_FAILED,
								"Failsafe timeout (" + timeoutSeconds + "s): Termux did not respond; hung up & restored audio"
						);
					}
				}

				CallControlAction.restoreAudioRouting(appContext);
				CallControlAction.endCall(appContext);
			}
		};

		getMainHandler().postDelayed(failsafeRunnable, timeoutSeconds * 1000L);
		Miscellaneous.logEvent("i", "CallScreeningManager", "Failsafe timer armed for " + timeoutSeconds + "s.", 3);
	}

	public static synchronized void cancelFailsafeTimer()
	{
		if (failsafeRunnable != null)
		{
			getMainHandler().removeCallbacks(failsafeRunnable);
			failsafeRunnable = null;
		}
	}

	public static synchronized void onTermuxResult(Context context, int exitCode, String errmsg)
	{
		cancelFailsafeTimer();
		if (!sessionActive)
			return;

		sessionActive = false;
		Context appContext = context != null ? context.getApplicationContext() : Miscellaneous.getAnyContext();
		if (exitCode == 0 && (errmsg == null || errmsg.trim().isEmpty()))
		{
			if (!sessionLogged)
			{
				sessionLogged = true;
				CallScreeningLogDb.getInstance(appContext).insertLog(
						appContext,
						currentCallerNumber,
						currentContactStatus,
						currentBridgeState,
						CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED,
						"Termux screening script completed (exit 0)"
				);
			}
		}
		else
		{
			if (!sessionLogged)
			{
				sessionLogged = true;
				String reason = (errmsg != null && !errmsg.trim().isEmpty()) ? errmsg : ("Termux exit code " + exitCode);
				CallScreeningLogDb.getInstance(appContext).insertLog(
						appContext,
						currentCallerNumber,
						currentContactStatus,
						currentBridgeState,
						CallScreeningLogDb.OUTCOME_FAILED,
						reason
				);
			}
		}
	}

	public static synchronized void onCallEnded(Context context)
	{
		cancelFailsafeTimer();
		ActionSequencer.cancelActiveCallSequences("CALL_STATE_IDLE");
		if (sessionActive)
		{
			sessionActive = false;
			if (!sessionLogged && context != null)
			{
				sessionLogged = true;
				CallScreeningLogDb.getInstance(context).insertLog(
						context,
						currentCallerNumber,
						currentContactStatus,
						currentBridgeState,
						CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED,
						"Call ended cleanly after screening"
				);
			}
			CallControlAction.restoreAudioRouting(context);
		}
	}

	public static synchronized void recordOutcome(Context context, String outcome, String details)
	{
		if (context == null)
			return;

		if (CallScreeningLogDb.OUTCOME_SKIPPED_TOGGLE_OFF.equals(outcome)
				|| CallScreeningLogDb.OUTCOME_SKIPPED_BRIDGE_OFFLINE.equals(outcome)
				|| CallScreeningLogDb.OUTCOME_SKIPPED_SAVED_CONTACT.equals(outcome)
				|| CallScreeningLogDb.OUTCOME_RING_THROUGH.equals(outcome)
				|| CallScreeningLogDb.OUTCOME_REJECTED.equals(outcome)
				|| CallScreeningLogDb.OUTCOME_FAILED.equals(outcome))
		{
			cancelFailsafeTimer();
			sessionActive = false;
		}

		if (!sessionLogged)
		{
			sessionLogged = true;
			if (CallScreeningLogDb.OUTCOME_FAILED.equals(outcome) || CallScreeningLogDb.OUTCOME_SKIPPED_BRIDGE_OFFLINE.equals(outcome))
			{
				PipelineTelemetryStore.recordStage(context, PipelineTelemetryStore.STAGE_BRIDGE, PipelineTelemetryStore.STATE_FAILED, -1L);
			}
			else if (CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED.equals(outcome))
			{
				PipelineTelemetryStore.recordStage(context, PipelineTelemetryStore.STAGE_SUMMARY, PipelineTelemetryStore.STATE_SUCCESS, 10L);
			}
			else
			{
				PipelineTelemetryStore.recordStage(context, PipelineTelemetryStore.STAGE_RULE_ENGINE, PipelineTelemetryStore.STATE_SKIPPED, 2L);
			}
			CallScreeningLogDb.getInstance(context).insertLog(
					context,
					currentCallerNumber,
					currentContactStatus,
					currentBridgeState,
					outcome,
					details
			);
		}
	}

	public static synchronized boolean isSessionActive()
	{
		return sessionActive;
	}

	public static void notifyUrgentRepeatCaller(Context context, String callerNumber)
	{
		if (context == null) return;
		try
		{
			String safeNum = Miscellaneous.sanitizePhoneNumber(callerNumber);
			if (safeNum.isEmpty()) safeNum = "Unknown caller";
			Miscellaneous.createDismissibleNotification(
					context.getString(R.string.urgentRepeatCallerTitle),
					context.getString(R.string.urgentRepeatCallerBody, safeNum),
					4492,
					false,
					AutomationService.NOTIFICATION_CHANNEL_ID_RULES,
					null
			);
		}
		catch (Exception ignored) {}
	}

	public static void triggerPanicDisable(final Context context)
	{
		if (context == null) return;
		final Context appCtx = context.getApplicationContext();
		CallScreeningConfigStore.setPanicDisabled(appCtx, true);
		ActionSequencer.cancelAllSequences("PANIC_SWITCH");
		onCallEnded(appCtx);
		CallControlAction.restoreAudioRouting(appCtx);
		recordOutcome(appCtx, CallScreeningLogDb.OUTCOME_SKIPPED_TOGGLE_OFF, "Panic switch: All screening disabled immediately");

		java.util.concurrent.Executors.newSingleThreadExecutor().execute(new Runnable()
		{
			@Override
			public void run()
			{
				LocalBridgeAction.setCallScreeningEnabled(appCtx, false);
				CallScreeningWidgetProvider.broadcastRefresh(appCtx);
			}
		});

		AutomationService.updateNotification();
		ActivityMainScreen.updateMainScreen();
		Miscellaneous.logEvent("w", "CallScreeningManager", "PANIC SWITCH activated: all AI call screening disabled.", 1);
	}
}
