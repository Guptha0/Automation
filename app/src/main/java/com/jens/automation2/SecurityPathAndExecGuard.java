// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Environment;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Shared filesystem, command-execution, and outgoing-Intent security guards
 * preventing Zip Slip, path traversal into app-private stores, shell injection,
 * and privilege escalation via redirected/internal-component Intents.
 */
public final class SecurityPathAndExecGuard
{
	private static final Pattern SHELL_META_PATTERN = Pattern.compile("[;|&`$()<>\\n\\r\\x00]");

	private static final List<String> ALLOWED_SYSTEM_BIN_PREFIXES = Arrays.asList(
			"/system/bin/",
			"/system/xbin/",
			"/vendor/bin/",
			"/product/bin/",
			"/system_ext/bin/",
			"/apex/"
	);

	private static final List<String> ALLOWED_MEDIA_SYSTEM_PREFIXES = Arrays.asList(
			"/storage/",
			"/sdcard/",
			"/mnt/",
			"/system/media/",
			"/product/media/"
	);

	private static final List<String> FORBIDDEN_PRIVATE_SEGMENTS = Arrays.asList(
			"/shared_prefs/",
			"/databases/",
			"/no_backup/",
			"/code_cache/",
			"/app_webview/"
	);

	private static final Set<String> PROTECTED_SELF_COMPONENTS = new HashSet<>(Arrays.asList(
			"ActivityBridgeToken",
			"ActivityControlCenter",
			"ActivitySecurityPosture",
			"ActivityCallScreeningLog",
			"ActivityDiagnosticsCenter",
			"ActivityManageRule",
			"ActivityManageProfile",
			"ActivityManageActionStartActivity",
			"ActivityManageActionRunExecutable",
			"ActivityManageActionPlaySound",
			"ActivityManageActionTriggerUrl",
			"ActivityManageActionTermuxCommand",
			"ActivitySettings",
			"ActivitySmartScreeningSettings",
			"AutomationService"
	));

	private SecurityPathAndExecGuard() {}

	/**
	 * Resolves a ZIP entry target file safely, throwing SecurityException on any Zip Slip traversal.
	 */
	@NonNull
	public static File resolveZipEntryFile(@NonNull File canonicalTargetDir, @Nullable String entryName) throws IOException
	{
		if (entryName == null || entryName.trim().isEmpty() || entryName.indexOf('\0') >= 0)
			throw new SecurityException("Blocked invalid zip entry name");

		String basePath = canonicalTargetDir.getCanonicalPath();
		String basePrefix = basePath.endsWith(File.separator) ? basePath : basePath + File.separator;
		File candidate = new File(canonicalTargetDir, entryName).getCanonicalFile();
		String candPath = candidate.getPath();
		if (!candPath.equals(basePath) && !candPath.startsWith(basePrefix))
			throw new SecurityException("Blocked Zip Slip path traversal: " + entryName);
		return candidate;
	}

	/**
	 * Strips directory components and traversal sequences from an untrusted filename
	 * (such as OpenableColumns.DISPLAY_NAME) and resolves strictly inside parentDir.
	 */
	@NonNull
	public static File resolveSafeChildFile(@NonNull File parentDir, @Nullable String rawName, @NonNull String fallbackName) throws IOException
	{
		String cleaned = rawName != null ? rawName.trim() : "";
		int lastSlash = Math.max(cleaned.lastIndexOf('/'), cleaned.lastIndexOf('\\'));
		if (lastSlash >= 0)
			cleaned = cleaned.substring(lastSlash + 1);
		cleaned = cleaned.replace("\0", "");
		if (cleaned.isEmpty() || ".".equals(cleaned) || "..".equals(cleaned) || cleaned.contains(".."))
			cleaned = fallbackName;

		File canonParent = parentDir.getCanonicalFile();
		String parentPrefix = canonParent.getPath().endsWith(File.separator)
				? canonParent.getPath()
				: canonParent.getPath() + File.separator;
		File candidate = new File(canonParent, cleaned).getCanonicalFile();
		if (!candidate.getPath().startsWith(parentPrefix))
			candidate = new File(canonParent, fallbackName).getCanonicalFile();
		return candidate;
	}

	/**
	 * Returns true if rawPath contains null bytes, control chars, or explicit ".." traversal segments.
	 */
	public static boolean hasTraversalOrControlChars(@Nullable String rawPath)
	{
		if (rawPath == null || rawPath.trim().isEmpty())
			return true;
		for (int i = 0; i < rawPath.length(); i++)
		{
			char c = rawPath.charAt(i);
			if (c == '\0' || c == '\r' || c == '\n')
				return true;
		}
		String[] segments = rawPath.replace('\\', '/').split("/");
		for (String seg : segments)
		{
			if ("..".equals(seg))
				return true;
		}
		return false;
	}

