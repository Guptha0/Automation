// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.telephony.SmsManager;
import android.widget.Toast;

/**
 * Handles post-call notification actions (Block, Add VIP, Guarded SMS Reply).
 */
public class PostCallActionReceiver extends BroadcastReceiver
{
	public static final String ACTION_BLOCK_NUMBER = BuildConfig.APPLICATION_ID + ".POST_CALL_BLOCK";
	public static final String ACTION_ADD_VIP = BuildConfig.APPLICATION_ID + ".POST_CALL_ADD_VIP";
	public static final String ACTION_SEND_SMS = BuildConfig.APPLICATION_ID + ".POST_CALL_SEND_SMS";
	public static final String EXTRA_PHONE = "extra_phone";
	public static final String EXTRA_SUMMARY = "extra_summary";

	@Override
	public void onReceive(Context context, Intent intent)
	{
		if (context == null || intent == null)
			return;
		String phone = Miscellaneous.sanitizePhoneNumber(intent.getStringExtra(EXTRA_PHONE));
		if (phone.isEmpty())
			return;

		String action = intent.getAction();
		if (ACTION_BLOCK_NUMBER.equals(action))
		{
			CallScreeningConfigStore.addNumberToBlocklist(context, phone);
			Toast.makeText(context, context.getString(R.string.blockedAddedToast, phone), Toast.LENGTH_SHORT).show();
		}
		else if (ACTION_ADD_VIP.equals(action))
		{
			CallScreeningConfigStore.addNumberToAllowlist(context, phone);
			Toast.makeText(context, context.getString(R.string.vipAddedToast, phone), Toast.LENGTH_SHORT).show();
		}
		else if (ACTION_SEND_SMS.equals(action))
		{
			if (!ActivityPermissions.isPermissionDeclaredInManifest(context, Manifest.permission.SEND_SMS)
					|| !ActivityPermissions.havePermission(Manifest.permission.SEND_SMS, context))
			{
				Toast.makeText(context, R.string.smsPermissionUnavailable, Toast.LENGTH_SHORT).show();
				return;
			}
			try
			{
				String summary = intent.getStringExtra(EXTRA_SUMMARY);
				String msg = CallScreeningConfigStore.getAutoSmsTemplate(context)
						.replace("%summary%", summary != null ? summary : "");
				if (msg.length() > 160)
					msg = msg.substring(0, 157) + "...";

				SmsManager sms = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
						? context.getSystemService(SmsManager.class)
						: SmsManager.getDefault();
				if (sms != null)
				{
					sms.sendTextMessage(phone, null, msg, null, null);
					Toast.makeText(context, R.string.smsReplySentToast, Toast.LENGTH_SHORT).show();
				}
			}
			catch (Exception e)
			{
				Toast.makeText(context, "SMS failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
			}
		}
	}
}
