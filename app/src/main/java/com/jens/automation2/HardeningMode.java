// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

/**
 * Global security hardening posture controlling dangerous feature gates,
 * redaction, external network egress, rule import, and log key protection.
 * Default is HARDENED.
 */
public enum HardeningMode
{
	STANDARD("STANDARD", "Standard", "Legacy Automation rules permitted with baseline protections."),
	HARDENED("HARDENED", "Hardened", "Balanced default: loopback-only HTTP, biometric token gate, FLAG_SECURE ON."),
	PARANOID("PARANOID", "Paranoid", "Maximum lock: disables SMS, external HTTP, App/Broadcast actions, Rule import & Accessibility; redacts numbers; unlock-required logs.");

	private final String id;
	private final String label;
	private final String summary;

	HardeningMode(String id, String label, String summary)
	{
		this.id = id;
		this.label = label;
		this.summary = summary;
	}

	public String getId() { return id; }
	public String getLabel() { return label; }
	public String getSummary() { return summary; }

	public static HardeningMode fromId(String raw)
	{
		if (raw != null)
		{
			String trimmed = raw.trim();
			for (HardeningMode mode : values())
			{
				if (mode.id.equalsIgnoreCase(trimmed) || mode.name().equalsIgnoreCase(trimmed))
					return mode;
			}
		}
		return HARDENED;
	}

	public static HardeningMode current()
	{
		return fromId(Settings.hardeningMode);
	}

	public boolean isSmsAllowed() { return this != PARANOID; }
	public boolean isExternalHttpAllowed() { return this != PARANOID; }
	public boolean isLaunchOrBroadcastAllowed() { return this != PARANOID; }
	public boolean isRuleImportAllowed() { return this != PARANOID; }
	public boolean isAccessibilityAllowed() { return this != PARANOID; }
	public boolean shouldRedactNumbersInUi() { return this == PARANOID; }
	public boolean isHybridLogEncryptionRequired() { return this == PARANOID; }
	public boolean requiresBiometricForSensitiveActions() { return this != STANDARD; }
	public int getTokenRotationDays() { return this == PARANOID ? 30 : 90; }
}
