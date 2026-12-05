package com.jens.automation2;

import android.Manifest;
import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TableRow;
import android.widget.Toast;

import androidx.annotation.NonNull;

import static com.jens.automation2.Trigger.triggerParameter2Split;

public class ActivityManageTriggerPhoneCall extends Activity
{
    public static Trigger editedPhoneCallTrigger;
    boolean edit = false;
    public static Trigger resultingTrigger;
    ProgressDialog progressDialog = null;
    protected final static int requestCodeForContactsPermissions = 2345;
    protected final static int requestCodeForUnknownContactsPermission = 2346;
    protected final static int requestCodeGetContact = 3235;

    EditText etTriggerPhoneCallPhoneNumber;
    RadioButton rbTriggerPhoneCallStateRinging, rbTriggerPhoneCallStateStarted, rbTriggerPhoneCallStateStopped, rbTriggerPhoneCallStateMissed;
    RadioButton rbTriggerPhoneCallDirectionAny, rbTriggerPhoneCallDirectionIncoming, rbTriggerPhoneCallDirectionOutgoing;
    RadioGroup rgTriggerPhoneCallFilterMode;
    RadioButton rbTriggerPhoneCallFilterAll, rbTriggerPhoneCallFilterUnknown, rbTriggerPhoneCallFilterSpecific;
    TableRow trSpecificPhoneNumberRow, trSpecificPhoneNumberHintRow, trSpecificPhoneNumberContactsRow;
    Button bSaveTriggerPhoneCall, bTriggerPhoneCallImportFromContacts;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        Miscellaneous.setDisplayLanguage(this);
        Miscellaneous.setUiTheme(this);
        setContentView(R.layout.activity_manage_trigger_phone_call);

        etTriggerPhoneCallPhoneNumber = (EditText)findViewById(R.id.etTriggerPhoneCallPhoneNumber);
        rbTriggerPhoneCallStateRinging = (RadioButton)findViewById(R.id.rbTriggerPhoneCallStateRinging);
        rbTriggerPhoneCallStateStarted = (RadioButton)findViewById(R.id.rbTriggerPhoneCallStateStarted);
        rbTriggerPhoneCallStateStopped = (RadioButton)findViewById(R.id.rbTriggerPhoneCallStateStopped);
        rbTriggerPhoneCallStateMissed = (RadioButton)findViewById(R.id.rbTriggerPhoneCallStateMissed);
        rbTriggerPhoneCallDirectionAny = (RadioButton)findViewById(R.id.rbTriggerPhoneCallDirectionAny);
        rbTriggerPhoneCallDirectionIncoming = (RadioButton)findViewById(R.id.rbTriggerPhoneCallDirectionIncoming);
        rbTriggerPhoneCallDirectionOutgoing = (RadioButton)findViewById(R.id.rbTriggerPhoneCallDirectionOutgoing);
        rgTriggerPhoneCallFilterMode = (RadioGroup) findViewById(R.id.rgTriggerPhoneCallFilterMode);
        rbTriggerPhoneCallFilterAll = (RadioButton) findViewById(R.id.rbTriggerPhoneCallFilterAll);
        rbTriggerPhoneCallFilterUnknown = (RadioButton) findViewById(R.id.rbTriggerPhoneCallFilterUnknown);
        rbTriggerPhoneCallFilterSpecific = (RadioButton) findViewById(R.id.rbTriggerPhoneCallFilterSpecific);
        trSpecificPhoneNumberRow = (TableRow) findViewById(R.id.trSpecificPhoneNumberRow);
        trSpecificPhoneNumberHintRow = (TableRow) findViewById(R.id.trSpecificPhoneNumberHintRow);
        trSpecificPhoneNumberContactsRow = (TableRow) findViewById(R.id.trSpecificPhoneNumberContactsRow);
        bTriggerPhoneCallImportFromContacts = (Button) findViewById(R.id.bTriggerPhoneCallImportFromContacts);
        bSaveTriggerPhoneCall = (Button) findViewById(R.id.bSaveTriggerPhoneCall);

