/*
 * Modifications Copyright (C) 2026 C V PRAJWAL GUPTHA
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 */
package com.jens.automation2;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import androidx.annotation.Nullable;

import java.util.concurrent.Executors;

/**
 * Global emergency LOCKDOWN controller:
 * Immediately cancels running ActionSequencer sequences, restores audio routing,
 * disables AI call screening & external/sensitive rule execution, and logs HIGH event.
 * Unlocking requires explicit user/biometric confirmation.
 */
public final class LockdownManager
{
	private static final String KEY_LOCKDOWN_ACTIVE = "cs_global_lockdown_active";
	private static volatile Boolean testOverride = null;

	private LockdownManager() {}

	public static void setLockdownForTest(@Nullable Boolean active)
	{
		testOverride = active;
	}

	public static boolean isLockdownActive(@Nullable Context context)
	{
		Boolean ov = testOverride;
		if (ov != null)
			return ov;
		if (context == null)
			return false;
		SharedPreferences p = PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
		return p.getBoolean(KEY_LOCKDOWN_ACTIVE, false);
	}

	public static synchronized void activateLockdown(@Nullable Context context, @Nullable String reason)
	{
		if (context == null)
		{
			testOverride = Boolean.TRUE;
			ActionSequencer.cancelAllSequences("LOCKDOWN");
			SecurityEventStore.log(null, SecurityEventStore.Severity.HIGH, "LOCKDOWN_ACTIVATED",
					reason != null ? reason : "Emergency Lockdown activated");
			return;
		}
		final Context appCtx = context.getApplicationContext();
		PreferenceManager.getDefaultSharedPreferences(appCtx).edit().putBoolean(KEY_LOCKDOWN_ACTIVE, true).apply();
		CallScreeningConfigStore.setPanicDisabled(appCtx, true);
		ActionSequencer.cancelAllSequences("LOCKDOWN");
		CallControlAction.restoreAudioRouting(appCtx);

		SecurityEventStore.log(appCtx, SecurityEventStore.Severity.HIGH, "LOCKDOWN_ACTIVATED",
				reason != null ? reason : "User triggered one-tap Security Lockdown.");

		Executors.newSingleThreadExecutor().execute(new Runnable()
		{
			@Override
			public void run()
			{
				LocalBridgeAction.setCallScreeningEnabled(appCtx, false);
				CallScreeningWidgetProvider.broadcastRefresh(appCtx);
			}
		});
		AutomationService.updateNotification();
		ActivityMainScreen.updateMainScreen();
	}

	public static synchronized void deactivateLockdown(@Nullable Context context)
	{
		if (context == null)
		{
			testOverride = Boolean.FALSE;
			SecurityEventStore.log(null, SecurityEventStore.Severity.INFO, "LOCKDOWN_LIFTED",
					"Security Lockdown lifted after confirmation.");
			return;
		}
		Context appCtx = context.getApplicationContext();
		PreferenceManager.getDefaultSharedPreferences(appCtx).edit().putBoolean(KEY_LOCKDOWN_ACTIVE, false).apply();
		SecurityEventStore.log(appCtx, SecurityEventStore.Severity.INFO, "LOCKDOWN_LIFTED",
				"Security Lockdown lifted after biometric/device confirmation.");
		CallScreeningWidgetProvider.broadcastRefresh(appCtx);
		AutomationService.updateNotification();
		ActivityMainScreen.updateMainScreen();
	}
}
