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

import java.util.List;

import static org.junit.Assert.*;

/**
 * Phase 9 tests: 7 RuleTemplatesLibrary presets validation & safe defaults,
 * and DoctorDiagnosticsHelper privacy redaction.
 */
public class Phase9DiagnosticsTemplatesTest
{
	@Test
	public void templatesLibrary_containsSevenValidSafeDefaultTemplates()
	{
		List<RuleTemplatesLibrary.TemplateSpec> templates = RuleTemplatesLibrary.getTemplates();
		assertEquals(7, templates.size());

		for (RuleTemplatesLibrary.TemplateSpec spec : templates)
		{
			Rule r = spec.builder.build();
			assertNotNull(r.getName());
			assertFalse(r.getName().trim().isEmpty());
			assertFalse("Templates MUST install disabled by default for review", r.isRuleActive());
			assertFalse("Each template needs at least one trigger", r.getTriggerSet().isEmpty());
			assertFalse("Each template needs at least one action", r.getActionSet().isEmpty());

			// Verify dry-run sequence succeeds cleanly without throwing
			ActionSequencer.ExecutionContext ctx = new ActionSequencer.ExecutionContext();
			ctx.ruleName = r.getName();
			ctx.dryRun = true;
			ActionSequencer.SequenceResult seq = ActionSequencer.runSequenceSync(null, r.getActionSet(), ctx, null, null);
			assertEquals(r.getActionSet().size(), seq.traces.size());
		}
	}

	@Test
	public void doctorDiagnostics_redactsPhoneNumbersAndSecrets()
	{
		String dirty = "Caller: +15559876543, token=abc12345secret, x-bridge-token: deadbeef01, bearer xyz999";
		String clean = DoctorDiagnosticsHelper.redactSensitiveDiagnosticFields(dirty);
		assertFalse(clean.contains("5559876543"));
		assertFalse(clean.contains("abc12345secret"));
		assertFalse(clean.contains("deadbeef01"));
		assertFalse(clean.contains("xyz999"));
		assertTrue(clean.contains("<REDACTED_NUMBER>"));
		assertTrue(clean.contains("<REDACTED>"));
	}
}
