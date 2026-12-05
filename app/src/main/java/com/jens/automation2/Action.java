package com.jens.automation2;

import android.content.Context;
import android.os.AsyncTask;
import android.os.Build;
import android.util.Log;
import android.widget.Toast;

import org.apache.commons.lang3.StringUtils;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;


public class Action
{
	Rule parentRule = null;

	public static final String actionParameter2Split = "ap2split";
	public static final String intentPairSeparator = "intPairSplit";
	public static final String actionParameters2SeparatorInner = "a2splitInner";
	public static final String actionParameters2SeparatorOuter = "a2splitOuter";
	public static final String vibrateSeparator = ",";
	public static final String httpErrorDefaultText = "HTTP_ERROR";

	public enum Action_Enum
	{
		setWifi,
		setBluetooth,
		setUsbTethering,
		setWifiTethering,
		setBluetoothTethering,
		setDisplayRotation,
		triggerUrl,
		changeSoundProfile,
		turnUsbTetheringOn,turnUsbTetheringOff,
		startOtherActivity,
		waitBeforeNextAction,
		turnScreenOnOrOff,
		setAirplaneMode,
		setDataConnection,
		speakText,
		playMusic,
		controlMediaPlayback,
		setScreenBrightness,
		playSound,
		vibrate,
		createNotification,
		closeNotification,
		sendBroadcast,
		runExecutable,
		wakelock,
		setVariable,
		startPhoneCall,
		stopPhoneCall,
		answerPhoneCall,
		setSpeakerphone,
		localBridge,
		termuxCommand,
		copyToClipboard,
		setLocationService,
		sendTextMessage,
		takeScreenshot,
        setSystemSetting,
		toggleFlashlight,
		setRingerOrDnd,
		setVolumeLevel,
		modifyCallerList,
		toggleBridgeHelper,
		writeLogEntry,
		openUrl;

		public boolean isSensitiveAction()
		{
			switch (this)
			{
				case termuxCommand:
				case sendTextMessage:
				case localBridge:
				case triggerUrl:
				case startOtherActivity:
				case sendBroadcast:
				case runExecutable:
				case openUrl:
					return true;
				default:
					return false;
			}
		}

		public String getFullName(Context context)
		{
			switch(this)
			{
				case setWifi:
					return context.getResources().getString(R.string.actionSetWifi);
				case setBluetooth:
					return context.getResources().getString(R.string.actionSetBluetooth);
				case setWifiTethering:
					return context.getResources().getString(R.string.actionSetWifiTethering);
				case setBluetoothTethering:
					return context.getResources().getString(R.string.actionSetBluetoothTethering);
				case setUsbTethering:
					return context.getResources().getString(R.string.actionSetUsbTethering);
				case setDisplayRotation:
					return context.getResources().getString(R.string.actionSetDisplayRotation);
				case triggerUrl:
					return context.getResources().getString(R.string.actionTriggerUrl);
				case changeSoundProfile:
					return context.getResources().getString(R.string.actionChangeSoundProfile);
				case turnUsbTetheringOn:
					return context.getResources().getString(R.string.actionTurnUsbTetheringOn);
				case turnUsbTetheringOff:
					return context.getResources().getString(R.string.actionTurnUsbTetheringOff);
				case startOtherActivity:
					return context.getResources().getString(R.string.startOtherActivity);
				case waitBeforeNextAction:
					return context.getResources().getString(R.string.waitBeforeNextAction);
				case turnScreenOnOrOff:
					return context.getResources().getString(R.string.turnScreenOnOrOff);
				case vibrate:
					return context.getResources().getString(R.string.vibrate);
				case setAirplaneMode:
					return context.getResources().getString(R.string.airplaneMode);
				case setDataConnection:
					return context.getResources().getString(R.string.actionDataConnection);
				case speakText:
					return context.getResources().getString(R.string.actionSpeakText);
				case playMusic:
					return context.getResources().getString(R.string.actionPlayMusic);
				case controlMediaPlayback:
					return context.getResources().getString(R.string.actionMediaControl);
				case playSound:
					return context.getResources().getString(R.string.playSound);
				case sendTextMessage:
					return context.getResources().getString(R.string.sendTextMessage);
				case setScreenBrightness:
					return context.getResources().getString(R.string.setScreenBrightness);
				case createNotification:
					return context.getResources().getString(R.string.createNotification);
				case closeNotification:
					return context.getResources().getString(R.string.closeNotifications);
				case sendBroadcast:
					return context.getResources().getString(R.string.sendBroadcast);
				case runExecutable:
					return context.getResources().getString(R.string.runExecutable);
				case wakelock:
					return context.getResources().getString(R.string.keepDeviceAwake);
				case setVariable:
					return context.getResources().getString(R.string.setVariable);
				case startPhoneCall:
					return context.getResources().getString(R.string.startPhoneCall);
				case stopPhoneCall:
					return context.getResources().getString(R.string.endPhoneCall);
				case answerPhoneCall:
					return context.getResources().getString(R.string.actionAnswerPhoneCall);
				case setSpeakerphone:
					return context.getResources().getString(R.string.actionSpeakerphoneRouting);
				case localBridge:
					return context.getResources().getString(R.string.actionLocalBridge);
				case termuxCommand:
					return context.getResources().getString(R.string.actionRunTermuxScript);
				case copyToClipboard:
					return context.getResources().getString(R.string.copyTextToClipboard);
				case takeScreenshot:
					return context.getResources().getString(R.string.takeScreenshot);
				case setLocationService:
					return context.getResources().getString(R.string.setLocationServiceCapital);
                case setSystemSetting:
                    return context.getResources().getString(R.string.setSystemSettingCapital);
				case toggleFlashlight:
					return context.getResources().getString(R.string.actionToggleFlashlight);
				case setRingerOrDnd:
					return context.getResources().getString(R.string.actionSetRingerOrDnd);
				case setVolumeLevel:
					return context.getResources().getString(R.string.actionSetVolumeLevel);
				case modifyCallerList:
					return context.getResources().getString(R.string.actionModifyCallerList);
				case toggleBridgeHelper:
					return context.getResources().getString(R.string.actionToggleBridgeHelper);
				case writeLogEntry:
					return context.getResources().getString(R.string.actionWriteLogEntry);
				case openUrl:
					return context.getResources().getString(R.string.actionOpenUrl);
				default:
					return "Unknown";
			}
		}
	};
	
