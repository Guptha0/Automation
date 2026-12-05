// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;

import com.jens.automation2.R;

/**
 * Custom Canvas circular Security Posture score ring (0-100) with centered monospace score.
 */
public class OpsScoreRingView extends View
{
	private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final RectF arcBounds = new RectF();

	private int score = 0;
	private float animatedScore = 0f;
	private int ringColor;

	public OpsScoreRingView(Context context)
	{
		super(context);
		init(context);
	}

	public OpsScoreRingView(Context context, @Nullable AttributeSet attrs)
	{
		super(context, attrs);
		init(context);
	}

	public OpsScoreRingView(Context context, @Nullable AttributeSet attrs, int defStyleAttr)
	{
		super(context, attrs, defStyleAttr);
		init(context);
	}

	private void init(Context context)
	{
		float stroke = OpsThemeHelper.dp(context, 10);
		trackPaint.setStyle(Paint.Style.STROKE);
		trackPaint.setStrokeWidth(stroke);
		trackPaint.setColor(OpsThemeHelper.resolveColor(context, R.attr.opsBorder, 0xFF1F2A36));

		ringColor = OpsThemeHelper.resolveColor(context, R.attr.opsSuccess, 0xFF3FB950);
		progressPaint.setStyle(Paint.Style.STROKE);
		progressPaint.setStrokeWidth(stroke);
		progressPaint.setStrokeCap(Paint.Cap.ROUND);
		progressPaint.setColor(ringColor);

		textPaint.setTypeface(Typeface.MONOSPACE);
		textPaint.setFakeBoldText(true);
		textPaint.setTextAlign(Paint.Align.CENTER);
		textPaint.setColor(OpsThemeHelper.resolveColor(context, R.attr.opsTextPrimary, 0xFFE6EDF3));
		textPaint.setTextSize(OpsThemeHelper.dp(context, 28));

		subPaint.setTypeface(Typeface.MONOSPACE);
		subPaint.setTextAlign(Paint.Align.CENTER);
		subPaint.setColor(OpsThemeHelper.resolveColor(context, R.attr.opsTextSecondary, 0xFF8B98A5));
		subPaint.setTextSize(OpsThemeHelper.dp(context, 11));
	}

	public void setScore(int newScore)
	{
		this.score = Math.max(0, Math.min(100, newScore));
		Context ctx = getContext();
		if (score >= 85)
			ringColor = OpsThemeHelper.resolveColor(ctx, R.attr.opsSuccess, 0xFF3FB950);
		else if (score >= 60)
			ringColor = OpsThemeHelper.resolveColor(ctx, R.attr.opsWarning, 0xFFD29922);
		else
			ringColor = OpsThemeHelper.resolveColor(ctx, R.attr.opsDanger, 0xFFF85149);
		progressPaint.setColor(ringColor);
		setContentDescription("Security Posture score: " + this.score + " out of 100");

		if (OpsMotionHelper.shouldReduceMotion(ctx))
		{
			animatedScore = this.score;
			invalidate();
			return;
		}
		ValueAnimator anim = ValueAnimator.ofFloat(0f, this.score);
		anim.setDuration(240L);
		anim.setInterpolator(new DecelerateInterpolator());
		anim.addUpdateListener(a -> {
			animatedScore = (float) a.getAnimatedValue();
			invalidate();
		});
		anim.start();
	}

	@Override
	protected void onDraw(Canvas canvas)
	{
		super.onDraw(canvas);
		float w = getWidth();
		float h = getHeight();
		if (w <= 0 || h <= 0) return;

		float pad = trackPaint.getStrokeWidth() * 0.65f + OpsThemeHelper.dp(getContext(), 2);
		float size = Math.min(w, h) - pad * 2f;
		float left = (w - size) * 0.5f;
		float top = (h - size) * 0.5f;
		arcBounds.set(left, top, left + size, top + size);

		canvas.drawArc(arcBounds, -90f, 360f, false, trackPaint);
		float sweep = (animatedScore / 100f) * 360f;
		if (sweep > 0f)
			canvas.drawArc(arcBounds, -90f, sweep, false, progressPaint);

		float cx = w * 0.5f;
		float cy = h * 0.5f;
		canvas.drawText(String.valueOf(Math.round(animatedScore)), cx, cy + OpsThemeHelper.dp(getContext(), 6), textPaint);
		canvas.drawText("/ 100", cx, cy + OpsThemeHelper.dp(getContext(), 24), subPaint);
	}
}
