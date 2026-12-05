// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.jens.automation2.R;

/**
 * Lightweight Canvas skeleton shimmer placeholder respecting reduce-motion preferences.
 */
public class OpsSkeletonView extends View
{
	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final RectF rect = new RectF();
	private int baseColor;
	private int highlightColor;
	private float sweepFraction = 0f;
	private float cornerRadiusPx;
	private ValueAnimator animator;

	public OpsSkeletonView(Context context)
	{
		super(context);
		init(context);
	}

	public OpsSkeletonView(Context context, @Nullable AttributeSet attrs)
	{
		super(context, attrs);
		init(context);
	}

	public OpsSkeletonView(Context context, @Nullable AttributeSet attrs, int defStyleAttr)
	{
		super(context, attrs, defStyleAttr);
		init(context);
	}

	private void init(Context context)
	{
		baseColor = OpsThemeHelper.resolveColor(context, R.attr.opsSurfaceRaised, 0xFF172029);
		highlightColor = OpsThemeHelper.resolveColor(context, R.attr.opsBorder, 0xFF1F2A36);
		cornerRadiusPx = OpsThemeHelper.dp(context, 8);
		paint.setColor(baseColor);
	}

	@Override
	protected void onAttachedToWindow()
	{
		super.onAttachedToWindow();
		if (getVisibility() == VISIBLE && !OpsMotionHelper.shouldReduceMotion(getContext()))
			startShimmer();
	}

	@Override
	protected void onDetachedFromWindow()
	{
		stopShimmer();
		super.onDetachedFromWindow();
	}

	@Override
	public void setVisibility(int visibility)
	{
		super.setVisibility(visibility);
		if (visibility == VISIBLE && isAttachedToWindow() && !OpsMotionHelper.shouldReduceMotion(getContext()))
			startShimmer();
		else
			stopShimmer();
	}

	private void startShimmer()
	{
		if (animator != null && animator.isRunning())
			return;
		animator = ValueAnimator.ofFloat(-0.5f, 1.5f);
		animator.setDuration(1200L);
		animator.setRepeatCount(ValueAnimator.INFINITE);
		animator.addUpdateListener(a -> {
			sweepFraction = (float) a.getAnimatedValue();
			invalidate();
		});
		animator.start();
	}

	private void stopShimmer()
	{
		if (animator != null)
		{
			animator.cancel();
			animator = null;
		}
	}

	@Override
	protected void onDraw(Canvas canvas)
	{
		super.onDraw(canvas);
		float w = getWidth();
		float h = getHeight();
		if (w <= 0 || h <= 0) return;

		rect.set(0, 0, w, h);
		if (!OpsMotionHelper.shouldReduceMotion(getContext()))
		{
			float cx = w * sweepFraction;
			float span = w * 0.45f;
			paint.setShader(new LinearGradient(
					cx - span, 0, cx + span, 0,
					new int[]{baseColor, highlightColor, baseColor},
					new float[]{0f, 0.5f, 1f},
					Shader.TileMode.CLAMP
			));
		}
		else
		{
			paint.setShader(null);
			paint.setColor(baseColor);
		}
		canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, paint);
	}
}
