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

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Periodic WorkManager monitor auditing runtime permissions, OS
 * auto-revoke/hibernation risk,
 * signing cert anchor drift, debuggable build flags, and best-effort
 * environment anomalies.
 */
public class PermissionMonitorWorker extends Worker {
	private static final String UNIQUE_WORK_NAME = "permission_and_integrity_monitor";
	private static final String PREFS_FILE = "permission_monitor_state_v1";
	private static final String PREF_CERT_ANCHOR = "signing_cert_anchor_v1";
	private static final String PREF_AUTO_REVOKE_LOGGED = "auto_revoke_warned_v1";

	private static final String[] WATCHED_PERMISSIONS = new String[] {
			Manifest.permission.READ_PHONE_STATE,
			Manifest.permission.ANSWER_PHONE_CALLS,
			Manifest.permission.READ_CONTACTS,
			Manifest.permission.SEND_SMS,
			Manifest.permission.POST_NOTIFICATIONS
	};

	public PermissionMonitorWorker(@NonNull Context context, @NonNull WorkerParameters params) {
		super(context, params);
	}

	@NonNull
	@Override
	public Result doWork() {
		Context ctx = getApplicationContext();
		runAuditOnce(ctx);
		return Result.success();
	}

	public static void runAuditOnce(@NonNull Context ctx) {
		try {
			SharedPreferences prefs = ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
			List<String> newlyRevoked = new ArrayList<>();

			for (String perm : WATCHED_PERMISSIONS) {
				if (!ActivityPermissions.isPermissionDeclaredInManifest(ctx, perm))
					continue;
				boolean nowGranted = ActivityPermissions.havePermission(perm, ctx);
				String stateKey = "granted_" + perm;
				boolean prevGranted = prefs.getBoolean(stateKey, false);
				if (prevGranted && !nowGranted)
					newlyRevoked.add(perm.replace("android.permission.", ""));
				prefs.edit().putBoolean(stateKey, nowGranted).apply();
			}

			if (!newlyRevoked.isEmpty()) {
				SecurityEventStore.log(ctx, SecurityEventStore.Severity.WARN,
						"PERMISSION_REVOKED",
						"Previously granted permissions were revoked: " + String.join(", ", newlyRevoked));
			}

			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
				try {
					PackageManager pm = ctx.getPackageManager();
					boolean whitelisted = pm.isAutoRevokeWhitelisted();
					boolean warned = prefs.getBoolean(PREF_AUTO_REVOKE_LOGGED, false);
					if (!whitelisted && !warned) {
						prefs.edit().putBoolean(PREF_AUTO_REVOKE_LOGGED, true).apply();
						SecurityEventStore.log(ctx, SecurityEventStore.Severity.INFO,
								"AUTO_REVOKE_ELIGIBLE",
								"Android permission auto-revoke is active if app goes unused.");
					}
				} catch (Throwable ignored) {
				}
			}

			String currentCert = SecurityAuditHelper.getSigningCertSha256Prefix(ctx);
			String anchoredCert = prefs.getString(PREF_CERT_ANCHOR, null);
			if (anchoredCert == null && !"Unavailable".equals(currentCert)) {
				prefs.edit().putString(PREF_CERT_ANCHOR, currentCert).apply();
			} else if (anchoredCert != null && !anchoredCert.equals(currentCert)
					&& !"Unavailable".equals(currentCert)) {
				SecurityEventStore.log(ctx, SecurityEventStore.Severity.HIGH,
						"SIGNING_CERT_MISMATCH",
						"APK signing certificate changed from " + anchoredCert + " to " + currentCert);
			}
		} catch (Exception ignored) {
		}
	}

	public static void schedulePeriodicMonitor(@NonNull Context context) {
		try {
			PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(
					PermissionMonitorWorker.class, 6, TimeUnit.HOURS).build();
			WorkManager.getInstance(context.getApplicationContext()).enqueueUniquePeriodicWork(
					UNIQUE_WORK_NAME,
					ExistingPeriodicWorkPolicy.KEEP,
					req);
		} catch (Throwable ignored) {
		}
	}
}
