// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Displays app metadata, tappable offline documentation/license rows (What's new, GPLv3,
 * Open-source licenses, Help & Support, Privacy, Security & Disclosure, Upstream Credit,
 * Responsible Use, Contact Us), and copyright footer.
 */
public class ActivityAbout extends Activity
{
	private static final String UPSTREAM_URL = "https://server47.de/automation/";
	private static final String GNU_LICENSES_URL = "https://www.gnu.org/licenses/";

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Miscellaneous.setDisplayLanguage(this);
		Miscellaneous.setUiTheme(this);
		setContentView(R.layout.activity_about);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		ImageButton bBack = findViewById(R.id.bAboutBack);
		if (bBack != null) bBack.setOnClickListener(v -> finish());

		TextView tvAppNameVersion = findViewById(R.id.tvAboutAppNameVersion);
		TextView tvUpstream = findViewById(R.id.tvAboutUpstream);
		TextView tvContactPlain = findViewById(R.id.tvAboutContactPlain);
		LinearLayout llRows = findViewById(R.id.llAboutRowsContainer);
		Button bClose = findViewById(R.id.bAboutClose);

		tvAppNameVersion.setText(getString(
				R.string.aboutVersionDetailFormat,
				getString(R.string.app_name),
				BuildConfig.VERSION_NAME,
				BuildConfig.VERSION_CODE,
				BuildConfig.FLAVOR,
				BuildConfig.BUILD_TYPE
		));

		tvUpstream.setText(getString(R.string.aboutUpstreamText));
		Linkify.addLinks(tvUpstream, Linkify.WEB_URLS);
		tvUpstream.setMovementMethod(LinkMovementMethod.getInstance());

		if (tvContactPlain != null)
		{
			tvContactPlain.setText("Contact: " + getString(R.string.contact_email));
		}

		if (llRows != null)
		{
			populateAboutRows(llRows);
		}

