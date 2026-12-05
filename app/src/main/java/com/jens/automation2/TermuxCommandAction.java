// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Hardened Termux RUN_COMMAND integration.
 * Enforces script path allowlisting under /data/data/com.termux/files/home/call_screener/
 * and strips/blocks shell command injection characters in arguments.
 */
public class TermuxCommandAction
{
	public static final String TERMUX_PACKAGE = "com.termux";
	public static final String TERMUX_RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService";
	public static final String ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND";
	public static final String PERMISSION_RUN_COMMAND = "com.termux.permission.RUN_COMMAND";

	public static final String EXTRA_COMMAND_PATH = "com.termux.RUN_COMMAND_PATH";
	public static final String EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS";
	public static final String EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR";
	public static final String EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND";
	public static final String EXTRA_PENDING_INTENT = "com.termux.RUN_COMMAND_PENDING_INTENT";

	public static final String ALLOWED_SCRIPT_DIR = "/data/data/com.termux/files/home/call_screener";
	public static final String DEFAULT_SCRIPT_PATH = ALLOWED_SCRIPT_DIR + "/handler.sh";
	private static final String LEGACY_SCRIPT_DIR = "/data/data/com.termux/files/home/ai_mobile_bridge";
	private static final String LEGACY_TILDE_PREFIX = "~/ai_mobile_bridge/";
	private static final String LEGACY_DEFAULT_SCRIPT = "screen_call.sh";
	public static final int MAX_ARG_LENGTH = 256;
	public static final int MAX_ARGS_COUNT = 8;

	private static final Pattern SAFE_SCRIPT_NAME = Pattern.compile("^[a-zA-Z0-9._-]+\\.sh$");
	private static final Pattern DANGEROUS_SHELL_CHARS = Pattern.compile("[;|&`$()<>\\n\\r\\x00\\\\\\t]");

	public static boolean isTermuxInstalled(Context context)
	{
		if (context == null) return false;
		try
		{
			context.getPackageManager().getPackageInfo(TERMUX_PACKAGE, 0);
			return true;
		}
		catch (PackageManager.NameNotFoundException e)
		{
			return false;
		}
	}

	public static boolean hasRunCommandPermission(Context context)
	{
		if (context == null) return false;
		return ContextCompat.checkSelfPermission(context, PERMISSION_RUN_COMMAND) == PackageManager.PERMISSION_GRANTED;
	}

	/**
	 * Validates and canonicalizes a Termux script path against the strict allowlist directory.
	 * Returns null if the path escapes ALLOWED_SCRIPT_DIR, contains traversal/null bytes,
	 * or is not a safe .sh script filename.
	 */
	public static String validateAndNormalizeScriptPath(String rawPath)
	{
		if (rawPath == null)
			return null;
		String trimmed = rawPath.trim();
		if (trimmed.isEmpty() || trimmed.indexOf('\0') >= 0 || trimmed.contains("..") || trimmed.contains("/./") || trimmed.contains("\\"))
			return null;

		try
		{
			// Normalize path lexically (since Termux's private /data/data/com.termux path is not readable by Automation)
			String normalized = new File(trimmed).toPath().normalize().toString().replace('\\', '/');
			if (!normalized.startsWith(ALLOWED_SCRIPT_DIR + "/"))
				return null;

			String relative = normalized.substring((ALLOWED_SCRIPT_DIR + "/").length());
			// Disallow nested hidden/traversal segments; allow safe subpaths ending in <safe>.sh
			String[] segments = relative.split("/");
			for (int i = 0; i < segments.length; i++)
			{
				String seg = segments[i];
				if (seg.isEmpty() || seg.startsWith("."))
					return null;
				if (i == segments.length - 1)
				{
					if (!SAFE_SCRIPT_NAME.matcher(seg).matches())
						return null;
				}
				else
				{
					if (!seg.matches("^[a-zA-Z0-9._-]+$"))
						return null;
				}
			}
			return normalized;
		}
		catch (Exception e)
		{
			return null;
		}
	}

	/**
	 * Sanitizes a single argument before passing to Termux RUN_COMMAND_ARGUMENTS.
	 * Rejects/removes shell metacharacters and enforces MAX_ARG_LENGTH to prevent injection/overflow.
	 */
	public static String sanitizeArgument(String arg)
	{
		if (arg == null) return "";
		String cleaned = DANGEROUS_SHELL_CHARS.matcher(arg).replaceAll("");
		if (cleaned.length() > MAX_ARG_LENGTH)
			cleaned = cleaned.substring(0, MAX_ARG_LENGTH);
		return cleaned;
	}

	public static boolean containsUnsafeShellChars(String input)
	{
		if (input == null) return false;
		return DANGEROUS_SHELL_CHARS.matcher(input).find();
	}

