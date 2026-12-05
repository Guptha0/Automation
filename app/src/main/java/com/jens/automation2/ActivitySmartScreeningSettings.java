// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.jens.automation2.ui.OpsStatusChipView;
import com.jens.automation2.ui.OpsThemeHelper;
import com.jens.automation2.ui.OpsWeeklyScheduleGridView;

import java.io.InputStream;
import java.util.Calendar;
import java.util.Locale;

/**
 * Configures Smart Screening Engine policies: ROLE_CALL_SCREENING, VIP allowlist, blocklist,
 * offline spam prefixes, schedules, Calendar busy, DND awareness, repeat-caller escalation,
 * STIR/SHAKEN spoof action, daily cap, and panic reset.
 */
public class ActivitySmartScreeningSettings extends Activity
{
	private static final int REQ_IMPORT_SPAM = 7301;
	private static final int REQ_ROLE_SCREENING = 7302;
	private static final int REQ_CALENDAR_PERM = 7303;

	private TextView tvCallScreeningRoleStatus;
	private TextView tvVipGroupSummary, tvSpamGroupSummary, tvScheduleGroupSummary, tvLimitsGroupSummary, tvSimReason;
	private OpsWeeklyScheduleGridView weeklyScheduleGrid;
	private OpsStatusChipView chipSimResult;
	private LinearLayout llScheduleDayPills, llSimResultBox;
	private EditText etSimNumber, etSimTime;
	private CheckBox cbSimInContacts, cbSimSpoof;
	private int workingDaysMask = 0b1111111;
	private final Button[] dayButtons = new Button[7];
	private static final String[] DAY_SHORT = new String[]{"S", "M", "T", "W", "T", "F", "S"};
	private Button bRequestCallScreeningRole, bImportSpamFile, bSaveSmartSettings, bRunRuleSimulation;
	private CheckBox cbSmartPanicDisabled, cbUnknownOnly, cbScheduleEnabled, cbCalendarBusyOnly, cbDndAware, cbRepeatEscalation, cbRejectOnSpoof, cbAutoSmsEnabled, cbFlagSecure, cbAppLockEnabled;
	private EditText etAllowlist, etBlocklist, etSpamPatterns, etScheduleStart, etScheduleEnd, etRepeatThreshold, etRepeatWindowMin, etDailyCap;
	private EditText etAiPersonaName, etAiLanguage, etAiVoiceSpeed, etAiGreeting, etSmartDisclosureText, etAutoSmsOutcomes, etAutoSmsTemplate, etAppLockTimeoutSec;
	private View llAutoSmsSection;

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Settings.readFromPersistentStorage(this);
		Miscellaneous.setDisplayLanguage(this);
		Miscellaneous.setUiTheme(this);
		setContentView(R.layout.activity_smart_screening_settings);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		ImageButton bBack = findViewById(R.id.bSmartRulesBack);
		if (bBack != null) bBack.setOnClickListener(v -> finish());

		tvCallScreeningRoleStatus = findViewById(R.id.tvCallScreeningRoleStatus);
		tvVipGroupSummary = findViewById(R.id.tvVipGroupSummary);
		tvSpamGroupSummary = findViewById(R.id.tvSpamGroupSummary);
		tvScheduleGroupSummary = findViewById(R.id.tvScheduleGroupSummary);
		tvLimitsGroupSummary = findViewById(R.id.tvLimitsGroupSummary);
		weeklyScheduleGrid = findViewById(R.id.weeklyScheduleGrid);
		llScheduleDayPills = findViewById(R.id.llScheduleDayPills);
		etSimNumber = findViewById(R.id.etSimNumber);
		etSimTime = findViewById(R.id.etSimTime);
		cbSimInContacts = findViewById(R.id.cbSimInContacts);
		cbSimSpoof = findViewById(R.id.cbSimSpoof);
		bRunRuleSimulation = findViewById(R.id.bRunRuleSimulation);
		llSimResultBox = findViewById(R.id.llSimResultBox);
		chipSimResult = findViewById(R.id.chipSimResult);
		tvSimReason = findViewById(R.id.tvSimReason);
		bRequestCallScreeningRole = findViewById(R.id.bRequestCallScreeningRole);
		bImportSpamFile = findViewById(R.id.bImportSpamFile);
		bSaveSmartSettings = findViewById(R.id.bSaveSmartSettings);