		if (bClose != null)
			bClose.setOnClickListener(v -> finish());
	}

	private void populateAboutRows(LinearLayout container)
	{
		String contactEmail = getString(R.string.contact_email);
		String projectUrl = getString(R.string.project_url).trim();

		// 1. What's new
		addRow(container, R.drawable.ic_ops_info,
				getString(R.string.aboutRowWhatsNew),
				getString(R.string.aboutRowWhatsNewDesc),
				v -> startActivity(ActivityTextDocViewer.newAssetIntent(
						this, getString(R.string.aboutRowWhatsNew),
						"CHANGELOG_HIGHLIGHTS.txt", false, false, null)));

		// 2. License (GPL)
		addRow(container, R.drawable.ic_ops_shield,
				getString(R.string.aboutRowLicense),
				getString(R.string.aboutRowLicenseDesc),
				v -> startActivity(ActivityTextDocViewer.newAssetIntent(
						this, getString(R.string.aboutRowLicense),
						"LICENSE.txt", true, true, GNU_LICENSES_URL)));

		// 3. Open-source licenses (from single assets/NOTICE.txt matching NOTICE.md)
		addRow(container, R.drawable.ic_ops_rules,
				getString(R.string.aboutRowOpenSourceLicenses),
				getString(R.string.aboutRowOpenSourceLicensesDesc),
				v -> startActivity(ActivityTextDocViewer.newAssetIntent(
						this, getString(R.string.aboutRowOpenSourceLicenses),
						"NOTICE.txt", true, false, null)));

		// 4. Learn more (Help & Support) + optional Project page when project_url is non-empty
		addRow(container, R.drawable.ic_ops_search,
				getString(R.string.aboutRowLearnMore),
				getString(R.string.aboutRowLearnMoreDesc),
				v -> startActivity(new Intent(this, ActivityHelp.class)));

		if (!projectUrl.isEmpty() && projectUrl.startsWith("https://"))
		{
			addRow(container, R.drawable.ic_ops_play,
					getString(R.string.aboutRowProjectPage),
					getString(R.string.aboutRowProjectPageDesc),
					v -> openHttpsLink(projectUrl));
		}

		// 4b. Check for updates (GitHub Releases if configured, otherwise offline Obtainium/F-Droid/GitHub Releases guide)
		final String releasesUrl = AppUpdateManager.buildReleasesUrl(projectUrl);
		addRow(container, R.drawable.ic_ops_refresh,
				getString(R.string.aboutRowCheckUpdates),
				getString(R.string.aboutRowCheckUpdatesDesc),
				v -> {
					if (releasesUrl != null)
						openHttpsLink(releasesUrl);
					else
						showOfflineUpdateDialog();
				});

		// 5. Privacy policy
		addRow(container, R.drawable.ic_ops_lock,
				getString(R.string.aboutRowPrivacy),
				getString(R.string.aboutRowPrivacyDesc),
				v -> startActivity(ActivityTextDocViewer.newAssetIntent(
						this, getString(R.string.aboutRowPrivacy),
						"PRIVACY.txt", false, false, null)));

		// 6. Security & responsible disclosure
		String secText =
				"Security Architecture & Responsible Disclosure\n"
				+ "==============================================\n\n"
				+ "Plain-Language Security Model:\n"
				+ "* Network isolation: Local bridge requests stay strictly on device loopback (127.0.0.1 / localhost / ::1) via Bridge Protocol v3 (HKDF-SHA256 key separation, mutual HMAC-SHA256, +/-60s replay protection).\n"
				+ "* Fail-open safety: If the bridge is offline or untrusted, incoming calls ring normally.\n"
				+ "* On-device storage: Bridge secrets use Android Keystore AES-256-GCM; call logs encrypt sensitive fields and rules use RULEENC1 AES-GCM + HMAC.\n\n"
				+ "How to Report a Vulnerability:\n"
				+ "* Email: " + contactEmail + " with subject starting \"[Security]\".\n"
				+ "* Do NOT include secrets, tokens, or personal call content.\n"
				+ (!projectUrl.isEmpty() ? "* GitHub Private Vulnerability Reporting is also enabled at: " + projectUrl + "/security/advisories\n\n" : "\n")
				+ "Scope & Honest Residual Risks:\n"
				+ "* In scope: unprivileged same-device apps, loopback spoofing, rule/input injection, UI lock-screen/clipboard leaks.\n"
				+ "* Out of scope: rooted devices, kernel/Xposed/Frida hooks, or compromised OS vendor firmware.";

		addRow(container, R.drawable.ic_ops_terminal,
				getString(R.string.aboutRowSecurity),
				getString(R.string.aboutRowSecurityDesc),
				v -> startActivity(ActivityTextDocViewer.newInlineIntent(
						this, getString(R.string.aboutRowSecurity), secText)));

		// 7. Upstream credit
		String upstreamInline =
				"Upstream Attribution & Fork Maintainer\n"
				+ "======================================\n\n"
				+ "Based on Automation by Jens Schröder:\n"
				+ UPSTREAM_URL + "\n\n"
				+ "This fork preserves all upstream GPLv3 notices and copyright headers intact.\n\n"
				+ "Modifications by C V PRAJWAL GUPTHA\n"
				+ "Modifications Copyright (C) 2026 C V PRAJWAL GUPTHA\n\n"
				+ "Licensed under GNU GPL v3.0 or later (https://www.gnu.org/licenses/).";
		addRow(container, R.drawable.ic_ops_check,
				getString(R.string.aboutRowUpstream),
				getString(R.string.aboutRowUpstreamDesc),
				v -> startActivity(ActivityTextDocViewer.newInlineIntent(
						this, getString(R.string.aboutRowUpstream), upstreamInline)));

		// 8. Responsible use
		String responsibleInline =
				"Responsible Use & Legal Notice\n"
				+ "==============================\n\n"
				+ "* Call screening, automated answering, and call recording consent laws vary by country and state (one-party vs. all-party consent).\n"
				+ "* You are solely responsible for complying with local telecommunications and privacy laws.\n"
				+ "* Caller AI disclosure is ON by default so callers are notified before any screening interaction.\n"
				+ "* Do not use Automation for harassment, spoofing, or covert recording.\n"
				+ "* Warranty disclaimer: This software is provided \"AS IS\", with ABSOLUTELY NO WARRANTY under GNU GPLv3.";
		addRow(container, R.drawable.ic_ops_warning,
				getString(R.string.aboutRowResponsibleUse),
				getString(R.string.aboutRowResponsibleUseDesc),
				v -> startActivity(ActivityTextDocViewer.newInlineIntent(
						this, getString(R.string.aboutRowResponsibleUse), responsibleInline)));

		// 9. Contact us
		addRow(container, R.drawable.ic_ops_phone,
				getString(R.string.aboutRowContact),
				getString(R.string.aboutRowContactDesc) + " (" + contactEmail + ")",
				v -> ContactUsHelper.showContactChooserDialog(this));
	}

	private void addRow(LinearLayout container, int iconRes, String title, String subtitle, View.OnClickListener listener)
	{
		float density = getResources().getDisplayMetrics().density;
		int padH = (int) (12 * density);
		int padV = (int) (10 * density);

		LinearLayout row = new LinearLayout(this);
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setMinimumHeight((int) (56 * density));
		row.setPadding(padH, padV, padH, padV);
		row.setClickable(true);
		row.setFocusable(true);
		row.setContentDescription(title + ". " + subtitle);

		TypedValue ripple = new TypedValue();
		if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true))
			row.setBackgroundResource(ripple.resourceId);

		ImageView icon = new ImageView(this);
		int iconSize = (int) (24 * density);
		LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
		iconLp.setMarginEnd(padH);
		icon.setLayoutParams(iconLp);
		icon.setImageResource(iconRes);
		icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
		row.addView(icon);

		LinearLayout textCol = new LinearLayout(this);
		textCol.setOrientation(LinearLayout.VERTICAL);
		LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
		textCol.setLayoutParams(colLp);

		TextView tvTitle = new TextView(this);
		tvTitle.setText(title);
		tvTitle.setTextSize(15f);
		tvTitle.setTypeface(null, Typeface.BOLD);
		textCol.addView(tvTitle);

		TextView tvSub = new TextView(this);
		tvSub.setText(subtitle);
		tvSub.setTextSize(12.5f);
		tvSub.setAlpha(0.78f);
		textCol.addView(tvSub);

		row.addView(textCol);
		row.setOnClickListener(listener);
		container.addView(row);
	}

	private void showOfflineUpdateDialog()
	{
		String message = getString(
				R.string.aboutUpdateDialogBodyOffline,
				getString(R.string.app_name),
				BuildConfig.VERSION_NAME,
				BuildConfig.VERSION_CODE,
				BuildConfig.FLAVOR
		);
		new AlertDialog.Builder(this)
				.setTitle(getString(R.string.aboutUpdateDialogTitle))
				.setMessage(message)
				.setPositiveButton(android.R.string.ok, null)
				.show();
	}

	private void openHttpsLink(String url)
	{
		try
		{
			startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
		}
		catch (ActivityNotFoundException e)
		{
			Toast.makeText(this, "No browser installed to open link.", Toast.LENGTH_SHORT).show();
		}
	}
}
