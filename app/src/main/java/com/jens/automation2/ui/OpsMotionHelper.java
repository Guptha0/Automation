// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.os.Build;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

import com.jens.automation2.Settings;

/**
 * Motion helper enforcing <= 250ms calm transitions and honoring system & in-app reduce-motion settings.
 */
public final class OpsMotionHelper
{
	public static final int MODE_FOLLOW_SYSTEM = 0;
	public static final int MODE_ALWAYS_REDUCE = 1;
	public static final int MODE_OFF = 2;
	public static final long DURATION_MS = 200L;

	private OpsMotionHelper() {}

	public static boolean shouldReduceMotion(Context context)
	{
		if (Settings.reduceMotionMode == MODE_ALWAYS_REDUCE)
			return true;
		if (Settings.reduceMotionMode == MODE_OFF)
			return false;
		if (context == null)
			return false;
		try
		{
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1)
			{
				float scale = android.provider.Settings.Global.getFloat(
						context.getContentResolver(),
						android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
						1.0f
				);
				return scale == 0.0f;
			}
		}
		catch (Exception ignored) {}
		return false;
	}

	public static void fadeSlideIn(View view, long delayMs)
	{
		if (view == null) return;
		if (shouldReduceMotion(view.getContext()))
		{
			view.setAlpha(1f);
			view.setTranslationY(0f);
			return;
		}
		view.setAlpha(0f);
		view.setTranslationY(OpsThemeHelper.dp(view.getContext(), 8));
		view.animate()
				.alpha(1f)
				.translationY(0f)
				.setStartDelay(Math.min(delayMs, 160L))
				.setDuration(DURATION_MS)
				.setInterpolator(new DecelerateInterpolator())
				.start();
	}

	public static void animateCountUp(final TextView view, int targetValue, final String suffix)
	{
		if (view == null) return;
		final String safeSuffix = suffix != null ? suffix : "";
		if (targetValue <= 0 || shouldReduceMotion(view.getContext()))
		{
			view.setText(targetValue + safeSuffix);
			return;
		}
		ValueAnimator animator = ValueAnimator.ofInt(0, targetValue);
		animator.setDuration(DURATION_MS);
		animator.setInterpolator(new DecelerateInterpolator());
		animator.addUpdateListener(anim -> view.setText(((int) anim.getAnimatedValue()) + safeSuffix));
		animator.start();
	}
}