	public static boolean runTermuxCommand(Context context, boolean runInBackground, String parameter2)
	{
		if (context == null)
			return false;

		String[] parts = parameter2 != null ? parameter2.split(Action.actionParameter2Split, -1) : new String[0];
		String rawPath = (parts.length > 0 && !parts[0].trim().isEmpty()) ? parts[0].trim() : DEFAULT_SCRIPT_PATH;
		String rawArgs = (parts.length > 1) ? parts[1].trim() : "";

		try
		{
			ActionSequencer.ExecutionContext seqCtx = ActionSequencer.currentExecutionContext();
			rawPath = ActionSequencer.substitutePlaceholders(Miscellaneous.replaceVariablesInText(rawPath, context), seqCtx);
			if (!rawArgs.isEmpty())
				rawArgs = ActionSequencer.substitutePlaceholders(Miscellaneous.replaceVariablesInText(rawArgs, context), seqCtx);
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("w", "TermuxCommandAction", "Variable replacement warning: " + e.getMessage(), 3);
		}

		String validatedPath = validateAndNormalizeScriptPath(rawPath);
		if (validatedPath == null)
		{
			Miscellaneous.logEvent("e", "TermuxCommandAction", "Blocked non-allowlisted Termux script path: " + rawPath, 1);
			CallScreeningManager.recordOutcome(context, CallScreeningLogDb.OUTCOME_FAILED,
					"Blocked unsafe script path outside " + ALLOWED_SCRIPT_DIR);
			return false;
		}

		if (!isTermuxInstalled(context))
		{
			Miscellaneous.logEvent("e", "TermuxCommandAction", "Termux (com.termux) is not installed.", 1);
			CallScreeningManager.recordOutcome(context, CallScreeningLogDb.OUTCOME_FAILED, "Termux app not installed");
			return false;
		}

		if (!hasRunCommandPermission(context))
		{
			Miscellaneous.logEvent("e", "TermuxCommandAction", "com.termux.permission.RUN_COMMAND not granted.", 1);
			CallScreeningManager.recordOutcome(context, CallScreeningLogDb.OUTCOME_FAILED, "Missing com.termux.permission.RUN_COMMAND");
			return false;
		}

		Intent intent = new Intent();
		intent.setComponent(new ComponentName(TERMUX_PACKAGE, TERMUX_RUN_COMMAND_SERVICE));
		intent.setAction(ACTION_RUN_COMMAND);
		intent.putExtra(EXTRA_COMMAND_PATH, validatedPath);
		intent.putExtra(EXTRA_BACKGROUND, runInBackground);
		intent.putExtra(EXTRA_WORKDIR, ALLOWED_SCRIPT_DIR);

		String[] parsedArgs = splitArguments(rawArgs);
		if (parsedArgs.length > 0)
		{
			int count = Math.min(parsedArgs.length, MAX_ARGS_COUNT);
			String[] cappedArgs = new String[count];
			for (int i = 0; i < count; i++)
				cappedArgs[i] = sanitizeArgument(parsedArgs[i]);
			intent.putExtra(EXTRA_ARGUMENTS, cappedArgs);
		}

		Intent callbackIntent = new Intent(context, TermuxResultReceiver.class);
		callbackIntent.setPackage(context.getPackageName());
		callbackIntent.setAction(TermuxResultReceiver.ACTION_TERMUX_RESULT);
		int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
			piFlags |= PendingIntent.FLAG_MUTABLE;
		else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
			piFlags |= PendingIntent.FLAG_IMMUTABLE;

		PendingIntent pendingIntent = PendingIntent.getBroadcast(context, (int) (System.currentTimeMillis() & 0x7fffffff), callbackIntent, piFlags);
		intent.putExtra(EXTRA_PENDING_INTENT, pendingIntent);

		try
		{
			CallScreeningManager.armFailsafeTimer(context);
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
				context.startForegroundService(intent);
			else
				context.startService(intent);

			Miscellaneous.logEvent("i", "TermuxCommandAction", "Dispatched verified Termux RUN_COMMAND: " + validatedPath + " (bg=" + runInBackground + ")", 2);
			return true;
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("e", "TermuxCommandAction", "Failed starting Termux RunCommandService: " + Log.getStackTraceString(e), 1);
			CallScreeningManager.recordOutcome(context, CallScreeningLogDb.OUTCOME_FAILED, "Termux launch failed: " + e.getMessage());
			return false;
		}
	}

