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

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.*;

/**
 * Verifies Rule Editor trigger/action picker visibility across flavors and checks
 * Overview header single-line chip layout + app name + adaptive launcher icon wiring.
 */
public class Phase14RulesAndLocationTest
{
	private static Path resolveAppRoot()
	{
		Path p = Paths.get("src", "main");
		if (Files.isDirectory(p))
			return Paths.get(".");
		return Paths.get("app");
	}

	@Test
	public void testApkFlavorShowsAllTriggersWhenPermissionsDeclared()
	{
		for (Trigger.Trigger_Enum t : Trigger.Trigger_Enum.values())
		{
			assertTrue("Expected trigger visible in apkFlavor: " + t,
					ActivityManageRule.isTriggerVisibleInPicker(t, AutomationService.flavor_name_apk, true, true));
		}
		assertFalse(ActivityManageRule.isTriggerVisibleInPicker(
				Trigger.Trigger_Enum.phoneCall, AutomationService.flavor_name_apk, false, true));
		assertFalse(ActivityManageRule.isTriggerVisibleInPicker(
				Trigger.Trigger_Enum.calendarEvent, AutomationService.flavor_name_apk, true, false));
	}

	@Test
	public void testLiteFlavorExposesSafeTriggerSubsetIncludingScreeningTriggers()
	{
		assertTrue(ActivityManageRule.isTriggerVisibleInPicker(
				Trigger.Trigger_Enum.timeFrame, AutomationService.flavor_name_lite, false, false));
		assertTrue(ActivityManageRule.isTriggerVisibleInPicker(
				Trigger.Trigger_Enum.batteryLevel, AutomationService.flavor_name_lite, false, false));
		assertTrue(ActivityManageRule.isTriggerVisibleInPicker(
				Trigger.Trigger_Enum.screeningSessionFinished, AutomationService.flavor_name_lite, false, false));
		assertTrue(ActivityManageRule.isTriggerVisibleInPicker(
				Trigger.Trigger_Enum.bridgeStatusChanged, AutomationService.flavor_name_lite, false, false));
		assertTrue(ActivityManageRule.isTriggerVisibleInPicker(
				Trigger.Trigger_Enum.manualOnly, AutomationService.flavor_name_lite, false, false));

		// Requires ACCESS_WIFI_STATE / ACCESS_FINE_LOCATION not declared in liteFlavor
		assertFalse(ActivityManageRule.isTriggerVisibleInPicker(
				Trigger.Trigger_Enum.wifiConnection, AutomationService.flavor_name_lite, false, false));
		assertFalse(ActivityManageRule.isTriggerVisibleInPicker(
				Trigger.Trigger_Enum.pointOfInterest, AutomationService.flavor_name_lite, false, false));
	}

	@Test
	public void testApkAndLiteActionPickerVisibility()
	{
		for (Action.Action_Enum a : Action.Action_Enum.values())
		{
			assertTrue("Expected action visible in apkFlavor: " + a,
					ActivityManageRule.isActionVisibleInPicker(a, AutomationService.flavor_name_apk, true, true, true, true));
		}

		// Lite flavor hides privileged/missing-permission actions while keeping safe + screening actions
		assertFalse(ActivityManageRule.isActionVisibleInPicker(
				Action.Action_Enum.sendTextMessage, AutomationService.flavor_name_lite, false, true, false, false));
		assertFalse(ActivityManageRule.isActionVisibleInPicker(
				Action.Action_Enum.takeScreenshot, AutomationService.flavor_name_lite, false, true, false, false));
		assertTrue(ActivityManageRule.isActionVisibleInPicker(
				Action.Action_Enum.localBridge, AutomationService.flavor_name_lite, false, true, false, false));
		assertTrue(ActivityManageRule.isActionVisibleInPicker(
				Action.Action_Enum.answerPhoneCall, AutomationService.flavor_name_lite, false, true, false, false));
		assertTrue(ActivityManageRule.isActionVisibleInPicker(
				Action.Action_Enum.modifyCallerList, AutomationService.flavor_name_lite, false, true, false, false));
		assertTrue(ActivityManageRule.isActionVisibleInPicker(
				Action.Action_Enum.toggleBridgeHelper, AutomationService.flavor_name_lite, false, true, false, false));
	}

	@Test
	public void testAppNameOverviewHeaderPillAndAdaptiveIcons() throws Exception
	{
		Path appRoot = resolveAppRoot();
		String enStrings = new String(Files.readAllBytes(appRoot.resolve("src/main/res/values/strings.xml")), StandardCharsets.UTF_8);
		String plStrings = new String(Files.readAllBytes(appRoot.resolve("src/main/res/values-pl/strings.xml")), StandardCharsets.UTF_8);
		String overviewXml = new String(Files.readAllBytes(appRoot.resolve("src/main/res/layout/main_overview_layout.xml")), StandardCharsets.UTF_8);
		String poiXml = new String(Files.readAllBytes(appRoot.resolve("src/main/res/layout/activity_manage_specific_poi.xml")), StandardCharsets.UTF_8);

		assertTrue(enStrings.contains("<string name=\"app_name\" translatable=\"false\">Automation</string>"));
		assertTrue(plStrings.contains("<string name=\"app_name\" translatable=\"false\">Automation</string>"));

		assertTrue(overviewXml.contains("android:layout_weight=\"1\""));
		assertTrue(overviewXml.contains("android:singleLine=\"true\""));
		assertTrue(overviewXml.contains("android:id=\"@+id/tvOverviewVersionChip\""));
		assertTrue(poiXml.contains("android:id=\"@+id/tvPoiAccuracyStatus\""));

		for (String flavor : new String[]{"apkFlavor", "fdroidFlavor", "googlePlayFlavor", "liteFlavor"})
		{
			String manifest = new String(Files.readAllBytes(appRoot.resolve("src/" + flavor + "/AndroidManifest.xml")), StandardCharsets.UTF_8);
			assertTrue(flavor + " missing @mipmap/ic_launcher", manifest.contains("android:icon=\"@mipmap/ic_launcher\""));
			assertTrue(flavor + " missing @mipmap/ic_launcher_round", manifest.contains("android:roundIcon=\"@mipmap/ic_launcher_round\""));
		}
	}
}
