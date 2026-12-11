// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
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
	 * Rejects loopback, unspecified, site-local, link-local, multicast, CGNAT (100.64.0.0/10),
	 * and IPv6 Unique Local Addresses (fc00::/7) to defend against DNS-rebinding SSRF.
	 */
	public static boolean isPublicRoutableAddress(InetAddress addr)
	{
		if (addr == null)
			return false;
		if (addr.isAnyLocalAddress()
				|| addr.isLoopbackAddress()
				|| addr.isLinkLocalAddress()
				|| addr.isSiteLocalAddress()
				|| addr.isMulticastAddress())
		{
			return false;
		}
		byte[] bytes = addr.getAddress();
		if (addr instanceof Inet4Address && bytes.length == 4)
		{
			int b0 = bytes[0] & 0xFF;
			int b1 = bytes[1] & 0xFF;
			// 0.0.0.0/8 ("this network")
			if (b0 == 0)
				return false;
			// 100.64.0.0/10 (CGNAT)
			if (b0 == 100 && (b1 >= 64 && b1 <= 127))
				return false;
			// 198.18.0.0/15 (benchmarking / internal testing)
			if (b0 == 198 && (b1 == 18 || b1 == 19))
				return false;
		}
		else if (addr instanceof Inet6Address && bytes.length == 16)
		{
			// fc00::/7 Unique Local IPv6 Unicast
			if ((bytes[0] & 0xFE) == 0xFC)
				return false;
		}
		return true;
	}

	/**
	 * Opens a guarded HttpURLConnection with redirects disabled, DNS-rebinding private-IP checks
	 * for external allowlisted HTTPS endpoints, and proxy bypassed on loopback.
	 */
	public static HttpURLConnection openCheckedConnection(String urlString, int connectTimeoutMs, int readTimeoutMs) throws IOException
	{
		Decision d = checkCurrentSettings(urlString);
		if (!d.allowed)
			throw new SecurityException(d.reason);

		HttpURLConnection conn;
		if (d.loopback)
		{
			try
			{
				URL safeLoopbackUrl = LocalBridgeAction.buildValidatedLoopbackUrl(urlString);
				conn = (HttpURLConnection) safeLoopbackUrl.openConnection(Proxy.NO_PROXY);
			}
			catch (SecurityException se)
			{
				throw se;
			}
			catch (Exception e)
			{
				throw new SecurityException("Invalid loopback URL: " + e.getMessage());
			}
		}
		else
		{
			try
			{
				URI uri = new URI(urlString.trim());
				if (!"https".equalsIgnoreCase(uri.getScheme()))
					throw new SecurityException("Cleartext prohibited outside loopback.");
				String host = d.normalizedHost;
				if (host == null || host.isEmpty())
					throw new SecurityException("Missing allowlisted host.");

				InetAddress[] resolved = InetAddress.getAllByName(host);
				if (resolved == null || resolved.length == 0)
					throw new SecurityException("Failed to resolve allowlisted host.");
				for (InetAddress addr : resolved)
				{
					if (!isPublicRoutableAddress(addr))
						throw new SecurityException("Blocked external HTTPS resolution to non-public address.");
				}

				int port = uri.getPort();
				if (port != -1 && (port < 1 || port > 65535))
					throw new SecurityException("Invalid port.");
				String rawPath = uri.getRawPath();
				if (rawPath == null || rawPath.isEmpty())
					rawPath = "/";
				String rawQuery = uri.getRawQuery();
				String querySuffix = (rawQuery != null && !rawQuery.isEmpty()) ? ("?" + rawQuery) : "";
				String authority = port > 0 ? (host + ":" + port) : host;
				URL safeHttpsUrl = URI.create("https://" + authority + rawPath + querySuffix).toURL();
				conn = (HttpsURLConnection) safeHttpsUrl.openConnection();
			}
			catch (SecurityException se)
			{
				throw se;
			}
			catch (IOException ioe)
			{
				throw ioe;
			}
			catch (Exception e)
			{
				throw new SecurityException("Invalid external HTTPS URL: " + e.getMessage());
			}
		}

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
