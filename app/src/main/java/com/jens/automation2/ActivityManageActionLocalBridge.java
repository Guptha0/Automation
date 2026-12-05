// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.Executors;

public class ActivityManageActionLocalBridge extends Activity
{
	private EditText etBridgeUrl, etBridgeJsonBody, etBridgeBranchKey, etBridgeExpectedValue;
	private RadioButton rbBridgeGet, rbBridgePost;
	private CheckBox chkBridgeAbortOnMismatch;
	private Button bBridgeTestEndpoint, bSaveLocalBridge;
	private TextView tvBridgeTestOutput;

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Miscellaneous.setDisplayLanguage(this);
		Miscellaneous.setUiTheme(this);
		setContentView(R.layout.activity_manage_action_local_bridge);

		etBridgeUrl = findViewById(R.id.etBridgeUrl);
		etBridgeJsonBody = findViewById(R.id.etBridgeJsonBody);
		etBridgeBranchKey = findViewById(R.id.etBridgeBranchKey);
		etBridgeExpectedValue = findViewById(R.id.etBridgeExpectedValue);
		rbBridgeGet = findViewById(R.id.rbBridgeGet);
		rbBridgePost = findViewById(R.id.rbBridgePost);
		chkBridgeAbortOnMismatch = findViewById(R.id.chkBridgeAbortOnMismatch);
		bBridgeTestEndpoint = findViewById(R.id.bBridgeTestEndpoint);
		bSaveLocalBridge = findViewById(R.id.bSaveLocalBridge);
		tvBridgeTestOutput = findViewById(R.id.tvBridgeTestOutput);

		etBridgeUrl.setText(LocalBridgeAction.DEFAULT_STATUS_URL);
		etBridgeBranchKey.setText(LocalBridgeAction.DEFAULT_BRANCH_KEY);
		etBridgeExpectedValue.setText(LocalBridgeAction.DEFAULT_BRANCH_VALUE);
		etBridgeJsonBody.setEnabled(false);

		rbBridgePost.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener()
		{
			@Override
			public void onCheckedChanged(CompoundButton buttonView, boolean isChecked)
			{
				etBridgeJsonBody.setEnabled(isChecked);
			}
		});

		Intent input = getIntent();
		if (input != null && input.hasExtra(ActivityManageRule.intentNameActionParameter1))
		{
			chkBridgeAbortOnMismatch.setChecked(input.getBooleanExtra(ActivityManageRule.intentNameActionParameter1, true));
		}
		if (input != null && input.hasExtra(ActivityManageRule.intentNameActionParameter2))
		{
			String[] parts = input.getStringExtra(ActivityManageRule.intentNameActionParameter2).split(Action.actionParameter2Split, -1);
			if (parts.length > 0 && !parts[0].isEmpty()) etBridgeUrl.setText(parts[0]);
			if (parts.length > 1 && LocalBridgeAction.METHOD_POST.equalsIgnoreCase(parts[1]))
			{
				rbBridgePost.setChecked(true);
				etBridgeJsonBody.setEnabled(true);
			}
			else
			{
				rbBridgeGet.setChecked(true);
			}
			if (parts.length > 2) etBridgeJsonBody.setText(parts[2]);
			if (parts.length > 3) etBridgeBranchKey.setText(parts[3]);
			if (parts.length > 4) etBridgeExpectedValue.setText(parts[4]);
		}

		bBridgeTestEndpoint.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				final String url = etBridgeUrl.getText().toString().trim();
				final String method = rbBridgePost.isChecked() ? LocalBridgeAction.METHOD_POST : LocalBridgeAction.METHOD_GET;
				final String body = etBridgeJsonBody.getText().toString();
				final String key = etBridgeBranchKey.getText().toString().trim();
				final String expected = etBridgeExpectedValue.getText().toString().trim();

				tvBridgeTestOutput.setVisibility(View.VISIBLE);
				tvBridgeTestOutput.setTextColor(getResources().getColor(R.color.cyber_amber));
				tvBridgeTestOutput.setText("Testing " + method + " " + url + "...");

				Executors.newSingleThreadExecutor().execute(new Runnable()
				{
					@Override
					public void run()
					{
						final LocalBridgeAction.BridgeResponse resp = LocalBridgeAction.executeHttp(ActivityManageActionLocalBridge.this, url, method, body);
						final String extracted = !key.isEmpty() ? LocalBridgeAction.extractJsonKey(resp.body, key) : null;
						runOnUiThread(new Runnable()
						{
							@Override
							public void run()
							{
								if (!resp.reachable)
								{
									tvBridgeTestOutput.setTextColor(getResources().getColor(R.color.cyber_red));
									tvBridgeTestOutput.setText("Offline / Error (HTTP " + resp.statusCode + "): " + resp.error);
								}
								else
								{
									boolean match = key.isEmpty() || (extracted != null && extracted.equalsIgnoreCase(expected));
									tvBridgeTestOutput.setTextColor(getResources().getColor(match ? R.color.cyber_green : R.color.cyber_amber));
									tvBridgeTestOutput.setText("HTTP " + resp.statusCode + " | Key(" + key + ")=" + extracted + "\nBody: " + resp.body);
								}
							}
						});
					}
				});
			}
		});

		bSaveLocalBridge.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				String url = etBridgeUrl.getText().toString().trim();
				if (url.isEmpty())
				{
					Toast.makeText(ActivityManageActionLocalBridge.this, R.string.urlTooShort, Toast.LENGTH_SHORT).show();
					return;
				}
				if (!LocalBridgeAction.isLoopbackUrl(url))
				{
					Toast.makeText(ActivityManageActionLocalBridge.this, "Only loopback URLs (http://127.0.0.1 or localhost) are allowed.", Toast.LENGTH_LONG).show();
					return;
				}
				String method = rbBridgePost.isChecked() ? LocalBridgeAction.METHOD_POST : LocalBridgeAction.METHOD_GET;
				String body = etBridgeJsonBody.getText().toString().trim();
				String branchKey = etBridgeBranchKey.getText().toString().trim();
				String expected = etBridgeExpectedValue.getText().toString().trim();

				String param2 = url + Action.actionParameter2Split
						+ method + Action.actionParameter2Split
						+ body + Action.actionParameter2Split
						+ branchKey + Action.actionParameter2Split
						+ expected;

				Intent result = new Intent();
				result.putExtra(ActivityManageRule.intentNameActionParameter1, chkBridgeAbortOnMismatch.isChecked());
				result.putExtra(ActivityManageRule.intentNameActionParameter2, param2);
				setResult(RESULT_OK, result);
				finish();
			}
		});
	}
}
