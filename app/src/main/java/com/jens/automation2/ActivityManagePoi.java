package com.jens.automation2;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import java.util.Calendar;
import java.util.Locale;
import java.util.Timer;
import java.util.TimerTask;

public class ActivityManagePoi extends Activity
{
	public LocationManager myLocationManager;
	MyLocationListenerGps myLocationListenerGps = new MyLocationListenerGps();
	MyLocationListenerNetwork myLocationListenerNetwork = new MyLocationListenerNetwork();
	MyLocationListenerFused myLocationListenerFused = new MyLocationListenerFused();
	Location locationGps = null, locationNetwork = null, locationFused = null, bestLocation = null;
	CancellationSignal currentLocationCancelSignal = null;
	boolean resultDialogShown = false;

	Button bGetPosition, bSavePoi;
	ImageButton ibShowOnMap;
	EditText guiPoiName, guiPoiLatitude, guiPoiLongitude, guiPoiRadius;
	TextView tvPoiAccuracyStatus;
	Calendar locationSearchStart = null;
	Timer timer = null;
	int requestCodeGetLocationPermission = 1293;

	final static int defaultRadius = 250;
	final static int searchTimeout = 35;

	private static ProgressDialog progressDialog;

	@Override
	protected void onPause()
	{
		super.onPause();
		stopActiveLocationSearch();
	}

	@Override
	protected void onDestroy()
	{
		stopActiveLocationSearch();
		dismissProgressSafe();
		super.onDestroy();
	}

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Miscellaneous.setDisplayLanguage(this);
		Miscellaneous.setUiTheme(this);
		this.setContentView(R.layout.activity_manage_specific_poi);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		myLocationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
		bGetPosition = (Button) findViewById(R.id.bGetPosition);
		ibShowOnMap = (ImageButton) findViewById(R.id.ibShowOnMap);

		guiPoiName = (EditText) findViewById(R.id.etPoiName);
		guiPoiLatitude = (EditText) findViewById(R.id.etPoiLatitude);
		guiPoiLongitude = (EditText) findViewById(R.id.etPoiLongitude);
		guiPoiRadius = (EditText) findViewById(R.id.etPoiRadius);
		tvPoiAccuracyStatus = (TextView) findViewById(R.id.tvPoiAccuracyStatus);

