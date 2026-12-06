// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.TimeUnit;

/**
 * Periodic WorkManager bridge watchdog. Checks GET /v2/status and posts a single
 * non-spammy notification with an "Open Termux" action if the bridge goes down.
 */
public class BridgeWatchdogWorker extends Worker
{
	private static final String UNIQUE_WORK_NAME = "termux_bridge_watchdog";
	private static final int WATCHDOG_NOTIFICATION_ID = 4701;

	public BridgeWatchdogWorker(@NonNull Context context, @NonNull WorkerParameters workerParams)
	{
		super(context, workerParams);
	}

	@NonNull
	@Override
	public Result doWork()
	{
		Context ctx = getApplicationContext();
		Settings.readFromPersistentStorage(ctx);

		LocalBridgeAction.BridgeResponse resp = LocalBridgeAction.fetchStatus(ctx);
		if (BridgeSecurityStore.isTokenRotationDue(ctx, HardeningMode.current().getTokenRotationDays()))
		{
			SecurityEventStore.log(ctx, SecurityEventStore.Severity.WARN,
					"TOKEN_ROTATION_DUE",
					"Bridge token age (" + BridgeSecurityStore.getTokenAgeDays(ctx) + "d) exceeded rotation policy.");
		}
		if (resp.reachable)
		{
			String ver = LocalBridgeAction.extractJsonKey(resp.body, "version");
			if (ver != null)
				CallScreeningConfigStore.setLastBridgeVersion(ctx, ver);
			if (CallScreeningConfigStore.isWatchdogOfflineNotified(ctx))
			{
				CallScreeningConfigStore.setWatchdogOfflineNotified(ctx, false);
				NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
				if (nm != null)
					nm.cancel(WATCHDOG_NOTIFICATION_ID);
			}
		}
		else if (!CallScreeningConfigStore.isPanicDisabled(ctx) && Settings.callScreeningConsentAccepted)
		{
			if (!CallScreeningConfigStore.isWatchdogOfflineNotified(ctx))
			{
				CallScreeningConfigStore.setWatchdogOfflineNotified(ctx, true);
				postBridgeDownNotification(ctx);
			}
		}

		CallScreeningWidgetProvider.broadcastRefresh(ctx);
		Trigger.notifyBridgeStatusChanged(ctx, resp.reachable);
		return Result.success();
	}

	public static final String CHANNEL_WATCHDOG = BuildConfig.APPLICATION_ID + "_watchdog";

	private void postBridgeDownNotification(Context ctx)
	{
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
		{
			NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
			if (nm != null && nm.getNotificationChannel(CHANNEL_WATCHDOG) == null)
			{
				nm.createNotificationChannel(new NotificationChannel(
						CHANNEL_WATCHDOG,
						"Bridge Health Watchdog",
						NotificationManager.IMPORTANCE_DEFAULT
				));
			}
		}

		int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);
		Intent termuxIntent = ctx.getPackageManager().getLaunchIntentForPackage(TermuxCommandAction.TERMUX_PACKAGE);
		NotificationCompat.Builder builder = new NotificationCompat.Builder(ctx, CHANNEL_WATCHDOG)
				.setSmallIcon(R.drawable.ic_ops_warning)
				.setContentTitle(ctx.getString(R.string.watchdogOfflineTitle))
				.setContentText(ctx.getString(R.string.watchdogOfflineBody))
				.setAutoCancel(true);

		if (termuxIntent != null)
		{
			PendingIntent pi = PendingIntent.getActivity(ctx, WATCHDOG_NOTIFICATION_ID, termuxIntent, piFlags);
			builder.setContentIntent(pi);
			builder.addAction(0, ctx.getString(R.string.openTermux), pi);
		}

		NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
		if (nm != null)
			nm.notify(WATCHDOG_NOTIFICATION_ID, builder.build());
	}

	public static void schedulePeriodicWatchdog(Context context)
	{
		if (context == null) return;
		try
		{
			PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(BridgeWatchdogWorker.class, 15, TimeUnit.MINUTES).build();
			WorkManager.getInstance(context.getApplicationContext())
					.enqueueUniquePeriodicWork(UNIQUE_WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req);
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("w", "BridgeWatchdogWorker", "Failed scheduling watchdog: " + e.getMessage(), 3);
		}
	}
}
