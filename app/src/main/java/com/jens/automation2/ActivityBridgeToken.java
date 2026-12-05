// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;

import com.jens.automation2.ui.OpsBannerView;
import com.jens.automation2.ui.OpsStatusChipView;
import com.jens.automation2.ui.OpsThemeHelper;

import java.util.concurrent.Executor;

/**
 * Biometric / device-credential gated bridge token manager.
 * Marks clipboard entries as sensitive (API 33+) and clears clipboard automatically after 30s.
 */
public class ActivityBridgeToken extends AppCompatActivity
{
	private static final long CLIPBOARD_AUTO_CLEAR_MS = 30_000L;

	private TextView tvTokenAuthState, tvTokenBackingInfo, tvLegacyBridgeWarning, tvPairingSnippet;
	private OpsBannerView bannerLegacyBridgeWarning;
	private OpsStatusChipView chipTokenGateStatus;
	private LinearLayout llTokenUnlockedArea;
	private EditText etBridgeTokenValue;
	private Button bCopyBridgeToken, bRotateBridgeToken, bSaveBridgeToken, bRetryTokenAuth, bToggleTokenMask, bCopyPairingSnippet;
	private CheckBox cbLegacyBridgeHeader;
	private boolean unlocked = false;
	private boolean tokenVisible = false;

	private final Handler mainHandler = new Handler(Looper.getMainLooper());
	private final Runnable clearClipRunnable = new Runnable()
	{
		@Override
		public void run()
		{
			clearClipboardSafely();
		}
	};

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		AutomationApplication.applyFlagSecureIfEnabled(this);
		AutomationApplication.applyTapjackingProtection(this);
		Settings.readFromPersistentStorage(this);
		Miscellaneous.setDisplayLanguage(this);
		OpsThemeHelper.applyTheme(this);
		setContentView(R.layout.activity_bridge_token);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		ImageButton bBack = findViewById(R.id.bBridgeTokenBack);
		if (bBack != null) bBack.setOnClickListener(v -> finish());

		tvTokenAuthState = findViewById(R.id.tvTokenAuthState);
		tvTokenBackingInfo = findViewById(R.id.tvTokenBackingInfo);
		tvLegacyBridgeWarning = findViewById(R.id.tvLegacyBridgeWarning);
		bannerLegacyBridgeWarning = findViewById(R.id.bannerLegacyBridgeWarning);
		chipTokenGateStatus = findViewById(R.id.chipTokenGateStatus);
		tvPairingSnippet = findViewById(R.id.tvPairingSnippet);
		llTokenUnlockedArea = findViewById(R.id.llTokenUnlockedArea);
		etBridgeTokenValue = findViewById(R.id.etBridgeTokenValue);
		bCopyBridgeToken = findViewById(R.id.bCopyBridgeToken);
		bRotateBridgeToken = findViewById(R.id.bRotateBridgeToken);
		bSaveBridgeToken = findViewById(R.id.bSaveBridgeToken);
		bRetryTokenAuth = findViewById(R.id.bRetryTokenAuth);
		bToggleTokenMask = findViewById(R.id.bToggleTokenMask);
		bCopyPairingSnippet = findViewById(R.id.bCopyPairingSnippet);
		cbLegacyBridgeHeader = findViewById(R.id.cbLegacyBridgeHeader);

		if (chipTokenGateStatus != null)
			chipTokenGateStatus.setStatus("LOCKED", OpsStatusChipView.Tone.WARNING, R.drawable.ic_ops_lock, false);

		if (bToggleTokenMask != null)
		{
			bToggleTokenMask.setOnClickListener(v -> {
				tokenVisible = !tokenVisible;
				etBridgeTokenValue.setTransformationMethod(tokenVisible
						? HideReturnsTransformationMethod.getInstance()
						: PasswordTransformationMethod.getInstance());
				etBridgeTokenValue.setSelection(etBridgeTokenValue.getText().length());
				bToggleTokenMask.setText(tokenVisible ? R.string.opsMask : R.string.opsReveal);
			});
		}
		if (bCopyPairingSnippet != null)
		{
			bCopyPairingSnippet.setOnClickListener(v -> {
				if (!unlocked) return;
				String token = etBridgeTokenValue.getText().toString().trim();
				int port = CallScreeningConfigStore.getConfiguredOrAllocatedBridgePort(ActivityBridgeToken.this);
				copySensitiveToken("export BRIDGE_TOKEN=\"" + token + "\"\npython3 ~/call_screener/bridge_server.py --port " + port);
			});
		}

