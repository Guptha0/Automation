// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Security boundary unit tests covering HMAC-SHA256 bridge auth v2, loopback URL
 * enforcement against attack vectors, Termux allowlist/sanitizer fuzzing, and AES-GCM logs.
 */
public class BridgeSignerAndSecurityTest
{
	@Test
	public void hmac_getRequestEmptyBody_matchesExactSha256()
	{
		String emptyHash = BridgeSigner.sha256Hex(new byte[0]);
		assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", emptyHash);
		String canonical = BridgeSigner.buildCanonicalString("get", "/v2/status", 1700000100L, "abcdef0123456789abcdef0123456789", null);
		assertTrue(canonical.startsWith("GET\n/v2/status\n1700000100\n"));
		assertTrue(canonical.endsWith("\n" + emptyHash));
	}

	@Test
	public void hmac_signatureChangesOnMethodPathTimestampNonceOrBody()
	{
		byte[] b1 = "{\"enabled\":true}".getBytes(StandardCharsets.UTF_8);
		byte[] b2 = "{\"enabled\":false}".getBytes(StandardCharsets.UTF_8);
		String base = BridgeSigner.signHmacSha256Hex("tok", "POST", "/v2/sessions", 100L, "aa", b1);
		assertNotEquals(base, BridgeSigner.signHmacSha256Hex("tok", "GET", "/v2/sessions", 100L, "aa", b1));
		assertNotEquals(base, BridgeSigner.signHmacSha256Hex("tok", "POST", "/v2/status", 100L, "aa", b1));
		assertNotEquals(base, BridgeSigner.signHmacSha256Hex("tok", "POST", "/v2/sessions", 101L, "aa", b1));
		assertNotEquals(base, BridgeSigner.signHmacSha256Hex("tok", "POST", "/v2/sessions", 100L, "bb", b1));
		assertNotEquals(base, BridgeSigner.signHmacSha256Hex("tok", "POST", "/v2/sessions", 100L, "aa", b2));
		assertNotEquals(base, BridgeSigner.signHmacSha256Hex("other", "POST", "/v2/sessions", 100L, "aa", b1));
	}

	@Test
	public void hmac_emptyOrNullToken_returnsEmptyString()
	{
		assertEquals("", BridgeSigner.signHmacSha256Hex("", "GET", "/", 1L, "n", new byte[0]));
		assertEquals("", BridgeSigner.signHmacSha256Hex(null, "GET", "/", 1L, "n", new byte[0]));
	}

	@Test
	public void hmac_nonceUniqueness()
	{
		String n1 = BridgeSigner.generateNonceHex();
		String n2 = BridgeSigner.generateNonceHex();
		assertEquals(32, n1.length());
		assertEquals(32, n2.length());
		assertNotEquals(n1, n2);
	}

	@Test
	public void loopback_acceptsValidLoopbackCidrAndIpv6AndLocalhost()
	{
		String[] valid = new String[]{
				"http://127.0.0.1:5001/v2/status",
				"http://127.0.0.0:5001/status",
				"http://127.255.255.254:8080/x",
				"http://127.1.2.3/path",
				"https://localhost:5001/v2/sessions",
				"http://localhost/status",
				"http://[::1]:5001/v2/status",
				"http://[0:0:0:0:0:0:0:1]:5001/status"
		};
		for (String url : valid)
			assertTrue("Expected valid loopback: " + url, LocalBridgeAction.isLoopbackUrl(url));
	}

	@Test
	public void loopback_rejectsAllAttackVectors()
	{
		String[] attacks = new String[]{
				null,
				"",
				"   ",
				"http://127.0.0.1@evil.com:5001/status",
				"http://localhost@192.168.1.1/status",
				"http://admin:secret@127.0.0.1:5001/status",
				"http://127.0.0.1:abc/status",
				"http://127.0.0.1:0/status",
				"http://127.0.0.1:65536/status",
				"http://127.0.0.1:/status",
				"http://0177.0.0.1:5001/status",
				"http://127.00.0.1:5001/status",
				"http://0x7f.0.0.1:5001/status",
				"http://2130706433:5001/status",
				"http://[::ffff:127.0.0.1]:5001/status",
				"http://128.0.0.1:5001/status",
				"http://126.255.255.255:5001/status",
				"http://127.0.0.256:5001/status",
				"http://localhost.evil.com:5001/status",
				"http://10.0.0.1:5001/status",
				"http://0.0.0.0:5001/status",
				"http://127.0.0.1:5001/status\r\nInjected: yes",
				"ftp://127.0.0.1:5001/status",
				"javascript://127.0.0.1/alert(1)",
				"http://[::1/status"
		};
		for (String url : attacks)
			assertFalse("Expected attack rejected: " + url, LocalBridgeAction.isLoopbackUrl(url));
	}