		cbSmartPanicDisabled = findViewById(R.id.cbSmartPanicDisabled);
		cbUnknownOnly = findViewById(R.id.cbUnknownOnly);
		cbScheduleEnabled = findViewById(R.id.cbScheduleEnabled);
		cbCalendarBusyOnly = findViewById(R.id.cbCalendarBusyOnly);
		cbDndAware = findViewById(R.id.cbDndAware);
		cbRepeatEscalation = findViewById(R.id.cbRepeatEscalation);
		cbRejectOnSpoof = findViewById(R.id.cbRejectOnSpoof);

		etAllowlist = findViewById(R.id.etAllowlist);
		etBlocklist = findViewById(R.id.etBlocklist);
		etSpamPatterns = findViewById(R.id.etSpamPatterns);
		etScheduleStart = findViewById(R.id.etScheduleStart);
		etScheduleEnd = findViewById(R.id.etScheduleEnd);
		etRepeatThreshold = findViewById(R.id.etRepeatThreshold);
		etRepeatWindowMin = findViewById(R.id.etRepeatWindowMin);
		etDailyCap = findViewById(R.id.etDailyCap);
		etAiPersonaName = findViewById(R.id.etAiPersonaName);
		etAiLanguage = findViewById(R.id.etAiLanguage);
		etAiVoiceSpeed = findViewById(R.id.etAiVoiceSpeed);
		etAiGreeting = findViewById(R.id.etAiGreeting);
		etSmartDisclosureText = findViewById(R.id.etSmartDisclosureText);
		cbAutoSmsEnabled = findViewById(R.id.cbAutoSmsEnabled);
		etAutoSmsOutcomes = findViewById(R.id.etAutoSmsOutcomes);
		etAutoSmsTemplate = findViewById(R.id.etAutoSmsTemplate);
		llAutoSmsSection = findViewById(R.id.llAutoSmsSection);
		cbFlagSecure = findViewById(R.id.cbFlagSecure);
		cbAppLockEnabled = findViewById(R.id.cbAppLockEnabled);
		etAppLockTimeoutSec = findViewById(R.id.etAppLockTimeoutSec);

		if (llAutoSmsSection != null && !ActivityPermissions.isPermissionDeclaredInManifest(this, Manifest.permission.SEND_SMS))
			llAutoSmsSection.setVisibility(View.GONE);
		else if (cbAutoSmsEnabled != null)
		{
			cbAutoSmsEnabled.setOnClickListener(new View.OnClickListener()
			{
				@Override
				public void onClick(View v)
				{
					if (cbAutoSmsEnabled.isChecked()
							&& Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
							&& !ActivityPermissions.havePermission(Manifest.permission.SEND_SMS, ActivitySmartScreeningSettings.this))
					{
						requestPermissions(new String[]{Manifest.permission.SEND_SMS}, 7304);
					}
				}
			});
		}

		loadValues();
		buildDayPills();
		refreshScheduleGridAndSummaries();
		refreshRoleUi();

		TextWatcher liveWatcher = new TextWatcher()
		{
			@Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
			@Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
			@Override public void afterTextChanged(Editable s) { refreshScheduleGridAndSummaries(); }
		};
		etAllowlist.addTextChangedListener(liveWatcher);
		etBlocklist.addTextChangedListener(liveWatcher);
		etSpamPatterns.addTextChangedListener(liveWatcher);
		etScheduleStart.addTextChangedListener(liveWatcher);
		etScheduleEnd.addTextChangedListener(liveWatcher);
		etRepeatThreshold.addTextChangedListener(liveWatcher);
		etRepeatWindowMin.addTextChangedListener(liveWatcher);
		etDailyCap.addTextChangedListener(liveWatcher);
		cbUnknownOnly.setOnCheckedChangeListener((b, c) -> refreshScheduleGridAndSummaries());
		cbScheduleEnabled.setOnCheckedChangeListener((b, c) -> refreshScheduleGridAndSummaries());
		cbRepeatEscalation.setOnCheckedChangeListener((b, c) -> refreshScheduleGridAndSummaries());

