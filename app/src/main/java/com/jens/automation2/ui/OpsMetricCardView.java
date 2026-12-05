// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.jens.automation2.R;

/**
 * High-density telemetry KPI tile: sans label, monospace numeric value, delta caption, and 7-day sparkline.
 */
public class OpsMetricCardView extends LinearLayout
{
	private TextView tvLabel;
	private TextView tvValue;
	private TextView tvDelta;
	private OpsSparklineView sparklineView;

	public OpsMetricCardView(Context context)
	{
		super(context);
		init(context);
	}

	public OpsMetricCardView(Context context, @Nullable AttributeSet attrs)
	{
		super(context, attrs);
		init(context);
	}

	public OpsMetricCardView(Context context, @Nullable AttributeSet attrs, int defStyleAttr)
	{
		super(context, attrs, defStyleAttr);
		init(context);
	}

	private void init(Context context)
	{
		setOrientation(VERTICAL);
		setBackgroundResource(R.drawable.bg_ops_card);
		int pad = OpsThemeHelper.dp(context, 12);
		setPadding(pad, pad, pad, pad);

		tvLabel = new TextView(context);
		tvLabel.setTextSize(12f);
		tvLabel.setTextColor(OpsThemeHelper.resolveColor(context, R.attr.opsTextSecondary, 0xFF8B98A5));
		tvLabel.setMaxLines(1);
		addView(tvLabel);

		tvValue = new TextView(context);
		tvValue.setTextSize(22f);
		tvValue.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
		tvValue.setTextColor(OpsThemeHelper.resolveColor(context, R.attr.opsTextPrimary, 0xFFE6EDF3));
		LayoutParams valLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
		valLp.topMargin = OpsThemeHelper.dp(context, 4);
		addView(tvValue, valLp);

		tvDelta = new TextView(context);
		tvDelta.setTextSize(11f);
		tvDelta.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
		tvDelta.setTextColor(OpsThemeHelper.resolveColor(context, R.attr.opsTextSecondary, 0xFF8B98A5));
		tvDelta.setMaxLines(1);
		LayoutParams deltaLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
		deltaLp.topMargin = OpsThemeHelper.dp(context, 2);
		addView(tvDelta, deltaLp);

		sparklineView = new OpsSparklineView(context);
		LayoutParams sparkLp = new LayoutParams(LayoutParams.MATCH_PARENT, OpsThemeHelper.dp(context, 28));
		sparkLp.topMargin = OpsThemeHelper.dp(context, 8);
		addView(sparklineView, sparkLp);
	}

	public void bind(String label, int numericValue, String unitSuffix, String deltaText, int[] spark7d, int accentColor)
	{
		tvLabel.setText(label);
		tvDelta.setText(deltaText != null ? deltaText : "");
		tvDelta.setTextColor(accentColor);
		sparklineView.setSparklineColor(accentColor);
		sparklineView.setData(spark7d);
		OpsMotionHelper.animateCountUp(tvValue, numericValue, unitSuffix);
		setContentDescription(label + ": " + numericValue + (unitSuffix != null ? unitSuffix : "") + ". " + (deltaText != null ? deltaText : ""));
	}
}
