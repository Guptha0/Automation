// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.content.Context;
import android.util.Log;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Defense-in-depth local HTTP GET/POST bridge client using java.net.HttpURLConnection.
 * Locks HTTP connections strictly to loopback (127.0.0.0/8, localhost, ::1) with zero DNS lookups,
 * signs requests with HMAC-SHA256 (timestamp + nonce + SHA-256 body hash), and fails open cleanly.
 */
public class LocalBridgeAction
{
	public static final String METHOD_GET = "GET";
	public static final String METHOD_POST = "POST";
	public static final String DEFAULT_STATUS_URL = "http://127.0.0.1:5001/status";
	public static final String DEFAULT_TOGGLE_URL = "http://127.0.0.1:5001/call-screening";
	public static final String DEFAULT_BRANCH_KEY = "call_screening";
	public static final String DEFAULT_BRANCH_VALUE = "true";

	public static final String HEADER_BRIDGE_TOKEN = "X-Bridge-Token";
	public static final String HEADER_TIMESTAMP = "X-Bridge-Timestamp";
	public static final String HEADER_NONCE = "X-Bridge-Nonce";
	public static final String HEADER_SIGNATURE = "X-Bridge-Signature";

	private static final int CONNECT_TIMEOUT_MS = 2000;
	private static final int READ_TIMEOUT_MS = 3000;

	public static class BridgeResponse
	{
		public boolean reachable;
		public int statusCode;
		public String body;
		public String error;
		public boolean branchMatched;
		public long latencyMs = -1L;

		public boolean isCallScreeningEnabled()
		{
			if (body == null || body.trim().isEmpty())
				return false;
			try
			{
				Object parsed = new JSONTokener(body).nextValue();
				if (parsed instanceof JSONObject)
				{
					JSONObject json = (JSONObject) parsed;
					if (json.has("call_screening"))
						return json.optBoolean("call_screening", false);
					if (json.has("enabled"))
						return json.optBoolean("enabled", false);
				}
			}
			catch (Exception ignored) {}
			return false;
		}
	}

