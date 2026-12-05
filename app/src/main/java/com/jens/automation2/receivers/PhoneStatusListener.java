package com.jens.automation2.receivers;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.telephony.PhoneStateListener;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;
import android.util.Log;

import androidx.annotation.RequiresApi;

import com.jens.automation2.ActivityPermissions;
import com.jens.automation2.AutomationService;
import com.jens.automation2.CallScreeningLogDb;
import com.jens.automation2.CallScreeningManager;
import com.jens.automation2.Miscellaneous;
import com.jens.automation2.R;
import com.jens.automation2.Rule;
import com.jens.automation2.RuleEngine;
import com.jens.automation2.Trigger;
import com.jens.automation2.Trigger.Trigger_Enum;

import java.util.ArrayList;

public class PhoneStatusListener implements AutomationListenerInterface
{
	protected static String lastPhoneNumber = "";
	protected static int lastPhoneDirection = -1; // 1=incoming, 2=outgoing
	protected static int currentState = TelephonyManager.CALL_STATE_IDLE;
	private static volatile boolean lastIncomingMissed = false;
	private static boolean sawOffhookDuringCurrentCall = false;

	public static boolean wasLastCallMissed()
	{
		return lastIncomingMissed;
	}

	public static void setWasLastCallMissedForTest(boolean missed)
	{
		lastIncomingMissed = missed;
	}

	public static void trackCallStateTransition(int previousState, int newState)
	{
		if (newState == TelephonyManager.CALL_STATE_RINGING)
		{
			sawOffhookDuringCurrentCall = false;
			lastIncomingMissed = false;
		}
		else if (newState == TelephonyManager.CALL_STATE_OFFHOOK)
		{
			sawOffhookDuringCurrentCall = true;
		}
		else if (newState == TelephonyManager.CALL_STATE_IDLE)
		{
			lastIncomingMissed = (previousState == TelephonyManager.CALL_STATE_RINGING && !sawOffhookDuringCurrentCall);
			sawOffhookDuringCurrentCall = false;
		}
	}

	protected static boolean incomingCallsReceiverActive = false;
	protected static boolean outgoingCallsReceiverActive = false;

	protected static IntentFilter outgoingCallsIntentFilter;
	protected static IntentFilter phoneStateIntentFilter;
	protected static IncomingCallsReceiver incomingCallsReceiverInstance;
	protected static BroadcastReceiver phoneStateBroadcastReceiver;
	protected static BroadcastReceiver outgoingCallsReceiverInstance;

	private static Handler mainHandler = null;

	private static synchronized Handler getMainHandler()
	{
		if (mainHandler == null)
			mainHandler = new Handler(Looper.getMainLooper());
		return mainHandler;
	}
	private static Runnable pendingRingingEvalRunnable = null;
	private static int lastEvaluatedState = -999;
	private static String lastEvaluatedNumber = null;
	private static long lastEvaluatedAtMs = 0L;

	public static boolean isIncomingCallsReceiverActive()
	{
		return incomingCallsReceiverActive;
	}

	public static boolean isOutgoingCallsReceiverActive()
	{
		return outgoingCallsReceiverActive;
	}

	public static int getLastPhoneDirection()
	{
		return lastPhoneDirection;
	}

	protected static void setLastPhoneNumber(String lastPhoneNumber)
	{
		PhoneStatusListener.lastPhoneNumber = Miscellaneous.sanitizePhoneNumber(lastPhoneNumber);
	}

	public static String getLastPhoneNumber()
	{
		return lastPhoneNumber;
	}

	public static void setCurrentState(int currentState)
	{
		PhoneStatusListener.currentState = currentState;
	}

	public static int getCurrentState()
	{
		return currentState;
	}

	static void setLastPhoneDirection(int i)
	{
		lastPhoneDirection = i;
	}

	public interface IncomingCallsReceiver
	{
	}

