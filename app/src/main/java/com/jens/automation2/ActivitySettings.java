package com.jens.automation2;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.jens.automation2.ui.OpsEmptyStateView;
import com.jens.automation2.ui.OpsThemeHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Grouped, searchable Ops Console Settings screen preserving every SharedPreference key
 * while adding Light / Dark / Follow-System theme switch, Reduce Motion override, and Display Density.
 */
public class ActivitySettings extends AppCompatActivity
{
	private enum Type { BOOL, LIST, INT_STRING }

	private static final class SettingItem
	{
		final String category;
		final String key;
		final String title;
		final String summary;
		final Type type;
		final boolean defaultBool;
		final String defaultString;
		final String[] optionLabels;
		final String[] optionValues;
		final boolean recreateOnChange;
		final boolean enabled;

		SettingItem(String category, String key, String title, String summary, boolean defaultBool)
		{
			this.category = category;
			this.key = key;
			this.title = title;
			this.summary = summary != null ? summary : "";
			this.type = Type.BOOL;
			this.defaultBool = defaultBool;
			this.defaultString = "";
			this.optionLabels = null;
			this.optionValues = null;
			this.recreateOnChange = false;
			this.enabled = true;
		}

		SettingItem(String category, String key, String title, String summary, boolean defaultBool, boolean enabled)
		{
			this.category = category;
			this.key = key;
			this.title = title;
			this.summary = summary != null ? summary : "";
			this.type = Type.BOOL;
			this.defaultBool = defaultBool;
			this.defaultString = "";
			this.optionLabels = null;
			this.optionValues = null;
			this.recreateOnChange = false;
			this.enabled = enabled;
		}

		SettingItem(String category, String key, String title, String summary, String defaultString, String[] labels, String[] values, boolean recreateOnChange)
		{
			this.category = category;
			this.key = key;
			this.title = title;
			this.summary = summary != null ? summary : "";
			this.type = Type.LIST;
			this.defaultBool = false;
			this.defaultString = defaultString;
			this.optionLabels = labels;
			this.optionValues = values;
			this.recreateOnChange = recreateOnChange;
			this.enabled = true;
		}

		SettingItem(String category, String key, String title, String summary, String defaultString)
		{
			this.category = category;
			this.key = key;
			this.title = title;
			this.summary = summary != null ? summary : "";
			this.type = Type.INT_STRING;
			this.defaultBool = false;
			this.defaultString = defaultString;
			this.optionLabels = null;
			this.optionValues = null;
			this.recreateOnChange = false;
			this.enabled = true;
		}
	}

	private SharedPreferences prefs;
	private LinearLayout llContainer;
	private EditText etSearch;
	private final List<SettingItem> catalog = new ArrayList<>();
	private String currentQuery = "";

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Settings.readFromPersistentStorage(this);
		Miscellaneous.setDisplayLanguage(this);
		OpsThemeHelper.syncAppCompatNightMode();
		OpsThemeHelper.applyTheme(this);
		setContentView(R.layout.activity_settings);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		prefs = PreferenceManager.getDefaultSharedPreferences(this);
		llContainer = findViewById(R.id.llSettingsContainer);
		etSearch = findViewById(R.id.etSettingsSearch);

		ImageButton bBack = findViewById(R.id.bSettingsBack);
		if (bBack != null) bBack.setOnClickListener(v -> finish());
		Button bAbout = findViewById(R.id.bSettingsOpenAbout);
		if (bAbout != null) bAbout.setOnClickListener(v -> startActivity(new Intent(this, ActivityAbout.class)));

		buildCatalog();

		etSearch.addTextChangedListener(new TextWatcher()
		{
			@Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
			@Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
			@Override public void afterTextChanged(Editable s)
			{
				currentQuery = s != null ? s.toString().trim().toLowerCase(Locale.US) : "";
				renderSettings();
			}
		});

