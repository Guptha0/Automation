// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

import androidx.appcompat.app.AppCompatActivity;

import com.jens.automation2.ui.OpsScoreRingView;
import com.jens.automation2.ui.OpsStatusChipView;
import com.jens.automation2.ui.OpsThemeHelper;

/**
 * Displays live 0-100 Security Posture score ring and grouped audit checks
 * powered by SecurityPostureEvaluator / SecurityAuditHelper.
 */
public class ActivitySecurityPosture extends AppCompatActivity
{
	private static final int REQ_LIFT_LOCKDOWN = 9510;
	private OpsScoreRingView ringView;
	private TextView tvHeadline, tvSecCenterMeta;
	private OpsStatusChipView chipSummary;
	private LinearLayout llChecklist;
	private Button bSecCenterLockdown, bSecCenterEvents;

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Settings.readFromPersistentStorage(this);
		Miscellaneous.setDisplayLanguage(this);
		OpsThemeHelper.applyTheme(this);
		AutomationApplication.applyFlagSecureIfEnabled(this);
		AutomationApplication.applyTapjackingProtection(this);
		setContentView(R.layout.activity_security_posture);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		ringView = findViewById(R.id.ringSecurityPosture);
		tvHeadline = findViewById(R.id.tvPostureHeadline);
		chipSummary = findViewById(R.id.chipPostureSummary);
		llChecklist = findViewById(R.id.llPostureChecklist);
		tvSecCenterMeta = findViewById(R.id.tvSecurityCenterMeta);
		bSecCenterLockdown = findViewById(R.id.bSecCenterLockdown);
		bSecCenterEvents = findViewById(R.id.bSecCenterEvents);

		ImageButton bBack = findViewById(R.id.bSecPostureBack);
		if (bBack != null) bBack.setOnClickListener(v -> finish());
		ImageButton bRefresh = findViewById(R.id.bSecPostureRefresh);
		if (bRefresh != null) bRefresh.setOnClickListener(v -> refreshPosture());
		if (chipSummary != null) chipSummary.setOnClickListener(v -> showHardeningModePicker());

		if (bSecCenterEvents != null)
			bSecCenterEvents.setOnClickListener(v -> startActivity(new Intent(this, ActivitySecurityEvents.class)));
		View bToken = findViewById(R.id.bSecCenterToken);
		if (bToken != null)
			bToken.setOnClickListener(v -> startActivity(new Intent(this, ActivityBridgeToken.class)));
		View bDoctor = findViewById(R.id.bSecCenterDoctor);
		if (bDoctor != null)
			bDoctor.setOnClickListener(v -> startActivity(new Intent(this, ActivityDiagnosticsCenter.class)));
		View bHelp = findViewById(R.id.bSecCenterHelp);
		if (bHelp != null)
			bHelp.setOnClickListener(v -> startActivity(new Intent(this, ActivityHelp.class)));
		if (bSecCenterLockdown != null)
		{
			bSecCenterLockdown.setOnClickListener(v -> {
				if (LockdownManager.isLockdownActive(this))
				{
					Intent confirm = new Intent(this, ActivitySensitiveConfirm.class);
					confirm.putExtra(ActivitySensitiveConfirm.EXTRA_TITLE, "Lift Emergency Lockdown");
					confirm.putExtra(ActivitySensitiveConfirm.EXTRA_SUMMARY,
							"Lifting Lockdown re-enables privileged automation rules. Verify device security to proceed.");
					startActivityForResult(confirm, REQ_LIFT_LOCKDOWN);
				}
				else
				{
					LockdownManager.activateLockdown(this, "Activated from Security Center");
					refreshPosture();
				}
			});
		}

