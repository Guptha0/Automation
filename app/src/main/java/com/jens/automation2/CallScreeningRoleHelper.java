// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Helper for requesting and inspecting Android RoleManager.ROLE_CALL_SCREENING (API 29+).
 */
public final class CallScreeningRoleHelper
{
	private CallScreeningRoleHelper() {}

	public static boolean isRoleSupported()
	{
		return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
	}

	public static boolean isCallScreeningRoleHeld(Context context)
	{
		if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q)
			return false;
		try
		{
			RoleManager rm = (RoleManager) context.getSystemService(Context.ROLE_SERVICE);
			return rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
		}
		catch (Exception e)
		{
			return false;
		}
	}

	public static Intent createRequestRoleIntent(Context context)
	{
		if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q)
			return null;
		try
		{
			RoleManager rm = (RoleManager) context.getSystemService(Context.ROLE_SERVICE);
			if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING))
				return rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING);
		}
		catch (Exception ignored) {}
		return null;
	}
}
