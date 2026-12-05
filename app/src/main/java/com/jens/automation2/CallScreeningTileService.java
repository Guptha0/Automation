// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import androidx.annotation.RequiresApi;

import java.util.concurrent.Executors;

/**
 * Android Quick Settings Tile for one-tap AI Call Screening Master Toggle.
 */
@RequiresApi(api = Build.VERSION_CODES.N)
public class CallScreeningTileService extends TileService
{
	@Override
	public void onStartListening()
	{
		super.onStartListening();
		refreshTileFromBridge();
	}

	@Override
	public void onClick()
	{
		super.onClick();
		Tile tile = getQsTile();
		if (CallScreeningConfigStore.isPanicDisabled(this))
		{
			CallScreeningConfigStore.setPanicDisabled(this, false);
		}
		final boolean nextEnabled = tile == null || tile.getState() != Tile.STATE_ACTIVE;

		Executors.newSingleThreadExecutor().execute(new Runnable()
		{
			@Override
			public void run()
			{
				LocalBridgeAction.BridgeResponse resp = LocalBridgeAction.setCallScreeningEnabled(CallScreeningTileService.this, nextEnabled);
				if (resp.reachable)
				{
					boolean active = resp.body != null && resp.body.contains("call_screening")
							? resp.isCallScreeningEnabled()
							: nextEnabled;
					updateTileUi(true, active);
					CallScreeningWidgetProvider.broadcastRefresh(CallScreeningTileService.this);
				}
				else
				{
					updateTileUi(false, false);
				}
			}
		});
	}

	private void refreshTileFromBridge()
	{
		Executors.newSingleThreadExecutor().execute(new Runnable()
		{
			@Override
			public void run()
			{
				LocalBridgeAction.BridgeResponse resp = LocalBridgeAction.fetchStatus(CallScreeningTileService.this);
				if (resp.reachable)
					updateTileUi(true, resp.isCallScreeningEnabled());
				else
					updateTileUi(false, false);
			}
		});
	}

	private void updateTileUi(boolean reachable, boolean enabled)
	{
		Tile tile = getQsTile();
		if (tile == null)
			return;

		CallScreeningLogDb.DashboardStats stats = CallScreeningLogDb.getInstance(this).getDashboardStats(System.currentTimeMillis());
		if (CallScreeningConfigStore.isPanicDisabled(this))
		{
			tile.setState(Tile.STATE_INACTIVE);
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
				tile.setSubtitle("PANIC OFF • Tap to arm");
		}
		else if (!reachable)
		{
			tile.setState(Tile.STATE_UNAVAILABLE);
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
				tile.setSubtitle("Offline • " + stats.screenedToday + " today");
		}
		else if (enabled)
		{
			tile.setState(Tile.STATE_ACTIVE);
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
				tile.setSubtitle("ON • " + stats.screenedToday + " today");
		}
		else
		{
			tile.setState(Tile.STATE_INACTIVE);
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
				tile.setSubtitle("OFF • " + stats.screenedToday + " today");
		}
		tile.updateTile();
	}
}
