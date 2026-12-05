// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.Manifest;
import android.content.Context;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java per-rule readiness & dependency evaluator.
 * Produces READY (green), PARTIAL (yellow), or BLOCKED (red) badges
 * alongside actionable tap-to-fix steps without blocking AutomationService.
 */
public final class RuleReadinessEvaluator
{
	public enum ReadinessStatus
	{
		READY,
		PARTIAL,
		BLOCKED
	}

	public enum FixType
	{
		RUNTIME_PERMISSION,
		RESTRICTED_SETTINGS,
		SPECIAL_ACCESS,
		TERMUX_SETUP,
		BRIDGE_OFFLINE,
		HARDENING_MODE,
		UNSUPPORTED_FLAVOR
	}

	public static final class MissingRequirement
	{
		public final String permissionOrKey;
		public final String title;
		public final String detail;
		public final PermissionTiers.Tier tier;
		public final FixType fixType;
		public final boolean blocking;

		public MissingRequirement(
				String permissionOrKey,
				String title,
				String detail,
				PermissionTiers.Tier tier,
				FixType fixType,
				boolean blocking)
		{
			this.permissionOrKey = permissionOrKey;
			this.title = title;
			this.detail = detail;
			this.tier = tier;
			this.fixType = fixType;
			this.blocking = blocking;
		}
	}

	public static final class ReadinessReport
	{
		public final ReadinessStatus status;
		public final List<MissingRequirement> missingItems;

		public ReadinessReport(ReadinessStatus status, List<MissingRequirement> missingItems)
		{
			this.status = status;
			this.missingItems = missingItems;
		}

		public List<String> getMissingRuntimePermissions()
		{
			List<String> perms = new ArrayList<>();
			for (MissingRequirement item : missingItems)
			{
				if (item.fixType == FixType.RUNTIME_PERMISSION && item.permissionOrKey != null)
					perms.add(item.permissionOrKey);
			}
			return perms;
		}
	}

	public interface Environment
	{
		int getSdkInt();
		String getFlavorName();
		HardeningMode getHardeningMode();
		boolean isPermissionGranted(String permission);
		boolean isTermuxInstalled();
		boolean isBridgeReachable();
		boolean isAccessibilityFeatureEnabled();
		boolean isExternalHttpEnabled();
		String getAllowedExternalDomains();
	}

	private RuleReadinessEvaluator() {}

	public static Environment fromContext(final Context context)
	{
		return new Environment()
		{
			@Override
			public int getSdkInt() { return android.os.Build.VERSION.SDK_INT; }

			@Override
			public String getFlavorName() { return BuildConfig.FLAVOR; }

			@Override
			public HardeningMode getHardeningMode() { return HardeningMode.current(); }

			@Override
			public boolean isPermissionGranted(String permission)
			{
				return ActivityPermissions.havePermission(permission, context);
			}

			@Override
			public boolean isTermuxInstalled()
			{
				return TermuxCommandAction.isTermuxInstalled(context);
			}

			@Override
			public boolean isBridgeReachable()
			{
				return !CallScreeningConfigStore.isWatchdogOfflineNotified(context);
			}

			@Override
			public boolean isAccessibilityFeatureEnabled()
			{
				return Settings.accessibilityFeatureEnabled;
			}

			@Override
			public boolean isExternalHttpEnabled()
			{
				return Settings.allowExternalHttp;
			}

			@Override
			public String getAllowedExternalDomains()
			{
				return Settings.allowedExternalDomains;
			}
		};
	}

	public static ReadinessReport evaluate(Rule rule, Context context)
	{
		return evaluate(rule, fromContext(context));
	}

	public static ReadinessReport evaluate(Rule rule, Environment env)
	{
		List<MissingRequirement> missing = new ArrayList<>();
		if (rule == null || env == null)
			return new ReadinessReport(ReadinessStatus.BLOCKED, missing);

		int sdk = env.getSdkInt();
		String flavor = env.getFlavorName() != null ? env.getFlavorName() : "";
		HardeningMode mode = env.getHardeningMode() != null ? env.getHardeningMode() : HardeningMode.HARDENED;
		Set<String> seenKeys = new LinkedHashSet<>();

		List<Trigger> triggers = rule.getTriggerSet();
		if (triggers != null)
		{
			for (Trigger t : triggers)
			{
				if (t == null || t.getTriggerType() == null)
					continue;
				evaluateTrigger(t, sdk, flavor, env, seenKeys, missing);
			}
		}

		List<Action> actions = rule.getActionSet();
		if (actions != null)
		{
			for (Action a : actions)
			{
				if (a == null || a.getAction() == null)
					continue;
				evaluateAction(a, sdk, flavor, mode, env, seenKeys, missing);
			}
		}

		boolean hasBlocking = false;
		boolean hasNonBlocking = false;
		for (MissingRequirement req : missing)
		{
			if (req.blocking)
				hasBlocking = true;
			else
				hasNonBlocking = true;
		}

		if (hasBlocking)
		{
			// If rule has >= 1 actionable element AND partial non-critical failures, still mark BLOCKED unless advisory only.
			return new ReadinessReport(ReadinessStatus.BLOCKED, missing);
		}
		if (hasNonBlocking)
			return new ReadinessReport(ReadinessStatus.PARTIAL, missing);
		return new ReadinessReport(ReadinessStatus.READY, missing);
	}

