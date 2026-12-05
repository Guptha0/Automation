// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CallScreeningUnitTest
{
	@Test
	public void clampDelaySeconds_respectsBounds()
	{
		assertEquals(0, CallControlAction.clampDelaySeconds(-3));
		assertEquals(0, CallControlAction.clampDelaySeconds(0));
		assertEquals(5, CallControlAction.clampDelaySeconds(5));
		assertEquals(10, CallControlAction.clampDelaySeconds(10));
		assertEquals(10, CallControlAction.clampDelaySeconds(42));
	}

	@Test
	public void clampFailsafeTimeout_respectsBounds()
	{
		assertEquals(15, CallScreeningManager.clampTimeoutSeconds(5));
		assertEquals(15, CallScreeningManager.clampTimeoutSeconds(15));
		assertEquals(30, CallScreeningManager.clampTimeoutSeconds(30));
		assertEquals(60, CallScreeningManager.clampTimeoutSeconds(60));
		assertEquals(60, CallScreeningManager.clampTimeoutSeconds(120));
	}

	@Test
	public void splitTermuxArguments_handlesQuotesAndSpaces()
	{
		assertArrayEquals(new String[0], TermuxCommandAction.splitArguments("   "));
		assertArrayEquals(
				new String[]{"+911234567890", "--mode", "ai screen"},
				TermuxCommandAction.splitArguments("+911234567890 --mode \"ai screen\"")
		);
		assertArrayEquals(
				new String[]{"--caller", "unknown caller"},
				TermuxCommandAction.splitArguments("--caller 'unknown caller'")
		);
	}

	@Test
	public void extractJsonKey_supportsTopLevelAndNested()
	{
		String json = "{\"status\":\"ok\",\"call_screening\":true,\"meta\":{\"port\":5001}}";
		assertEquals("true", LocalBridgeAction.extractJsonKey(json, "call_screening"));
		assertEquals("ok", LocalBridgeAction.extractJsonKey(json, "status"));
		assertEquals("5001", LocalBridgeAction.extractJsonKey(json, "meta.port"));
		assertNull(LocalBridgeAction.extractJsonKey(json, "missing"));
		assertNull(LocalBridgeAction.extractJsonKey("not-json", "call_screening"));
	}

	@Test
	public void isLoopbackUrl_allowsOnlyLocalhostAndLoopback()
	{
		assertTrue(LocalBridgeAction.isLoopbackUrl("http://127.0.0.1:5001/status"));
		assertTrue(LocalBridgeAction.isLoopbackUrl("http://127.0.1.2:5001/v2/status"));
		assertTrue(LocalBridgeAction.isLoopbackUrl("http://localhost:5001/call-screening"));
		assertTrue(LocalBridgeAction.isLoopbackUrl("http://[::1]:5001/status"));
		// Attack strings rejected without DNS
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://127.0.0.1@evil.com/status"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://user:pass@localhost:5001/status"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://127.0.0.1:abc/status"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://127.0.0.1:99999/status"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://0177.0.0.1:5001/status"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://2130706433:5001/status"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://[::ffff:127.0.0.1]:5001/status"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://192.168.1.50:5001/status"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("http://example.com/status"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("https://evil.com:5001/status"));
		assertFalse(LocalBridgeAction.isLoopbackUrl("file:///etc/passwd"));
		assertFalse(LocalBridgeAction.isLoopbackUrl(""));
		assertFalse(LocalBridgeAction.isLoopbackUrl(null));
	}

	@Test
	public void hmacSigner_matchesKnownVectorAndNonceFormat() throws Exception
	{
		byte[] body = "{\"enabled\":true}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
		String canonical = BridgeSigner.buildCanonicalString("POST", "/v2/call-screening", 1700000000L, "00112233445566778899aabbccddeeff", body);
		String expectedBodyHash = "26b3426b2593763c96d0890b4a77a0bbf66d13fc512b0c6b138a23c290f30a2a";
		assertEquals("POST\n/v2/call-screening\n1700000000\n00112233445566778899aabbccddeeff\n" + expectedBodyHash, canonical);

		String sig = BridgeSigner.signHmacSha256Hex("secret-key", "POST", "/v2/call-screening", 1700000000L, "00112233445566778899aabbccddeeff", body);
		assertEquals("8d4ba1f13c36b2e19d63bb20d0ac489322e53e29bdb6db0188e33d8bde7ab0b6", sig);
		assertTrue(BridgeSigner.generateNonceHex().matches("^[0-9a-f]{32}$"));
	}

	@Test
	public void logCryptoHelper_roundTripAesGcm() throws Exception
	{
		javax.crypto.KeyGenerator kg = javax.crypto.KeyGenerator.getInstance("AES");
		kg.init(256);
		javax.crypto.SecretKey key = kg.generateKey();
		String cipher = LogCryptoHelper.encryptWithKey(key, "+919876543210");
		assertTrue(cipher.startsWith(LogCryptoHelper.ENC_PREFIX));
		assertFalse(cipher.contains("9876543210"));
		assertEquals("+919876543210", LogCryptoHelper.decryptWithKey(key, cipher));
		assertEquals("legacy plaintext", LogCryptoHelper.decryptWithKey(key, "legacy plaintext"));
	}

	@Test
	public void validateTermuxScriptPath_enforcesAllowlist()
	{
		assertEquals(
				"/data/data/com.termux/files/home/call_screener/handler.sh",
				TermuxCommandAction.validateAndNormalizeScriptPath("/data/data/com.termux/files/home/call_screener/handler.sh")
		);
		assertNull(TermuxCommandAction.validateAndNormalizeScriptPath("/data/data/com.termux/files/home/ai_mobile_bridge/screen_call.sh"));
		assertNull(TermuxCommandAction.validateAndNormalizeScriptPath("/data/data/com.termux/files/home/../evil.sh"));
		assertNull(TermuxCommandAction.validateAndNormalizeScriptPath("/tmp/evil.sh"));
		assertNull(TermuxCommandAction.validateAndNormalizeScriptPath("/data/data/com.termux/files/home/call_screener/script.py"));
		assertNull(TermuxCommandAction.validateAndNormalizeScriptPath(""));
	}

	@Test
	public void migrateLegacyTermuxPaths_mapsToCallScreenerAndPreservesArgs()
	{
		assertEquals(
				"/data/data/com.termux/files/home/call_screener/handler.sh",
				TermuxCommandAction.migrateLegacyScriptPath("/data/data/com.termux/files/home/ai_mobile_bridge/screen_call.sh")
		);
		assertEquals(
				"/data/data/com.termux/files/home/call_screener/custom.sh",
				TermuxCommandAction.migrateLegacyScriptPath("/data/data/com.termux/files/home/ai_mobile_bridge/custom.sh")
		);
		assertEquals(
				"/data/data/com.termux/files/home/call_screener/handler.sh" + Action.actionParameter2Split + "+15551234567 --lang=en",
				TermuxCommandAction.migrateLegacyParameter2("/data/data/com.termux/files/home/ai_mobile_bridge/screen_call.sh" + Action.actionParameter2Split + "+15551234567 --lang=en")
		);
		assertEquals(
				"/data/data/com.termux/files/home/call_screener/handler.sh",
				TermuxCommandAction.migrateLegacyScriptPath("/data/data/com.termux/files/home/call_screener/handler.sh")
		);

		Rule rule = new Rule();
		Action action = new Action();
		action.setAction(Action.Action_Enum.termuxCommand);
		action.setParameter2("/data/data/com.termux/files/home/ai_mobile_bridge/screen_call.sh" + Action.actionParameter2Split + "--mode=screen");
		rule.setActionSet(new ArrayList<>(Collections.singletonList(action)));

		int migrated = TermuxCommandAction.migrateRuleListIfNeeded(Collections.singletonList(rule));
		assertEquals(1, migrated);
		assertEquals(
				"/data/data/com.termux/files/home/call_screener/handler.sh" + Action.actionParameter2Split + "--mode=screen",
				action.getParameter2()
		);
		// Second pass is idempotent
		assertEquals(0, TermuxCommandAction.migrateRuleListIfNeeded(Collections.singletonList(rule)));
	}

	@Test
	public void sanitizeArgumentsAndPhoneNumbers_blocksInjection()
	{
		assertFalse(TermuxCommandAction.containsUnsafeShellChars("+919876543210 --mode=screen"));
		assertTrue(TermuxCommandAction.containsUnsafeShellChars("123; rm -rf /"));
		assertTrue(TermuxCommandAction.containsUnsafeShellChars("$(id)"));
		assertEquals("+9198765-43210", Miscellaneous.sanitizePhoneNumber("+91 98765-43210;rm $(id)"));
		assertEquals("+919876543210", TermuxCommandAction.sanitizeArgument("+919876543210"));
		assertEquals("abc123", TermuxCommandAction.sanitizeArgument("abc;123`"));
	}
}
