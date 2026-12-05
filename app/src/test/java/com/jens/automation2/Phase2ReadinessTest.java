// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.Manifest;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class Phase2ReadinessTest
{
	private static RuleReadinessEvaluator.Environment envWith(
			final String flavor,
			final HardeningMode mode,
			final boolean bridgeOnline,
			final boolean termuxInstalled,
			final boolean a11yEnabled,
			final String... grantedPerms)
	{
		final Set<String> granted = new HashSet<>(Arrays.asList(grantedPerms));
		return new RuleReadinessEvaluator.Environment()
		{
			@Override public int getSdkInt() { return 35; }
			@Override public String getFlavorName() { return flavor; }
			@Override public HardeningMode getHardeningMode() { return mode; }
			@Override public boolean isPermissionGranted(String permission) { return granted.contains(permission); }
			@Override public boolean isTermuxInstalled() { return termuxInstalled; }
			@Override public boolean isBridgeReachable() { return bridgeOnline; }
			@Override public boolean isAccessibilityFeatureEnabled() { return a11yEnabled; }
			@Override public boolean isExternalHttpEnabled() { return false; }
			@Override public String getAllowedExternalDomains() { return ""; }
		};
	}

	@Test
	public void permissionTiers_classifiesCoreRuleAndRestricted()
	{
		assertEquals(PermissionTiers.Tier.CORE, PermissionTiers.getTier(Manifest.permission.FOREGROUND_SERVICE));
		assertEquals(PermissionTiers.Tier.CORE, PermissionTiers.getTier(Manifest.permission.FOREGROUND_SERVICE_SPECIAL_USE));
		assertEquals(PermissionTiers.Tier.CORE, PermissionTiers.getTier(Manifest.permission.POST_NOTIFICATIONS));

		assertEquals(PermissionTiers.Tier.RULE_SPECIFIC, PermissionTiers.getTier(Manifest.permission.ANSWER_PHONE_CALLS));
		assertEquals(PermissionTiers.Tier.RULE_SPECIFIC, PermissionTiers.getTier(TermuxCommandAction.PERMISSION_RUN_COMMAND));

		assertEquals(PermissionTiers.Tier.RESTRICTED_OPTIONAL, PermissionTiers.getTier(Manifest.permission.SEND_SMS));
		assertEquals(PermissionTiers.Tier.RESTRICTED_OPTIONAL, PermissionTiers.getTier(Manifest.permission.SYSTEM_ALERT_WINDOW));

		// Core service starts even if all optional/restricted perms are missing
		assertTrue(PermissionTiers.areCorePermissionsGranted(35, p ->
				PermissionTiers.getTier(p) == PermissionTiers.Tier.CORE));
		assertFalse(PermissionTiers.areCorePermissionsGranted(35, p -> false));
	}

	@Test
	public void restrictedSettings_detectedForSideloadedApi33Plus()
	{
		assertTrue(PermissionTiers.isRestrictedSettingsCandidate(Manifest.permission.SEND_SMS, 33));
		assertTrue(PermissionTiers.isRestrictedSettingsCandidate(Manifest.permission.BIND_ACCESSIBILITY_SERVICE, 35));
		assertFalse(PermissionTiers.isRestrictedSettingsCandidate(Manifest.permission.SEND_SMS, 31));
		assertFalse(PermissionTiers.isRestrictedSettingsCandidate(Manifest.permission.ANSWER_PHONE_CALLS, 35));
	}

	@Test
	public void ruleReadiness_readyPartialBlockedStates()
	{
		Rule rule = new Rule();
		rule.setName("AI Answer");

		Trigger phoneTrigger = new Trigger();
		phoneTrigger.setTriggerType(Trigger.Trigger_Enum.phoneCall);
		rule.setTriggerSet(new ArrayList<>(Collections.singletonList(phoneTrigger)));

		Action answer = new Action();
		answer.setAction(Action.Action_Enum.answerPhoneCall);
		Action bridge = new Action();
		bridge.setAction(Action.Action_Enum.localBridge);
		rule.setActionSet(new ArrayList<>(Arrays.asList(answer, bridge)));

		// All granted + bridge online => READY
		RuleReadinessEvaluator.ReadinessReport ready = RuleReadinessEvaluator.evaluate(
				rule,
				envWith("apkFlavor", HardeningMode.HARDENED, true, true, false,
						Manifest.permission.READ_PHONE_STATE,
						Manifest.permission.READ_CALL_LOG,
						Manifest.permission.ANSWER_PHONE_CALLS));
		assertEquals(RuleReadinessEvaluator.ReadinessStatus.READY, ready.status);
		assertTrue(ready.missingItems.isEmpty());

		// Permissions granted, optional bridge offline => PARTIAL
		RuleReadinessEvaluator.ReadinessReport partial = RuleReadinessEvaluator.evaluate(
				rule,
				envWith("apkFlavor", HardeningMode.HARDENED, false, true, false,
						Manifest.permission.READ_PHONE_STATE,
						Manifest.permission.READ_CALL_LOG,
						Manifest.permission.ANSWER_PHONE_CALLS));
		assertEquals(RuleReadinessEvaluator.ReadinessStatus.PARTIAL, partial.status);
		assertEquals(1, partial.missingItems.size());

		// Missing ANSWER_PHONE_CALLS => BLOCKED
		RuleReadinessEvaluator.ReadinessReport blocked = RuleReadinessEvaluator.evaluate(
				rule,
				envWith("apkFlavor", HardeningMode.HARDENED, true, true, false,
						Manifest.permission.READ_PHONE_STATE,
						Manifest.permission.READ_CALL_LOG));
		assertEquals(RuleReadinessEvaluator.ReadinessStatus.BLOCKED, blocked.status);
	}

	@Test
	public void ruleReadiness_enforcesParanoidAndFlavorRestrictions()
	{
		Rule smsRule = new Rule();
		smsRule.setName("SMS Reply");
		smsRule.setTriggerSet(new ArrayList<>());
		Action sms = new Action();
		sms.setAction(Action.Action_Enum.sendTextMessage);
		smsRule.setActionSet(new ArrayList<>(Collections.singletonList(sms)));

		// Blocked in PARANOID
		RuleReadinessEvaluator.ReadinessReport paranoid = RuleReadinessEvaluator.evaluate(
				smsRule, envWith("apkFlavor", HardeningMode.PARANOID, true, true, false, Manifest.permission.SEND_SMS));
		assertEquals(RuleReadinessEvaluator.ReadinessStatus.BLOCKED, paranoid.status);

		// Blocked in liteFlavor
		RuleReadinessEvaluator.ReadinessReport lite = RuleReadinessEvaluator.evaluate(
				smsRule, envWith("liteFlavor", HardeningMode.HARDENED, true, true, false, Manifest.permission.SEND_SMS));
		assertEquals(RuleReadinessEvaluator.ReadinessStatus.BLOCKED, lite.status);

		// Restricted Settings fixType when SEND_SMS missing on API 35
		RuleReadinessEvaluator.ReadinessReport missingSms = RuleReadinessEvaluator.evaluate(
				smsRule, envWith("apkFlavor", HardeningMode.HARDENED, true, true, false));
		assertEquals(RuleReadinessEvaluator.ReadinessStatus.BLOCKED, missingSms.status);
		assertEquals(RuleReadinessEvaluator.FixType.RESTRICTED_SETTINGS, missingSms.missingItems.get(0).fixType);
	}
}
