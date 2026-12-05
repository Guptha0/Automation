// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;

/**
 * Optional whole-app biometric / device credential lock screen with FLAG_SECURE.
 */
public class ActivityAppLock extends AppCompatActivity
{
	private TextView tvAppLockStatus;

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		AutomationApplication.applyFlagSecureIfEnabled(this);
		setContentView(R.layout.activity_app_lock);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		tvAppLockStatus = findViewById(R.id.tvAppLockStatus);
		Button bUnlockApp = findViewById(R.id.bUnlockApp);
		bUnlockApp.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				promptUnlock();
			}
		});

		promptUnlock();
	}

	private void promptUnlock()
	{
		BiometricManager bm = BiometricManager.from(this);
		int authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.DEVICE_CREDENTIAL;
		int canAuth = bm.canAuthenticate(authenticators);
		if (canAuth == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED || canAuth == BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE)
		{
			AutomationApplication.markAppUnlocked();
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
						AutomationApplication.markAppUnlocked();
						finish();
					}

					@Override
					public void onAuthenticationError(int errorCode, @NonNull CharSequence errString)
					{
						super.onAuthenticationError(errorCode, errString);
						tvAppLockStatus.setText(errString);
						tvAppLockStatus.setTextColor(getResources().getColor(R.color.cyber_red));
					}
				});

		BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
				.setTitle(getString(R.string.appLockTitle))
				.setSubtitle(getString(R.string.appLockSubtitle))
				.setAllowedAuthenticators(authenticators)
				.build();
		prompt.authenticate(info);
	}

	@Override
	public void onBackPressed()
	{
		moveTaskToBack(true);
	}
}
