// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.util.TypedValue;

import androidx.appcompat.app.AppCompatDelegate;

import com.jens.automation2.R;
import com.jens.automation2.Settings;

/**
 * Resolves Ops Console theme tokens, theme mode (Light / Dark / Follow System),
 * and density overlay (Comfortable / Compact).
 */
public final class OpsThemeHelper
{
	public static final int THEME_LIGHT = 0;
	public static final int THEME_DARK = 1;
	public static final int THEME_SYSTEM = 2;

	public static final int DENSITY_COMFORTABLE = 0;
	public static final int DENSITY_COMPACT = 1;

	private OpsThemeHelper() {}

	public static void applyTheme(Context context)
	{
		if (context == null) return;
		switch (Settings.uiTheme)
		{
			case THEME_LIGHT:
				context.setTheme(R.style.Theme_Ops_Light);
				break;
			case THEME_SYSTEM:
				if (isSystemDark(context))
					context.setTheme(R.style.Theme_Ops_Dark);
				else
					context.setTheme(R.style.Theme_Ops_Light);
				break;
			case THEME_DARK:
			default:
				context.setTheme(R.style.Theme_Ops_Dark);
				break;
		}
		if (Settings.uiDensity == DENSITY_COMPACT && context.getTheme() != null)
			context.getTheme().applyStyle(R.style.ThemeOverlay_Ops_Compact, true);
	}

	public static void syncAppCompatNightMode()
	{
		switch (Settings.uiTheme)
		{
			case THEME_LIGHT:
				AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
				break;
			case THEME_SYSTEM:
				AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
				break;
			case THEME_DARK:
			default:
				AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
				break;
		}
	}

	public static boolean isSystemDark(Context context)
	{
		if (context == null) return true;
		int mode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
		return mode == Configuration.UI_MODE_NIGHT_YES;
	}

	public static boolean isLightThemeActive(Context context)
	{
		if (context == null || context.getTheme() == null)
			return false;
		TypedValue tv = new TypedValue();
		if (context.getTheme().resolveAttribute(R.attr.opsIsLightTheme, tv, true))
			return tv.data != 0;
		return Settings.uiTheme == THEME_LIGHT || (Settings.uiTheme == THEME_SYSTEM && !isSystemDark(context));
	}

	public static int resolveColor(Context context, int attrId, int fallbackColor)
	{
		if (context == null || context.getTheme() == null)
			return fallbackColor;
		TypedArray a = context.getTheme().obtainStyledAttributes(new int[]{attrId});
		try
		{
			return a.getColor(0, fallbackColor);
		}
		finally
		{
			a.recycle();
		}
	}

	public static int resolveDimenPx(Context context, int attrId, int fallbackPx)
	{
		if (context == null || context.getTheme() == null)
			return fallbackPx;
		TypedArray a = context.getTheme().obtainStyledAttributes(new int[]{attrId});
		try
		{
			return a.getDimensionPixelSize(0, fallbackPx);
		}
		finally
		{
			a.recycle();
		}
	}

	public static int dp(Context context, float dp)
	{
		if (context == null) return Math.round(dp);
		return Math.round(TypedValue.applyDimension(
				TypedValue.COMPLEX_UNIT_DIP,
				dp,
				context.getResources().getDisplayMetrics()
		));
	}
}
