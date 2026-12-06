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

import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Phase 6 tests: SmsGuardHelper rate limits & short-code blocking, CallControlAction 0-30s
 * delay clamp, external launch/broadcast allowlist, HTTPS-only openUrl gating, and
 * SENSITIVE action classification.
 */
public class Phase6ActionsTest
{
	@Before
	public void setUp()
	{
		SmsGuardHelper.resetInMemoryForTest();
	}

	@Test
	public void smsGuard_blocksShortCodesAndPremiumNumbers()
	{
		long now = 1_700_000_000_000L;
		assertTrue(SmsGuardHelper.isShortCodeOrPremium("4040"));
		assertTrue(SmsGuardHelper.isShortCodeOrPremium("19005551234"));
		assertTrue(SmsGuardHelper.isShortCodeOrPremium("090123456"));
		assertFalse(SmsGuardHelper.isShortCodeOrPremium("+15551234567"));

		assertFalse(SmsGuardHelper.checkAndRecordSms(null, "4040", now).allowed);
		assertFalse(SmsGuardHelper.checkAndRecordSms(null, "19005551234", now).allowed);
	}

	@Test
	public void smsGuard_enforcesHourlyPerNumberAndDailyGlobalCaps()
	{
		long t0 = 1_700_000_000_000L;
		assertTrue(SmsGuardHelper.checkAndRecordSms(null, "+15550001111", t0).allowed);
		assertTrue(SmsGuardHelper.checkAndRecordSms(null, "+15550001111", t0 + 1000).allowed);
		assertTrue(SmsGuardHelper.checkAndRecordSms(null, "+15550001111", t0 + 2000).allowed);
		// 4th within 1 hour to same destination blocked
		SmsGuardHelper.GuardResult r4 = SmsGuardHelper.checkAndRecordSms(null, "+15550001111", t0 + 3000);
		assertFalse(r4.allowed);
		assertTrue(r4.reason.contains("hourly"));

		// Other numbers can still send until global 10/day cap is reached
		for (int i = 2; i <= 8; i++)
		{
			assertTrue("Expected global allowance #" + (3 + i),
					SmsGuardHelper.checkAndRecordSms(null, "+1555000222" + i, t0 + 5000).allowed);
		}
		// 11th global message on same day blocked
		SmsGuardHelper.GuardResult r11 = SmsGuardHelper.checkAndRecordSms(null, "+15559998888", t0 + 6000);
		assertFalse(r11.allowed);
		assertTrue(r11.reason.contains("daily"));
	}

	@Test
	public void callControl_answerDelayClampsToThirtySeconds()
	{
		assertEquals(0, CallControlAction.clampAnswerDelaySeconds(-3));
		assertEquals(0, CallControlAction.clampAnswerDelaySeconds(0));
		assertEquals(15, CallControlAction.clampAnswerDelaySeconds(15));
		assertEquals(30, CallControlAction.clampAnswerDelaySeconds(30));
		assertEquals(30, CallControlAction.clampAnswerDelaySeconds(99));
		assertEquals(10, CallControlAction.clampDelaySeconds(99));
	}

	@Test
	public void externalIntentAllowlist_enforcesHardeningModes()
	{
		String self = "io.github.guptha0.automation";
		assertFalse(Actions.isExternalIntentTargetAllowed(HardeningMode.PARANOID, self, self, "com.termux"));
		assertFalse(Actions.isExternalIntentTargetAllowed(HardeningMode.HARDENED, self, "", "com.termux"));
		assertFalse(Actions.isExternalIntentTargetAllowed(HardeningMode.HARDENED, self, "com.evil.app", "com.termux"));
		assertTrue(Actions.isExternalIntentTargetAllowed(HardeningMode.HARDENED, self, self, ""));
		assertTrue(Actions.isExternalIntentTargetAllowed(HardeningMode.HARDENED, self, "com.termux", "com.termux, org.example"));
		assertTrue(Actions.isExternalIntentTargetAllowed(HardeningMode.STANDARD, self, "com.other.app", ""));
	}

	@Test
	public void openUrl_requiresHttpsAndOptInAndBlocksParanoid()
	{
		assertFalse(AudioAndDeviceActions.isHttpsOpenUrlAllowed("http://example.com", true, HardeningMode.HARDENED));
		assertFalse(AudioAndDeviceActions.isHttpsOpenUrlAllowed("javascript:alert(1)", true, HardeningMode.HARDENED));
		assertFalse(AudioAndDeviceActions.isHttpsOpenUrlAllowed("file:///etc/hosts", true, HardeningMode.HARDENED));
		assertFalse(AudioAndDeviceActions.isHttpsOpenUrlAllowed("https://user@example.com", true, HardeningMode.HARDENED));
		assertFalse(AudioAndDeviceActions.isHttpsOpenUrlAllowed("https://example.com", false, HardeningMode.HARDENED));
		assertFalse(AudioAndDeviceActions.isHttpsOpenUrlAllowed("https://example.com", true, HardeningMode.PARANOID));
		assertTrue(AudioAndDeviceActions.isHttpsOpenUrlAllowed("https://example.com/status", true, HardeningMode.HARDENED));
	}

	@Test
	public void sensitiveActionClassification_matchesPolicy()
	{
		assertTrue(Action.Action_Enum.termuxCommand.isSensitiveAction());
		assertTrue(Action.Action_Enum.sendTextMessage.isSensitiveAction());
		assertTrue(Action.Action_Enum.localBridge.isSensitiveAction());
		assertTrue(Action.Action_Enum.triggerUrl.isSensitiveAction());
		assertTrue(Action.Action_Enum.startOtherActivity.isSensitiveAction());
		assertTrue(Action.Action_Enum.sendBroadcast.isSensitiveAction());
		assertTrue(Action.Action_Enum.runExecutable.isSensitiveAction());
		assertTrue(Action.Action_Enum.openUrl.isSensitiveAction());

		assertFalse(Action.Action_Enum.waitBeforeNextAction.isSensitiveAction());
		assertFalse(Action.Action_Enum.toggleFlashlight.isSensitiveAction());
		assertFalse(Action.Action_Enum.writeLogEntry.isSensitiveAction());
		assertFalse(Action.Action_Enum.vibrate.isSensitiveAction());
	}
}
