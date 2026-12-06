// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/**
 * Receives completion results from Termux RunCommandService via PendingIntent.
 */
public class TermuxResultReceiver extends BroadcastReceiver
{
	public static final String ACTION_TERMUX_RESULT = BuildConfig.APPLICATION_ID + ".TERMUX_RUN_COMMAND_RESULT";
	public static final String EXTRA_RESULT_BUNDLE = "result";

	@Override
	public void onReceive(Context context, Intent intent)
	{
		if (intent == null)
			return;

		Bundle result = intent.getBundleExtra(EXTRA_RESULT_BUNDLE);
		int exitCode = 0;
		String stdout = "";
		String stderr = "";
		String errmsg = "";

		if (result != null)
		{
			exitCode = result.getInt("exitCode", 0);
			stdout = result.getString("stdout", "");
			stderr = result.getString("stderr", "");
			errmsg = result.getString("errmsg", "");
		}

		Miscellaneous.logEvent("i", "TermuxResultReceiver",
				"Termux command finished (exitCode=" + exitCode + ", hasErrmsg=" + (errmsg != null && !errmsg.isEmpty()) + ", stdoutLen=" + (stdout != null ? stdout.length() : 0) + ")", 2);

		if (AutomationService.getInstance() != null)
		{
			AutomationService.getInstance().getVariableMap().put("last_termux_exit_code", String.valueOf(exitCode));
			String safeStdout = stdout != null ? stdout : "";
			if (safeStdout.length() > 512)
				safeStdout = safeStdout.substring(0, 512);
			AutomationService.getInstance().getVariableMap().put("last_termux_stdout", safeStdout);
		}

		String errorDetail = (errmsg != null && !errmsg.isEmpty()) ? errmsg : (stderr != null && !stderr.isEmpty() ? stderr : "");
		CallScreeningManager.onTermuxResult(context, exitCode, errorDetail);
	}
}
