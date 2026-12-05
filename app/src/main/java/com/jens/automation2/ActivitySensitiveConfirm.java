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
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;

/**
 * Tapjacking-hardened, FLAG_SECURE biometric confirmation activity used before:
 * - Saving/enabling rules containing SENSITIVE actions (Termux, SMS, Bridge, Launch/Broadcast, Open URL)
 * - Confirming schema-validated JSON rule imports
 * - Lifting emergency Lockdown
 */
public class ActivitySensitiveConfirm extends AppCompatActivity
{
	public static final String EXTRA_TITLE = "confirm_title";
	public static final String EXTRA_SUMMARY = "confirm_summary";
	public static final String EXTRA_MODE = "confirm_mode";

	private TextView tvConfirmTitle, tvConfirmSummary, tvConfirmStatus;
	private Button bConfirmApprove, bConfirmCancel;

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		com.jens.automation2.ui.OpsThemeHelper.applyTheme(this);
		AutomationApplication.applyFlagSecureIfEnabled(this);
		AutomationApplication.applyTapjackingProtection(this);
		setContentView(R.layout.activity_sensitive_confirm);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		tvConfirmTitle = findViewById(R.id.tvConfirmTitle);
		tvConfirmSummary = findViewById(R.id.tvConfirmSummary);
		tvConfirmStatus = findViewById(R.id.tvConfirmStatus);
		bConfirmApprove = findViewById(R.id.bConfirmApprove);
		bConfirmCancel = findViewById(R.id.bConfirmCancel);

		Intent in = getIntent();
		String title = in != null ? in.getStringExtra(EXTRA_TITLE) : null;
		String summary = in != null ? in.getStringExtra(EXTRA_SUMMARY) : null;

		tvConfirmTitle.setText(title != null && !title.isEmpty() ? title : "Approve Sensitive Action");
		tvConfirmSummary.setText(summary != null && !summary.isEmpty() ? summary
				: "This operation affects privileged automation capabilities (Termux, SMS, Bridge, IPC, or Security Lockdown).");

		bConfirmApprove.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				authenticateAndApprove();
			}
		});
		bConfirmCancel.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				setResult(Activity.RESULT_CANCELED);
				finish();
			}
		});
	}

	private void authenticateAndApprove()
	{
		BiometricManager bm = BiometricManager.from(this);
		int authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.DEVICE_CREDENTIAL;
		int canAuth = bm.canAuthenticate(authenticators);
		if (canAuth == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED
				|| canAuth == BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE)
		{
			// No device credential enrolled: explicit tap confirmation (with tapjacking defense) approves cleanly
			setResult(Activity.RESULT_OK, getIntent());
			finish();
			return;
		}

		BiometricPrompt prompt = new BiometricPrompt(this, ContextCompat.getMainExecutor(this),
				new BiometricPrompt.AuthenticationCallback()
				{
					@Override
					public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result)
					{
						super.onAuthenticationSucceeded(result);
						setResult(Activity.RESULT_OK, getIntent());
						finish();
					}

					@Override
					public void onAuthenticationError(int errorCode, @NonNull CharSequence errString)
					{
						super.onAuthenticationError(errorCode, errString);
						tvConfirmStatus.setText("Authentication cancelled/failed: " + errString);
						Toast.makeText(ActivitySensitiveConfirm.this, errString, Toast.LENGTH_SHORT).show();
					}
				});

		BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
				.setTitle(tvConfirmTitle.getText())
				.setSubtitle("Verify device credential to authorize sensitive automation")
				.setAllowedAuthenticators(authenticators)
				.build();
		prompt.authenticate(info);
	}
}
