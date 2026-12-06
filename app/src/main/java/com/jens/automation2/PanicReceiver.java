// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Handles the global "Disable all screening now" Panic Switch from notification actions or internal triggers.
 */
public class PanicReceiver extends BroadcastReceiver
{
	public static final String ACTION_PANIC_DISABLE = BuildConfig.APPLICATION_ID + ".ACTION_PANIC_DISABLE";

	@Override
	public void onReceive(Context context, Intent intent)
	{
		if (context == null || intent == null)
			return;
		if (ACTION_PANIC_DISABLE.equals(intent.getAction()))
			CallScreeningManager.triggerPanicDisable(context);
	}
}
