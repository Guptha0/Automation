// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.method.LinkMovementMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Offline Help & Support screen:
 * - 3-step getting-started overview
 * - Troubleshooting shortcuts (System Doctor, App Info, Battery Optimization, Contact Us)
 * - 8 expandable FAQ accordion items covering permissions, Termux bridge, restricted settings,
 *   token rotation, Lockdown, Hardening Modes, and complete data deletion.
 */
public class ActivityHelp extends Activity
{
	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Miscellaneous.setDisplayLanguage(this);
		Miscellaneous.setUiTheme(this);
		setContentView(R.layout.activity_help_text);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		ImageButton bBack = findViewById(R.id.bHelpBack);
		if (bBack != null) bBack.setOnClickListener(v -> finish());

		View bDoctor = findViewById(R.id.bHelpOpenDoctor);
		if (bDoctor != null)
			bDoctor.setOnClickListener(v -> startActivity(new Intent(this, ActivityDiagnosticsCenter.class)));

		View bAppInfo = findViewById(R.id.bHelpAppInfo);
		if (bAppInfo != null)
			bAppInfo.setOnClickListener(v -> openAppInfoSettings());

		View bBattery = findViewById(R.id.bHelpBattery);
		if (bBattery != null)
			bBattery.setOnClickListener(v -> openBatterySettings());

		View bContact = findViewById(R.id.bHelpContactUs);
		if (bContact != null)
			bContact.setOnClickListener(v -> ContactUsHelper.showContactChooserDialog(this));

		LinearLayout faqContainer = findViewById(R.id.llHelpFaqContainer);
		if (faqContainer != null)
			populateFaqs(faqContainer);