	protected static synchronized void workWithIncomingCallData(int state, String incomingNumber)
	{
		if (lastPhoneDirection == 2 && currentState != TelephonyManager.CALL_STATE_IDLE)
		{
			// Status update for an active outgoing call
			setCurrentState(state);

			if (incomingNumber != null && incomingNumber.length() > 0)
				setLastPhoneNumber(incomingNumber);

			logCallState(state, lastPhoneNumber, true);

			if (state == TelephonyManager.CALL_STATE_IDLE)
			{
				setLastPhoneDirection(0);
				com.jens.automation2.ActionSequencer.cancelActiveCallSequences("CALL_STATE_IDLE");
				AutomationService asInstance = AutomationService.getInstance();
				if (asInstance != null)
					CallScreeningManager.onCallEnded(asInstance);
			}

			evaluatePhoneRules(false);
		}
		else
		{
			int previousState = currentState;
			setCurrentState(state);
			setLastPhoneDirection(1);
			trackCallStateTransition(previousState, state);

			if (incomingNumber != null && incomingNumber.length() > 0)
				setLastPhoneNumber(incomingNumber);
			else if (state == TelephonyManager.CALL_STATE_RINGING && previousState != TelephonyManager.CALL_STATE_RINGING)
				setLastPhoneNumber("");

			logCallState(state, lastPhoneNumber, false);

			if (state == TelephonyManager.CALL_STATE_IDLE)
			{
				cancelPendingRingingEval();
				com.jens.automation2.ActionSequencer.cancelActiveCallSequences("CALL_STATE_IDLE");
				AutomationService asInstance = AutomationService.getInstance();
				if (asInstance != null)
					CallScreeningManager.onCallEnded(asInstance);
				evaluatePhoneRules(false);
				return;
			}

			if (state == TelephonyManager.CALL_STATE_RINGING)
			{
				// On Android 9+, TelephonyCallback / first broadcast may fire before EXTRA_INCOMING_NUMBER arrives.
				if (lastPhoneNumber == null || lastPhoneNumber.isEmpty())
				{
					scheduleRingingFallbackEvaluation();
					return;
				}
				cancelPendingRingingEval();
				evaluatePhoneRules(true);
				return;
			}

			cancelPendingRingingEval();
			evaluatePhoneRules(false);
		}
	}

	private static void scheduleRingingFallbackEvaluation()
	{
		cancelPendingRingingEval();
		pendingRingingEvalRunnable = new Runnable()
		{
			@Override
			public void run()
			{
				if (currentState == TelephonyManager.CALL_STATE_RINGING)
					evaluatePhoneRules(true);
			}
		};
		getMainHandler().postDelayed(pendingRingingEvalRunnable, 300L);
	}

	private static void cancelPendingRingingEval()
	{
		if (pendingRingingEvalRunnable != null)
		{
			getMainHandler().removeCallbacks(pendingRingingEvalRunnable);
			pendingRingingEvalRunnable = null;
		}
	}

	private static void logCallState(int state, String number, boolean outgoing)
	{
		Context ctx = Miscellaneous.getAnyContext();
		if (ctx == null) return;
		switch (state)
		{
			case TelephonyManager.CALL_STATE_IDLE:
				Miscellaneous.logEvent("i", "Call state", "New call state: CALL_STATE_IDLE", 4);
				break;
			case TelephonyManager.CALL_STATE_OFFHOOK:
				Miscellaneous.logEvent("i", "Call state", "New call state: CALL_STATE_OFFHOOK", 4);
				break;
			case TelephonyManager.CALL_STATE_RINGING:
				int resId = outgoing ? R.string.outgoingCallTo : R.string.incomingCallFrom;
				Miscellaneous.logEvent("i", "Call state", String.format(ctx.getResources().getString(resId), Miscellaneous.maskPhoneSafe(number)), 4);
				break;
		}
	}

