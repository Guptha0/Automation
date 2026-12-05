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

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.jens.automation2.ui.OpsThemeHelper;

import java.util.List;
import java.util.concurrent.Executors;

/**
 * Diagnostics, Testers & Rule Templates Center:
 * - System Doctor + Copy Redacted Diagnostic Report
 * - Incoming Call Simulator (dry-run ActionSequencer step trace without hardware calls)
 * - Bridge Tester (/v3/handshake + /status latency & trust)
 * - Termux & Audio Route Testers
 * - 7 Ready-to-Install Rule Templates
 */
public class ActivityDiagnosticsCenter extends AppCompatActivity
{
	private TextView tvDoctorOutput, tvSimOutput, tvTesterOutput;
	private EditText etSimCaller;
	private CheckBox cbSimInContacts, cbSimSpoof;
	private LinearLayout llTemplatesContainer;

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		OpsThemeHelper.applyTheme(this);
		AutomationApplication.applyFlagSecureIfEnabled(this);
		setContentView(R.layout.activity_diagnostics_center);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		tvDoctorOutput = findViewById(R.id.tvDoctorReportOutput);
		tvSimOutput = findViewById(R.id.tvSimCallOutput);
		tvTesterOutput = findViewById(R.id.tvTesterResultOutput);
		etSimCaller = findViewById(R.id.etDiagSimCaller);
		cbSimInContacts = findViewById(R.id.cbDiagSimInContacts);
		cbSimSpoof = findViewById(R.id.cbDiagSimSpoof);
		llTemplatesContainer = findViewById(R.id.llRuleTemplatesList);

		findViewById(R.id.bDiagBack).setOnClickListener(v -> finish());
		findViewById(R.id.bCopyDoctorReport).setOnClickListener(v -> copyRedactedDoctorReport());
		findViewById(R.id.bOpenBatterySettings).setOnClickListener(v -> openBatteryOptimizationSettings());
		View bReport = findViewById(R.id.bDiagReportProblem);
		if (bReport != null)
			bReport.setOnClickListener(v -> ContactUsHelper.showContactChooserDialog(this));
		findViewById(R.id.bRunSimIncomingCall).setOnClickListener(v -> runIncomingCallSimulation());
		findViewById(R.id.bTestBridgeNow).setOnClickListener(v -> testBridgeAsync());
		findViewById(R.id.bTestTermuxNow).setOnClickListener(v -> testTermuxHealth());
		findViewById(R.id.bTestAudioRouteNow).setOnClickListener(v -> testAudioRouteAsync());