		TextView tvHelpTextEnergySaving = findViewById(R.id.tvHelpTextEnergySaving);
		if (tvHelpTextEnergySaving != null)
			tvHelpTextEnergySaving.setMovementMethod(LinkMovementMethod.getInstance());
	}

	private void populateFaqs(LinearLayout container)
	{
		addFaqItem(container,
				"1. Why does the app need these permissions?",
				"• Phone / Call Log / Answer Calls: Needed to detect incoming calls and screen/hangup only when an active rule decides.\n"
						+ "  - Without it: Automated screening rules cannot evaluate or answer calls.\n"
						+ "  - Revoke: Android App Info -> Permissions -> Phone / Call Logs.\n\n"
						+ "• Contacts (optional): Used on-device so Unknown-Callers-Only lets saved contacts ring normally.\n"
						+ "  - Without it: Unknown-only bypass cannot distinguish saved contacts.\n"
						+ "  - Revoke: Android App Info -> Permissions -> Contacts.\n\n"
						+ "• Termux RUN_COMMAND (optional, APK/F-Droid): Runs scripts strictly inside ~/call_screener/*.sh.\n"
						+ "  - Without it: Termux helper actions are skipped safely.\n\n"
						+ "• Notifications / Exact Alarms / Biometric: Posts foreground status, schedules rule checks, and guards sensitive actions.\n"
						+ "  - Full automation permissions are absent in liteFlavor.");

		addFaqItem(container,
				"2. How do I set up Termux / Local Bridge?",
				"1) Install Termux and copy the generic reference bridge from call_screener/ to ~/call_screener/.\n"
						+ "2) Open Security Center -> Bridge Token to generate a 256-bit secret and save it into ~/.call_screener_token (chmod 600).\n"
						+ "3) Launch ~/call_screener/start_bridge.sh binding strictly to 127.0.0.1.\n"
						+ "4) Verify with Overview -> System Doctor -> Test Bridge (/v3/handshake).");

		addFaqItem(container,
				"3. Why is an incoming call not being screened?",
				"Check these three items in System Doctor:\n"
						+ "• Default Call Screening Role: Ensure Automation Call Screener holds the Caller ID & Spam / Call Screening role (Android 10+).\n"
						+ "• Battery Optimization: Set both Automation Call Screener and Termux to Unrestricted.\n"
						+ "• Panic / Lockdown / Fail-Open: If the bridge is offline/untrusted or Lockdown is active, calls intentionally ring normally.");

		addFaqItem(container,
				"4. How do I enable \"Allow restricted settings\" (Android 13+)?",
				"If Android blocks Accessibility or Notification Listener toggles on a sideloaded APK:\n"
						+ "Open Android Settings -> Apps -> Automation Call Screener -> tap the 3-dot menu (top-right) -> \"Allow restricted settings\" -> confirm device lock -> return to App Setup.");

		addFaqItem(container,
				"5. How do I rotate the Bridge Token?",
				"Open Security Center -> Bridge Token -> authenticate via Biometrics -> tap Rotate Token. Copy the new token into ~/.call_screener_token (chmod 600) and run a Test Bridge handshake.");

		addFaqItem(container,
				"6. How do I delete all data completely?",
				"• Clear Call Logs: Call Screening Logs -> Clear All Logs (runs SQLite secure_delete + VACUUM).\n"
						+ "• Clear Everything: Android Settings -> Apps -> Automation Call Screener -> Storage -> Clear storage (or uninstall app) permanently destroys Keystore keys, encrypted rules, security events, and bridge secrets.");

		addFaqItem(container,
				"7. What does One-Tap Lockdown do?",
				"Activating Lockdown in Security Center immediately cancels active rule sequences, blocks high-risk/sensitive actions (SMS, Termux scripts, external intents/broadcasts, system setting changes), and forces call screening fail-open. Lifting Lockdown requires Biometric / device-credential verification.");

		addFaqItem(container,
				"8. Hardening Modes explained (Standard / Hardened / Paranoid)",
				"• Standard: Classic automation flexibility with encrypted storage.\n"
						+ "• Hardened (Recommended): Mutual HMAC v3 bridge auth, loopback-only egress, Termux allowlist, SMS rate limits, Biometric confirmation gate on sensitive rules.\n"
						+ "• Paranoid: Adds unlock-required RSA-2048 OAEP + AES-GCM hybrid call log sealing, blocks JSON rule imports, redacts numbers in exports, and blocks external HTTP actions.");
	}

	private void addFaqItem(LinearLayout container, String question, String answer)
	{
		float d = getResources().getDisplayMetrics().density;
		int pad = (int) (10 * d);

		TextView header = new TextView(this);
		header.setText("+ " + question);
		header.setTextSize(14.5f);
		header.setTypeface(null, Typeface.BOLD);
		header.setMinimumHeight((int) (48 * d));
		header.setGravity(Gravity.CENTER_VERTICAL);
		header.setPadding(pad / 2, pad / 2, pad / 2, pad / 2);
		header.setClickable(true);
		header.setFocusable(true);

		TypedValue ripple = new TypedValue();
		if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true))
			header.setBackgroundResource(ripple.resourceId);

		TextView body = new TextView(this);
		body.setText(answer);
		body.setTextSize(13f);
		body.setPadding(pad, 0, pad / 2, pad);
		body.setVisibility(View.GONE);
		body.setAlpha(0.86f);

		header.setOnClickListener(v -> {
			boolean expand = body.getVisibility() != View.VISIBLE;
			body.setVisibility(expand ? View.VISIBLE : View.GONE);
			header.setText((expand ? "- " : "+ ") + question);
		});

		container.addView(header);
		container.addView(body);
	}

	private void openAppInfoSettings()
	{
		try
		{
			Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
					Uri.parse("package:" + getPackageName()));
			startActivity(i);
		}
		catch (ActivityNotFoundException e)
		{
			Toast.makeText(this, "Unable to open App Info settings.", Toast.LENGTH_SHORT).show();
		}
	}

	private void openBatterySettings()
	{
		try
		{
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
			{
				PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
				if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName()))
				{
					startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
					return;
				}
			}
			openAppInfoSettings();
		}
		catch (Exception e)
		{
			openAppInfoSettings();
		}
	}
}
