// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import com.jens.automation2.receivers.BroadcastListener;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import javax.xml.parsers.DocumentBuilderFactory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Attacker-style tests verifying Phase 1 attack-surface reduction:
 * - NetGuard loopback-only default, Paranoid lock, HTTPS-only + allowlist, wildcard subdomains
 * - HardeningMode gates
 * - BroadcastListener secret + allowlist authorization
 * - Manifest consistency across all 4 flavors (FGS types, exported rules, banned/removed permissions)
 */
public class Phase1HardeningTest
{
	@Test
	public void netGuard_enforcesLoopbackDefaultAndExternalHttpsAllowlist()
	{
		// Loopback always allowed regardless of mode
		assertTrue(NetGuard.checkUrl("http://127.0.0.1:5001/v2/status", false, "", HardeningMode.PARANOID).allowed);
		assertTrue(NetGuard.checkUrl("http://localhost:5001/v2/status", false, "", HardeningMode.HARDENED).allowed);
		assertTrue(NetGuard.checkUrl("http://[::1]:5001/v2/status", false, "", HardeningMode.HARDENED).allowed);

		// External blocked by default when allowExternalHttp == false
		assertFalse(NetGuard.checkUrl("https://api.example.com/hook", false, "api.example.com", HardeningMode.HARDENED).allowed);

		// External blocked in PARANOID even if enabled + allowlisted
		assertFalse(NetGuard.checkUrl("https://api.example.com/hook", true, "api.example.com", HardeningMode.PARANOID).allowed);

		// External cleartext HTTP forbidden even when allowlisted
		assertFalse(NetGuard.checkUrl("http://api.example.com/hook", true, "api.example.com", HardeningMode.HARDENED).allowed);

		// External userinfo smuggling forbidden
		assertFalse(NetGuard.checkUrl("https://127.0.0.1@evil.com/hook", true, "127.0.0.1,evil.com", HardeningMode.HARDENED).allowed);

		// External HTTPS allowed ONLY for allowlisted exact or wildcard subdomain
		assertFalse(NetGuard.checkUrl("https://untrusted.org/hook", true, "api.example.com,*.trusted.dev", HardeningMode.HARDENED).allowed);
		assertTrue(NetGuard.checkUrl("https://api.example.com/hook", true, "api.example.com", HardeningMode.HARDENED).allowed);
		assertTrue(NetGuard.checkUrl("https://sub.trusted.dev/hook", true, "*.trusted.dev", HardeningMode.HARDENED).allowed);
		assertFalse(NetGuard.checkUrl("https://trusted.dev/hook", true, "*.trusted.dev", HardeningMode.HARDENED).allowed);
	}

	@Test
	public void hardeningMode_gatesCapabilitiesCleanly()
	{
		assertTrue(HardeningMode.STANDARD.isSmsAllowed());
		assertFalse(HardeningMode.STANDARD.requiresBiometricForSensitiveActions());

		assertTrue(HardeningMode.HARDENED.isSmsAllowed());
		assertTrue(HardeningMode.HARDENED.requiresBiometricForSensitiveActions());
		assertFalse(HardeningMode.HARDENED.shouldRedactNumbersInUi());
		assertEquals(90, HardeningMode.HARDENED.getTokenRotationDays());

		assertFalse(HardeningMode.PARANOID.isSmsAllowed());
		assertFalse(HardeningMode.PARANOID.isExternalHttpAllowed());
		assertFalse(HardeningMode.PARANOID.isLaunchOrBroadcastAllowed());
		assertFalse(HardeningMode.PARANOID.isRuleImportAllowed());
		assertFalse(HardeningMode.PARANOID.isAccessibilityAllowed());
		assertTrue(HardeningMode.PARANOID.shouldRedactNumbersInUi());
		assertTrue(HardeningMode.PARANOID.isHybridLogEncryptionRequired());
		assertEquals(30, HardeningMode.PARANOID.getTokenRotationDays());
	}

	@Test
	public void broadcastListener_requiresFeatureEnabledSecretAndAllowlistedPackage()
	{
		String secret = "deadbeefcafebabe0123456789abcdef";
		// OFF by default
		assertFalse(BroadcastListener.isExternalSenderAuthorized(false, HardeningMode.HARDENED, secret, secret, "com.example.trusted", "com.example.trusted"));
		// PARANOID blocks external broadcast triggers
		assertFalse(BroadcastListener.isExternalSenderAuthorized(true, HardeningMode.PARANOID, secret, secret, "com.example.trusted", "com.example.trusted"));
		// Wrong/missing secret rejected
		assertFalse(BroadcastListener.isExternalSenderAuthorized(true, HardeningMode.HARDENED, secret, "wrong", "com.example.trusted", "com.example.trusted"));
		assertFalse(BroadcastListener.isExternalSenderAuthorized(true, HardeningMode.HARDENED, secret, null, "com.example.trusted", "com.example.trusted"));
		// Untrusted sender package rejected when sender known
		assertFalse(BroadcastListener.isExternalSenderAuthorized(true, HardeningMode.HARDENED, secret, secret, "com.example.trusted", "com.evil.spoof"));
		// Valid secret + allowlisted sender accepted
		assertTrue(BroadcastListener.isExternalSenderAuthorized(true, HardeningMode.HARDENED, secret, secret, "com.example.trusted", "com.example.trusted"));
	}

