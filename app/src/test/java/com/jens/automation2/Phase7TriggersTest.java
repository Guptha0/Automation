/*
 * Modifications Copyright (C) 2026 C V PRAJWAL GUPTHA
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 */
package com.jens.automation2;

import android.Manifest;
import android.telephony.TelephonyManager;

import com.jens.automation2.receivers.PhoneStatusListener;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.*;

/**
 * Phase 7 tests: missed-call transition state tracking, screeningSessionFinished trigger matching,
 * bridgeStatusChanged state transitions, manualOnly suppression, and readiness checks for triggers.
 */
public class Phase7TriggersTest
{
	@Before
	@After
	public void reset()
	{
		PhoneStatusListener.setWasLastCallMissedForTest(false);
		Trigger.setLastScreeningIntentForTest("");
		Trigger.setBridgeOnlineStateForTest(null);
	}

	@Test
	public void missedCallTransition_detectsRingingToIdleWithoutOffhook()
	{
		PhoneStatusListener.trackCallStateTransition(TelephonyManager.CALL_STATE_IDLE, TelephonyManager.CALL_STATE_RINGING);
		assertFalse(PhoneStatusListener.wasLastCallMissed());

		// Ringing -> Idle directly => Missed call
		PhoneStatusListener.trackCallStateTransition(TelephonyManager.CALL_STATE_RINGING, TelephonyManager.CALL_STATE_IDLE);
		assertTrue(PhoneStatusListener.wasLastCallMissed());

		// Ringing -> Offhook -> Idle => Answered, NOT missed
		PhoneStatusListener.trackCallStateTransition(TelephonyManager.CALL_STATE_IDLE, TelephonyManager.CALL_STATE_RINGING);
		PhoneStatusListener.trackCallStateTransition(TelephonyManager.CALL_STATE_RINGING, TelephonyManager.CALL_STATE_OFFHOOK);
		PhoneStatusListener.trackCallStateTransition(TelephonyManager.CALL_STATE_OFFHOOK, TelephonyManager.CALL_STATE_IDLE);
		assertFalse(PhoneStatusListener.wasLastCallMissed());
	}

	@Test
	public void screeningSessionFinishedTrigger_matchesIntentOrAny()
	{
		Trigger anyTrigger = new Trigger();
		anyTrigger.setTriggerType(Trigger.Trigger_Enum.screeningSessionFinished);
		anyTrigger.setTriggerParameter2("any");

		Trigger spamTrigger = new Trigger();
		spamTrigger.setTriggerType(Trigger.Trigger_Enum.screeningSessionFinished);
		spamTrigger.setTriggerParameter2("spam");

		Trigger.setLastScreeningIntentForTest("");
		assertFalse(anyTrigger.checkScreeningSessionFinished());

		Trigger.setLastScreeningIntentForTest("delivery");
		assertTrue(anyTrigger.checkScreeningSessionFinished());
		assertFalse(spamTrigger.checkScreeningSessionFinished());

		Trigger.setLastScreeningIntentForTest("SPAM");
		assertTrue(spamTrigger.checkScreeningSessionFinished());
	}

	@Test
	public void bridgeStatusChanged_tracksTransitionAndDeduplicates()
	{
		assertTrue(Trigger.notifyBridgeStatusChanged(null, true));
		assertFalse("Same state should not re-fire transition", Trigger.notifyBridgeStatusChanged(null, true));
		assertTrue(Trigger.notifyBridgeStatusChanged(null, false));
		assertFalse(Trigger.notifyBridgeStatusChanged(null, false));
	}

	@Test
	public void manualOnlyTrigger_neverAppliesAutomatically()
	{
		Trigger t = new Trigger();
		t.setTriggerType(Trigger.Trigger_Enum.manualOnly);
		assertFalse(t.applies(null, null));
	}

	@Test
	public void readinessEvaluator_flagsWifiLocationAdvisoryWhenSsidSet()
	{
		Rule r = new Rule();
		r.setName("WifiRule");
		Trigger t = new Trigger();
		t.setTriggerType(Trigger.Trigger_Enum.wifiConnection);
		t.setTriggerParameter2("HomeSSID");
		r.setTriggerSet(new java.util.ArrayList<>(Collections.singletonList(t)));
		r.setActionSet(new java.util.ArrayList<>());

		RuleReadinessEvaluator.ReadinessReport report = RuleReadinessEvaluator.evaluate(r, new RuleReadinessEvaluator.Environment()
		{
			@Override public int getSdkInt() { return 35; }
			@Override public String getFlavorName() { return "apkFlavor"; }
			@Override public HardeningMode getHardeningMode() { return HardeningMode.HARDENED; }
			@Override public boolean isPermissionGranted(String p) { return !Manifest.permission.ACCESS_FINE_LOCATION.equals(p); }
			@Override public boolean isTermuxInstalled() { return true; }
			@Override public boolean isBridgeReachable() { return true; }
			@Override public boolean isAccessibilityFeatureEnabled() { return false; }
			@Override public boolean isExternalHttpEnabled() { return false; }
			@Override public String getAllowedExternalDomains() { return ""; }
		});
		assertEquals(RuleReadinessEvaluator.ReadinessStatus.PARTIAL, report.status);
		assertEquals(1, report.missingItems.size());
	}
}
