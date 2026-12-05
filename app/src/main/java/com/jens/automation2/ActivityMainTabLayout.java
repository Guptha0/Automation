package com.jens.automation2;

import android.annotation.SuppressLint;
import android.app.TabActivity;
import android.content.Intent;
import android.nfc.NfcAdapter;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.TabHost;
import android.widget.TabHost.TabSpec;
import android.widget.TabWidget;
import android.widget.TextView;

import com.jens.automation2.receivers.NfcReceiver;
import com.jens.automation2.ui.OpsThemeHelper;

@SuppressLint("NewApi")
public class ActivityMainTabLayout extends TabActivity
{
	private int appliedTheme = -1;
	private int appliedDensity = -1;
	private int appliedPlacement = -1;

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Settings.readFromPersistentStorage(ActivityMainTabLayout.this);
		OpsThemeHelper.syncAppCompatNightMode();
		Miscellaneous.setDisplayLanguage(this);
		Miscellaneous.setUiTheme(this);

		appliedTheme = Settings.uiTheme;
		appliedDensity = Settings.uiDensity;
		appliedPlacement = Settings.tabsPlacement;

		if (Settings.tabsPlacement == 0)
			setContentView(R.layout.main_tab_layout_tabs_at_top);
		else
			setContentView(R.layout.main_tab_layout_tabs_at_bottom);

		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		TabHost tabHost = getTabHost();

		addOpsTab(tabHost, "overview", getString(R.string.overview), R.drawable.ic_ops_dashboard, new Intent(this, ActivityMainScreen.class));
		addOpsTab(tabHost, "pois", getString(R.string.pois), R.drawable.ic_ops_location, new Intent(this, ActivityMainPoi.class));
		addOpsTab(tabHost, "rules", getString(R.string.rules), R.drawable.ic_ops_rules, new Intent(this, ActivityMainRules.class));
		addOpsTab(tabHost, "profiles", getString(R.string.profiles), R.drawable.ic_ops_profiles, new Intent(this, ActivityMainProfiles.class));
		addOpsTab(tabHost, "screening_log", getString(R.string.screeningLogTab), R.drawable.ic_ops_terminal, new Intent(this, ActivityCallScreeningLog.class));
		addOpsTab(tabHost, "more", getString(R.string.opsNavMore), R.drawable.ic_ops_more, new Intent(this, ActivityControlCenter.class));

		tabHost.setOnTabChangedListener(tabId -> updateTabStyles(tabHost));

		int startIdx = Math.max(0, Math.min(tabHost.getTabWidget().getTabCount() - 1, Settings.startScreen));
		tabHost.setCurrentTab(startIdx);
		updateTabStyles(tabHost);
	}

	private void addOpsTab(TabHost tabHost, String tag, String label, int iconRes, Intent intent)
	{
		View tabView = LayoutInflater.from(this).inflate(R.layout.view_ops_tab_item, tabHost.getTabWidget(), false);
		ImageView iv = tabView.findViewById(R.id.ivOpsTabIcon);
		TextView tv = tabView.findViewById(R.id.tvOpsTabLabel);
		iv.setImageResource(iconRes);
		tv.setText(label);
		tabView.setContentDescription(label);

		TabSpec spec = tabHost.newTabSpec(tag);
		spec.setIndicator(tabView);
		spec.setContent(intent);
		tabHost.addTab(spec);
	}

	private void updateTabStyles(TabHost tabHost)
	{
		TabWidget widget = tabHost.getTabWidget();
		int current = tabHost.getCurrentTab();
		int accent = OpsThemeHelper.resolveColor(this, R.attr.opsAccent, 0xFF22D3EE);
		int inactive = OpsThemeHelper.resolveColor(this, R.attr.opsTextSecondary, 0xFF8B98A5);
		boolean topPlacement = (Settings.tabsPlacement == 0);

		for (int i = 0; i < widget.getChildCount(); i++)
		{
			View child = widget.getChildTabViewAt(i);
			if (child == null) continue;
			boolean active = (i == current);
			View indicator = child.findViewById(R.id.vOpsTabIndicator);
			ImageView iv = child.findViewById(R.id.ivOpsTabIcon);
			TextView tv = child.findViewById(R.id.tvOpsTabLabel);
			if (indicator != null)
			{
				indicator.setVisibility(active ? View.VISIBLE : View.INVISIBLE);
				indicator.setBackgroundColor(accent);
			}
			int color = active ? accent : inactive;
			if (iv != null) iv.setColorFilter(color);
			if (tv != null)
			{
				tv.setTextColor(color);
				tv.setTypeface(null, active ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
			}
			child.setSelected(active);
		}
	}

	public void switchToTabIndex(int index)
	{
		TabHost tabHost = getTabHost();
		if (tabHost != null && index >= 0 && index < tabHost.getTabWidget().getTabCount())
			tabHost.setCurrentTab(index);
	}

	@Override
	protected void onResume()
	{
		super.onResume();
		Settings.readFromPersistentStorage(this);
		if (appliedTheme != Settings.uiTheme || appliedDensity != Settings.uiDensity || appliedPlacement != Settings.tabsPlacement)
		{
			recreate();
			return;
		}
		Miscellaneous.setDisplayLanguage(this);
		if (!(getIntent().getAction() == null || getIntent().getAction().isEmpty())
				&& getIntent().getAction().equals(NfcAdapter.ACTION_NDEF_DISCOVERED))
		{
			NfcReceiver.checkIntentForNFC(this, getIntent());
			moveTaskToBack(true);
		}
	}

	@Override
	protected void onNewIntent(Intent intent)
	{
		NfcReceiver.checkIntentForNFC(this, intent);
	}
}