	private static synchronized void evaluatePhoneRules(boolean isIncomingRinging)
	{
		long now = System.currentTimeMillis();
		String normalizedNum = lastPhoneNumber != null ? lastPhoneNumber : "";
		if (currentState == lastEvaluatedState
				&& normalizedNum.equals(lastEvaluatedNumber)
				&& (now - lastEvaluatedAtMs) < 1500L)
		{
			return;
		}
		lastEvaluatedState = currentState;
		lastEvaluatedNumber = normalizedNum;
		lastEvaluatedAtMs = now;

		AutomationService asInstance = AutomationService.getInstance();
		if (asInstance == null)
			return;

		if (isIncomingRinging)
		{
			CallScreeningManager.beginIncomingCallEvaluation(asInstance, normalizedNum);
			if (com.jens.automation2.LockdownManager.isLockdownActive(asInstance))
			{
				CallScreeningManager.recordOutcome(asInstance, CallScreeningLogDb.OUTCOME_SKIPPED_TOGGLE_OFF,
						"Skipped: Security Lockdown active (fail-open)");
				return;
			}

			boolean inContacts = Miscellaneous.isNumberInContacts(asInstance, normalizedNum);
			RuleEngine.VerificationStatus verStatus = CallScreeningManager.getVerificationStatusFor(normalizedNum);
			int repeatCount = com.jens.automation2.CallScreeningRoleHelper.isCallScreeningRoleHeld(asInstance)
					? com.jens.automation2.CallScreeningConfigStore.peekIncomingRepeatCount(asInstance, normalizedNum)
					: com.jens.automation2.CallScreeningConfigStore.recordIncomingForRepeatTracking(asInstance, normalizedNum);

			RuleEngine.ScreeningInput smartInput = com.jens.automation2.CallScreeningConfigStore.buildInput(
					asInstance,
					normalizedNum,
					inContacts,
					verStatus,
					repeatCount,
					true,
					true
			);
			RuleEngine.Decision smartDecision = RuleEngine.evaluate(smartInput);
			if (smartDecision.outcome == RuleEngine.Outcome.REJECT)
			{
				CallScreeningManager.recordOutcome(asInstance, CallScreeningLogDb.OUTCOME_REJECTED, smartDecision.reason);
				com.jens.automation2.CallControlAction.endCall(asInstance);
				return;
			}
			if (smartDecision.outcome == RuleEngine.Outcome.RING_THROUGH)
			{
				if (smartDecision.reason.contains("Repeat caller escalation"))
					CallScreeningManager.notifyUrgentRepeatCaller(asInstance, normalizedNum);
				CallScreeningManager.recordOutcome(asInstance, CallScreeningLogDb.OUTCOME_RING_THROUGH, smartDecision.reason);
				return;
			}
			if (smartDecision.outcome == RuleEngine.Outcome.SKIP)
			{
				CallScreeningManager.recordOutcome(asInstance, CallScreeningLogDb.OUTCOME_SKIPPED_TOGGLE_OFF, smartDecision.reason);
				return;
			}
		}


		boolean anyActivated = false;
		boolean skippedSavedContact = false;

		ArrayList<Rule> ruleCandidates = Rule.findRuleCandidates(Trigger_Enum.phoneCall);
		for (int i = 0; i < ruleCandidates.size(); i++)
		{
			Rule candidate = ruleCandidates.get(i);
			if (candidate.getsGreenLight(asInstance))
			{
				candidate.activate(asInstance, false);
				anyActivated = true;
			}
			else if (isIncomingRinging && candidate.isRuleActive() && hasUnknownOnlyTriggerForRingingIncoming(candidate))
			{
				if (Miscellaneous.isNumberInContacts(asInstance, normalizedNum))
					skippedSavedContact = true;
			}
		}

		if (isIncomingRinging && !anyActivated && skippedSavedContact)
		{
			CallScreeningManager.recordOutcome(
					asInstance,
					CallScreeningLogDb.OUTCOME_SKIPPED_SAVED_CONTACT,
					"Caller matched Contacts; Unknown-only rule skipped"
			);
		}
	}

	private static boolean hasUnknownOnlyTriggerForRingingIncoming(Rule rule)
	{
		for (Trigger trigger : rule.getTriggerSet())
		{
			if (trigger.getTriggerType() == Trigger_Enum.phoneCall && trigger.getTriggerParameter2() != null)
			{
				String[] elements = trigger.getTriggerParameter2().split(Trigger.triggerParameter2Split, -1);
				if (elements.length >= 3
						&& elements[0].equals(Trigger.triggerPhoneCallStateRinging)
						&& (elements[1].equals(Trigger.triggerPhoneCallDirectionIncoming) || elements[1].equals(Trigger.triggerPhoneCallDirectionAny))
						&& elements[2].equals(Trigger.triggerPhoneCallNumberUnknown))
				{
					return true;
				}
			}
		}
		return false;
	}

