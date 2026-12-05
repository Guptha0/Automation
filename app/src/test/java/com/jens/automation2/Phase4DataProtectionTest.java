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

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.util.List;

import static org.junit.Assert.*;

/**
 * Phase 4 tests: RULEENC1 Encrypt-then-MAC rule store + tamper quarantine,
 * HYB1 RSA-OAEP + AES-GCM hybrid log crypto, DB v4 migration SQL, and UI number masking.
 */
public class Phase4DataProtectionTest
{
	@Before
	public void setUp()
	{
		Settings.hardeningMode = HardeningMode.HARDENED.getId();
		SecurityEventStore.clearInMemoryForTest();
		XmlFileInterface.ruleCollection.clear();
		Rule.getRuleCollection().clear();
	}

	@After
	public void tearDown()
	{
		Settings.hardeningMode = HardeningMode.HARDENED.getId();
		SecurityEventStore.clearInMemoryForTest();
		XmlFileInterface.ruleCollection.clear();
		Rule.getRuleCollection().clear();
	}

	@Test
	public void ruleStoreCrypto_roundTripAndTamperRejection() throws Exception
	{
		byte[] aesKey = new byte[32];
		byte[] hmacKey = new byte[32];
		byte[] iv = new byte[12];
		SecureRandom sr = new SecureRandom();
		sr.nextBytes(aesKey);
		sr.nextBytes(hmacKey);
		sr.nextBytes(iv);

		String xml = "<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><Automation><RuleCollection /></Automation>";
		String envelope = RuleStoreCrypto.encryptAndMacWithRawKeys(aesKey, hmacKey, iv, xml);
		assertTrue(RuleStoreCrypto.isEncryptedEnvelope(envelope));

		String decoded = RuleStoreCrypto.verifyAndDecryptWithRawKeys(aesKey, hmacKey, envelope);
		assertEquals(xml, decoded);

		// Bit-flip tamper in payload must be rejected deterministically
		String body = envelope.substring(RuleStoreCrypto.PREFIX_V1.length());
		char flip = (body.charAt(body.length() / 2) == 'A') ? 'B' : 'A';
		String tampered = RuleStoreCrypto.PREFIX_V1 + body.substring(0, body.length() / 2) + flip + body.substring(body.length() / 2 + 1);
		try
		{
			RuleStoreCrypto.verifyAndDecryptWithRawKeys(aesKey, hmacKey, tampered);
			fail("Tampered RULEENC1 envelope must fail MAC/GCM check");
		}
		catch (GeneralSecurityException expected)
		{
			assertNotNull(expected.getMessage());
		}
	}

	@Test
	public void tamperedRuleStoreQuarantinesAllRulesAndLogsHighEvent()
	{
		Rule activeRule = new Rule();
		activeRule.setName("SensitiveRule");
		activeRule.setRuleActive(true);
		Rule.getRuleCollection().add(activeRule);

		String badEnvelope = RuleStoreCrypto.PREFIX_V1 + "AAAA";
		String result = XmlFileInterface.verifyOrQuarantineEnvelope(null, badEnvelope, env -> {
			throw new GeneralSecurityException("MAC mismatch");
		});

		assertNull(result);
		assertTrue("Tampered rule store must clear all rules", Rule.getRuleCollection().isEmpty());
		assertFalse("Tampered rule reference must be deactivated", activeRule.isRuleActive());
		List<SecurityEventStore.SecurityEvent> events = SecurityEventStore.getRecent(null, 10);
		assertFalse(events.isEmpty());
		assertEquals("RULE_STORE_TAMPERED", events.get(0).type);
		assertEquals(SecurityEventStore.Severity.HIGH, events.get(0).severity);
	}

	@Test
	public void hybridLogCrypto_rsaOaepAesGcmRoundTripAndTamperRejection() throws Exception
	{
		KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
		kpg.initialize(2048);
		KeyPair kp = kpg.generateKeyPair();

		String secret = "Caller +15551234567: Please leave package at door";
		String sealed = HybridLogCrypto.sealWithPublicKey(kp.getPublic(), secret);
		assertTrue(HybridLogCrypto.isHybridEncrypted(sealed));

		String unsealed = HybridLogCrypto.unsealWithPrivateKey(kp.getPrivate(), sealed);
		assertEquals(secret, unsealed);

		// Wrong key fails closed
		KeyPair wrongKp = kpg.generateKeyPair();
		try
		{
			HybridLogCrypto.unsealWithPrivateKey(wrongKp.getPrivate(), sealed);
			fail("Wrong RSA private key must fail unseal");
		}
		catch (GeneralSecurityException expected)
		{
			assertNotNull(expected);
		}
	}

	@Test
	public void callScreeningLogDb_v4MigrationCreatesExecutionTraces()
	{
		List<String> stmts = CallScreeningLogDb.getMigrationStatements(3);
		boolean hasTracesTable = false;
		for (String sql : stmts)
		{
			if (sql.contains("execution_traces"))
				hasTracesTable = true;
		}
		assertTrue(hasTracesTable);
	}

	@Test
	public void maskPhoneAndParanoidDisplayRedaction()
	{
		assertEquals("+15*******67", Miscellaneous.maskPhoneSafe("+15551234567"));
		assertEquals("****", Miscellaneous.maskPhoneSafe("1234"));
		assertEquals("Private / Unknown", Miscellaneous.maskPhoneSafe("Private / Unknown"));

		Settings.hardeningMode = HardeningMode.HARDENED.getId();
		assertEquals("+15551234567", Miscellaneous.maskPhoneForDisplay("+15551234567"));

		Settings.hardeningMode = HardeningMode.PARANOID.getId();
		assertEquals("+15*******67", Miscellaneous.maskPhoneForDisplay("+15551234567"));
	}
}
