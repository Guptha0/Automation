// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/**
 * Application entry point enforcing Android 14/15 edge-to-edge WindowInsets safety,
 * FLAG_SECURE enforcement, optional whole-app biometric auto-lock, Keystore init,
 * and WorkManager log retention / bridge watchdog scheduling.
 */
public class AutomationApplication extends Application
{
	private static final int TAG_INSETS_APPLIED = 0x7f09f101;
	private static int startedTopActivities = 0;
	private static long lastBackgroundedAtMs = 0L;
	private static boolean appUnlocked = false;

	public static void markAppUnlocked()
	{
		appUnlocked = true;
	}

	public static void applyFlagSecureIfEnabled(@NonNull Activity activity)
	{
		try
		{
			boolean secureUi = CallScreeningConfigStore.isFlagSecureEnabled(activity)
					|| HardeningMode.current().shouldRedactNumbersInUi();
			if (secureUi && activity.getWindow() != null)
				activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
			if (secureUi && Build.VERSION.SDK_INT >= 33)
				activity.setRecentsScreenshotEnabled(false);
		}
		catch (Exception ignored) {}
	}

	public static void applyTapjackingProtection(@NonNull Activity activity)
	{
		try
		{
			if (Build.VERSION.SDK_INT >= 31 && activity.getWindow() != null)
				activity.getWindow().setHideOverlayWindows(true);
		}
		catch (Exception ignored) {}
	}

	@Override
	public void onCreate()
	{
		super.onCreate();
		Settings.readFromPersistentStorage(this);
		BridgeSecurityStore.ensureTokenExists(this);
		AppUpdateManager.ensureMigrated(this);
		LogRetentionWorker.schedulePeriodicPurge(this);
		BridgeWatchdogWorker.schedulePeriodicWatchdog(this);
		PermissionMonitorWorker.schedulePeriodicMonitor(this);

		registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks()
		{
			@Override
			public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {}

			@Override
			public void onActivityStarted(@NonNull Activity activity)
			{
				if (activity.getParent() == null)
				{
					if (startedTopActivities == 0)
					{
						int timeoutSec = CallScreeningConfigStore.getAppLockTimeoutSeconds(activity);
						if (lastBackgroundedAtMs > 0 && (System.currentTimeMillis() - lastBackgroundedAtMs) >= (timeoutSec * 1000L))
							appUnlocked = false;
					}
					startedTopActivities++;
				}
				applySystemBarInsetsIfTopLevel(activity);
			}

			@Override
			public void onActivityResumed(@NonNull Activity activity)
			{
				applySystemBarInsetsIfTopLevel(activity);
				if (activity.getParent() == null
						&& !(activity instanceof ActivityAppLock)
						&& !(activity instanceof ActivityBridgeToken)
						&& CallScreeningConfigStore.isAppLockEnabled(activity)
						&& !appUnlocked)
				{
					Intent lockIntent = new Intent(activity, ActivityAppLock.class);
					lockIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
					activity.startActivity(lockIntent);
				}
			}

			@Override
			public void onActivityPaused(@NonNull Activity activity) {}

			@Override
			public void onActivityStopped(@NonNull Activity activity)
			{
				if (activity.getParent() == null)
				{
					startedTopActivities = Math.max(0, startedTopActivities - 1);
					if (startedTopActivities == 0)
						lastBackgroundedAtMs = System.currentTimeMillis();
				}
			}

			@Override
			public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {}

			@Override
			public void onActivityDestroyed(@NonNull Activity activity) {}
		});
	}

	public static void applySystemBarInsetsIfTopLevel(@NonNull Activity activity)
	{
		if (activity.getParent() != null)
			return;

		Window window = activity.getWindow();
		if (window == null)
			return;

		boolean light = com.jens.automation2.ui.OpsThemeHelper.isLightThemeActive(activity);
		int barColor = com.jens.automation2.ui.OpsThemeHelper.resolveColor(
				activity,
				R.attr.opsBackground,
				light ? Color.parseColor("#F4F7FA") : Color.parseColor("#0B0F14")
		);
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP)
		{
			window.setStatusBarColor(barColor);
			window.setNavigationBarColor(barColor);
		}

		View decorView = window.getDecorView();
		WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, decorView);
		if (controller != null)
		{
			controller.setAppearanceLightStatusBars(light);
			controller.setAppearanceLightNavigationBars(light);
		}

		View content = activity.findViewById(android.R.id.content);
		if (content == null || Boolean.TRUE.equals(content.getTag(TAG_INSETS_APPLIED)))
			return;

		content.setTag(TAG_INSETS_APPLIED, Boolean.TRUE);
		ViewCompat.setOnApplyWindowInsetsListener(content, (view, windowInsets) -> {
			Insets bars = windowInsets.getInsets(
					WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
			);
			view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
			return WindowInsetsCompat.CONSUMED;
		});
		ViewCompat.requestApplyInsets(content);
	}
}