	@Test
	public void manifests_enforceFgsConsistencyPermissionsAndExportedHardening() throws Exception
	{
		String[] flavors = new String[]{"apkFlavor", "fdroidFlavor", "googlePlayFlavor", "liteFlavor"};
		Set<String> bannedPermissions = new HashSet<>(Arrays.asList(
				"android.permission.ACCESS_SUPERUSER",
				"android.permission.GET_TASKS",
				"android.permission.BATTERY_STATS",
				"android.permission.QUERY_ALL_PACKAGES",
				"android.permission.RECORD_AUDIO",
				"android.permission.PROCESS_OUTGOING_CALLS",
				"android.permission.FOREGROUND_SERVICE_MICROPHONE",
				"com.wireguard.android.permission.CONTROL_TUNNELS",
				"android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"
		));

		File root = resolveAppSrcRoot();
		assertNotNull("Could not locate app/src directory for manifest verification", root);

		for (String flavor : flavors)
		{
			File manifest = new File(root, flavor + "/AndroidManifest.xml");
			assertTrue("Missing manifest for " + flavor, manifest.isFile());
			Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifest);

			Set<String> perms = new HashSet<>();
			NodeList permNodes = doc.getElementsByTagName("uses-permission");
			for (int i = 0; i < permNodes.getLength(); i++)
			{
				Element el = (Element) permNodes.item(i);
				String name = el.getAttribute("android:name");
				perms.add(name);
				assertFalse("Banned/removed permission " + name + " present in " + flavor, bannedPermissions.contains(name));
			}

			assertTrue(flavor + " must declare FOREGROUND_SERVICE", perms.contains("android.permission.FOREGROUND_SERVICE"));
			assertTrue(flavor + " must declare FOREGROUND_SERVICE_SPECIAL_USE", perms.contains("android.permission.FOREGROUND_SERVICE_SPECIAL_USE"));

			Element appEl = (Element) doc.getElementsByTagName("application").item(0);
			assertEquals(flavor + " must set allowBackup=false", "false", appEl.getAttribute("android:allowBackup"));
			assertEquals(flavor + " must set usesCleartextTraffic=false", "false", appEl.getAttribute("android:usesCleartextTraffic"));
			assertEquals(flavor + " must not requestLegacyExternalStorage", "", appEl.getAttribute("android:requestLegacyExternalStorage"));

			// Verify AutomationService FGS type & property match permissions
			NodeList services = doc.getElementsByTagName("service");
			boolean foundAutomationService = false;
			boolean foundAccessibilityService = false;
			for (int i = 0; i < services.getLength(); i++)
			{
				Element svc = (Element) services.item(i);
				String name = svc.getAttribute("android:name");
				if (".AutomationService".equals(name))
				{
					foundAutomationService = true;
					assertEquals(flavor + " FGS must be specialUse only", "specialUse", svc.getAttribute("android:foregroundServiceType"));
					assertEquals(flavor + " AutomationService must be exported=false", "false", svc.getAttribute("android:exported"));
				}
				else if (".MyAccessibilityService".equals(name))
				{
					foundAccessibilityService = true;
				}
			}
			assertTrue(flavor + " missing .AutomationService", foundAutomationService);

			// Activities: only ActivityMainTabLayout exported=true, all have taskAffinity=""
			NodeList activities = doc.getElementsByTagName("activity");
			for (int i = 0; i < activities.getLength(); i++)
			{
				Element act = (Element) activities.item(i);
				String name = act.getAttribute("android:name");
				assertEquals(flavor + " activity " + name + " must set taskAffinity=\"\"", "", act.getAttribute("android:taskAffinity"));
				if (".ActivityMainTabLayout".equals(name))
					assertEquals("true", act.getAttribute("android:exported"));
				else
					assertEquals(flavor + " non-launcher activity " + name + " must be exported=false", "false", act.getAttribute("android:exported"));
			}

			if ("googlePlayFlavor".equals(flavor) || "liteFlavor".equals(flavor))
			{
				assertFalse(flavor + " must omit SEND_SMS", perms.contains("android.permission.SEND_SMS"));
				assertFalse(flavor + " must omit WRITE_SECURE_SETTINGS", perms.contains("android.permission.WRITE_SECURE_SETTINGS"));
				assertFalse(flavor + " must omit MyAccessibilityService", foundAccessibilityService);
			}
			if ("liteFlavor".equals(flavor))
			{
				assertFalse("liteFlavor must omit READ_EXTERNAL_STORAGE", perms.contains("android.permission.READ_EXTERNAL_STORAGE"));
				assertFalse("liteFlavor must omit ACCESS_FINE_LOCATION", perms.contains("android.permission.ACCESS_FINE_LOCATION"));
				assertFalse("liteFlavor must omit SYSTEM_ALERT_WINDOW", perms.contains("android.permission.SYSTEM_ALERT_WINDOW"));
			}
		}
	}

	private static File resolveAppSrcRoot()
	{
		File[] candidates = new File[]{
				new File("src"),
				new File("app/src")
		};
		for (File c : candidates)
		{
			if (new File(c, "apkFlavor/AndroidManifest.xml").isFile())
				return c;
		}
		return null;
	}
}
