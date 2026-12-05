// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.jens.automation2.R;

/**
 * Custom lightweight Canvas 7-day sparkline chart with smooth polyline and translucent area fill.
 */
public class OpsSparklineView extends View
{
	private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint pointPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Path linePath = new Path();
	private final Path fillPath = new Path();

	private float[] values = new float[]{0f, 0f, 0f, 0f, 0f, 0f, 0f};
	private int lineColor;
	private boolean gradientDirty = true;

	public OpsSparklineView(Context context)
	{
		super(context);
		init(context);
	}

	public OpsSparklineView(Context context, @Nullable AttributeSet attrs)
	{
		super(context, attrs);
		init(context);
	}

	public OpsSparklineView(Context context, @Nullable AttributeSet attrs, int defStyleAttr)
	{
		super(context, attrs, defStyleAttr);
		init(context);
	}

	private void init(Context context)
	{
		lineColor = OpsThemeHelper.resolveColor(context, R.attr.opsAccent, 0xFF22D3EE);
		linePaint.setStyle(Paint.Style.STROKE);
		linePaint.setStrokeWidth(OpsThemeHelper.dp(context, 1.75f));
		linePaint.setStrokeCap(Paint.Cap.ROUND);
		linePaint.setStrokeJoin(Paint.Join.ROUND);
		linePaint.setColor(lineColor);

		fillPaint.setStyle(Paint.Style.FILL);
		pointPaint.setStyle(Paint.Style.FILL);
		pointPaint.setColor(lineColor);
	}

	public void setSparklineColor(int color)
	{
		this.lineColor = color;
		linePaint.setColor(color);
		pointPaint.setColor(color);
		gradientDirty = true;
		invalidate();
	}

	public void setData(int[] series)
	{
		if (series == null || series.length == 0)
		{
			values = new float[]{0f, 0f, 0f, 0f, 0f, 0f, 0f};
		}
		else
		{
			values = new float[series.length];
			for (int i = 0; i < series.length; i++)
				values[i] = Math.max(0, series[i]);
		}
		invalidate();
	}

	@Override
	protected void onSizeChanged(int w, int h, int oldw, int oldh)
	{
		super.onSizeChanged(w, h, oldw, oldh);
		gradientDirty = true;
	}

	@Override
	protected void onDraw(Canvas canvas)
	{
		super.onDraw(canvas);
		int w = getWidth();
		int h = getHeight();
		if (w <= 0 || h <= 0 || values == null || values.length < 2)
			return;

		float padX = OpsThemeHelper.dp(getContext(), 3);
		float padTop = OpsThemeHelper.dp(getContext(), 4);
		float padBottom = OpsThemeHelper.dp(getContext(), 3);
		float plotW = Math.max(1f, w - padX * 2f);
		float plotH = Math.max(1f, h - padTop - padBottom);

		if (gradientDirty)
		{
			int topColor = Color.argb(64, Color.red(lineColor), Color.green(lineColor), Color.blue(lineColor));
			int botColor = Color.argb(0, Color.red(lineColor), Color.green(lineColor), Color.blue(lineColor));
			fillPaint.setShader(new LinearGradient(0, padTop, 0, h - padBottom, topColor, botColor, Shader.TileMode.CLAMP));
			gradientDirty = false;
		}

		float min = values[0];
		float max = values[0];
		for (float v : values)
		{
			if (v < min) min = v;
			if (v > max) max = v;
		}
		float range = (max - min);
		float stepX = plotW / (values.length - 1);

		linePath.reset();
		fillPath.reset();

		float lastX = padX;
		float lastY = padTop + plotH;
		for (int i = 0; i < values.length; i++)
		{
			float x = padX + i * stepX;
			float norm = (range <= 0.001f) ? (max > 0 ? 0.5f : 0.1f) : ((values[i] - min) / range);
			float y = padTop + plotH - (norm * plotH);
			if (i == 0)
			{
				linePath.moveTo(x, y);
				fillPath.moveTo(x, h - padBottom);
				fillPath.lineTo(x, y);
			}
			else
			{
				float prevX = padX + (i - 1) * stepX;
				float midX = (prevX + x) * 0.5f;
				linePath.cubicTo(midX, lastY, midX, y, x, y);
				fillPath.cubicTo(midX, lastY, midX, y, x, y);
			}
			lastX = x;
			lastY = y;
		}

		fillPath.lineTo(lastX, h - padBottom);
		fillPath.close();

		canvas.drawPath(fillPath, fillPaint);
		canvas.drawPath(linePath, linePaint);
		canvas.drawCircle(lastX, lastY, OpsThemeHelper.dp(getContext(), 2.5f), pointPaint);
	}
}