		renderSettings();
	}

	@Override
	protected void onResume()
	{
		super.onResume();
		Miscellaneous.setDisplayLanguage(this);
	}

	private void buildCatalog()
	{
		catalog.clear();
		String catApp = getString(R.string.opsCatAppearance);
		catalog.add(new SettingItem(catApp, "uiTheme", getString(R.string.uiTheme), getString(R.string.uiThemeSummary),
				String.valueOf(Settings.default_uiTheme),
				getResources().getStringArray(R.array.uiThemeOptions),
				getResources().getStringArray(R.array.uiThemeOptionsValues), true));
		catalog.add(new SettingItem(catApp, "reduceMotionMode", getString(R.string.reduceMotionTitle), getString(R.string.reduceMotionSummary),
				String.valueOf(Settings.default_reduceMotionMode),
				getResources().getStringArray(R.array.reduceMotionOptions),
				getResources().getStringArray(R.array.reduceMotionOptionsValues), false));
		catalog.add(new SettingItem(catApp, "uiDensity", getString(R.string.uiDensityTitle), getString(R.string.uiDensitySummary),
				String.valueOf(Settings.default_uiDensity),
				getResources().getStringArray(R.array.uiDensityOptions),
				getResources().getStringArray(R.array.uiDensityOptionsValues), true));
		catalog.add(new SettingItem(catApp, "tabsPlacement", getString(R.string.tabsPlacement), getString(R.string.tabsPlacementSummary),
				String.valueOf(Settings.default_tabsPlacement),
				getResources().getStringArray(R.array.tabsPlacementOptions),
				new String[]{"0", "1"}, false));
		catalog.add(new SettingItem(catApp, "startScreen", getString(R.string.startScreen), getString(R.string.startScreenSummary),
				String.valueOf(Settings.default_startScreen),
				getResources().getStringArray(R.array.startScreenOptions),
				getResources().getStringArray(R.array.startScreenOptionsValues), false));
		catalog.add(new SettingItem(catApp, "displayLanguage", getString(R.string.displayLanguage), getString(R.string.displayLanguageSummary),
				Settings.default_displayLanguage,
				getResources().getStringArray(R.array.displayLanguageOptions),
				getResources().getStringArray(R.array.displayLanguageValues), true));

		String catAuto = getString(R.string.opsCatAutomation);
		catalog.add(new SettingItem(catAuto, "startServiceAtSystemBoot", getString(R.string.startAtSystemBoot), getString(R.string.onOff), Settings.default_startServiceAtSystemBoot));
		catalog.add(new SettingItem(catAuto, "startServiceAfterAppUpdate", getString(R.string.startServiceAfterAppUpdateShort), getString(R.string.startServiceAfterAppUpdate), Settings.default_startServiceAfterAppUpdate));
		catalog.add(new SettingItem(catAuto, "showIconWhenServiceIsRunning", getString(R.string.showIcon), getString(R.string.showIconWhenServiceIsRunning), Settings.default_showIconWhenServiceIsRunning));
		catalog.add(new SettingItem(catAuto, "executeRulesAndProfilesWithSingleClick", getString(R.string.executeRulesAndProfilesWithSingleClickTitle), "", Settings.default_executeRulesAndProfilesWithSingleClick));
		boolean isApk = BuildConfig.FLAVOR.equals(AutomationService.flavor_name_apk);
		catalog.add(new SettingItem(catAuto, "automaticUpdateCheck", getString(R.string.automaticUpdateCheck), getString(R.string.automaticUpdateCheckSummary), Settings.default_automaticUpdateCheck, isApk));
		catalog.add(new SettingItem(catAuto, "displayNewsOnMainScreen", getString(R.string.displayNewsOnMainScreen), getString(R.string.displayNewsOnMainScreenDescription), Settings.default_displayNewsOnMainScreen));
		catalog.add(new SettingItem(catAuto, "showToasts", getString(R.string.showToastsForEvents), getString(R.string.showToastsForEventsSummary), Settings.default_showToasts));

		String catLog = getString(R.string.opsCatLogging);
		catalog.add(new SettingItem(catLog, "logToConsole", getString(R.string.logToConsole), getString(R.string.onOff), Settings.default_logToConsole));
		catalog.add(new SettingItem(catLog, "writeLogFile", getString(R.string.writeLogFile), getString(R.string.onOff), Settings.default_writeLogFile));
		catalog.add(new SettingItem(catLog, "logLevel", getString(R.string.logLevelTitle), getString(R.string.logLevelSummary), String.valueOf(Settings.default_logLevel)));
		catalog.add(new SettingItem(catLog, "logFileMaxSize", getString(R.string.logFileMaxSizeTitle), getString(R.string.logFileMaxSizeSummary), String.valueOf(Settings.default_logFileMaxSize)));

		String catSound = getString(R.string.soundSettings);
		catalog.add(new SettingItem(catSound, "muteTextToSpeechDuringCalls", getString(R.string.muteTextToSpeechDuringCallsTitle), getString(R.string.muteTextToSpeechDuringCallsSummary), Settings.default_muteTextToSpeechDuringCalls));
		catalog.add(new SettingItem(catSound, "useTextToSpeechOnNormal", getString(R.string.useTextToSpeechOnNormalTitle), getString(R.string.useTextToSpeechOnNormalSummary), Settings.default_useTextToSpeechOnNormal));
		catalog.add(new SettingItem(catSound, "useTextToSpeechOnVibrate", getString(R.string.useTextToSpeechOnVibrateTitle), getString(R.string.useTextToSpeechOnVibrateSummary), Settings.default_useTextToSpeechOnVibrate));
		catalog.add(new SettingItem(catSound, "useTextToSpeechOnSilent", getString(R.string.useTextToSpeechOnSilentTitle), getString(R.string.useTextToSpeechOnSilentSummary), Settings.default_useTextToSpeechOnSilent));

		String catPos = getString(R.string.positioningSettings);
		catalog.add(new SettingItem(catPos, "useWifiForPositioning", getString(R.string.wifiState), getString(R.string.listenToWifiState), Settings.default_useWifiForPositioning));
		catalog.add(new SettingItem(catPos, "useAccelerometerForPositioning", getString(R.string.accelerometer), getString(R.string.listenToAccelerometerState), Settings.default_useAccelerometerForPositioning));
		catalog.add(new SettingItem(catPos, "rememberLastActivePoi", getString(R.string.rememberLastActivePoiTitle), getString(R.string.rememberLastActivePoiSummary), Settings.default_rememberLastActivePoi));
		catalog.add(new SettingItem(catPos, "privacyLocationing", getString(R.string.privacyLocationingTitle), getString(R.string.privacyLocationingSummary), Settings.default_privacyLocationing));
		catalog.add(new SettingItem(catPos, "MINIMUM_TIME_BETWEEN_UPDATE", getString(R.string.timeForUpdate), getString(R.string.minimumTimeForLocationUpdates), String.valueOf(Settings.default_minimumTimeBetweenUpdate)));
		catalog.add(new SettingItem(catPos, "MINIMUM_DISTANCE_CHANGE_FOR_GPS_UPDATE", getString(R.string.distanceForGpsUpdate), getString(R.string.minimumDistanceChangeForGpsLocationUpdates), String.valueOf(Settings.default_minimumDistanceChangeForGpsUpdate)));

		String catHttp = getString(R.string.settingsCategoryHttp);
		catalog.add(new SettingItem(catHttp, "httpAcceptAllCertificates", getString(R.string.httpAcceptAllCertificatesTitle), getString(R.string.httpAcceptAllCertificatesSummary), Settings.default_httpAcceptAllCertificates));
		catalog.add(new SettingItem(catHttp, "httpAttempts", getString(R.string.httpAttemptsTitle), getString(R.string.httpAttemptsSummary), String.valueOf(Settings.default_httpAttempts)));
		catalog.add(new SettingItem(catHttp, "httpAttemptsTimeout", getString(R.string.httpAttemptsTimeoutTitle), getString(R.string.httpAttemptsTimeoutSummary), String.valueOf(Settings.default_httpAttemptsTimeout)));
	}

	private void renderSettings()
	{
		llContainer.removeAllViews();
		String currentCat = "";
		LinearLayout currentCard = null;
		int matches = 0;

		for (final SettingItem item : catalog)
		{
			if (!matchesQuery(item)) continue;
			matches++;

			if (!item.category.equals(currentCat))
			{
				currentCat = item.category;
				TextView tvCat = new TextView(this);
				tvCat.setText(currentCat.toUpperCase(Locale.US));
				tvCat.setTextSize(12f);
				tvCat.setTypeface(null, Typeface.BOLD);
				tvCat.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsAccent, 0xFF22D3EE));
				LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
						LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
				cLp.topMargin = OpsThemeHelper.dp(this, 10);
				cLp.bottomMargin = OpsThemeHelper.dp(this, 6);
				llContainer.addView(tvCat, cLp);

				currentCard = new LinearLayout(this);
				currentCard.setOrientation(LinearLayout.VERTICAL);
				currentCard.setBackgroundResource(R.drawable.bg_ops_card);
				int pad = OpsThemeHelper.dp(this, 12);
				currentCard.setPadding(pad, pad, pad, pad);
				llContainer.addView(currentCard);
			}

			addSettingRow(currentCard, item);
		}

		if (matches == 0)
		{
			OpsEmptyStateView empty = new OpsEmptyStateView(this);
			empty.bind(R.drawable.ic_ops_search, getString(R.string.opsNoFilterMatchesTitle),
					getString(R.string.opsNoFilterMatchesBody), getString(R.string.opsResetFilters), v -> etSearch.setText(""));
			llContainer.addView(empty);
		}
	}

	private boolean matchesQuery(SettingItem item)
	{
		if (currentQuery.isEmpty()) return true;
		return item.title.toLowerCase(Locale.US).contains(currentQuery)
				|| item.summary.toLowerCase(Locale.US).contains(currentQuery)
				|| item.category.toLowerCase(Locale.US).contains(currentQuery)
				|| item.key.toLowerCase(Locale.US).contains(currentQuery);
	}

	private void addSettingRow(LinearLayout parent, final SettingItem item)
	{
		LinearLayout row = new LinearLayout(this);
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setMinimumHeight(OpsThemeHelper.dp(this, 48));
		int vPad = OpsThemeHelper.resolveDimenPx(this, R.attr.opsRowPaddingVertical, OpsThemeHelper.dp(this, 10));
		row.setPadding(0, vPad, 0, vPad);

		LinearLayout textCol = new LinearLayout(this);
		textCol.setOrientation(LinearLayout.VERTICAL);
		textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

		TextView tvTitle = new TextView(this);
		tvTitle.setText(item.title);
		tvTitle.setTextSize(14f);
		tvTitle.setTypeface(null, Typeface.BOLD);
		tvTitle.setTextColor(OpsThemeHelper.resolveColor(this,
				item.enabled ? R.attr.opsTextPrimary : R.attr.opsTextSecondary, 0xFFE6EDF3));
		textCol.addView(tvTitle);

		if (!item.summary.isEmpty())
		{
			TextView tvSum = new TextView(this);
			tvSum.setText(item.summary);
			tvSum.setTextSize(12f);
			tvSum.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsTextSecondary, 0xFF8B98A5));
			textCol.addView(tvSum);
		}
		row.addView(textCol);

		if (item.type == Type.BOOL)
		{
			final CheckBox cb = new CheckBox(this);
			cb.setChecked(prefs.getBoolean(item.key, item.defaultBool));
			cb.setEnabled(item.enabled);
			cb.setOnCheckedChangeListener((btn, checked) -> {
				prefs.edit().putBoolean(item.key, checked).apply();
				Settings.readFromPersistentStorage(ActivitySettings.this);
			});
			row.addView(cb);
			if (item.enabled) row.setOnClickListener(v -> cb.toggle());
		}
		else
		{
			final TextView tvVal = new TextView(this);
			tvVal.setTypeface(Typeface.MONOSPACE);
			tvVal.setTextSize(12f);
			tvVal.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsAccent, 0xFF22D3EE));
			tvVal.setText(resolveCurrentDisplayValue(item));
			LinearLayout.LayoutParams vLp = new LinearLayout.LayoutParams(
					LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
			vLp.leftMargin = OpsThemeHelper.dp(this, 8);
			row.addView(tvVal, vLp);

			if (item.enabled)
			{
				row.setClickable(true);
				row.setFocusable(true);
				row.setOnClickListener(v -> {
					if (item.type == Type.LIST)
						showListDialog(item, tvVal);
					else
						showNumberDialog(item, tvVal);
				});
			}
		}

		parent.addView(row);
	}

	private String resolveCurrentDisplayValue(SettingItem item)
	{
		String cur = prefs.getString(item.key, item.defaultString);
		if (item.type == Type.LIST && item.optionLabels != null && item.optionValues != null)
		{
			for (int i = 0; i < Math.min(item.optionLabels.length, item.optionValues.length); i++)
			{
				if (item.optionValues[i].equals(cur))
					return item.optionLabels[i];
			}
		}
		return cur != null ? cur : item.defaultString;
	}

	private void showListDialog(final SettingItem item, final TextView tvVal)
	{
		if (item.optionLabels == null || item.optionValues == null) return;
		new AlertDialog.Builder(this)
				.setTitle(item.title)
				.setItems(item.optionLabels, (dialog, which) -> {
					String val = item.optionValues[which];
					prefs.edit().putString(item.key, val).apply();
					Settings.readFromPersistentStorage(ActivitySettings.this);
					OpsThemeHelper.syncAppCompatNightMode();
					tvVal.setText(item.optionLabels[which]);
					if (item.recreateOnChange)
						recreate();
				})
				.show();
	}

	private void showNumberDialog(final SettingItem item, final TextView tvVal)
	{
		final EditText input = new EditText(this);
		input.setInputType(InputType.TYPE_CLASS_NUMBER);
		input.setText(prefs.getString(item.key, item.defaultString));
		new AlertDialog.Builder(this)
				.setTitle(item.title)
				.setView(input)
				.setPositiveButton(R.string.save, (d, w) -> {
					String val = input.getText().toString().trim();
					if (val.isEmpty()) val = item.defaultString;
					prefs.edit().putString(item.key, val).apply();
					Settings.readFromPersistentStorage(ActivitySettings.this);
					tvVal.setText(val);
				})
				.setNegativeButton(android.R.string.cancel, null)
				.show();
	}
}
