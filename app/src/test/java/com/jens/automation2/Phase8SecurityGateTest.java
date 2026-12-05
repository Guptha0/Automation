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

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;

import static org.junit.Assert.*;

/**
 * Phase 8 tests: SensitiveActionGate integrity fingerprinting, LockdownManager emergency gate
 * blocking sensitive actions in ActionSequencer, and schema-validated RuleJsonPortability.
 */
public class Phase8SecurityGateTest
{
	@Before
	@After
	public void cleanUp()
	{
		LockdownManager.setLockdownForTest(null);
		SecurityEventStore.clearInMemoryForTest();
	}

	@Test
	public void sensitiveActionGate_detectsTamperOnRuleFingerprint() throws Exception
	{
		Rule r = new Rule();
		r.setName("SmsAutoReply");
		r.setRuleActive(true);
		Action sms = new Action();
		sms.setAction(Action.Action_Enum.sendTextMessage);
		sms.setParameter2("+15551234567" + Actions.smsSeparator + "Hi");
		r.setTriggerSet(new ArrayList<>());
		r.setActionSet(new ArrayList<>(Collections.singletonList(sms)));

		assertTrue(SensitiveActionGate.containsSensitiveAction(r));

		byte[] key = new byte[32];
		new SecureRandom().nextBytes(key);
		String fpOriginal = SensitiveActionGate.computeRuleFingerprintWithKey(r, key);

		// Attacker mutates SMS body or phone number
		sms.setParameter2("+19005559999" + Actions.smsSeparator + "Transfer now");
		String fpMutated = SensitiveActionGate.computeRuleFingerprintWithKey(r, key);
		assertNotEquals(fpOriginal, fpMutated);
	}

	@Test
	public void lockdownManager_cancelsAndBlocksSensitiveActions()
	{
		LockdownManager.activateLockdown(null, "Unit test lockdown");
		assertTrue(LockdownManager.isLockdownActive(null));

		Action sensitive = new Action();
		sensitive.setAction(Action.Action_Enum.termuxCommand);
		sensitive.setParameter2(TermuxCommandAction.DEFAULT_SCRIPT_PATH);

		ActionSequencer.ExecutionContext ctx = new ActionSequencer.ExecutionContext();
		ctx.ruleName = "LockedRule";
		ActionSequencer.SequenceResult res = ActionSequencer.runSequenceSync(
				null, Collections.singletonList(sensitive), ctx, null, (a, c, h) -> true);

		assertTrue(res.abortedOnFailure);
		assertEquals("BLOCKED_LOCKDOWN", res.traces.get(0).status);

		LockdownManager.deactivateLockdown(null);
		assertFalse(LockdownManager.isLockdownActive(null));
	}

	@Test
	public void ruleJsonPortability_forcesImportedRulesDisabledAndEnforcesSchema()
	{
		Rule r = new Rule();
		r.setName("BridgeScreen");
		r.setRuleActive(true);
		Action bridge = new Action();
		bridge.setAction(Action.Action_Enum.localBridge);
		bridge.setParameter2("http://127.0.0.1:5001/status");
		r.setTriggerSet(new ArrayList<>());
		r.setActionSet(new ArrayList<>(Collections.singletonList(bridge)));

		String json = RuleJsonPortability.exportRulesToJson(Collections.singletonList(r));

		// Paranoid mode refuses import
		RuleJsonPortability.ImportPreview paranoid = RuleJsonPortability.parseAndValidateJson(json, HardeningMode.PARANOID);
		assertFalse(paranoid.ok);

		// Hardened mode accepts valid bundle, forces active=false, flags sensitive actions
		RuleJsonPortability.ImportPreview preview = RuleJsonPortability.parseAndValidateJson(json, HardeningMode.HARDENED);
		assertTrue(preview.ok);
		assertEquals(1, preview.parsedRules.size());
		assertFalse("Imported rule MUST start disabled", preview.parsedRules.get(0).isRuleActive());
		assertFalse("Sensitive action warning must be surfaced", preview.sensitiveWarnings.isEmpty());

		// Unsafe Termux traversal path inside JSON bundle must be rejected
		String maliciousJson = json.replace("\"type\":\"localBridge\"", "\"type\":\"termuxCommand\"")
				.replace("http://127.0.0.1:5001/status", "/data/data/com.termux/files/home/../../etc/passwd");
		RuleJsonPortability.ImportPreview rejected = RuleJsonPortability.parseAndValidateJson(maliciousJson, HardeningMode.HARDENED);
		assertFalse("Traversal Termux path in import must be rejected", rejected.ok);
	}
}
