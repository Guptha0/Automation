// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.jens.automation2.R;

/**
 * Lightweight 12dp Canvas live telemetry dot with gentle halo pulse.
 * Automatically stops pulsing when reduce-motion is enabled.
 */
public class OpsPulseDotView extends View
{
	private final Paint corePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private int dotColor;
	private boolean pulsing = false;
	private float pulseFraction = 0.5f;
	private ValueAnimator animator;

	public OpsPulseDotView(Context context)
	{
		super(context);
		init(context);
	}

	public OpsPulseDotView(Context context, @Nullable AttributeSet attrs)
	{
		super(context, attrs);
		init(context);
	}

	public OpsPulseDotView(Context context, @Nullable AttributeSet attrs, int defStyleAttr)
	{
		super(context, attrs, defStyleAttr);
		init(context);
	}

	private void init(Context context)
	{
		dotColor = OpsThemeHelper.resolveColor(context, R.attr.opsSuccess, 0xFF3FB950);
		corePaint.setStyle(Paint.Style.FILL);
		haloPaint.setStyle(Paint.Style.FILL);
		updatePaints();
	}

	public void setDotColor(int color)
	{
		this.dotColor = color;
		updatePaints();
		invalidate();
	}

	public void setPulsing(boolean pulsing)
	{
		this.pulsing = pulsing;
		if (pulsing && !OpsMotionHelper.shouldReduceMotion(getContext()) && isAttachedToWindow())
			startPulse();
		else
			stopPulse();
		invalidate();
	}

	private void updatePaints()
	{
		corePaint.setColor(dotColor);
		int r = Color.red(dotColor);
		int g = Color.green(dotColor);
		int b = Color.blue(dotColor);
		int alpha = pulsing ? Math.round((1f - pulseFraction) * 90f) : 0;
		haloPaint.setColor(Color.argb(Math.max(0, Math.min(255, alpha)), r, g, b));
	}

	private void startPulse()
	{
		if (animator != null && animator.isRunning())
			return;
		animator = ValueAnimator.ofFloat(0f, 1f);
		animator.setDuration(1400L);
		animator.setRepeatCount(ValueAnimator.INFINITE);
		animator.setRepeatMode(ValueAnimator.RESTART);
		animator.addUpdateListener(anim -> {
			pulseFraction = (float) anim.getAnimatedValue();
			updatePaints();
			invalidate();
		});
		animator.start();
	}

	private void stopPulse()
	{
		if (animator != null)
		{
			animator.cancel();
			animator = null;
		}
		pulseFraction = 0.5f;
		updatePaints();
	}

	@Override
	protected void onAttachedToWindow()
	{
		super.onAttachedToWindow();
		if (pulsing && !OpsMotionHelper.shouldReduceMotion(getContext()))
			startPulse();
	}

	@Override
	protected void onDetachedFromWindow()
	{
		stopPulse();
		super.onDetachedFromWindow();
	}

	@Override
	protected void onDraw(Canvas canvas)
	{
		super.onDraw(canvas);
		float cx = getWidth() * 0.5f;
		float cy = getHeight() * 0.5f;
		float maxRadius = Math.min(cx, cy);
		float coreRadius = maxRadius * 0.52f;
		if (pulsing && !OpsMotionHelper.shouldReduceMotion(getContext()))
		{
			float haloRadius = coreRadius + (maxRadius - coreRadius) * pulseFraction;
			canvas.drawCircle(cx, cy, haloRadius, haloPaint);
		}
		canvas.drawCircle(cx, cy, coreRadius, corePaint);
	}
}