	private static void evaluateTrigger(
			Trigger t,
			int sdk,
			String flavor,
			Environment env,
			Set<String> seenKeys,
			List<MissingRequirement> out)
	{
		switch (t.getTriggerType())
		{
			case phoneCall:
				addPermCheck(Manifest.permission.READ_PHONE_STATE, true, sdk, env, seenKeys, out);
				if (!AutomationService.flavor_name_googleplay.equalsIgnoreCase(flavor))
					addPermCheck(Manifest.permission.READ_CALL_LOG, false, sdk, env, seenKeys, out);
				if (t.getTriggerParameter2() != null && t.getTriggerParameter2().contains(Trigger.triggerPhoneCallNumberUnknown))
					addPermCheck(Manifest.permission.READ_CONTACTS, false, sdk, env, seenKeys, out);
				break;
			case bluetoothConnection:
				if (sdk >= 31)
					addPermCheck(Manifest.permission.BLUETOOTH_CONNECT, true, sdk, env, seenKeys, out);
				break;
			case calendarEvent:
				if (AutomationService.flavor_name_googleplay.equalsIgnoreCase(flavor)
						|| AutomationService.flavor_name_lite.equalsIgnoreCase(flavor))
				{
					addUnique(seenKeys, out, new MissingRequirement(
							"flavor_calendar",
							"Calendar trigger unavailable in " + flavor,
							"Install apkFlavor or fdroidFlavor for READ_CALENDAR support.",
							PermissionTiers.Tier.RULE_SPECIFIC,
							FixType.UNSUPPORTED_FLAVOR,
							true));
				}
				else
				{
					addPermCheck(Manifest.permission.READ_CALENDAR, true, sdk, env, seenKeys, out);
				}
				break;
			case pointOfInterest:
			case speed:
				if (AutomationService.flavor_name_lite.equalsIgnoreCase(flavor))
				{
					addUnique(seenKeys, out, new MissingRequirement(
							"flavor_location",
							"Location trigger omitted in liteFlavor",
							"Use apkFlavor or fdroidFlavor for GPS/POI triggers.",
							PermissionTiers.Tier.RULE_SPECIFIC,
							FixType.UNSUPPORTED_FLAVOR,
							true));
				}
				else
				{
					addPermCheck(Manifest.permission.ACCESS_FINE_LOCATION, true, sdk, env, seenKeys, out);
					if (!AutomationService.flavor_name_googleplay.equalsIgnoreCase(flavor))
						addPermCheck(Manifest.permission.ACCESS_BACKGROUND_LOCATION, false, sdk, env, seenKeys, out);
				}
				break;
			case noiseLevel:
				addUnique(seenKeys, out, new MissingRequirement(
						"noiseLevel_removed",
						"Noise trigger retired for Android 14/15 FGS hardening",
						"RECORD_AUDIO / microphone FGS permissions were removed for attack-surface reduction.",
						PermissionTiers.Tier.RESTRICTED_OPTIONAL,
						FixType.UNSUPPORTED_FLAVOR,
						true));
				break;
			case notification:
				if (AutomationService.flavor_name_lite.equalsIgnoreCase(flavor))
				{
					addUnique(seenKeys, out, new MissingRequirement(
							"flavor_notif",
							"Notification listener omitted in liteFlavor",
							"Switch to apkFlavor/fdroidFlavor for Notification triggers.",
							PermissionTiers.Tier.RESTRICTED_OPTIONAL,
							FixType.UNSUPPORTED_FLAVOR,
							true));
				}
				else
				{
					addSpecialCheck(Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE, true, env, seenKeys, out);
				}
				break;
			case timeFrame:
				addSpecialCheck(Manifest.permission.SCHEDULE_EXACT_ALARM, false, env, seenKeys, out);
				break;
			case wifiConnection:
				if (t.getTriggerParameter2() != null && !t.getTriggerParameter2().trim().isEmpty())
					addPermCheck(Manifest.permission.ACCESS_FINE_LOCATION, false, sdk, env, seenKeys, out);
				break;
			case screeningSessionFinished:
			case bridgeStatusChanged:
				if (!env.isBridgeReachable())
				{
					addUnique(seenKeys, out, new MissingRequirement(
							"bridge_offline",
							"Loopback bridge currently offline",
							"Start ~/call_screener/start_bridge.sh in Termux to receive bridge trigger events.",
							PermissionTiers.Tier.RULE_SPECIFIC,
							FixType.BRIDGE_OFFLINE,
							false));
				}
				break;
			default:
				break;
		}
	}