	@Test
	public void termuxAllowlist_acceptsSafeSubpathsAndRejectsEscapes()
	{
		assertNotNull(TermuxCommandAction.validateAndNormalizeScriptPath("/data/data/com.termux/files/home/call_screener/handler.sh"));
		assertNotNull(TermuxCommandAction.validateAndNormalizeScriptPath("/data/data/com.termux/files/home/call_screener/sub/v2_handler.sh"));

		String[] badPaths = new String[]{
				null,
				"",
				"/data/data/com.termux/files/home/handler.sh",
				"/data/data/com.termux/files/home/ai_mobile_bridge/screen_call.sh",
				"/data/data/com.termux/files/home/call_screener/../handler.sh",
				"/data/data/com.termux/files/home/call_screener/./handler.sh",
				"/data/data/com.termux/files/home/call_screener/run.py",
				"/data/data/com.termux/files/home/call_screener/run.sh\0.txt",
				"/data/data/com.termux/files/home/call_screener/bad name.sh",
				"/data/data/com.termux/files/home/call_screener/bad;id.sh",
				"/etc/passwd"
		};
		for (String p : badPaths)
			assertNull("Expected blocked path: " + p, TermuxCommandAction.validateAndNormalizeScriptPath(p));
	}

	@Test
	public void sanitizerFuzzTable_stripsMetacharactersAndEnforcesLengthCap()
	{
		String[] fuzzArgs = new String[]{
				"; rm -rf /",
				"| cat /etc/shadow",
				"& reboot",
				"$(whoami)",
				"`id`",
				"> /tmp/x",
				"< /etc/hosts",
				"arg\ninjected",
				"arg\rinjected",
				"arg\tinjected",
				"arg\\escaped",
				"arg\0null"
		};
		for (String f : fuzzArgs)
		{
			assertTrue("Unsafe char should be flagged: " + f, TermuxCommandAction.containsUnsafeShellChars(f));
			String cleaned = TermuxCommandAction.sanitizeArgument(f);
			assertFalse("Sanitized output must not contain unsafe chars: " + cleaned, TermuxCommandAction.containsUnsafeShellChars(cleaned));
		}

		// Length cap enforcement
		StringBuilder longArg = new StringBuilder();
		for (int i = 0; i < 400; i++)
			longArg.append('A');
		assertEquals(TermuxCommandAction.MAX_ARG_LENGTH, TermuxCommandAction.sanitizeArgument(longArg.toString()).length());
	}

	@Test
	public void phoneSanitizerFuzzTable_allowsOnlySafeDialCharsAndMax32()
	{
		assertEquals("", Miscellaneous.sanitizePhoneNumber(null));
		assertEquals("+919876543210", Miscellaneous.sanitizePhoneNumber("+91 (987) 654-3210".replace("-", "")));
		assertEquals("+91-9876543210", Miscellaneous.sanitizePhoneNumber("+91-9876543210;rm $(id)`ls`"));
		assertEquals("*#06#", Miscellaneous.sanitizePhoneNumber("*#06#"));
		assertEquals(32, Miscellaneous.sanitizePhoneNumber("1234567890123456789012345678901234567890").length());
	}

	@Test
	public void logCryptoHelper_tamperedCiphertextFailsVerification() throws Exception
	{
		KeyGenerator kg = KeyGenerator.getInstance("AES");
		kg.init(256, new SecureRandom());
		SecretKey key = kg.generateKey();
		SecretKey wrongKey = kg.generateKey();

		String enc = LogCryptoHelper.encryptWithKey(key, "Caller summary: urgent parcel");
		assertTrue(enc.startsWith(LogCryptoHelper.ENC_PREFIX));
		assertEquals("Caller summary: urgent parcel", LogCryptoHelper.decryptWithKey(key, enc));

		boolean failed = false;
		try
		{
			LogCryptoHelper.decryptWithKey(wrongKey, enc);
		}
		catch (Exception expected)
		{
			failed = true;
		}
		assertTrue("GCM decryption with wrong key must fail tag check", failed);

		// Empty string remains empty without throwing
		assertEquals("", LogCryptoHelper.encryptWithKey(key, ""));
		assertEquals("", LogCryptoHelper.decryptWithKey(key, ""));
	}

	@Test
	public void loopback_rejectsDecimalAndHexEncodedIps()
	{
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://2130706433:5001/status"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://0x7f000001:5001/status"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://017700000001:5001/status"));
	}

