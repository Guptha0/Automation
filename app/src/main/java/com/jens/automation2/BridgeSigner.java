// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Cryptographic request/response signer for Bridge Protocol v2 & v3.
 * - v3 uses RFC 5869 HKDF-SHA256 key separation:
 *     request_key  = HKDF-SHA256(ikm=token, info="automation-bridge-v3-request", 32)
 *     response_key = HKDF-SHA256(ikm=token, info="automation-bridge-v3-response", 32)
 * - Response signature canonical string:
 *     "RESP\n" + request_nonce + "\n" + status + "\n" + timestamp + "\n" + sha256hex(body)
 * - Uses MessageDigest.isEqual constant-time comparison and zeroes sensitive byte/char arrays.
 */
public final class BridgeSigner
{
	public static final long TIMESTAMP_WINDOW_SEC = 60L;
	public static final byte[] V3_REQUEST_INFO = "automation-bridge-v3-request".getBytes(StandardCharsets.UTF_8);
	public static final byte[] V3_RESPONSE_INFO = "automation-bridge-v3-response".getBytes(StandardCharsets.UTF_8);

	private static final SecureRandom SECURE_RANDOM = new SecureRandom();

	private BridgeSigner() {}

	public static String generateNonceHex()
	{
		byte[] nonce = new byte[16];
		SECURE_RANDOM.nextBytes(nonce);
		return bytesToHex(nonce);
	}

	public static String sha256Hex(byte[] body)
	{
		try
		{
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			byte[] data = (body != null) ? body : new byte[0];
			return bytesToHex(md.digest(data));
		}
		catch (Exception e)
		{
			throw new IllegalStateException("SHA-256 unavailable", e);
		}
	}

	public static String buildCanonicalString(String method, String path, long timestampSeconds, String nonceHex, byte[] body)
	{
		String safeMethod = (method != null) ? method.trim().toUpperCase(Locale.US) : "GET";
		String safePath = (path != null && !path.isEmpty()) ? path : "/";
		String safeNonce = (nonceHex != null) ? nonceHex.trim() : "";
		String bodyHash = sha256Hex(body);
		return safeMethod + "\n" + safePath + "\n" + timestampSeconds + "\n" + safeNonce + "\n" + bodyHash;
	}

	public static String buildResponseCanonicalString(String requestNonce, int httpStatus, long timestampSeconds, byte[] body)
	{
		String safeNonce = (requestNonce != null) ? requestNonce.trim() : "";
		String bodyHash = sha256Hex(body);
		return "RESP\n" + safeNonce + "\n" + httpStatus + "\n" + timestampSeconds + "\n" + bodyHash;
	}