		refreshPosture();
	}

	@Override
	protected void onActivityResult(int requestCode, int resultCode, Intent data)
	{
		super.onActivityResult(requestCode, resultCode, data);
		if (requestCode == REQ_LIFT_LOCKDOWN && resultCode == RESULT_OK)
		{
			LockdownManager.deactivateLockdown(this);
			refreshPosture();
		}
	}

	@Override
	protected void onResume()
	{
		super.onResume();
		refreshPosture();
	}

	private void refreshPosture()
	{
		SecurityPostureEvaluator.PostureReport report = SecurityPostureEvaluator.evaluate(this);
		ringView.setScore(report.score);

		int passCount = 0;
		for (SecurityPostureEvaluator.CheckItem item : report.items)
		{
			if (item.state == SecurityPostureEvaluator.CheckState.PASS) passCount++;
		}
		HardeningMode currentMode = HardeningMode.current();
		boolean locked = LockdownManager.isLockdownActive(this);
		List<SecurityEventStore.SecurityEvent> recentEvents = SecurityEventStore.getRecent(this, 50);
		int highEvents = 0;
		for (SecurityEventStore.SecurityEvent ev : recentEvents)
		{
			if (ev.severity == SecurityEventStore.Severity.HIGH)
				highEvents++;
		}
		if (tvSecCenterMeta != null)
		{
			tvSecCenterMeta.setText("Mode: " + currentMode.getId()
					+ " • Bridge: " + (CallScreeningConfigStore.isBridgeTrusted(this) ? "TRUSTED" : "UNTRUSTED")
					+ " • Token: " + BridgeSecurityStore.getTokenAgeDays(this) + "d"
					+ " • HIGH alerts: " + highEvents
					+ " • Lockdown: " + (locked ? "ACTIVE" : "OFF"));
		}
		if (bSecCenterEvents != null)
			bSecCenterEvents.setText("Events (" + recentEvents.size() + ")");
		if (bSecCenterLockdown != null)
			bSecCenterLockdown.setText(locked ? "Lift Lockdown (Biometric)" : "Activate One-Tap LOCKDOWN");

		tvHeadline.setText(passCount + " / " + report.items.size() + " checks • Mode: " + currentMode.getLabel() + " (tap badge to change)");

		if (currentMode == HardeningMode.PARANOID)
			chipSummary.setStatus("PARANOID", OpsStatusChipView.Tone.SUCCESS, R.drawable.ic_ops_shield, false);
		else if (report.score >= 85 && currentMode == HardeningMode.HARDENED)
			chipSummary.setStatus("HARDENED", OpsStatusChipView.Tone.SUCCESS, R.drawable.ic_ops_shield, false);
		else if (report.score >= 60)
			chipSummary.setStatus(currentMode.getLabel().toUpperCase(java.util.Locale.US), OpsStatusChipView.Tone.WARNING, R.drawable.ic_ops_warning, false);
		else
			chipSummary.setStatus("ACTION NEEDED", OpsStatusChipView.Tone.DANGER, R.drawable.ic_ops_error, false);

		llChecklist.removeAllViews();
		String currentCategory = "";
		LinearLayout currentCard = null;

		for (final SecurityPostureEvaluator.CheckItem item : report.items)
		{
			if (!item.category.equals(currentCategory))
			{
				currentCategory = item.category;
				TextView tvCat = new TextView(this);
				tvCat.setText(currentCategory.toUpperCase(java.util.Locale.US));
				tvCat.setTextSize(12f);
				tvCat.setTypeface(null, android.graphics.Typeface.BOLD);
				tvCat.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsTextSecondary, 0xFF8B98A5));
				LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
						LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
				cLp.topMargin = OpsThemeHelper.dp(this, 10);
				cLp.bottomMargin = OpsThemeHelper.dp(this, 6);
				llChecklist.addView(tvCat, cLp);

				currentCard = new LinearLayout(this);
				currentCard.setOrientation(LinearLayout.VERTICAL);
				currentCard.setBackgroundResource(R.drawable.bg_ops_card);
				int pad = OpsThemeHelper.dp(this, 12);
				currentCard.setPadding(pad, pad, pad, pad);
				llChecklist.addView(currentCard);
			}

			if (currentCard == null) continue;
			addCheckRow(currentCard, item);
		}
	}

	private void showHardeningModePicker()
	{
		final HardeningMode[] modes = HardeningMode.values();
		String[] labels = new String[modes.length];
		int selectedIdx = 1;
		HardeningMode cur = HardeningMode.current();
		for (int i = 0; i < modes.length; i++)
		{
			labels[i] = modes[i].getLabel() + " — " + modes[i].getSummary();
			if (modes[i] == cur) selectedIdx = i;
		}
		new android.app.AlertDialog.Builder(this)
				.setTitle("Select Hardening Mode")
				.setSingleChoiceItems(labels, selectedIdx, (dialog, which) -> {
					Settings.hardeningMode = modes[which].getId();
					Settings.writeSettings(ActivitySecurityPosture.this);
					dialog.dismiss();
					refreshPosture();
				})
				.setNegativeButton(android.R.string.cancel, null)
				.show();
	}

	private void addCheckRow(LinearLayout parent, final SecurityPostureEvaluator.CheckItem item)
	{
		LinearLayout row = new LinearLayout(this);
		row.setOrientation(LinearLayout.VERTICAL);
		row.setPadding(0, OpsThemeHelper.dp(this, 6), 0, OpsThemeHelper.dp(this, 8));

		LinearLayout top = new LinearLayout(this);
		top.setOrientation(LinearLayout.HORIZONTAL);
		top.setGravity(Gravity.CENTER_VERTICAL);

		ImageView iv = new ImageView(this);
		int iconSize = OpsThemeHelper.dp(this, 18);
		LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(iconSize, iconSize);
		iLp.rightMargin = OpsThemeHelper.dp(this, 8);
		top.addView(iv, iLp);

		TextView tvTitle = new TextView(this);
		tvTitle.setText(item.title);
		tvTitle.setTextSize(14f);
		tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
		tvTitle.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsTextPrimary, 0xFFE6EDF3));
		tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
		top.addView(tvTitle);

		OpsStatusChipView chip = new OpsStatusChipView(this);
		int tint;
		if (item.state == SecurityPostureEvaluator.CheckState.PASS)
		{
			tint = OpsThemeHelper.resolveColor(this, R.attr.opsSuccess, 0xFF3FB950);
			iv.setImageResource(R.drawable.ic_ops_check);
			chip.setStatus("PASS", OpsStatusChipView.Tone.SUCCESS);
		}
		else if (item.state == SecurityPostureEvaluator.CheckState.WARN)
		{
			tint = OpsThemeHelper.resolveColor(this, R.attr.opsWarning, 0xFFD29922);
			iv.setImageResource(R.drawable.ic_ops_warning);
			chip.setStatus("WARN", OpsStatusChipView.Tone.WARNING);
		}
		else
		{
			tint = OpsThemeHelper.resolveColor(this, R.attr.opsDanger, 0xFFF85149);
			iv.setImageResource(R.drawable.ic_ops_error);
			chip.setStatus("FAIL", OpsStatusChipView.Tone.DANGER);
		}
		iv.setColorFilter(tint);
		top.addView(chip);
		row.addView(top);

		TextView tvDetail = new TextView(this);
		tvDetail.setText(item.detail);
		tvDetail.setTypeface(android.graphics.Typeface.MONOSPACE);
		tvDetail.setTextSize(12f);
		tvDetail.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsTextSecondary, 0xFF8B98A5));
		LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
				LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
		dLp.topMargin = OpsThemeHelper.dp(this, 4);
		row.addView(tvDetail, dLp);

		TextView tvHint = new TextView(this);
		tvHint.setText("Fix hint: " + item.fixHint);
		tvHint.setTextSize(12f);
		tvHint.setTextColor(item.fixTarget != SecurityPostureEvaluator.FixTarget.NONE
				? OpsThemeHelper.resolveColor(this, R.attr.opsAccent, 0xFF22D3EE)
				: OpsThemeHelper.resolveColor(this, R.attr.opsTextSecondary, 0xFF8B98A5));
		row.addView(tvHint, dLp);

		if (item.fixTarget != SecurityPostureEvaluator.FixTarget.NONE)
		{
			row.setClickable(true);
			row.setFocusable(true);
			row.setOnClickListener(v -> launchFixTarget(item.fixTarget));
		}

		parent.addView(row);
	}

	private void launchFixTarget(SecurityPostureEvaluator.FixTarget target)
	{
		switch (target)
		{
			case BRIDGE_TOKEN:
				startActivity(new Intent(this, ActivityBridgeToken.class));
				break;
			case PERMISSIONS:
				Intent p = new Intent(this, ActivityPermissions.class);
				p.putExtra(ActivityPermissions.intentExtraForceShowChecklist, true);
				startActivity(p);
				break;
			case SMART_RULES:
				startActivity(new Intent(this, ActivitySmartScreeningSettings.class));
				break;
			case CONSENT:
				startActivity(new Intent(this, ActivityConsent.class));
				break;
			case NONE:
			default:
				break;
		}
	}
}
