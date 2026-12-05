// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

public class ActivityManageActionTermuxCommand extends Activity
{
	private static final int REQ_TERMUX_PERM = 9301;

	private TextView tvTermuxPermStatus, tvTermuxPermGuide;
	private Button bTermuxCheckPermission, bSaveTermuxCommand;
	private EditText etTermuxScriptPath, etTermuxArguments;
	private CheckBox chkTermuxBackground;

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Miscellaneous.setDisplayLanguage(this);
		Miscellaneous.setUiTheme(this);
		setContentView(R.layout.activity_manage_action_termux_command);

		tvTermuxPermStatus = findViewById(R.id.tvTermuxPermStatus);
		tvTermuxPermGuide = findViewById(R.id.tvTermuxPermGuide);
		bTermuxCheckPermission = findViewById(R.id.bTermuxCheckPermission);
		bSaveTermuxCommand = findViewById(R.id.bSaveTermuxCommand);
		etTermuxScriptPath = findViewById(R.id.etTermuxScriptPath);
		etTermuxArguments = findViewById(R.id.etTermuxArguments);
		chkTermuxBackground = findViewById(R.id.chkTermuxBackground);

		etTermuxScriptPath.setText(TermuxCommandAction.DEFAULT_SCRIPT_PATH);
		chkTermuxBackground.setChecked(true);

		Intent input = getIntent();
		if (input != null && input.hasExtra(ActivityManageRule.intentNameActionParameter1))
		{
			chkTermuxBackground.setChecked(input.getBooleanExtra(ActivityManageRule.intentNameActionParameter1, true));
		}
		if (input != null && input.hasExtra(ActivityManageRule.intentNameActionParameter2))
		{
			String[] parts = input.getStringExtra(ActivityManageRule.intentNameActionParameter2).split(Action.actionParameter2Split, -1);
			if (parts.length > 0 && !parts[0].isEmpty()) etTermuxScriptPath.setText(parts[0]);
			if (parts.length > 1) etTermuxArguments.setText(parts[1]);
		}

		bTermuxCheckPermission.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				if (!TermuxCommandAction.isTermuxInstalled(ActivityManageActionTermuxCommand.this))
				{
					new AlertDialog.Builder(ActivityManageActionTermuxCommand.this)
							.setTitle("Termux Not Detected")
							.setMessage("Package com.termux was not found. Install Termux (F-Droid/GitHub release) and enable allow-external-apps = true in ~/.termux/termux.properties.")
							.setPositiveButton("OK", null)
							.show();
					return;
				}

				if (!TermuxCommandAction.hasRunCommandPermission(ActivityManageActionTermuxCommand.this))
				{
					if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
						requestPermissions(new String[]{TermuxCommandAction.PERMISSION_RUN_COMMAND}, REQ_TERMUX_PERM);
				}
				else
				{
					Toast.makeText(ActivityManageActionTermuxCommand.this, "com.termux.permission.RUN_COMMAND is already granted!", Toast.LENGTH_SHORT).show();
				}
				refreshPermissionStatus();
			}
		});

		bSaveTermuxCommand.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				String scriptPath = etTermuxScriptPath.getText().toString().trim();
				String normalized = TermuxCommandAction.validateAndNormalizeScriptPath(scriptPath);
				if (normalized == null)
				{
					Toast.makeText(ActivityManageActionTermuxCommand.this,
							"Script must be a .sh file inside " + TermuxCommandAction.ALLOWED_SCRIPT_DIR + "/",
							Toast.LENGTH_LONG).show();
					return;
				}
				String rawArgs = etTermuxArguments.getText().toString().trim();
				if (TermuxCommandAction.containsUnsafeShellChars(rawArgs))
				{
					Toast.makeText(ActivityManageActionTermuxCommand.this,
							"Arguments contain unsafe shell metacharacters (;|&`$()<>\\).",
							Toast.LENGTH_LONG).show();
					return;
				}
				String param2 = normalized + Action.actionParameter2Split + rawArgs;

				Intent result = new Intent();
				result.putExtra(ActivityManageRule.intentNameActionParameter1, chkTermuxBackground.isChecked());
				result.putExtra(ActivityManageRule.intentNameActionParameter2, param2);
				setResult(RESULT_OK, result);
				finish();
			}
		});

		refreshPermissionStatus();
	}

	@Override
	protected void onResume()
	{
		super.onResume();
		refreshPermissionStatus();
	}

	private void refreshPermissionStatus()
	{
		boolean installed = TermuxCommandAction.isTermuxInstalled(this);
		boolean granted = TermuxCommandAction.hasRunCommandPermission(this);

		if (!installed)
		{
			tvTermuxPermStatus.setText("Termux (com.termux): NOT INSTALLED");
			tvTermuxPermStatus.setTextColor(getResources().getColor(R.color.cyber_red));
			tvTermuxPermGuide.setText("Install Termux (F-Droid / GitHub build), then add 'allow-external-apps = true' to ~/.termux/termux.properties.");
		}
		else if (granted)
		{
			tvTermuxPermStatus.setText("com.termux.permission.RUN_COMMAND: GRANTED");
			tvTermuxPermStatus.setTextColor(getResources().getColor(R.color.cyber_green));
			tvTermuxPermGuide.setText("Ready. Ensure ~/.termux/termux.properties contains 'allow-external-apps = true' and your script has chmod +x.");
		}
		else
		{
			tvTermuxPermStatus.setText("com.termux.permission.RUN_COMMAND: NOT GRANTED");
			tvTermuxPermStatus.setTextColor(getResources().getColor(R.color.cyber_red));
			tvTermuxPermGuide.setText("Tap 'Check / Grant' above. On Android 14+, you can also enable it under App Info -> Permissions -> Additional permissions -> Run commands in Termux environment.");
		}
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults)
	{
		if (requestCode == REQ_TERMUX_PERM)
		{
			refreshPermissionStatus();
			if (grantResults.length == 0 || grantResults[0] != PackageManager.PERMISSION_GRANTED)
			{
				new AlertDialog.Builder(this)
						.setTitle("Grant Termux Permission")
						.setMessage("Android did not grant com.termux.permission.RUN_COMMAND automatically. Open Automation App Info to grant 'Run commands in Termux environment' manually?")
						.setPositiveButton("Open App Info", new DialogInterface.OnClickListener()
						{
							@Override
							public void onClick(DialogInterface dialog, int which)
							{
								Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
								intent.setData(Uri.parse("package:" + getPackageName()));
								startActivity(intent);
							}
						})
						.setNegativeButton("Cancel", null)
						.show();
			}
		}
	}
}