	private static void evaluateAction(
			Action a,
			int sdk,
			String flavor,
			HardeningMode mode,
			Environment env,
			Set<String> seenKeys,
			List<MissingRequirement> out)
	{
		switch (a.getAction())
		{
			case answerPhoneCall:
			case stopPhoneCall:
				if (AutomationService.flavor_name_googleplay.equalsIgnoreCase(flavor))
				{
					addUnique(seenKeys, out, new MissingRequirement(
							"flavor_call_control",
							"Call control restricted in googlePlayFlavor",
							"Use apkFlavor, fdroidFlavor, or liteFlavor for ANSWER_PHONE_CALLS.",
							PermissionTiers.Tier.RULE_SPECIFIC,
							FixType.UNSUPPORTED_FLAVOR,
							true));
				}
				else
				{
					addPermCheck(Manifest.permission.ANSWER_PHONE_CALLS, true, sdk, env, seenKeys, out);
				}
				break;
			case setSpeakerphone:
				addPermCheck(Manifest.permission.MODIFY_AUDIO_SETTINGS, true, sdk, env, seenKeys, out);
				break;
			case changeSoundProfile:
				addSpecialCheck(Manifest.permission.ACCESS_NOTIFICATION_POLICY, true, env, seenKeys, out);
				break;
			case termuxCommand:
				if (!env.isTermuxInstalled())
				{
					addUnique(seenKeys, out, new MissingRequirement(
							TermuxCommandAction.TERMUX_PACKAGE,
							"Termux app not installed",
							"Install Termux and configure ~/call_screener/handler.sh.",
							PermissionTiers.Tier.RULE_SPECIFIC,
							FixType.TERMUX_SETUP,
							true));
				}
				addPermCheck(TermuxCommandAction.PERMISSION_RUN_COMMAND, true, sdk, env, seenKeys, out);
				break;
			case localBridge:
				if (!env.isBridgeReachable())
				{
					addUnique(seenKeys, out, new MissingRequirement(
							"bridge_offline",
							"Loopback bridge offline (fail-open)",
							"Start ~/call_screener/start_bridge.sh in Termux to activate AI screening.",
							PermissionTiers.Tier.RULE_SPECIFIC,
							FixType.BRIDGE_OFFLINE,
							false));
				}
				break;
			case triggerUrl:
			{
				String raw = a.getParameter2() != null ? a.getParameter2() : "";
				String urlCandidate = raw.split(Action.actionParameter2Split, -1)[0].trim();
				if (!urlCandidate.isEmpty())
				{
					NetGuard.Decision dec = NetGuard.checkUrl(
							urlCandidate,
							env.isExternalHttpEnabled(),
							env.getAllowedExternalDomains(),
							mode);
					if (!dec.allowed)
					{
						addUnique(seenKeys, out, new MissingRequirement(
								"netguard_external",
								"External HTTP blocked by NetGuard",
								dec.reason,
								PermissionTiers.Tier.RESTRICTED_OPTIONAL,
								FixType.HARDENING_MODE,
								true));
					}
				}
				break;
			}
			case sendTextMessage:
				if (AutomationService.flavor_name_googleplay.equalsIgnoreCase(flavor)
						|| AutomationService.flavor_name_lite.equalsIgnoreCase(flavor))
				{
					addUnique(seenKeys, out, new MissingRequirement(
							"flavor_sms",
							"SMS action unavailable in " + flavor,
							"SMS actions are disabled in googlePlayFlavor and liteFlavor.",
							PermissionTiers.Tier.RESTRICTED_OPTIONAL,
							FixType.UNSUPPORTED_FLAVOR,
							true));
				}
				else if (!mode.isSmsAllowed())
				{
					addUnique(seenKeys, out, new MissingRequirement(
							"paranoid_sms",
							"Blocked in PARANOID Hardening Mode",
							"Switch Hardening Mode to Hardened or Standard to allow SMS actions.",
							PermissionTiers.Tier.RESTRICTED_OPTIONAL,
							FixType.HARDENING_MODE,
							true));
				}
				else
				{
					addPermCheck(Manifest.permission.SEND_SMS, true, sdk, env, seenKeys, out);
				}
				break;
			case sendBroadcast:
			case startOtherActivity:
				if (!mode.isLaunchOrBroadcastAllowed())
				{
					addUnique(seenKeys, out, new MissingRequirement(
							"paranoid_ipc",
							"Blocked in PARANOID Hardening Mode",
							"Launch App / Broadcast actions are locked in Paranoid mode.",
							PermissionTiers.Tier.RESTRICTED_OPTIONAL,
							FixType.HARDENING_MODE,
							true));
				}
				break;
			case takeScreenshot:
				if (AutomationService.flavor_name_googleplay.equalsIgnoreCase(flavor)
						|| AutomationService.flavor_name_lite.equalsIgnoreCase(flavor))
				{
					addUnique(seenKeys, out, new MissingRequirement(
							"flavor_a11y",
							"Accessibility service excluded in " + flavor,
							"Install apkFlavor or fdroidFlavor if screenshot automation is required.",
							PermissionTiers.Tier.RESTRICTED_OPTIONAL,
							FixType.UNSUPPORTED_FLAVOR,
							true));
				}
				else if (!mode.isAccessibilityAllowed() || !env.isAccessibilityFeatureEnabled())
				{
					addUnique(seenKeys, out, new MissingRequirement(
							"a11y_gate_off",
							"Accessibility feature is OFF by default",
							"Enable the Accessibility feature toggle in Settings (and disable Paranoid mode if set).",
							PermissionTiers.Tier.RESTRICTED_OPTIONAL,
							FixType.HARDENING_MODE,
							true));
				}
				else
				{
					addSpecialCheck(Manifest.permission.BIND_ACCESSIBILITY_SERVICE, true, env, seenKeys, out);
				}
				break;
			case setBluetooth:
				if (sdk >= 31)
					addPermCheck(Manifest.permission.BLUETOOTH_CONNECT, true, sdk, env, seenKeys, out);
				break;
			case setRingerOrDnd:
				addSpecialCheck(Manifest.permission.ACCESS_NOTIFICATION_POLICY, true, env, seenKeys, out);
				break;
			case openUrl:
				if (mode == HardeningMode.PARANOID)
				{
					addUnique(seenKeys, out, new MissingRequirement(
							"paranoid_open_url",
							"Open URL disabled in PARANOID mode",
							"Switch Hardening Mode to Hardened/Standard and enable HTTPS URL opt-in.",
							PermissionTiers.Tier.RESTRICTED_OPTIONAL,
							FixType.HARDENING_MODE,
							true));
				}
				break;
			case setSystemSetting:
			case setLocationService:
				if (!AutomationService.flavor_name_googleplay.equalsIgnoreCase(flavor)
						&& !AutomationService.flavor_name_lite.equalsIgnoreCase(flavor))
				{
					addSpecialCheck(Manifest.permission.WRITE_SECURE_SETTINGS, true, env, seenKeys, out);
				}
				break;
			default:
				break;
		}
	}

