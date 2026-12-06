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

import android.content.SharedPreferences;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.*;

/**
 * Verifies custom adaptive/legacy launcher icon assets, monochrome notification icon,
 * versionCode 211 bump, Check for Updates links, and non-destructive AppUpdateManager migration.
 */
public class Phase15BrandingAndUpdateTest
{
	private static Path resolveAppRoot()
	{
		Path p = Paths.get("src", "main");
		if (Files.isDirectory(p))
			return Paths.get(".");
		return Paths.get("app");
	}

	private static Path resolveRepoRoot()
	{
		Path appRoot = resolveAppRoot();
		if (appRoot.toString().equals("."))
			return Paths.get("..");
		return Paths.get(".");
	}

	private static final class MapSharedPreferences implements SharedPreferences
	{
		final Map<String, Object> data = new HashMap<>();

		@Override public Map<String, ?> getAll() { return new HashMap<>(data); }
		@Override public String getString(String key, String defValue) { Object v = data.get(key); return v instanceof String ? (String) v : defValue; }
		@Override @SuppressWarnings("unchecked") public Set<String> getStringSet(String key, Set<String> defValues) { Object v = data.get(key); return v instanceof Set ? (Set<String>) v : defValues; }
		@Override public int getInt(String key, int defValue) { Object v = data.get(key); return v instanceof Integer ? (Integer) v : defValue; }
		@Override public long getLong(String key, long defValue) { Object v = data.get(key); return v instanceof Long ? (Long) v : defValue; }
		@Override public float getFloat(String key, float defValue) { Object v = data.get(key); return v instanceof Float ? (Float) v : defValue; }
		@Override public boolean getBoolean(String key, boolean defValue) { Object v = data.get(key); return v instanceof Boolean ? (Boolean) v : defValue; }
		@Override public boolean contains(String key) { return data.containsKey(key); }
		@Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {}
		@Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {}

		@Override
		public Editor edit()
		{
			return new Editor()
			{
				final Map<String, Object> staged = new HashMap<>();
				final Set<String> removals = new HashSet<>();
				boolean clearAll = false;

				@Override public Editor putString(String key, String value) { staged.put(key, value); return this; }
				@Override public Editor putStringSet(String key, Set<String> values) { staged.put(key, values); return this; }
				@Override public Editor putInt(String key, int value) { staged.put(key, value); return this; }
				@Override public Editor putLong(String key, long value) { staged.put(key, value); return this; }
				@Override public Editor putFloat(String key, float value) { staged.put(key, value); return this; }
				@Override public Editor putBoolean(String key, boolean value) { staged.put(key, value); return this; }
				@Override public Editor remove(String key) { removals.add(key); return this; }
				@Override public Editor clear() { clearAll = true; return this; }
				@Override public boolean commit() { apply(); return true; }
				@Override public void apply()
				{
					if (clearAll) data.clear();
					for (String r : removals) data.remove(r);
					data.putAll(staged);
				}
			};
		}
	}

	@Test
	public void testInPlaceUpgradePreservesExistingUserSettingsAndLists()
	{
		MapSharedPreferences prefs = new MapSharedPreferences();
		prefs.data.put(AppUpdateManager.KEY_LAST_SEEN_VERSION_CODE, 210);
		prefs.data.put(AppUpdateManager.KEY_DATA_SCHEMA_VERSION, 1);
		prefs.data.put("cs_allowlist", "+15550001111");
		prefs.data.put("cs_blocklist", "+15550009999");
		prefs.data.put("callScreeningBridgeUrl", "http://127.0.0.1:8765");
		prefs.data.put("uiTheme", "1");

		AppUpdateManager.UpdateResult first = AppUpdateManager.migratePreferences(prefs, 212, "2.1.2-hardened");
		assertTrue(first.upgraded);
		assertEquals(210, first.previousVersionCode);
		assertEquals(212, first.currentVersionCode);
		assertEquals(2, first.currentSchemaVersion);

		// Verify user data was NOT wiped or altered
		assertEquals("+15550001111", prefs.getString("cs_allowlist", ""));
		assertEquals("+15550009999", prefs.getString("cs_blocklist", ""));
		assertEquals("http://127.0.0.1:8765", prefs.getString("callScreeningBridgeUrl", ""));
		assertEquals("1", prefs.getString("uiTheme", ""));
		assertEquals(212, prefs.getInt(AppUpdateManager.KEY_LAST_SEEN_VERSION_CODE, 0));

		// Second startup at same version is a no-op
		AppUpdateManager.UpdateResult second = AppUpdateManager.migratePreferences(prefs, 212, "2.1.2-hardened");
		assertFalse(second.upgraded);
	}

