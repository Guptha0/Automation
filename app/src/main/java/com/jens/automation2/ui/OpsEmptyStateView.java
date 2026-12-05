// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;

import com.jens.automation2.R;

/**
 * Centered empty-state panel with icon, concise title, explanatory copy, and optional CTA button.
 */
public class OpsEmptyStateView extends LinearLayout
{
	private ImageView ivIcon;
	private TextView tvTitle;
	private TextView tvSubtitle;
	private Button bAction;

	public OpsEmptyStateView(Context context)
	{
		super(context);
		init(context);
	}

	public OpsEmptyStateView(Context context, @Nullable AttributeSet attrs)
	{
		super(context, attrs);
		init(context);
	}

	public OpsEmptyStateView(Context context, @Nullable AttributeSet attrs, int defStyleAttr)
	{
		super(context, attrs, defStyleAttr);
		init(context);
	}

	private void init(Context context)
	{
		setOrientation(VERTICAL);
		setGravity(Gravity.CENTER);
		setBackgroundResource(R.drawable.bg_ops_card);
		int pad = OpsThemeHelper.dp(context, 24);
		setPadding(pad, pad, pad, pad);

		ivIcon = new ImageView(context);
		ivIcon.setColorFilter(OpsThemeHelper.resolveColor(context, R.attr.opsTextSecondary, 0xFF8B98A5));
		addView(ivIcon, new LayoutParams(OpsThemeHelper.dp(context, 36), OpsThemeHelper.dp(context, 36)));

		tvTitle = new TextView(context);
		tvTitle.setTextSize(16f);
		tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
		tvTitle.setGravity(Gravity.CENTER);
		tvTitle.setTextColor(OpsThemeHelper.resolveColor(context, R.attr.opsTextPrimary, 0xFFE6EDF3));
		LayoutParams titleLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
		titleLp.topMargin = OpsThemeHelper.dp(context, 12);
		addView(tvTitle, titleLp);

		tvSubtitle = new TextView(context);
		tvSubtitle.setTextSize(13f);
		tvSubtitle.setGravity(Gravity.CENTER);
		tvSubtitle.setTextColor(OpsThemeHelper.resolveColor(context, R.attr.opsTextSecondary, 0xFF8B98A5));
		LayoutParams subLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
		subLp.topMargin = OpsThemeHelper.dp(context, 6);
		addView(tvSubtitle, subLp);

		bAction = new Button(context);
		bAction.setMinHeight(OpsThemeHelper.dp(context, 48));
		bAction.setAllCaps(false);
		bAction.setVisibility(GONE);
		LayoutParams btnLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
		btnLp.topMargin = OpsThemeHelper.dp(context, 14);
		addView(bAction, btnLp);
	}

	public void bind(@DrawableRes int iconRes, String title, String subtitle, @Nullable String ctaLabel, @Nullable View.OnClickListener listener)
	{
		Context ctx = getContext();
		if (iconRes != 0)
			ivIcon.setImageResource(iconRes);
		tvTitle.setText(title != null ? title : "");
		tvSubtitle.setText(subtitle != null ? subtitle : "");

		if (ctaLabel != null && !ctaLabel.isEmpty() && listener != null)
		{
			bAction.setVisibility(VISIBLE);
			bAction.setText(ctaLabel);
			int accent = OpsThemeHelper.resolveColor(ctx, R.attr.opsAccent, 0xFF22D3EE);
			int onAccent = OpsThemeHelper.resolveColor(ctx, R.attr.opsOnAccent, 0xFF06121A);
			GradientDrawable bg = new GradientDrawable();
			bg.setShape(GradientDrawable.RECTANGLE);
			bg.setCornerRadius(OpsThemeHelper.dp(ctx, 8));
			bg.setColor(accent);
			bAction.setBackground(bg);
			bAction.setTextColor(onAccent);
			bAction.setOnClickListener(listener);
		}
		else
		{
			bAction.setVisibility(GONE);
			bAction.setOnClickListener(null);
		}
	}
}
