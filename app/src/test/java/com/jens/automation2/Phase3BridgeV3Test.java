// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Tests Bridge Protocol v3 cryptography:
 * - Official RFC 5869 Appendix A HKDF-SHA256 test vectors (Cases 1, 2, 3)
 * - Request vs Response key separation
 * - Mutual response signature verification (tamper, wrong key, replay/expiry)
 * - Byte/Char array zeroing
 * - High-port random allocator bounds
 */
public class Phase3BridgeV3Test
{
	@Test
	public void hkdfSha256_matchesRfc5869TestCase1()
	{
		byte[] ikm = hexToBytes("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b");
		byte[] salt = hexToBytes("000102030405060708090a0b0c");
		byte[] info = hexToBytes("f0f1f2f3f4f5f6f7f8f9");
		byte[] okm = BridgeSigner.hkdfSha256(salt, ikm, info, 42);
		assertEquals(
				"3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
				BridgeSigner.bytesToHex(okm)
		);
	}

	@Test
	public void hkdfSha256_matchesRfc5869TestCase2()
	{
		byte[] ikm = hexToBytes(
				"000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f"
						+ "202122232425262728292a2b2c2d2e2f303132333435363738393a3b3c3d3e3f"
						+ "404142434445464748494a4b4c4d4e4f"
		);
		byte[] salt = hexToBytes(
				"606162636465666768696a6b6c6d6e6f707172737475767778797a7b7c7d7e7f"
						+ "808182838485868788898a8b8c8d8e8f909192939495969798999a9b9c9d9e9f"
						+ "a0a1a2a3a4a5a6a7a8a9aaabacadaeaf"
		);
		byte[] info = hexToBytes(
				"b0b1b2b3b4b5b6b7b8b9babbbcbdbebfc0c1c2c3c4c5c6c7c8c9cacbcccdcecf"
						+ "d0d1d2d3d4d5d6d7d8d9dadbdcdddedfe0e1e2e3e4e5e6e7e8e9eaebecedeeef"
						+ "f0f1f2f3f4f5f6f7f8f9fafbfcfdfeff"
		);
		byte[] okm = BridgeSigner.hkdfSha256(salt, ikm, info, 82);
		assertEquals(
				"b11e398dc80327a1c8e7f78c596a49344f012eda2d4efad8a050cc4c19afa97c"
						+ "59045a99cac7827271cb41c65e590e09da3275600c2f09b8367793a9aca3db71"
						+ "cc30c58179ec3e87c14c01d5c1f3434f1d87",
				BridgeSigner.bytesToHex(okm)
		);
	}

	@Test
	public void hkdfSha256_matchesRfc5869TestCase3()
	{
		byte[] ikm = hexToBytes("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b");
		byte[] okm = BridgeSigner.hkdfSha256(new byte[0], ikm, new byte[0], 42);
		assertEquals(
				"8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d9d201395faa4b61a96c8",
				BridgeSigner.bytesToHex(okm)
		);
	}

	@Test
	public void v3KeySeparation_requestAndResponseKeysDiffer()
	{
		byte[] master = "super-secret-master-token".getBytes(StandardCharsets.UTF_8);
		byte[] reqKey = BridgeSigner.deriveRequestKey(master);
		byte[] respKey = BridgeSigner.deriveResponseKey(master);
		assertNotEquals(BridgeSigner.bytesToHex(reqKey), BridgeSigner.bytesToHex(respKey));

		BridgeSigner.zeroBytes(reqKey, respKey);
		for (byte b : reqKey) assertEquals(0, b);
		for (byte b : respKey) assertEquals(0, b);
	}

	@Test
	public void v3ResponseSignature_rejectsTamperWrongKeyAndExpiredTimestamp()
	{
		char[] token = "bridge-master-token-v3-secret-123".toCharArray();
		char[] wrongToken = "bridge-master-token-v3-wrong-999".toCharArray();
		String nonce = "0123456789abcdef0123456789abcdef";
		long ts = 1700000100L;
		byte[] body = "{\"status\":\"trusted\"}".getBytes(StandardCharsets.UTF_8);

		byte[] tokenBytes = BridgeSigner.charsToUtf8Bytes(token);
		byte[] respKey = BridgeSigner.deriveResponseKey(tokenBytes);
		String validSig = BridgeSigner.signV3ResponseHex(respKey, nonce, 200, ts, body);

		// Valid mutual signature accepted within +-60s window
		assertTrue(BridgeSigner.verifyV3ResponseSignature(token, nonce, 200, ts, validSig, body, ts + 10));

		// Tampered body, status, or nonce fails
		assertFalse(BridgeSigner.verifyV3ResponseSignature(token, nonce, 200, ts, validSig, "{\"status\":\"evil\"}".getBytes(StandardCharsets.UTF_8), ts));
		assertFalse(BridgeSigner.verifyV3ResponseSignature(token, nonce, 500, ts, validSig, body, ts));
		assertFalse(BridgeSigner.verifyV3ResponseSignature(token, "ffffffffffffffffffffffffffffffff", 200, ts, validSig, body, ts));

		// Wrong bridge key (impersonator) fails
		assertFalse(BridgeSigner.verifyV3ResponseSignature(wrongToken, nonce, 200, ts, validSig, body, ts));

		// Expired timestamp outside +-60s fails
		assertFalse(BridgeSigner.verifyV3ResponseSignature(token, nonce, 200, ts, validSig, body, ts + 61));

		BridgeSigner.zeroBytes(tokenBytes, respKey);
		BridgeSigner.zeroChars(token, wrongToken);
		for (char c : token) assertEquals('\0', c);
	}

	@Test
	public void randomHighPort_inDynamicRange()
	{
		for (int i = 0; i < 50; i++)
		{
			int port = CallScreeningConfigStore.allocateRandomHighPort();
			assertTrue("Port out of dynamic range: " + port, port >= 49152 && port < 65000);
		}
	}

	private static byte[] hexToBytes(String hex)
	{
		int len = hex.length();
		byte[] out = new byte[len / 2];
		for (int i = 0; i < len; i += 2)
		{
			out[i / 2] = (byte) Integer.parseInt(hex.substring(i, i + 2), 16);
		}
		return out;
	}
}