		bRetryTokenAuth.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				authenticateUser();
			}
		});

		bCopyBridgeToken.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				if (!unlocked) return;
				copySensitiveToken(etBridgeTokenValue.getText().toString().trim());
			}
		});

		bRotateBridgeToken.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				if (!unlocked) return;
				char[] rotatedChars = BridgeSecurityStore.rotateBridgeTokenWithGrace(ActivityBridgeToken.this);
				String rotated = new String(rotatedChars);
				BridgeSigner.zeroChars(rotatedChars);
				etBridgeTokenValue.setText(rotated);
				updatePairingInfo(rotated);
				copySensitiveToken(rotated);
				Toast.makeText(ActivityBridgeToken.this, "Token rotated (5-minute grace window active).", Toast.LENGTH_LONG).show();
			}
		});

		bSaveBridgeToken.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				if (!unlocked) return;
				String updated = etBridgeTokenValue.getText().toString().trim();
				if (BridgeSecurityStore.setBridgeToken(ActivityBridgeToken.this, updated))
				{
					updatePairingInfo(updated);
					Toast.makeText(ActivityBridgeToken.this, R.string.bridgeTokenSaved, Toast.LENGTH_SHORT).show();
				}
				else
				{
					Toast.makeText(ActivityBridgeToken.this, R.string.tokenEmptyError, Toast.LENGTH_SHORT).show();
				}
			}
		});

		cbLegacyBridgeHeader.setChecked(Settings.allowLegacyBridgeTokenHeader);
		if (bannerLegacyBridgeWarning != null)
		{
			bannerLegacyBridgeWarning.setVisibility(Settings.allowLegacyBridgeTokenHeader ? View.VISIBLE : View.GONE);
			bannerLegacyBridgeWarning.bind(OpsBannerView.Severity.DANGER, getString(R.string.legacyBridgeHeaderWarning), null, null);
		}
		tvLegacyBridgeWarning.setVisibility(View.GONE);
		cbLegacyBridgeHeader.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener()
		{
			@Override
			public void onCheckedChanged(CompoundButton buttonView, boolean isChecked)
			{
				Settings.allowLegacyBridgeTokenHeader = isChecked;
				Settings.writeSettings(ActivityBridgeToken.this);
				if (bannerLegacyBridgeWarning != null)
				{
					bannerLegacyBridgeWarning.setVisibility(isChecked ? View.VISIBLE : View.GONE);
					bannerLegacyBridgeWarning.bind(OpsBannerView.Severity.DANGER, getString(R.string.legacyBridgeHeaderWarning), null, null);
				}
			}
		});

		authenticateUser();
	}

	private void authenticateUser()
	{
		BiometricManager bm = BiometricManager.from(this);
		int authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.DEVICE_CREDENTIAL;
		int canAuth = bm.canAuthenticate(authenticators);
		if (canAuth == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED || canAuth == BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE)
		{
			// Device has no screen lock / biometric hardware configured; warn user and unlock safely.
			onUnlocked(getString(R.string.tokenUnlockedNoDeviceLock));
			return;
		}

		Executor executor = ContextCompat.getMainExecutor(this);
		BiometricPrompt prompt = new BiometricPrompt(this, executor, new BiometricPrompt.AuthenticationCallback()
		{
			@Override
			public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result)
			{
				super.onAuthenticationSucceeded(result);
				onUnlocked(getString(R.string.tokenUnlockedSuccess));
			}

			@Override
			public void onAuthenticationError(int errorCode, @NonNull CharSequence errString)
			{
				super.onAuthenticationError(errorCode, errString);
				tvTokenAuthState.setText(getString(R.string.tokenAuthRequired) + " (" + errString + ")");
				tvTokenAuthState.setTextColor(OpsThemeHelper.resolveColor(ActivityBridgeToken.this, R.attr.opsDanger, 0xFFF85149));
				if (chipTokenGateStatus != null)
					chipTokenGateStatus.setStatus("LOCKED", OpsStatusChipView.Tone.DANGER, R.drawable.ic_ops_lock, false);
				bRetryTokenAuth.setVisibility(View.VISIBLE);
			}
		});

		BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
				.setTitle(getString(R.string.manageBridgeToken))
				.setSubtitle(getString(R.string.tokenBiometricSubtitle))
				.setAllowedAuthenticators(authenticators)
				.build();
		prompt.authenticate(info);
	}

	private void onUnlocked(String statusMsg)
	{
		unlocked = true;
		bRetryTokenAuth.setVisibility(View.GONE);
		llTokenUnlockedArea.setVisibility(View.VISIBLE);
		tvTokenAuthState.setText(statusMsg);
		tvTokenAuthState.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsSuccess, 0xFF3FB950));
		if (chipTokenGateStatus != null)
			chipTokenGateStatus.setStatus("UNLOCKED", OpsStatusChipView.Tone.SUCCESS, R.drawable.ic_ops_check, false);

		boolean ks = BridgeSecurityStore.isKeystoreBacked(this);
		boolean sb = BridgeSecurityStore.isStrongBoxBacked();
		long ageDays = BridgeSecurityStore.getTokenAgeDays(this);
		boolean trusted = CallScreeningConfigStore.isBridgeTrusted(this);
		tvTokenBackingInfo.setText("Keystore AES-256-GCM: " + (ks ? (sb ? "StrongBox Hardware" : "TEE Hardware") : "Unavailable")
				+ " • Age: " + ageDays + "d • Bridge: " + (trusted ? "TRUSTED" : "UNTRUSTED"));

		String token = BridgeSecurityStore.getBridgeToken(this);
		etBridgeTokenValue.setText(token);
		etBridgeTokenValue.setTransformationMethod(PasswordTransformationMethod.getInstance());
		updatePairingInfo(token);
	}

	private void updatePairingInfo(String token)
	{
		String masked = (token != null && token.length() >= 8)
				? token.substring(0, 4) + "••••" + token.substring(token.length() - 4)
				: "••••";
		int port = CallScreeningConfigStore.getConfiguredOrAllocatedBridgePort(this);
		tvPairingSnippet.setText(
				"# Termux Bridge v3 (Mutual HKDF-SHA256 + Anti-Squat Port)\n"
				+ "export BRIDGE_TOKEN=\"" + masked + "\"\n"
				+ "python3 ~/call_screener/bridge_server.py --port " + port
		);
	}

	private void copySensitiveToken(String token)
	{
		if (token == null || token.isEmpty())
			return;
		ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
		if (cm == null)
			return;

		ClipData clip = ClipData.newPlainText("Bridge Token", token);
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
		{
			PersistableBundle extras = new PersistableBundle();
			extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
			clip.getDescription().setExtras(extras);
		}
		else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
		{
			PersistableBundle extras = new PersistableBundle();
			extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
			clip.getDescription().setExtras(extras);
		}

		cm.setPrimaryClip(clip);
		mainHandler.removeCallbacks(clearClipRunnable);
		mainHandler.postDelayed(clearClipRunnable, CLIPBOARD_AUTO_CLEAR_MS);
		Toast.makeText(this, R.string.tokenCopiedAutoClear, Toast.LENGTH_SHORT).show();
	}

	private void clearClipboardSafely()
	{
		ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
		if (cm == null)
			return;
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
			cm.clearPrimaryClip();
		else
			cm.setPrimaryClip(ClipData.newPlainText("", ""));
	}

	@Override
	protected void onDestroy()
	{
		super.onDestroy();
		mainHandler.removeCallbacks(clearClipRunnable);
	}
}
