// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.jens.automation2.R;

/**
 * Custom Canvas weekly 7x24 time-window visualization for Smart Call Screening schedules.
 */
public class OpsWeeklyScheduleGridView extends View
{
	private static final String[] DAY_LABELS = new String[]{"SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"};

	private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint activePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final RectF barRect = new RectF();

	private boolean scheduleEnabled = false;
	private int allowedDaysMask = 0b1111111;
	private int startMinute = 0;
	private int endMinute = 1439;

	public OpsWeeklyScheduleGridView(Context context)
	{
		super(context);
		init(context);
	}

	public OpsWeeklyScheduleGridView(Context context, @Nullable AttributeSet attrs)
	{
		super(context, attrs);
		init(context);
	}

	public OpsWeeklyScheduleGridView(Context context, @Nullable AttributeSet attrs, int defStyleAttr)
	{
		super(context, attrs, defStyleAttr);
		init(context);
	}

	private void init(Context context)
	{
		trackPaint.setColor(OpsThemeHelper.resolveColor(context, R.attr.opsSurfaceRaised, 0xFF172029));
		activePaint.setColor(OpsThemeHelper.resolveColor(context, R.attr.opsAccent, 0xFF22D3EE));

		labelPaint.setTypeface(Typeface.MONOSPACE);
		labelPaint.setTextSize(OpsThemeHelper.dp(context, 10));
		labelPaint.setColor(OpsThemeHelper.resolveColor(context, R.attr.opsTextSecondary, 0xFF8B98A5));

		axisPaint.setTypeface(Typeface.MONOSPACE);
		axisPaint.setTextSize(OpsThemeHelper.dp(context, 9));
		axisPaint.setColor(OpsThemeHelper.resolveColor(context, R.attr.opsTextSecondary, 0xFF8B98A5));
	}

	public void setSchedule(boolean enabled, int daysMask, int startMin, int endMin)
	{
		this.scheduleEnabled = enabled;
		this.allowedDaysMask = daysMask;
		this.startMinute = Math.max(0, Math.min(1439, startMin));
		this.endMinute = Math.max(0, Math.min(1439, endMin));
		invalidate();
	}

	@Override
	protected void onDraw(Canvas canvas)
	{
		super.onDraw(canvas);
		float w = getWidth();
		float h = getHeight();
		if (w <= 0 || h <= 0) return;

		Context ctx = getContext();
		float leftMargin = OpsThemeHelper.dp(ctx, 36);
		float rightPad = OpsThemeHelper.dp(ctx, 8);
		float topPad = OpsThemeHelper.dp(ctx, 6);
		float bottomAxisH = OpsThemeHelper.dp(ctx, 18);
		float barW = Math.max(1f, w - leftMargin - rightPad);
		float rowsH = Math.max(1f, h - topPad - bottomAxisH);
		float rowStep = rowsH / 7f;
		float barH = Math.max(OpsThemeHelper.dp(ctx, 6), rowStep * 0.56f);
		float radius = OpsThemeHelper.dp(ctx, 4);

		for (int day = 0; day < 7; day++)
		{
			float rowTop = topPad + day * rowStep;
			float cy = rowTop + rowStep * 0.5f;
			canvas.drawText(DAY_LABELS[day], 0, cy + OpsThemeHelper.dp(ctx, 3), labelPaint);

			barRect.set(leftMargin, cy - barH * 0.5f, leftMargin + barW, cy + barH * 0.5f);
			canvas.drawRoundRect(barRect, radius, radius, trackPaint);

			boolean dayActive = !scheduleEnabled || ((allowedDaysMask & (1 << day)) != 0);
			if (dayActive)
			{
				if (!scheduleEnabled)
				{
					canvas.drawRoundRect(barRect, radius, radius, activePaint);
				}
				else
				{
					float startFrac = startMinute / 1440f;
					float endFrac = Math.min(1440, endMinute + 1) / 1440f;
					if (endMinute >= startMinute)
					{
						barRect.set(leftMargin + startFrac * barW, cy - barH * 0.5f, leftMargin + endFrac * barW, cy + barH * 0.5f);
						canvas.drawRoundRect(barRect, radius, radius, activePaint);
					}
					else
					{
						// Midnight wrap window: draw [start..24h] and [0h..end]
						barRect.set(leftMargin + startFrac * barW, cy - barH * 0.5f, leftMargin + barW, cy + barH * 0.5f);
						canvas.drawRoundRect(barRect, radius, radius, activePaint);
						barRect.set(leftMargin, cy - barH * 0.5f, leftMargin + endFrac * barW, cy + barH * 0.5f);
						canvas.drawRoundRect(barRect, radius, radius, activePaint);
					}
				}
			}
		}

		float axisY = h - OpsThemeHelper.dp(ctx, 3);
		canvas.drawText("00:00", leftMargin, axisY, axisPaint);
		canvas.drawText("12:00", leftMargin + barW * 0.5f - OpsThemeHelper.dp(ctx, 14), axisY, axisPaint);
		canvas.drawText("24:00", leftMargin + barW - OpsThemeHelper.dp(ctx, 28), axisY, axisPaint);
	}
}
