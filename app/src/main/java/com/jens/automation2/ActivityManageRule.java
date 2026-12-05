package com.jens.automation2;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.util.Linkify;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.View.OnTouchListener;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.AdapterView.OnItemClickListener;
import android.widget.AdapterView.OnItemLongClickListener;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.CompoundButton.OnCheckedChangeListener;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.RequiresApi;

import com.jens.automation2.Action.Action_Enum;
import com.jens.automation2.Trigger.Trigger_Enum;
import com.jens.automation2.receivers.NfcReceiver;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;

public class ActivityManageRule extends Activity
{
	final static String activityDetectionClassPath = "com.jens.automation2.receivers.ActivityDetectionReceiver";
	public final static String intentNameTriggerParameter1 = "triggerParameter1";
	public final static String intentNameTriggerParameter2 = "triggerParameter2";
	public final static String intentNameActionParameter1 = "actionParameter1";
	public final static String intentNameActionParameter2 = "actionParameter2";

	public Context context;
	Button cmdTriggerAdd, cmdActionAdd, cmdSaveRule;
	ListView triggerListView, actionListView;
	EditText etRuleName;
	CheckBox chkRuleActive, chkRuleToggle;
	static ActivityManageRule instance = null;
	ImageView imageHelpButton;
	
	static ProgressDialog progressDialog = null;
	
	static Trigger_Enum triggerType;
	static PointOfInterest triggerPoi;
	static String triggerProcess;
	static int triggerBattery;
	static double triggerSpeed;
	static double triggerNoise;

	static boolean newRule;
	
	static Trigger newTrigger;
	static Action newAction;
	
	Rule ruleToEdit = null;

	ArrayAdapter<Trigger> triggerListViewAdapter;
	ArrayAdapter<Action> actionListViewAdapter;

	int editIndex = 0;

	final static int requestCodeActionTriggerUrlAdd = 1000;
	final static int requestCodeActionTriggerUrlEdit = 1001;
	final static int requestCodeTriggerTimeframeAdd = 2000;
	final static int requestCodeTriggerTimeframeEdit = 2001;
	final static int requestCodeActionStartActivityAdd = 3000;
	final static int requestCodeActionStartActivityEdit = 3001;
	final static int requestCodeTriggerNfcTagAdd = 4000;
	final static int requestCodeTriggerNfcTagEdit = 4001;
	final static int requestCodeActionSpeakTextAdd = 5101;
	final static int requestCodeActionSpeakTextEdit = 5102;
	final static int requestCodeTriggerBluetoothAdd = 6000;
	final static int requestCodeTriggerBluetoothEdit = 6001;
	final static int requestCodeActionScreenBrightnessAdd = 401;
	final static int requestCodeActionScreenBrightnessEdit = 402;
	final static int requestCodeTriggerDeviceOrientationAdd = 301;
	final static int requestCodeTriggerDeviceOrientationEdit = 302;
	final static int requestCodeTriggerNotificationAdd = 8000;
	final static int requestCodeTriggerNotificationEdit = 8001;
	final static int requestCodeActionPlaySoundAdd = 501;
	final static int requestCodeActionPlaySoundEdit = 502;
	final static int requestCodeTriggerPhoneCallAdd = 601;
	final static int requestCodeTriggerPhoneCallEdit = 602;
	final static int requestCodeTriggerProfileAdd = 603;
	final static int requestCodeTriggerProfileEdit = 604;
	final static int requestCodeTriggerWifiAdd = 723;
	final static int requestCodeTriggerWifiEdit = 724;
	final static int requestCodeActionSendTextMessageAdd = 5001;
	final static int requestCodeActionSendTextMessageEdit = 5002;
	final static int requestCodeActionVibrateAdd = 801;
	final static int requestCodeActionVibrateEdit = 802;
	final static int requestCodeActionCreateNotificationAdd = 803;
	final static int requestCodeActionCreateNotificationEdit = 804;
	final static int requestCodeActionCloseNotificationAdd = 805;
	final static int requestCodeActionCloseNotificationEdit = 806;
	final static int requestCodeActionControlMediaAdd = 807;
	final static int requestCodeActionControlMediaEdit = 808;
	final static int requestCodeTriggerBroadcastReceivedAdd = 809;
	final static int requestCodeTriggerBroadcastReceivedEdit = 810;
	final static int requestCodeActionSendBroadcastAdd = 811;
	final static int requestCodeActionSendBroadcastEdit = 812;
	final static int requestCodeActionRunExecutableAdd = 813;
	final static int requestCodeActionRunExecutableEdit = 814;
	final static int requestCodeActionSetWifiAdd = 815;
	final static int requestCodeActionSetWifiEdit = 816;
	final static int requestCodeTriggerTetheringAdd = 817;
	final static int requestCodeTriggerTetheringEdit = 818;
	final static int requestCodeActionWakeLockAdd = 819;
	final static int requestCodeActionWakeLockEdit = 820;
	final static int requestCodeTriggerSubSystemStateAdd = 821;
	final static int requestCodeTriggerSubSystemStateEdit = 822;
	final static int requestCodeActionMakePhoneCallAdd = 823;
	final static int requestCodeActionMakePhoneCallEdit = 824;
	final static int requestCodeActionSetVariableAdd = 825;
	final static int requestCodeActionSetVariableEdit = 826;
	final static int requestCodeTriggerCheckVariableAdd = 827;
	final static int requestCodeTriggerCheckVariableEdit = 828;
	final static int requestCodeActionCopyTextToClipboardAdd = 829;
	final static int requestCodeActionCopyTextToClipboardEdit = 830;
	final static int requestCodeActionSetLocationServiceAdd = 831;
	final static int requestCodeActionSetLocationServiceEdit = 832;
	final static int requestCodeTriggerCalendarEventAdd = 833;
	final static int requestCodeTriggerCalendarEventEdit = 834;
	final static int requestCodeTriggerChargingAdd = 835;
	final static int requestCodeTriggerChargingEdit = 836;
    final static int requestCodeTriggerProximityAdd = 837;
    final static int requestCodeTriggerProximityEdit = 838;
    final static int requestCodeActionSetSystemSettingAdd = 839;
    final static int requestCodeActionSetSystemSettingEdit = 840;
    final static int requestCodeActionAnswerPhoneCallAdd = 841;
    final static int requestCodeActionAnswerPhoneCallEdit = 842;
    final static int requestCodeActionSpeakerphoneAdd = 843;
    final static int requestCodeActionSpeakerphoneEdit = 844;
    final static int requestCodeActionLocalBridgeAdd = 845;
    final static int requestCodeActionLocalBridgeEdit = 846;
    final static int requestCodeActionTermuxCommandAdd = 847;
    final static int requestCodeActionTermuxCommandEdit = 848;
    private static final int REQ_SENSITIVE_SAVE_CONFIRM = 9420;

	public static ActivityManageRule getInstance()
	{
		if(instance == null)
			instance = new ActivityManageRule();
		
		return instance;
	}

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Miscellaneous.setDisplayLanguage(this);
		Miscellaneous.setUiTheme(this);
		setContentView(R.layout.activity_manage_specific_rule);

		context = this;
		instance = this;
		
		cmdTriggerAdd = (Button)findViewById(R.id.cmdTriggerAdd);
		cmdActionAdd = (Button)findViewById(R.id.cmdActionAdd);
		triggerListView = (ListView)findViewById(R.id.lvTriggerListView);
		actionListView = (ListView)findViewById(R.id.lvActionListView);
		etRuleName = (EditText)findViewById(R.id.etRuleName);
		cmdSaveRule = (Button)findViewById(R.id.cmdSaveRule);
		chkRuleActive = (CheckBox)findViewById(R.id.chkRuleActive);
		chkRuleToggle = (CheckBox)findViewById(R.id.chkRuleToggle);
		imageHelpButton = (ImageView)findViewById(R.id.imageHelpButton);
		
		//decide if it will be created anew or loaded to edit an existing one
		if(getIntent().hasExtra(ActivityMainRules.intentNameRuleName))
		{
			// change existing rule
			Miscellaneous.logEvent("i", "Rule", "Cache not empty, assuming change request.", 3);
			newRule = false;
			ruleToEdit = Rule.getByName(getIntent().getStringExtra(ActivityMainRules.intentNameRuleName));
			triggerListViewAdapter = new ArrayAdapter<Trigger>(this, R.layout.text_view_for_poi_listview_mediumtextsize, ruleToEdit.getTriggerSet());
			actionListViewAdapter = new ArrayAdapter<Action>(this, R.layout.text_view_for_poi_listview_mediumtextsize, ruleToEdit.getActionSet());
			loadVariablesIntoGui();
		}
		else
		{
			// new rule
			Miscellaneous.logEvent("i", "Rule", "Cache empty, assuming create request.", 3);
			newRule = true;
			ruleToEdit = new Rule();
			ruleToEdit.setTriggerSet(new ArrayList<Trigger>());
			ruleToEdit.setActionSet(new ArrayList<Action>());
			triggerListViewAdapter = new ArrayAdapter<Trigger>(this, R.layout.text_view_for_poi_listview_mediumtextsize, ruleToEdit.getTriggerSet());
			actionListViewAdapter = new ArrayAdapter<Action>(this, R.layout.text_view_for_poi_listview_mediumtextsize, ruleToEdit.getActionSet());
		}
		
		cmdTriggerAdd.setOnClickListener(new OnClickListener()
		{			
			@Override
			public void onClick(View v)
			{
				hideKeyboard();
				newTrigger = new Trigger();

				AlertDialog dia = getTriggerTypeDialog(context);

				if(Miscellaneous.isDarkModeEnabled(ActivityManageRule.this))
					dia.getListView().setBackgroundColor(getResources().getColor(R.color.darkScreenBackgroundColor));

				dia.show();
			}
		});
		
		cmdActionAdd.setOnClickListener(new OnClickListener()
		{			
			@Override
			public void onClick(View v)
			{
				hideKeyboard();

				AlertDialog dia = getActionTypeDialog();

				if(Miscellaneous.isDarkModeEnabled(ActivityManageRule.this))
					dia.getListView().setBackgroundColor(getResources().getColor(R.color.darkScreenBackgroundColor));

				dia.show();
			}
		});
		
