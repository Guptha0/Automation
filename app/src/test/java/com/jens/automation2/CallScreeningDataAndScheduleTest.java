// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for DB migrations, retention purge logic, dashboard aggregation,
 * v2 session JSON parsing, and exhaustive RuleEngine branches.
 */
public class CallScreeningDataAndScheduleTest
{
	@Test
	public void dbMigration_v1ToV4_generatesNonDestructiveAlterStatements()
	{
		List<String> fromV1 = CallScreeningLogDb.getMigrationStatements(1);
		assertEquals(6, fromV1.size());
		assertTrue(fromV1.get(0).contains("ADD COLUMN encrypted"));
		assertTrue(fromV1.get(1).contains("ADD COLUMN intent"));
		assertTrue(fromV1.get(2).contains("ADD COLUMN urgency"));
		assertTrue(fromV1.get(3).contains("ADD COLUMN summary"));
		assertTrue(fromV1.get(4).contains("ADD COLUMN transcript"));
		assertTrue(fromV1.get(5).contains("execution_traces"));

		List<String> fromV2 = CallScreeningLogDb.getMigrationStatements(2);
		assertEquals(5, fromV2.size());
		List<String> fromV3 = CallScreeningLogDb.getMigrationStatements(3);
		assertEquals(1, fromV3.size());
		assertTrue(fromV3.get(0).contains("execution_traces"));
		assertTrue(CallScreeningLogDb.getMigrationStatements(4).isEmpty());
	}

	@Test
	public void retentionPurgeLogic_respectsDaysAndNever()
	{
		long now = 1_700_000_000_000L;
		long fiveDaysAgo = now - (5L * 86400_000L);
		long tenDaysAgo = now - (10L * 86400_000L);
		long fortyDaysAgo = now - (40L * 86400_000L);

		assertFalse(CallScreeningLogDb.isTimestampExpired(fiveDaysAgo, 7, now));
		assertTrue(CallScreeningLogDb.isTimestampExpired(tenDaysAgo, 7, now));
		assertFalse(CallScreeningLogDb.isTimestampExpired(tenDaysAgo, 30, now));
		assertTrue(CallScreeningLogDb.isTimestampExpired(fortyDaysAgo, 30, now));
		assertFalse(CallScreeningLogDb.isTimestampExpired(fortyDaysAgo, 90, now));
		assertFalse(CallScreeningLogDb.isTimestampExpired(0L, 0, now)); // 0 = never purge
	}

	@Test
	public void dashboardStats_aggregatesTodayWeekSpamAndRecent5()
	{
		long now = 1_700_000_000_000L;
		List<CallScreeningLogDb.LogEntry> logs = new ArrayList<>();
		for (int i = 0; i < 7; i++)
		{
			CallScreeningLogDb.LogEntry e = new CallScreeningLogDb.LogEntry();
			e.id = i + 1;
			e.callerNumber = "+9100000" + i;
			e.timestamp = (i == 0) ? now - 3600_000L : now - (3L * 86400_000L);
			e.outcome = (i < 4) ? CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED : CallScreeningLogDb.OUTCOME_REJECTED;
			e.intent = (i >= 4) ? "spam" : "delivery";
			logs.add(e);
		}

		CallScreeningLogDb.DashboardStats stats = CallScreeningLogDb.computeDashboardStats(logs, now);
		assertEquals(1, stats.screenedToday);
		assertEquals(4, stats.screenedWeek);
		assertEquals(3, stats.spamBlocked);
		assertEquals(14, stats.estimatedMinutesSaved);
		assertEquals(5, stats.recentCalls.size());
	}

	@Test
	public void logEntryJsonSerialization_includesV2Fields()
	{
		CallScreeningLogDb.LogEntry entry = new CallScreeningLogDb.LogEntry();
		entry.id = 9;
		entry.timestamp = 1700000000000L;
		entry.callerNumber = "+919988776655";
		entry.contactStatus = CallScreeningLogDb.CONTACT_UNKNOWN;
		entry.bridgeState = "ON";
		entry.outcome = CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED;
		entry.intent = "delivery";
		entry.urgency = 2;
		entry.summary = "Package at gate";
		entry.transcript = "[1s] caller: parcel";

		String json = entry.toJson().toString();
		assertTrue(json.contains("\"intent\":\"delivery\""));
		assertTrue(json.contains("\"urgency\":2"));
		assertTrue(json.contains("\"summary\":\"Package at gate\""));
	}

