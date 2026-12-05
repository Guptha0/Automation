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
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

/**
 * Phase 12: Attacker-style fuzz, boundary, and fail-closed verification tests across
 * SSRF/NetGuard, Termux sanitization, HKDF domain separation, RuleStoreCrypto tamper detection,
 * HybridLogCrypto RSA key mismatch, SensitiveActionGate fingerprints, JSON import safety,
 * single-pass placeholder non-recursiveness, Doctor PII redaction, and RuleTemplatesLibrary.
 */
public class Phase12AdversarialVerificationTest
{
	@Test
	public void testNetGuardRejectsObfuscatedLoopbackAndExternalInHardened()
	{
		String[] maliciousUrls = new String[]{
				"http://2130706433:5001/v3/status",
				"http://0x7f000001:5001/v3/status",
				"http://0177.0.0.1:5001/v3/status",
				"http://[::ffff:127.0.0.1]:5001/v3/status",
				"http://attacker@127.0.0.1:5001/v3/status",
				"http://127.0.0.1.evil.example:5001/v3/status",
				"https://evil.example/exfil",
				"javascript:alert(1)",
				"file:///etc/passwd"
		};

		for (String url : maliciousUrls)
		{
			NetGuard.Decision dec = NetGuard.checkUrl(url, true, "api.trusted.example", HardeningMode.HARDENED);
			assertFalse("Expected URL to be blocked: " + url, dec.allowed);
		}

		// Loopback remains permitted, and explicit HTTPS allowlisted domain allowed only in STANDARD/HARDENED when enabled
		assertTrue(NetGuard.checkUrl("http://127.0.0.1:49152/v3/status", false, "", HardeningMode.PARANOID).allowed);
		assertTrue(NetGuard.checkUrl("https://api.trusted.example/hook", true, "api.trusted.example", HardeningMode.HARDENED).allowed);
		assertFalse(NetGuard.checkUrl("https://api.trusted.example/hook", true, "api.trusted.example", HardeningMode.PARANOID).allowed);
	}

	@Test
	public void testTermuxFuzzTraversalAndMetacharacterSanitization()
	{
		String[] badPaths = new String[]{
				null,
				"",
				"/data/data/com.termux/files/home/call_screener/%2e%2e/evil.sh",
				"/data/data/com.termux/files/home/call_screener/.hidden.sh",
				"/data/data/com.termux/files/home/call_screener/a\0b.sh",
				"/data/data/com.termux/files/home/call_screener/sub\\handler.sh",
				"/data/data/com.termux/files/home/call_screener/handler.sh;whoami"
		};
		for (String path : badPaths)
		{
			assertNull("Path should be rejected: " + path, TermuxCommandAction.validateAndNormalizeScriptPath(path));
		}

		String dirty = "hello;rm -rf /|`id`$(whoami)\n\r\\foo>bar<baz";
		String sanitized = TermuxCommandAction.sanitizeArgument(dirty);
		assertFalse(sanitized.contains(";"));
		assertFalse(sanitized.contains("|"));
		assertFalse(sanitized.contains("`"));
		assertFalse(sanitized.contains("$("));
		assertFalse(sanitized.contains("\n"));
		assertFalse(sanitized.contains("\\"));

		StringBuilder longArg = new StringBuilder();
		for (int i = 0; i < 600; i++)
			longArg.append('x');
		assertEquals(TermuxCommandAction.MAX_ARG_LENGTH, TermuxCommandAction.sanitizeArgument(longArg.toString()).length());
	}

	@Test
	public void testBridgeSignerHkdfSeparationAndConstantTimeCompare()
	{
		String secret = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
		byte[] reqKey = BridgeSigner.deriveRequestKey(secret.getBytes(StandardCharsets.UTF_8));
		byte[] respKey = BridgeSigner.deriveResponseKey(secret.getBytes(StandardCharsets.UTF_8));
		assertEquals(32, reqKey.length);
		assertEquals(32, respKey.length);
		assertFalse("Request and response keys must be cryptographically separated", Arrays.equals(reqKey, respKey));

		assertTrue(BridgeSigner.constantTimeEquals("abcdef", "abcdef"));
		assertFalse(BridgeSigner.constantTimeEquals("abcdef", "abcdee"));
		assertFalse(BridgeSigner.constantTimeEquals("abcdef", "abcde"));
		assertFalse(BridgeSigner.constantTimeEquals(null, "abcdef"));
	}