		if (bRunRuleSimulation != null)
		{
			bRunRuleSimulation.setOnClickListener(v -> runSimulation());
		}

		bRequestCallScreeningRole.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				Intent intent = CallScreeningRoleHelper.createRequestRoleIntent(ActivitySmartScreeningSettings.this);
				if (intent != null)
					startActivityForResult(intent, REQ_ROLE_SCREENING);
				else
					Toast.makeText(ActivitySmartScreeningSettings.this, R.string.roleNotSupported, Toast.LENGTH_SHORT).show();
			}
		});

		cbCalendarBusyOnly.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				if (cbCalendarBusyOnly.isChecked()
						&& Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
						&& !ActivityPermissions.havePermission(Manifest.permission.READ_CALENDAR, ActivitySmartScreeningSettings.this))
				{
					requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, REQ_CALENDAR_PERM);
				}
			}
		});

		bImportSpamFile.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
				intent.addCategory(Intent.CATEGORY_OPENABLE);
				intent.setType("text/*");
				startActivityForResult(intent, REQ_IMPORT_SPAM);
			}
		});

		bSaveSmartSettings.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				saveValues();
				Toast.makeText(ActivitySmartScreeningSettings.this, R.string.smartRulesSaved, Toast.LENGTH_SHORT).show();
				finish();
			}
		});
	}

	private void refreshRoleUi()
	{
		if (!CallScreeningRoleHelper.isRoleSupported())
		{
			tvCallScreeningRoleStatus.setText(R.string.roleLegacyFallback);
			bRequestCallScreeningRole.setEnabled(false);
		}
		else if (CallScreeningRoleHelper.isCallScreeningRoleHeld(this))
		{
			tvCallScreeningRoleStatus.setText(R.string.roleHeldOk);
			tvCallScreeningRoleStatus.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsSuccess, 0xFF3FB950));
			bRequestCallScreeningRole.setVisibility(View.GONE);
		}
		else
		{
			tvCallScreeningRoleStatus.setText(R.string.roleNotHeld);
			tvCallScreeningRoleStatus.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsWarning, 0xFFD29922));
			bRequestCallScreeningRole.setVisibility(View.VISIBLE);
		}
	}

	private void loadValues()
	{
		cbSmartPanicDisabled.setChecked(CallScreeningConfigStore.isPanicDisabled(this));
		cbUnknownOnly.setChecked(CallScreeningConfigStore.isUnknownOnly(this));
		etAllowlist.setText(CallScreeningConfigStore.getAllowlistRaw(this));
		etBlocklist.setText(CallScreeningConfigStore.getBlocklistRaw(this));
		etSpamPatterns.setText(CallScreeningConfigStore.getSpamPatternsRaw(this));
		cbScheduleEnabled.setChecked(CallScreeningConfigStore.isScheduleEnabled(this));
		workingDaysMask = CallScreeningConfigStore.getAllowedDaysMask(this);
		etScheduleStart.setText(formatMinute(CallScreeningConfigStore.getStartMinute(this)));
		etScheduleEnd.setText(formatMinute(CallScreeningConfigStore.getEndMinute(this)));
		cbCalendarBusyOnly.setChecked(CallScreeningConfigStore.isCalendarBusyOnly(this));
		cbDndAware.setChecked(CallScreeningConfigStore.isDndAware(this));
		cbRepeatEscalation.setChecked(CallScreeningConfigStore.isRepeatEscalationEnabled(this));
		etRepeatThreshold.setText(String.valueOf(CallScreeningConfigStore.getRepeatThreshold(this)));
		etRepeatWindowMin.setText(String.valueOf(CallScreeningConfigStore.getRepeatWindowMinutes(this)));
		cbRejectOnSpoof.setChecked(CallScreeningConfigStore.isRejectOnSpoof(this));
		etDailyCap.setText(String.valueOf(CallScreeningConfigStore.getDailyCap(this)));
		etAiPersonaName.setText(CallScreeningConfigStore.getAiPersonaName(this));
		etAiLanguage.setText(CallScreeningConfigStore.getAiLanguage(this));
		etAiVoiceSpeed.setText(String.valueOf(CallScreeningConfigStore.getAiVoiceSpeed(this)));
		etAiGreeting.setText(CallScreeningConfigStore.getAiGreeting(this));
		etSmartDisclosureText.setText(Settings.callScreeningDisclosureText != null ? Settings.callScreeningDisclosureText : Settings.default_callScreeningDisclosureText);
		cbAutoSmsEnabled.setChecked(CallScreeningConfigStore.isAutoSmsEnabled(this));
		etAutoSmsOutcomes.setText(CallScreeningConfigStore.getAutoSmsOutcomes(this));
		etAutoSmsTemplate.setText(CallScreeningConfigStore.getAutoSmsTemplate(this));
		cbFlagSecure.setChecked(CallScreeningConfigStore.isFlagSecureEnabled(this));
		cbAppLockEnabled.setChecked(CallScreeningConfigStore.isAppLockEnabled(this));
		etAppLockTimeoutSec.setText(String.valueOf(CallScreeningConfigStore.getAppLockTimeoutSeconds(this)));
	}

	private void saveValues()
	{
		CallScreeningConfigStore.setPanicDisabled(this, cbSmartPanicDisabled.isChecked());
		CallScreeningConfigStore.setUnknownOnly(this, cbUnknownOnly.isChecked());
		CallScreeningConfigStore.setAllowlistRaw(this, etAllowlist.getText().toString());
		CallScreeningConfigStore.setBlocklistRaw(this, etBlocklist.getText().toString());
		CallScreeningConfigStore.setSpamPatternsRaw(this, etSpamPatterns.getText().toString());
		CallScreeningConfigStore.setScheduleEnabled(this, cbScheduleEnabled.isChecked());
		CallScreeningConfigStore.setAllowedDaysMask(this, workingDaysMask);
		CallScreeningConfigStore.setStartMinute(this, parseMinute(etScheduleStart.getText().toString(), 0));
		CallScreeningConfigStore.setEndMinute(this, parseMinute(etScheduleEnd.getText().toString(), 1439));
		CallScreeningConfigStore.setCalendarBusyOnly(this, cbCalendarBusyOnly.isChecked());
		CallScreeningConfigStore.setDndAware(this, cbDndAware.isChecked());
		CallScreeningConfigStore.setRepeatEscalationEnabled(this, cbRepeatEscalation.isChecked());
		CallScreeningConfigStore.setRepeatThreshold(this, parsePositiveInt(etRepeatThreshold.getText().toString(), 2));
		CallScreeningConfigStore.setRepeatWindowMinutes(this, parsePositiveInt(etRepeatWindowMin.getText().toString(), 5));
		CallScreeningConfigStore.setRejectOnSpoof(this, cbRejectOnSpoof.isChecked());
		CallScreeningConfigStore.setDailyCap(this, parseNonNegInt(etDailyCap.getText().toString(), 50));
		CallScreeningConfigStore.setAiPersonaName(this, etAiPersonaName.getText().toString());
		CallScreeningConfigStore.setAiLanguage(this, etAiLanguage.getText().toString());
		try { CallScreeningConfigStore.setAiVoiceSpeed(this, Float.parseFloat(etAiVoiceSpeed.getText().toString().trim())); } catch (Exception ignored) {}
		CallScreeningConfigStore.setAiGreeting(this, etAiGreeting.getText().toString());
		Settings.callScreeningDisclosureText = etSmartDisclosureText.getText().toString().trim();
		Settings.writeSettings(this);
		if (ActivityPermissions.isPermissionDeclaredInManifest(this, Manifest.permission.SEND_SMS))
		{
			CallScreeningConfigStore.setAutoSmsEnabled(this, cbAutoSmsEnabled.isChecked());
			CallScreeningConfigStore.setAutoSmsOutcomes(this, etAutoSmsOutcomes.getText().toString());
			CallScreeningConfigStore.setAutoSmsTemplate(this, etAutoSmsTemplate.getText().toString());
		}
		CallScreeningConfigStore.setFlagSecureEnabled(this, cbFlagSecure.isChecked());
		CallScreeningConfigStore.setAppLockEnabled(this, cbAppLockEnabled.isChecked());
		CallScreeningConfigStore.setAppLockTimeoutSeconds(this, parseNonNegInt(etAppLockTimeoutSec.getText().toString(), 60));
		CallScreeningWidgetProvider.broadcastRefresh(this);
	}

	@Override
	protected void onActivityResult(int requestCode, int resultCode, Intent data)
	{
		super.onActivityResult(requestCode, resultCode, data);
		if (requestCode == REQ_ROLE_SCREENING)
		{
			refreshRoleUi();
		}
		else if (requestCode == REQ_IMPORT_SPAM && resultCode == RESULT_OK && data != null && data.getData() != null)
		{
			Uri uri = data.getData();
			try (InputStream is = getContentResolver().openInputStream(uri))
			{
				if (is != null)
				{
					int added = CallScreeningConfigStore.importSpamFileStream(this, is);
					etSpamPatterns.setText(CallScreeningConfigStore.getSpamPatternsRaw(this));
					Toast.makeText(this, getString(R.string.importedSpamPatternsCount, added), Toast.LENGTH_SHORT).show();
				}
			}
			catch (Exception e)
			{
				Toast.makeText(this, getString(R.string.importFailed) + ": " + e.getMessage(), Toast.LENGTH_SHORT).show();
			}
		}
	}

	private void buildDayPills()
	{
		if (llScheduleDayPills == null) return;
		llScheduleDayPills.removeAllViews();
		for (int day = 0; day < 7; day++)
		{
			final int d = day;
			Button b = new Button(this, null, 0, R.style.Widget_Ops_Button_Secondary);
			b.setText(DAY_SHORT[d]);
			b.setTextSize(12f);
			b.setMinHeight(OpsThemeHelper.dp(this, 44));
			b.setMinWidth(0);
			b.setPadding(0, 0, 0, 0);
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
			if (d > 0) lp.leftMargin = OpsThemeHelper.dp(this, 4);
			b.setLayoutParams(lp);
			b.setOnClickListener(v -> {
				workingDaysMask ^= (1 << d);
				refreshDayPillStyles();
				refreshScheduleGridAndSummaries();
			});
			dayButtons[d] = b;
			llScheduleDayPills.addView(b);
		}
		refreshDayPillStyles();
	}

	private void refreshDayPillStyles()
	{
		int accent = OpsThemeHelper.resolveColor(this, R.attr.opsAccent, 0xFF22D3EE);
		int onAccent = OpsThemeHelper.resolveColor(this, R.attr.opsOnAccent, 0xFF06121A);
		int surface = OpsThemeHelper.resolveColor(this, R.attr.opsSurfaceRaised, 0xFF172029);
		int textSec = OpsThemeHelper.resolveColor(this, R.attr.opsTextSecondary, 0xFF8B98A5);
		for (int d = 0; d < 7; d++)
		{
			Button b = dayButtons[d];
			if (b == null) continue;
			boolean active = (workingDaysMask & (1 << d)) != 0;
			b.setBackgroundColor(active ? accent : surface);
			b.setTextColor(active ? onAccent : textSec);
		}
	}

	private void refreshScheduleGridAndSummaries()
	{
		int startMin = parseMinute(etScheduleStart.getText().toString(), 0);
		int endMin = parseMinute(etScheduleEnd.getText().toString(), 1439);
		if (weeklyScheduleGrid != null)
			weeklyScheduleGrid.setSchedule(cbScheduleEnabled.isChecked(), workingDaysMask, startMin, endMin);

		if (tvVipGroupSummary != null)
		{
			int vips = CallScreeningConfigStore.parseMultilineList(etAllowlist.getText().toString()).size();
			tvVipGroupSummary.setText((cbUnknownOnly.isChecked() ? "Unknown only" : "All numbers") + " • " + vips + " VIP");
		}
		if (tvSpamGroupSummary != null)
		{
			int blocks = CallScreeningConfigStore.parseMultilineList(etBlocklist.getText().toString()).size();
			int patterns = CallScreeningConfigStore.parseMultilineList(etSpamPatterns.getText().toString()).size();
			tvSpamGroupSummary.setText(blocks + " blocked • " + patterns + " regex");
		}
		if (tvScheduleGroupSummary != null)
		{
			tvScheduleGroupSummary.setText(cbScheduleEnabled.isChecked()
					? (formatMinute(startMin) + "–" + formatMinute(endMin))
					: "24/7 active");
		}
		if (tvLimitsGroupSummary != null)
		{
			int cap = parseNonNegInt(etDailyCap.getText().toString(), 50);
			tvLimitsGroupSummary.setText((cap == 0 ? "Unlimited" : (cap + "/day"))
					+ (cbRepeatEscalation.isChecked() ? " • Repeat VIP ON" : ""));
		}
	}

	private void runSimulation()
	{
		String num = etSimNumber != null ? etSimNumber.getText().toString() : "";
		int simMin = RuleSimulatorHelper.parseTimeToMinute(etSimTime != null ? etSimTime.getText().toString() : "14:30", 870);
		int day0to6 = Math.max(0, Math.min(6, Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1));
		int startMin = parseMinute(etScheduleStart.getText().toString(), 0);
		int endMin = parseMinute(etScheduleEnd.getText().toString(), 1439);

		RuleEngine.Decision d = RuleSimulatorHelper.simulate(
				this,
				num,
				cbSimInContacts != null && cbSimInContacts.isChecked(),
				cbSimSpoof != null && cbSimSpoof.isChecked(),
				day0to6,
				simMin,
				cbUnknownOnly.isChecked(),
				etAllowlist.getText().toString(),
				etBlocklist.getText().toString(),
				etSpamPatterns.getText().toString(),
				cbScheduleEnabled.isChecked(),
				workingDaysMask,
				startMin,
				endMin,
				cbRejectOnSpoof.isChecked(),
				parseNonNegInt(etDailyCap.getText().toString(), 50),
				cbSmartPanicDisabled.isChecked()
		);

		if (llSimResultBox != null) llSimResultBox.setVisibility(View.VISIBLE);
		if (chipSimResult != null)
		{
			OpsStatusChipView.Tone tone = OpsStatusChipView.Tone.WARNING;
			if (d.outcome == RuleEngine.Outcome.ANSWER_AND_SCREEN) tone = OpsStatusChipView.Tone.SUCCESS;
			else if (d.outcome == RuleEngine.Outcome.REJECT) tone = OpsStatusChipView.Tone.DANGER;
			else if (d.outcome == RuleEngine.Outcome.RING_THROUGH) tone = OpsStatusChipView.Tone.INFO;
			chipSimResult.setStatus(RuleSimulatorHelper.formatDecisionHeadline(d), tone);
		}
		if (tvSimReason != null) tvSimReason.setText(d.reason);
	}

	private static String formatMinute(int minuteOfDay)
	{
		int m = Math.max(0, Math.min(1439, minuteOfDay));
		return String.format(Locale.US, "%02d:%02d", m / 60, m % 60);
	}

	private static int parseMinute(String hhmm, int fallback)
	{
		try
		{
			String[] parts = hhmm.trim().split(":");
			if (parts.length == 2)
			{
				int h = Integer.parseInt(parts[0].trim());
				int m = Integer.parseInt(parts[1].trim());
				if (h >= 0 && h <= 23 && m >= 0 && m <= 59)
					return h * 60 + m;
			}
		}
		catch (Exception ignored) {}
		return fallback;
	}

	private static int parsePositiveInt(String val, int fallback)
	{
		try
		{
			int i = Integer.parseInt(val.trim());
			return i >= 1 ? i : fallback;
		}
		catch (Exception e)
		{
			return fallback;
		}
	}

	private static int parseNonNegInt(String val, int fallback)
	{
		try
		{
			int i = Integer.parseInt(val.trim());
			return i >= 0 ? i : fallback;
		}
		catch (Exception e)
		{
			return fallback;
		}
	}
}