	/**
	 * Strictly validates that urlString targets loopback ONLY (127.0.0.0/8 literal, ::1, or "localhost")
	 * without performing DNS lookups. Rejects userinfo (user@host), non-numeric ports, IPv4-mapped IPv6
	 * tricks, decimal/hex/octal encoded integers, and non-HTTP(S) schemes.
	 */
	public static boolean isLoopbackUrl(String urlString)
	{
		if (urlString == null)
			return false;
		String trimmed = urlString.trim();
		if (trimmed.isEmpty() || containsControlOrWhitespace(trimmed))
			return false;

		try
		{
			URI uri = new URI(trimmed);
			String scheme = uri.getScheme();
			if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)))
				return false;

			// Reject userinfo such as http://127.0.0.1@evil.com/
			if (uri.getRawUserInfo() != null)
				return false;

			String authority = uri.getRawAuthority();
			if (authority == null || authority.isEmpty() || authority.contains("@"))
				return false;

			String host;
			String portStr = null;

			if (authority.startsWith("["))
			{
				int closeIdx = authority.indexOf(']');
				if (closeIdx < 0)
					return false;
				host = authority.substring(1, closeIdx);
				String remainder = authority.substring(closeIdx + 1);
				if (!remainder.isEmpty())
				{
					if (!remainder.startsWith(":"))
						return false;
					portStr = remainder.substring(1);
				}
			}
			else
			{
				int colonIdx = authority.indexOf(':');
				if (colonIdx >= 0)
				{
					if (authority.indexOf(':', colonIdx + 1) >= 0)
						return false; // unbracketed IPv6 or malformed multi-colon host
					host = authority.substring(0, colonIdx);
					portStr = authority.substring(colonIdx + 1);
				}
				else
				{
					host = authority;
				}
			}

			if (portStr != null)
			{
				if (portStr.isEmpty() || !portStr.matches("^[0-9]{1,5}$"))
					return false;
				int port = Integer.parseInt(portStr);
				if (port < 1 || port > 65535)
					return false;
			}

			if (host == null || host.isEmpty())
				return false;

			String cleanHost = host.toLowerCase(Locale.US);
			if ("localhost".equals(cleanHost))
				return true;

			if ("::1".equals(cleanHost) || "0:0:0:0:0:0:0:1".equals(cleanHost))
				return true;

			return isStrictIpv4Loopback(cleanHost);
		}
		catch (Exception e)
		{
			return false;
		}
	}

	private static boolean containsControlOrWhitespace(String value)
	{
		for (int i = 0; i < value.length(); i++)
		{
			char c = value.charAt(i);
			if (c <= 0x20 || c == 0x7F)
				return true;
		}
		return false;
	}

	private static boolean isStrictIpv4Loopback(String host)
	{
		String[] octets = host.split("\\.", -1);
		if (octets.length != 4)
			return false;
		for (int i = 0; i < 4; i++)
		{
			String part = octets[i];
			if (part.isEmpty() || part.length() > 3)
				return false;
			for (int j = 0; j < part.length(); j++)
			{
				char ch = part.charAt(j);
				if (ch < '0' || ch > '9')
					return false;
			}
			// Reject leading zeros ("0177" octal trick)
			if (part.length() > 1 && part.startsWith("0"))
				return false;
			int val = Integer.parseInt(part);
			if (val < 0 || val > 255)
				return false;
			if (i == 0 && val != 127)
				return false;
		}
		return true;
	}

	/**
	 * Parses, verifies, and reconstructs a canonical loopback-only URL using validated components,
	 * eliminating direct host/authority taint before opening a connection.
	 */
	public static URL buildValidatedLoopbackUrl(String urlString) throws Exception
	{
		if (!isLoopbackUrl(urlString))
			throw new SecurityException("Blocked non-loopback URL");

		URI uri = new URI(urlString.trim());
		String scheme = "https".equalsIgnoreCase(uri.getScheme()) ? "https" : "http";
		String rawHost = uri.getHost();
		if (rawHost == null || rawHost.isEmpty())
			throw new SecurityException("Missing loopback host");
		String cleanHost = rawHost;
		if (cleanHost.startsWith("[") && cleanHost.endsWith("]") && cleanHost.length() > 2)
			cleanHost = cleanHost.substring(1, cleanHost.length() - 1);
		cleanHost = cleanHost.toLowerCase(Locale.US);

		final String safeHost;
		if ("localhost".equals(cleanHost))
		{
			safeHost = "localhost";
		}
		else if ("::1".equals(cleanHost) || "0:0:0:0:0:0:0:1".equals(cleanHost))
		{
			safeHost = "[::1]";
		}
		else
		{
			String[] octets = cleanHost.split("\\.", -1);
			if (octets.length != 4)
				throw new SecurityException("Invalid loopback IPv4 host");
			int b0 = Integer.parseInt(octets[0]);
			int b1 = Integer.parseInt(octets[1]);
			int b2 = Integer.parseInt(octets[2]);
			int b3 = Integer.parseInt(octets[3]);
			if (b0 != 127 || b1 < 0 || b1 > 255 || b2 < 0 || b2 > 255 || b3 < 0 || b3 > 255)
				throw new SecurityException("Loopback IPv4 octet out of bounds");
			safeHost = "127." + b1 + "." + b2 + "." + b3;
		}

		int port = uri.getPort();
		if (port != -1 && (port < 1 || port > 65535))
			throw new SecurityException("Port out of bounds");

		String rawPath = uri.getRawPath();
		if (rawPath == null || rawPath.isEmpty())
			rawPath = "/";
		else if (!rawPath.startsWith("/") || containsControlOrWhitespace(rawPath))
			throw new SecurityException("Invalid loopback URL path");

		String rawQuery = uri.getRawQuery();
		String querySuffix = "";
		if (rawQuery != null && !rawQuery.isEmpty())
		{
			if (containsControlOrWhitespace(rawQuery))
				throw new SecurityException("Invalid loopback URL query");
			querySuffix = "?" + rawQuery;
		}

		String authority = port > 0 ? (safeHost + ":" + port) : safeHost;
		return URI.create(scheme + "://" + authority + rawPath + querySuffix).toURL();
	}

	public static BridgeResponse executeHttp(Context context, String urlString, String method, String jsonBody)
	{
		BridgeResponse response = new BridgeResponse();
		if (!isLoopbackUrl(urlString))
		{
			response.reachable = false;
			response.statusCode = -1;
			response.error = "Blocked non-loopback URL (allows 127.0.0.0/8, localhost, ::1 only)";
			response.body = "";
			Miscellaneous.logEvent("e", "LocalBridgeAction", response.error, 1);
			return response;
		}

		HttpURLConnection conn = null;
		try
		{
			String normalizedMethod = METHOD_POST.equalsIgnoreCase(method) ? METHOD_POST : METHOD_GET;
			byte[] payloadBytes = METHOD_POST.equals(normalizedMethod)
					? ((jsonBody != null && !jsonBody.trim().isEmpty()) ? jsonBody : "{}").getBytes(StandardCharsets.UTF_8)
					: new byte[0];

			URL url = buildValidatedLoopbackUrl(urlString);
			URI parsedUri = url.toURI();
			String path = parsedUri.getRawPath();
			if (path == null || path.isEmpty())
				path = "/";
			if (parsedUri.getRawQuery() != null && !parsedUri.getRawQuery().isEmpty())
				path = path + "?" + parsedUri.getRawQuery();

			conn = (HttpURLConnection) url.openConnection(java.net.Proxy.NO_PROXY);
			conn.setInstanceFollowRedirects(false);
			conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
			conn.setReadTimeout(READ_TIMEOUT_MS);
			conn.setRequestMethod(normalizedMethod);
			conn.setRequestProperty("Accept", "application/json");

			Context tokenCtx = context != null ? context : Miscellaneous.getAnyContext();
			boolean isV3Endpoint = path.startsWith("/v3/");
			char[] tokenChars = tokenCtx != null ? BridgeSecurityStore.getBridgeTokenChars(tokenCtx) : new char[0];
			String reqNonce = "";
			try
			{
				if (tokenChars.length > 0)
				{
					long tsSec = System.currentTimeMillis() / 1000L;
					reqNonce = BridgeSigner.generateNonceHex();
					String sig;
					if (isV3Endpoint)
					{
						sig = BridgeSigner.signV3RequestHex(tokenChars, normalizedMethod, path, tsSec, reqNonce, payloadBytes);
					}
					else
					{
						String tokStr = new String(tokenChars);
						sig = BridgeSigner.signHmacSha256Hex(tokStr, normalizedMethod, path, tsSec, reqNonce, payloadBytes);
						if (Settings.allowLegacyBridgeTokenHeader)
							conn.setRequestProperty(HEADER_BRIDGE_TOKEN, tokStr);
					}
					conn.setRequestProperty(HEADER_TIMESTAMP, String.valueOf(tsSec));
					conn.setRequestProperty(HEADER_NONCE, reqNonce);
					conn.setRequestProperty(HEADER_SIGNATURE, sig);
				}

				if (METHOD_POST.equals(normalizedMethod))
				{
					conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
					conn.setDoOutput(true);
					try (OutputStream os = conn.getOutputStream())
					{
						os.write(payloadBytes);
						os.flush();
					}
				}

				response.statusCode = conn.getResponseCode();
				if (response.statusCode >= 300 && response.statusCode < 400)
				{
					response.reachable = false;
					response.error = "Blocked HTTP redirect (" + response.statusCode + ")";
					response.body = "";
					return response;
				}

				InputStream stream = response.statusCode >= 400 ? conn.getErrorStream() : conn.getInputStream();
				response.body = stream != null ? NetGuard.readBoundedResponse(stream) : "";
				byte[] respBodyBytes = response.body.getBytes(StandardCharsets.UTF_8);

				if (isV3Endpoint && response.statusCode >= 200 && response.statusCode < 300)
				{
					String respTsHeader = conn.getHeaderField(HEADER_TIMESTAMP);
					String respSigHeader = conn.getHeaderField(HEADER_SIGNATURE);
					long respTs = 0L;
					try { respTs = respTsHeader != null ? Long.parseLong(respTsHeader.trim()) : 0L; } catch (NumberFormatException ignored) {}
					long nowSec = System.currentTimeMillis() / 1000L;
					boolean sigOk = BridgeSigner.verifyV3ResponseSignature(
							tokenChars, reqNonce, response.statusCode, respTs, respSigHeader, respBodyBytes, nowSec);
					if (!sigOk && tokenCtx != null)
					{
						char[] graceChars = BridgeSecurityStore.getPreviousTokenCharsIfInGrace(tokenCtx);
						if (graceChars != null)
						{
							try
							{
								sigOk = BridgeSigner.verifyV3ResponseSignature(
										graceChars, reqNonce, response.statusCode, respTs, respSigHeader, respBodyBytes, nowSec);
							}
							finally
							{
								BridgeSigner.zeroChars(graceChars);
							}
						}
					}
					if (!sigOk)
					{
						response.reachable = false;
						response.error = "Possible bridge impersonation (invalid v3 response signature)";
						response.body = "";
						if (tokenCtx != null)
							CallScreeningConfigStore.setBridgeTrusted(tokenCtx, false);
						SecurityEventStore.log(tokenCtx, SecurityEventStore.Severity.HIGH,
								"POSSIBLE_BRIDGE_IMPERSONATION",
								"Rejected unsigned/forged v3 response from " + urlString);
						Miscellaneous.logEvent("e", "LocalBridgeAction", response.error, 1);
						return response;
					}
				}

				response.reachable = (response.statusCode >= 200 && response.statusCode < 300);
				if (!response.reachable && response.statusCode == 401)
					response.error = "Bridge authentication rejected (HTTP 401)";
				else if (!response.reachable)
					response.error = "HTTP " + response.statusCode;
			}
			finally
			{
				BridgeSigner.zeroChars(tokenChars);
			}
		}
		catch (Exception e)
		{
			response.reachable = false;
			response.statusCode = -1;
			response.error = e.getMessage();
			response.body = "";
			Miscellaneous.logEvent("w", "LocalBridgeAction", "HTTP error for loopback endpoint: " + e.getMessage(), 3);
		}
		finally
		{
			if (conn != null)
				conn.disconnect();
		}

		return response;
	}

	/**
	 * Fail-open rule action: if /status is unreachable, times out (3s), returns HTTP errors, or token fails,
	 * logs "Skipped - Bridge Offline" and returns false so the call simply rings normally for the user.
	 */
	public static boolean runBridgeRuleAction(Context context, boolean abortOnMismatch, String parameter2)
	{
		String[] parts = parameter2 != null ? parameter2.split(Action.actionParameter2Split, -1) : new String[0];
		String url = parts.length > 0 && !parts[0].trim().isEmpty() ? parts[0].trim() : DEFAULT_STATUS_URL;
		String method = parts.length > 1 && !parts[1].trim().isEmpty() ? parts[1].trim() : METHOD_GET;
		String jsonBody = parts.length > 2 ? parts[2] : "";
		String branchKey = parts.length > 3 ? parts[3].trim() : "";
		String expectedValue = parts.length > 4 ? parts[4].trim() : "";

		try
		{
			ActionSequencer.ExecutionContext seqCtx = ActionSequencer.currentExecutionContext();
			url = ActionSequencer.substitutePlaceholders(Miscellaneous.replaceVariablesInText(url, context), seqCtx);
			if (jsonBody != null && !jsonBody.isEmpty())
				jsonBody = ActionSequencer.substitutePlaceholders(Miscellaneous.replaceVariablesInText(jsonBody, context), seqCtx);
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("w", "LocalBridgeAction", "Variable replacement warning: " + e.getMessage(), 3);
		}

		BridgeResponse resp = executeHttp(context, url, method, jsonBody);

		if (AutomationService.getInstance() != null)
		{
			AutomationService.getInstance().getVariableMap().put("bridge_status_code", String.valueOf(resp.statusCode));
			AutomationService.getInstance().getVariableMap().put("bridge_response", resp.body != null ? resp.body : "");
		}

		if (!resp.reachable)
		{
			CallScreeningManager.updateBridgeState("Offline");
			CallScreeningManager.recordOutcome(
					context,
					CallScreeningLogDb.OUTCOME_SKIPPED_BRIDGE_OFFLINE,
					"Fail-open (" + (resp.error != null ? resp.error : "HTTP " + resp.statusCode) + ")"
			);
			return false;
		}

		if (!branchKey.isEmpty())
		{
			String actualValue = extractJsonKey(resp.body, branchKey);
			if (AutomationService.getInstance() != null && actualValue != null)
				AutomationService.getInstance().getVariableMap().put("bridge_json_" + branchKey, actualValue);

			boolean matched = actualValue != null && actualValue.equalsIgnoreCase(expectedValue);
			resp.branchMatched = matched;

			if (DEFAULT_BRANCH_KEY.equals(branchKey))
				CallScreeningManager.updateBridgeState("true".equalsIgnoreCase(actualValue) ? "ON" : "OFF");
			else
				CallScreeningManager.updateBridgeState(resp.isCallScreeningEnabled() ? "ON" : "OFF");

			if (!matched && abortOnMismatch)
			{
				Miscellaneous.logEvent("i", "LocalBridgeAction",
						"JSON branch '" + branchKey + "' == '" + actualValue + "' did not match expected '" + expectedValue + "'. Failing open.", 2);
				CallScreeningManager.recordOutcome(context, CallScreeningLogDb.OUTCOME_SKIPPED_TOGGLE_OFF,
						branchKey + "=" + (actualValue != null ? actualValue : "null") + " (expected " + expectedValue + ")");
				return false;
			}
		}
		else
		{
			CallScreeningManager.updateBridgeState(resp.isCallScreeningEnabled() ? "ON" : "Connected");
		}

		return true;
	}

	public static String extractJsonKey(String jsonString, String dottedKey)
	{
		if (jsonString == null || jsonString.trim().isEmpty() || dottedKey == null || dottedKey.trim().isEmpty())
			return null;

		try
		{
			Object parsed = new JSONTokener(jsonString).nextValue();
			if (!(parsed instanceof JSONObject))
				return null;

			JSONObject current = (JSONObject) parsed;
			String[] keys = dottedKey.split("\\.");
			for (int i = 0; i < keys.length - 1; i++)
			{
				current = current.optJSONObject(keys[i]);
				if (current == null)
					return null;
			}

			String leaf = keys[keys.length - 1];
			if (!current.has(leaf) || current.isNull(leaf))
				return null;

			return String.valueOf(current.get(leaf));
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("w", "LocalBridgeAction", "JSON parse failed: " + Log.getStackTraceString(e), 4);
			return null;
		}
	}

	public static String getLoopbackBaseUrl()
	{
		return getLoopbackBaseUrl(Miscellaneous.getAnyContext());
	}

	public static String getLoopbackBaseUrl(Context ctx)
	{
		String candidate = (Settings.callScreeningBridgeUrl != null && !Settings.callScreeningBridgeUrl.trim().isEmpty())
				? Settings.callScreeningBridgeUrl.trim()
				: "http://127.0.0.1:" + CallScreeningConfigStore.getConfiguredOrAllocatedBridgePort(ctx);
		if (!isLoopbackUrl(candidate))
			candidate = "http://127.0.0.1:" + CallScreeningConfigStore.getConfiguredOrAllocatedBridgePort(ctx);
		if (candidate.endsWith("/"))
			candidate = candidate.substring(0, candidate.length() - 1);
		return candidate;
	}

	public static boolean performSignedHandshake(Context context)
	{
		try
		{
			String challenge = BridgeSigner.generateNonceHex();
			JSONObject req = new JSONObject();
			req.put("challenge", challenge);
			BridgeResponse resp = executeHttp(context, getLoopbackBaseUrl(context) + "/v3/handshake", METHOD_POST, req.toString());
			if (!resp.reachable)
			{
				CallScreeningConfigStore.setBridgeTrusted(context, false);
				return false;
			}
			String echoed = extractJsonKey(resp.body, "challenge");
			boolean ok = challenge.equals(echoed);
			CallScreeningConfigStore.setBridgeTrusted(context, ok);
			if (ok)
			{
				CallScreeningConfigStore.setLastHandshakeMs(context, System.currentTimeMillis());
			}
			else
			{
				SecurityEventStore.log(context, SecurityEventStore.Severity.HIGH,
						"HANDSHAKE_FAILED", "Bridge handshake challenge mismatch.");
			}
			return ok;
		}
		catch (Exception e)
		{
			CallScreeningConfigStore.setBridgeTrusted(context, false);
			return false;
		}
	}

	public static BridgeResponse fetchStatus(Context context)
	{
		long t0 = System.currentTimeMillis();
		String base = getLoopbackBaseUrl(context);
		String prefix = Settings.preferBridgeV2Compat ? "/v2" : "/v3";
		if (!Settings.preferBridgeV2Compat && !CallScreeningConfigStore.isBridgeTrusted(context))
			performSignedHandshake(context);

		BridgeResponse primary = executeHttp(context, base + prefix + "/status", METHOD_GET, null);
		BridgeResponse res = primary;
		if (!primary.reachable && primary.statusCode == 404 && Settings.preferBridgeV2Compat)
			res = executeHttp(context, base + "/status", METHOD_GET, null);
		long lat = Math.max(0L, System.currentTimeMillis() - t0);
		res.latencyMs = lat;
		PipelineTelemetryStore.recordBridgeCheck(context, res.reachable, res.reachable ? lat : -1L);
		return res;
	}

	public static BridgeResponse setCallScreeningEnabled(Context context, boolean enabled)
	{
		String payload = "{\"enabled\":" + enabled + "}";
		String base = getLoopbackBaseUrl(context);
		String prefix = Settings.preferBridgeV2Compat ? "/v2" : "/v3";
		return executeHttp(context, base + prefix + "/call-screening", METHOD_POST, payload);
	}

	public static BridgeResponse createSession(Context context, String caller, String language, String greeting, String disclosure, String persona, float voiceSpeed, int maxSeconds)
	{
		try
		{
			if (!Settings.preferBridgeV2Compat)
			{
				long ageMs = System.currentTimeMillis() - CallScreeningConfigStore.getLastHandshakeMs(context);
				if (!CallScreeningConfigStore.isBridgeTrusted(context) || ageMs > 5L * 60L * 1000L)
				{
					if (!performSignedHandshake(context))
					{
						BridgeResponse untrusted = new BridgeResponse();
						untrusted.reachable = false;
						untrusted.error = "Bridge untrusted (handshake failed); failing open.";
						return untrusted;
					}
				}
			}
			JSONObject body = new JSONObject();
			body.put("caller", caller != null ? caller : "");
			body.put("language", language != null ? language : "en");
			body.put("greeting", greeting != null ? greeting : "");
			body.put("disclosure", disclosure != null ? disclosure : "");
			body.put("persona", persona != null ? persona : "Assistant");
			body.put("voice_speed", voiceSpeed);
			body.put("max_seconds", maxSeconds);
			String prefix = Settings.preferBridgeV2Compat ? "/v2" : "/v3";
			return executeHttp(context, getLoopbackBaseUrl(context) + prefix + "/sessions", METHOD_POST, body.toString());
		}
		catch (Exception e)
		{
			BridgeResponse err = new BridgeResponse();
			err.error = e.getMessage();
			return err;
		}
	}

	public static BridgeResponse getSession(Context context, String sessionId)
	{
		if (sessionId == null || !sessionId.matches("^[a-zA-Z0-9_-]{1,64}$"))
		{
			BridgeResponse err = new BridgeResponse();
			err.error = "Invalid session ID";
			return err;
		}
		String prefix = Settings.preferBridgeV2Compat ? "/v2" : "/v3";
		return executeHttp(context, getLoopbackBaseUrl(context) + prefix + "/sessions/" + sessionId, METHOD_GET, null);
	}

	public static BridgeResponse handoffSession(Context context, String sessionId)
	{
		if (sessionId == null || !sessionId.matches("^[a-zA-Z0-9_-]{1,64}$"))
		{
			BridgeResponse err = new BridgeResponse();
			err.error = "Invalid session ID";
			return err;
		}
		String prefix = Settings.preferBridgeV2Compat ? "/v2" : "/v3";
		return executeHttp(context, getLoopbackBaseUrl(context) + prefix + "/sessions/" + sessionId + "/handoff", METHOD_POST, "{}");
	}

	public static BridgeResponse endSession(Context context, String sessionId)
	{
		if (sessionId == null || !sessionId.matches("^[a-zA-Z0-9_-]{1,64}$"))
		{
			BridgeResponse err = new BridgeResponse();
			err.error = "Invalid session ID";
			return err;
		}
		String prefix = Settings.preferBridgeV2Compat ? "/v2" : "/v3";
		return executeHttp(context, getLoopbackBaseUrl(context) + prefix + "/sessions/" + sessionId + "/end", METHOD_POST, "{}");
	}
}
