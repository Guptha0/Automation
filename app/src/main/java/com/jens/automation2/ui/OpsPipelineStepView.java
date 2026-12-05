// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;

import com.jens.automation2.R;

/**
 * Pipeline stage visualizer tile showing stage icon, label, state chip, and monospace latency.
 */
public class OpsPipelineStepView extends LinearLayout
{
	public enum StepState
	{
		SUCCESS,
		SKIPPED,
		FAILED,
		NA
	}

	private ImageView ivIcon;
	private TextView tvStageName;
	private OpsStatusChipView chipState;
	private TextView tvLatency;

	public OpsPipelineStepView(Context context)
	{
		super(context);
		init(context);
	}

	public OpsPipelineStepView(Context context, @Nullable AttributeSet attrs)
	{
		super(context, attrs);
		init(context);
	}

	public OpsPipelineStepView(Context context, @Nullable AttributeSet attrs, int defStyleAttr)
	{
		super(context, attrs, defStyleAttr);
		init(context);
	}

	private void init(Context context)
	{
		setOrientation(HORIZONTAL);
		setGravity(Gravity.CENTER_VERTICAL);
		setBackgroundResource(R.drawable.bg_ops_surface_raised);
		int hPad = OpsThemeHelper.dp(context, 10);
		int vPad = OpsThemeHelper.dp(context, 8);
		setPadding(hPad, vPad, hPad, vPad);

		ivIcon = new ImageView(context);
		LayoutParams iconLp = new LayoutParams(OpsThemeHelper.dp(context, 18), OpsThemeHelper.dp(context, 18));
		iconLp.rightMargin = OpsThemeHelper.dp(context, 8);
		ivIcon.setImageResource(R.drawable.ic_ops_info);
		ivIcon.setColorFilter(OpsThemeHelper.resolveColor(context, R.attr.opsTextSecondary, 0xFF8B98A5));
		addView(ivIcon, iconLp);

		tvStageName = new TextView(context);
		tvStageName.setTextSize(13f);
		tvStageName.setTextColor(OpsThemeHelper.resolveColor(context, R.attr.opsTextPrimary, 0xFFE6EDF3));
		LayoutParams nameLp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
		addView(tvStageName, nameLp);

		tvLatency = new TextView(context);
		tvLatency.setTextSize(12f);
		tvLatency.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
		tvLatency.setTextColor(OpsThemeHelper.resolveColor(context, R.attr.opsTextSecondary, 0xFF8B98A5));
		LayoutParams latLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
		latLp.rightMargin = OpsThemeHelper.dp(context, 8);
		addView(tvLatency, latLp);

		chipState = new OpsStatusChipView(context);
		addView(chipState);
	}

	public void bind(@DrawableRes int iconRes, String stageName, StepState state, long latencyMs)
	{
		Context ctx = getContext();
		if (iconRes != 0)
			ivIcon.setImageResource(iconRes);
		tvStageName.setText(stageName);
		tvLatency.setText(latencyMs >= 0 ? (latencyMs + "ms") : "n/a");

		int iconTint;
		switch (state)
		{
			case SUCCESS:
				iconTint = OpsThemeHelper.resolveColor(ctx, R.attr.opsSuccess, 0xFF3FB950);
				chipState.setStatus("OK", OpsStatusChipView.Tone.SUCCESS, R.drawable.ic_ops_check, false);
				break;
			case SKIPPED:
				iconTint = OpsThemeHelper.resolveColor(ctx, R.attr.opsWarning, 0xFFD29922);
				chipState.setStatus("SKIP", OpsStatusChipView.Tone.WARNING, R.drawable.ic_ops_info, false);
				break;
			case FAILED:
				iconTint = OpsThemeHelper.resolveColor(ctx, R.attr.opsDanger, 0xFFF85149);
				chipState.setStatus("FAIL", OpsStatusChipView.Tone.DANGER, R.drawable.ic_ops_warning, false);
				break;
			case NA:
			default:
				iconTint = OpsThemeHelper.resolveColor(ctx, R.attr.opsTextSecondary, 0xFF8B98A5);
				chipState.setStatus("N/A", OpsStatusChipView.Tone.NEUTRAL, 0, false);
				break;
		}
		ivIcon.setColorFilter(iconTint);
		setContentDescription(stageName + ": " + state.name() + ", " + tvLatency.getText());
	}
}
