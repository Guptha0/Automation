// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.jens.automation2.ui.OpsStatusChipView;
import com.jens.automation2.ui.OpsThemeHelper;

import java.util.Calendar;
import java.util.concurrent.Executors;

/**
 * 4-Step First-Run Onboarding Wizard:
 * 1) Legal Disclosure & Consent, 2) Individual Permission cards,
 * 3) Termux Bridge Live Pairing, 4) Simulated Mock Call Test.
 */
public class ActivityOnboarding extends AppCompatActivity
{
	public static final String PREF_ONBOARDING_DONE = "ops_onboarding_done";
	private static final int REQ_PERM = 7901;
	private static final int REQ_ROLE = 7902;

	private int currentStep = 1;
	private TextView tvStepMeta, tvOnbPairingSnippet, tvOnbSimReason;
	private View[] stepContainers;
	private View[] stepBars;
	private Button bPrev, bNext, bSkip;

	private CheckBox cbDisclosure, cbAcceptConsent;
	private EditText etDisclosureText, etTestCaller;
	private LinearLayout llPermissionCards, llSimOutput;
	private OpsStatusChipView chipBridgeStatus, chipSimOutcome;

	private final Handler handler = new Handler(Looper.getMainLooper());
	private boolean pollingBridge = false;
	private final Runnable pollBridgeRunnable = new Runnable()
	{
		@Override
		public void run()
		{
			if (!pollingBridge || currentStep != 3) return;
			checkBridgeOnceAsync(true);
		}
	};

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Settings.readFromPersistentStorage(this);
		Miscellaneous.setDisplayLanguage(this);
		OpsThemeHelper.applyTheme(this);
		setContentView(R.layout.activity_onboarding);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		tvStepMeta = findViewById(R.id.tvOnbStepMeta);
		stepContainers = new View[]{
				findViewById(R.id.llOnbStep1),
				findViewById(R.id.llOnbStep2),
				findViewById(R.id.llOnbStep3),
				findViewById(R.id.llOnbStep4)
		};
		stepBars = new View[]{
				findViewById(R.id.vOnbBar1),
				findViewById(R.id.vOnbBar2),
				findViewById(R.id.vOnbBar3),
				findViewById(R.id.vOnbBar4)
		};

		bPrev = findViewById(R.id.bOnbPrev);
		bNext = findViewById(R.id.bOnbNext);
		bSkip = findViewById(R.id.bOnbSkip);

		cbDisclosure = findViewById(R.id.cbOnbDisclosure);
		cbAcceptConsent = findViewById(R.id.cbOnbAcceptConsent);
		etDisclosureText = findViewById(R.id.etOnbDisclosureText);
		llPermissionCards = findViewById(R.id.llOnbPermissionCards);
		chipBridgeStatus = findViewById(R.id.chipOnbBridgeStatus);
		tvOnbPairingSnippet = findViewById(R.id.tvOnbPairingSnippet);
		etTestCaller = findViewById(R.id.etOnbTestCaller);
		llSimOutput = findViewById(R.id.llOnbSimOutput);
		chipSimOutcome = findViewById(R.id.chipOnbSimOutcome);
		tvOnbSimReason = findViewById(R.id.tvOnbSimReason);

		cbDisclosure.setChecked(Settings.callScreeningDisclosureEnabled);
		cbAcceptConsent.setChecked(Settings.callScreeningConsentAccepted);
		etDisclosureText.setText(Settings.callScreeningDisclosureText != null && !Settings.callScreeningDisclosureText.isEmpty()
				? Settings.callScreeningDisclosureText
				: Settings.default_callScreeningDisclosureText);

		bSkip.setOnClickListener(v -> finishWizard());
		bPrev.setOnClickListener(v -> {
			if (currentStep > 1) showStep(currentStep - 1);
		});
		bNext.setOnClickListener(v -> onNextClicked());

