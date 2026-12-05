// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.jens.automation2.R;

/**
 * Inline Info / Warn / Danger / Success banner with leading icon, message, and optional action button.
 */
public class OpsBannerView extends LinearLayout
{
	public enum Severity
	{
		INFO,
		WARNING,
		DANGER,
		SUCCESS
	}

	private ImageView ivIcon;
	private TextView tvMessage;
	private Button bAction;

	public OpsBannerView(Context context)
	{
		super(context);
		init(context);
	}

	public OpsBannerView(Context context, @Nullable AttributeSet attrs)
	{
		super(context, attrs);
		init(context);
	}

	public OpsBannerView(Context context, @Nullable AttributeSet attrs, int defStyleAttr)
	{
		super(context, attrs, defStyleAttr);
		init(context);
	}

	private void init(Context context)
	{
		setOrientation(HORIZONTAL);
		setGravity(Gravity.CENTER_VERTICAL);
		int pad = OpsThemeHelper.dp(context, 12);
		setPadding(pad, pad, pad, pad);

		ivIcon = new ImageView(context);
		LayoutParams iconLp = new LayoutParams(OpsThemeHelper.dp(context, 20), OpsThemeHelper.dp(context, 20));
		iconLp.rightMargin = OpsThemeHelper.dp(context, 10);
		addView(ivIcon, iconLp);

		tvMessage = new TextView(context);
		tvMessage.setTextSize(13f);
		tvMessage.setTextColor(OpsThemeHelper.resolveColor(context, R.attr.opsTextPrimary, 0xFFE6EDF3));
		LayoutParams msgLp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
		addView(tvMessage, msgLp);

		bAction = new Button(context);
		bAction.setMinHeight(OpsThemeHelper.dp(context, 40));
		bAction.setTextSize(12f);
		bAction.setAllCaps(false);
		bAction.setVisibility(GONE);
		LayoutParams btnLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
		btnLp.leftMargin = OpsThemeHelper.dp(context, 8);
		addView(bAction, btnLp);

		bind(Severity.INFO, "", null, null);
	}

	public void bind(Severity severity, String message, @Nullable String actionLabel, @Nullable View.OnClickListener actionListener)
	{
		Context ctx = getContext();
		int fg;
		int bg;
		int iconRes;
		switch (severity)
		{
			case SUCCESS:
				fg = OpsThemeHelper.resolveColor(ctx, R.attr.opsSuccess, 0xFF3FB950);
				bg = OpsThemeHelper.resolveColor(ctx, R.attr.opsSuccessBg, 0x1A3FB950);
				iconRes = R.drawable.ic_ops_check;
				break;
			case WARNING:
				fg = OpsThemeHelper.resolveColor(ctx, R.attr.opsWarning, 0xFFD29922);
				bg = OpsThemeHelper.resolveColor(ctx, R.attr.opsWarningBg, 0x1AD29922);
				iconRes = R.drawable.ic_ops_warning;
				break;
			case DANGER:
				fg = OpsThemeHelper.resolveColor(ctx, R.attr.opsDanger, 0xFFF85149);
				bg = OpsThemeHelper.resolveColor(ctx, R.attr.opsDangerBg, 0x1EF85149);
				iconRes = R.drawable.ic_ops_error;
				break;
			case INFO:
			default:
				fg = OpsThemeHelper.resolveColor(ctx, R.attr.opsInfo, 0xFF58A6FF);
				bg = OpsThemeHelper.resolveColor(ctx, R.attr.opsInfoBg, 0x1A58A6FF);
				iconRes = R.drawable.ic_ops_info;
				break;
		}

		GradientDrawable gd = new GradientDrawable();
		gd.setShape(GradientDrawable.RECTANGLE);
		gd.setCornerRadius(OpsThemeHelper.dp(ctx, 12));
		gd.setColor(bg);
		gd.setStroke(OpsThemeHelper.dp(ctx, 1), fg);
		setBackground(gd);

		ivIcon.setImageResource(iconRes);
		ivIcon.setColorFilter(fg);
		tvMessage.setText(message != null ? message : "");

		if (actionLabel != null && !actionLabel.isEmpty() && actionListener != null)
		{
			bAction.setVisibility(VISIBLE);
			bAction.setText(actionLabel);
			bAction.setTextColor(fg);
			GradientDrawable btnBg = new GradientDrawable();
			btnBg.setShape(GradientDrawable.RECTANGLE);
			btnBg.setCornerRadius(OpsThemeHelper.dp(ctx, 8));
			btnBg.setStroke(OpsThemeHelper.dp(ctx, 1), fg);
			btnBg.setColor(OpsThemeHelper.resolveColor(ctx, R.attr.opsSurface, 0xFF111820));
			bAction.setBackground(btnBg);
			bAction.setOnClickListener(actionListener);
		}
		else
		{
			bAction.setVisibility(GONE);
			bAction.setOnClickListener(null);
		}
	}
}