	private static boolean isInsideForbiddenPrivateDir(@Nullable String normalizedLowerPath)
	{
		if (normalizedLowerPath == null)
			return true;
		for (String forbidden : FORBIDDEN_PRIVATE_SEGMENTS)
		{
			if (normalizedLowerPath.contains(forbidden))
				return true;
		}
		return normalizedLowerPath.endsWith("/" + XmlFileInterface.settingsFileName.toLowerCase(Locale.US))
				|| normalizedLowerPath.contains("/" + XmlFileInterface.settingsFileName.toLowerCase(Locale.US) + "_");
	}

	/**
	 * Resolves a user-configured sound/media path safely inside allowlisted storage/media roots,
	 * blocking path traversal and access into private settings/preferences/database directories.
	 */
	@Nullable
	public static File resolveSafeUserMediaFile(@Nullable Context context, @Nullable String rawPath)
	{
		List<File> extraRoots = new ArrayList<>();
		if (context != null)
		{
			if (context.getCacheDir() != null) extraRoots.add(context.getCacheDir());
			if (context.getFilesDir() != null) extraRoots.add(context.getFilesDir());
		}
		try
		{
			File extDir = Environment.getExternalStorageDirectory();
			if (extDir != null)
				extraRoots.add(extDir);
		}
		catch (Throwable ignored) {}
		return resolveSafeUserMediaFileWithRoots(extraRoots, rawPath);
	}

	@Nullable
	static File resolveSafeUserMediaFileWithRoots(@Nullable List<File> allowedRoots, @Nullable String rawPath)
	{
		if (hasTraversalOrControlChars(rawPath))
			return null;
		String trimmed = rawPath.trim();
		try
		{
			File canonical = new File(trimmed).getCanonicalFile();
			String canonNorm = canonical.getPath().replace('\\', '/');
			String canonLower = canonNorm.toLowerCase(Locale.US);
			if (isInsideForbiddenPrivateDir(canonLower))
				return null;

			boolean inAllowedRoot = false;
			for (String prefix : ALLOWED_MEDIA_SYSTEM_PREFIXES)
			{
				if (canonLower.startsWith(prefix))
				{
					inAllowedRoot = true;
					break;
				}
			}
			if (!inAllowedRoot && allowedRoots != null)
			{
				for (File root : allowedRoots)
				{
					if (root == null) continue;
					String rootNorm = root.getCanonicalPath().replace('\\', '/');
					String rootPrefix = rootNorm.endsWith("/") ? rootNorm : rootNorm + "/";
					if (canonNorm.startsWith(rootPrefix))
					{
						inAllowedRoot = true;
						break;
					}
				}
			}
			return inAllowedRoot ? canonical : null;
		}
		catch (Exception e)
		{
			return null;
		}
	}

	/**
	 * Validates an executable file path against HardeningMode and allowed executable directories,
	 * blocking shell metacharacters, path traversal, and app-private writable paths.
	 */
	@Nullable
	public static File resolveSafeExecutable(@Nullable Context context, @Nullable String rawPath)
	{
		return resolveSafeExecutableWithRoots(context, null, rawPath, HardeningMode.current());
	}

	@Nullable
	static File resolveSafeExecutableWithRoots(
			@Nullable Context context,
			@Nullable List<File> extraAllowedRoots,
			@Nullable String rawPath,
			@NonNull HardeningMode mode)
	{
		if (mode == HardeningMode.PARANOID)
			return null;
		if (hasTraversalOrControlChars(rawPath))
			return null;
		String trimmed = rawPath.trim();
		if (SHELL_META_PATTERN.matcher(trimmed).find())
			return null;

		try
		{
			File canonical = new File(trimmed).getCanonicalFile();
			String canonNorm = canonical.getPath().replace('\\', '/');
			String canonLower = canonNorm.toLowerCase(Locale.US);
			if (isInsideForbiddenPrivateDir(canonLower))
				return null;

			boolean allowed = false;
			for (String prefix : ALLOWED_SYSTEM_BIN_PREFIXES)
			{
				if (canonLower.startsWith(prefix))
				{
					allowed = true;
					break;
				}
			}
			if (!allowed && context != null && context.getApplicationInfo() != null && context.getApplicationInfo().nativeLibraryDir != null)
			{
				String natDir = new File(context.getApplicationInfo().nativeLibraryDir).getCanonicalPath().replace('\\', '/');
				String natPrefix = natDir.endsWith("/") ? natDir : natDir + "/";
				if (canonNorm.startsWith(natPrefix))
					allowed = true;
			}
			if (!allowed && extraAllowedRoots != null)
			{
				for (File root : extraAllowedRoots)
				{
					if (root == null) continue;
					String rootNorm = root.getCanonicalPath().replace('\\', '/');
					String rootPrefix = rootNorm.endsWith("/") ? rootNorm : rootNorm + "/";
					if (canonNorm.startsWith(rootPrefix))
					{
						allowed = true;
						break;
					}
				}
			}
			return allowed ? canonical : null;
		}
		catch (Exception e)
		{
			return null;
		}
	}