	@Test
	public void testRuleStoreCryptoDetectsCiphertextAndMacTampering() throws Exception
	{
		byte[] aesKey = new byte[32];
		byte[] hmacKey = new byte[32];
		byte[] iv = new byte[12];
		Arrays.fill(aesKey, (byte) 0x11);
		Arrays.fill(hmacKey, (byte) 0x22);
		Arrays.fill(iv, (byte) 0x33);

		String xml = "<xml><rule name=\"test\" active=\"false\"/></xml>";
		String env = RuleStoreCrypto.encryptAndMacWithRawKeys(aesKey, hmacKey, iv, xml);
		assertTrue(RuleStoreCrypto.isEncryptedEnvelope(env));
		assertEquals(xml, RuleStoreCrypto.verifyAndDecryptWithRawKeys(aesKey, hmacKey, env));

		// Flip one Base64 character near the middle of the envelope -> MUST throw
		char[] mutated = env.toCharArray();
		int idx = mutated.length / 2;
		mutated[idx] = mutated[idx] == 'A' ? 'B' : 'A';
		boolean rejected = false;
		try
		{
			RuleStoreCrypto.verifyAndDecryptWithRawKeys(aesKey, hmacKey, new String(mutated));
		}
		catch (GeneralSecurityException expected)
		{
			rejected = true;
		}
		assertTrue("Tampered RULEENC1 envelope must fail verification", rejected);

		// Wrong HMAC key -> MUST throw
		byte[] wrongHmac = new byte[32];
		Arrays.fill(wrongHmac, (byte) 0x99);
		boolean wrongKeyRejected = false;
		try
		{
			RuleStoreCrypto.verifyAndDecryptWithRawKeys(aesKey, wrongHmac, env);
		}
		catch (GeneralSecurityException expected)
		{
			wrongKeyRejected = true;
		}
		assertTrue(wrongKeyRejected);
	}

	@Test
	public void testHybridLogCryptoRejectsWrongPrivateKeyAndCorruption() throws Exception
	{
		KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
		kpg.initialize(2048);
		KeyPair kp1 = kpg.generateKeyPair();
		KeyPair kp2 = kpg.generateKeyPair();

		String secretTranscript = "Caller asked about invoice #9912";
		String sealed = HybridLogCrypto.sealWithPublicKey(kp1.getPublic(), secretTranscript);
		assertTrue(HybridLogCrypto.isHybridEncrypted(sealed));
		assertEquals(secretTranscript, HybridLogCrypto.unsealWithPrivateKey(kp1.getPrivate(), sealed));

		boolean wrongPrivRejected = false;
		try
		{
			HybridLogCrypto.unsealWithPrivateKey(kp2.getPrivate(), sealed);
		}
		catch (GeneralSecurityException expected)
		{
			wrongPrivRejected = true;
		}
		assertTrue("Wrong RSA private key must fail unsealing", wrongPrivRejected);
	}

	@Test
	public void testSensitiveActionGateFingerprintDetectsSilentMutation() throws Exception
	{
		Rule rule = new Rule();
		rule.setName("Alert On Call");
		rule.setRuleActive(true);
		Action act = new Action();
		act.setAction(Action.Action_Enum.sendTextMessage);
		act.setParameter2("+15551234567" + Action.actionParameter2Split + "Safe alert");
		rule.setActionSet(new java.util.ArrayList<>(Collections.singletonList(act)));

		byte[] key = "unit-test-hmac-key-material-32by".getBytes(StandardCharsets.UTF_8);
		String fpBefore = SensitiveActionGate.computeRuleFingerprintWithKey(rule, key);

		// Mutate SMS body silently without updating fingerprint
		act.setParameter2("+15551234567" + Action.actionParameter2Split + "Injected exfil body");
		String fpAfter = SensitiveActionGate.computeRuleFingerprintWithKey(rule, key);
		assertNotEquals("Rule fingerprint must detect silent action parameter tampering", fpBefore, fpAfter);
	}

