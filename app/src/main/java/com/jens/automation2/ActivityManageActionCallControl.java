// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

public class ActivityManageActionCallControl extends Activity
{
	public static final String EXTRA_MODE = "callControlMode";
	public static final String MODE_ANSWER = "answer";
	public static final String MODE_SPEAKERPHONE = "speakerphone";

	private static final int REQ_PERM = 9201;

	private String mode = MODE_ANSWER;
	private TextView tvCallControlTitle, tvCallControlPermStatus, tvAnswerDelayValue;
	private Button bCallControlGrantPerm, bSaveCallControl;
	private LinearLayout llAnswerDelaySection, llSpeakerphoneSection;
	private SeekBar sbAnswerDelay;
	private CheckBox chkSpeakerphoneEnable;
	private RadioButton rbAudioModeInCommunication, rbAudioModeInCall;

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Miscellaneous.setDisplayLanguage(this);
		Miscellaneous.setUiTheme(this);
		setContentView(R.layout.activity_manage_action_call_control);

		tvCallControlTitle = findViewById(R.id.tvCallControlTitle);
		tvCallControlPermStatus = findViewById(R.id.tvCallControlPermStatus);
		tvAnswerDelayValue = findViewById(R.id.tvAnswerDelayValue);
		bCallControlGrantPerm = findViewById(R.id.bCallControlGrantPerm);
		bSaveCallControl = findViewById(R.id.bSaveCallControl);
		llAnswerDelaySection = findViewById(R.id.llAnswerDelaySection);
		llSpeakerphoneSection = findViewById(R.id.llSpeakerphoneSection);
		sbAnswerDelay = findViewById(R.id.sbAnswerDelay);
		chkSpeakerphoneEnable = findViewById(R.id.chkSpeakerphoneEnable);
		rbAudioModeInCommunication = findViewById(R.id.rbAudioModeInCommunication);
		rbAudioModeInCall = findViewById(R.id.rbAudioModeInCall);

		Intent input = getIntent();
		if (input != null && input.hasExtra(EXTRA_MODE))
			mode = input.getStringExtra(EXTRA_MODE);

		if (MODE_SPEAKERPHONE.equals(mode))
		{
			tvCallControlTitle.setText(R.string.actionSpeakerphoneRouting);
			llAnswerDelaySection.setVisibility(View.GONE);
			llSpeakerphoneSection.setVisibility(View.VISIBLE);

			if (input != null && input.hasExtra(ActivityManageRule.intentNameActionParameter1))
				chkSpeakerphoneEnable.setChecked(input.getBooleanExtra(ActivityManageRule.intentNameActionParameter1, true));
			if (input != null && input.hasExtra(ActivityManageRule.intentNameActionParameter2))
			{
				try
				{
					int audioMode = Integer.parseInt(input.getStringExtra(ActivityManageRule.intentNameActionParameter2).trim());
					if (audioMode == CallControlAction.AUDIO_MODE_IN_CALL)
						rbAudioModeInCall.setChecked(true);
					else
						rbAudioModeInCommunication.setChecked(true);
				}
				catch (Exception ignored) {}
			}
		}
		else
		{
			tvCallControlTitle.setText(R.string.actionAnswerPhoneCall);
			llAnswerDelaySection.setVisibility(View.VISIBLE);
			llSpeakerphoneSection.setVisibility(View.GONE);

			int delay = 1;
			if (input != null && input.hasExtra(ActivityManageRule.intentNameActionParameter2))
			{
				try
				{
					delay = CallControlAction.clampAnswerDelaySeconds(
							Integer.parseInt(input.getStringExtra(ActivityManageRule.intentNameActionParameter2).trim())
					);
				}
				catch (Exception ignored) {}
			}
			sbAnswerDelay.setProgress(delay);
			updateDelayLabel(delay);
		}

		sbAnswerDelay.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener()
		{
			@Override
			public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser)
			{
				updateDelayLabel(progress);
			}

			@Override
			public void onStartTrackingTouch(SeekBar seekBar) {}

			@Override
			public void onStopTrackingTouch(SeekBar seekBar) {}
		});

		bCallControlGrantPerm.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				String perm = MODE_SPEAKERPHONE.equals(mode)
						? Manifest.permission.MODIFY_AUDIO_SETTINGS
						: Manifest.permission.ANSWER_PHONE_CALLS;
				if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
					requestPermissions(new String[]{perm}, REQ_PERM);
			}
		});

		bSaveCallControl.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				Intent result = new Intent();
				if (MODE_SPEAKERPHONE.equals(mode))
				{
					result.putExtra(ActivityManageRule.intentNameActionParameter1, chkSpeakerphoneEnable.isChecked());
					int audioMode = rbAudioModeInCall.isChecked()
							? CallControlAction.AUDIO_MODE_IN_CALL
							: CallControlAction.AUDIO_MODE_IN_COMMUNICATION;
					result.putExtra(ActivityManageRule.intentNameActionParameter2, String.valueOf(audioMode));
				}
				else
				{
					result.putExtra(ActivityManageRule.intentNameActionParameter1, true);
					result.putExtra(ActivityManageRule.intentNameActionParameter2, String.valueOf(sbAnswerDelay.getProgress()));
				}
				setResult(RESULT_OK, result);
				finish();
			}
		});

		refreshPermissionStatus();
	}

	private void updateDelayLabel(int seconds)
	{
		tvAnswerDelayValue.setText("Answer Delay: " + seconds + (seconds == 1 ? " second" : " seconds"));
	}

	private void refreshPermissionStatus()
	{
		String perm = MODE_SPEAKERPHONE.equals(mode)
				? Manifest.permission.MODIFY_AUDIO_SETTINGS
				: Manifest.permission.ANSWER_PHONE_CALLS;
		boolean granted = ActivityPermissions.havePermission(perm, this);
		if (granted)
		{
			tvCallControlPermStatus.setText(perm + ": GRANTED");
			tvCallControlPermStatus.setTextColor(getResources().getColor(R.color.cyber_green));
			bCallControlGrantPerm.setVisibility(View.GONE);
		}
		else
		{
			tvCallControlPermStatus.setText(perm + ": MISSING");
			tvCallControlPermStatus.setTextColor(getResources().getColor(R.color.cyber_red));
			bCallControlGrantPerm.setVisibility(View.VISIBLE);
		}
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults)
	{
		if (requestCode == REQ_PERM)
		{
			refreshPermissionStatus();
			if (grantResults.length > 0 && grantResults[0] != PackageManager.PERMISSION_GRANTED)
				Toast.makeText(this, "Permission denied; rule may fail at runtime.", Toast.LENGTH_SHORT).show();
		}
	}
}