	@SuppressWarnings("deprecation")
	public static class IncomingCallsReceiverOld extends PhoneStateListener implements IncomingCallsReceiver
	{
		@Override
		public void onCallStateChanged(int state, String incomingNumber)
		{
			workWithIncomingCallData(state, incomingNumber);
		}
	}

	@RequiresApi(api = Build.VERSION_CODES.S)
	public static class IncomingCallsCallbackNew extends TelephonyCallback implements TelephonyCallback.CallStateListener, IncomingCallsReceiver
	{
		@Override
		public void onCallStateChanged(int state)
		{
			// TelephonyCallback does not carry the incoming number; broadcast receiver supplies EXTRA_INCOMING_NUMBER.
			workWithIncomingCallData(state, lastPhoneNumber);
		}
	}

	public static class IncomingCallsBroadcastReceiver extends BroadcastReceiver
	{
		@Override
		public void onReceive(Context context, Intent intent)
		{
			if (intent == null || TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction()) == false)
				return;

			String stateStr = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
			if (stateStr == null)
				return;

			int state = TelephonyManager.CALL_STATE_IDLE;
			if (TelephonyManager.EXTRA_STATE_RINGING.equals(stateStr))
				state = TelephonyManager.CALL_STATE_RINGING;
			else if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(stateStr))
				state = TelephonyManager.CALL_STATE_OFFHOOK;