		bGetPosition.setOnClickListener(new OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				hideKeyboard();
				if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
				{
					boolean hasFine = ActivityPermissions.havePermission(Manifest.permission.ACCESS_FINE_LOCATION, ActivityManagePoi.this);
					boolean hasCoarse = ActivityPermissions.havePermission(Manifest.permission.ACCESS_COARSE_LOCATION, ActivityManagePoi.this);
					if (hasFine && hasCoarse)
						getNotificationDialog(getResources().getString(R.string.positioningWindowNotice)).show();
					else
						requestPermissions(new String[]{
								Manifest.permission.ACCESS_FINE_LOCATION,
								Manifest.permission.ACCESS_COARSE_LOCATION
						}, requestCodeGetLocationPermission);
				}
				else
					getNotificationDialog(getResources().getString(R.string.positioningWindowNotice)).show();
			}
		});

		bSavePoi = (Button) findViewById(R.id.bSavePoi);
		bSavePoi.setOnClickListener(new OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				hideKeyboard();
				warnIfBackgroundLocationMissing();

				if (ActivityMainPoi.poiToEdit == null)
					createPoi();
				else
					changePoi();
			}
		});

		ibShowOnMap.setOnClickListener(new OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				hideKeyboard();
				showOnMap();
			}
		});

		if (ActivityMainPoi.poiToEdit != null)
			editPoi(ActivityMainPoi.poiToEdit);
	}

	private void warnIfBackgroundLocationMissing()
	{
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
				&& ActivityPermissions.isPermissionDeclaredInManifest(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
				&& !ActivityPermissions.havePermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION, this))
		{
			Toast.makeText(
					this,
					"Tip: Grant 'Allow all the time' location permission in App Settings so Location triggers work in background.",
					Toast.LENGTH_LONG
			).show();
		}
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults)
	{
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (requestCode == requestCodeGetLocationPermission)
		{
			boolean granted = false;
			for (int i = 0; i < permissions.length && i < grantResults.length; i++)
			{
				if ((Manifest.permission.ACCESS_FINE_LOCATION.equals(permissions[i])
						|| Manifest.permission.ACCESS_COARSE_LOCATION.equals(permissions[i]))
						&& grantResults[i] == PackageManager.PERMISSION_GRANTED)
				{
					granted = true;
				}
			}
			if (granted && ActivityPermissions.havePermission(Manifest.permission.ACCESS_FINE_LOCATION, this))
				getNotificationDialog(getResources().getString(R.string.positioningWindowNotice)).show();
			else if (granted)
			{
				Toast.makeText(this, "Precise location permission improves geofence accuracy; capturing coarse fix.", Toast.LENGTH_SHORT).show();
				getNotificationDialog(getResources().getString(R.string.positioningWindowNotice)).show();
			}
			else
				Toast.makeText(ActivityManagePoi.this, getResources().getString(R.string.locationPermissionRequired), Toast.LENGTH_LONG).show();
		}
	}

	private void createPoi()
	{
		stopActiveLocationSearch();
		ActivityMainPoi.poiToEdit = new PointOfInterest();
		ActivityMainPoi.poiToEdit.setLocation(new Location("POINT_LOCATION"));
		if (loadFormValuesToVariable(false))
			if (ActivityMainPoi.poiToEdit.create(this))
			{
				this.setResult(RESULT_OK);
				finish();
			}
	}

	private void changePoi()
	{
		stopActiveLocationSearch();
		if (loadFormValuesToVariable(false))
			if (ActivityMainPoi.poiToEdit.change(this))
			{
				this.setResult(RESULT_OK);
				finish();
			}
	}

	private void stopActiveLocationSearch()
	{
		stopTimeout();
		if (currentLocationCancelSignal != null)
		{
			try { currentLocationCancelSignal.cancel(); } catch (Throwable ignored) {}
			currentLocationCancelSignal = null;
		}
		if (myLocationManager != null)
		{
			try { myLocationManager.removeUpdates(myLocationListenerGps); } catch (Throwable ignored) {}
			try { myLocationManager.removeUpdates(myLocationListenerNetwork); } catch (Throwable ignored) {}
			try { myLocationManager.removeUpdates(myLocationListenerFused); } catch (Throwable ignored) {}
		}
	}

	private void dismissProgressSafe()
	{
		try
		{
			if (progressDialog != null && progressDialog.isShowing())
				progressDialog.dismiss();
		}
		catch (Throwable ignored) {}
	}

	@SuppressLint("MissingPermission")
	private void getLocation()
	{
		stopActiveLocationSearch();

		if (myLocationManager == null)
		{
			dismissProgressSafe();
			Toast.makeText(this, getResources().getString(R.string.logNoSuitableProvider), Toast.LENGTH_LONG).show();
			return;
		}

		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && !myLocationManager.isLocationEnabled())
		{
			dismissProgressSafe();
			Toast.makeText(this, "Device Location is turned OFF. Please enable Location in Quick Settings.", Toast.LENGTH_LONG).show();
			return;
		}

		boolean hasFused = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
				&& !Settings.privacyLocationing
				&& myLocationManager.getAllProviders().contains(LocationManager.FUSED_PROVIDER);
		boolean hasGps = myLocationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);
		boolean hasNetwork = !Settings.privacyLocationing && myLocationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);

		if (!hasFused && !hasGps && !hasNetwork)
		{
			dismissProgressSafe();
			Toast.makeText(this, getResources().getString(R.string.logNoSuitableProvider), Toast.LENGTH_LONG).show();
			return;
		}

		locationGps = null;
		locationNetwork = null;
		locationFused = null;
		bestLocation = null;
		resultDialogShown = false;
		locationSearchStart = Calendar.getInstance();
		startTimeout();

		if (tvPoiAccuracyStatus != null)
			tvPoiAccuracyStatus.setText("Acquiring high-accuracy GNSS + network fix...");

		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
		{
			currentLocationCancelSignal = new CancellationSignal();
			if (hasFused)
			{
				try
				{
					myLocationManager.getCurrentLocation(LocationManager.FUSED_PROVIDER, currentLocationCancelSignal, getMainExecutor(), loc -> {
						if (loc != null) onLocationSample("fused", loc, false);
					});
				}
				catch (Throwable ignored) {}
			}
			if (hasGps)
			{
				try
				{
					myLocationManager.getCurrentLocation(LocationManager.GPS_PROVIDER, currentLocationCancelSignal, getMainExecutor(), loc -> {
						if (loc != null) onLocationSample("gps", loc, false);
					});
				}
				catch (Throwable ignored) {}
			}
			if (hasNetwork)
			{
				try
				{
					myLocationManager.getCurrentLocation(LocationManager.NETWORK_PROVIDER, currentLocationCancelSignal, getMainExecutor(), loc -> {
						if (loc != null) onLocationSample("network", loc, false);
					});
				}
				catch (Throwable ignored) {}
			}
		}

		if (hasGps)
		{
			try
			{
				Miscellaneous.logEvent("i", "POI Manager", getResources().getString(R.string.logGettingPositionWithProvider) + " gps", 3);
				myLocationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, myLocationListenerGps);
			}
			catch (SecurityException ignored) {}
		}
		if (hasNetwork)
		{
			try
			{
				Miscellaneous.logEvent("i", "POI Manager", getResources().getString(R.string.logGettingPositionWithProvider) + " network", 3);
				myLocationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 500L, 0f, myLocationListenerNetwork);
			}
			catch (SecurityException ignored) {}
		}
		if (hasFused)
		{
			try
			{
				Miscellaneous.logEvent("i", "POI Manager", getResources().getString(R.string.logGettingPositionWithProvider) + " fused", 3);
				myLocationManager.requestLocationUpdates(LocationManager.FUSED_PROVIDER, 500L, 0f, myLocationListenerFused);
			}
			catch (SecurityException ignored) {}
		}
	}

	private synchronized void onLocationSample(String providerLabel, Location loc, boolean fromContinuousListener)
	{
		if (loc == null || isFinishing() || isDestroyed())
			return;

		if ("gps".equals(providerLabel))
			locationGps = loc;
		else if ("fused".equals(providerLabel))
			locationFused = loc;
		else if ("network".equals(providerLabel))
			locationNetwork = loc;

		if (bestLocation == null || (loc.hasAccuracy() && (!bestLocation.hasAccuracy() || loc.getAccuracy() <= bestLocation.getAccuracy())))
			bestLocation = loc;

		final Location displayLoc = bestLocation;
		runOnUiThread(() -> {
			if (isFinishing() || isDestroyed())
				return;
			guiPoiLatitude.setText(String.valueOf(displayLoc.getLatitude()));
			guiPoiLongitude.setText(String.valueOf(displayLoc.getLongitude()));
			if (tvPoiAccuracyStatus != null)
			{
				String accText = displayLoc.hasAccuracy()
						? String.format(Locale.US, "±%.1f m", displayLoc.getAccuracy())
						: "unknown accuracy";
				tvPoiAccuracyStatus.setText("Source: " + displayLoc.getProvider() + " | Accuracy: " + accText);
			}
		});

		float highAccuracyThreshold = Math.max(25f, (float) Settings.satisfactoryAccuracyGps);
		if (!resultDialogShown && loc.hasAccuracy() && loc.getAccuracy() <= highAccuracyThreshold)
		{
			stopActiveLocationSearch();
			runOnUiThread(this::evaluateLocationResults);
		}
	}

	private void startTimeout()
	{
		stopTimeout();
		timer = new Timer();
		TimerTask timeoutTask = new TimerTask()
		{
			@Override
			public void run()
			{
				runOnUiThread(() -> evaluateLocationResults());
			}
		};
		Miscellaneous.logEvent("i", "POI Manager", "Starting timeout for location search: " + searchTimeout + " seconds", 5);
		timer.schedule(timeoutTask, searchTimeout * 1000L);
	}

	private void stopTimeout()
	{
		if (timer != null)
		{
			try
			{
				timer.cancel();
				timer.purge();
			}
			catch (Throwable ignored) {}
			timer = null;
		}
	}

	private void evaluateLocationResults()
	{
		if (isFinishing() || isDestroyed() || resultDialogShown)
			return;

		Location primary = locationGps != null ? locationGps : (locationFused != null ? locationFused : bestLocation);
		if (primary != null)
		{
			resultDialogShown = true;
			stopActiveLocationSearch();

			guiPoiLatitude.setText(String.valueOf(primary.getLatitude()));
			guiPoiLongitude.setText(String.valueOf(primary.getLongitude()));

			long suggestedRadius = defaultRadius;
			String text;
			if (locationGps != null && locationNetwork != null)
			{
				Miscellaneous.logEvent("i", "POI Manager", getResources().getString(R.string.comparing), 4);
				double variance = locationGps.distanceTo(locationNetwork);
				suggestedRadius = Math.max(50L, Math.round(variance) + 1);
				text = String.format(getResources().getString(R.string.distanceBetween), Math.round(variance));
			}
			else
			{
				if (primary.hasAccuracy() && primary.getAccuracy() > defaultRadius)
					suggestedRadius = Math.round(primary.getAccuracy()) + 25L;
				String accInfo = primary.hasAccuracy()
						? String.format(Locale.US, " (measured accuracy: ±%.0f m via %s)", primary.getAccuracy(), primary.getProvider())
						: "";
				text = String.format(getResources().getString(R.string.locationFound), suggestedRadius) + accInfo;
			}
			Miscellaneous.logEvent("i", "POI Manager", text, 4);
			getRadiusConfirmationDialog(text, suggestedRadius).show();
			return;
		}

		long elapsed = locationSearchStart != null
				? (Calendar.getInstance().getTimeInMillis() - locationSearchStart.getTimeInMillis())
				: (searchTimeout * 1000L + 1);
		if (elapsed >= searchTimeout * 1000L)
		{
			resultDialogShown = true;
			stopActiveLocationSearch();
			dismissProgressSafe();
			String text = String.format(getResources().getString(R.string.noLocationCouldBeFound), String.valueOf(searchTimeout));
			Miscellaneous.logEvent("i", "POI Manager", text, 2);
			if (tvPoiAccuracyStatus != null)
				tvPoiAccuracyStatus.setText("Timed out acquiring fix — verify GPS/Location toggle.");
			getErrorDialog(text).show();
		}
	}

	private AlertDialog getNotificationDialog(String text)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(this);
		DialogInterface.OnClickListener dialogClickListener = new DialogInterface.OnClickListener()
		{
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				progressDialog = ProgressDialog.show(ActivityManagePoi.this, "", getResources().getString(R.string.gettingPosition), true, true, d -> stopActiveLocationSearch());
				getLocation();
			}
		};
		alertDialogBuilder.setMessage(text).setPositiveButton("Ok", dialogClickListener);
		return alertDialogBuilder.create();
	}

	private AlertDialog getRadiusConfirmationDialog(String text, final double value)
	{
		stopTimeout();
		dismissProgressSafe();

		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(this);
		DialogInterface.OnClickListener dialogClickListener = new DialogInterface.OnClickListener()
		{
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				if (which == DialogInterface.BUTTON_POSITIVE)
					guiPoiRadius.setText(String.valueOf(Math.round(value)));
			}
		};
		alertDialogBuilder.setMessage(text)
				.setPositiveButton(getResources().getString(R.string.yes), dialogClickListener)
				.setNegativeButton(getResources().getString(R.string.no), dialogClickListener);
		return alertDialogBuilder.create();
	}

	private AlertDialog getErrorDialog(String text)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(this);
		alertDialogBuilder.setMessage(text);
		alertDialogBuilder.setPositiveButton(getResources().getString(R.string.ok), (d, w) -> dismissProgressSafe());
		return alertDialogBuilder.create();
	}

	public class MyLocationListenerGps implements LocationListener
	{
		@Override
		public void onLocationChanged(@NonNull Location location)
		{
			Miscellaneous.logEvent("i", "POI Manager", getResources().getString(R.string.logGotGpsUpdate) + " " + location.getAccuracy(), 3);
			onLocationSample("gps", location, true);
		}
		@Override public void onProviderDisabled(@NonNull String provider) {}
		@Override public void onProviderEnabled(@NonNull String provider) {}
		@Override public void onStatusChanged(String provider, int status, Bundle extras) {}
	}

	public class MyLocationListenerNetwork implements LocationListener
	{
		@Override
		public void onLocationChanged(@NonNull Location location)
		{
			Miscellaneous.logEvent("i", "POI Manager", getResources().getString(R.string.logGotNetworkUpdate) + " " + location.getAccuracy(), 3);
			onLocationSample("network", location, true);
		}
		@Override public void onProviderDisabled(@NonNull String provider) {}
		@Override public void onProviderEnabled(@NonNull String provider) {}
		@Override public void onStatusChanged(String provider, int status, Bundle extras) {}
	}

	public class MyLocationListenerFused implements LocationListener
	{
		@Override
		public void onLocationChanged(@NonNull Location location)
		{
			Miscellaneous.logEvent("i", "POI Manager", "Got fused location update: " + location.getAccuracy(), 3);
			onLocationSample("fused", location, true);
		}
		@Override public void onProviderDisabled(@NonNull String provider) {}
		@Override public void onProviderEnabled(@NonNull String provider) {}
		@Override public void onStatusChanged(String provider, int status, Bundle extras) {}
	}

	public void editPoi(PointOfInterest poi)
	{
		guiPoiName.setText(poi.getName());
		guiPoiLatitude.setText(String.valueOf(poi.getLocation().getLatitude()));
		guiPoiLongitude.setText(String.valueOf(poi.getLocation().getLongitude()));
		guiPoiRadius.setText(String.valueOf(poi.getRadius()));
	}

	public boolean loadFormValuesToVariable(boolean checkOnlyCoordinates)
	{
		if (ActivityMainPoi.poiToEdit == null)
			ActivityMainPoi.poiToEdit = new PointOfInterest();

		if (!checkOnlyCoordinates)
		{
			if (guiPoiName.getText().length() == 0)
			{
				Toast.makeText(this, getResources().getString(R.string.pleaseEnterValidName), Toast.LENGTH_LONG).show();
				return false;
			}
			else
				ActivityMainPoi.poiToEdit.setName(guiPoiName.getText().toString());
		}

		if (ActivityMainPoi.poiToEdit.getLocation() == null)
			ActivityMainPoi.poiToEdit.setLocation(new Location("POINT_LOCATION"));

		try
		{
			ActivityMainPoi.poiToEdit.getLocation().setLatitude(Double.parseDouble(guiPoiLatitude.getText().toString()));
		}
		catch (NumberFormatException e)
		{
			Toast.makeText(this, getResources().getString(R.string.pleaseEnterValidLatitude), Toast.LENGTH_LONG).show();
			return false;
		}

		try
		{
			ActivityMainPoi.poiToEdit.getLocation().setLongitude(Double.parseDouble(guiPoiLongitude.getText().toString()));
		}
		catch (NumberFormatException e)
		{
			Toast.makeText(this, getResources().getString(R.string.pleaseEnterValidLongitude), Toast.LENGTH_LONG).show();
			return false;
		}

		if (!checkOnlyCoordinates)
		{
			try
			{
				ActivityMainPoi.poiToEdit.setRadius(Double.parseDouble(guiPoiRadius.getText().toString()), this);
			}
			catch (NumberFormatException e)
			{
				Toast.makeText(this, getResources().getString(R.string.pleaseEnterValidRadius), Toast.LENGTH_LONG).show();
				return false;
			}
			catch (Exception e)
			{
				Toast.makeText(this, getResources().getString(R.string.unknownError), Toast.LENGTH_LONG).show();
				return false;
			}
		}

		return true;
	}

	private void showOnMap()
	{
		if (loadFormValuesToVariable(true))
		{
			try
			{
				String lat = guiPoiLatitude.getText().toString().trim();
				String lon = guiPoiLongitude.getText().toString().trim();
				String uri = "geo:" + lat + "," + lon + "?q=" + lat + "," + lon + "(" + Uri.encode(guiPoiName.getText().toString().trim()) + ")";
				startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(uri)));
			}
			catch (ActivityNotFoundException e)
			{
				Toast.makeText(this, getResources().getString(R.string.noMapsApplicationFound), Toast.LENGTH_LONG).show();
			}
		}
	}

	protected void hideKeyboard()
	{
		View view = this.getCurrentFocus();
		if (view != null)
		{
			InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
			if (imm != null)
				imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
		}
	}
}
