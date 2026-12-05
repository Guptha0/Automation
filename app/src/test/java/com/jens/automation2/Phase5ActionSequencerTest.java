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

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/**
 * Phase 5 tests: ActionSequencer execution ordering, wait cancellation on CALL_STATE_IDLE,
 * guaranteed finally/cleanup steps, FailurePolicy CONTINUE/STOP/RUN_CLEANUP, single-concurrent
 * call-screening mutex, per-action timeouts, 50-action cap, and non-recursive placeholders.
 */
public class Phase5ActionSequencerTest
{
	private static Action makeAction(Action.Action_Enum type, String param2)
	{
		Action a = new Action();
		a.setAction(type);
		a.setParameter2(param2);
		return a;
	}

	@Test
	public void sequenceRunsMainAndCleanupStepsInOrder()
	{
		List<Action> actions = new ArrayList<>();
		actions.add(makeAction(Action.Action_Enum.answerPhoneCall, "0"));
		Action cleanup = makeAction(Action.Action_Enum.setSpeakerphone, "false");
		cleanup.setCleanupStep(true);
		actions.add(cleanup);
		actions.add(makeAction(Action.Action_Enum.localBridge, "screen"));

		ActionSequencer.ExecutionContext ctx = new ActionSequencer.ExecutionContext();
		ctx.ruleName = "OrderTest";

		List<String> executed = new ArrayList<>();
		ActionSequencer.SequenceResult res = ActionSequencer.runSequenceSync(
				null, actions, ctx, null, (action, c, h) -> {
					executed.add(action.getAction().name() + ":" + action.isCleanupStep());
					return true;
				});

		assertTrue(res.completed);
		assertEquals(3, executed.size());
		assertEquals("answerPhoneCall:false", executed.get(0));
		assertEquals("localBridge:false", executed.get(1));
		assertEquals("setSpeakerphone:true", executed.get(2));
	}

	@Test
	public void waitCancelledMidWayByCallIdleStillExecutesCleanup() throws Exception
	{
		List<Action> actions = new ArrayList<>();
		actions.add(makeAction(Action.Action_Enum.waitBeforeNextAction, "5000"));
		actions.add(makeAction(Action.Action_Enum.localBridge, "should_not_run"));
		Action cleanup = makeAction(Action.Action_Enum.setSpeakerphone, "false");
		cleanup.setCleanupStep(true);
		actions.add(cleanup);

		ActionSequencer.ExecutionContext ctx = new ActionSequencer.ExecutionContext();
		ctx.isCallScreeningRule = true;
		ctx.ruleName = "CancelWaitTest";

		CountDownLatch waitStarted = new CountDownLatch(1);
		List<String> executed = new ArrayList<>();
		final ActionSequencer.SequenceResult[] holder = new ActionSequencer.SequenceResult[1];

		Thread t = new Thread(() -> holder[0] = ActionSequencer.runSequenceSync(
				null, actions, ctx, null, (action, c, h) -> {
					if (action.getAction() == Action.Action_Enum.waitBeforeNextAction)
					{
						waitStarted.countDown();
						return h.awaitMillis(5000L);
					}
					executed.add(action.getAction().name());
					return true;
				}));
		t.start();

		assertTrue(waitStarted.await(2, TimeUnit.SECONDS));
		Thread.sleep(60L);
		int cancelled = ActionSequencer.cancelActiveCallSequences("CALL_STATE_IDLE");
		assertEquals(1, cancelled);

		t.join(2000L);
		assertNotNull(holder[0]);
		assertTrue(holder[0].cancelled);
		assertEquals("CALL_STATE_IDLE", holder[0].cancelReason);
		assertTrue("Should abort fast (<2000ms) instead of sleeping full 5s", holder[0].totalDurationMs < 2000L);
		assertFalse("Post-wait main step must not run after cancel", executed.contains("localBridge"));
		assertTrue("Cleanup step MUST execute after cancel", executed.contains("setSpeakerphone"));
	}