			@SuppressWarnings("deprecation")
			String number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
			workWithIncomingCallData(state, number);
		}
	}

	public static class OutgoingCallsReceiver extends BroadcastReceiver
	{
		@Override
		public void onReceive(Context context, Intent intent)
		{
			setLastPhoneDirection(2);
			setCurrentState(TelephonyManager.CALL_STATE_RINGING);

			String phoneNumber = intent.getStringExtra(Intent.EXTRA_PHONE_NUMBER);
			setLastPhoneNumber(phoneNumber);
			Miscellaneous.logEvent("i", "Call state", String.format(Miscellaneous.getAnyContext().getResources().getString(R.string.outgoingCallTo), Miscellaneous.maskPhoneSafe(getLastPhoneNumber())), 4);

			evaluatePhoneRules(false);
		}
	}

	public static boolean isInACall()
	{
		return getCurrentState() != TelephonyManager.CALL_STATE_IDLE;
	}

	public static void startPhoneStatusListener(AutomationService automationService)
	{
		if (automationService == null)
			return;

		if (outgoingCallsIntentFilter == null)
		{
			outgoingCallsIntentFilter = new IntentFilter();
			outgoingCallsIntentFilter.addAction(Intent.ACTION_NEW_OUTGOING_CALL);
		}

		if (phoneStateIntentFilter == null)
		{
			phoneStateIntentFilter = new IntentFilter();
			phoneStateIntentFilter.addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED);
		}

		if (incomingCallsReceiverInstance == null)
		{
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
				incomingCallsReceiverInstance = new IncomingCallsCallbackNew();
			else
				incomingCallsReceiverInstance = new IncomingCallsReceiverOld();
		}

		if (phoneStateBroadcastReceiver == null)
			phoneStateBroadcastReceiver = new IncomingCallsBroadcastReceiver();

		if (outgoingCallsReceiverInstance == null)
			outgoingCallsReceiverInstance = new OutgoingCallsReceiver();

		try
		{
			if (!incomingCallsReceiverActive)
			{
				Miscellaneous.logEvent("i", "PhoneStatusListener", "Starting PhoneStatusListener->incomingCallsReceiver", 4);
				TelephonyManager tm = (TelephonyManager) automationService.getSystemService(Context.TELEPHONY_SERVICE);
				if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
				{
					if (ActivityPermissions.havePermission(Manifest.permission.READ_PHONE_STATE, automationService))
					{
						if (tm != null)
							tm.registerTelephonyCallback(automationService.getMainExecutor(), (IncomingCallsCallbackNew) incomingCallsReceiverInstance);
					}
					if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
						automationService.registerReceiver(phoneStateBroadcastReceiver, phoneStateIntentFilter, Context.RECEIVER_EXPORTED);
					else
						automationService.registerReceiver(phoneStateBroadcastReceiver, phoneStateIntentFilter);
				}
				else
				{
					if (tm != null)
					{
						//noinspection deprecation
						tm.listen((IncomingCallsReceiverOld) incomingCallsReceiverInstance, PhoneStateListener.LISTEN_CALL_STATE);
					}
				}
				incomingCallsReceiverActive = true;
			}

			if (!outgoingCallsReceiverActive)
			{
				Miscellaneous.logEvent("i", "PhoneStatusListener", "Starting PhoneStatusListener->outgoingCallsReceiver", 4);
				if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
					automationService.registerReceiver(outgoingCallsReceiverInstance, outgoingCallsIntentFilter, Context.RECEIVER_EXPORTED);
				else
					automationService.registerReceiver(outgoingCallsReceiverInstance, outgoingCallsIntentFilter);

				outgoingCallsReceiverActive = true;
			}
		}
		catch (Exception ex)
		{
			Miscellaneous.logEvent("e", "PhoneStatusListener", "Error starting PhoneStatusListener: " + Log.getStackTraceString(ex), 3);
		}
	}

	public static void stopPhoneStatusListener(AutomationService automationService)
	{
		cancelPendingRingingEval();
		try
		{
			if (incomingCallsReceiverActive && automationService != null)
			{
				Miscellaneous.logEvent("i", "PhoneStatusListener", "Stopping phoneStatusListener", 4);
				TelephonyManager tm = (TelephonyManager) automationService.getSystemService(Context.TELEPHONY_SERVICE);
				if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
				{
					if (tm != null && incomingCallsReceiverInstance instanceof TelephonyCallback)
						tm.unregisterTelephonyCallback((TelephonyCallback) incomingCallsReceiverInstance);
					try
					{
						automationService.unregisterReceiver(phoneStateBroadcastReceiver);
					}
					catch (IllegalArgumentException ignored) {}
				}
				else
				{
					if (tm != null && incomingCallsReceiverInstance instanceof PhoneStateListener)
					{
						//noinspection deprecation
						tm.listen((IncomingCallsReceiverOld) incomingCallsReceiverInstance, PhoneStateListener.LISTEN_NONE);
					}
				}
				incomingCallsReceiverActive = false;
			}

			if (outgoingCallsReceiverActive && automationService != null)
			{
				Miscellaneous.logEvent("i", "PhoneStatusListener", "Stopping outgoingCallsReceiver", 4);
				try
				{
					automationService.unregisterReceiver(outgoingCallsReceiverInstance);
				}
				catch (IllegalArgumentException ignored) {}
				outgoingCallsReceiverActive = false;
			}
		}
		catch (Exception ex)
		{
			Miscellaneous.logEvent("e", "PhoneStatusListener", "Error stopping phoneStatusListener: " + Log.getStackTraceString(ex), 3);
		}
	}

	@Override
	public void startListener(AutomationService automationService)
	{
		PhoneStatusListener.startPhoneStatusListener(automationService);
	}

	@Override
	public void stopListener(AutomationService automationService)
	{
		PhoneStatusListener.stopPhoneStatusListener(automationService);
	}

	public static boolean haveAllPermission()
	{
		Context ctx = Miscellaneous.getAnyContext();
		return ActivityPermissions.havePermission(Manifest.permission.READ_PHONE_STATE, ctx)
				&& ActivityPermissions.havePermission(Manifest.permission.READ_CALL_LOG, ctx);
	}

	@Override
	public boolean isListenerRunning()
	{
		return PhoneStatusListener.incomingCallsReceiverActive || PhoneStatusListener.isOutgoingCallsReceiverActive();
	}

	@Override
	public Trigger_Enum[] getMonitoredTrigger()
	{
		return new Trigger_Enum[] { Trigger_Enum.phoneCall };
	}
}