		cmdSaveRule.setOnClickListener(new OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				String enteredName = etRuleName.getText() != null ? etRuleName.getText().toString().trim() : "";
				if (enteredName.isEmpty())
				{
					etRuleName.setError("Rule name is required");
					etRuleName.requestFocus();
					return;
				}
				if (ruleToEdit.getActionSet().isEmpty())
				{
					Toast.makeText(ActivityManageRule.this, "Add at least one action to save this rule.", Toast.LENGTH_LONG).show();
					return;
				}
				loadFormValuesToVariable();
				if (ruleToEdit.isRuleActive()
						&& SensitiveActionGate.containsSensitiveAction(ruleToEdit)
						&& HardeningMode.current().requiresBiometricForSensitiveActions())
				{
					Intent confirm = new Intent(ActivityManageRule.this, ActivitySensitiveConfirm.class);
					confirm.putExtra(ActivitySensitiveConfirm.EXTRA_TITLE, "Authorize Sensitive Rule");
					confirm.putExtra(ActivitySensitiveConfirm.EXTRA_SUMMARY,
							"Rule '" + ruleToEdit.getName() + "' is ACTIVE and uses sensitive actions:\n"
									+ String.join(", ", SensitiveActionGate.listSensitiveActionNames(ruleToEdit)));
					startActivityForResult(confirm, REQ_SENSITIVE_SAVE_CONFIRM);
					return;
				}
				commitSaveRule();
			}
		});
		
		triggerListView.setClickable(true);
		actionListView.setClickable(true);
		
		triggerListView.setOnItemLongClickListener(new OnItemLongClickListener()
		{
			@Override
			public boolean onItemLongClick(AdapterView<?> arg0, View arg1, int arg2, long arg3)
			{
				getTriggerDeleteDialog(context, (Trigger)triggerListView.getItemAtPosition(arg2)).show();
				return false;
			}
		});
		triggerListView.setOnItemClickListener(new OnItemClickListener()
		{
			@Override
			public void onItemClick(AdapterView<?> arg0, View arg1, int arg2, long arg3)
			{
				editIndex = arg2;
				Trigger selectedTrigger = (Trigger)triggerListView.getItemAtPosition(arg2);
				switch(selectedTrigger.getTriggerType())
				{
					case timeFrame:
						Intent timeFrameEditor = new Intent(ActivityManageRule.this, ActivityManageTriggerTimeFrame.class);
						timeFrameEditor.putExtra(intentNameTriggerParameter1, selectedTrigger.getTriggerParameter());
						timeFrameEditor.putExtra(intentNameTriggerParameter2, selectedTrigger.getTriggerParameter2());
						startActivityForResult(timeFrameEditor, requestCodeTriggerTimeframeEdit);
						break;
					case bluetoothConnection:
						ActivityManageTriggerBluetooth.editedBluetoothTrigger = selectedTrigger;
						Intent bluetoothEditor = new Intent(ActivityManageRule.this, ActivityManageTriggerBluetooth.class);
						startActivityForResult(bluetoothEditor, requestCodeTriggerBluetoothEdit);
						break;
					case notification:
						ActivityManageTriggerNotification.editedNotificationTrigger = selectedTrigger;
						Intent notificationEditor = new Intent(ActivityManageRule.this, ActivityManageTriggerNotification.class);
						notificationEditor.putExtra("edit", true);
						startActivityForResult(notificationEditor, requestCodeTriggerNotificationEdit);
						break;
					case phoneCall:
						ActivityManageTriggerPhoneCall.editedPhoneCallTrigger = selectedTrigger;
						Intent phoneCallEditor = new Intent(ActivityManageRule.this, ActivityManageTriggerPhoneCall.class);
						phoneCallEditor.putExtra("edit", true);
						startActivityForResult(phoneCallEditor, requestCodeTriggerPhoneCallEdit);
						break;
					case profileActive:
						Intent profileActiveEditor = new Intent(ActivityManageRule.this, ActivityManageTriggerProfile.class);
						profileActiveEditor.putExtra(ActivityManageRule.intentNameTriggerParameter1, selectedTrigger.getTriggerParameter());
						profileActiveEditor.putExtra(ActivityManageRule.intentNameTriggerParameter2, selectedTrigger.getTriggerParameter2());
						startActivityForResult(profileActiveEditor, requestCodeTriggerProfileEdit);
						break;
					case wifiConnection:
						Intent wifiEditor = new Intent(ActivityManageRule.this, ActivityManageTriggerWifi.class);
						wifiEditor.putExtra("edit", true);
						wifiEditor.putExtra(ActivityManageTriggerWifi.intentNameWifiState, selectedTrigger.getTriggerParameter());
						wifiEditor.putExtra(ActivityManageTriggerWifi.intentNameWifiName, selectedTrigger.getTriggerParameter2());
						startActivityForResult(wifiEditor, requestCodeTriggerWifiEdit);
						break;
					case deviceOrientation:
						Intent devicePositionEditor = new Intent(ActivityManageRule.this, ActivityManageTriggerDeviceOrientation.class);
						devicePositionEditor.putExtra(ActivityManageRule.intentNameTriggerParameter1, selectedTrigger.getTriggerParameter());
						devicePositionEditor.putExtra(ActivityManageTriggerDeviceOrientation.vectorFieldName, selectedTrigger.getTriggerParameter2());
						startActivityForResult(devicePositionEditor, requestCodeTriggerDeviceOrientationEdit);
						break;
					case broadcastReceived:
						Intent broadcastEditor = new Intent(ActivityManageRule.this, ActivityManageTriggerBroadcast.class);
						broadcastEditor.putExtra(intentNameTriggerParameter1, selectedTrigger.getTriggerParameter());
						broadcastEditor.putExtra(intentNameTriggerParameter2, selectedTrigger.getTriggerParameter2());
						startActivityForResult(broadcastEditor, requestCodeTriggerBroadcastReceivedEdit);
						break;
					case tethering:
						Intent tetheringEditor = new Intent(ActivityManageRule.this, ActivityManageTriggerTethering.class);
						tetheringEditor.putExtra(intentNameTriggerParameter1, selectedTrigger.getTriggerParameter());
						tetheringEditor.putExtra(intentNameTriggerParameter2, selectedTrigger.getTriggerParameter2());
						startActivityForResult(tetheringEditor, requestCodeTriggerTetheringEdit);
						break;
					case subSystemState:
						Intent subSystemStateEditor = new Intent(ActivityManageRule.this, ActivityManageTriggerSubSystemState.class);
						subSystemStateEditor.putExtra(intentNameTriggerParameter1, selectedTrigger.getTriggerParameter());
						subSystemStateEditor.putExtra(intentNameTriggerParameter2, selectedTrigger.getTriggerParameter2());
						startActivityForResult(subSystemStateEditor, requestCodeTriggerSubSystemStateEdit);
						break;
					case checkVariable:
						Intent variableStateEditor = new Intent(ActivityManageRule.this, ActivityManageTriggerCheckVariable.class);
						variableStateEditor.putExtra(intentNameTriggerParameter1, selectedTrigger.getTriggerParameter());
						variableStateEditor.putExtra(intentNameTriggerParameter2, selectedTrigger.getTriggerParameter2());
						startActivityForResult(variableStateEditor, requestCodeTriggerCheckVariableEdit);
						break;
					case calendarEvent:
						Intent calendarStateEditor = new Intent(ActivityManageRule.this, ActivityManageTriggerCalendar.class);
						calendarStateEditor.putExtra(intentNameTriggerParameter1, selectedTrigger.getTriggerParameter());
						calendarStateEditor.putExtra(intentNameTriggerParameter2, selectedTrigger.getTriggerParameter2());
						startActivityForResult(calendarStateEditor, requestCodeTriggerCalendarEventEdit);
						break;
					case charging:
						Intent chargingStateEditor = new Intent(ActivityManageRule.this, ActivityManageTriggerCharging.class);
						chargingStateEditor.putExtra(intentNameTriggerParameter1, selectedTrigger.getTriggerParameter());
						chargingStateEditor.putExtra(intentNameTriggerParameter2, selectedTrigger.getTriggerParameter2());
						startActivityForResult(chargingStateEditor, requestCodeTriggerChargingEdit);
						break;
                    case proximity:
                        Intent proximityEditor = new Intent(ActivityManageRule.this, ActivityManageTriggerProximity.class);
                        proximityEditor.putExtra(intentNameTriggerParameter1, selectedTrigger.getTriggerParameter());
                        proximityEditor.putExtra(intentNameTriggerParameter2, selectedTrigger.getTriggerParameter2());
                        startActivityForResult(proximityEditor, requestCodeTriggerProximityEdit);
                        break;
					default:
						break;
				}
			}
		});
		triggerListView.setOnTouchListener(new OnTouchListener()
		{			
			@Override
			public boolean onTouch(View v, MotionEvent event)
			{
				v.getParent().requestDisallowInterceptTouchEvent(true);
				return false;
			}
		});
		
		actionListView.setOnItemLongClickListener(new OnItemLongClickListener()
		{
			public boolean onItemLongClick(AdapterView<?> arg0, View arg1, int arg2, long arg3)
			{
				getActionDeleteDialog(context, (Action)actionListView.getItemAtPosition(arg2)).show();
				return false;
			}
		});
		actionListView.setOnItemClickListener(new OnItemClickListener()
		{
			// editing triggers
			@Override
			public void onItemClick(AdapterView<?> arg0, View arg1, int arg2, long arg3)
			{
				editIndex = arg2;
				Action a = (Action)actionListView.getItemAtPosition(arg2);
				switch(a.getAction())
				{
					case startOtherActivity:
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionStartActivity.class);
						intent.putExtra(intentNameActionParameter1, a.getParameter1());
						intent.putExtra(intentNameActionParameter2, a.getParameter2());
						startActivityForResult(intent, requestCodeActionStartActivityEdit);
						break;
					case triggerUrl:
						Intent activityEditTriggerUrlIntent = new Intent(ActivityManageRule.this, ActivityManageActionTriggerUrl.class);
						activityEditTriggerUrlIntent.putExtra(intentNameActionParameter1, a.getParameter1());
						activityEditTriggerUrlIntent.putExtra(intentNameActionParameter2, a.getParameter2());
						startActivityForResult(activityEditTriggerUrlIntent, requestCodeActionTriggerUrlEdit);
						break;
					case speakText:
						Intent activitySpeakTextIntent = new Intent(ActivityManageRule.this, ActivityManageActionSpeakText.class);
						ActivityManageActionSpeakText.resultingAction = a;
						activitySpeakTextIntent.putExtra("edit", true);
						startActivityForResult(activitySpeakTextIntent, requestCodeActionSpeakTextEdit);
						break;
					case sendTextMessage:
						Intent activitySendTextMessageIntent = new Intent(ActivityManageRule.this, ActivityManageActionSendTextMessage.class);
						ActivityManageActionSendTextMessage.resultingAction = a;
						activitySendTextMessageIntent.putExtra("edit", true);
						startActivityForResult(activitySendTextMessageIntent, requestCodeActionSendTextMessageEdit);
						break;
					case setScreenBrightness:
						Intent activityEditScreenBrightnessIntent = new Intent(ActivityManageRule.this, ActivityManageActionBrightnessSetting.class);
						activityEditScreenBrightnessIntent.putExtra(ActivityManageActionBrightnessSetting.intentNameAutoBrightness, a.getParameter1());
						activityEditScreenBrightnessIntent.putExtra(ActivityManageActionBrightnessSetting.intentNameBrightnessValue, Integer.parseInt(a.getParameter2()));
						startActivityForResult(activityEditScreenBrightnessIntent, requestCodeActionScreenBrightnessEdit);
						break;
					case vibrate:
						Intent activityEditVibrateIntent = new Intent(ActivityManageRule.this, ActivityManageActionVibrate.class);
						activityEditVibrateIntent.putExtra("vibratePattern", a.getParameter2());
						startActivityForResult(activityEditVibrateIntent, requestCodeActionVibrateEdit);
						break;
					case sendBroadcast:
						Intent activityEditSendBroadcastIntent = new Intent(ActivityManageRule.this, ActivityManageActionSendBroadcast.class);
						activityEditSendBroadcastIntent.putExtra(intentNameActionParameter2, a.getParameter2());
						startActivityForResult(activityEditSendBroadcastIntent, requestCodeActionSendBroadcastEdit);
						break;
					case wakelock:
						Intent activityEditWakeLockIntent = new Intent(ActivityManageRule.this, ActivityManageActionWakeLock.class);
						activityEditWakeLockIntent.putExtra(intentNameActionParameter1, a.getParameter1());
						activityEditWakeLockIntent.putExtra(intentNameActionParameter2, a.getParameter2());
						startActivityForResult(activityEditWakeLockIntent, requestCodeActionWakeLockEdit);
						break;
					case runExecutable:
						Intent activityEditRunExecutableIntent = new Intent(ActivityManageRule.this, ActivityManageActionRunExecutable.class);
						activityEditRunExecutableIntent.putExtra(intentNameActionParameter1, a.getParameter1());
						activityEditRunExecutableIntent.putExtra(intentNameActionParameter2, a.getParameter2());
						startActivityForResult(activityEditRunExecutableIntent, requestCodeActionRunExecutableEdit);
						break;
					case startPhoneCall:
						Intent activityEditMakePhoneCallIntent = new Intent(ActivityManageRule.this, ActivityManageActionMakePhoneCall.class);
						activityEditMakePhoneCallIntent.putExtra(intentNameActionParameter1, a.getParameter1());
						activityEditMakePhoneCallIntent.putExtra(intentNameActionParameter2, a.getParameter2());
						startActivityForResult(activityEditMakePhoneCallIntent, requestCodeActionMakePhoneCallEdit);
						break;
					case setVariable:
						Intent activityEditSetVariableIntent = new Intent(ActivityManageRule.this, ActivityManageActionSetVariable.class);
						activityEditSetVariableIntent.putExtra(intentNameActionParameter2, a.getParameter2());
						startActivityForResult(activityEditSetVariableIntent, requestCodeActionSetVariableEdit);
						break;
					case setWifi:
						Intent activityEditSetWifiIntent = new Intent(ActivityManageRule.this, ActivityManageActionWifi.class);
						activityEditSetWifiIntent.putExtra(intentNameActionParameter1, a.getParameter1());
						activityEditSetWifiIntent.putExtra(intentNameActionParameter2, a.getParameter2());
						startActivityForResult(activityEditSetWifiIntent, requestCodeActionSetWifiEdit);
						break;
					case controlMediaPlayback:
						Intent activityEditControlMediaIntent = new Intent(ActivityManageRule.this, ActivityManageActionControlMedia.class);
						activityEditControlMediaIntent.putExtra(ActivityManageRule.intentNameActionParameter2, a.getParameter2());
						startActivityForResult(activityEditControlMediaIntent, requestCodeActionControlMediaEdit);
						break;
					case createNotification:
						Intent activityEditCreateNotificationIntent = new Intent(ActivityManageRule.this, ActivityManageActionCreateNotification.class);
						String[] elements = a.getParameter2().split(Action.actionParameter2Split);
						activityEditCreateNotificationIntent.putExtra(ActivityManageActionCreateNotification.intentNameNotificationTitle, elements[0]);
						activityEditCreateNotificationIntent.putExtra(ActivityManageActionCreateNotification.intentNameNotificationText, elements[1]);
						startActivityForResult(activityEditCreateNotificationIntent, requestCodeActionCreateNotificationEdit);
						break;
					case closeNotification:
						Intent activityEditCloseNotificationIntent = new Intent(ActivityManageRule.this, ActivityManageActionCloseNotification.class);
						activityEditCloseNotificationIntent.putExtra(intentNameActionParameter2, a.getParameter2());
						startActivityForResult(activityEditCloseNotificationIntent, requestCodeActionCloseNotificationEdit);
						break;
					case playSound:
						Intent actionPlaySoundIntent = new Intent(context, ActivityManageActionPlaySound.class);
						actionPlaySoundIntent.putExtra("edit", true);
						actionPlaySoundIntent.putExtra(intentNameActionParameter1, a.getParameter1());
						actionPlaySoundIntent.putExtra(intentNameActionParameter2, a.getParameter2());
						startActivityForResult(actionPlaySoundIntent, requestCodeActionPlaySoundEdit);
						break;
					case copyToClipboard:
						Intent actionCopyToClipboardIntent = new Intent(context, ActivityManageActionCopyToClipboard.class);
						actionCopyToClipboardIntent.putExtra(intentNameActionParameter1, a.getParameter1());
						actionCopyToClipboardIntent.putExtra(intentNameActionParameter2, a.getParameter2());
						startActivityForResult(actionCopyToClipboardIntent, requestCodeActionCopyTextToClipboardEdit);
						break;
					case setLocationService:
						Intent actionSetLocationServiceIntent = new Intent(context, ActivityManageActionLocationService.class);
//						actionSetLocationServiceIntent.putExtra(intentNameActionParameter1, a.getParameter1());
						actionSetLocationServiceIntent.putExtra(intentNameActionParameter2, a.getParameter2());
						startActivityForResult(actionSetLocationServiceIntent, requestCodeActionSetLocationServiceEdit);
						break;
                    case setSystemSetting:
                        Intent actionSetSystemSettingIntent = new Intent(context, ActivityManageActionSetSystemSetting.class);
//						actionSetSystemSettingIntent.putExtra(intentNameActionParameter1, a.getParameter1());
                        actionSetSystemSettingIntent.putExtra(intentNameActionParameter2, a.getParameter2());
                        startActivityForResult(actionSetSystemSettingIntent, requestCodeActionSetSystemSettingEdit);
                        break;
                    case answerPhoneCall:
                        Intent actionAnswerCallIntent = new Intent(context, ActivityManageActionCallControl.class);
                        actionAnswerCallIntent.putExtra(ActivityManageActionCallControl.EXTRA_MODE, ActivityManageActionCallControl.MODE_ANSWER);
                        actionAnswerCallIntent.putExtra(intentNameActionParameter1, a.getParameter1());
                        actionAnswerCallIntent.putExtra(intentNameActionParameter2, a.getParameter2());
                        startActivityForResult(actionAnswerCallIntent, requestCodeActionAnswerPhoneCallEdit);
                        break;
                    case setSpeakerphone:
                        Intent actionSpeakerphoneIntent = new Intent(context, ActivityManageActionCallControl.class);
                        actionSpeakerphoneIntent.putExtra(ActivityManageActionCallControl.EXTRA_MODE, ActivityManageActionCallControl.MODE_SPEAKERPHONE);
                        actionSpeakerphoneIntent.putExtra(intentNameActionParameter1, a.getParameter1());
                        actionSpeakerphoneIntent.putExtra(intentNameActionParameter2, a.getParameter2());
                        startActivityForResult(actionSpeakerphoneIntent, requestCodeActionSpeakerphoneEdit);
                        break;
                    case localBridge:
                        Intent actionLocalBridgeIntent = new Intent(context, ActivityManageActionLocalBridge.class);
                        actionLocalBridgeIntent.putExtra(intentNameActionParameter1, a.getParameter1());
                        actionLocalBridgeIntent.putExtra(intentNameActionParameter2, a.getParameter2());
                        startActivityForResult(actionLocalBridgeIntent, requestCodeActionLocalBridgeEdit);
                        break;
                    case termuxCommand:
                        Intent actionTermuxIntent = new Intent(context, ActivityManageActionTermuxCommand.class);
                        actionTermuxIntent.putExtra(intentNameActionParameter1, a.getParameter1());
                        actionTermuxIntent.putExtra(intentNameActionParameter2, a.getParameter2());
                        startActivityForResult(actionTermuxIntent, requestCodeActionTermuxCommandEdit);
                        break;
					default:
						Miscellaneous.logEvent("w", "Edit action", "Editing of action type " + a.getAction().toString() + " not implemented, yet.", 4);
						break;				
				}
			}			
		});
		actionListView.setOnTouchListener(new OnTouchListener()
		{			
			@Override
			public boolean onTouch(View v, MotionEvent event)
			{
				v.getParent().requestDisallowInterceptTouchEvent(true);
				return false;
			}
		});
		
		chkRuleToggle.setOnCheckedChangeListener(new OnCheckedChangeListener()
		{			
			private boolean guiEditing = false;
			
			@Override
			public void onCheckedChanged(CompoundButton buttonView, boolean isChecked)
			{
				if(!guiEditing)
					if(!plausibilityCheck())
					{
						guiEditing = true;
						chkRuleToggle.setChecked(false);
						guiEditing = false;
						Toast.makeText(ActivityManageRule.this, getResources().getString(R.string.toggleNotAllowed), Toast.LENGTH_LONG).show();
					}						
			}
		});
		
		imageHelpButton.setOnClickListener(new OnClickListener()
		{			
			@Override
			public void onClick(View v)
			{
				// Open help popup
				Miscellaneous.messageBox(getResources().getString(R.string.whatsThis), getResources().getString(R.string.helpTextToggleable), ActivityManageRule.this).show();
			}
		});
	}
	
	protected boolean plausibilityCheck()
	{
		boolean nfcFound = false;
		if(chkRuleToggle.isChecked())
		{
			for(Trigger trigger : ruleToEdit.getTriggerSet())
			{
				if(trigger.getTriggerType().equals(Trigger_Enum.nfcTag))
					nfcFound = true;
			}
			if(!nfcFound)
				return false;
		}
		
		return true;
	}

	protected void loadFormValuesToVariable()
	{
		ruleToEdit.setName(etRuleName.getText().toString());
		ruleToEdit.setRuleActive(chkRuleActive.isChecked());
		ruleToEdit.setRuleToggle(chkRuleToggle.isChecked());

		for(Trigger t : ruleToEdit.getTriggerSet())
			t.setParentRule(ruleToEdit);
		for(Action a : ruleToEdit.getActionSet())
			a.setParentRule(ruleToEdit);
	}

	private void loadVariablesIntoGui()
	{
		// Set all gui fields to the values of the to-be-edited-object
		
		etRuleName.setText(ruleToEdit.getName());
		chkRuleActive.setChecked(ruleToEdit.isRuleActive());
		chkRuleToggle.setChecked(ruleToEdit.isRuleToggle());
		
		refreshTriggerList();
		refreshActionList();
	}

	public static boolean isTriggerVisibleInPicker(Trigger_Enum t, String flavor, boolean hasReadPhoneState, boolean hasReadCalendar)
	{
		if (t == null)
			return false;
		if (t == Trigger_Enum.phoneCall && !hasReadPhoneState)
			return false;
		if (t == Trigger_Enum.calendarEvent && !hasReadCalendar)
			return false;
		if (!AutomationService.flavor_name_lite.equals(flavor))
			return true;

		switch (t)
		{
			case timeFrame:
			case charging:
			case batteryLevel:
			case headsetPlugged:
			case deviceOrientation:
			case profileActive:
			case screenState:
			case musicPlaying:
			case deviceStarts:
			case serviceStarts:
			case checkVariable:
			case proximity:
			case screeningSessionFinished:
			case bridgeStatusChanged:
			case manualOnly:
			case phoneCall:
				return true;
			default:
				return false;
		}
	}

	public static boolean isActionVisibleInPicker(
			Action_Enum a,
			String flavor,
			boolean hasCallPhone,
			boolean hasAnswerPhoneCalls,
			boolean hasSendSms,
			boolean hasAccessibilityService)
	{
		if (a == null)
			return false;
		if (a == Action_Enum.startPhoneCall && !hasCallPhone)
			return false;
		if ((a == Action_Enum.stopPhoneCall || a == Action_Enum.answerPhoneCall) && !hasAnswerPhoneCalls)
			return false;
		if (a == Action_Enum.sendTextMessage && !hasSendSms)
			return false;
		if (a == Action_Enum.takeScreenshot && !hasAccessibilityService)
			return false;

		if (!AutomationService.flavor_name_lite.equals(flavor))
			return true;

		switch (a)
		{
			case waitBeforeNextAction:
			case answerPhoneCall:
			case stopPhoneCall:
			case setSpeakerphone:
			case localBridge:
			case termuxCommand:
			case createNotification:
			case closeNotification:
			case startOtherActivity:
			case changeSoundProfile:
			case setRingerOrDnd:
			case setVolumeLevel:
			case setScreenBrightness:
			case vibrate:
			case toggleFlashlight:
			case speakText:
			case modifyCallerList:
			case writeLogEntry:
			case toggleBridgeHelper:
			case openUrl:
			case copyToClipboard:
			case playMusic:
			case playSound:
			case controlMediaPlayback:
			case wakelock:
			case setVariable:
			case setDisplayRotation:
			case turnScreenOnOrOff:
				return true;
			default:
				return false;
		}
	}

	private AlertDialog getTriggerTypeDialog(final Context myContext)
	{		
		final ArrayList<Item> items = new ArrayList<Item>();
		final ArrayList<Trigger_Enum> visibleTriggerTypes = new ArrayList<Trigger_Enum>();

		CharSequence[] types = Trigger.getTriggerTypesAsArray();
		CharSequence[] typesLong = Trigger.getTriggerTypesStringAsArray(myContext);
		boolean hasReadPhone = ActivityPermissions.isPermissionDeclaredInManifest(ActivityManageRule.this, Manifest.permission.READ_PHONE_STATE);
		boolean hasReadCal = ActivityPermissions.isPermissionDeclaredInManifest(ActivityManageRule.this, Manifest.permission.READ_CALENDAR);

		for(int i=0; i<types.length; i++)
		{
			Trigger_Enum currentType = Trigger_Enum.valueOf(types[i].toString());
			if (!isTriggerVisibleInPicker(currentType, BuildConfig.FLAVOR, hasReadPhone, hasReadCal))
				continue;

			if(currentType == Trigger_Enum.pointOfInterest)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.compass_small)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.timeFrame)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.alarm)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.charging)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.power)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.batteryLevel)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.battery)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.usb_host_connection)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.usb)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.speed)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.speed)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.noiseLevel)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.ear)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.wifiConnection)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.wifi)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.process_started_stopped)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.startprogram)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.airplaneMode)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.plane)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.roaming)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.roaming)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.broadcastReceived)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.megaphone)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.phoneCall)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.phone)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.nfcTag)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.nfc)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.activityDetection)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.activitydetection)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.bluetoothConnection)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.bluetooth)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.headsetPlugged)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.headphone)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.notification)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.notification)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.deviceOrientation)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.smartphone)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.profileActive)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.sound)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.musicPlaying)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.sound)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.screenState)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.smartphone)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.deviceStarts)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.alarm)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.serviceStarts)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.alarm)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.tethering)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.router)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.subSystemState)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.subsystemstate)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.checkVariable)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.variable)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.proximity)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.smartphone)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.calendarEvent)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.calendar)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.screeningSessionFinished)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.phone)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.bridgeStatusChanged)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.triggerurl)); visibleTriggerTypes.add(currentType); }
			else if(currentType == Trigger_Enum.manualOnly)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.startprogram)); visibleTriggerTypes.add(currentType); }
			else
			{ items.add(new Item(typesLong[i].toString(), R.drawable.placeholder)); visibleTriggerTypes.add(currentType); }
		}
			
		ListAdapter adapter = new ArrayAdapter<Item>(this, android.R.layout.select_dialog_item, android.R.id.text1, items)
		{
			public View getView(int position, View convertView, ViewGroup parent)
			{
				// User super class to create the View
				View v = super.getView(position, convertView, parent);

				TextView tv = (TextView)v.findViewById(android.R.id.text1);

				// Put the image on the TextView
				tv.setCompoundDrawablesWithIntrinsicBounds(items.get(position).icon, 0, 0, 0);

				// Add margin between image and text (support various screen densities)
				int dp5 = (int) (5 * getResources().getDisplayMetrics().density + 0.5f);
				tv.setCompoundDrawablePadding(dp5);

				return v;
			}
		};

		AlertDialog.Builder builder = new AlertDialog.Builder(this)
			.setTitle(getResources().getString(R.string.selectTypeOfTrigger))
			.setAdapter(adapter, new DialogInterface.OnClickListener()
			{
				@RequiresApi(api = Build.VERSION_CODES.KITKAT)
				public void onClick(DialogInterface dialog, int which)
				{
					triggerType = visibleTriggerTypes.get(which);

					String[] booleanChoices = null;
					if(triggerType == Trigger_Enum.pointOfInterest)
					{
						if(Miscellaneous.googleToBlameForLocation(false))
						{
							ActivityMainScreen.openGoogleBlamingWindow();
							return;
						}
						else
						{
							if (PointOfInterest.getPointOfInterestCollection() != null && PointOfInterest.getPointOfInterestCollection().size() > 0)
								booleanChoices = new String[]{getResources().getString(R.string.entering), getResources().getString(R.string.leaving)};
							else
							{
								Toast.makeText(myContext, getResources().getString(R.string.noPoisSpecified), Toast.LENGTH_LONG).show();
								return;
							}
						}
					}
					else if(triggerType == Trigger_Enum.timeFrame)
					{
						newTrigger.setTriggerType(Trigger_Enum.timeFrame);
						ActivityManageTriggerTimeFrame.editedTimeFrameTrigger = newTrigger;
						Intent timeFrameEditor = new Intent(myContext, ActivityManageTriggerTimeFrame.class);
						startActivityForResult(timeFrameEditor, requestCodeTriggerTimeframeAdd);
						return;
					}
					else if(triggerType == Trigger_Enum.charging)
					{
						newTrigger.setTriggerType(Trigger_Enum.charging);
						Intent triggerChargingIntent = new Intent(myContext, ActivityManageTriggerCharging.class);
						startActivityForResult(triggerChargingIntent, requestCodeTriggerChargingAdd);
						return;
					}
                    else if(triggerType == Trigger_Enum.proximity)
                    {
                        newTrigger.setTriggerType(Trigger_Enum.proximity);
                        Intent triggerProximityIntent = new Intent(myContext, ActivityManageTriggerProximity.class);
                        startActivityForResult(triggerProximityIntent, requestCodeTriggerProximityAdd);
                        return;
                    }
					else if(triggerType == Trigger_Enum.musicPlaying)
						booleanChoices = new String[]{getResources().getString(R.string.started), getResources().getString(R.string.stopped)};
					else if(triggerType == Trigger_Enum.usb_host_connection)
						booleanChoices = new String[]{getResources().getString(R.string.connected), getResources().getString(R.string.disconnected)};
					else if(triggerType == Trigger_Enum.speed || triggerType == Trigger_Enum.noiseLevel || triggerType == Trigger_Enum.batteryLevel)
						booleanChoices = new String[]{getResources().getString(R.string.exceeds), getResources().getString(R.string.dropsBelow)};
					else if(triggerType == Trigger_Enum.wifiConnection)
					{
						newTrigger.setTriggerType(Trigger_Enum.wifiConnection);
						Intent wifiTriggerEditor = new Intent(myContext, ActivityManageTriggerWifi.class);
						startActivityForResult(wifiTriggerEditor, requestCodeTriggerWifiAdd);
						return;
					}
					else if(triggerType == Trigger_Enum.deviceOrientation)
					{
						newTrigger.setTriggerType(Trigger_Enum.deviceOrientation);
						Intent devicePositionTriggerEditor = new Intent(myContext, ActivityManageTriggerDeviceOrientation.class);
						startActivityForResult(devicePositionTriggerEditor, requestCodeTriggerDeviceOrientationAdd);
						return;
					}
					else if(triggerType == Trigger_Enum.process_started_stopped)
					{
						booleanChoices = new String[]{getResources().getString(R.string.started), getResources().getString(R.string.stopped)};
					}
					else if(triggerType == Trigger_Enum.notification)
					{
						newTrigger.setTriggerType(Trigger_Enum.notification);
						Intent nfcEditor = new Intent(myContext, ActivityManageTriggerNotification.class);
						startActivityForResult(nfcEditor, requestCodeTriggerNotificationAdd);
						return;
					}
					else if(triggerType == Trigger_Enum.airplaneMode)
						booleanChoices = new String[]{getResources().getString(R.string.activated), getResources().getString(R.string.deactivated)};
					else if(triggerType == Trigger_Enum.roaming)
						booleanChoices = new String[]{getResources().getString(R.string.activated), getResources().getString(R.string.deactivated)};
					else if(triggerType == Trigger_Enum.phoneCall)
					{
						newTrigger.setTriggerType(Trigger_Enum.phoneCall);
						Intent phoneTriggerEditor = new Intent(myContext, ActivityManageTriggerPhoneCall.class);
						startActivityForResult(phoneTriggerEditor, requestCodeTriggerPhoneCallAdd);
						return;
					}
					else if(triggerType == Trigger_Enum.profileActive)
					{
						if(Profile.getProfileCollection().size() > 0)
						{
							newTrigger.setTriggerType(Trigger_Enum.profileActive);
							Intent profileTriggerEditor = new Intent(myContext, ActivityManageTriggerProfile.class);
							startActivityForResult(profileTriggerEditor, requestCodeTriggerProfileAdd);
							return;
						}
						else
						{
							Toast.makeText(context, getResources().getString(R.string.noProfilesCreateOneFirst), Toast.LENGTH_LONG).show();
							return;
						}
					}
					else if(triggerType == Trigger_Enum.activityDetection)
					{
						try
						{
							Method m = Miscellaneous.getClassMethodReflective(activityDetectionClassPath, "isPlayServiceAvailable");
							if(m != null)
							{
								boolean available = (Boolean)m.invoke(null);
								if(available)
								{
									newTrigger.setTriggerType(Trigger_Enum.activityDetection);
									getTriggerActivityDetectionDialog().show();
								}
								else
									Toast.makeText(myContext, getResources().getString(R.string.triggerOnlyAvailableIfPlayServicesInstalled), Toast.LENGTH_LONG).show();
							}
							else
								Miscellaneous.messageBox(getResources().getString(R.string.error), getResources().getString(R.string.featureNotInFdroidVersion), ActivityManageRule.this).show();
						}
						catch (IllegalAccessException | InvocationTargetException e)
						{
							Miscellaneous.logEvent("w", "ActivityDetection", "Either play services are not available or the ActivityDetection classes are not. " + Log.getStackTraceString(e), 4);
						}
						return;
					}
					else if(triggerType == Trigger_Enum.nfcTag)
					{
						if(NfcReceiver.checkNfcRequirements(ActivityManageRule.this, true))
						{
							newTrigger.setTriggerType(Trigger_Enum.nfcTag);
							Intent nfcEditor = new Intent(myContext, ActivityManageTriggerNfc.class);
							startActivityForResult(nfcEditor, requestCodeTriggerNfcTagAdd);
							return;
						}
					}
					else if(triggerType == Trigger_Enum.bluetoothConnection)
					{
//						if(!getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH))
//							//Miscellaneous.messageBox("Bluetooth", getResources().getString(R.string.deviceDoesNotHaveBluetooth), ActivityManageRule.this).show();
//							Toast.makeText(ActivityManageRule.this, getResources().getString(R.string.deviceDoesNotHaveBluetooth), Toast.LENGTH_LONG).show();

						newTrigger.setTriggerType(Trigger_Enum.bluetoothConnection);
						ActivityManageTriggerBluetooth.editedBluetoothTrigger = newTrigger;
						Intent bluetoothEditor = new Intent(myContext, ActivityManageTriggerBluetooth.class);
						startActivityForResult(bluetoothEditor, requestCodeTriggerBluetoothAdd);

						return;
					}
					else if(triggerType == Trigger_Enum.screenState)
					{
						newTrigger.setTriggerType(Trigger_Enum.screenState);
						getTriggerScreenStateDialog().show();
						Miscellaneous.messageBox(getResources().getString(R.string.info), getResources().getString(R.string.lockedCommentScreenMustBeOff), ActivityManageRule.this).show();
						return;
					}
					/*else if(triggerType == Trigger_Enum.deviceStarts)
					{
						newTrigger.setTriggerType(Trigger_Enum.deviceStarts);
						ruleToEdit.getTriggerSet().add(newTrigger);
						refreshTriggerList();
						return;
					}*/
					else if(triggerType == Trigger_Enum.deviceStarts || triggerType == Trigger_Enum.serviceStarts)
					{
//						newTrigger.setTriggerType(Trigger_Enum.serviceStarts);
//						ruleToEdit.getTriggerSet().add(newTrigger);

						booleanChoices = new String[]{getResources().getString(R.string.yes), getResources().getString(R.string.no)};

//						refreshTriggerList();
//						return;
					}
					else if(triggerType == Trigger_Enum.headsetPlugged)
						booleanChoices = new String[]{getResources().getString(R.string.connected), getResources().getString(R.string.disconnected)};

					if(triggerType == Trigger_Enum.nfcTag)
					{
						if (NfcReceiver.checkNfcRequirements(ActivityManageRule.this, true))
							getTriggerParameterDialog(context, booleanChoices).show();
					}
					else if(triggerType == Trigger_Enum.broadcastReceived)
					{
						newTrigger.setTriggerType(Trigger_Enum.broadcastReceived);
						Intent broadcastTriggerEditor = new Intent(myContext, ActivityManageTriggerBroadcast.class);
						startActivityForResult(broadcastTriggerEditor, requestCodeTriggerBroadcastReceivedAdd);
						return;
					}
					else if(triggerType == Trigger_Enum.tethering)
					{
						newTrigger.setTriggerType(Trigger_Enum.tethering);
						Intent tetheringTriggerEditor = new Intent(myContext, ActivityManageTriggerTethering.class);
						startActivityForResult(tetheringTriggerEditor, requestCodeTriggerTetheringAdd);
						return;
					}
					else if(triggerType == Trigger_Enum.subSystemState)
					{
						newTrigger.setTriggerType(Trigger_Enum.subSystemState);
						Intent subSystemStateTriggerEditor = new Intent(myContext, ActivityManageTriggerSubSystemState.class);
						startActivityForResult(subSystemStateTriggerEditor, requestCodeTriggerSubSystemStateAdd);
						return;
					}
					else if(triggerType == Trigger_Enum.checkVariable)
					{
						newTrigger.setTriggerType(Trigger_Enum.checkVariable);
						Intent variableTriggerEditor = new Intent(myContext, ActivityManageTriggerCheckVariable.class);
						startActivityForResult(variableTriggerEditor, requestCodeTriggerCheckVariableAdd);
						return;
					}
					else if(triggerType == Trigger_Enum.calendarEvent)
					{
						newTrigger.setTriggerType(Trigger_Enum.calendarEvent);
						Intent calendarTriggerEditor = new Intent(myContext, ActivityManageTriggerCalendar.class);
						startActivityForResult(calendarTriggerEditor, requestCodeTriggerCalendarEventAdd);
						return;
					}
					else if(triggerType == Trigger_Enum.screeningSessionFinished)
					{
						newTrigger.setTriggerType(Trigger_Enum.screeningSessionFinished);
						new AlertDialog.Builder(ActivityManageRule.this)
								.setTitle(R.string.triggerScreeningSessionFinished)
								.setItems(new String[]{"any", "spam", "urgent", "delivery", "otp", "personal"}, (d, idx) -> {
									String[] intents = new String[]{"any", "spam", "urgent", "delivery", "otp", "personal"};
									newTrigger.setTriggerParameter(true);
									newTrigger.setTriggerParameter2(intents[idx]);
									ruleToEdit.getTriggerSet().add(newTrigger);
									refreshTriggerList();
								})
								.show();
						return;
					}
					else if(triggerType == Trigger_Enum.bridgeStatusChanged)
					{
						newTrigger.setTriggerType(Trigger_Enum.bridgeStatusChanged);
						booleanChoices = new String[]{"Bridge Online", "Bridge Offline"};
						getTriggerParameterDialog(context, booleanChoices).show();
						return;
					}
					else if(triggerType == Trigger_Enum.manualOnly)
					{
						newTrigger.setTriggerType(Trigger_Enum.manualOnly);
						newTrigger.setTriggerParameter(true);
						newTrigger.setTriggerParameter2("manual");
						ruleToEdit.getTriggerSet().add(newTrigger);
						refreshTriggerList();
						return;
					}
					else
						getTriggerParameterDialog(context, booleanChoices).show();

					if(triggerType.equals(Trigger_Enum.process_started_stopped))
						Miscellaneous.messageBox(getResources().getString(R.string.info), String.format(getResources().getString(R.string.featureCeasedToWorkLastWorkingAndroidVersion), "7"), ActivityManageRule.this).show();
				}
			});

		return builder.create();
	}

	private AlertDialog getTriggerParameterDialog(final Context myContext, final String[] choices)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(context);
		alertDialogBuilder.setTitle(getResources().getString(R.string.selectParameters));
		alertDialogBuilder.setItems(choices, new DialogInterface.OnClickListener()
		{			
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				if(which==0)
					newTrigger.setTriggerParameter(true);
				else
					newTrigger.setTriggerParameter(false);
				
				if(triggerType == Trigger_Enum.pointOfInterest)
				{					
					ArrayList<String> choices = new ArrayList<String>();
					choices.add("< " + getResources().getString(R.string.none) + " >");
					for(String s : PointOfInterest.getNamesInArray())
						choices.add(s);
					
					getTriggerPoiDialog(myContext, choices.toArray(new String[choices.size()])).show();
				}
				else if(triggerType == Trigger_Enum.batteryLevel)
				{					
					ArrayList<String> choicesList = new ArrayList<String>();
					for(int i=1; i<=100; i+=1)
						choicesList.add(String.valueOf(i) + " %");
					String[] choices = (String[]) choicesList.toArray(new String[choicesList.size()]);
					getTriggerBatteryDialog(myContext, choices).show();
				}
				else if(triggerType == Trigger_Enum.speed)
				{					
					ArrayList<String> choicesList = new ArrayList<String>();
					for(int i=5; i<=150; i+=5)
						choicesList.add(String.valueOf(i) + " km/h");
					String[] choices = (String[]) choicesList.toArray(new String[choicesList.size()]);
					getTriggerSpeedDialog(myContext, choices).show();
				}
				else if(triggerType == Trigger_Enum.noiseLevel)
				{					
					ArrayList<String> choicesList = new ArrayList<String>();
					for(int i=5; i<=150; i+=5)
						choicesList.add(String.valueOf(i) + " dB");
					String[] choices = (String[]) choicesList.toArray(new String[choicesList.size()]);
					getTriggerNoiseDialog(myContext, choices).show();
				}
				else if(triggerType.equals(Trigger_Enum.wifiConnection))
				{
					newTrigger.setTriggerType(Trigger_Enum.wifiConnection);
					getTriggerWifiDialog(myContext).show();
				}
				else if(triggerType.equals(Trigger_Enum.process_started_stopped))
				{
					progressDialog = ProgressDialog.show(myContext, null, getResources().getString(R.string.gettingListOfInstalledApplications), true, false);
					newTrigger.setTriggerType(Trigger_Enum.process_started_stopped);
					new GenerateApplicationSelectionsDialogTask().execute(ActivityManageRule.this);
				}
				else if(triggerType.equals(Trigger_Enum.phoneCall))
				{
					newTrigger.setTriggerType(Trigger_Enum.phoneCall);
					getTriggerPhoneDirectionDialog(myContext).show();
				}
				else if(triggerType.equals(Trigger_Enum.headsetPlugged))
				{
					newTrigger.setTriggerType(Trigger_Enum.headsetPlugged);
					getTriggerHeadphoneDialog(myContext).show();
				}
				else
				{
					newTrigger.setTriggerType(triggerType);
					ruleToEdit.getTriggerSet().add(newTrigger);
					refreshTriggerList();
				}
			}
		});
		AlertDialog alertDialog = alertDialogBuilder.create();
		
		return alertDialog;
	}

	private AlertDialog getTriggerBatteryDialog(final Context myContext, final String[] choices)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(context);
		alertDialogBuilder.setTitle(getResources().getString(R.string.selectBattery));
		alertDialogBuilder.setItems(choices, new DialogInterface.OnClickListener()
		{
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				try
				{
					triggerBattery = (which+1);
					newTrigger.setTriggerType(Trigger_Enum.batteryLevel);
					newTrigger.setBatteryLevel(triggerBattery);
					newTrigger.setTriggerParameter2(String.valueOf(triggerBattery));
//					Log.i("test", newTrigger.toString());
//					Log.i("test", String.valueOf(newTrigger.getBatteryLevel()));
					ruleToEdit.getTriggerSet().add(newTrigger);
					refreshTriggerList();
				}
				catch (Exception e)
				{
					e.printStackTrace();
				}
			}
		});
		AlertDialog alertDialog = alertDialogBuilder.create();
		
		return alertDialog;
	}
	private AlertDialog getTriggerSpeedDialog(final Context myContext, final String[] choices)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(context);
		alertDialogBuilder.setTitle(getResources().getString(R.string.selectSpeed));
		alertDialogBuilder.setItems(choices, new DialogInterface.OnClickListener()
		{
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				try
				{
					triggerSpeed = (which+1)*5;
					newTrigger.setTriggerType(Trigger_Enum.speed);
					newTrigger.setSpeed(triggerSpeed);
					ruleToEdit.getTriggerSet().add(newTrigger);
					refreshTriggerList();
				}
				catch (Exception e)
				{
					e.printStackTrace();
				}
			}
		});
		AlertDialog alertDialog = alertDialogBuilder.create();
		
		return alertDialog;
	}
	private AlertDialog getTriggerNoiseDialog(final Context myContext, final String[] choices)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(context);
		alertDialogBuilder.setTitle(getResources().getString(R.string.selectNoiseLevel));
		alertDialogBuilder.setItems(choices, new DialogInterface.OnClickListener()
		{
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				try
				{
					triggerNoise = (which+1)*5;
					newTrigger.setTriggerType(Trigger_Enum.noiseLevel);
					newTrigger.setNoiseLevelDb(Math.round(triggerNoise));
					ruleToEdit.getTriggerSet().add(newTrigger);
					refreshTriggerList();
					
					/*
					 * Comment about the physical reference value.
					 */
					if(!Rule.isAnyRuleUsing(Trigger_Enum.noiseLevel))
					{
						AlertDialog noiseHintDialog = Miscellaneous.messageBox(myContext.getResources().getString(R.string.hint), myContext.getResources().getString(R.string.noiseDetectionHint), myContext);
						noiseHintDialog.show();
						Linkify.addLinks((TextView) noiseHintDialog.findViewById(android.R.id.message), Linkify.ALL);
//						((TextView)noiseHintDialog.findViewById(android.R.id.message)).setMovementMethod(LinkMovementMethod.getInstance());
					}
				}
				catch (Exception e)
				{
					e.printStackTrace();
				}
			}
		});
		AlertDialog alertDialog = alertDialogBuilder.create();
		
		return alertDialog;
	}	
	private AlertDialog getTriggerWifiDialog(final Context myContext)
	{
		AlertDialog.Builder alertDialog = new AlertDialog.Builder(this);

		alertDialog.setTitle(myContext.getResources().getString(R.string.wifiName));
		alertDialog.setMessage(myContext.getResources().getString(R.string.enterWifiName));

		// Set an EditText view to get user input 
		final EditText input = new EditText(this);
		alertDialog.setView(input);

		alertDialog.setPositiveButton("Ok", new DialogInterface.OnClickListener()
		{
			public void onClick(DialogInterface dialog, int whichButton)
			{
//				newTrigger.setWifiName(input.getText().toString());
				ruleToEdit.getTriggerSet().add(newTrigger);
				refreshTriggerList();
			}
		});

		alertDialog.setNegativeButton(myContext.getResources().getString(R.string.cancel), new DialogInterface.OnClickListener()
		{
			public void onClick(DialogInterface dialog, int whichButton)
			{
				// Canceled.
			}
		});

		return alertDialog.create();
	}				
	private AlertDialog getTriggerPhoneDirectionDialog(final Context myContext)
	{
		AlertDialog.Builder alertDialog = new AlertDialog.Builder(this);

		alertDialog.setTitle(myContext.getResources().getString(R.string.phoneDirection));
		String[] choices = new String[] { myContext.getResources().getString(R.string.any), myContext.getResources().getString(R.string.incoming), myContext.getResources().getString(R.string.outgoing) };
		alertDialog.setItems(choices, new DialogInterface.OnClickListener()
		{			
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				newTrigger.setPhoneDirection(which);
				getTriggerPhoneNumberDialog(ActivityManageRule.this).show();
			}
		});

		return alertDialog.create();
	}
	private AlertDialog getTriggerPhoneNumberDialog(final Context myContext)
	{
		AlertDialog.Builder alertDialog = new AlertDialog.Builder(this);

		alertDialog.setTitle(myContext.getResources().getString(R.string.phoneNumber));
		alertDialog.setMessage(myContext.getResources().getString(R.string.enterPhoneNumberBlankForAny));

		// Set an EditText view to get user input 
		final EditText input = new EditText(this);
		input.setInputType(InputType.TYPE_CLASS_PHONE);
		alertDialog.setView(input);

		alertDialog.setPositiveButton("Ok", new DialogInterface.OnClickListener()
		{
			public void onClick(DialogInterface dialog, int whichButton)
			{
				String number = input.getText().toString();
				if(number.length() == 0)
					number = "any";
				
				newTrigger.setPhoneNumber(number);
				ruleToEdit.getTriggerSet().add(newTrigger);
				refreshTriggerList();
			}
		});

		alertDialog.setNegativeButton(myContext.getResources().getString(R.string.cancel), new DialogInterface.OnClickListener()
		{
			public void onClick(DialogInterface dialog, int whichButton)
			{
				// Canceled.
			}
		});

		return alertDialog.create();
	}
	private AlertDialog getTriggerPoiDialog(final Context myContext, final String[] choices)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(context);
		alertDialogBuilder.setTitle(getResources().getString(R.string.selectPoi));
		alertDialogBuilder.setItems(choices, new DialogInterface.OnClickListener()
		{
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				try
				{
					if(which > 0)
						triggerPoi = PointOfInterest.getByName(choices[which]);
					else
						triggerPoi = null;
					
					newTrigger.setTriggerType(Trigger_Enum.pointOfInterest);
					newTrigger.setPointOfInterest(triggerPoi);
					ruleToEdit.getTriggerSet().add(newTrigger);
					refreshTriggerList();
				}
				catch (Exception e)
				{
					e.printStackTrace();
				}
			}
		});
		AlertDialog alertDialog = alertDialogBuilder.create();
		
		return alertDialog;
	}
	private AlertDialog getTriggerHeadphoneDialog(final Context myContext)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(context);
		alertDialogBuilder.setTitle(getResources().getString(R.string.headphoneSelectType));
		alertDialogBuilder.setItems(new String[]{ myContext.getResources().getString(R.string.headphoneSimple), myContext.getResources().getString(R.string.headphoneMicrophone), myContext.getResources().getString(R.string.headphoneAny) }, new DialogInterface.OnClickListener()
		{
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				try
				{	
					newTrigger.setHeadphoneType(which);					
					ruleToEdit.getTriggerSet().add(newTrigger);
					refreshTriggerList();
				}
				catch (Exception e)
				{
					e.printStackTrace();
				}
			}
		});
		AlertDialog alertDialog = alertDialogBuilder.create();
		
		return alertDialog;
	}

	private AlertDialog getTriggerScreenStateDialog()
	{
		AlertDialog.Builder alertDialog = new AlertDialog.Builder(this);

		alertDialog.setTitle(Miscellaneous.getAnyContext().getResources().getString(R.string.selectDesiredState));

		String[] choices = {
								Miscellaneous.getAnyContext().getResources().getString(R.string.off),
								Miscellaneous.getAnyContext().getResources().getString(R.string.on),
								Miscellaneous.getAnyContext().getResources().getString(R.string.unlocked),
								Miscellaneous.getAnyContext().getResources().getString(R.string.lockedWithoutSecurity),
								Miscellaneous.getAnyContext().getResources().getString(R.string.lockedWithSecurity)
							};

		alertDialog.setItems(choices, new DialogInterface.OnClickListener()
		{
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				newTrigger.setTriggerParameter(true);
				newTrigger.setTriggerParameter2(String.valueOf(which));
				ruleToEdit.getTriggerSet().add(newTrigger);
				refreshTriggerList();
			}
		});

		return alertDialog.create();
	}

	@RequiresApi(api = Build.VERSION_CODES.KITKAT)
	private AlertDialog getTriggerActivityDetectionDialog()
	{
		AlertDialog.Builder alertDialog = new AlertDialog.Builder(this);

		alertDialog.setTitle(Miscellaneous.getAnyContext().getResources().getString(R.string.selectTypeOfActivity));

		Method m = Miscellaneous.getClassMethodReflective(activityDetectionClassPath, "getAllDescriptions");
		if(m != null)
		{
			String[] choices = new String[0];
			try
			{
				choices = (String[])m.invoke(null);
				alertDialog.setItems(choices, new DialogInterface.OnClickListener()
				{
					@Override
					public void onClick(DialogInterface dialog, int which)
					{
						Method m = Miscellaneous.getClassMethodReflective(activityDetectionClassPath, "getAllTypes");
						if(m != null)
						{
							try
							{
								int[] choices = (int[])m.invoke(null);

								newTrigger.setActivityDetectionType(choices[which]);
								ruleToEdit.getTriggerSet().add(newTrigger);
								refreshTriggerList();
							}
							catch (IllegalAccessException | InvocationTargetException e)
							{
								e.printStackTrace();
							}
						}
					}
				});
			}
			catch (IllegalAccessException | InvocationTargetException e)
			{
				e.printStackTrace();
			}
		}

		return alertDialog.create();
	}
	
	private static class GenerateApplicationSelectionsDialogTask extends AsyncTask<ActivityManageRule, Void, String[]>
	{
		@Override
		protected String[] doInBackground(ActivityManageRule... params)
		{
			final String[] applicationArray = ActivityManageActionStartActivity.getApplicationNameListString(params[0]);
			return applicationArray;
		}

		@Override
		protected void onPostExecute(String[] result)
		{
			if(progressDialog != null)
			{
				progressDialog.dismiss();
				progressDialog = null;
			}
			
			ActivityManageRule.getInstance().showProcessDialog(result);
		}
	}
	
	void showProcessDialog(String[] programStrings)
	{
		getTriggerRunningProcessDialog1(ActivityManageRule.this, programStrings).show();
	}
	
	private AlertDialog getTriggerRunningProcessDialog1(final Context myContext, final String[] applicationArray)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(myContext);
		alertDialogBuilder.setTitle(myContext.getResources().getString(R.string.selectApplication));
		alertDialogBuilder.setItems(applicationArray, new DialogInterface.OnClickListener()
		{			
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				String applicationName = applicationArray[which];
				getTriggerRunningProcessDialog2(myContext, applicationName).show();
			}
		});
		AlertDialog alertDialog = alertDialogBuilder.create();
		
		return alertDialog;
	}
	
	private AlertDialog getTriggerRunningProcessDialog2(final Context myContext, String applicationName)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(myContext);
		alertDialogBuilder.setTitle(myContext.getResources().getString(R.string.selectPackageOfApplication));
		final String[] packageArray = ActivityManageActionStartActivity.getPackageListString(myContext, applicationName);
		alertDialogBuilder.setItems(packageArray, new DialogInterface.OnClickListener()
		{			
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				String packageName = packageArray[which];
				getTriggerRunningProcessDialog3(myContext, packageName).show();
				Miscellaneous.messageBox(getResources().getString(R.string.hint), getResources().getString(R.string.chooseActivityHint), ActivityManageRule.this).show();
			}
		});
		AlertDialog alertDialog = alertDialogBuilder.create();
		
		return alertDialog;
	}

	private AlertDialog getTriggerRunningProcessDialog3(final Context myContext, final String packageName)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(myContext);
		alertDialogBuilder.setTitle(myContext.getResources().getString(R.string.selectActivityToBeStarted));
		final String activityArray[] = ActivityManageActionStartActivity.getActivityListForPackageName(packageName);
		alertDialogBuilder.setItems(activityArray, new DialogInterface.OnClickListener()
		{			
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				triggerProcess = activityArray[which];
				newTrigger.setTriggerType(Trigger_Enum.process_started_stopped);
				newTrigger.setProcessName(triggerProcess);
				newTrigger.setTriggerParameter2(packageName + Trigger.triggerParameter2Split + triggerProcess);
				ruleToEdit.getTriggerSet().add(newTrigger);
				refreshTriggerList();
			}
		});
		AlertDialog alertDialog = alertDialogBuilder.create();
		
		return alertDialog;
	}

	private void commitSaveRule()
	{
		boolean ok = newRule ? ruleToEdit.create(context) : ruleToEdit.change(context);
		if (ok)
		{
			SensitiveActionGate.recordApprovedRuleFingerprint(context, ruleToEdit);
			ActivityPermissions.getRequiredPermissions(false);
			finish();
		}
		else
		{
			Toast.makeText(ActivityManageRule.this, getResources().getString(R.string.errorWritingConfig), Toast.LENGTH_LONG).show();
		}
	}

	@Override
	protected void onActivityResult(int requestCode, int resultCode, Intent data)
	{
		super.onActivityResult(requestCode, resultCode, data);

		if (requestCode == REQ_SENSITIVE_SAVE_CONFIRM)
		{
			if (resultCode == RESULT_OK)
				commitSaveRule();
			return;
		}
		
		if(requestCode == requestCodeActionTriggerUrlAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
				newAction.setAction(Action_Enum.triggerUrl);
				newAction.setParameter1(data.getBooleanExtra(intentNameActionParameter1, true));
				newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionTriggerUrlEdit)
		{
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				if(data.hasExtra(intentNameActionParameter1))
					ruleToEdit.getActionSet().get(editIndex).setParameter1(data.getBooleanExtra(intentNameActionParameter1, true));

				if(data.hasExtra(intentNameActionParameter2))
					ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeTriggerTimeframeAdd)
		{
			//add TimeFrame
			if(resultCode == RESULT_OK && ActivityManageTriggerTimeFrame.editedTimeFrameTrigger != null)
			{
				newTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().add(newTrigger);
				this.refreshTriggerList();
			}
			else
				Miscellaneous.logEvent("w", "TimeFrameEdit", "No timeframe returned. Assuming abort.", 5);
		}
		else if(requestCode == requestCodeTriggerTimeframeEdit)
		{
			//edit TimeFrame
			if(resultCode == RESULT_OK && data.hasExtra(intentNameTriggerParameter2))
			{
				Trigger responseTimeFrame = new Trigger();
				responseTimeFrame.setTriggerType(Trigger_Enum.timeFrame);
				responseTimeFrame.setTriggerParameter(data.getBooleanExtra(intentNameTriggerParameter1, true));
				responseTimeFrame.setTriggerParameter2(data.getStringExtra(intentNameTriggerParameter2));
				responseTimeFrame.setTimeFrame(new TimeFrame(data.getStringExtra(intentNameTriggerParameter2)));
				responseTimeFrame.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().set(editIndex, responseTimeFrame);
				this.refreshTriggerList();
			}
			else
				Miscellaneous.logEvent("w", "TimeFrameEdit", "No timeframe returned. Assuming abort.", 5);
		}
		else if(requestCode == requestCodeTriggerWifiAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newTrigger.setTriggerParameter(data.getBooleanExtra(ActivityManageTriggerWifi.intentNameWifiState, false));
				newTrigger.setTriggerParameter2(data.getStringExtra(ActivityManageTriggerWifi.intentNameWifiName));
				newTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().add(newTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerWifiEdit)
		{
			if(resultCode == RESULT_OK)
			{
				Trigger editedTrigger = new Trigger();
				editedTrigger.setTriggerType(Trigger_Enum.wifiConnection);
				editedTrigger.setTriggerParameter(data.getBooleanExtra(ActivityManageTriggerWifi.intentNameWifiState, false));
				editedTrigger.setTriggerParameter2(data.getStringExtra(ActivityManageTriggerWifi.intentNameWifiName));
				editedTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().set(editIndex, editedTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerChargingAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newTrigger.setTriggerParameter(data.getBooleanExtra(ActivityManageRule.intentNameTriggerParameter1, false));
				newTrigger.setTriggerParameter2(data.getStringExtra(ActivityManageRule.intentNameTriggerParameter2));
				newTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().add(newTrigger);
				this.refreshTriggerList();
			}
		}
        else if(requestCode == requestCodeTriggerProximityAdd)
        {
            if(resultCode == RESULT_OK)
            {
                newTrigger.setTriggerParameter(data.getBooleanExtra(ActivityManageRule.intentNameTriggerParameter1, false));
                newTrigger.setTriggerParameter2(data.getStringExtra(ActivityManageRule.intentNameTriggerParameter2));
                newTrigger.setParentRule(ruleToEdit);
                ruleToEdit.getTriggerSet().add(newTrigger);
                this.refreshTriggerList();
            }
        }
		else if(requestCode == requestCodeTriggerChargingEdit)
		{
			if(resultCode == RESULT_OK)
			{
				Trigger chargingStateTrigger = new Trigger();
                chargingStateTrigger.setTriggerType(Trigger_Enum.charging);
                chargingStateTrigger.setTriggerParameter(data.getBooleanExtra(intentNameTriggerParameter1, true));
                chargingStateTrigger.setTriggerParameter2(data.getStringExtra(intentNameTriggerParameter2));
                chargingStateTrigger.setParentRule(ruleToEdit);
                ruleToEdit.getTriggerSet().set(editIndex, chargingStateTrigger);
				this.refreshTriggerList();
			}
		}
        else if(requestCode == requestCodeTriggerProximityEdit)
        {
            if(resultCode == RESULT_OK)
            {
                Trigger proximityTrigger = new Trigger();
                proximityTrigger.setTriggerType(Trigger_Enum.proximity);
                proximityTrigger.setTriggerParameter(data.getBooleanExtra(intentNameTriggerParameter1, true));
                proximityTrigger.setTriggerParameter2(data.getStringExtra(intentNameTriggerParameter2));
                proximityTrigger.setParentRule(ruleToEdit);
                ruleToEdit.getTriggerSet().set(editIndex, proximityTrigger);
                this.refreshTriggerList();
            }
        }
		else if(requestCode == requestCodeActionStartActivityAdd)
		{
			// manage start of other activity
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
				newAction.setAction(Action_Enum.startOtherActivity);
				newAction.setParameter1(data.getBooleanExtra(intentNameActionParameter1, true));
				newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionStartActivityEdit)
		{
			// manage start of other activity
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				if(data.hasExtra(intentNameActionParameter1))
					ruleToEdit.getActionSet().get(editIndex).setParameter1(data.getBooleanExtra(intentNameActionParameter1, true));

				if(data.hasExtra(intentNameActionParameter2))
					ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeTriggerNfcTagAdd)
		{
			//add TimeFrame
			if(resultCode == RESULT_OK && ActivityManageTriggerNfc.generatedId != null)
			{
				newTrigger.setNfcTagId(ActivityManageTriggerNfc.generatedId);
				newTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().add(newTrigger);
				this.refreshTriggerList();
			}
			else
				Miscellaneous.logEvent("w", "ActivityManageNfc", "No nfc id returned. Assuming abort.", 5);
		}
		else if(requestCode == requestCodeTriggerNotificationAdd)
		{
			//add notification
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getTriggerSet().add(newTrigger);

				newTrigger.setTriggerParameter(data.getBooleanExtra(ActivityManageTriggerNotification.intentNameNotificationDirection, false));
				newTrigger.setTriggerParameter2(
													data.getStringExtra(ActivityManageTriggerNotification.intentNameNotificationApp) + Trigger.triggerParameter2Split +
													data.getStringExtra(ActivityManageTriggerNotification.intentNameNotificationTitleDir) + Trigger.triggerParameter2Split +
													data.getStringExtra(ActivityManageTriggerNotification.intentNameNotificationTitle) + Trigger.triggerParameter2Split +
													data.getStringExtra(ActivityManageTriggerNotification.intentNameNotificationTextDir) + Trigger.triggerParameter2Split +
													data.getStringExtra(ActivityManageTriggerNotification.intentNameNotificationText)
												);
				newTrigger.setParentRule(ruleToEdit);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerNotificationEdit)
		{
			if(resultCode == RESULT_OK)
			{
				Trigger editedTrigger = new Trigger();
				editedTrigger.setTriggerType(Trigger_Enum.notification);
				editedTrigger.setTriggerParameter(data.getBooleanExtra(ActivityManageTriggerNotification.intentNameNotificationDirection, false));
				editedTrigger.setTriggerParameter2(
						data.getStringExtra(ActivityManageTriggerNotification.intentNameNotificationApp) + Trigger.triggerParameter2Split +
						data.getStringExtra(ActivityManageTriggerNotification.intentNameNotificationTitleDir) + Trigger.triggerParameter2Split +
						data.getStringExtra(ActivityManageTriggerNotification.intentNameNotificationTitle) + Trigger.triggerParameter2Split +
						data.getStringExtra(ActivityManageTriggerNotification.intentNameNotificationTextDir) + Trigger.triggerParameter2Split +
						data.getStringExtra(ActivityManageTriggerNotification.intentNameNotificationText)
				);
				editedTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().set(editIndex, editedTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerPhoneCallAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().add(newTrigger);
				newTrigger.setTriggerParameter2(data.getStringExtra(intentNameTriggerParameter2));
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerPhoneCallEdit)
		{
			if(resultCode == RESULT_OK)
			{
				newTrigger = ActivityManageTriggerPhoneCall.resultingTrigger;
				newTrigger.setParentRule(ruleToEdit);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeActionSpeakTextAdd)
		{
			if(resultCode == RESULT_OK)
			{
				//add SpeakText
				ActivityManageActionSpeakText.resultingAction.setParentRule(ruleToEdit);
				ruleToEdit.getActionSet().add(ActivityManageActionSpeakText.resultingAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionSpeakTextEdit)
		{
			if(resultCode == RESULT_OK)
			{
				//edit SpeakText
				ActivityManageActionSpeakText.resultingAction.setParentRule(ruleToEdit);
				newAction = ActivityManageActionSpeakText.resultingAction;
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeTriggerBluetoothAdd)
		{
			//add bluetooth trigger
			if(resultCode == RESULT_OK && ActivityManageTriggerBluetooth.editedBluetoothTrigger != null)
			{
				newTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().add(newTrigger);
				this.refreshTriggerList();
			}
			else
				Miscellaneous.logEvent("w", "BluetoothTriggerEdit", "No bluetooth trigger returned. Assuming abort.", 5);
		}
		else if(requestCode == requestCodeTriggerBluetoothEdit)
		{
			//edit bluetooth trigger
			if(resultCode == RESULT_OK && ActivityManageTriggerBluetooth.editedBluetoothTrigger != null)
			{
				ActivityManageTriggerBluetooth.editedBluetoothTrigger.setParentRule(ruleToEdit);
				this.refreshTriggerList();
			}
			else
				Miscellaneous.logEvent("w", "BluetoothTriggerEdit", "No bluetooth trigger returned. Assuming abort.", 5);
		}
		else if(requestCode == requestCodeActionScreenBrightnessAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParameter1(data.getBooleanExtra(ActivityManageActionBrightnessSetting.intentNameAutoBrightness, false));
				newAction.setParameter2(String.valueOf(data.getIntExtra(ActivityManageActionBrightnessSetting.intentNameBrightnessValue, 0)));
				newAction.setParentRule(ruleToEdit);
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionScreenBrightnessEdit)
		{
			if(resultCode == RESULT_OK)
			{
				if(data.hasExtra(ActivityManageActionBrightnessSetting.intentNameAutoBrightness))
					ruleToEdit.getActionSet().get(editIndex).setParameter1(data.getBooleanExtra(ActivityManageActionBrightnessSetting.intentNameAutoBrightness, false));

				if(data.hasExtra(ActivityManageActionBrightnessSetting.intentNameBrightnessValue))
					ruleToEdit.getActionSet().get(editIndex).setParameter2(String.valueOf(data.getIntExtra(ActivityManageActionBrightnessSetting.intentNameBrightnessValue, 0)));

				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionVibrateAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
				newAction.setParameter2(data.getStringExtra("vibratePattern"));
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionSendBroadcastAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
				newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionRunExecutableAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
				newAction.setParameter1(data.getBooleanExtra(intentNameActionParameter1, false));
				newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionMakePhoneCallAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
				newAction.setParameter1(data.getBooleanExtra(intentNameActionParameter1, false));
				newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionSetVariableAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
				newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionWakeLockAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
				newAction.setParameter1(data.getBooleanExtra(intentNameActionParameter1, false));
				newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionControlMediaAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
				newAction.setParameter2(data.getStringExtra(ActivityManageRule.intentNameActionParameter2));
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionSetWifiAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
				newAction.setParameter1(data.getBooleanExtra(ActivityManageRule.intentNameActionParameter1, true));
				newAction.setParameter2(data.getStringExtra(ActivityManageRule.intentNameActionParameter2));
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionCreateNotificationAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
				newAction.setParameter2(
											data.getStringExtra(ActivityManageActionCreateNotification.intentNameNotificationTitle)
												+ Action.actionParameter2Split +
											data.getStringExtra(ActivityManageActionCreateNotification.intentNameNotificationText)
										);
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionCloseNotificationAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
				newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionVibrateEdit)
		{
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				if(data.hasExtra("vibratePattern"))
					ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra("vibratePattern"));

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionSendBroadcastEdit)
		{
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				if(data.hasExtra(intentNameActionParameter2))
					ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionWakeLockEdit)
		{
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				if(data.hasExtra(intentNameActionParameter1))
					ruleToEdit.getActionSet().get(editIndex).setParameter1(data.getBooleanExtra(intentNameActionParameter1, true));

				if(data.hasExtra(intentNameActionParameter2))
					ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionRunExecutableEdit)
		{
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				if(data.hasExtra(intentNameActionParameter1) && data.hasExtra(intentNameActionParameter2))
				{
					ruleToEdit.getActionSet().get(editIndex).setParameter1(data.getBooleanExtra(intentNameActionParameter1, false));
					ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));
				}

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionMakePhoneCallEdit)
		{
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				if(data.hasExtra(intentNameActionParameter1) && data.hasExtra(intentNameActionParameter2))
				{
					ruleToEdit.getActionSet().get(editIndex).setParameter1(data.getBooleanExtra(intentNameActionParameter1, false));
					ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));
				}

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionSetVariableEdit)
		{
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				if(data.hasExtra(intentNameActionParameter2))
				{
					ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));
				}

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionSetWifiEdit)
		{
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				if(data.hasExtra(intentNameActionParameter1) && data.hasExtra(intentNameActionParameter2))
				{
					ruleToEdit.getActionSet().get(editIndex).setParameter1(data.getBooleanExtra(intentNameActionParameter1, false));
					ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));
				}

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionControlMediaEdit)
		{
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				if(data.hasExtra(intentNameActionParameter2))
					ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionCreateNotificationEdit)
		{
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				if(data.hasExtra(ActivityManageActionCreateNotification.intentNameNotificationTitle))
					ruleToEdit.getActionSet().get(editIndex).setParameter2(
										data.getStringExtra(ActivityManageActionCreateNotification.intentNameNotificationTitle)
											+ Action.actionParameter2Split +
										data.getStringExtra(ActivityManageActionCreateNotification.intentNameNotificationText)
												);

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionCloseNotificationEdit)
		{
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				if(data.hasExtra(intentNameActionParameter2))
					ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionPlaySoundAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
				newAction.setParameter1(data.getBooleanExtra(intentNameActionParameter1, false));
				newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionPlaySoundEdit)
		{
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				if(data.hasExtra(intentNameActionParameter1))
					ruleToEdit.getActionSet().get(editIndex).setParameter1(data.getBooleanExtra(intentNameActionParameter1, false));

				if(data.hasExtra(intentNameActionParameter2))
					ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionSendTextMessageAdd)
		{
			if(resultCode == RESULT_OK)
			{
				ActivityManageActionSendTextMessage.resultingAction.setParentRule(ruleToEdit);
				ruleToEdit.getActionSet().add(ActivityManageActionSendTextMessage.resultingAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionSendTextMessageEdit)
		{
			if(resultCode == RESULT_OK)
			{
				newAction = ActivityManageActionSendTextMessage.resultingAction;
				newAction.setParentRule(ruleToEdit);
				//ruleToEdit.getActionSet().add(ActivityManageActionSendTextMessage.resultingAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeTriggerDeviceOrientationAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newTrigger.setTriggerParameter(data.getBooleanExtra(ActivityManageRule.intentNameTriggerParameter1, true));
				newTrigger.setTriggerParameter2(data.getStringExtra(ActivityManageTriggerDeviceOrientation.vectorFieldName));
				newTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().add(newTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerDeviceOrientationEdit)
		{
			if(resultCode == RESULT_OK)
			{
				Trigger editedTrigger = new Trigger();
				editedTrigger.setTriggerType(Trigger_Enum.deviceOrientation);
				editedTrigger.setTriggerParameter(data.getBooleanExtra(ActivityManageRule.intentNameTriggerParameter1, true));
				editedTrigger.setTriggerParameter2(data.getStringExtra(ActivityManageTriggerDeviceOrientation.vectorFieldName));
				editedTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().set(editIndex, editedTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerProfileAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newTrigger.setTriggerParameter(data.getBooleanExtra(ActivityManageRule.intentNameTriggerParameter1, true));
				newTrigger.setTriggerParameter2(data.getStringExtra(ActivityManageRule.intentNameTriggerParameter2));
				newTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().add(newTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerProfileEdit)
		{
			if(resultCode == RESULT_OK)
			{
				Trigger editedTrigger = new Trigger();
				editedTrigger.setTriggerType(Trigger_Enum.profileActive);
				editedTrigger.setTriggerParameter(data.getBooleanExtra(ActivityManageRule.intentNameTriggerParameter1, true));
				editedTrigger.setTriggerParameter2(data.getStringExtra(ActivityManageRule.intentNameTriggerParameter2));
				editedTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().set(editIndex, editedTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerBroadcastReceivedAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newTrigger.setTriggerParameter(data.getBooleanExtra(ActivityManageRule.intentNameTriggerParameter1, true));
				newTrigger.setTriggerParameter2(data.getStringExtra(ActivityManageRule.intentNameTriggerParameter2));
				newTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().add(newTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerBroadcastReceivedEdit)
		{
			if(resultCode == RESULT_OK)
			{
				Trigger editedTrigger = new Trigger();
				editedTrigger.setTriggerType(Trigger_Enum.broadcastReceived);
				editedTrigger.setTriggerParameter(data.getBooleanExtra(ActivityManageRule.intentNameTriggerParameter1, true));
				editedTrigger.setTriggerParameter2(data.getStringExtra(ActivityManageRule.intentNameTriggerParameter2));
				editedTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().set(editIndex, editedTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerTetheringAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newTrigger.setTriggerParameter(data.getBooleanExtra(intentNameTriggerParameter1, true));
				newTrigger.setTriggerParameter2(data.getStringExtra(intentNameTriggerParameter2));
				newTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().add(newTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerSubSystemStateAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newTrigger.setTriggerParameter(data.getBooleanExtra(intentNameTriggerParameter1, true));
				newTrigger.setTriggerParameter2(data.getStringExtra(intentNameTriggerParameter2));
				newTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().add(newTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerCheckVariableAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newTrigger.setTriggerParameter(data.getBooleanExtra(intentNameTriggerParameter1, true));
				newTrigger.setTriggerParameter2(data.getStringExtra(intentNameTriggerParameter2));
				newTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().add(newTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerCalendarEventAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newTrigger.setTriggerParameter(data.getBooleanExtra(intentNameTriggerParameter1, true));
				newTrigger.setTriggerParameter2(data.getStringExtra(intentNameTriggerParameter2));
				newTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().add(newTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerTetheringEdit)
		{
			if(resultCode == RESULT_OK)
			{
				Trigger editedTrigger = new Trigger();
				editedTrigger.setTriggerType(Trigger_Enum.tethering);
				editedTrigger.setTriggerParameter(data.getBooleanExtra(intentNameTriggerParameter1, true));
				editedTrigger.setTriggerParameter2(data.getStringExtra(intentNameTriggerParameter2));
				editedTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().set(editIndex, editedTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerSubSystemStateEdit)
		{
			if(resultCode == RESULT_OK)
			{
				Trigger editedTrigger = new Trigger();
				editedTrigger.setTriggerType(Trigger_Enum.subSystemState);
				editedTrigger.setTriggerParameter(data.getBooleanExtra(intentNameTriggerParameter1, true));
				editedTrigger.setTriggerParameter2(data.getStringExtra(intentNameTriggerParameter2));
				editedTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().set(editIndex, editedTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerCheckVariableEdit)
		{
			if(resultCode == RESULT_OK)
			{
				Trigger editedTrigger = new Trigger();
				editedTrigger.setTriggerType(Trigger_Enum.checkVariable);
				editedTrigger.setTriggerParameter(data.getBooleanExtra(intentNameTriggerParameter1, true));
				editedTrigger.setTriggerParameter2(data.getStringExtra(intentNameTriggerParameter2));
				editedTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().set(editIndex, editedTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeTriggerCalendarEventEdit)
		{
			if(resultCode == RESULT_OK)
			{
				Trigger editedTrigger = new Trigger();
				editedTrigger.setTriggerType(Trigger_Enum.calendarEvent);
				editedTrigger.setTriggerParameter(data.getBooleanExtra(intentNameTriggerParameter1, true));
				editedTrigger.setTriggerParameter2(data.getStringExtra(intentNameTriggerParameter2));
				editedTrigger.setParentRule(ruleToEdit);
				ruleToEdit.getTriggerSet().set(editIndex, editedTrigger);
				this.refreshTriggerList();
			}
		}
		else if(requestCode == requestCodeActionCopyTextToClipboardAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
				newAction.setParameter1(data.getBooleanExtra(intentNameActionParameter1, false));
				newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionCopyTextToClipboardEdit)
		{
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

				if(data.hasExtra(intentNameActionParameter2))
				{
					ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));
				}

				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionSetLocationServiceAdd)
		{
			if(resultCode == RESULT_OK)
			{
				newAction.setParentRule(ruleToEdit);
//				newAction.setParameter1(data.getBooleanExtra(intentNameActionParameter1, false));
				newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
				ruleToEdit.getActionSet().add(newAction);
				this.refreshActionList();
			}
		}
		else if(requestCode == requestCodeActionSetLocationServiceEdit)
		{
			if(resultCode == RESULT_OK)
			{
				ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);
//				ruleToEdit.getActionSet().get(editIndex).setParameter1(data.getBooleanExtra(intentNameActionParameter1, false));

				if(data.hasExtra(intentNameActionParameter2))
				{
					ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));
				}

				this.refreshActionList();
			}
		}
        else if(requestCode == requestCodeActionSetSystemSettingAdd)
        {
            if(resultCode == RESULT_OK)
            {
                newAction.setParentRule(ruleToEdit);
//				newAction.setParameter1(data.getBooleanExtra(intentNameActionParameter1, false));
                newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
                ruleToEdit.getActionSet().add(newAction);
                this.refreshActionList();
            }
        }
        else if(requestCode == requestCodeActionSetSystemSettingEdit)
        {
            if(resultCode == RESULT_OK)
            {
                ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);

                if(data.hasExtra(intentNameActionParameter2))
                {
                    ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));
                }

                this.refreshActionList();
            }
        }
        else if(requestCode == requestCodeActionAnswerPhoneCallAdd)
        {
            if(resultCode == RESULT_OK)
            {
                newAction.setParentRule(ruleToEdit);
                newAction.setAction(Action_Enum.answerPhoneCall);
                newAction.setParameter1(data.getBooleanExtra(intentNameActionParameter1, true));
                newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
                ruleToEdit.getActionSet().add(newAction);
                this.refreshActionList();
            }
        }
        else if(requestCode == requestCodeActionAnswerPhoneCallEdit)
        {
            if(resultCode == RESULT_OK)
            {
                ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);
                ruleToEdit.getActionSet().get(editIndex).setParameter1(data.getBooleanExtra(intentNameActionParameter1, true));
                if(data.hasExtra(intentNameActionParameter2))
                    ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));
                this.refreshActionList();
            }
        }
        else if(requestCode == requestCodeActionSpeakerphoneAdd)
        {
            if(resultCode == RESULT_OK)
            {
                newAction.setParentRule(ruleToEdit);
                newAction.setAction(Action_Enum.setSpeakerphone);
                newAction.setParameter1(data.getBooleanExtra(intentNameActionParameter1, true));
                newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
                ruleToEdit.getActionSet().add(newAction);
                this.refreshActionList();
            }
        }
        else if(requestCode == requestCodeActionSpeakerphoneEdit)
        {
            if(resultCode == RESULT_OK)
            {
                ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);
                ruleToEdit.getActionSet().get(editIndex).setParameter1(data.getBooleanExtra(intentNameActionParameter1, true));
                if(data.hasExtra(intentNameActionParameter2))
                    ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));
                this.refreshActionList();
            }
        }
        else if(requestCode == requestCodeActionLocalBridgeAdd)
        {
            if(resultCode == RESULT_OK)
            {
                newAction.setParentRule(ruleToEdit);
                newAction.setAction(Action_Enum.localBridge);
                newAction.setParameter1(data.getBooleanExtra(intentNameActionParameter1, true));
                newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
                ruleToEdit.getActionSet().add(newAction);
                this.refreshActionList();
            }
        }
        else if(requestCode == requestCodeActionLocalBridgeEdit)
        {
            if(resultCode == RESULT_OK)
            {
                ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);
                ruleToEdit.getActionSet().get(editIndex).setParameter1(data.getBooleanExtra(intentNameActionParameter1, true));
                if(data.hasExtra(intentNameActionParameter2))
                    ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));
                this.refreshActionList();
            }
        }
        else if(requestCode == requestCodeActionTermuxCommandAdd)
        {
            if(resultCode == RESULT_OK)
            {
                newAction.setParentRule(ruleToEdit);
                newAction.setAction(Action_Enum.termuxCommand);
                newAction.setParameter1(data.getBooleanExtra(intentNameActionParameter1, true));
                newAction.setParameter2(data.getStringExtra(intentNameActionParameter2));
                ruleToEdit.getActionSet().add(newAction);
                this.refreshActionList();
            }
        }
        else if(requestCode == requestCodeActionTermuxCommandEdit)
        {
            if(resultCode == RESULT_OK)
            {
                ruleToEdit.getActionSet().get(editIndex).setParentRule(ruleToEdit);
                ruleToEdit.getActionSet().get(editIndex).setParameter1(data.getBooleanExtra(intentNameActionParameter1, true));
                if(data.hasExtra(intentNameActionParameter2))
                    ruleToEdit.getActionSet().get(editIndex).setParameter2(data.getStringExtra(intentNameActionParameter2));
                this.refreshActionList();
            }
        }
	}

	protected AlertDialog getActionTypeDialog()
	{
		final ArrayList<Item> items = new ArrayList<Item>();
		final ArrayList<Action_Enum> visibleActionTypes = new ArrayList<Action_Enum>();

		CharSequence[] types = Action.getActionTypesAsArray();
		CharSequence[] typesLong = Action.getActionTypesFullNameStringAsArray(this);
		boolean hasCallPhone = ActivityPermissions.isPermissionDeclaredInManifest(ActivityManageRule.this, Manifest.permission.CALL_PHONE);
		boolean hasAnswerCalls = ActivityPermissions.isPermissionDeclaredInManifest(ActivityManageRule.this, Manifest.permission.ANSWER_PHONE_CALLS);
		boolean hasSendSms = ActivityPermissions.isPermissionDeclaredInManifest(ActivityManageRule.this, Manifest.permission.SEND_SMS);
		boolean hasAccessibility = ActivityPermissions.isServiceAvailable(Miscellaneous.getAnyContext(), "MyAccessibilityService");

		for(int i=0; i<types.length; i++)
		{
			Action_Enum currentAction = Action_Enum.valueOf(types[i].toString());
			if (!isActionVisibleInPicker(currentAction, BuildConfig.FLAVOR, hasCallPhone, hasAnswerCalls, hasSendSms, hasAccessibility))
				continue;

			if(currentAction == Action_Enum.setWifi)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.wifi)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.setBluetooth)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.bluetooth)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.setUsbTethering || currentAction == Action_Enum.setWifiTethering || currentAction == Action_Enum.setBluetoothTethering)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.router)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.setDisplayRotation)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.displayrotation)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.waitBeforeNextAction)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.wait)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.setAirplaneMode)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.plane)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.turnScreenOnOrOff)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.smartphone)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.changeSoundProfile || currentAction == Action_Enum.setRingerOrDnd || currentAction == Action_Enum.setVolumeLevel || currentAction == Action_Enum.playSound || currentAction == Action_Enum.setSpeakerphone)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.sound)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.triggerUrl || currentAction == Action_Enum.localBridge || currentAction == Action_Enum.openUrl || currentAction == Action_Enum.toggleBridgeHelper)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.triggerurl)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.startOtherActivity)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.startprogram)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.setDataConnection)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.dataconnection)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.speakText)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.talking)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.playMusic || currentAction == Action_Enum.controlMediaPlayback)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.tune)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.setScreenBrightness || currentAction == Action_Enum.toggleFlashlight)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.brightness)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.vibrate)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.vibrate)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.createNotification || currentAction == Action_Enum.closeNotification)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.notification)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.sendBroadcast)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.megaphone)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.wakelock)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.coffee)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.runExecutable || currentAction == Action_Enum.termuxCommand || currentAction == Action_Enum.writeLogEntry)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.script)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.startPhoneCall || currentAction == Action_Enum.stopPhoneCall || currentAction == Action_Enum.answerPhoneCall || currentAction == Action_Enum.modifyCallerList)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.phone)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.sendTextMessage)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.message)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.copyToClipboard)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.clipboard)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.setVariable)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.variable)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.setLocationService)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.compass_small)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.takeScreenshot)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.copier)); visibleActionTypes.add(currentAction); }
			else if(currentAction == Action_Enum.setSystemSetting)
			{ items.add(new Item(typesLong[i].toString(), R.drawable.gears_small)); visibleActionTypes.add(currentAction); }
			else
			{ items.add(new Item(typesLong[i].toString(), R.drawable.placeholder)); visibleActionTypes.add(currentAction); }
		}

		ListAdapter adapter = new ArrayAdapter<Item>(this, android.R.layout.select_dialog_item, android.R.id.text1, items)
		{
			public View getView(int position, View convertView, ViewGroup parent)
			{
				//User super class to create the View
				View v = super.getView(position, convertView, parent);

				TextView tv = (TextView)v.findViewById(android.R.id.text1);

				//Put the image on the TextView
				tv.setCompoundDrawablesWithIntrinsicBounds(items.get(position).icon, 0, 0, 0);

				//Add margin between image and text (support various screen densities)
				int dp5 = (int) (5 * getResources().getDisplayMetrics().density + 0.5f);
				tv.setCompoundDrawablePadding(dp5);

				return v;
			}
		};

		AlertDialog.Builder builder = new AlertDialog.Builder(this)
			.setTitle(getResources().getString(R.string.selectTypeOfAction))
			.setAdapter(adapter, new DialogInterface.OnClickListener()
			{
				public void onClick(DialogInterface dialog, int which)
				{
					newAction = new Action();

					Action_Enum selectedAction = visibleActionTypes.get(which);
					if(selectedAction == Action_Enum.triggerUrl)
					{
						//launch other activity to enter a url and parameters;
						newAction.setAction(Action_Enum.triggerUrl);
						Intent editTriggerIntent = new Intent(context, ActivityManageActionTriggerUrl.class);
						startActivityForResult(editTriggerIntent, requestCodeActionTriggerUrlAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.setWifi.toString()))
					{
						newAction.setAction(Action_Enum.setWifi);
						Intent editSetWifiIntent = new Intent(context, ActivityManageActionWifi.class);
						startActivityForResult(editSetWifiIntent, requestCodeActionSetWifiAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.setBluetooth.toString()))
					{
						if(!getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH))
							Miscellaneous.messageBox("Bluetooth", getResources().getString(R.string.deviceDoesNotHaveBluetooth), ActivityManageRule.this).show();;
						newAction.setAction(Action_Enum.setBluetooth);
						getActionParameter1Dialog(ActivityManageRule.this).show();
					}
					else if(selectedAction.toString().equals(Action_Enum.setUsbTethering.toString()))
					{
						newAction.setAction(Action_Enum.setUsbTethering);
						getActionParameter1Dialog(ActivityManageRule.this).show();

						if(Build.VERSION.SDK_INT > Build.VERSION_CODES.GINGERBREAD_MR1)
							Miscellaneous.messageBox(context.getResources().getString(R.string.warning), context.getResources().getString(R.string.usbTetheringFailForAboveGingerbread), context).show();
					}
					else if(selectedAction.toString().equals(Action_Enum.setWifiTethering.toString()))
					{
						newAction.setAction(Action_Enum.setWifiTethering);
						getActionParameter1Dialog(ActivityManageRule.this).show();
					}
					else if(selectedAction.toString().equals(Action_Enum.setBluetoothTethering.toString()))
					{
						newAction.setAction(Action_Enum.setBluetoothTethering);
						getActionParameter1Dialog(ActivityManageRule.this).show();

						if(!getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH))
							Miscellaneous.messageBox("Bluetooth", getResources().getString(R.string.deviceDoesNotHaveBluetooth), ActivityManageRule.this).show();;

						if(Build.VERSION.SDK_INT > Build.VERSION_CODES.O)
							Miscellaneous.messageBox(context.getResources().getString(R.string.notice), context.getResources().getString(R.string.btTetheringNotice), context).show();
					}
					else if(selectedAction.toString().equals(Action_Enum.setDisplayRotation.toString()))
					{
						newAction.setAction(Action_Enum.setDisplayRotation);
						getActionParameter1Dialog(ActivityManageRule.this).show();
					}
					else if(selectedAction.toString().equals(Action_Enum.changeSoundProfile.toString()))
					{
						if(Profile.getProfileCollection().size() > 0)
						{
							newAction.setAction(Action_Enum.changeSoundProfile);
							getActionSoundProfileDialog(context).show();
						}
						else
							Toast.makeText(context, getResources().getString(R.string.noProfilesCreateOneFirst), Toast.LENGTH_LONG).show();
					}
					else if(selectedAction.toString().equals(Action_Enum.startOtherActivity.toString()))
					{
						newAction.setAction(Action_Enum.startOtherActivity);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionStartActivity.class);
						startActivityForResult(intent, requestCodeActionStartActivityAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.waitBeforeNextAction.toString()))
					{
						newAction.setAction(Action_Enum.waitBeforeNextAction);
						getActionWaitBeforeNextActionDialog(ActivityManageRule.this).show();
					}
					else if(selectedAction.toString().equals(Action_Enum.turnScreenOnOrOff.toString()))
					{
						newAction.setAction(Action_Enum.turnScreenOnOrOff);
						getActionParameter1Dialog(ActivityManageRule.this).show();
					}
					else if(selectedAction.toString().equals(Action_Enum.setAirplaneMode.toString()))
					{
						newAction.setAction(Action_Enum.setAirplaneMode);
						getActionParameter1Dialog(ActivityManageRule.this).show();
						if(Build.VERSION.SDK_INT >= 17)
						{
							Miscellaneous.messageBox(getResources().getString(R.string.airplaneMode), getResources().getString(R.string.rootExplanation), ActivityManageRule.this).show();
						}
					}
					else if(selectedAction.toString().equals(Action_Enum.setDataConnection.toString()))
					{
						newAction.setAction(Action_Enum.setDataConnection);
						getActionParameter1Dialog(ActivityManageRule.this).show();
						Miscellaneous.messageBox(getResources().getString(R.string.actionDataConnection), getResources().getString(R.string.rootExplanation), ActivityManageRule.this).show();
					}
					else if(selectedAction.toString().equals(Action_Enum.speakText.toString()))
					{
						//launch other activity to enter a url and parameters;
						newAction.setAction(Action_Enum.speakText);
						ActivityManageActionSpeakText.resultingAction = null;
						Intent editTriggerIntent = new Intent(context, ActivityManageActionSpeakText.class);
						startActivityForResult(editTriggerIntent, requestCodeActionSpeakTextAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.sendTextMessage.toString()))
					{
						if(ActivityPermissions.isPermissionDeclaredInManifest(ActivityManageRule.this, Manifest.permission.SEND_SMS))
						{
							//launch other activity to enter parameters;
							newAction.setAction(Action_Enum.sendTextMessage);
							ActivityManageActionSendTextMessage.resultingAction = null;
							Intent editTriggerIntent = new Intent(context, ActivityManageActionSendTextMessage.class);
							startActivityForResult(editTriggerIntent, requestCodeActionSendTextMessageAdd);
						}
					}
					else if(selectedAction.toString().equals(Action_Enum.playMusic.toString()))
					{
						newAction.setAction(Action_Enum.playMusic);
						ruleToEdit.getActionSet().add(newAction);
						refreshActionList();
					}
					else if(selectedAction.toString().equals(Action_Enum.vibrate.toString()))
					{
						newAction.setAction(Action_Enum.vibrate);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionVibrate.class);
						startActivityForResult(intent, requestCodeActionVibrateAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.sendBroadcast.toString()))
					{
						newAction.setAction(Action_Enum.sendBroadcast);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionSendBroadcast.class);
						startActivityForResult(intent, requestCodeActionSendBroadcastAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.runExecutable.toString()))
					{
						newAction.setAction(Action_Enum.runExecutable);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionRunExecutable.class);
						startActivityForResult(intent, requestCodeActionRunExecutableAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.startPhoneCall.toString()))
					{
						newAction.setAction(Action_Enum.startPhoneCall);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionMakePhoneCall.class);
						startActivityForResult(intent, requestCodeActionMakePhoneCallAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.setVariable.toString()))
					{
						newAction.setAction(Action_Enum.setVariable);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionSetVariable.class);
						startActivityForResult(intent, requestCodeActionSetVariableAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.stopPhoneCall.toString()))
					{
						newAction.setAction(Action_Enum.stopPhoneCall);
						ruleToEdit.getActionSet().add(newAction);
						refreshActionList();
					}
					else if(selectedAction.toString().equals(Action_Enum.wakelock.toString()))
					{
						newAction.setAction(Action_Enum.wakelock);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionWakeLock.class);
						startActivityForResult(intent, requestCodeActionWakeLockAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.controlMediaPlayback.toString()))
					{
						newAction.setAction(Action_Enum.controlMediaPlayback);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionControlMedia.class);
						startActivityForResult(intent, requestCodeActionControlMediaAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.createNotification.toString()))
					{
						newAction.setAction(Action_Enum.createNotification);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionCreateNotification.class);
						startActivityForResult(intent, requestCodeActionCreateNotificationAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.closeNotification.toString()))
					{
						newAction.setAction(Action_Enum.closeNotification);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionCloseNotification.class);
						startActivityForResult(intent, requestCodeActionCloseNotificationAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.setScreenBrightness.toString()))
					{
						newAction.setAction(Action_Enum.setScreenBrightness);
						Intent actionScreenBrightnessIntent = new Intent(context, ActivityManageActionBrightnessSetting.class);
						startActivityForResult(actionScreenBrightnessIntent, requestCodeActionScreenBrightnessAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.playSound.toString()))
					{
						newAction.setAction(Action_Enum.playSound);
						Intent actionPlaySoundIntent = new Intent(context, ActivityManageActionPlaySound.class);
						startActivityForResult(actionPlaySoundIntent, requestCodeActionPlaySoundAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.copyToClipboard.toString()))
					{
						newAction.setAction(Action_Enum.copyToClipboard);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionCopyToClipboard.class);
						startActivityForResult(intent, requestCodeActionCopyTextToClipboardAdd);
					}
					else if(selectedAction.toString().equals(Action_Enum.takeScreenshot.toString()))
					{
						newAction.setAction(Action_Enum.takeScreenshot);
						ruleToEdit.getActionSet().add(newAction);
						refreshActionList();
					}
					else if(selectedAction.toString().equals(Action_Enum.setLocationService.toString()))
					{
						newAction.setAction(Action_Enum.setLocationService);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionLocationService.class);
						startActivityForResult(intent, requestCodeActionSetLocationServiceAdd);
					}
					else if(selectedAction == Action_Enum.setSystemSetting)
                    {
                        newAction.setAction(Action_Enum.setSystemSetting);
                        Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionSetSystemSetting.class);
                        startActivityForResult(intent, requestCodeActionSetSystemSettingAdd);
                    }
					else if(selectedAction == Action_Enum.answerPhoneCall)
					{
						newAction.setAction(Action_Enum.answerPhoneCall);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionCallControl.class);
						intent.putExtra(ActivityManageActionCallControl.EXTRA_MODE, ActivityManageActionCallControl.MODE_ANSWER);
						startActivityForResult(intent, requestCodeActionAnswerPhoneCallAdd);
					}
					else if(selectedAction == Action_Enum.setSpeakerphone)
					{
						newAction.setAction(Action_Enum.setSpeakerphone);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionCallControl.class);
						intent.putExtra(ActivityManageActionCallControl.EXTRA_MODE, ActivityManageActionCallControl.MODE_SPEAKERPHONE);
						startActivityForResult(intent, requestCodeActionSpeakerphoneAdd);
					}
					else if(selectedAction == Action_Enum.localBridge)
					{
						newAction.setAction(Action_Enum.localBridge);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionLocalBridge.class);
						startActivityForResult(intent, requestCodeActionLocalBridgeAdd);
					}
					else if(selectedAction == Action_Enum.termuxCommand)
					{
						newAction.setAction(Action_Enum.termuxCommand);
						Intent intent = new Intent(ActivityManageRule.this, ActivityManageActionTermuxCommand.class);
						startActivityForResult(intent, requestCodeActionTermuxCommandAdd);
					}
					else if(selectedAction == Action_Enum.toggleFlashlight)
					{
						newAction.setAction(Action_Enum.toggleFlashlight);
						getActionToggleDialog("Flashlight", "Turn ON", "Turn OFF").show();
					}
					else if(selectedAction == Action_Enum.setRingerOrDnd)
					{
						newAction.setAction(Action_Enum.setRingerOrDnd);
						getActionChoiceDialog("Ringer / Do Not Disturb", new String[]{"normal", "vibrate", "silent", "dnd_on", "dnd_off"}).show();
					}
					else if(selectedAction == Action_Enum.setVolumeLevel)
					{
						newAction.setAction(Action_Enum.setVolumeLevel);
						getActionChoiceDialog("Volume Level", new String[]{"ring;100", "ring;50", "ring;0", "media;50", "call;80", "restore"}).show();
					}
					else if(selectedAction == Action_Enum.modifyCallerList)
					{
						newAction.setAction(Action_Enum.modifyCallerList);
						getActionChoiceDialog("Update Caller List", new String[]{"BLOCKLIST;{caller}", "ALLOWLIST;{caller}", "UNBLOCK;{caller}"}).show();
					}
					else if(selectedAction == Action_Enum.toggleBridgeHelper)
					{
						newAction.setAction(Action_Enum.toggleBridgeHelper);
						getActionToggleDialog("Screening Helper", "Pause Screening", "Resume Screening").show();
					}
					else if(selectedAction == Action_Enum.writeLogEntry)
					{
						newAction.setAction(Action_Enum.writeLogEntry);
						getActionTextInputDialog("Screening Log Entry", "Enter log note (supports {caller}, {intent}, {summary})", "Rule triggered by {caller} ({intent})").show();
					}
					else if(selectedAction == Action_Enum.openUrl)
					{
						newAction.setAction(Action_Enum.openUrl);
						getActionTextInputDialog("Open HTTPS URL", "HTTPS URL only (requires Settings opt-in)", "https://example.com").show();
					}
				}
			});

		return builder.create();
	}
	private AlertDialog getActionSoundProfileDialog(final Context myContext)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(context);
		alertDialogBuilder.setTitle(getResources().getString(R.string.selectSoundProfile));
		
		final String[] choices;