	@Test
	public void failurePolicies_continueVsStopVsRunCleanup()
	{
		// RUN_CLEANUP aborts remaining main actions and runs cleanup steps
		List<Action> runCleanupActions = new ArrayList<>();
		Action failing = makeAction(Action.Action_Enum.localBridge, "fail");
		failing.setFailurePolicy(ActionSequencer.FailurePolicy.RUN_CLEANUP);
		runCleanupActions.add(failing);
		runCleanupActions.add(makeAction(Action.Action_Enum.createNotification, "skipped"));
		Action cleanup = makeAction(Action.Action_Enum.setSpeakerphone, "cleanup");
		cleanup.setCleanupStep(true);
		runCleanupActions.add(cleanup);

		List<String> ran = new ArrayList<>();
		ActionSequencer.SequenceResult r1 = ActionSequencer.runSequenceSync(
				null, runCleanupActions, new ActionSequencer.ExecutionContext(), null,
				(a, c, h) -> {
					if ("fail".equals(a.getParameter2()))
						throw new RuntimeException("bridge boom");
					ran.add(a.getParameter2());
					return true;
				});
		assertTrue(r1.abortedOnFailure);
		assertFalse(ran.contains("skipped"));
		assertTrue(ran.contains("cleanup"));

		// CONTINUE proceeds to next main action after exception
		List<Action> continueActions = new ArrayList<>();
		Action contFail = makeAction(Action.Action_Enum.localBridge, "fail");
		contFail.setFailurePolicy(ActionSequencer.FailurePolicy.CONTINUE);
		continueActions.add(contFail);
		continueActions.add(makeAction(Action.Action_Enum.createNotification, "kept"));
		List<String> ran2 = new ArrayList<>();
		ActionSequencer.SequenceResult r2 = ActionSequencer.runSequenceSync(
				null, continueActions, new ActionSequencer.ExecutionContext(), null,
				(a, c, h) -> {
					if ("fail".equals(a.getParameter2()))
						throw new RuntimeException("transient");
					ran2.add(a.getParameter2());
					return true;
				});
		assertFalse(r2.abortedOnFailure);
		assertTrue(ran2.contains("kept"));
	}

	@Test
	public void callScreeningMutexRejectsConcurrentCallSequence() throws Exception
	{
		CountDownLatch lockEntered = new CountDownLatch(1);
		CountDownLatch releaseLock = new CountDownLatch(1);

		ActionSequencer.ExecutionContext ctx1 = new ActionSequencer.ExecutionContext();
		ctx1.isCallScreeningRule = true;
		List<Action> list1 = new ArrayList<>();
		list1.add(makeAction(Action.Action_Enum.answerPhoneCall, "0"));

		Thread first = new Thread(() -> ActionSequencer.runSequenceSync(
				null, list1, ctx1, null, (a, c, h) -> {
					lockEntered.countDown();
					releaseLock.await(2, TimeUnit.SECONDS);
					return true;
				}));
		first.start();
		assertTrue(lockEntered.await(2, TimeUnit.SECONDS));

		ActionSequencer.ExecutionContext ctx2 = new ActionSequencer.ExecutionContext();
		ctx2.isCallScreeningRule = true;
		ActionSequencer.SequenceResult res2 = ActionSequencer.runSequenceSync(
				null, list1, ctx2, null, (a, c, h) -> true);
		assertTrue("Second concurrent call screening sequence must skip safely", res2.skippedByMutex);

		releaseLock.countDown();
		first.join(2000L);

		// Mutex released -> next sequential call succeeds
		ActionSequencer.SequenceResult res3 = ActionSequencer.runSequenceSync(
				null, list1, ctx2, null, (a, c, h) -> true);
		assertFalse(res3.skippedByMutex);
		assertTrue(res3.completed);
	}

	@Test
	public void perActionTimeoutAndMaxActionCapEnforced()
	{
		List<Action> actions = new ArrayList<>();
		Action slow = makeAction(Action.Action_Enum.localBridge, "slow");
		slow.setTimeoutMs(80L);
		slow.setFailurePolicy(ActionSequencer.FailurePolicy.CONTINUE);
		actions.add(slow);
		for (int i = 0; i < 60; i++)
			actions.add(makeAction(Action.Action_Enum.vibrate, "10"));

		AtomicInteger count = new AtomicInteger(0);
		ActionSequencer.SequenceResult res = ActionSequencer.runSequenceSync(
				null, actions, new ActionSequencer.ExecutionContext(), null,
				(a, c, h) -> {
					if ("slow".equals(a.getParameter2()))
						Thread.sleep(600L);
					else
						count.incrementAndGet();
					return true;
				});

		assertEquals("TIMEOUT", res.traces.get(0).status);
		assertEquals("Capped at 50 actions (1 timeout + 49 vibrate)", 49, count.get());
		assertEquals("SKIPPED", res.traces.get(res.traces.size() - 1).status);
	}

	@Test
	public void placeholderSubstitutionIsSinglePassAndSafe()
	{
		ActionSequencer.ExecutionContext ctx = new ActionSequencer.ExecutionContext();
		ctx.callerNumber = "+15551234567";
		ctx.callerName = "Alice {rule_name}";
		ctx.ruleName = "ScreenUnknown";
		ctx.intent = "delivery";
		ctx.urgency = 2;
		ctx.summary = "Package outside\n{caller}";
		ctx.outcome = "SCREENED";
		ctx.timestampMs = 1_700_000_000_000L;

		String tmpl = "Call {caller} ({caller_name}) rule={rule_name} [{intent}/U{urgency}] {outcome}: {summary}";
		String rendered = ActionSequencer.substitutePlaceholders(tmpl, ctx);

		assertTrue(rendered.contains("+15551234567"));
		// Value containing "{rule_name}" or "{caller}" MUST remain literal data (not recursively expanded)
		assertTrue(rendered.contains("Alice {rule_name}"));
		assertTrue(rendered.contains("Package outside {caller}"));
		assertTrue(rendered.contains("[delivery/U2] SCREENED"));
	}
}