	/**
	 * Tokenizes CLI parameters safely without invoking a shell; returns null if shell metacharacters exist.
	 */
	@Nullable
	public static List<String> tokenizeAndValidateArgs(@Nullable String rawParams)
	{
		if (rawParams == null || rawParams.trim().isEmpty())
			return Collections.emptyList();
		if (SHELL_META_PATTERN.matcher(rawParams).find())
			return null;

		List<String> args = new ArrayList<>();
		StringBuilder current = new StringBuilder();
		char quote = 0;
		for (int i = 0; i < rawParams.length(); i++)
		{
			char c = rawParams.charAt(i);
			if (quote != 0)
			{
				if (c == quote)
					quote = 0;
				else
					current.append(c);
			}
			else if (c == '"' || c == '\'')
			{
				quote = c;
			}
			else if (Character.isWhitespace(c))
			{
				if (current.length() > 0)
				{
					args.add(current.toString());
					current.setLength(0);
				}
			}
			else
			{
				current.append(c);
			}
		}
		if (quote != 0)
			return null;
		if (current.length() > 0)
			args.add(current.toString());
		return args;
	}

	/**
	 * Validates a raw URI string before attaching it to an outgoing Intent.
	 * Rejects file:// URIs and internal app content provider URIs to block cross-app leak/grant abuse.
	 */
	public static boolean isSafeExternalIntentUriString(@Nullable String selfPackage, @Nullable String rawUri)
	{
		if (rawUri == null || rawUri.trim().isEmpty())
			return true;
		try
		{
			java.net.URI parsed = new java.net.URI(rawUri.trim());
			String scheme = parsed.getScheme();
			if (scheme != null && "file".equalsIgnoreCase(scheme))
				return false;
			if (scheme != null && "content".equalsIgnoreCase(scheme))
			{
				String authority = parsed.getAuthority();
				if (authority != null && selfPackage != null
						&& authority.toLowerCase(Locale.US).startsWith(selfPackage.toLowerCase(Locale.US)))
					return false;
			}
		}
		catch (Exception e)
		{
			String lower = rawUri.trim().toLowerCase(Locale.US);
			if (lower.startsWith("file:"))
				return false;
		}
		return true;
	}

	/**
	 * Validates an intent data or stream URI before attaching it to an outgoing Intent.
	 * Rejects file:// URIs and internal app content provider URIs to block cross-app leak/grant abuse.
	 */
	public static boolean isSafeExternalIntentUri(@Nullable String selfPackage, @Nullable Uri uri)
	{
		return uri == null || isSafeExternalIntentUriString(selfPackage, uri.toString());
	}

	/**
	 * Strips dangerous URI permission flags and blocks targeting unexported/protected self components.
	 * Returns true if the Intent is safe to dispatch.
	 */
	public static boolean validateAndSanitizeOutgoingIntent(@Nullable Context context, @Nullable Intent intent, boolean isActivityLaunch)
	{
		if (intent == null)
			return false;

		intent.removeFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
				| Intent.FLAG_GRANT_WRITE_URI_PERMISSION
				| Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
				| Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);

		String selfPkg = context != null ? context.getPackageName() : null;
		if (!isSafeExternalIntentUri(selfPkg, intent.getData()))
			return false;

		ComponentName comp = intent.getComponent();
		if (comp != null && selfPkg != null && selfPkg.equalsIgnoreCase(comp.getPackageName()))
		{
			String simpleName = comp.getClassName();
			int dot = simpleName.lastIndexOf('.');
			String shortName = dot >= 0 ? simpleName.substring(dot + 1) : simpleName;
			if (PROTECTED_SELF_COMPONENTS.contains(shortName))
				return false;

			if (isActivityLaunch && context != null)
			{
				try
				{
					ActivityInfo info = context.getPackageManager().getActivityInfo(comp, 0);
					if (info == null || !info.exported)
						return false;
				}
				catch (PackageManager.NameNotFoundException e)
				{
					return false;
				}
			}
		}

		if (isActivityLaunch && context != null && HardeningMode.current() == HardeningMode.HARDENED)
		{
			ResolveInfo resolved = context.getPackageManager().resolveActivity(intent, 0);
			if (resolved != null && resolved.activityInfo != null && !resolved.activityInfo.exported)
				return false;
		}
		return true;
	}
}
