// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RuleEngineTest
{
	private RuleEngine.ScreeningInput baseEligible()
	{
		RuleEngine.ScreeningInput in = new RuleEngine.ScreeningInput();
		in.callerNumber = "+919900112233";
		in.inContacts = false;
		in.consentAccepted = true;
		in.panicDisabled = false;
		in.bridgeReachable = true;
		in.bridgeScreeningEnabled = true;
		return in;
	}

	@Test
	public void panicDisabled_skipsScreening()
	{
		RuleEngine.ScreeningInput in = baseEligible();
		in.panicDisabled = true;
		RuleEngine.Decision d = RuleEngine.evaluate(in);
		assertEquals(RuleEngine.Outcome.SKIP, d.outcome);
		assertTrue(d.reason.contains("Panic"));
	}

	@Test
	public void consentNotAccepted_skipsScreening()
	{
		RuleEngine.ScreeningInput in = baseEligible();
		in.consentAccepted = false;
		RuleEngine.Decision d = RuleEngine.evaluate(in);
		assertEquals(RuleEngine.Outcome.SKIP, d.outcome);
	}

	@Test
	public void vipAllowlist_alwaysRingsThrough()
	{
		RuleEngine.ScreeningInput in = baseEligible();
		in.allowlist.add("+919900112233");
		RuleEngine.Decision d = RuleEngine.evaluate(in);
		assertEquals(RuleEngine.Outcome.RING_THROUGH, d.outcome);
	}

	@Test
	public void blocklist_alwaysRejects()
	{
		RuleEngine.ScreeningInput in = baseEligible();
		in.blocklist.add("+9199001122*");
		RuleEngine.Decision d = RuleEngine.evaluate(in);
		assertEquals(RuleEngine.Outcome.REJECT, d.outcome);
	}

	@Test
	public void offlineSpamPattern_rejectsPrefixAndRegex()
	{
		RuleEngine.ScreeningInput in = baseEligible();
		in.callerNumber = "+91140888777";
		in.spamPatterns.add("+91140*");
		assertEquals(RuleEngine.Outcome.REJECT, RuleEngine.evaluate(in).outcome);

		RuleEngine.ScreeningInput regexIn = baseEligible();
		regexIn.callerNumber = "140999111";
		regexIn.spamPatterns.add("^140\\d+$");
		assertEquals(RuleEngine.Outcome.REJECT, RuleEngine.evaluate(regexIn).outcome);
	}

	@Test
	public void unknownOnly_skipsSavedContacts()
	{
		RuleEngine.ScreeningInput in = baseEligible();
		in.unknownOnlyMode = true;
		in.inContacts = true;
		assertEquals(RuleEngine.Outcome.SKIP, RuleEngine.evaluate(in).outcome);

		in.unknownOnlyMode = false;
		assertEquals(RuleEngine.Outcome.ANSWER_AND_SCREEN, RuleEngine.evaluate(in).outcome);
	}

	@Test
	public void repeatCallerEscalation_ringsThroughUrgent()
	{
		RuleEngine.ScreeningInput in = baseEligible();
		in.repeatCallCountInWindow = 2;
		in.repeatCallerThreshold = 2;
		RuleEngine.Decision d = RuleEngine.evaluate(in);
		assertEquals(RuleEngine.Outcome.RING_THROUGH, d.outcome);
		assertTrue(d.reason.contains("Repeat caller"));
	}

	@Test
	public void scheduleAndOvernightWrapAround_handledAccurately()
	{
		// Same-day window 09:00..17:00
		assertTrue(RuleEngine.isWithinSchedule(0b1111111, 9 * 60, 17 * 60, 1, 12 * 60));
		assertFalse(RuleEngine.isWithinSchedule(0b1111111, 9 * 60, 17 * 60, 1, 20 * 60));
		// Day bitmask excludes day 1
		assertFalse(RuleEngine.isWithinSchedule(0b1111101, 9 * 60, 17 * 60, 1, 12 * 60));
		// Overnight 22:00..07:00
		assertTrue(RuleEngine.isWithinSchedule(0b1111111, 22 * 60, 7 * 60, 2, 23 * 60));
		assertTrue(RuleEngine.isWithinSchedule(0b1111111, 22 * 60, 7 * 60, 2, 6 * 60));
		assertFalse(RuleEngine.isWithinSchedule(0b1111111, 22 * 60, 7 * 60, 2, 14 * 60));
	}

	@Test
	public void calendarAndDndAndLimits_enforced()
	{
		RuleEngine.ScreeningInput calIn = baseEligible();
		calIn.onlyWhenCalendarBusy = true;
		calIn.calendarBusyNow = false;
		assertEquals(RuleEngine.Outcome.SKIP, RuleEngine.evaluate(calIn).outcome);

		RuleEngine.ScreeningInput dndIn = baseEligible();
		dndIn.dndAwareOnlyScreenInDnd = true;
		dndIn.dndActiveNow = false;
		assertEquals(RuleEngine.Outcome.SKIP, RuleEngine.evaluate(dndIn).outcome);

		RuleEngine.ScreeningInput capIn = baseEligible();
		capIn.dailyCap = 10;
		capIn.callsScreenedToday = 10;
		assertEquals(RuleEngine.Outcome.RING_THROUGH, RuleEngine.evaluate(capIn).outcome);

		RuleEngine.ScreeningInput concIn = baseEligible();
		concIn.activeSessionCount = 1;
		assertEquals(RuleEngine.Outcome.RING_THROUGH, RuleEngine.evaluate(concIn).outcome);
	}

	@Test
	public void spoofVerificationFailed_flagsSpoofRiskAndRespectsRejectToggle()
	{
		RuleEngine.ScreeningInput in = baseEligible();
		in.verificationStatus = RuleEngine.VerificationStatus.FAILED;
		RuleEngine.Decision flagged = RuleEngine.evaluate(in);
		assertTrue(flagged.spoofRisk);
		assertEquals(RuleEngine.Outcome.ANSWER_AND_SCREEN, flagged.outcome);

		in.rejectOnSpoofFailed = true;
		RuleEngine.Decision rejected = RuleEngine.evaluate(in);
		assertTrue(rejected.spoofRisk);
		assertEquals(RuleEngine.Outcome.REJECT, rejected.outcome);
	}

	@Test
	public void bridgeOffline_failsOpen()
	{
		RuleEngine.ScreeningInput in = baseEligible();
		in.bridgeReachable = false;
		RuleEngine.Decision d = RuleEngine.evaluate(in);
		assertEquals(RuleEngine.Outcome.SKIP, d.outcome);
		assertTrue(d.reason.contains("Bridge Offline"));
	}

	@Test
	public void repeatCallerTracker_prunesExpiredWindow()
	{
		RepeatCallerTracker tracker = new RepeatCallerTracker();
		long t0 = 1_000_000_000L;
		assertEquals(1, tracker.recordCallAndCount("+91 9876543210", 5, t0));
		assertEquals(2, tracker.recordCallAndCount("9876543210", 5, t0 + 120_000L));
		// 6 minutes after t0, first call expired (t0 + 360_000L)
		assertEquals(2, tracker.recordCallAndCount("+91-9876543210", 5, t0 + 360_000L));
		assertEquals(1, tracker.peekCount("+919876543210", 5, t0 + 600_000L));
		assertEquals(0, tracker.peekCount("+919876543210", 5, t0 + 700_000L));
	}
}