	@Test
	public void loopback_rejectsIpv6MappedIpv4AndBadPorts()
	{
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://[::ffff:127.0.0.1]:5001"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://[::ffff:7f00:1]:5001"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://localhost:65536"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://localhost:-1"));
	}

	@Test
	public void loopback_acceptsUppercaseSchemeAndLocalhostCase()
	{
		assertTrue(LocalBridgeAction.isLoopbackUrl("HTTP://LOCALHOST:5001/v2/status"));
		assertTrue(LocalBridgeAction.isLoopbackUrl("https://127.0.0.1:5001/v2/status"));
	}

	@Test
	public void termuxAllowlist_blocksUrlEncodedAndBackslashTraversal()
	{
		assertNull(TermuxCommandAction.validateAndNormalizeScriptPath("/data/data/com.termux/files/home/call_screener/..\\evil.sh"));
		assertNull(TermuxCommandAction.validateAndNormalizeScriptPath("/data/data/com.termux/files/home/call_screener/.hidden/test.sh"));
		assertNull(TermuxCommandAction.validateAndNormalizeScriptPath("/data/data/com.termux/files/home/call_screener/"));
	}

	@Test
	public void sanitizer_preservesSafeNormalValues()
	{
		assertEquals("+919876543210", TermuxCommandAction.sanitizeArgument("+919876543210"));
		assertEquals("--lang=en", TermuxCommandAction.sanitizeArgument("--lang=en"));
		assertEquals("", TermuxCommandAction.sanitizeArgument(null));
	}

	@Test
	public void hmac_canonicalEscapingAndQueryIncludedInPath()
	{
		String c = BridgeSigner.buildCanonicalString("post", "/v2/sessions?debug=1", 42L, "n1", new byte[]{1, 2, 3});
		assertTrue(c.startsWith("POST\n/v2/sessions?debug=1\n42\nn1\n"));
		assertEquals("0102ff", BridgeSigner.bytesToHex(new byte[]{0x01, 0x02, (byte) 0xFF}));
		assertEquals("", BridgeSigner.bytesToHex(new byte[0]));
	}

	@Test
	public void callControl_delayClampEdgeCases()
	{
		assertEquals(0, CallControlAction.clampDelaySeconds(Integer.MIN_VALUE));
		assertEquals(10, CallControlAction.clampDelaySeconds(Integer.MAX_VALUE));
	}

	@Test
	public void callScreeningManager_timeoutClampEdgeCases()
	{
		assertEquals(15, CallScreeningManager.clampTimeoutSeconds(Integer.MIN_VALUE));
		assertEquals(60, CallScreeningManager.clampTimeoutSeconds(Integer.MAX_VALUE));
	}

	@Test
	public void termuxSplitArguments_handlesEmptyAndNullAndNestedQuotes()
	{
		assertEquals(0, TermuxCommandAction.splitArguments(null).length);
		assertEquals(0, TermuxCommandAction.splitArguments("").length);
		assertEquals(2, TermuxCommandAction.splitArguments("--flag \"value with spaces\"").length);
	}

	@Test
	public void bridgeResponse_isCallScreeningEnabledVariants()
	{
		LocalBridgeAction.BridgeResponse r1 = new LocalBridgeAction.BridgeResponse();
		r1.body = "{\"call_screening\":true}";
		assertTrue(r1.isCallScreeningEnabled());

		LocalBridgeAction.BridgeResponse r2 = new LocalBridgeAction.BridgeResponse();
		r2.body = "{\"enabled\":true}";
		assertTrue(r2.isCallScreeningEnabled());

		LocalBridgeAction.BridgeResponse r3 = new LocalBridgeAction.BridgeResponse();
		r3.body = "{\"call_screening\":false}";
		assertFalse(r3.isCallScreeningEnabled());

		LocalBridgeAction.BridgeResponse r4 = new LocalBridgeAction.BridgeResponse();
		r4.body = "";
		assertFalse(r4.isCallScreeningEnabled());
	}

	@Test
	public void extractJsonKey_handlesNullAndBooleanValues()
	{
		assertNull(LocalBridgeAction.extractJsonKey("{\"a\":null}", "a"));
		assertEquals("false", LocalBridgeAction.extractJsonKey("{\"a\":false}", "a"));
		assertNull(LocalBridgeAction.extractJsonKey("{\"a\":1}", ""));
	}

	@Test
	public void ruleEngine_normalizeNumberStripsAllNonDialChars()
	{
		assertEquals("+919876543210", RuleEngine.normalizeNumber(" +91 (987) 654-3210 ext "));
		assertEquals("", RuleEngine.normalizeNumber(null));
	}
}
