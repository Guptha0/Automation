// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

/**
 * Sideloaded Android 13+ Restricted Settings unlock guide and App Info permission shortcut.
 * Avoids requesting SYSTEM_ALERT_WINDOW automatically unless user explicitly enables a rule requiring it.
 */
public final class RestrictedSettingsHelper
{
	private RestrictedSettingsHelper() {}

	public static void showRestrictedSettingsDialog(final Activity activity, String permissionTitle, final Runnable onSkip)
	{
		if (activity == null || activity.isFinishing())
			return;

		String body = "For " + permissionTitle + " on Android 13+ sideloaded APKs:\n\n"
				+ "1. Tap Open App Info.\n"
				+ "2. Tap the 3-dot menu and choose Allow restricted settings (appears after you have tried enabling the permission once).\n"
				+ "3. Come back and enable the permission.";

		new AlertDialog.Builder(activity)
				.setTitle("Allow Restricted Settings")
				.setMessage(body)
				.setPositiveButton("Open App Info", (dialog, which) -> openAppDetailsSettings(activity))
				.setNegativeButton("Skip for now", (dialog, which) -> {
					if (onSkip != null) onSkip.run();
				})
				.show();
	}

	public static void openAppDetailsSettings(Context context)
	{
		if (context == null)
			return;
		Intent intent = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
		intent.setData(Uri.fromParts("package", context.getPackageName(), null));
		if (!(context instanceof Activity))
			intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		context.startActivity(intent);
	}
}