		refreshDoctorReport();
		populateTemplates();
	}

	private void refreshDoctorReport()
	{
		tvDoctorOutput.setText(DoctorDiagnosticsHelper.buildRedactedDiagnosticReport(this));
	}

	private void copyRedactedDoctorReport()
	{
		String report = DoctorDiagnosticsHelper.buildRedactedDiagnosticReport(this);
		ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
		if (cm != null)
		{
			cm.setPrimaryClip(ClipData.newPlainText("Redacted Diagnostic Report", report));
			Toast.makeText(this, "Copied redacted diagnostic report (zero PII/tokens).", Toast.LENGTH_SHORT).show();
		}
	}

	private void openBatteryOptimizationSettings()
	{
		try
		{
			Intent i = new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
					Uri.parse("package:" + getPackageName()));
			startActivity(i);
		}
		catch (Exception e)
		{
			RestrictedSettingsHelper.openAppDetailsSettings(this);
		}
	}

	private void runIncomingCallSimulation()
	{
		String caller = etSimCaller.getText() != null ? etSimCaller.getText().toString().trim() : "";
		if (caller.isEmpty()) caller = "+15550199999";
		boolean inContacts = cbSimInContacts.isChecked();
		boolean spoof = cbSimSpoof.isChecked();

		RuleEngine.Decision dec = RuleSimulatorHelper.simulate(
				this, caller, inContacts, spoof, 1, 14 * 60,
				CallScreeningConfigStore.isUnknownOnly(this),
				CallScreeningConfigStore.getAllowlistRaw(this),
				CallScreeningConfigStore.getBlocklistRaw(this),
				CallScreeningConfigStore.getSpamPatternsRaw(this),
				CallScreeningConfigStore.isScheduleEnabled(this),
				CallScreeningConfigStore.getAllowedDaysMask(this),
				CallScreeningConfigStore.getStartMinute(this),
				CallScreeningConfigStore.getEndMinute(this),
				CallScreeningConfigStore.isRejectOnSpoof(this),
				CallScreeningConfigStore.getDailyCap(this),
				CallScreeningConfigStore.isPanicDisabled(this)
		);

		StringBuilder sb = new StringBuilder();
		sb.append("RuleEngine Decision: ").append(RuleSimulatorHelper.formatDecisionHeadline(dec))
				.append("\nReason: ").append(dec.reason).append("\n\nDry-Run Matching Rules:");

		int matched = 0;
		for (Rule r : Rule.getRuleCollection())
		{
			if (!r.isRuleActive() || !r.hasTriggerOfType(Trigger.Trigger_Enum.phoneCall))
				continue;
			matched++;
			ActionSequencer.ExecutionContext ctx = new ActionSequencer.ExecutionContext();
			ctx.ruleName = r.getName();
			ctx.callerNumber = caller;
			ctx.dryRun = true;
			ctx.intent = "simulated";
			ctx.urgency = 1;
			ctx.outcome = RuleSimulatorHelper.formatDecisionHeadline(dec);
			ActionSequencer.SequenceResult seq = ActionSequencer.runSequenceSync(
					this, r.getActionSet(), ctx, null, null);
			sb.append("\n• ").append(r.getName()).append(" (").append(seq.traces.size()).append(" steps):");
			for (ActionSequencer.StepTrace st : seq.traces)
				sb.append("\n   - ").append(st.actionType).append(" [").append(st.status).append(']');
		}
		if (matched == 0)
			sb.append("\n(No active phoneCall rules matched)");
		tvSimOutput.setText(sb.toString());
	}

	private void testBridgeAsync()
	{
		tvTesterOutput.setText("Running /v3/handshake + /status loopback check...");
		Executors.newSingleThreadExecutor().execute(() -> {
			long t0 = System.currentTimeMillis();
			boolean trusted = LocalBridgeAction.performSignedHandshake(this);
			LocalBridgeAction.BridgeResponse status = LocalBridgeAction.fetchStatus(this);
			long elapsed = System.currentTimeMillis() - t0;
			String msg = "Bridge Test (" + elapsed + "ms):"
					+ "\nReachable: " + status.reachable + " (HTTP " + status.statusCode + ")"
					+ "\nv3 Signature Trust: " + (trusted ? "VERIFIED" : "UNTRUSTED/FAILED")
					+ (status.error != null && !status.error.isEmpty() ? "\nError: " + status.error : "");
			runOnUiThread(() -> tvTesterOutput.setText(msg));
		});
	}

	private void testTermuxHealth()
	{
		boolean installed = TermuxCommandAction.isTermuxInstalled(this);
		boolean perm = TermuxCommandAction.hasRunCommandPermission(this);
		String validDefault = TermuxCommandAction.validateAndNormalizeScriptPath(TermuxCommandAction.DEFAULT_SCRIPT_PATH);
		tvTesterOutput.setText("Termux Tester:"
				+ "\nInstalled: " + installed
				+ "\nRUN_COMMAND Permission: " + perm
				+ "\nFixed Script Root: " + TermuxCommandAction.ALLOWED_SCRIPT_DIR
				+ "\nDefault Script Check: " + (validDefault != null ? "PASS (" + validDefault + ")" : "FAIL"));
	}

	private void testAudioRouteAsync()
	{
		tvTesterOutput.setText("Testing AudioRoute (Speaker -> Restore)...");
		Executors.newSingleThreadExecutor().execute(() -> {
			boolean spk = CallControlAction.routeAudio(this, "speaker", CallControlAction.AUDIO_MODE_IN_COMMUNICATION);
			try { Thread.sleep(400L); } catch (InterruptedException ignored) {}
			boolean rst = CallControlAction.restoreAudioRouting(this);
			runOnUiThread(() -> tvTesterOutput.setText("Audio Route Tester:"
					+ "\nSpeaker route: " + (spk ? "OK" : "FAILED/UNAVAILABLE")
					+ "\nAudio restore: " + (rst ? "OK" : "FAILED")));
		});
	}

	private void populateTemplates()
	{
		llTemplatesContainer.removeAllViews();
		List<RuleTemplatesLibrary.TemplateSpec> templates = RuleTemplatesLibrary.getTemplates();
		for (final RuleTemplatesLibrary.TemplateSpec spec : templates)
		{
			LinearLayout card = new LinearLayout(this);
			card.setOrientation(LinearLayout.VERTICAL);
			card.setBackgroundResource(R.drawable.bg_ops_surface_raised);
			int pad = OpsThemeHelper.dp(this, 10);
			card.setPadding(pad, pad, pad, pad);
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
					LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
			lp.bottomMargin = OpsThemeHelper.dp(this, 8);

			TextView tvTitle = new TextView(this);
			tvTitle.setText(spec.title);
			tvTitle.setTextAppearance(R.style.TextAppearance_Ops_Subtitle);
			card.addView(tvTitle);

			TextView tvDesc = new TextView(this);
			tvDesc.setText(spec.summary);
			tvDesc.setTextAppearance(R.style.TextAppearance_Ops_Caption);
			card.addView(tvDesc);

			final Rule previewRule = spec.builder.build();
			RuleReadinessEvaluator.ReadinessReport report = RuleReadinessEvaluator.evaluate(previewRule, this);
			TextView tvReadiness = new TextView(this);
			tvReadiness.setText("Readiness: " + report.status.name()
					+ (report.missingItems.isEmpty() ? "" : " (" + report.missingItems.size() + " notes/requirements)"));
			tvReadiness.setTextAppearance(R.style.TextAppearance_Ops_MonoCode);
			card.addView(tvReadiness);

			Button bInstall = new Button(this);
			bInstall.setText("Install Template (Disabled)");
			bInstall.setOnClickListener(v -> {
				Rule newRule = spec.builder.build();
				if (newRule.create(this))
				{
					Toast.makeText(this, "Installed '" + newRule.getName() + "' (disabled). Review in Rules tab.", Toast.LENGTH_SHORT).show();
					if (ActivityMainRules.getInstance() != null)
						ActivityMainRules.getInstance().updateListView();
				}
				else
				{
					Toast.makeText(this, "Rule with same name exists or save failed.", Toast.LENGTH_SHORT).show();
				}
			});
			card.addView(bInstall);
			llTemplatesContainer.addView(card, lp);
		}
	}
}
