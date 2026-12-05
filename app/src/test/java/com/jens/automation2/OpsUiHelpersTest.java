// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for Ops Console UI helpers: sparklines/metrics aggregation,
 * Screening Log Explorer filtering & date bucketing, Security Posture scoring,
 * Rule Simulator parsing/evaluation, and relative age formatting.
 */
public class OpsUiHelpersTest
{
	private static final long DAY_MS = 86_400_000L;

	@Test
	public void opsMetrics_computes7DaySparklinesAndAvgDuration()
	{
		long now = 1_700_000_000_000L;
		List<CallScreeningLogDb.LogEntry> logs = new ArrayList<>();

		CallScreeningLogDb.LogEntry today = new CallScreeningLogDb.LogEntry();
		today.id = 1;
		today.timestamp = now - 60_000L;
		today.callerNumber = "+14085550100";
		today.outcome = CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED;
		today.intent = "delivery";
		today.transcript = "ai: hi\ncaller: parcel\nai: thanks";
		logs.add(today);

		CallScreeningLogDb.LogEntry blockedYesterday = new CallScreeningLogDb.LogEntry();
		blockedYesterday.id = 2;
		blockedYesterday.timestamp = now - DAY_MS - 60_000L;
		blockedYesterday.callerNumber = "+14085550199";
		blockedYesterday.outcome = CallScreeningLogDb.OUTCOME_REJECTED;
		blockedYesterday.intent = "spam";
		logs.add(blockedYesterday);

		OpsMetricsHelper.OverviewMetrics m = OpsMetricsHelper.compute(logs, now);
		assertEquals(1, m.screenedToday);
		assertEquals(1, m.spamBlocked);
		assertEquals(4, m.estimatedMinutesSaved);
		assertEquals(21, m.avgScreeningSeconds); // 3 transcript lines * 7s
		assertEquals(1, m.screened7d[6]);
		assertEquals(1, m.blocked7d[5]);
	}

	@Test
	public void logExplorerFilter_filtersAndGroupsByDate()
	{
		long now = 1_700_000_000_000L;
		List<CallScreeningLogDb.LogEntry> logs = new ArrayList<>();

		CallScreeningLogDb.LogEntry e1 = new CallScreeningLogDb.LogEntry();
		e1.id = 10;
		e1.timestamp = now - 30_000L;
		e1.callerNumber = "+919876543210";
		e1.contactStatus = CallScreeningLogDb.CONTACT_UNKNOWN;
		e1.outcome = CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED;
		e1.intent = "urgent";
		e1.urgency = 3;
		e1.summary = "Hospital callback";
		logs.add(e1);

		CallScreeningLogDb.LogEntry e2 = new CallScreeningLogDb.LogEntry();
		e2.id = 11;
		e2.timestamp = now - (3 * DAY_MS);
		e2.callerNumber = "+18005551212";
		e2.contactStatus = CallScreeningLogDb.CONTACT_SAVED;
		e2.outcome = CallScreeningLogDb.OUTCOME_SKIPPED_SAVED_CONTACT;
		e2.intent = "personal";
		e2.urgency = 0;
		logs.add(e2);

		LogExplorerFilterHelper.FilterCriteria c = new LogExplorerFilterHelper.FilterCriteria();
		c.query = "hospital";
		c.minUrgency = 2;
		c.dateRangeDays = 1;
		c.contactFilter = "UNKNOWN";
		assertTrue(c.isFiltered());

		List<LogExplorerFilterHelper.LogListItem> grouped = LogExplorerFilterHelper.buildGroupedItems(logs, c, now);
		assertEquals(2, grouped.size());
		assertTrue(grouped.get(0).isHeader);
		assertEquals("TODAY", grouped.get(0).dateLabel);
		assertFalse(grouped.get(1).isHeader);
		assertEquals(10L, grouped.get(1).entry.id);
	}

	@Test
	public void securityPosture_computesWeightedScore()
	{
		List<SecurityPostureEvaluator.CheckItem> allPass = Arrays.asList(
				new SecurityPostureEvaluator.CheckItem("Keys", "K1", "", "", SecurityPostureEvaluator.CheckState.PASS, SecurityPostureEvaluator.FixTarget.NONE),
				new SecurityPostureEvaluator.CheckItem("Net", "N1", "", "", SecurityPostureEvaluator.CheckState.PASS, SecurityPostureEvaluator.FixTarget.NONE)
		);
		assertEquals(100, SecurityPostureEvaluator.computeScore(allPass));

		List<SecurityPostureEvaluator.CheckItem> mixed = Arrays.asList(
				new SecurityPostureEvaluator.CheckItem("Keys", "K1", "", "", SecurityPostureEvaluator.CheckState.PASS, SecurityPostureEvaluator.FixTarget.NONE),
				new SecurityPostureEvaluator.CheckItem("Net", "N1", "", "", SecurityPostureEvaluator.CheckState.WARN, SecurityPostureEvaluator.FixTarget.NONE),
				new SecurityPostureEvaluator.CheckItem("Sign", "S1", "", "", SecurityPostureEvaluator.CheckState.FAIL, SecurityPostureEvaluator.FixTarget.NONE)
		);
		assertEquals(50, SecurityPostureEvaluator.computeScore(mixed));
	}

	@Test
	public void ruleSimulator_handlesTimeParsingAndDecision()
	{
		assertEquals(870, RuleSimulatorHelper.parseTimeToMinute("14:30", 0));
		assertEquals(120, RuleSimulatorHelper.parseTimeToMinute("invalid", 120));

		RuleEngine.Decision panicDecision = RuleSimulatorHelper.simulate(
				null, "+14085550199", false, false, 1, 870,
				true, "", "", "+140*", false, 0b1111111, 0, 1439, false, 50, true
		);
		assertEquals(RuleEngine.Outcome.SKIP, panicDecision.outcome);
		assertEquals("SKIP", RuleSimulatorHelper.formatDecisionHeadline(panicDecision));
	}

	@Test
	public void telemetryAgeFormatting_formatsRangesCleanly()
	{
		long now = 1_700_000_000_000L;
		assertEquals("never", PipelineTelemetryStore.formatAgeShort(0L, now));
		assertEquals("15s ago", PipelineTelemetryStore.formatAgeShort(now - 15_000L, now));
		assertEquals("3m ago", PipelineTelemetryStore.formatAgeShort(now - 180_000L, now));
		assertEquals("2h ago", PipelineTelemetryStore.formatAgeShort(now - 7_200_000L, now));
	}
}
