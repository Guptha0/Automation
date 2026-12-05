// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

/**
 * First-run legal & call-recording disclosure acknowledgement gate.
 */
public class ActivityConsent extends Activity
{
	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_consent);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		final CheckBox cbDisclosureEnabled = findViewById(R.id.cbDisclosureEnabled);
		final TextView tvDisclosureOffWarning = findViewById(R.id.tvDisclosureOffWarning);
		final EditText etDisclosureText = findViewById(R.id.etDisclosureText);
		final CheckBox cbAcceptLegalConsent = findViewById(R.id.cbAcceptLegalConsent);
		Button bConfirmLegalConsent = findViewById(R.id.bConfirmLegalConsent);

		cbDisclosureEnabled.setChecked(Settings.callScreeningDisclosureEnabled);
		tvDisclosureOffWarning.setVisibility(Settings.callScreeningDisclosureEnabled ? View.GONE : View.VISIBLE);
		etDisclosureText.setText(Settings.callScreeningDisclosureText != null && !Settings.callScreeningDisclosureText.isEmpty()
				? Settings.callScreeningDisclosureText
				: Settings.default_callScreeningDisclosureText);
		cbAcceptLegalConsent.setChecked(Settings.callScreeningConsentAccepted);

		cbDisclosureEnabled.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener()
		{
			@Override
			public void onCheckedChanged(CompoundButton buttonView, boolean isChecked)
			{
				tvDisclosureOffWarning.setVisibility(isChecked ? View.GONE : View.VISIBLE);
			}
		});

		bConfirmLegalConsent.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				if (!cbAcceptLegalConsent.isChecked())
				{
					Toast.makeText(ActivityConsent.this, R.string.mustAcknowledgeConsent, Toast.LENGTH_LONG).show();
					return;
				}
				Settings.callScreeningConsentAccepted = true;
				Settings.callScreeningDisclosureEnabled = cbDisclosureEnabled.isChecked();
				String text = etDisclosureText.getText().toString().trim();
				Settings.callScreeningDisclosureText = text.isEmpty() ? Settings.default_callScreeningDisclosureText : text;
				Settings.writeSettings(ActivityConsent.this);
				setResult(RESULT_OK);
				finish();
			}
		});
	}
}
