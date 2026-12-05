// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.net.ssl.HttpsURLConnection;

/**
 * Central network egress policy enforced across ALL HTTP/HTTPS calls in the app.
 * Default policy: loopback-only (127.0.0.0/8, localhost, ::1).
 * External egress is OFF by default, disabled in PARANOID mode, requires HTTPS,
 * requires a user-managed domain allowlist match, blocks cross-host redirects,
 * and caps response payloads at 64 KB.
 */
public final class NetGuard
{
	public static final int MAX_RESPONSE_BYTES = 65536;
	public static final int DEFAULT_CONNECT_TIMEOUT_MS = 10000;
	public static final int DEFAULT_READ_TIMEOUT_MS = 15000;

	public static final class Decision
	{
		public final boolean allowed;
		public final boolean loopback;
		public final String normalizedHost;
		public final String reason;

		public Decision(boolean allowed, boolean loopback, String normalizedHost, String reason)
		{
			this.allowed = allowed;
			this.loopback = loopback;
			this.normalizedHost = normalizedHost;
			this.reason = reason;
		}
	}

	private NetGuard() {}

	public static List<String> parseAllowedDomains(String allowlistRaw)
	{
		List<String> out = new ArrayList<>();
		if (allowlistRaw == null)
			return out;
		for (String line : allowlistRaw.split("[,\\r\\n]+"))
		{
			String d = line.trim().toLowerCase(Locale.US);
			if (!d.isEmpty() && !d.startsWith("#"))
				out.add(d);
		}
		return out;
	}

	public static boolean hostMatchesAllowlist(String host, List<String> allowedDomains)
	{
		if (host == null || host.isEmpty() || allowedDomains == null || allowedDomains.isEmpty())
			return false;
		String cleanHost = host.trim().toLowerCase(Locale.US);
		while (cleanHost.endsWith("."))
			cleanHost = cleanHost.substring(0, cleanHost.length() - 1);
		if (cleanHost.isEmpty())
			return false;

		for (String pattern : allowedDomains)
		{
			if (pattern.startsWith("*."))
			{
				String suffix = pattern.substring(2);
				if (!suffix.isEmpty() && cleanHost.endsWith("." + suffix))
					return true;
			}
			else if (cleanHost.equals(pattern))
			{
				return true;
			}
		}
		return false;
	}

	public static Decision checkUrl(String urlString, boolean externalHttpEnabled, String allowlistRaw, HardeningMode mode)
	{
		if (urlString == null || urlString.trim().isEmpty())
			return new Decision(false, false, "", "Empty URL rejected.");

		String trimmed = urlString.trim();
		if (LocalBridgeAction.isLoopbackUrl(trimmed))
			return new Decision(true, true, "loopback", "Allowed loopback endpoint.");

		HardeningMode effectiveMode = mode != null ? mode : HardeningMode.HARDENED;
		if (!effectiveMode.isExternalHttpAllowed())
			return new Decision(false, false, "", "Blocked external egress: disabled in " + effectiveMode.getLabel() + " mode.");

		if (!externalHttpEnabled)
			return new Decision(false, false, "", "Blocked external egress: loopback-only policy active.");

		try
		{
			URI uri = new URI(trimmed);
			String scheme = uri.getScheme();
			if (scheme == null || !"https".equalsIgnoreCase(scheme))
				return new Decision(false, false, "", "Blocked external egress: HTTPS required (cleartext HTTP forbidden outside loopback).");

			if (uri.getRawUserInfo() != null)
				return new Decision(false, false, "", "Blocked URL with userinfo.");

			String host = uri.getHost();
			if (host == null || host.trim().isEmpty())
				return new Decision(false, false, "", "Blocked URL without valid host.");

			String normalizedHost = host.trim().toLowerCase(Locale.US);
			List<String> allowlist = parseAllowedDomains(allowlistRaw);
			if (!hostMatchesAllowlist(normalizedHost, allowlist))
				return new Decision(false, false, normalizedHost, "Blocked external host not in user domain allowlist: " + normalizedHost);

			return new Decision(true, false, normalizedHost, "Allowed HTTPS allowlisted domain.");
		}
		catch (Exception e)
		{
			return new Decision(false, false, "", "Invalid URL syntax: " + e.getMessage());
		}
	}

	public static Decision checkCurrentSettings(String urlString)
	{
		return checkUrl(
				urlString,
				Settings.allowExternalHttp,
				Settings.allowedExternalDomains,
				HardeningMode.current()
		);
	}

	/**
	 * Opens a guarded HttpURLConnection with redirects disabled and proxy bypassed on loopback.
	 */
	public static HttpURLConnection openCheckedConnection(String urlString, int connectTimeoutMs, int readTimeoutMs) throws IOException
	{
		Decision d = checkCurrentSettings(urlString);
		if (!d.allowed)
			throw new SecurityException(d.reason);

		URL url = new URL(urlString.trim());
		HttpURLConnection conn;
		if (d.loopback)
			conn = (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);
		else if ("https".equalsIgnoreCase(url.getProtocol()))
			conn = (HttpsURLConnection) url.openConnection();
		else
			throw new SecurityException("Cleartext prohibited outside loopback.");

		conn.setInstanceFollowRedirects(false);
		conn.setConnectTimeout(connectTimeoutMs > 0 ? connectTimeoutMs : DEFAULT_CONNECT_TIMEOUT_MS);
		conn.setReadTimeout(readTimeoutMs > 0 ? readTimeoutMs : DEFAULT_READ_TIMEOUT_MS);
		return conn;
	}

	public static String readBoundedResponse(InputStream is) throws IOException
	{
		if (is == null)
			return "";
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buf = new byte[4096];
		int total = 0;
		int read;
		while ((read = is.read(buf)) != -1)
		{
			int allowed = Math.min(read, MAX_RESPONSE_BYTES - total);
			if (allowed > 0)
			{
				out.write(buf, 0, allowed);
				total += allowed;
			}
			if (total >= MAX_RESPONSE_BYTES)
				break;
		}
		return new String(out.toByteArray(), StandardCharsets.UTF_8);
	}
}
