// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.net.Uri;
import android.os.Build;
import android.telecom.Call;
import android.telecom.CallScreeningService;
import android.telecom.Connection;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

/**
 * OS-level CallScreeningService (API 24+, RoleManager ROLE_CALL_SCREENING on API 29+).
 * Evaluates STIR/SHAKEN verification status (API 30+), blocklist, offline spam patterns,
 * VIP allowlist, and repeat-caller escalation within the strict 5s OS budget.
 */
@RequiresApi(api = Build.VERSION_CODES.N)
public class AutomationCallScreeningService extends CallScreeningService
{
	@Override
	public void onScreenCall(@NonNull Call.Details callDetails)
	{
		String rawNumber = "";
		Uri handle = callDetails.getHandle();
		if (handle != null && handle.getSchemeSpecificPart() != null)
			rawNumber = handle.getSchemeSpecificPart();
		String callerNumber = Miscellaneous.sanitizePhoneNumber(rawNumber);

		RuleEngine.VerificationStatus verStatus = RuleEngine.VerificationStatus.NOT_VERIFIED;
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
		{
			int status = callDetails.getCallerNumberVerificationStatus();
			if (status == Connection.VERIFICATION_STATUS_PASSED)
				verStatus = RuleEngine.VerificationStatus.PASSED;
			else if (status == Connection.VERIFICATION_STATUS_FAILED)
				verStatus = RuleEngine.VerificationStatus.FAILED;
		}

		Settings.readFromPersistentStorage(this);
		CallScreeningManager.setLastVerificationStatus(callerNumber, verStatus);

		if (CallScreeningConfigStore.isPanicDisabled(this) || LockdownManager.isLockdownActive(this))
		{
			respondToCall(callDetails, new CallResponse.Builder().build());
			return;
		}

		boolean inContacts = Miscellaneous.isNumberInContacts(this, callerNumber);
		int repeatCount = CallScreeningConfigStore.recordIncomingForRepeatTracking(this, callerNumber);

		// Bridge check for blocking/spam does not need to block CallScreeningService; treat bridge enabled as true
		// so blocklist/spam/VIP/repeat-caller decisions evaluate deterministically under 5s.
		RuleEngine.ScreeningInput input = CallScreeningConfigStore.buildInput(
				this,
				callerNumber,
				inContacts,
				verStatus,
				repeatCount,
				true,
				true
		);
		RuleEngine.Decision decision = RuleEngine.evaluate(input);

		if (decision.spoofRisk)
			Miscellaneous.logEvent("w", "AutomationCallScreeningService", "Spoof-risk incoming call flagged (STIR/SHAKEN FAILED).", 1);

		if (decision.outcome == RuleEngine.Outcome.REJECT)
		{
			CallScreeningManager.beginIncomingCallEvaluation(this, callerNumber);
			CallScreeningManager.recordOutcome(this, CallScreeningLogDb.OUTCOME_REJECTED, decision.reason);

			CallResponse response = new CallResponse.Builder()
					.setDisallowCall(true)
					.setRejectCall(true)
					.setSilenceCall(true)
					.setSkipNotification(false)
					.build();
			respondToCall(callDetails, response);
			return;
		}

		if (decision.outcome == RuleEngine.Outcome.RING_THROUGH && decision.reason.contains("Repeat caller escalation"))
		{
			CallScreeningManager.notifyUrgentRepeatCaller(this, callerNumber);
		}

		// Allow call to proceed; PhoneStatusListener + Rule engine handles auto-answer & Termux screening if eligible.
		respondToCall(callDetails, new CallResponse.Builder().build());
	}
}