		Button bCopyCmd = findViewById(R.id.bOnbCopyTokenCmd);
		if (bCopyCmd != null)
		{
			bCopyCmd.setOnClickListener(v -> copySetupCommand());
		}
		Button bCheckBridge = findViewById(R.id.bOnbCheckBridge);
		if (bCheckBridge != null)
		{
			bCheckBridge.setOnClickListener(v -> checkBridgeOnceAsync(false));
		}
		Button bOpenTermux = findViewById(R.id.bOnbOpenTermux);
		if (bOpenTermux != null)
		{
			bOpenTermux.setOnClickListener(v -> {
				Intent launch = getPackageManager().getLaunchIntentForPackage(TermuxCommandAction.TERMUX_PACKAGE);
				if (launch != null) startActivity(launch);
				else Toast.makeText(this, "Termux not installed", Toast.LENGTH_SHORT).show();
			});
		}

		Button bSimCall = findViewById(R.id.bOnbSimulateCall);
		if (bSimCall != null)
		{
			bSimCall.setOnClickListener(v -> runSimulatedCall());
		}

		renderPairingSnippet();
		showStep(1);
	}

	private void onNextClicked()
	{
		if (currentStep == 1)
		{
			if (!cbAcceptConsent.isChecked())
			{
				Toast.makeText(this, R.string.mustAcknowledgeConsent, Toast.LENGTH_SHORT).show();
				return;
			}
			Settings.callScreeningConsentAccepted = true;
			Settings.callScreeningDisclosureEnabled = cbDisclosure.isChecked();
			String txt = etDisclosureText.getText().toString().trim();
			Settings.callScreeningDisclosureText = txt.isEmpty() ? Settings.default_callScreeningDisclosureText : txt;
			Settings.writeSettings(this);
			showStep(2);
		}
		else if (currentStep < 4)
		{
			showStep(currentStep + 1);
		}
		else
		{
			finishWizard();
		}
	}

	private void finishWizard()
	{
		pollingBridge = false;
		handler.removeCallbacks(pollBridgeRunnable);
		Settings.considerDone(PREF_ONBOARDING_DONE);
		Settings.writeSettings(this);
		setResult(RESULT_OK);
		finish();
	}

	private void showStep(int step)
	{
		currentStep = step;
		tvStepMeta.setText("STEP " + step + " / 4");
		int accent = OpsThemeHelper.resolveColor(this, R.attr.opsAccent, 0xFF22D3EE);
		int track = OpsThemeHelper.resolveColor(this, R.attr.opsBorder, 0xFF1F2A36);

		for (int i = 0; i < 4; i++)
		{
			stepContainers[i].setVisibility(i == (step - 1) ? View.VISIBLE : View.GONE);
			stepBars[i].setBackgroundColor(i < step ? accent : track);
		}

		bPrev.setVisibility(step > 1 ? View.VISIBLE : View.GONE);
		bNext.setText(step == 4 ? R.string.opsOnbFinish : R.string.opsOnbNext);

		if (step == 2)
		{
			pollingBridge = false;
			buildPermissionCards();
		}
		else if (step == 3)
		{
			renderPairingSnippet();
			chipBridgeStatus.setStatus(getString(R.string.opsOnbWaitingBridge), OpsStatusChipView.Tone.WARNING, R.drawable.ic_ops_warning, true);
			pollingBridge = true;
			checkBridgeOnceAsync(true);
		}
		else
		{
			pollingBridge = false;
			handler.removeCallbacks(pollBridgeRunnable);
		}
	}

	private void buildPermissionCards()
	{
		if (llPermissionCards == null) return;
		llPermissionCards.removeAllViews();

		addPermCard(Manifest.permission.READ_PHONE_STATE, "Phone State", "Detect incoming call events for AI screening.");
		addPermCard(Manifest.permission.READ_CALL_LOG, "Call Log", "Read caller phone numbers during incoming ring.");
		addPermCard(Manifest.permission.ANSWER_PHONE_CALLS, "Answer / Reject Calls", "Enable automated pickup and hangup.");
		addPermCard(Manifest.permission.READ_CONTACTS, "Contacts", "Allow saved friends & family to ring normally.");
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
			addPermCard(Manifest.permission.POST_NOTIFICATIONS, "Notifications", "Deliver urgent call alerts & post-call summaries.");
		addPermCard("com.termux.permission.RUN_COMMAND", "Termux RUN_COMMAND", "Trigger local AI screening scripts inside Termux.");

		if (CallScreeningRoleHelper.isRoleSupported())
		{
			boolean held = CallScreeningRoleHelper.isCallScreeningRoleHeld(this);
			addRoleOrPermCard(
					"OS Call Screening Role",
					"Enables instant spam rejection & STIR/SHAKEN spoof detection.",
					held,
					v -> {
						Intent i = CallScreeningRoleHelper.createRequestRoleIntent(this);
						if (i != null) startActivityForResult(i, REQ_ROLE);
					}
			);
		}
	}

	private void addPermCard(final String permission, String title, String why)
	{
		boolean granted = ActivityPermissions.havePermission(permission, this);
		addRoleOrPermCard(title, why, granted, v -> {
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
				requestPermissions(new String[]{permission}, REQ_PERM);
		});
	}

	private void addRoleOrPermCard(String title, String why, boolean granted, View.OnClickListener grantListener)
	{
		LinearLayout card = new LinearLayout(this);
		card.setOrientation(LinearLayout.VERTICAL);
		card.setBackgroundResource(R.drawable.bg_ops_card);
		int pad = OpsThemeHelper.dp(this, 12);
		card.setPadding(pad, pad, pad, pad);
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
				LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
		lp.bottomMargin = OpsThemeHelper.dp(this, 8);
		card.setLayoutParams(lp);

		LinearLayout top = new LinearLayout(this);
		top.setOrientation(LinearLayout.HORIZONTAL);
		top.setGravity(Gravity.CENTER_VERTICAL);

		TextView tvTitle = new TextView(this);
		tvTitle.setText(title);
		tvTitle.setTextSize(14f);
		tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
		tvTitle.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsTextPrimary, 0xFFE6EDF3));
		tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
		top.addView(tvTitle);

		OpsStatusChipView chip = new OpsStatusChipView(this);
		chip.setStatus(granted ? "GRANTED" : "MISSING",
				granted ? OpsStatusChipView.Tone.SUCCESS : OpsStatusChipView.Tone.WARNING,
				granted ? R.drawable.ic_ops_check : R.drawable.ic_ops_warning, false);
		top.addView(chip);
		card.addView(top);

		TextView tvWhy = new TextView(this);
		tvWhy.setText(why);
		tvWhy.setTextSize(12f);
		tvWhy.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsTextSecondary, 0xFF8B98A5));
		LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(
				LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
		wLp.topMargin = OpsThemeHelper.dp(this, 4);
		card.addView(tvWhy, wLp);

		if (!granted)
		{
			Button bGrant = new Button(this, null, 0, R.style.Widget_Ops_Button_Primary);
			bGrant.setText(R.string.opsOnbGrant);
			bGrant.setMinHeight(OpsThemeHelper.dp(this, 48));
			LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
					LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
			bLp.topMargin = OpsThemeHelper.dp(this, 8);
			bGrant.setOnClickListener(grantListener);
			card.addView(bGrant, bLp);
		}

		llPermissionCards.addView(card);
	}

	private void renderPairingSnippet()
	{
		String token = BridgeSecurityStore.getBridgeToken(this);
		String masked = (token != null && token.length() >= 8)
				? token.substring(0, 4) + "••••" + token.substring(token.length() - 4)
				: "••••";
		if (tvOnbPairingSnippet != null)
		{
			tvOnbPairingSnippet.setText(
					"# Run in Termux on 127.0.0.1:5001\n"
					+ "export BRIDGE_TOKEN=\"" + masked + "\"\n"
					+ "python3 ~/call_screener/bridge_server.py"
			);
		}
	}

	private void copySetupCommand()
	{
		String token = BridgeSecurityStore.getBridgeToken(this);
		String cmd = "export BRIDGE_TOKEN=\"" + token + "\"\npython3 ~/call_screener/bridge_server.py";
		ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
		if (cm == null) return;
		ClipData clip = ClipData.newPlainText("Termux Bridge Pairing", cmd);
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
		{
			PersistableBundle extras = new PersistableBundle();
			extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
			clip.getDescription().setExtras(extras);
		}
		cm.setPrimaryClip(clip);
		Toast.makeText(this, R.string.tokenCopiedAutoClear, Toast.LENGTH_SHORT).show();
	}

	private void checkBridgeOnceAsync(final boolean scheduleNext)
	{
		Executors.newSingleThreadExecutor().execute(() -> {
			final LocalBridgeAction.BridgeResponse resp = LocalBridgeAction.fetchStatus(this);
			runOnUiThread(() -> {
				if (resp.reachable)
				{
					String ver = LocalBridgeAction.extractJsonKey(resp.body, "version");
					String label = getString(R.string.opsOnbBridgeConnected) + (ver != null && !ver.isEmpty() ? (" • v" + ver) : "");
					chipBridgeStatus.setStatus(label, OpsStatusChipView.Tone.SUCCESS, R.drawable.ic_ops_check, false);
				}
				else
				{
					chipBridgeStatus.setStatus(getString(R.string.opsOnbWaitingBridge), OpsStatusChipView.Tone.WARNING, R.drawable.ic_ops_warning, pollingBridge);
				}
				if (scheduleNext && pollingBridge && currentStep == 3)
					handler.postDelayed(pollBridgeRunnable, 2000L);
			});
		});
	}

	private void runSimulatedCall()
	{
		String caller = etTestCaller != null ? etTestCaller.getText().toString().trim() : "+14085550199";
		if (caller.isEmpty()) caller = "+14085550199";
		Calendar cal = Calendar.getInstance();
		int day = Math.max(0, Math.min(6, cal.get(Calendar.DAY_OF_WEEK) - 1));
		int minute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);

		RuleEngine.Decision d = RuleSimulatorHelper.simulate(
				this,
				caller,
				false,
				false,
				day,
				minute,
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

		CallScreeningLogDb.getInstance(this).insertFullLogAtTimestamp(
				this,
				System.currentTimeMillis(),
				caller,
				CallScreeningLogDb.CONTACT_UNKNOWN,
				"MOCK",
				CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED,
				"Onboarding simulated call (" + RuleSimulatorHelper.formatDecisionHeadline(d) + "): " + d.reason,
				"delivery",
				1,
				"Mock package dropoff test run from Setup Wizard.",
				"ai: Hello, may I ask who is calling?\ncaller: Delivery dropoff test."
		);

		llSimOutput.setVisibility(View.VISIBLE);
		chipSimOutcome.setStatus(RuleSimulatorHelper.formatDecisionHeadline(d), OpsStatusChipView.Tone.INFO, R.drawable.ic_ops_play, false);
		tvOnbSimReason.setText(d.reason + "\n\n" + getString(R.string.opsOnbSimSaved));
	}

	@Override
	protected void onResume()
	{
		super.onResume();
		if (currentStep == 2) buildPermissionCards();
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults)
	{
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (currentStep == 2) buildPermissionCards();
	}

	@Override
	protected void onActivityResult(int requestCode, int resultCode, Intent data)
	{
		super.onActivityResult(requestCode, resultCode, data);
		if (currentStep == 2) buildPermissionCards();
	}

	@Override
	protected void onDestroy()
	{
		super.onDestroy();
		pollingBridge = false;
		handler.removeCallbacks(pollBridgeRunnable);
	}
}
