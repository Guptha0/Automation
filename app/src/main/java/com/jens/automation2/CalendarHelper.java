// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;

/**
 * Checks whether the user currently has a non-all-day BUSY calendar event overlapping now.
 * Strictly guarded behind READ_CALENDAR permission.
 */
public final class CalendarHelper
{
	private CalendarHelper() {}

	public static boolean isUserBusyNow(Context context)
	{
		if (context == null || !ActivityPermissions.havePermission(Manifest.permission.READ_CALENDAR, context))
			return false;

		long now = System.currentTimeMillis();
		Uri.Builder builder = CalendarContract.Instances.CONTENT_URI.buildUpon();
		ContentUris.appendId(builder, now - 30_000L);
		ContentUris.appendId(builder, now + 30_000L);

		String[] projection = new String[]{
				CalendarContract.Instances.AVAILABILITY,
				CalendarContract.Instances.ALL_DAY
		};

		try (Cursor cursor = context.getContentResolver().query(builder.build(), projection, null, null, null))
		{
			if (cursor != null)
			{
				while (cursor.moveToNext())
				{
					int availability = cursor.getInt(0);
					int allDay = cursor.getInt(1);
					if (allDay == 0 && availability == CalendarContract.Events.AVAILABILITY_BUSY)
						return true;
				}
			}
		}
		catch (Exception e)
		{
			Miscellaneous.logEvent("w", "CalendarHelper", "Calendar busy check failed: " + e.getMessage(), 3);
		}
		return false;
	}
}