	/**
	 * RFC 5869 HKDF-Extract: PRK = HMAC-SHA256(salt, IKM)
	 */
	public static byte[] hkdfExtract(byte[] salt, byte[] ikm)
	{
		try
		{
			byte[] effectiveSalt = (salt != null && salt.length > 0) ? salt : new byte[32];
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(effectiveSalt, "HmacSHA256"));
			return mac.doFinal(ikm != null ? ikm : new byte[0]);
		}
		catch (Exception e)
		{
			throw new IllegalStateException("HmacSHA256 unavailable", e);
		}
	}

	/**
	 * RFC 5869 HKDF-Expand: expands PRK into L bytes bound to info.
	 */
	public static byte[] hkdfExpand(byte[] prk, byte[] info, int length)
	{
		if (length < 0 || length > 255 * 32)
			throw new IllegalArgumentException("Invalid HKDF output length: " + length);
		if (length == 0)
			return new byte[0];
		try
		{
			byte[] out = new byte[length];
			byte[] infoBytes = (info != null) ? info : new byte[0];
			byte[] tPrev = new byte[0];
			int offset = 0;
			int counter = 1;
			Mac mac = Mac.getInstance("HmacSHA256");
			SecretKeySpec keySpec = new SecretKeySpec(prk, "HmacSHA256");
			while (offset < length)
			{
				mac.init(keySpec);
				mac.update(tPrev);
				mac.update(infoBytes);
				mac.update((byte) counter);
				byte[] block = mac.doFinal();
				int take = Math.min(block.length, length - offset);
				System.arraycopy(block, 0, out, offset, take);
				tPrev = block;
				offset += take;
				counter++;
			}
			zeroBytes(tPrev);
			return out;
		}
		catch (Exception e)
		{
			throw new IllegalStateException("HKDF-Expand failed", e);
		}
	}

	public static byte[] hkdfSha256(byte[] salt, byte[] ikm, byte[] info, int length)
	{
		byte[] prk = hkdfExtract(salt, ikm);
		try
		{
			return hkdfExpand(prk, info, length);
		}
		finally
		{
			zeroBytes(prk);
		}
	}

	public static byte[] deriveRequestKey(byte[] masterTokenBytes)
	{
		return hkdfSha256(null, masterTokenBytes, V3_REQUEST_INFO, 32);
	}

	public static byte[] deriveResponseKey(byte[] masterTokenBytes)
	{
		return hkdfSha256(null, masterTokenBytes, V3_RESPONSE_INFO, 32);
	}

	public static byte[] charsToUtf8Bytes(char[] chars)
	{
		if (chars == null || chars.length == 0)
			return new byte[0];
		ByteBuffer bb = StandardCharsets.UTF_8.encode(CharBuffer.wrap(chars));
		byte[] bytes = new byte[bb.remaining()];
		bb.get(bytes);
		return bytes;
	}

	public static String signHmacWithKey(byte[] keyBytes, String canonical)
	{
		if (keyBytes == null || keyBytes.length == 0 || canonical == null)
			return "";
		try
		{
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(keyBytes, "HmacSHA256"));
			byte[] sig = mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8));
			String hex = bytesToHex(sig);
			zeroBytes(sig);
			return hex;
		}
		catch (Exception e)
		{
			throw new IllegalStateException("HmacSHA256 unavailable", e);
		}
	}

	public static String signHmacSha256Hex(String token, String method, String path, long timestampSeconds, String nonceHex, byte[] body)
	{
		if (token == null || token.isEmpty())
			return "";
		byte[] rawKey = token.getBytes(StandardCharsets.UTF_8);
		try
		{
			String canonical = buildCanonicalString(method, path, timestampSeconds, nonceHex, body);
			return signHmacWithKey(rawKey, canonical);
		}
		finally
		{
			zeroBytes(rawKey);
		}
	}

	public static String signV3RequestHex(char[] tokenChars, String method, String path, long timestampSeconds, String nonceHex, byte[] body)
	{
		byte[] tokenBytes = charsToUtf8Bytes(tokenChars);
		byte[] reqKey = null;
		try
		{
			reqKey = deriveRequestKey(tokenBytes);
			String canonical = buildCanonicalString(method, path, timestampSeconds, nonceHex, body);
			return signHmacWithKey(reqKey, canonical);
		}
		finally
		{
			zeroBytes(tokenBytes, reqKey);
		}
	}

	public static String signV3ResponseHex(byte[] responseKey, String requestNonce, int httpStatus, long timestampSeconds, byte[] body)
	{
		String canonical = buildResponseCanonicalString(requestNonce, httpStatus, timestampSeconds, body);
		return signHmacWithKey(responseKey, canonical);
	}

	public static boolean verifyV3ResponseSignature(
			char[] tokenChars,
			String requestNonce,
			int httpStatus,
			long responseTimestampSec,
			String signatureHex,
			byte[] bodyBytes,
			long nowSec)
	{
		if (tokenChars == null || tokenChars.length == 0 || signatureHex == null || signatureHex.isEmpty())
			return false;
		if (Math.abs(nowSec - responseTimestampSec) > TIMESTAMP_WINDOW_SEC)
			return false;

		byte[] tokenBytes = charsToUtf8Bytes(tokenChars);
		byte[] respKey = null;
		try
		{
			respKey = deriveResponseKey(tokenBytes);
			String expectedHex = signV3ResponseHex(respKey, requestNonce, httpStatus, responseTimestampSec, bodyBytes);
			byte[] expectedBytes = expectedHex.toLowerCase(Locale.US).getBytes(StandardCharsets.US_ASCII);
			byte[] providedBytes = signatureHex.trim().toLowerCase(Locale.US).getBytes(StandardCharsets.US_ASCII);
			return expectedBytes.length == 64 && MessageDigest.isEqual(expectedBytes, providedBytes);
		}
		finally
		{
			zeroBytes(tokenBytes, respKey);
		}
	}

	public static boolean constantTimeEquals(String a, String b)
	{
		if (a == null || b == null)
			return false;
		return MessageDigest.isEqual(
				a.getBytes(StandardCharsets.UTF_8),
				b.getBytes(StandardCharsets.UTF_8));
	}

	public static void zeroBytes(byte[]... arrays)
	{
		if (arrays == null)
			return;
		for (byte[] arr : arrays)
		{
			if (arr != null)
				Arrays.fill(arr, (byte) 0);
		}
	}

	public static void zeroChars(char[]... arrays)
	{
		if (arrays == null)
			return;
		for (char[] arr : arrays)
		{
			if (arr != null)
				Arrays.fill(arr, '\0');
		}
	}

	public static String bytesToHex(byte[] bytes)
	{
		if (bytes == null || bytes.length == 0)
			return "";
		char[] hexChars = "0123456789abcdef".toCharArray();
		char[] out = new char[bytes.length * 2];
		for (int i = 0; i < bytes.length; i++)
		{
			int v = bytes[i] & 0xFF;
			out[i * 2] = hexChars[v >>> 4];
			out[i * 2 + 1] = hexChars[v & 0x0F];
		}
		return new String(out);
	}
}
