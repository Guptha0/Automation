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

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

/**
 * Phase 10 tests: Action.copyAction() preservation of policy/timeout/cleanup flags,
 * and SecurityPostureEvaluator score computation.
 */
public class Phase10SecurityCenterTest
{
	@Test
	public void actionCopy_preservesAllExecutionMetadata()
	{
		Action orig = new Action();
		orig.setAction(Action.Action_Enum.localBridge);
		orig.setParameter1(true);
		orig.setParameter2("http://127.0.0.1:5001/status");
		orig.setTimeoutMs(8500L);
		orig.setFailurePolicy(ActionSequencer.FailurePolicy.RUN_CLEANUP);
		orig.setCleanupStep(true);

		Action cloned = orig.copyAction();
		assertNotSame(orig, cloned);
		assertEquals(orig.getAction(), cloned.getAction());
		assertEquals(orig.getParameter1(), cloned.getParameter1());
		assertEquals(orig.getParameter2(), cloned.getParameter2());
		assertEquals(8500L, cloned.getTimeoutMs());
		assertEquals(ActionSequencer.FailurePolicy.RUN_CLEANUP, cloned.getFailurePolicy());
		assertTrue(cloned.isCleanupStep());
	}

	@Test
	public void securityPostureScore_computesWeightedPercentage()
	{
		assertEquals(0, SecurityPostureEvaluator.computeScore(Collections.emptyList()));
		int score = SecurityPostureEvaluator.computeScore(Arrays.asList(
				new SecurityPostureEvaluator.CheckItem("Cat", "A", "", "", SecurityPostureEvaluator.CheckState.PASS, SecurityPostureEvaluator.FixTarget.NONE),
				new SecurityPostureEvaluator.CheckItem("Cat", "B", "", "", SecurityPostureEvaluator.CheckState.WARN, SecurityPostureEvaluator.FixTarget.NONE),
				new SecurityPostureEvaluator.CheckItem("Cat", "C", "", "", SecurityPostureEvaluator.CheckState.FAIL, SecurityPostureEvaluator.FixTarget.NONE)
		));
		// (2 + 1 + 0) / 6 = 50%
		assertEquals(50, score);
	}
}
