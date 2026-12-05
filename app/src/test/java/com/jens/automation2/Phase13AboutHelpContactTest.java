// SPDX-License-Identifier: GPL-3.0-or-later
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

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.*;

/**
 * Verifies Contact Us mailto payload builder, redaction guarantees, bridge state labeling,
 * empty project_url gating, and offline assets/NOTICE/LICENSE/PRIVACY consistency.
 */
public class Phase13AboutHelpContactTest
{
	@Test
	public void testMailtoSubjectCoversAllFourCategories()
	{
		assertEquals("Automation v2.1.0-hardened - Feedback",
				ContactUsHelper.buildSubject("2.1.0-hardened", ContactUsHelper.Category.FEEDBACK));
		assertEquals("Automation v2.1.0-hardened - Bug report",
				ContactUsHelper.buildSubject("2.1.0-hardened", ContactUsHelper.Category.BUG_REPORT));
		assertEquals("Automation v2.1.0-hardened - Security report",
				ContactUsHelper.buildSubject("2.1.0-hardened", ContactUsHelper.Category.SECURITY_REPORT));
		assertEquals("Automation v2.1.0-hardened - Question",
				ContactUsHelper.buildSubject("2.1.0-hardened", ContactUsHelper.Category.QUESTION));
	}

	@Test
	public void testMailtoDefaultBodyHasNoDeviceModelAndNoDiagnosticsUnlessOptedIn()
	{
		ContactUsHelper.MailtoSpec spec = ContactUsHelper.buildMailtoSpec(
				"cluieii@proton.me",
				"2.1.0-hardened",
				ContactUsHelper.Category.BUG_REPORT,
				"15",
				35,
				"",
				null
		);

		assertEquals("mailto:", spec.uriString);
		assertEquals("cluieii@proton.me", spec.toAddress);
		assertTrue(spec.body.contains("What happened:"));
		assertTrue(spec.body.contains("Steps to reproduce:"));
		assertTrue(spec.body.contains("What I expected:"));
		assertTrue(spec.body.contains("App version: 2.1.0-hardened"));
		assertTrue(spec.body.contains("Android: 15 (API 35)"));
		assertFalse(spec.body.contains("Device model:"));
		assertFalse(spec.body.contains("[Redacted Diagnostic Summary]"));
		assertFalse(spec.body.contains("security/advisories"));
	}

	@Test
	public void testSecurityCategoryIncludesReminderAndRedactsAnyAccidentalSecretsOrPhones()
	{
		String dirtyDiag = "Hardening mode: hardened\nCaller: +1-555-234-5678\nX-Bridge-Token: abcdef0123456789";
		ContactUsHelper.MailtoSpec spec = ContactUsHelper.buildMailtoSpec(
				"cluieii@proton.me",
				"2.1.0-hardened",
				ContactUsHelper.Category.SECURITY_REPORT,
				"15",
				35,
				"",
				dirtyDiag
		);

		assertTrue(spec.body.contains("Do NOT include secrets"));
		assertTrue(spec.body.contains("[Redacted Diagnostic Summary]"));
		assertFalse(spec.body.contains("555-234-5678"));
		assertFalse(spec.body.contains("abcdef0123456789"));
		assertTrue(spec.body.contains("<REDACTED>"));
		assertTrue(spec.body.contains("<REDACTED_NUMBER>"));
	}

	@Test
	public void testDescribeBridgeStateValues()
	{
		assertEquals("online", DoctorDiagnosticsHelper.describeBridgeState(true, "3.0.0-hardened", 12345L));
		assertEquals("untrusted", DoctorDiagnosticsHelper.describeBridgeState(false, "", 12345L));
		assertEquals("offline", DoctorDiagnosticsHelper.describeBridgeState(false, "", 0L));
	}

	@Test
	public void testBundledOfflineAssetsExistAndPreserveUpstreamNotices() throws Exception
	{
		Path assetsDir = Paths.get("src", "main", "assets");
		if (!Files.isDirectory(assetsDir))
			assetsDir = Paths.get("app", "src", "main", "assets");

		String lic = new String(Files.readAllBytes(assetsDir.resolve("LICENSE.txt")), StandardCharsets.UTF_8);
		String notice = new String(Files.readAllBytes(assetsDir.resolve("NOTICE.txt")), StandardCharsets.UTF_8);
		String privacy = new String(Files.readAllBytes(assetsDir.resolve("PRIVACY.txt")), StandardCharsets.UTF_8);
		String changelog = new String(Files.readAllBytes(assetsDir.resolve("CHANGELOG_HIGHLIGHTS.txt")), StandardCharsets.UTF_8);

		assertTrue(lic.contains("ABSOLUTELY NO WARRANTY"));
		assertTrue(lic.contains("Jens Schröder"));
		assertTrue(lic.contains("Modifications Copyright (C) 2026 C V PRAJWAL GUPTHA"));

		assertTrue(notice.contains("Jens Schröder"));
		assertTrue(notice.contains("libsuperuser"));
		assertTrue(notice.contains("Termux is a separate independent application"));

		assertTrue(privacy.contains("127.0.0.1"));
		assertTrue(privacy.contains("call_screening_log.db"));
		assertFalse(changelog.trim().isEmpty());
	}
}