	public static String[] splitArguments(String rawArgs)
	{
		if (rawArgs == null || rawArgs.trim().isEmpty())
			return new String[0];

		List<String> args = new ArrayList<>();
		StringBuilder current = new StringBuilder();
		boolean inSingleQuote = false;
		boolean inDoubleQuote = false;

		for (int i = 0; i < rawArgs.length(); i++)
		{
			char c = rawArgs.charAt(i);
			if (c == '\'' && !inDoubleQuote)
				inSingleQuote = !inSingleQuote;
			else if (c == '"' && !inSingleQuote)
				inDoubleQuote = !inDoubleQuote;
			else if (Character.isWhitespace(c) && !inSingleQuote && !inDoubleQuote)
			{
				if (current.length() > 0)
				{
					args.add(sanitizeArgument(current.toString()));
					current.setLength(0);
				}
			}
			else
			{
				current.append(c);
			}
		}

		if (current.length() > 0)
			args.add(sanitizeArgument(current.toString()));

		return args.toArray(new String[0]);
	}

	/**
	 * Maps legacy Termux script paths (pre-OSS migration) to the hardened call_screener root.
	 * Leaves paths already outside the legacy prefix untouched.
	 */
	public static String migrateLegacyScriptPath(String rawPath)
	{
		if (rawPath == null)
			return null;
		String trimmed = rawPath.trim();
		if (trimmed.isEmpty())
			return rawPath;

		String normalizedInput = trimmed.replace('\\', '/');
		String legacyPrefix = LEGACY_SCRIPT_DIR + "/";
		String candidate = null;
		if (normalizedInput.startsWith(legacyPrefix))
			candidate = normalizedInput.substring(legacyPrefix.length());
		else if (normalizedInput.equals(LEGACY_SCRIPT_DIR))
			candidate = LEGACY_DEFAULT_SCRIPT;
		else if (normalizedInput.startsWith(LEGACY_TILDE_PREFIX))
			candidate = normalizedInput.substring(LEGACY_TILDE_PREFIX.length());

		if (candidate == null)
			return rawPath;

		if (candidate.isEmpty() || candidate.equals(LEGACY_DEFAULT_SCRIPT))
			return DEFAULT_SCRIPT_PATH;

		String migrated = validateAndNormalizeScriptPath(ALLOWED_SCRIPT_DIR + "/" + candidate);
		return migrated != null ? migrated : DEFAULT_SCRIPT_PATH;
	}

	/**
	 * Migrates a serialized ActionParameter2 string for Action_Enum.termuxCommand cleanly
	 * while preserving any configured script arguments.
	 */
	public static String migrateLegacyParameter2(String parameter2)
	{
		if (parameter2 == null || parameter2.isEmpty())
			return parameter2;
		String[] parts = parameter2.split(Action.actionParameter2Split, -1);
		if (parts.length == 0)
			return parameter2;
		String originalPath = parts[0];
		String migratedPath = migrateLegacyScriptPath(originalPath);
		if (migratedPath == null || migratedPath.equals(originalPath))
			return parameter2;
		if (parts.length == 1)
			return migratedPath;
		StringBuilder sb = new StringBuilder(migratedPath);
		for (int i = 1; i < parts.length; i++)
			sb.append(Action.actionParameter2Split).append(parts[i]);
		return sb.toString();
	}

	/**
	 * Scans an in-memory Rule list and rewrites legacy Termux action script paths.
	 * Returns the number of actions migrated.
	 */
	public static int migrateRuleListIfNeeded(List<Rule> rules)
	{
		if (rules == null || rules.isEmpty())
			return 0;
		int migratedCount = 0;
		for (Rule rule : rules)
		{
			if (rule == null || rule.getActionSet() == null)
				continue;
			for (Action action : rule.getActionSet())
			{
				if (action != null && action.getAction() == Action.Action_Enum.termuxCommand)
				{
					String before = action.getParameter2();
					String after = migrateLegacyParameter2(before);
					if (after != null && !after.equals(before))
					{
						action.setParameter2(after);
						migratedCount++;
					}
				}
			}
		}
		return migratedCount;
	}

	/**
	 * Runs one-time persistence migration of legacy Termux rule paths on app upgrade.
	 */
	public static void migrateRulesOnce(Context context)
	{
		if (context == null || CallScreeningConfigStore.isLegacyTermuxPathMigrated(context))
			return;
		int changed = migrateRuleListIfNeeded(Rule.getRuleCollection());
		if (changed > 0)
		{
			try
			{
				XmlFileInterface.writeFile();
				Miscellaneous.logEvent("i", "TermuxCommandAction", "Migrated " + changed + " legacy Termux rule script path(s) to call_screener.", 2);
			}
			catch (Exception e)
			{
				Miscellaneous.logEvent("w", "TermuxCommandAction", "Failed persisting migrated Termux paths: " + e.getMessage(), 2);
				return;
			}
		}
		CallScreeningConfigStore.setLegacyTermuxPathMigrated(context, true);
	}
}
