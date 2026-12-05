// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.TimeUnit;

/**
 * Periodic WorkManager job that enforces call-screening log retention policy (7/30/90 days/never).
 */
public class LogRetentionWorker extends Worker
{
	private static final String UNIQUE_WORK_NAME = "call_screening_log_retention";

	public LogRetentionWorker(@NonNull Context context, @NonNull WorkerParameters workerParams)
	{
		super(context, workerParams);
	}

	@NonNull
	@Override
	public Result doWork()
	{
		Context ctx = getApplicationContext();
		Settings.readFromPersistentStorage(ctx);
		int days = Settings.callScreeningLogRetentionDays;
		if (days > 0)
		{
			int purged = CallScreeningLogDb.getInstance(ctx).purgeOlderThanDays(ctx, days, System.currentTimeMillis());
			if (purged > 0)
				Miscellaneous.logEvent("i", "LogRetentionWorker", "Purged " + purged + " expired call screening log entries (>" + days + "d).", 3);
		}
		return Result.success();
	}

	public static void schedulePeriodicPurge(Context context)
	{
		if (context == null)
			return;
		try
		{
			PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(LogRetentionWorker.class, 24, TimeUnit.HOURS).build();
			WorkManager.getInstance(context.getApplicationContext())
					.enqueueUniquePeriodicWork(UNIQUE_WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req);
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("w", "LogRetentionWorker", "Could not schedule retention worker: " + e.getMessage(), 3);
		}
	}
}
