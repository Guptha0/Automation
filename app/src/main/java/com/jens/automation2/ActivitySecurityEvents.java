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

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.jens.automation2.ui.OpsStatusChipView;
import com.jens.automation2.ui.OpsThemeHelper;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Security Events & Lockdown Center:
 * Displays Keystore-encrypted SecurityEventStore records, runtime tamper/signature posture
 * checks (honest about rooted-device limits), and one-tap Lockdown / biometric Lift Lockdown.
 */
public class ActivitySecurityEvents extends AppCompatActivity
{
	private static final int REQ_LIFT_LOCKDOWN = 9421;

	private OpsStatusChipView chipLockdownState;
	private TextView tvTamperSummary, tvEventsEmpty;
	private LinearLayout llSecurityEventsList;
	private Button bToggleLockdown, bFilterAll, bFilterHigh, bFilterWarn;
	private String severityFilter = "ALL";

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		OpsThemeHelper.applyTheme(this);
		AutomationApplication.applyFlagSecureIfEnabled(this);
		AutomationApplication.applyTapjackingProtection(this);
		setContentView(R.layout.activity_security_events);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		chipLockdownState = findViewById(R.id.chipLockdownState);
		tvTamperSummary = findViewById(R.id.tvTamperSummary);
		tvEventsEmpty = findViewById(R.id.tvSecurityEventsEmpty);
		llSecurityEventsList = findViewById(R.id.llSecurityEventsList);
		bToggleLockdown = findViewById(R.id.bToggleLockdown);
		bFilterAll = findViewById(R.id.bSecFilterAll);
		bFilterHigh = findViewById(R.id.bSecFilterHigh);
		bFilterWarn = findViewById(R.id.bSecFilterWarn);

		findViewById(R.id.bSecEventsBack).setOnClickListener(v -> finish());

		bToggleLockdown.setOnClickListener(v -> {
			if (LockdownManager.isLockdownActive(this))
			{
				Intent confirm = new Intent(this, ActivitySensitiveConfirm.class);
				confirm.putExtra(ActivitySensitiveConfirm.EXTRA_TITLE, "Lift Emergency Lockdown");
				confirm.putExtra(ActivitySensitiveConfirm.EXTRA_SUMMARY,
						"Lifting Lockdown re-enables sensitive rules (Termux, SMS, Bridge, Broadcast, Open URL). Verify identity to proceed.");
				startActivityForResult(confirm, REQ_LIFT_LOCKDOWN);
			}
			else
			{
				LockdownManager.activateLockdown(this, "Activated from Security Events & Lockdown Center");
				Toast.makeText(this, "Emergency Lockdown ACTIVATED", Toast.LENGTH_LONG).show();
				render();
			}
		});

		bFilterAll.setOnClickListener(v -> { severityFilter = "ALL"; render(); });
		bFilterHigh.setOnClickListener(v -> { severityFilter = "HIGH"; render(); });
		bFilterWarn.setOnClickListener(v -> { severityFilter = "WARN"; render(); });

		PermissionMonitorWorker.runAuditOnce(this);
		render();
	}

	@Override
	protected void onActivityResult(int requestCode, int resultCode, Intent data)
	{
		super.onActivityResult(requestCode, resultCode, data);
		if (requestCode == REQ_LIFT_LOCKDOWN && resultCode == Activity.RESULT_OK)
		{
			LockdownManager.deactivateLockdown(this);
			Toast.makeText(this, "Security Lockdown lifted", Toast.LENGTH_SHORT).show();
			render();
		}
	}

	private void render()
	{
		boolean locked = LockdownManager.isLockdownActive(this);
		if (locked)
		{
			chipLockdownState.setStatus("LOCKDOWN ACTIVE", OpsStatusChipView.Tone.DANGER, R.drawable.ic_ops_warning, false);
			bToggleLockdown.setText("Lift Lockdown (Biometric Required)");
		}
		else
		{
			chipLockdownState.setStatus("OPERATIONAL (" + HardeningMode.current().getId() + ")", OpsStatusChipView.Tone.SUCCESS, R.drawable.ic_ops_shield, false);
			bToggleLockdown.setText("Activate One-Tap LOCKDOWN");
		}

		tvTamperSummary.setText(SecurityAuditHelper.getIntegrityReportSummary(this));

		llSecurityEventsList.removeAllViews();
		List<SecurityEventStore.SecurityEvent> events = SecurityEventStore.getRecent(this, 100);
		SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
		int shown = 0;
		for (SecurityEventStore.SecurityEvent ev : events)
		{
			if ("HIGH".equals(severityFilter) && ev.severity != SecurityEventStore.Severity.HIGH) continue;
			if ("WARN".equals(severityFilter) && ev.severity != SecurityEventStore.Severity.WARN) continue;

			TextView row = new TextView(this);
			int pad = (int) (10 * getResources().getDisplayMetrics().density);
			row.setPadding(pad, pad, pad, pad);
			row.setText(sdf.format(new Date(ev.timestampMs))
					+ "  [" + ev.severity.name() + "] " + ev.type + "\n" + ev.detail);
			row.setTextAppearance(R.style.TextAppearance_Ops_MonoCode);
			int colorAttr = ev.severity == SecurityEventStore.Severity.HIGH
					? R.attr.opsDanger
					: (ev.severity == SecurityEventStore.Severity.WARN ? R.attr.opsWarning : R.attr.opsTextSecondary);
			row.setTextColor(OpsThemeHelper.resolveColor(this, colorAttr, 0xFFE6EDF3));
			llSecurityEventsList.addView(row);
			shown++;
		}
		tvEventsEmpty.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
	}
}