	@Test
	public void testRuleJsonPortabilityStripsActiveAndRejectsParanoid()
	{
		String json = "{\"schema_version\":1,\"rules\":[{\"name\":\"Imported\",\"active\":true,\"triggers\":[],\"actions\":[{\"type\":\"waitBeforeNextAction\",\"param1\":true,\"param2\":\"2000\"}]}]}";
		RuleJsonPortability.ImportPreview hardened = RuleJsonPortability.parseAndValidateJson(json, HardeningMode.HARDENED);
		assertTrue(hardened.error, hardened.ok);
		assertEquals(1, hardened.parsedRules.size());
		assertFalse("Imported rules must start DISABLED", hardened.parsedRules.get(0).isRuleActive());

		RuleJsonPortability.ImportPreview paranoid = RuleJsonPortability.parseAndValidateJson(json, HardeningMode.PARANOID);
		assertFalse("PARANOID mode must reject JSON imports", paranoid.ok);

		String noiseJson = "{\"schema_version\":1,\"rules\":[{\"name\":\"Bad\",\"active\":false,\"triggers\":[{\"type\":\"noiseLevel\",\"param1\":true}],\"actions\":[]}]}";
		assertFalse("Retired noiseLevel trigger must be rejected", RuleJsonPortability.parseAndValidateJson(noiseJson, HardeningMode.HARDENED).ok);

		RuleJsonPortability.ImportPreview malformed = RuleJsonPortability.parseAndValidateJson("not-json", HardeningMode.HARDENED);
		assertFalse(malformed.ok);
	}

	@Test
	public void testActionSequencerSinglePassPlaceholdersDoNotRecurse()
	{
		ActionSequencer.ExecutionContext ctx = new ActionSequencer.ExecutionContext();
		ctx.callerNumber = "+15559998888";
		ctx.callerName = "Evil {caller} Name";
		ctx.ruleName = "Screening Rule";

		String output = ActionSequencer.substitutePlaceholders("Hi {caller_name} from {rule_name}", ctx);
		assertEquals("Hi Evil {caller} Name from Screening Rule", output);
	}

	@Test
	public void testDoctorRedactionScrubsSecretsAndPhoneNumbers()
	{
		String dirty = "X-Bridge-Token: deadbeef1234567890abcdef token=\"abcd1234efgh\" caller=+1-555-867-5309 Bearer mySecretJwt.aaa.bbb";
		String clean = DoctorDiagnosticsHelper.redactSensitiveDiagnosticFields(dirty);
		assertFalse(clean.contains("deadbeef1234567890abcdef"));
		assertFalse(clean.contains("abcd1234efgh"));
		assertFalse(clean.contains("555-867-5309"));
		assertFalse(clean.contains("mySecretJwt"));
		assertTrue(clean.contains("<REDACTED>"));
		assertTrue(clean.contains("<REDACTED_NUMBER>"));
	}

	@Test
	public void testRuleTemplatesLibraryProvidesSevenValidDisabledPresets()
	{
		List<RuleTemplatesLibrary.TemplateSpec> templates = RuleTemplatesLibrary.getTemplates();
		assertEquals(7, templates.size());
		for (RuleTemplatesLibrary.TemplateSpec spec : templates)
		{
			Rule r = spec.builder.build();
			assertNotNull(r.getName());
			assertFalse("Template rules must start disabled: " + spec.id, r.isRuleActive());
			assertNotNull(r.getTriggerSet());
			assertFalse("Template must have trigger: " + spec.id, r.getTriggerSet().isEmpty());
			assertNotNull(r.getActionSet());
			assertFalse("Template must have actions: " + spec.id, r.getActionSet().isEmpty());
		}
	}
}