	private static void addPermCheck(
			String permission,
			boolean blocking,
			int sdk,
			Environment env,
			Set<String> seenKeys,
			List<MissingRequirement> out)
	{
		if (env.isPermissionGranted(permission))
			return;
		FixType fix = PermissionTiers.isRestrictedSettingsCandidate(permission, sdk)
				? FixType.RESTRICTED_SETTINGS
				: FixType.RUNTIME_PERMISSION;
		addUnique(seenKeys, out, new MissingRequirement(
				permission,
				"Missing: " + permission.replace("android.permission.", ""),
				PermissionTiers.getHumanDescription(permission),
				PermissionTiers.getTier(permission),
				fix,
				blocking));
	}

	private static void addSpecialCheck(
			String permission,
			boolean blocking,
			Environment env,
			Set<String> seenKeys,
			List<MissingRequirement> out)
	{
		if (env.isPermissionGranted(permission))
			return;
		addUnique(seenKeys, out, new MissingRequirement(
				permission,
				"Special access required: " + permission.replace("android.permission.", ""),
				PermissionTiers.getHumanDescription(permission),
				PermissionTiers.getTier(permission),
				FixType.SPECIAL_ACCESS,
				blocking));
	}

	private static void addUnique(Set<String> seen, List<MissingRequirement> out, MissingRequirement req)
	{
		if (seen.add(req.permissionOrKey))
			out.add(req);
	}
}
