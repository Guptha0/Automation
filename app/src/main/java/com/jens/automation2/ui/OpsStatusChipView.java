// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;

import com.jens.automation2.R;

/**
 * Accessible status pill combining color, pulsing/static dot, icon, and text label
 * (ONLINE / OFFLINE / DEGRADED / OFF / PANIC).
 */
public class OpsStatusChipView extends LinearLayout
{
	public enum Tone
	{
		SUCCESS,
		WARNING,
		DANGER,
		INFO,
		NEUTRAL
	}

	private OpsPulseDotView dotView;
	private ImageView iconView;
	private TextView labelView;

	public OpsStatusChipView(Context context)
	{
		super(context);
		init(context);
	}

	public OpsStatusChipView(Context context, @Nullable AttributeSet attrs)
	{
		super(context, attrs);
		init(context);
	}

	public OpsStatusChipView(Context context, @Nullable AttributeSet attrs, int defStyleAttr)
	{
		super(context, attrs, defStyleAttr);
		init(context);
	}

	private void init(Context context)
	{
		setOrientation(HORIZONTAL);
		setGravity(Gravity.CENTER_VERTICAL);
		int hPad = OpsThemeHelper.dp(context, 10);
		int vPad = OpsThemeHelper.dp(context, 5);
		setPadding(hPad, vPad, hPad, vPad);

		dotView = new OpsPulseDotView(context);
		LayoutParams dotLp = new LayoutParams(OpsThemeHelper.dp(context, 10), OpsThemeHelper.dp(context, 10));
		dotLp.rightMargin = OpsThemeHelper.dp(context, 6);
		addView(dotView, dotLp);

		iconView = new ImageView(context);
		LayoutParams iconLp = new LayoutParams(OpsThemeHelper.dp(context, 14), OpsThemeHelper.dp(context, 14));
		iconLp.rightMargin = OpsThemeHelper.dp(context, 5);
		iconView.setVisibility(GONE);
		addView(iconView, iconLp);

		labelView = new TextView(context);
		labelView.setTextSize(12f);
		labelView.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
		labelView.setMaxLines(1);
		addView(labelView);

		setStatus("UNKNOWN", Tone.NEUTRAL, 0, false);
	}

	public void setStatus(String label, Tone tone)
	{
		setStatus(label, tone, 0, false);
	}

	public void setStatus(String label, Tone tone, @DrawableRes int iconRes, boolean pulse)
	{
		Context ctx = getContext();
		int fg;
		int bg;
		switch (tone)
		{
			case SUCCESS:
				fg = OpsThemeHelper.resolveColor(ctx, R.attr.opsSuccess, 0xFF3FB950);
				bg = OpsThemeHelper.resolveColor(ctx, R.attr.opsSuccessBg, 0x1A3FB950);
				break;
			case WARNING:
				fg = OpsThemeHelper.resolveColor(ctx, R.attr.opsWarning, 0xFFD29922);
				bg = OpsThemeHelper.resolveColor(ctx, R.attr.opsWarningBg, 0x1AD29922);
				break;
			case DANGER:
				fg = OpsThemeHelper.resolveColor(ctx, R.attr.opsDanger, 0xFFF85149);
				bg = OpsThemeHelper.resolveColor(ctx, R.attr.opsDangerBg, 0x1EF85149);
				break;
			case INFO:
				fg = OpsThemeHelper.resolveColor(ctx, R.attr.opsInfo, 0xFF58A6FF);
				bg = OpsThemeHelper.resolveColor(ctx, R.attr.opsInfoBg, 0x1A58A6FF);
				break;
			case NEUTRAL:
			default:
				fg = OpsThemeHelper.resolveColor(ctx, R.attr.opsTextSecondary, 0xFF8B98A5);
				bg = OpsThemeHelper.resolveColor(ctx, R.attr.opsSurfaceRaised, 0xFF172029);
				break;
		}

		GradientDrawable gd = new GradientDrawable();
		gd.setShape(GradientDrawable.RECTANGLE);
		gd.setCornerRadius(OpsThemeHelper.dp(ctx, 999));
		gd.setColor(bg);
		gd.setStroke(OpsThemeHelper.dp(ctx, 1), fg);
		setBackground(gd);

		dotView.setDotColor(fg);
		dotView.setPulsing(pulse);

		if (iconRes != 0)
		{
			iconView.setVisibility(VISIBLE);
			iconView.setImageResource(iconRes);
			iconView.setColorFilter(fg);
		}
		else
		{
			iconView.setVisibility(GONE);
		}

		labelView.setText(label != null ? label : "");
		labelView.setTextColor(fg);
		setContentDescription(label);
	}
}