	private Action_Enum action;
	private boolean parameter1 = false;
	private String parameter2 = "";
	private long timeoutMs = 0L;
	private ActionSequencer.FailurePolicy failurePolicy = ActionSequencer.FailurePolicy.CONTINUE;
	private boolean cleanupStep = false;

	public long getTimeoutMs()
	{
		return timeoutMs;
	}
	public void setTimeoutMs(long timeoutMs)
	{
		this.timeoutMs = Math.max(0L, timeoutMs);
	}
	public ActionSequencer.FailurePolicy getFailurePolicy()
	{
		return failurePolicy != null ? failurePolicy : ActionSequencer.FailurePolicy.CONTINUE;
	}
	public void setFailurePolicy(ActionSequencer.FailurePolicy failurePolicy)
	{
		this.failurePolicy = failurePolicy != null ? failurePolicy : ActionSequencer.FailurePolicy.CONTINUE;
	}
	public boolean isCleanupStep()
	{
		return cleanupStep;
	}
	public void setCleanupStep(boolean cleanupStep)
	{
		this.cleanupStep = cleanupStep;
	}

	public Action_Enum getAction()
	{
		return action;
	}
	public void setAction(Action_Enum action)
	{
		this.action = action;
	}
	
	public boolean getParameter1()
	{
		return parameter1;
	}
	public void setParameter1(boolean parameter1)
	{
		this.parameter1 = parameter1;
	}
	public String getParameter2()
	{
		return parameter2;
	}
	public void setParameter2(String parameter)
	{
		this.parameter2 = parameter;
	}
	public String toStringShort()
	{
		String returnString = action.toString();
		
		return returnString;
	}
	@Override
	public String toString()
	{
		StringBuilder returnString = new StringBuilder();

		try
		{
			switch (getAction())
			{
				case setWifi:
					if (this.getParameter1())
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionTurnWifiOn));
					else
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionTurnWifiOff));
					break;
				case setBluetooth:
					if (this.getParameter1())
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionTurnBluetoothOn));
					else
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionTurnBluetoothOff));
					break;
				case setUsbTethering:
					if (this.getParameter1())
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionTurnUsbTetheringOn));
					else
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionTurnUsbTetheringOff));
					break;
				case setWifiTethering:
					if (this.getParameter1())
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionTurnWifiTetheringOn));
					else
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionTurnWifiTetheringOff));
					break;
				case setBluetoothTethering:
					if (this.getParameter1())
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionTurnBluetoothTetheringOn));
					else
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionTurnBluetoothTetheringOff));
					break;
				case setDisplayRotation:
					if (this.getParameter1())
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionEnableScreenRotation));
					else
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionDisableScreenRotation));
					break;
				case setAirplaneMode:
					if (this.getParameter1())
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionTurnAirplaneModeOn));
					else
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionTurnAirplaneModeOff));
					break;
				case setDataConnection:
					if (this.getParameter1())
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionSetDataConnectionOn));
					else
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionSetDataConnectionOff));
					break;
				case startOtherActivity:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.startOtherActivity));
					break;
				case triggerUrl:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionTriggerUrl));
					break;
				case speakText:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionSpeakText));
					break;
				case playMusic:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionPlayMusic));
					break;
				case controlMediaPlayback:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionMediaControl));
					break;
				case sendTextMessage:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.sendTextMessage));
					break;
				case turnScreenOnOrOff:
					if (getParameter1())
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.turnScreenOn));
					else
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.turnScreenOff));
					break;
				case playSound:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.playSound));
					break;
				case changeSoundProfile:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionChangeSoundProfile));
					break;
				case waitBeforeNextAction:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.waitBeforeNextAction));
					break;
				case setScreenBrightness:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.setScreenBrightness));
					break;
				case createNotification:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.createNotification));
					break;
				case closeNotification:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.closeNotifications));
					break;
				case sendBroadcast:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.sendBroadcast));
					break;
				case runExecutable:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.runExecutable));
					break;
				case wakelock:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.keepDeviceAwake) + " (" + String.valueOf(getParameter1()) + ")");
					break;
				case setVariable:
					String[] variableParams = getParameter2().split(actionParameter2Split);
					String addition;
					if (variableParams.length >= 2)
						addition = " (key: " + variableParams[0] + ", value: " + variableParams[1] + ")";
					else
						addition = " (delete key: " + variableParams[0] + ")";

					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.setVariable) + addition);
					break;
				case startPhoneCall:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.startPhoneCall));
					break;
				case stopPhoneCall:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.endPhoneCall));
					break;
				case answerPhoneCall:
				{
					int delaySec = 0;
					try { if (parameter2 != null && !parameter2.isEmpty()) delaySec = Integer.parseInt(parameter2.trim()); } catch (Exception ignored) {}
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionAnswerPhoneCall) + " (delay: " + delaySec + "s)");
					break;
				}
				case setSpeakerphone:
				{
					String modeLabel = "MODE_IN_COMMUNICATION";
					try
					{
						if (parameter2 != null && Integer.parseInt(parameter2.trim()) == CallControlAction.AUDIO_MODE_IN_CALL)
							modeLabel = "MODE_IN_CALL";
					}
					catch (Exception ignored) {}
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionSpeakerphoneRouting)
							+ " (" + (parameter1 ? "ON" : "OFF") + ", " + modeLabel + ")");
					break;
				}
				case toggleFlashlight:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionToggleFlashlight)
							+ " (" + (parameter1 ? "ON" : "OFF") + ")");
					break;
				case setRingerOrDnd:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionSetRingerOrDnd));
					break;
				case setVolumeLevel:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionSetVolumeLevel)
							+ (parameter1 ? " (Restore)" : ""));
					break;
				case modifyCallerList:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionModifyCallerList));
					break;
				case toggleBridgeHelper:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionToggleBridgeHelper)
							+ " (" + (parameter1 ? "Pause" : "Resume") + ")");
					break;
				case writeLogEntry:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionWriteLogEntry));
					break;
				case openUrl:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionOpenUrl));
					break;
				case localBridge:
				{
					String[] bridgeParts = parameter2 != null ? parameter2.split(Action.actionParameter2Split, -1) : new String[0];
					String bUrl = bridgeParts.length > 0 && !bridgeParts[0].isEmpty() ? bridgeParts[0] : LocalBridgeAction.DEFAULT_STATUS_URL;
					String bMethod = bridgeParts.length > 1 && !bridgeParts[1].isEmpty() ? bridgeParts[1] : LocalBridgeAction.METHOD_GET;
					String bKey = bridgeParts.length > 3 ? bridgeParts[3] : "";
					String bVal = bridgeParts.length > 4 ? bridgeParts[4] : "";
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionLocalBridge)
							+ " (" + bMethod + " " + bUrl + (!bKey.isEmpty() ? ", if " + bKey + "==" + bVal : "") + ")");
					break;
				}
				case termuxCommand:
				{
					String[] termuxParts = parameter2 != null ? parameter2.split(Action.actionParameter2Split, -1) : new String[0];
					String script = termuxParts.length > 0 && !termuxParts[0].isEmpty() ? termuxParts[0] : TermuxCommandAction.DEFAULT_SCRIPT_PATH;
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.actionRunTermuxScript)
							+ ": " + script + (parameter1 ? " [bg]" : " [fg]"));
					break;
				}
				case copyToClipboard:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.copyTextToClipboard));
					break;
				case takeScreenshot:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.takeScreenshot));
					break;
				case setLocationService:
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.setLocationService) + ": " );
					switch(Integer.parseInt(getParameter2()))
					{
						case android.provider.Settings.Secure.LOCATION_MODE_OFF:
							returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.off));
							break;
						case android.provider.Settings.Secure.LOCATION_MODE_SENSORS_ONLY:
							returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.LOCATION_MODE_SENSOR_ONLY));
							break;
						case android.provider.Settings.Secure.LOCATION_MODE_BATTERY_SAVING:
							returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.LOCATION_MODE_BATTERY_SAVING));
							break;
						case android.provider.Settings.Secure.LOCATION_MODE_HIGH_ACCURACY:
							returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.LOCATION_MODE_HIGH_ACCURACY));
							break;
					}
					break;
				default:
					returnString.append(action.toString());
			}

			if (this.getAction().equals(Action_Enum.triggerUrl))
			{
				String[] components;
				if(parameter2.contains(Action.actionParameter2Split))
					components = parameter2.split(Action.actionParameter2Split);
				else
					components = parameter2.split(";");

				if (components.length >= 3)
				{
					returnString.append(" (");
					if(components.length >= 4)
						returnString.append(components[3]);
					else
						returnString.append(ActivityManageActionTriggerUrl.methodGet);
					returnString.append(")");

					returnString.append(": " + components[2]);

					if (parameter1)
						returnString.append(" " + Miscellaneous.getAnyContext().getResources().getString(R.string.usingAuthentication) + ".");
				}
				else
				{
					returnString.append(" (");
					returnString.append(ActivityManageActionTriggerUrl.methodGet);;
					returnString.append(")");
					returnString.append(": " + components[0]);
				}
			}
			else if (this.getAction().equals(Action_Enum.startOtherActivity))
			{
				returnString.append(": " + parameter2.replace(Action.intentPairSeparator, "/"));
			}
			else if (this.getAction().equals(Action_Enum.sendTextMessage))
			{
				String[] components = parameter2.split(Actions.smsSeparator);
				if (components.length >= 2)
				{
					returnString.append(" " + Miscellaneous.getAnyContext().getResources().getString(R.string.toNumber) + " " + components[0]);

					returnString.append(". " + Miscellaneous.getAnyContext().getResources().getString(R.string.message) + ": " + components[1]);
				}
			}
			else if (this.getAction().equals(Action_Enum.setScreenBrightness))
			{
				returnString.append(" " + Miscellaneous.getAnyContext().getResources().getString(R.string.to) + " ");

				if (parameter1)
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.brightnessAuto));
				else
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.brightnessManual));

				returnString.append(" / " + Integer.parseInt(parameter2) + "%");
			}
			else if (this.getAction().equals(Action_Enum.closeNotification))
			{
				returnString.append(" " + Miscellaneous.getAnyContext().getResources().getString(R.string.from) + " ");

				String parts[] = this.getParameter2().split(Action.actionParameter2Split);
				if (parts[0].equals(Trigger.anyAppString))
					returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.anyApp));
				else
					returnString.append(parts[0]);

				if (!StringUtils.isBlank(parts[2]))
					returnString.append(", " + Miscellaneous.getAnyContext().getResources().getString(R.string.ifString) + " " + Miscellaneous.getAnyContext().getResources().getString(R.string.title) + " " + Trigger.getMatchString(parts[1]) + " " + parts[2]);

				if (parts.length > 4 && !StringUtils.isBlank(parts[4]))
					returnString.append(", " + Miscellaneous.getAnyContext().getResources().getString(R.string.ifString) + " " + Miscellaneous.getAnyContext().getResources().getString(R.string.text) + " " + Trigger.getMatchString(parts[3]) + " " + parts[4]);

				if (parts.length >= 6)
				{
					if (!parts[5].equals(ActivityManageActionCloseNotification.dismissRegularString))
					{
						returnString.append(" " + String.format(Miscellaneous.getAnyContext().getResources().getString(R.string.withButton), parts[5]));
					}
				}
			}
			else if (this.getAction().equals(Action_Enum.setWifi))
			{
				if (!StringUtils.isEmpty(this.parameter2))
				{
					boolean useRoot = Boolean.parseBoolean(this.parameter2);
					if (useRoot)
						returnString.append(" " + Miscellaneous.getAnyContext().getResources().getString(R.string.usingRoot));
				}
			}
			else if (this.getAction().equals(Action_Enum.controlMediaPlayback))
			{
				returnString.append(": ");

				switch (this.getParameter2())
				{
					case "0":
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.playPause));
						break;
					case "1":
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.play));
						break;
					case "2":
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.pause));
						break;
					case "3":
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.stop));
						break;
					case "4":
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.previous));
						break;
					case "5":
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.next));
						break;
					default:
						returnString.append(Miscellaneous.getAnyContext().getResources().getString(R.string.unknown));
				}
			}
			else if (this.getAction().equals(Action_Enum.sendBroadcast))
			{
				returnString.append(": " + parameter2.replace(Action.actionParameter2Split, "; ").replace(Action.intentPairSeparator, "/"));
			}
			else if(this.getAction().equals(Action_Enum.setVariable)
					|| this.getAction().equals(Action_Enum.copyToClipboard)
					|| this.getAction().equals(Action_Enum.setLocationService)
					|| this.getAction().equals(Action_Enum.answerPhoneCall)
					|| this.getAction().equals(Action_Enum.setSpeakerphone)
					|| this.getAction().equals(Action_Enum.localBridge)
					|| this.getAction().equals(Action_Enum.termuxCommand))
				;	// it's completed further above already
			else if (parameter2 != null && parameter2.length() > 0)
				returnString.append(": " + parameter2.replace(Action.actionParameter2Split, "; "));
		}
		catch (Exception e)
		{
			returnString.append(": " + Miscellaneous.getAnyContext().getResources().getString(R.string.error));
		}

		if (cleanupStep)
			returnString.append(" [CLEANUP]");
		if (failurePolicy != null && failurePolicy != ActionSequencer.FailurePolicy.CONTINUE)
			returnString.append(" [ON_FAIL=").append(failurePolicy.name()).append(']');
		if (timeoutMs > 0L)
			returnString.append(" [TIMEOUT=").append(timeoutMs).append("ms]");

		return returnString.toString();
	}

	public Action copyAction()
	{
		Action clone = new Action();
		clone.setAction(this.action);
		clone.setParameter1(this.parameter1);
		clone.setParameter2(this.parameter2);
		clone.setTimeoutMs(this.timeoutMs);
		clone.setFailurePolicy(this.failurePolicy);
		clone.setCleanupStep(this.cleanupStep);
		clone.setParentRule(this.parentRule);
		return clone;
	}

	public Rule getParentRule()
	{
		return parentRule;
	}

	public void setParentRule(Rule parentRule)
	{
		this.parentRule = parentRule;
	}

	public static CharSequence[] getActionTypesAsArray()
	{
		ArrayList<String> actionTypesList = new ArrayList<String>();
		
		for(Action_Enum action : Action_Enum.values())
		{
        	if(      // exclusion for deprecated types
                	!action.toString().equals("turnUsbTetheringOn")
        					&&
                	!action.toString().equals("turnUsbTetheringOff")
        		)      // exclusion for deprecated types  	
        		actionTypesList.add(action.toString());
		}
		
		return (String[])actionTypesList.toArray(new String[actionTypesList.size()]);
	}
	public static CharSequence[] getActionTypesFullNameStringAsArray(Context context)
	{
		ArrayList<String> actionTypesList = new ArrayList<String>();

		for(Action_Enum action : Action_Enum.values())
		{
        	if(      // exclusion for deprecated types
                	!action.toString().equals("turnUsbTetheringOn")
        					&&
                	!action.toString().equals("turnUsbTetheringOff")
        		)      // exclusion for deprecated types  	
                actionTypesList.add(action.getFullName(context));
		}
		
		return (String[])actionTypesList.toArray(new String[actionTypesList.size()]);
	}

	public void run(Context context, boolean toggleActionIfPossible)
	{
		runWithResult(context, toggleActionIfPossible);
	}

	/**
	 * Executes this action and returns false if the remaining actions in the rule should be aborted
	 * (e.g., when LocalBridgeAction's JSON branch condition evaluates to false).
	 */
	public boolean runWithResult(Context context, boolean toggleActionIfPossible)
	{
		try
		{
			switch(this.getAction())
			{
				case changeSoundProfile:
					/*
					 * Old version. Those checks should not be necessary anymore. Also they didn't work
					 * because profiles were created with names like silent, vibrate  and normal.
					 */

					Profile p = Profile.getByName(this.getParameter2());
					if (p != null)
						p.activate(context);

					break;
				case triggerUrl:
					triggerUrl(context);
					break;
				case setBluetooth:
					boolean result = Actions.setBluetooth(context, getParameter1(), toggleActionIfPossible);
					break;
				case setUsbTethering:
					Actions.setUsbTethering(context, getParameter1(), toggleActionIfPossible);
					break;
				case setWifi:
					Actions.WifiStuff.setWifi(context, getParameter1(), getParameter2(), toggleActionIfPossible);
					break;
				case setWifiTethering:
					Actions.setWifiTethering(context, getParameter1(), toggleActionIfPossible);
					break;
				case setBluetoothTethering:
					Actions.BluetoothTetheringClass.setBluetoothTethering(context, getParameter1(), toggleActionIfPossible);
					break;
				case setDisplayRotation:
					Actions.setDisplayRotation(context, getParameter1(), toggleActionIfPossible);
					break;
				case startOtherActivity:
					Actions.startOtherActivity(getParameter1(), getParameter2());
					break;
				case waitBeforeNextAction:
					Actions.waitBeforeNextAction(Long.parseLong(this.getParameter2()));
					break;
				case turnScreenOnOrOff:
					if(getParameter1())
					{
						if(StringUtils.isNumeric(this.getParameter2()))
							Actions.wakeupDevice(Long.parseLong(this.getParameter2()));
						else
							Actions.wakeupDevice((long)1000);
						// wakeupDevice() will create a separate thread. That'll take some time, we wait 100ms.
						try
						{
							Thread.sleep(100);
						}
						catch (InterruptedException e)
						{
							e.printStackTrace();
						}
					}
					else
					{
						Actions.turnOffScreen();
					}
					break;
				case setAirplaneMode:
					Actions.setAirplaneMode(this.getParameter1(), toggleActionIfPossible);
					break;
				case setDataConnection:
					Actions.MobileDataStuff.setDataConnection(this.getParameter1(), toggleActionIfPossible);
					break;
				case speakText:
					Actions.speakText(this.getParameter2());
					break;
				case playMusic:
					Actions.playMusic(this.getParameter1(), toggleActionIfPossible);
					break;
				case controlMediaPlayback:
					Actions.controlMediaPlayback(context, Integer.parseInt(getParameter2()));
					break;
				case sendTextMessage:
					Actions.sendTextMessage(context, this.getParameter2().split(Actions.smsSeparator));
					break;
				case setScreenBrightness:
					Actions.setScreenBrightness(getParameter1(), Integer.parseInt(getParameter2()));
					break;
				case vibrate:
					Actions.vibrate(getParameter1(), getParameter2());
					break;
				case playSound:
					Actions.playSound(getParameter1(), getParameter2());
					break;
				case createNotification:
					Actions.createNotification(this);
					break;
				case closeNotification:
					if(Build.VERSION.SDK_INT > Build.VERSION_CODES.M)
						Actions.closeNotification(this);
					else
						Miscellaneous.logEvent("w", "Close notification", "Close notification was requested, but OS version is too low: " + String.valueOf(Build.VERSION.SDK_INT), 2);
					break;
				case sendBroadcast:
					Actions.sendBroadcast(context, this.getParameter2());
					break;
				case runExecutable:
					String[] execParts = this.getParameter2().split(Action.actionParameter2Split);
					if(execParts.length == 1)
						Actions.runExecutable(context, this.getParameter1(), execParts[0], null);
					else if(execParts.length == 2)
						Actions.runExecutable(context, this.getParameter1(), execParts[0], execParts[1]);
					break;
				case wakelock:
					if(this.getParameter1())
						Actions.wakeLockStart(context, Long.parseLong(this.getParameter2()));
					else
						Actions.wakeLockStop();
					break;
				case setVariable:
					Actions.setVariable(this.getParameter2());
					break;
				case startPhoneCall:
					Actions.startPhoneCall(context, this.getParameter2());
					break;
				case stopPhoneCall:
					Actions.endPhoneCall(context);
					break;
				case answerPhoneCall:
				{
					int delaySec = 0;
					try
					{
						if (this.getParameter2() != null && !this.getParameter2().trim().isEmpty())
							delaySec = Integer.parseInt(this.getParameter2().trim());
					}
					catch (NumberFormatException ignored) {}
					CallControlAction.answerIncomingCall(context, delaySec);
					break;
				}
				case setSpeakerphone:
				{
					int audioMode = CallControlAction.AUDIO_MODE_IN_COMMUNICATION;
					try
					{
						if (this.getParameter2() != null && !this.getParameter2().trim().isEmpty())
							audioMode = Integer.parseInt(this.getParameter2().trim());
					}
					catch (NumberFormatException ignored) {}
					CallControlAction.setSpeakerphone(context, this.getParameter1(), audioMode);
					break;
				}
				case localBridge:
					return LocalBridgeAction.runBridgeRuleAction(context, this.getParameter1(), this.getParameter2());
				case termuxCommand:
					TermuxCommandAction.runTermuxCommand(context, this.getParameter1(), this.getParameter2());
					break;
				case copyToClipboard:
					Actions.copyToClipboard(context, ActionSequencer.substitutePlaceholders(
							Miscellaneous.replaceVariablesInText(this.getParameter2(), context),
							ActionSequencer.currentExecutionContext()));
					break;
				case takeScreenshot:
					Actions.takeScreenshot();
					break;
				case setLocationService:
					Actions.setLocationService(Integer.parseInt(this.getParameter2()), AutomationService.getInstance());
					break;
                case setSystemSetting:
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1)
                        Actions.setSystemSetting(this.getParameter2(), AutomationService.getInstance());
                    break;
				case toggleFlashlight:
					AudioAndDeviceActions.toggleFlashlight(context, this.getParameter1());
					break;
				case setRingerOrDnd:
					AudioAndDeviceActions.setRingerOrDnd(context, this.getParameter2());
					break;
				case setVolumeLevel:
					AudioAndDeviceActions.setVolumeLevel(context, this.getParameter1(), this.getParameter2());
					break;
				case modifyCallerList:
					AudioAndDeviceActions.modifyCallerList(context, this.getParameter2());
					break;
				case toggleBridgeHelper:
					AudioAndDeviceActions.toggleBridgeHelper(context, this.getParameter1());
					break;
				case writeLogEntry:
					AudioAndDeviceActions.writeLogEntry(context, this.getParameter2());
					break;
				case openUrl:
					return AudioAndDeviceActions.openHttpsUrl(context, this.getParameter2());
				default:
					Miscellaneous.logEvent("w", "Action", context.getResources().getString(R.string.unknownActionSpecified), 3);
					break;
			}
		}
		catch(Exception e)
		{
			Miscellaneous.logEvent("e", "ActionExecution", Log.getStackTraceString(e), 1);
			Toast.makeText(context, context.getResources().getString(R.string.errorRunningRule), Toast.LENGTH_LONG).show();
		}
		return true;
	}
	
	private void triggerUrl(Context context)
	{
		//TODO: Check if data needs to be escaped
		String username = null;
		String password = null;
		String method = ActivityManageActionTriggerUrl.methodGet;
		String url;
		String params = null;
		
		String[] components;
		if(getParameter2().contains(Action.actionParameter2Split))
			components = getParameter2().split(Action.actionParameter2Split, -1);
		else
			components = getParameter2().split(";", -1);
		
		if(components.length >= 3)
		{
			username = components[0];
			password = components[1];
			url = components[2];

			if(components.length >= 4)
				method = components[3];

			if(components.length >= 5)
			{
				params = components[4];
			}
		}
		else	// compatibility for very old versions which haven't upgraded, yet.
			url = components[0];
			
		try
		{
			url = Miscellaneous.replaceVariablesInText(url, context);
//			if(!StringUtils.isEmpty(params))
//				params = URLEncoder.encode(Miscellaneous.replaceVariablesInText(params, context), "UTF-8");
						
			Actions myAction = new Actions();

			Miscellaneous.logEvent("i", "HTTP", "Attempting download of " + url, 4);	//getResources().getString("attemptingDownloadOf");

			/*
				Theoretically credentials could be saved, but authentication has been turned off afterwards.
				The following if clause is there to force username and password to be null.
			 */
			if(this.getParameter1())	// use authentication
				new DownloadTask().execute(url, username, password, method, params);
			else
				new DownloadTask().execute(url, null, null, method, params);
		}
		catch(Exception e)
		{
			Miscellaneous.logEvent("e", "triggerUrl", context.getResources().getString(R.string.logErrorTriggeringUrl) + ": " + e.getMessage() + ", detailed: " + Log.getStackTraceString(e), 2);
		}
	}	
	
	public class DownloadTask extends AsyncTask<String, Void, String>
	{
	    @Override
	    public String doInBackground(String... parameters)
	    {
			Thread.setDefaultUncaughtExceptionHandler(Miscellaneous.uncaughtExceptionHandler);
			
	    	int attempts = 1;
	    	String urlString=parameters[0];
	    	
	    	String urlUsername = null;
	    	String urlPassword = null;
			String method = ActivityManageActionTriggerUrl.methodGet;
			Map<String,String> httpParams = new HashMap<>();

	    	if(parameters.length >= 3)
	    	{
		    	urlUsername = parameters[1];
				urlPassword = parameters[2];

				if(parameters.length >= 4)
					method = parameters[3];

				if(parameters.length >= 5 && parameters[4] != null)
				{
					// has params
					String[] paramPairs = parameters[4].split(Action.actionParameters2SeparatorOuter);
					String value = "";
					for(String pair : paramPairs)
					{
						String[] pieces = pair.split(Action.actionParameters2SeparatorInner);

                        try
                        {
                            value = Miscellaneous.replaceVariablesInText(pieces[1], Miscellaneous.getAnyContext());
                        }
                        catch (Exception e)
                        {
                            value = "error";
                        }

                        if(pieces.length == 2)
							httpParams.put(pieces[0], value);
					}
				}
	    	}
	    	
	    	String response = httpErrorDefaultText;

			if(Settings.httpAttempts < 1)
	    		Miscellaneous.logEvent("w", "HTTP Request", Miscellaneous.getAnyContext().getResources().getString(R.string.cantDownloadTooFewRequestsInSettings), 3);
	    	
	    	while(attempts <= Settings.httpAttempts && response.equals(httpErrorDefaultText))
	    	{
	    		Miscellaneous.logEvent("i", "HTTP Request", "Attempt " + String.valueOf(attempts++) + " of " + String.valueOf(Settings.httpAttempts), 3);

				// Either thorough checking or no encryption
//				if(!Settings.httpAcceptAllCertificates || !urlString.toLowerCase(Locale.getDefault()).contains("https"))
					response = Miscellaneous.downloadURL(urlString, urlUsername, urlPassword, method, httpParams);
//				else
//					response = Miscellaneous.downloadUrlWithoutCertificateChecking(urlString, urlUsername, urlPassword, method, httpParams);

				try
				{
					Thread.sleep(Settings.httpAttemptGap * 1000);
				}
				catch (InterruptedException e1)
				{
					Miscellaneous.logEvent("w", "HTTP RESULT", "Failed to pause between HTTP requests.", 5);
				}
	    	}
	    	
	    	Miscellaneous.logEvent("i", "HTTPS RESULT", response, 5);
			
			return response;
	    }
	    
	    @Override
	    public void onPostExecute(String result)
	    {
	        //Do something with result
	    	//Toast.makeText(context, text, duration) result;
	    	Miscellaneous.logEvent("i", "HTTP RESULT", result, 3);
	    	Actions myAction = new Actions();
	    	myAction.useDownloadedWebpage(result);
	    }
	}
}