	@Test
	public void sessionSnapshotParser_parsesTranscriptIntentAndUrgency()
	{
		String payload = "{\"state\":\"done\",\"intent\":\"urgent\",\"urgency\":3,"
				+ "\"summary\":\"Hospital emergency\",\"transcript\":[{\"t\":1.2,\"who\":\"ai\",\"text\":\"Hello\"},{\"t\":2.5,\"who\":\"caller\",\"text\":\"Urgent\"}]}";
		BridgeSessionManager.SessionSnapshot snap = BridgeSessionManager.parseSessionSnapshotJson(payload);
		assertTrue(snap.ok);
		assertEquals("done", snap.state);
		assertEquals("urgent", snap.intent);
		assertEquals(3, snap.urgency);
		assertEquals("Hospital emergency", snap.summary);
		assertTrue(snap.formattedTranscript.contains("[1.2s] ai: Hello"));
		assertTrue(snap.formattedTranscript.contains("[2.5s] caller: Urgent"));
	}

	@Test
	public void ruleEngine_exhaustiveEdgeBranches()
	{
		// Null input fail-open
		assertEquals(RuleEngine.Outcome.SKIP, RuleEngine.evaluate(null).outcome);

		// Bridge toggle OFF fails open
		RuleEngine.ScreeningInput off = new RuleEngine.ScreeningInput();
		off.consentAccepted = true;
		off.bridgeReachable = true;
		off.bridgeScreeningEnabled = false;
		assertEquals(RuleEngine.Outcome.SKIP, RuleEngine.evaluate(off).outcome);

		// VIP beats Blocklist when present in both
		RuleEngine.ScreeningInput vipWins = new RuleEngine.ScreeningInput();
		vipWins.consentAccepted = true;
		vipWins.callerNumber = "+919876543210";
		vipWins.allowlist.add("+919876543210");
		vipWins.blocklist.add("+919876543210");
		assertEquals(RuleEngine.Outcome.RING_THROUGH, RuleEngine.evaluate(vipWins).outcome);

		// Invalid regex in spam list never crashes engine
		RuleEngine.ScreeningInput badRegex = new RuleEngine.ScreeningInput();
		badRegex.consentAccepted = true;
		badRegex.bridgeReachable = true;
		badRegex.bridgeScreeningEnabled = true;
		badRegex.callerNumber = "12345";
		badRegex.spamPatterns.add("^[unclosed");
		assertEquals(RuleEngine.Outcome.ANSWER_AND_SCREEN, RuleEngine.evaluate(badRegex).outcome);

		// All 7 weekday schedule checks
		for (int day = 0; day < 7; day++)
		{
			assertTrue(RuleEngine.isWithinSchedule(1 << day, 8 * 60, 18 * 60, day, 10 * 60));
			assertFalse(RuleEngine.isWithinSchedule(~(1 << day) & 0x7F, 8 * 60, 18 * 60, day, 10 * 60));
		}
		assertFalse(RuleEngine.isWithinSchedule(0b1111111, 0, 1439, -1, 100));
		assertFalse(RuleEngine.isWithinSchedule(0b1111111, 0, 1439, 7, 100));
	}

	@Test
	public void scheduleBoundaryMinutes_exactStartAndEndIncluded()
	{
		assertTrue(RuleEngine.isWithinSchedule(1, 0, 0, 0, 0));
		assertTrue(RuleEngine.isWithinSchedule(1, 1439, 1439, 0, 1439));
		assertFalse(RuleEngine.isWithinSchedule(1, 540, 1020, 0, 539));
		assertTrue(RuleEngine.isWithinSchedule(1, 540, 1020, 0, 540));
		assertTrue(RuleEngine.isWithinSchedule(1, 540, 1020, 0, 1020));
		assertFalse(RuleEngine.isWithinSchedule(1, 540, 1020, 0, 1021));
	}

	@Test
	public void listMatching_handlesStripCountryPlusAndComments()
	{
		List<String> list = CallScreeningConfigStore.parseMultilineList("# comment\n+919876543210\n\n140*");
		assertEquals(2, list.size());
		assertTrue(RuleEngine.matchesList("919876543210", list));
		assertTrue(RuleEngine.matchesList("140888999", list));
		assertFalse(RuleEngine.matchesList("+919999999999", list));
	}

	@Test
	public void ruleEngine_priorityOrder_panicBeatsEverything()
	{
		RuleEngine.ScreeningInput in = new RuleEngine.ScreeningInput();
		in.panicDisabled = true;
		in.consentAccepted = true;
		in.callerNumber = "140999";
		in.blocklist.add("140999");
		assertEquals(RuleEngine.Outcome.SKIP, RuleEngine.evaluate(in).outcome);
	}

	@Test
	public void ruleEngine_blocklistOverridesUnknownOnlyContacts()
	{
		RuleEngine.ScreeningInput in = new RuleEngine.ScreeningInput();
		in.consentAccepted = true;
		in.unknownOnlyMode = true;
		in.inContacts = true;
		in.callerNumber = "+919111122222";
		in.blocklist.add("+919111122222");
		assertEquals(RuleEngine.Outcome.REJECT, RuleEngine.evaluate(in).outcome);
	}

