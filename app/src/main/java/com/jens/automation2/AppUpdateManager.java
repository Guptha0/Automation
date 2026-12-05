// SPDX-License-Identifier: GPL-3.0-or-later
/*
 * Modifications Copyright (C) 2026 C V PRAJWAL GUPTHA
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 */
package com.jens.automation2;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

/**
 * Tracks versionCode and data schema version across in-place APK upgrades using strictly
 * additive, non-destructive checks so EncryptedSharedPreferences, Android Keystore keys,
 * bridge tokens, VIP/block lists, and user rules are preserved cleanly across updates.
 */
public final class AppUpdateManager
{
	public static final int CURRENT_DATA_SCHEMA_VERSION = 2;
	public static final String KEY_LAST_SEEN_VERSION_CODE = "app_last_seen_version_code";
	public static final String KEY_LAST_SEEN_VERSION_NAME = "app_last_seen_version_name";
	public static final String KEY_DATA_SCHEMA_VERSION = "app_data_schema_version";
	public static final String KEY_LAST_UPDATED_AT_MS = "app_last_updated_at_ms";

	public static final class UpdateResult
	{
		public final int previousVersionCode;
		public final int currentVersionCode;
		public final int previousSchemaVersion;
		public final int currentSchemaVersion;
		public final boolean upgraded;

		public UpdateResult(
				int previousVersionCode,
				int currentVersionCode,
				int previousSchemaVersion,
				int currentSchemaVersion,
				boolean upgraded)
		{
			this.previousVersionCode = previousVersionCode;
			this.currentVersionCode = currentVersionCode;
			this.previousSchemaVersion = previousSchemaVersion;
			this.currentSchemaVersion = currentSchemaVersion;
			this.upgraded = upgraded;
		}
	}

	private AppUpdateManager() {}

	/**
	 * Runs once during Application startup and MY_PACKAGE_REPLACED broadcast.
	 * Never clears preferences, never deletes Keystore keys, and never resets user lists.
	 */
	public static synchronized UpdateResult ensureMigrated(Context context)
	{
		Context appCtx = context.getApplicationContext();
		SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(appCtx);
		UpdateResult result = migratePreferences(prefs, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME);
		if (result.upgraded && result.previousVersionCode > 0)
		{
			Miscellaneous.logEvent(
					"i",
					"AppUpdate",
					"In-place upgrade preserved user data: "
							+ result.previousVersionCode + " -> " + result.currentVersionCode
							+ " (schema " + result.previousSchemaVersion + " -> " + result.currentSchemaVersion + ")",
					2);
		}
		return result;
	}

	/**
	 * Pure additive preference metadata updater, safe to test without Android framework side effects.
	 */
	public static UpdateResult migratePreferences(SharedPreferences prefs, int currentVersionCode, String currentVersionName)
	{
		int prevVersion = prefs.getInt(KEY_LAST_SEEN_VERSION_CODE, 0);
		int prevSchema = prefs.getInt(KEY_DATA_SCHEMA_VERSION, 0);
		boolean needsUpdate = (prevVersion < currentVersionCode) || (prevSchema < CURRENT_DATA_SCHEMA_VERSION);

		if (needsUpdate)
		{
			SharedPreferences.Editor editor = prefs.edit();
			// Additive metadata writes only; never call editor.clear() or overwrite user keys.
			editor.putInt(KEY_LAST_SEEN_VERSION_CODE, currentVersionCode);
			editor.putString(KEY_LAST_SEEN_VERSION_NAME, currentVersionName != null ? currentVersionName : "");
			editor.putInt(KEY_DATA_SCHEMA_VERSION, CURRENT_DATA_SCHEMA_VERSION);
			editor.putLong(KEY_LAST_UPDATED_AT_MS, System.currentTimeMillis());
			editor.apply();
		}

		return new UpdateResult(
				prevVersion,
				currentVersionCode,
				prevSchema,
				CURRENT_DATA_SCHEMA_VERSION,
				needsUpdate
		);
	}

	/**
	 * Builds the HTTPS GitHub Releases URL from R.string.project_url if configured; otherwise null.
	 */
	public static String buildReleasesUrl(String projectUrl)
	{
		if (projectUrl == null)
			return null;
		String trimmed = projectUrl.trim();
		if (trimmed.isEmpty() || !trimmed.startsWith("https://"))
			return null;
		while (trimmed.endsWith("/"))
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		if (trimmed.endsWith("/releases"))
			return trimmed;
		return trimmed + "/releases";
	}
}