        rgTriggerPhoneCallFilterMode.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener()
        {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId)
            {
                updateFilterModeVisibility();
                if (checkedId == R.id.rbTriggerPhoneCallFilterUnknown
                        && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                        && !ActivityPermissions.havePermission(Manifest.permission.READ_CONTACTS, ActivityManageTriggerPhoneCall.this))
                {
                    requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, requestCodeForUnknownContactsPermission);
                }
            }
        });

        bSaveTriggerPhoneCall.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                StringBuilder tp2Result = new StringBuilder();

                if(rbTriggerPhoneCallStateRinging.isChecked())
                    tp2Result.append(Trigger.triggerPhoneCallStateRinging);
                else if(rbTriggerPhoneCallStateStarted.isChecked())
                    tp2Result.append(Trigger.triggerPhoneCallStateStarted);
                else if(rbTriggerPhoneCallStateStopped.isChecked())
                    tp2Result.append(Trigger.triggerPhoneCallStateStopped);
                else if(rbTriggerPhoneCallStateMissed != null && rbTriggerPhoneCallStateMissed.isChecked())
                    tp2Result.append(Trigger.triggerPhoneCallStateMissed);

                tp2Result.append(triggerParameter2Split);

                if(rbTriggerPhoneCallDirectionAny.isChecked())
                    tp2Result.append(Trigger.triggerPhoneCallDirectionAny);
                else if(rbTriggerPhoneCallDirectionIncoming.isChecked())
                    tp2Result.append(Trigger.triggerPhoneCallDirectionIncoming);
                else if(rbTriggerPhoneCallDirectionOutgoing.isChecked())
                    tp2Result.append(Trigger.triggerPhoneCallDirectionOutgoing);

                tp2Result.append(triggerParameter2Split);

                if (rbTriggerPhoneCallFilterUnknown.isChecked())
                {
                    tp2Result.append(Trigger.triggerPhoneCallNumberUnknown);
                }
                else if (rbTriggerPhoneCallFilterSpecific.isChecked())
                {
                    String entered = etTriggerPhoneCallPhoneNumber.getText() != null
                            ? etTriggerPhoneCallPhoneNumber.getText().toString().trim()
                            : "";
                    if (entered.isEmpty())
                    {
                        Toast.makeText(ActivityManageTriggerPhoneCall.this, getResources().getString(R.string.enterPhoneNumber), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    tp2Result.append(entered);
                }
                else
                {
                    tp2Result.append(Trigger.triggerPhoneCallNumberAny);
                }

                if(edit && editedPhoneCallTrigger != null)
                {
                    editedPhoneCallTrigger.setTriggerParameter(false);
                    editedPhoneCallTrigger.setTriggerParameter2(tp2Result.toString());
                    resultingTrigger = editedPhoneCallTrigger;
                    ActivityManageTriggerPhoneCall.this.setResult(RESULT_OK);
                }
                else
                {
                    Intent data = new Intent();
                    data.putExtra(ActivityManageRule.intentNameTriggerParameter1, false);
                    data.putExtra(ActivityManageRule.intentNameTriggerParameter2, tp2Result.toString());
                    ActivityManageTriggerPhoneCall.this.setResult(RESULT_OK, data);
                }

                finish();
            }
        });

        bTriggerPhoneCallImportFromContacts.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View view)
            {
                if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !ActivityPermissions.havePermission(Manifest.permission.READ_CONTACTS, ActivityManageTriggerPhoneCall.this))
                {
                    requestPermissions(Manifest.permission.READ_CONTACTS);
                }
                else
                    openContactsDialogue();
            }
        });

        Intent i = getIntent();
        if(i.getBooleanExtra("edit", false))
        {
            edit = true;
            loadValuesIntoGui();
        }
        updateFilterModeVisibility();
    }

    private void updateFilterModeVisibility()
    {
        int vis = rbTriggerPhoneCallFilterSpecific.isChecked() ? View.VISIBLE : View.GONE;
        trSpecificPhoneNumberRow.setVisibility(vis);
        trSpecificPhoneNumberHintRow.setVisibility(vis);
        trSpecificPhoneNumberContactsRow.setVisibility(vis);
    }

    protected void requestPermissions(String... requiredPermissions)
    {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && requiredPermissions.length > 0)
        {
            requestPermissions(requiredPermissions, requestCodeForContactsPermissions);
        }
    }

    private void openContactsDialogue()
    {
        Intent intent = new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
        startActivityForResult(intent, requestCodeGetContact);
    }

    private void loadValuesIntoGui()
    {
        if (editedPhoneCallTrigger == null || editedPhoneCallTrigger.getTriggerParameter2() == null)
            return;

        String[] parts = editedPhoneCallTrigger.getTriggerParameter2().split(triggerParameter2Split, -1);
        if (parts.length < 3)
            return;

        if(parts[0].equals(Trigger.triggerPhoneCallStateRinging))
            rbTriggerPhoneCallStateRinging.setChecked(true);
        else if(parts[0].equals(Trigger.triggerPhoneCallStateStarted))
            rbTriggerPhoneCallStateStarted.setChecked(true);
        else if(parts[0].equals(Trigger.triggerPhoneCallStateStopped))
            rbTriggerPhoneCallStateStopped.setChecked(true);
        else if(parts[0].equals(Trigger.triggerPhoneCallStateMissed) && rbTriggerPhoneCallStateMissed != null)
            rbTriggerPhoneCallStateMissed.setChecked(true);

        if(parts[1].equals(Trigger.triggerPhoneCallDirectionAny))
            rbTriggerPhoneCallDirectionAny.setChecked(true);
        else if(parts[1].equals(Trigger.triggerPhoneCallDirectionIncoming))
            rbTriggerPhoneCallDirectionIncoming.setChecked(true);
        else if(parts[1].equals(Trigger.triggerPhoneCallDirectionOutgoing))
            rbTriggerPhoneCallDirectionOutgoing.setChecked(true);

        if (parts[2].equals(Trigger.triggerPhoneCallNumberAny) || parts[2].equals("*") || parts[2].isEmpty())
        {
            rbTriggerPhoneCallFilterAll.setChecked(true);
        }
        else if (parts[2].equals(Trigger.triggerPhoneCallNumberUnknown))
        {
            rbTriggerPhoneCallFilterUnknown.setChecked(true);
        }
        else
        {
            rbTriggerPhoneCallFilterSpecific.setChecked(true);
            etTriggerPhoneCallPhoneNumber.setText(parts[2]);
        }
        updateFilterModeVisibility();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data)
    {
        if(requestCode == requestCodeGetContact && resultCode == Activity.RESULT_OK && data != null && data.getData() != null)
        {
            Uri uri = data.getData();
            try (Cursor cursor = ActivityManageTriggerPhoneCall.this.getContentResolver().query(uri, null, null, null, null))
            {
                if (cursor != null && cursor.moveToFirst())
                {
                    int phoneIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER);
                    if (phoneIndex >= 0)
                    {
                        String phoneNo = cursor.getString(phoneIndex);
                        rbTriggerPhoneCallFilterSpecific.setChecked(true);
                        etTriggerPhoneCallPhoneNumber.setText(phoneNo);
                    }
                }
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults)
    {
        if(requestCode == requestCodeForContactsPermissions)
        {
            for(int i=0; i<permissions.length; i++)
            {
                if(permissions[i].equals(Manifest.permission.READ_CONTACTS) && grantResults[i] == PackageManager.PERMISSION_GRANTED)
                {
                    openContactsDialogue();
                }
            }
        }
        else if (requestCode == requestCodeForUnknownContactsPermission)
        {
            if (grantResults.length > 0 && grantResults[0] != PackageManager.PERMISSION_GRANTED)
            {
                Toast.makeText(this, "READ_CONTACTS is required to distinguish saved vs. unknown callers.", Toast.LENGTH_LONG).show();
            }
        }
    }
}
