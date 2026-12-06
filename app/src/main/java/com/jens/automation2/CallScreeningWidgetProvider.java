// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.RemoteViews;

import java.util.concurrent.Executors;

/**
 * One-tap Home Screen Widget for the AI Call Screening Master Toggle & Bridge Health.
 */
public class CallScreeningWidgetProvider extends AppWidgetProvider
{
	public static final String ACTION_TOGGLE = BuildConfig.APPLICATION_ID + ".ACTION_TOGGLE_CALL_SCREENING";
	public static final String ACTION_REFRESH = BuildConfig.APPLICATION_ID + ".ACTION_REFRESH_CALL_SCREENING";

	public static void broadcastRefresh(Context context)
	{
		if (context == null) return;
		Intent intent = new Intent(context, CallScreeningWidgetProvider.class);
		intent.setAction(ACTION_REFRESH);
		context.sendBroadcast(intent);
	}

	@Override
	public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds)
	{
		refreshAllWidgets(context, false);
	}

	@Override
	public void onReceive(Context context, Intent intent)
	{
		super.onReceive(context, intent);
		if (intent == null) return;

		String action = intent.getAction();
		if (ACTION_TOGGLE.equals(action))
		{
			refreshAllWidgets(context, true);
		}
		else if (ACTION_REFRESH.equals(action))
		{
			refreshAllWidgets(context, false);
		}
	}

	private static void refreshAllWidgets(final Context context, final boolean toggleFirst)
	{
		final PendingResult pendingResult = null;
		Executors.newSingleThreadExecutor().execute(new Runnable()
		{
			@Override
			public void run()
			{
				LocalBridgeAction.BridgeResponse status = LocalBridgeAction.fetchStatus(context);
				if (toggleFirst && status.reachable)
				{
					boolean next = !status.isCallScreeningEnabled();
					LocalBridgeAction.BridgeResponse postResp = LocalBridgeAction.setCallScreeningEnabled(context, next);
					if (postResp.reachable)
						status = LocalBridgeAction.fetchStatus(context);
				}

				String statusText;
				int statusColor;
				if (CallScreeningConfigStore.isPanicDisabled(context))
				{
					statusText = "● PANIC OFF";
					statusColor = context.getResources().getColor(R.color.ops_widget_danger);
				}
				else if (!status.reachable)
				{
					statusText = "● OFFLINE • 127.0.0.1";
					statusColor = context.getResources().getColor(R.color.ops_widget_danger);
				}
				else if (status.isCallScreeningEnabled())
				{
					statusText = "● ONLINE • Screening ON";
					statusColor = context.getResources().getColor(R.color.ops_widget_success);
				}
				else
				{
					statusText = "● STANDBY • Screening OFF";
					statusColor = context.getResources().getColor(R.color.ops_widget_warning);
				}

				CallScreeningLogDb.DashboardStats stats = CallScreeningLogDb.getInstance(context).getDashboardStats(System.currentTimeMillis());
				String counterText = "Today: " + stats.screenedToday + " • Blocked: " + stats.spamBlocked;

				AppWidgetManager manager = AppWidgetManager.getInstance(context);
				ComponentName widget = new ComponentName(context, CallScreeningWidgetProvider.class);
				int[] ids = manager.getAppWidgetIds(widget);
				if (ids == null || ids.length == 0)
					return;

				Intent toggleIntent = new Intent(context, CallScreeningWidgetProvider.class);
				toggleIntent.setAction(ACTION_TOGGLE);
				int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
				if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
					piFlags |= PendingIntent.FLAG_IMMUTABLE;
				PendingIntent pi = PendingIntent.getBroadcast(context, 4401, toggleIntent, piFlags);

				Intent panicIntent = new Intent(context, PanicReceiver.class);
				panicIntent.setAction(PanicReceiver.ACTION_PANIC_DISABLE);
				PendingIntent panicPi = PendingIntent.getBroadcast(context, 4499, panicIntent, piFlags);

				for (int id : ids)
				{
					RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_call_screening);
					views.setTextViewText(R.id.tvWidgetStatus, statusText);
					views.setTextColor(R.id.tvWidgetStatus, statusColor);
					views.setTextViewText(R.id.tvWidgetCounters, counterText);
					views.setOnClickPendingIntent(R.id.bWidgetToggle, pi);
					views.setOnClickPendingIntent(R.id.bWidgetPanic, panicPi);
					manager.updateAppWidget(id, views);
				}
			}
		});
	}
}
