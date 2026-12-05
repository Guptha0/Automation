// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.security.NetworkSecurityPolicy;

import java.security.MessageDigest;

/**
 * Provides runtime verification checks for the Overview Security Audit & Permissions card.
 */
public class SecurityAuditHelper
{
	public static boolean isCleartextLockedDown()
	{
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
		{
			// Global cleartext must be false while only loopback (127.0.0.1 / ::1) is permitted.
			boolean globalPermitted = NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted();
			boolean ipv4Loopback = NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("127.0.0.1");
			boolean ipv6Loopback = NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("::1");
			return !globalPermitted && ipv4Loopback && ipv6Loopback;
		}
		return true;
	}

	public static boolean isNonDebuggable(Context context)
	{
		if (context == null) return false;
		return (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0;
	}

	public static String getSigningCertSha256Prefix(Context context)
	{
		if (context == null) return "Unknown";
		try
		{
			PackageManager pm = context.getPackageManager();
			Signature[] signatures = null;
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
			{
				PackageInfo pi = pm.getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
				if (pi.signingInfo != null)
				{
					signatures = pi.signingInfo.hasMultipleSigners()
							? pi.signingInfo.getApkContentsSigners()
							: pi.signingInfo.getSigningCertificateHistory();
				}
			}
			else
			{
				@SuppressWarnings("deprecation")
				PackageInfo pi = pm.getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNATURES);
				signatures = pi.signatures;
			}

			if (signatures != null && signatures.length > 0)
			{
				MessageDigest md = MessageDigest.getInstance("SHA-256");
				byte[] digest = md.digest(signatures[0].toByteArray());
				StringBuilder hex = new StringBuilder();
				for (int i = 0; i < Math.min(6, digest.length); i++)
				{
					if (i > 0) hex.append(':');
					hex.append(String.format("%02X", digest[i]));
				}
				return hex.toString();
			}
		}
		catch (Exception ignored) {}
		return "Unavailable";
	}

	/**
	 * Non-blocking informational root/tamper indicator (never restricts functionality).
	 */
	public static String getRootTamperStatus(Context context)
	{
		boolean testKeys = Build.TAGS != null && Build.TAGS.contains("test-keys");
		String[] suPaths = new String[]{
				"/system/bin/su",
				"/system/xbin/su",
				"/sbin/su",
				"/su/bin/su",
				"/data/local/xbin/su",
				"/data/local/bin/su"
		};
		for (String path : suPaths)
		{
			try
			{
				if (new java.io.File(path).exists())
					return "Root/su detected (info only)";
			}
			catch (Exception ignored) {}
		}
		if (testKeys)
			return "test-keys build (info only)";
		return "Clean (no su/test-keys)";
	}

	public static String getInstallerPackage(Context context)
	{
		if (context == null) return "Unknown";
		try
		{
			PackageManager pm = context.getPackageManager();
			String pkg = context.getPackageName();
			String installer;
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
				installer = pm.getInstallSourceInfo(pkg).getInstallingPackageName();
			else
			{
				@SuppressWarnings("deprecation")
				String legacy = pm.getInstallerPackageName(pkg);
				installer = legacy;
			}
			return installer != null && !installer.isEmpty() ? installer : "Sideloaded / ADB";
		}
		catch (Exception e)
		{
			return "Unknown";
		}
	}

	public static String getIntegrityReportSummary(Context context)
	{
		if (context == null) return "Unavailable";
		return "Debuggable: " + (!isNonDebuggable(context) ? "YES (dev build)" : "NO (release)")
				+ "\nSigning SHA-256: " + getSigningCertSha256Prefix(context)
				+ "\nInstaller: " + getInstallerPackage(context)
				+ "\nEnvironment: " + getRootTamperStatus(context)
				+ "\nScope Note: Best-effort checks only; rooted/compromised OS is out of threat model.";
	}
}