	@Test
	public void testBuildReleasesUrlHandlesBlankAndHttpsInputs()
	{
		assertNull(AppUpdateManager.buildReleasesUrl(null));
		assertNull(AppUpdateManager.buildReleasesUrl(""));
		assertNull(AppUpdateManager.buildReleasesUrl("   "));
		assertNull(AppUpdateManager.buildReleasesUrl("http://example.com/repo"));
		assertEquals("https://github.com/example/automation/releases",
				AppUpdateManager.buildReleasesUrl("https://github.com/example/automation"));
		assertEquals("https://github.com/example/automation/releases",
				AppUpdateManager.buildReleasesUrl("https://github.com/example/automation/"));
		assertEquals("https://github.com/example/automation/releases",
				AppUpdateManager.buildReleasesUrl("https://github.com/example/automation/releases"));
	}

	@Test
	public void testLauncherAssetsVersionBumpAndRawLogoCleanup() throws Exception
	{
		Path appRoot = resolveAppRoot();
		Path repoRoot = resolveRepoRoot();

		String buildGradle = new String(Files.readAllBytes(appRoot.resolve("build.gradle")), StandardCharsets.UTF_8);
		assertTrue(buildGradle.contains("namespace 'com.jens.automation2'"));
		assertTrue(buildGradle.contains("applicationId \"io.github.guptha0.automation\""));
		assertTrue(buildGradle.contains("versionCode 212"));
		assertTrue(buildGradle.contains("versionName \"2.1.2-hardened\""));

		String expectedAuthority = FileShareProvider.getAuthority();
		assertEquals(BuildConfig.APPLICATION_ID + ".fileprovider", expectedAuthority);
		assertEquals("content://" + expectedAuthority + "/test.csv", FileShareProvider.buildUriString("test.csv"));

		for (String flavor : new String[]{"apkFlavor", "fdroidFlavor", "googlePlayFlavor", "liteFlavor"})
		{
			String manifest = new String(Files.readAllBytes(appRoot.resolve("src/" + flavor + "/AndroidManifest.xml")), StandardCharsets.UTF_8);
			assertTrue(flavor + " must use ${applicationId}.fileprovider", manifest.contains("android:authorities=\"${applicationId}.fileprovider\""));
		}

		String backupRules = new String(Files.readAllBytes(appRoot.resolve("src/main/res/xml/backup_rules.xml")), StandardCharsets.UTF_8);
		assertTrue(backupRules.contains("io.github.guptha0.automation_preferences.xml"));
		assertTrue(Files.exists(repoRoot.resolve("tools/fdroid/io.github.guptha0.automation.yml")));
		assertFalse(Files.exists(repoRoot.resolve("tools/fdroid/com.jens.automation2.yml")));

		String bgXml = new String(Files.readAllBytes(appRoot.resolve("src/main/res/drawable/ic_launcher_background.xml")), StandardCharsets.UTF_8);
		assertTrue(bgXml.contains("#0D131A"));
		assertFalse(bgXml.contains("#3DDC84"));

		assertFalse(Files.exists(appRoot.resolve("src/main/res/drawable-v24/ic_launcher_foreground.xml")));
		assertTrue(Files.exists(appRoot.resolve("src/main/res/drawable-nodpi/ic_launcher_foreground.png")));
		assertTrue(Files.exists(appRoot.resolve("src/main/res/drawable/ic_stat_automation.xml")));

		String anydpi = new String(Files.readAllBytes(appRoot.resolve("src/main/res/mipmap-anydpi-v26/ic_launcher.xml")), StandardCharsets.UTF_8);
		assertTrue(anydpi.contains("@drawable/ic_launcher_background"));
		assertTrue(anydpi.contains("@drawable/ic_launcher_foreground"));
		assertTrue(anydpi.contains("@drawable/ic_stat_automation"));

		for (String density : new String[]{"mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"})
		{
			assertTrue(Files.exists(appRoot.resolve("src/main/res/mipmap-" + density + "/ic_launcher.png")));
			assertTrue(Files.exists(appRoot.resolve("src/main/res/mipmap-" + density + "/ic_launcher_round.png")));
		}

		assertTrue(Files.exists(repoRoot.resolve("fastlane/metadata/android/en-US/images/icon.png")));
		assertFalse("Raw root jpg should be deleted before release", Files.exists(repoRoot.resolve("ultra-cool-futuristic-app-icon.jpg")));

		String aboutXml = new String(Files.readAllBytes(appRoot.resolve("src/main/res/layout/activity_about.xml")), StandardCharsets.UTF_8);
		String overviewXml = new String(Files.readAllBytes(appRoot.resolve("src/main/res/layout/main_overview_layout.xml")), StandardCharsets.UTF_8);
		assertTrue(aboutXml.contains("@mipmap/ic_launcher"));
		assertTrue(overviewXml.contains("@mipmap/ic_launcher"));
	}
}