//		choices = new String[]{"silent", "vibrate", "normal"};
		ArrayList<String> list = Profile.getProfileCollectionString();
		choices = list.toArray(new String[list.size()]);
		
		alertDialogBuilder.setItems(choices, new DialogInterface.OnClickListener()
		{
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				newAction.setParameter2(choices[which]);
				ruleToEdit.getActionSet().add(newAction);
				refreshActionList();
			}
		});
		AlertDialog alertDialog = alertDialogBuilder.create();
		
		return alertDialog;
	}
	
	private AlertDialog getTriggerDeleteDialog(Context myContext, final Trigger triggerToBeDeleted)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(context);
		alertDialogBuilder.setTitle(getResources().getString(R.string.whatToDoWithTrigger));
		alertDialogBuilder.setItems(new String[]{getResources().getString(R.string.delete)}, new DialogInterface.OnClickListener()
		{			
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				// Only 1 choice at the moment, no need to check
				ruleToEdit.getTriggerSet().remove(triggerToBeDeleted);
				refreshTriggerList();
			}
		});
		AlertDialog alertDialog = alertDialogBuilder.create();
		
		return alertDialog;
	}
	private AlertDialog getActionDeleteDialog(Context myContext, final Action actionToBeDeleted)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(context);
		alertDialogBuilder.setTitle(getResources().getString(R.string.whatToDoWithAction));
		alertDialogBuilder.setItems(new String[] { getResources().getString(R.string.delete), getResources().getString(R.string.moveUp), getResources().getString(R.string.moveDown), "Duplicate Action", "Step Policy / Cleanup / Timeout..." }, new DialogInterface.OnClickListener()
		{			
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				int positionOfSelected;
				switch(which)
				{
					case 0:
						// Delete
						if(ruleToEdit.getActionSet().remove(actionToBeDeleted))
						{
							refreshActionList();
						}
						break;
					case 1:
						// Move up
						positionOfSelected = ruleToEdit.getActionSet().indexOf(actionToBeDeleted);
						if(positionOfSelected > 0)
						{
							Miscellaneous.logEvent("i", "Swap", "Swapping positions " + String.valueOf(positionOfSelected) + " and " + String.valueOf(positionOfSelected-1), 4);
							Collections.swap(ruleToEdit.getActionSet(), positionOfSelected, positionOfSelected-1);
							refreshActionList();
						}
						else
						{
							// Is already at the top
							Toast.makeText(ActivityManageRule.this, getResources().getString(R.string.cantMoveUp), Toast.LENGTH_LONG).show();
						}
						break;
					case 2:
						// Move down
						positionOfSelected = ruleToEdit.getActionSet().indexOf(actionToBeDeleted);
						Miscellaneous.logEvent("i", "Swap", "Swapping positions " + String.valueOf(positionOfSelected) + " and " + String.valueOf(positionOfSelected+1), 4);
						if(positionOfSelected < ruleToEdit.getActionSet().size()-1)
						{
							Collections.swap(ruleToEdit.getActionSet(), positionOfSelected, positionOfSelected+1);
							refreshActionList();
						}
						else
						{
							// Is already at the bottom
							Toast.makeText(ActivityManageRule.this, getResources().getString(R.string.cantMoveDown), Toast.LENGTH_LONG).show();
						}
						break;
					case 3:
						positionOfSelected = ruleToEdit.getActionSet().indexOf(actionToBeDeleted);
						Action duplicated = actionToBeDeleted.copyAction();
						ruleToEdit.getActionSet().add(Math.min(positionOfSelected + 1, ruleToEdit.getActionSet().size()), duplicated);
						refreshActionList();
						break;
					case 4:
						showActionStepPolicyDialog(actionToBeDeleted);
						break;
				}
			}
		});
		AlertDialog alertDialog = alertDialogBuilder.create();
		
		return alertDialog;
	}

	private void showActionStepPolicyDialog(final Action target)
	{
		LinearLayout panel = new LinearLayout(this);
		panel.setOrientation(LinearLayout.VERTICAL);
		int pad = (int) (16 * getResources().getDisplayMetrics().density);
		panel.setPadding(pad, pad, pad, 0);

		final CheckBox cbCleanup = new CheckBox(this);
		cbCleanup.setText("Run as guaranteed Cleanup step (finally)");
		cbCleanup.setChecked(target.isCleanupStep());
		panel.addView(cbCleanup);

		final EditText etTimeout = new EditText(this);
		etTimeout.setInputType(InputType.TYPE_CLASS_NUMBER);
		etTimeout.setHint("Step timeout ms (0 = default)");
		etTimeout.setText(target.getTimeoutMs() > 0 ? String.valueOf(target.getTimeoutMs()) : "0");
		panel.addView(etTimeout);

		final String[] policyChoices = new String[]{"CONTINUE", "STOP", "RUN_CLEANUP"};
		final int[] selIdx = new int[]{0};
		for (int i = 0; i < policyChoices.length; i++)
		{
			if (policyChoices[i].equals(target.getFailurePolicy().name()))
				selIdx[0] = i;
		}
		final Button bPolicy = new Button(this);
		bPolicy.setText("On Failure: " + policyChoices[selIdx[0]]);
		bPolicy.setOnClickListener(v -> {
			selIdx[0] = (selIdx[0] + 1) % policyChoices.length;
			bPolicy.setText("On Failure: " + policyChoices[selIdx[0]]);
		});
		panel.addView(bPolicy);

		new AlertDialog.Builder(this)
				.setTitle("Action Execution Policy")
				.setView(panel)
				.setPositiveButton(android.R.string.ok, (d, w) -> {
					target.setCleanupStep(cbCleanup.isChecked());
					target.setFailurePolicy(ActionSequencer.FailurePolicy.fromString(policyChoices[selIdx[0]]));
					long tMs = 0L;
					try { tMs = Long.parseLong(etTimeout.getText().toString().trim()); }
					catch (NumberFormatException ignored) {}
					target.setTimeoutMs(Math.min(Math.max(0L, tMs), ActionSequencer.MAX_TOTAL_RUNTIME_MS));
					refreshActionList();
				})
				.setNegativeButton(android.R.string.cancel, null)
				.show();
	}

	private AlertDialog getActionWaitBeforeNextActionDialog(final Context myContext)
	{
		AlertDialog.Builder alertDialog = new AlertDialog.Builder(this);

		alertDialog.setTitle(myContext.getResources().getString(R.string.waitBeforeNextAction));
		alertDialog.setMessage("Enter wait delay in milliseconds (100 - 300000 ms), or choose a preset:");

		LinearLayout container = new LinearLayout(this);
		container.setOrientation(LinearLayout.VERTICAL);
		int pad = (int) (12 * getResources().getDisplayMetrics().density);
		container.setPadding(pad, pad, pad, 0);

		final EditText input = new EditText(this);
		input.setInputType(InputType.TYPE_CLASS_NUMBER);
		input.setText("5000");
		container.addView(input);

		LinearLayout presetRow = new LinearLayout(this);
		presetRow.setOrientation(LinearLayout.HORIZONTAL);
		final int[] presetsMs = new int[]{2000, 5000, 15000, 30000};
		final String[] presetLabels = new String[]{"2s", "5s", "15s", "30s"};
		for (int i = 0; i < presetsMs.length; i++)
		{
			final int val = presetsMs[i];
			Button b = new Button(this);
			b.setText(presetLabels[i]);
			b.setOnClickListener(v -> input.setText(String.valueOf(val)));
			presetRow.addView(b);
		}
		container.addView(presetRow);
		alertDialog.setView(container);

		alertDialog.setPositiveButton("Ok", new DialogInterface.OnClickListener()
		{
			public void onClick(DialogInterface dialog, int whichButton)
			{
				long ms = 0L;
				try { ms = Long.parseLong(input.getText().toString().trim()); }
				catch (NumberFormatException ignored) {}
				if (ms < 100L || ms > 300000L)
				{
					Toast.makeText(myContext, "Enter delay between 100 and 300000 ms.", Toast.LENGTH_LONG).show();
					getActionWaitBeforeNextActionDialog(ActivityManageRule.this).show();
				}
				else
				{
					newAction.setParameter2(String.valueOf(ms));
					newAction.toString();
					ruleToEdit.getActionSet().add(newAction);
					refreshActionList();
				}
			}
		});

		alertDialog.setNegativeButton(myContext.getResources().getString(R.string.cancel), new DialogInterface.OnClickListener()
		{
			public void onClick(DialogInterface dialog, int whichButton)
			{
			}
		});

		return alertDialog.create();
	}

	private AlertDialog getActionToggleDialog(String title, String trueLabel, String falseLabel)
	{
		return new AlertDialog.Builder(this)
				.setTitle(title)
				.setItems(new String[]{trueLabel, falseLabel}, (d, which) -> {
					newAction.setParameter1(which == 0);
					newAction.setParameter2("");
					ruleToEdit.getActionSet().add(newAction);
					refreshActionList();
				})
				.create();
	}

	private AlertDialog getActionChoiceDialog(String title, final String[] choices)
	{
		return new AlertDialog.Builder(this)
				.setTitle(title)
				.setItems(choices, (d, which) -> {
					String val = choices[which];
					newAction.setParameter1("restore".equals(val));
					newAction.setParameter2(val);
					ruleToEdit.getActionSet().add(newAction);
					refreshActionList();
				})
				.create();
	}

	private AlertDialog getActionTextInputDialog(String title, String message, String defaultVal)
	{
		final EditText input = new EditText(this);
		input.setText(defaultVal);
		return new AlertDialog.Builder(this)
				.setTitle(title)
				.setMessage(message)
				.setView(input)
				.setPositiveButton("Ok", (d, w) -> {
					newAction.setParameter2(input.getText().toString().trim());
					ruleToEdit.getActionSet().add(newAction);
					refreshActionList();
				})
				.setNegativeButton(getResources().getString(R.string.cancel), null)
				.create();
	}

	private AlertDialog getActionWakeupDeviceDialog(final Context myContext)
	{
		AlertDialog.Builder alertDialog = new AlertDialog.Builder(this);

		alertDialog.setTitle(myContext.getResources().getString(R.string.wakeupDevice));
		alertDialog.setMessage(myContext.getResources().getString(R.string.wakeupDeviceValue));

		// Set an EditText view to get user input 
		final EditText input = new EditText(this);
		input.setInputType(InputType.TYPE_CLASS_NUMBER);
		alertDialog.setView(input);

		alertDialog.setPositiveButton("Ok", new DialogInterface.OnClickListener()
		{
			public void onClick(DialogInterface dialog, int whichButton)
			{
				if(input.getText().toString().length() == 0| input.getText().toString().contains(",") | input.getText().toString().contains("."))
				{
					Toast.makeText(myContext, ActivityManageRule.this.getResources().getString(R.string.enterAPositiveValidNonDecimalNumber), Toast.LENGTH_LONG).show();
					getActionWakeupDeviceDialog(ActivityManageRule.this).show();
				}
				else
				{
					newAction.setParameter2(input.getText().toString());
					newAction.toString();
					ruleToEdit.getActionSet().add(newAction);
					refreshActionList();
				}
			}
		});

		alertDialog.setNegativeButton(myContext.getResources().getString(R.string.cancel), new DialogInterface.OnClickListener()
		{
			public void onClick(DialogInterface dialog, int whichButton)
			{
				// Canceled.
			}
		});

		return alertDialog.create();
	}
	
	private AlertDialog getActionParameter1Dialog(final Context myContext)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(context);
		alertDialogBuilder.setTitle(myContext.getResources().getString(R.string.selectToggleDirection));
		final String choices[] = { myContext.getString(R.string.activate), myContext.getString(R.string.deactivate) };
		alertDialogBuilder.setItems(choices, new DialogInterface.OnClickListener()
		{			
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				if(which == 0)
					newAction.setParameter1(true);
				else
					newAction.setParameter1(false);
				
				ruleToEdit.getActionSet().add(newAction);
				refreshActionList();				
			}
		});
		AlertDialog alertDialog = alertDialogBuilder.create();
		
		return alertDialog;
	}

	protected void refreshTriggerList()
	{
		Miscellaneous.logEvent("i", "ListView", "Attempting to update TriggerListView", 4);
		if(triggerListView.getAdapter() == null)
		{
			triggerListView.setAdapter(triggerListViewAdapter);
		}
		triggerListViewAdapter.notifyDataSetChanged();
	}
	protected void refreshActionList()
	{
		Miscellaneous.logEvent("i", "ListView", "Attempting to update ActionListView", 4);
		if(actionListView.getAdapter() == null)
		{
			actionListView.setAdapter(actionListViewAdapter);
		}
		actionListViewAdapter.notifyDataSetChanged();
	}
	
	public static class Item
	{
	    public final String text;
	    public final int icon;
	    
	    public Item(String text, Integer icon)
	    {
	        this.text = text;
	        this.icon = icon;
	    }
	    
	    @Override
	    public String toString() {
	        return text;
	    }
	}

	protected void hideKeyboard()
	{
		View view = this.getCurrentFocus();
		if (view != null)
		{
			InputMethodManager imm = (InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
			imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
		}
	}
}