	@Test
	public void ruleEngine_unknownOnlyAllowsSavedContactsBypassRepeatCheck()
	{
		RuleEngine.ScreeningInput in = new RuleEngine.ScreeningInput();
		in.consentAccepted = true;
		in.unknownOnlyMode = true;
		in.inContacts = true;
		in.repeatCallCountInWindow = 5;
		assertEquals(RuleEngine.Outcome.SKIP, RuleEngine.evaluate(in).outcome);
	}

	@Test
	public void ruleEngine_dailyCapZeroMeansUnlimited()
	{
		RuleEngine.ScreeningInput in = new RuleEngine.ScreeningInput();
		in.consentAccepted = true;
		in.bridgeReachable = true;
		in.bridgeScreeningEnabled = true;
		in.dailyCap = 0;
		in.callsScreenedToday = 9999;
		assertEquals(RuleEngine.Outcome.ANSWER_AND_SCREEN, RuleEngine.evaluate(in).outcome);
	}

	@Test
	public void ruleEngine_calendarBusyAllowsScreeningWhenBusy()
	{
		RuleEngine.ScreeningInput in = new RuleEngine.ScreeningInput();
		in.consentAccepted = true;
		in.bridgeReachable = true;
		in.bridgeScreeningEnabled = true;
		in.onlyWhenCalendarBusy = true;
		in.calendarBusyNow = true;
		assertEquals(RuleEngine.Outcome.ANSWER_AND_SCREEN, RuleEngine.evaluate(in).outcome);
	}

	@Test
	public void ruleEngine_dndAllowsScreeningWhenDndActive()
	{
		RuleEngine.ScreeningInput in = new RuleEngine.ScreeningInput();
		in.consentAccepted = true;
		in.bridgeReachable = true;
		in.bridgeScreeningEnabled = true;
		in.dndAwareOnlyScreenInDnd = true;
		in.dndActiveNow = true;
		assertEquals(RuleEngine.Outcome.ANSWER_AND_SCREEN, RuleEngine.evaluate(in).outcome);
	}

	@Test
	public void ruleEngine_spoofPassedClearsSpoofRiskFlag()
	{
		RuleEngine.ScreeningInput in = new RuleEngine.ScreeningInput();
		in.consentAccepted = true;
		in.bridgeReachable = true;
		in.bridgeScreeningEnabled = true;
		in.verificationStatus = RuleEngine.VerificationStatus.PASSED;
		RuleEngine.Decision d = RuleEngine.evaluate(in);
		assertFalse(d.spoofRisk);
		assertEquals(RuleEngine.Outcome.ANSWER_AND_SCREEN, d.outcome);
	}

	@Test
	public void repeatTracker_shortNumbersAndEmptyHandledSafely()
	{
		RepeatCallerTracker tracker = new RepeatCallerTracker();
		assertEquals(1, tracker.recordCallAndCount("", 5, 1000L));
		assertEquals(0, tracker.peekCount("", 5, 1000L));
		assertEquals(1, tracker.recordCallAndCount("1234", 5, 1000L));
		assertEquals(2, tracker.recordCallAndCount("1234", 5, 2000L));
		tracker.clear();
		assertEquals(0, tracker.peekCount("1234", 5, 3000L));
	}

	@Test
	public void dashboardStats_emptyOrNullHandledGracefully()
	{
		CallScreeningLogDb.DashboardStats s1 = CallScreeningLogDb.computeDashboardStats(null, 1000L);
		assertEquals(0, s1.screenedToday);
		assertEquals(0, s1.spamBlocked);
		CallScreeningLogDb.DashboardStats s2 = CallScreeningLogDb.computeDashboardStats(new ArrayList<>(), 1000L);
		assertTrue(s2.recentCalls.isEmpty());
	}

	@Test
	public void sessionParser_handlesInvalidAndMinimalJson()
	{
		BridgeSessionManager.SessionSnapshot blank = BridgeSessionManager.parseSessionSnapshotJson("");
		assertFalse(blank.ok);
		BridgeSessionManager.SessionSnapshot active = BridgeSessionManager.parseSessionSnapshotJson("{\"state\":\"active\",\"intent\":\"delivery\",\"urgency\":1}");
		assertTrue(active.ok);
		assertEquals("active", active.state);
		assertEquals("", active.formattedTranscript);
	}

	@Test
	public void configStore_joinMultilineListRoundTrip()
	{
		List<String> items = CallScreeningConfigStore.parseMultilineList("a\nb\nc");
		assertEquals("a\nb\nc", CallScreeningConfigStore.joinMultilineList(items));
		assertEquals("", CallScreeningConfigStore.joinMultilineList(new ArrayList<>()));
	}
}
