package com.jens.automation2;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.method.LinkMovementMethod;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.View.OnTouchListener;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.CompoundButton.OnCheckedChangeListener;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ToggleButton;

import androidx.core.text.HtmlCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.jens.automation2.AutomationService.serviceCommands;
import com.jens.automation2.Trigger.Trigger_Enum;
import com.jens.automation2.location.LocationProvider;
import com.jens.automation2.ui.OpsBannerView;
import com.jens.automation2.ui.OpsEmptyStateView;
import com.jens.automation2.ui.OpsMetricCardView;
import com.jens.automation2.ui.OpsMotionHelper;
import com.jens.automation2.ui.OpsPipelineStepView;
import com.jens.automation2.ui.OpsStatusChipView;
import com.jens.automation2.ui.OpsThemeHelper;

import android.view.LayoutInflater;
import android.widget.ImageButton;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

@SuppressLint("NewApi")
public class ActivityMainScreen extends ActivityGeneric
{
	static boolean guiChangeInProgress = false;
	static ActivityMainScreen activityMainScreenInstance = null;
	static boolean updateNoteDisplayed = false;
	static boolean uiUpdateRunning = false;

	ToggleButton toggleService, tbLockSound, tbAiCallScreeningMaster;
	Button bShowHelp, bPrivacy, bAddSoundLockTIme, bDonate, bControlCenter, bBridgeRefresh, bManageBridgeToken, bSmartScreeningRules, bPanicDisableScreening;
	TextView tvActivePoi, tvClosestPoi, tvLastRule, tvLastProfile, tvMainScreenNotePermissions, tvMainScreenNoteFeaturesFromOtherFlavor, tvMainScreenNoteLocationImpossibleBlameGoogle, tvMainScreenNoteNews, tvLockSoundDuration, tvContactNotice;
	TextView tvBridgeHealthStatus, tvCallScreeningPermsBadge;
	private SwipeRefreshLayout srlOverviewRefresh;
	private LinearLayout llOverviewSkeleton, llServicesHealthRows, llRecentCallsContainer;
	private OpsStatusChipView chipGlobalStatus;
	private OpsBannerView bannerGlobalStatus;
	private OpsMetricCardView metricScreenedToday, metricSpamBlocked, metricAvgDuration, metricTimeSaved;
	private OpsPipelineStepView stepPipeIncoming, stepPipeRuleEngine, stepPipeBridge, stepPipeAnswer, stepPipeAiSession, stepPipeSummary;
	private OpsEmptyStateView emptyOverviewRecentCalls;
	private TextView tvPipelineLastRun;
	private boolean lastBridgeReachable = false;
	private boolean lastBridgeEnabled = false;
	private boolean bridgeToggleUpdatingUi = false;

	ListView lvRuleHistory;
	ArrayAdapter<Rule> ruleHistoryListViewAdapter;

	@Override
	public void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Miscellaneous.setDisplayLanguage(this);
		Miscellaneous.setUiTheme(this);
		setContentView(R.layout.main_overview_layout);

		activityMainScreenInstance = this;

		if(ActivityPermissions.needMorePermissions(ActivityMainScreen.this))
		{
			Intent permissionsIntent = new Intent(ActivityMainScreen.this, ActivityPermissions.class);
			startActivityForResult(permissionsIntent, 7000);
		}
		else if (!Settings.hasBeenDone(ActivityOnboarding.PREF_ONBOARDING_DONE) && !Settings.callScreeningConsentAccepted)
		{
			startActivity(new Intent(ActivityMainScreen.this, ActivityOnboarding.class));
		}

		Settings.readFromPersistentStorage(this);

		guiChangeInProgress = true;

		tvActivePoi = (TextView) findViewById(R.id.tvActivePoi);
		tvClosestPoi = (TextView) findViewById(R.id.tvClosestPoi);
		lvRuleHistory = (ListView) findViewById(R.id.lvRuleHistory);
		tvLastRule = (TextView) findViewById(R.id.tvLastRule);
		tvLastProfile = (TextView)findViewById(R.id.tvLastProfile);
		tvMainScreenNotePermissions = (TextView) findViewById(R.id.tvMainScreenNotePermissions);
		tvMainScreenNoteFeaturesFromOtherFlavor = (TextView) findViewById(R.id.tvMainScreenNoteFeaturesFromOtherFlavor);
		tvMainScreenNoteLocationImpossibleBlameGoogle = (TextView) findViewById(R.id.tvMainScreenNoteLocationImpossibleBlameGoogle);
		tvMainScreenNoteNews = (TextView) findViewById(R.id.tvMainScreenNoteNews);
		tvLockSoundDuration = (TextView)findViewById(R.id.tvlockSoundDuration);
		tbLockSound = (ToggleButton) findViewById(R.id.tbLockSound);
		toggleService = (ToggleButton) findViewById(R.id.tbArmMastListener);
		tbAiCallScreeningMaster = (ToggleButton) findViewById(R.id.tbAiCallScreeningMaster);
		bBridgeRefresh = (Button) findViewById(R.id.bBridgeRefresh);
		bManageBridgeToken = (Button) findViewById(R.id.bManageBridgeToken);
		bSmartScreeningRules = (Button) findViewById(R.id.bSmartScreeningRules);
		bPanicDisableScreening = (Button) findViewById(R.id.bPanicDisableScreening);
		tvBridgeHealthStatus = (TextView) findViewById(R.id.tvBridgeHealthStatus);
		tvCallScreeningPermsBadge = (TextView) findViewById(R.id.tvCallScreeningPermsBadge);
		srlOverviewRefresh = findViewById(R.id.srlOverviewRefresh);
		llOverviewSkeleton = findViewById(R.id.llOverviewSkeleton);
		llServicesHealthRows = findViewById(R.id.llServicesHealthRows);
		llRecentCallsContainer = findViewById(R.id.llRecentCallsContainer);
		chipGlobalStatus = findViewById(R.id.chipGlobalStatus);
		bannerGlobalStatus = findViewById(R.id.bannerGlobalStatus);
		metricScreenedToday = findViewById(R.id.metricScreenedToday);
		metricSpamBlocked = findViewById(R.id.metricSpamBlocked);
		metricAvgDuration = findViewById(R.id.metricAvgDuration);
		metricTimeSaved = findViewById(R.id.metricTimeSaved);
		stepPipeIncoming = findViewById(R.id.stepPipeIncoming);
		stepPipeRuleEngine = findViewById(R.id.stepPipeRuleEngine);
		stepPipeBridge = findViewById(R.id.stepPipeBridge);
		stepPipeAnswer = findViewById(R.id.stepPipeAnswer);
		stepPipeAiSession = findViewById(R.id.stepPipeAiSession);
		stepPipeSummary = findViewById(R.id.stepPipeSummary);
		emptyOverviewRecentCalls = findViewById(R.id.emptyOverviewRecentCalls);
		tvPipelineLastRun = findViewById(R.id.tvPipelineLastRun);

		TextView tvVerChip = findViewById(R.id.tvOverviewVersionChip);
		if (tvVerChip != null) tvVerChip.setText("v" + BuildConfig.VERSION_NAME);

		ImageButton bSec = findViewById(R.id.bOpenSecurityPosture);
		if (bSec != null) bSec.setOnClickListener(v -> startActivity(new Intent(ActivityMainScreen.this, ActivitySecurityPosture.class)));
		Button bOverviewSec = findViewById(R.id.bOverviewSecurityAudit);
		if (bOverviewSec != null) bOverviewSec.setOnClickListener(v -> startActivity(new Intent(ActivityMainScreen.this, ActivitySecurityPosture.class)));

		ImageButton bSet = findViewById(R.id.bOpenSettingsOverview);
		if (bSet != null) bSet.setOnClickListener(v -> startActivity(new Intent(ActivityMainScreen.this, ActivitySettings.class)));

		Button bLiveSess = findViewById(R.id.bOverviewLiveSession);
		if (bLiveSess != null) bLiveSess.setOnClickListener(v -> startActivity(new Intent(ActivityMainScreen.this, ActivityLiveTranscript.class)));

		TextView tvViewAll = findViewById(R.id.tvRecentCallsViewAll);
		if (tvViewAll != null)
		{
			tvViewAll.setOnClickListener(v -> {
				if (getParent() instanceof ActivityMainTabLayout)
					((ActivityMainTabLayout) getParent()).switchToTabIndex(4);
				else
					startActivity(new Intent(ActivityMainScreen.this, ActivityCallScreeningLog.class));
			});
		}

		if (srlOverviewRefresh != null)
		{
			srlOverviewRefresh.setColorSchemeColors(OpsThemeHelper.resolveColor(this, R.attr.opsAccent, 0xFF22D3EE));
			srlOverviewRefresh.setProgressBackgroundColorSchemeColor(OpsThemeHelper.resolveColor(this, R.attr.opsSurfaceRaised, 0xFF172029));
			srlOverviewRefresh.setOnRefreshListener(() -> {
				refreshBridgeStatusAsync();
				updateCallScreeningPermissionsBadge();
				updateDashboardCard();
				updatePipelineCard();
			});
		}
		if (llOverviewSkeleton != null)
			llOverviewSkeleton.setVisibility(View.VISIBLE);
		bDonate = (Button)findViewById(R.id.bDonate);
		tvContactNotice = (TextView) findViewById(R.id.tvContactNotice);

		tbAiCallScreeningMaster.setOnCheckedChangeListener(new OnCheckedChangeListener()
		{
			@Override
			public void onCheckedChanged(CompoundButton buttonView, final boolean isChecked)
			{
				if (bridgeToggleUpdatingUi)
					return;

				if (isChecked && !Settings.callScreeningConsentAccepted)
				{
					bridgeToggleUpdatingUi = true;
					tbAiCallScreeningMaster.setChecked(false);
					bridgeToggleUpdatingUi = false;
					startActivityForResult(new Intent(ActivityMainScreen.this, ActivityConsent.class), 7102);
					return;
				}
				if (isChecked && CallScreeningConfigStore.isPanicDisabled(ActivityMainScreen.this))
					CallScreeningConfigStore.setPanicDisabled(ActivityMainScreen.this, false);

				tvBridgeHealthStatus.setText("Updating bridge...");
				tvBridgeHealthStatus.setTextColor(OpsThemeHelper.resolveColor(ActivityMainScreen.this, R.attr.opsWarning, 0xFFD29922));
				java.util.concurrent.Executors.newSingleThreadExecutor().execute(new Runnable()
				{
					@Override
					public void run()
					{
						final LocalBridgeAction.BridgeResponse resp = LocalBridgeAction.setCallScreeningEnabled(ActivityMainScreen.this, isChecked);
						final LocalBridgeAction.BridgeResponse statusResp = resp.reachable ? LocalBridgeAction.fetchStatus(ActivityMainScreen.this) : resp;
						runOnUiThread(new Runnable()
						{
							@Override
							public void run()
							{
								applyBridgeStatusToUi(statusResp);
								CallScreeningWidgetProvider.broadcastRefresh(ActivityMainScreen.this);
							}
						});
					}
				});
			}
		});

		bBridgeRefresh.setOnClickListener(new OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				refreshBridgeStatusAsync();
				updateCallScreeningPermissionsBadge();
				updateSecurityAuditCard();
			}
		});

		if (bManageBridgeToken != null)
		{
			bManageBridgeToken.setOnClickListener(new OnClickListener()
			{
				@Override
				public void onClick(View v)
				{
					showBridgeTokenDialog();
				}
			});
		}

		if (bSmartScreeningRules != null)
		{
			bSmartScreeningRules.setOnClickListener(new OnClickListener()
			{
				@Override
				public void onClick(View v)
				{
					startActivity(new Intent(ActivityMainScreen.this, ActivitySmartScreeningSettings.class));
				}
			});
		}

		if (bPanicDisableScreening != null)
		{
			bPanicDisableScreening.setOnClickListener(new OnClickListener()
			{
				@Override
				public void onClick(View v)
				{
					CallScreeningManager.triggerPanicDisable(ActivityMainScreen.this);
					refreshBridgeStatusAsync();
					Toast.makeText(ActivityMainScreen.this, R.string.panicDisabledToast, Toast.LENGTH_SHORT).show();
				}
			});
		}

		tvCallScreeningPermsBadge.setOnClickListener(new OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				Intent intent = new Intent(ActivityMainScreen.this, ActivityPermissions.class);
				intent.putExtra(ActivityPermissions.intentExtraForceShowChecklist, true);
				startActivityForResult(intent, ActivityPermissions.requestCodeForPermissions);
			}
		});

		if(!BuildConfig.FLAVOR.equalsIgnoreCase(AutomationService.flavor_name_googleplay))
			bDonate.setVisibility(View.VISIBLE);

		// Make links clickable
		tvContactNotice.setMovementMethod(LinkMovementMethod.getInstance());

		toggleService.setChecked(AutomationService.isMyServiceRunning(this));
		toggleService.setOnCheckedChangeListener(new OnCheckedChangeListener()
		{
			@Override
			public void onCheckedChanged(CompoundButton buttonView, boolean isChecked)
			{
				if (!ActivityMainScreen.this.uiUpdateRunning)
				{
					if (toggleService.isChecked())
					{
						startAutomationService(getBaseContext(), false);
					}
					else
					{
						stopAutomationService();
					}
				}
			}
		});

		tvMainScreenNotePermissions.setOnClickListener(new OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				Intent intent = new Intent(ActivityMainScreen.this, ActivityPermissions.class);
				startActivityForResult(intent, ActivityPermissions.requestCodeForPermissions);
			}
		});

		bDonate.setOnClickListener(new OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				String donationUrl = "https://server47.de/donate";

				Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(donationUrl));
				startActivity(browserIntent);
			}
		});

		tbLockSound.setOnCheckedChangeListener(new OnCheckedChangeListener()
		{
			@Override
			public void onCheckedChanged(CompoundButton buttonView, boolean isChecked)
			{
				Settings.lockSoundChanges = isChecked;

				if(!isChecked)
				{
					AutomationService.getInstance().nullLockSoundChangesEnd();
					updateMainScreen();
				}

				if (!guiChangeInProgress)
					Settings.writeSettings(ActivityMainScreen.this);
			}
		});

		bControlCenter = (Button) findViewById(R.id.bControlCenter);
		bControlCenter.setOnClickListener(new OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				Intent myIntent = new Intent(ActivityMainScreen.this, ActivityControlCenter.class);
				startActivity(myIntent);
			}
		});

		View bDiagCenter = findViewById(R.id.bDiagnosticsCenter);
		if (bDiagCenter != null)
		{
			bDiagCenter.setOnClickListener(v -> startActivity(
					new Intent(ActivityMainScreen.this, ActivityDiagnosticsCenter.class)));
		}

		bShowHelp = (Button) findViewById(R.id.bShowHelp);
		bShowHelp.setOnClickListener(new OnClickListener()
		{

			@Override
			public void onClick(View v)
			{
				Intent showHelpIntent = new Intent(ActivityMainScreen.this, ActivityHelp.class);
				startActivity(showHelpIntent);
			}
		});

		bPrivacy = (Button) findViewById(R.id.bPrivacy);
		bPrivacy.setOnClickListener(new OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				AlertDialog.Builder builder = new AlertDialog.Builder(ActivityMainScreen.this);
				builder.setMessage(getResources().getString(R.string.privacyConfirmationText));
				builder.setPositiveButton(getResources().getString(R.string.yes), new DialogInterface.OnClickListener()
				{
					@Override
					public void onClick(DialogInterface dialog, int which)
					{
						openPrivacyPolicy();
					}
				});
				builder.setNegativeButton(getResources().getString(R.string.no), null);
				builder.create().show();
			}
		});

		lvRuleHistory.setOnTouchListener(new OnTouchListener()
		{
			@Override
			public boolean onTouch(View v, MotionEvent event)
			{
				v.getParent().requestDisallowInterceptTouchEvent(true);
				return false;
			}
		});

		bAddSoundLockTIme = (Button)findViewById(R.id.bAddSoundLockTIme);
		bAddSoundLockTIme.setText("+" + Settings.lockSoundChangesInterval + " min");
		bAddSoundLockTIme.setOnClickListener(new OnClickListener()
		{
			@Override
			public void onClick(View view)
			{
				if(AutomationService.isMyServiceRunning(ActivityMainScreen.this))
                {
                    AutomationService.getInstance().lockSoundChangesEndAddTime();
                    ActivityMainScreen.updateMainScreen();
                }
				else
				    Toast.makeText(ActivityMainScreen.this, getResources().getString(R.string.serviceNotRunning), Toast.LENGTH_LONG).show();
			}
		});

		ruleHistoryListViewAdapter = new ArrayAdapter<Rule>(this, R.layout.text_view_for_poi_listview_mediumtextsize, Rule.getRuleRunHistory());

		if (PointOfInterest.getPointOfInterestCollection() == null | PointOfInterest.getPointOfInterestCollection().size() == 0)
			PointOfInterest.loadPoisFromFile();
		if (Rule.getRuleCollection() == null | Rule.getRuleCollection().size() == 0)
			Rule.readFromFile();
		TermuxCommandAction.migrateRulesOnce(this);

		ActivityMainScreen.updateMainScreen();

		this.storeServiceReferenceInVariable();

		guiChangeInProgress = false;

//		MyGoogleApiClient.start();
	}

	private static AlertDialog getEraseSettingsDialog(final Context context)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(context);
		alertDialogBuilder.setTitle(context.getResources().getString(R.string.areYouSure));
		alertDialogBuilder.setPositiveButton(context.getResources().getString(R.string.yes), new DialogInterface.OnClickListener()
		{
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				if (Settings.eraseSettings(context))
					Toast.makeText(context, context.getResources().getString(R.string.settingsErased), Toast.LENGTH_LONG).show();
			}
		});
		alertDialogBuilder.setNegativeButton(context.getResources().getString(R.string.no), null);
		AlertDialog alertDialog = alertDialogBuilder.create();

		return alertDialog;
	}

	public static ActivityMainScreen getActivityMainScreenInstance()
	{
		return activityMainScreenInstance;
	}

	public static void updateMainScreen()
	{
		Miscellaneous.logEvent("i", "MainScreen", "Request to update notification.", 5);

		if (activityMainScreenInstance != null)
		{
			if(ActivityPermissions.needMorePermissions(activityMainScreenInstance))
			{
				activityMainScreenInstance.tvMainScreenNotePermissions.setText(R.string.mainScreenPermissionNote);
				activityMainScreenInstance.tvMainScreenNotePermissions.setVisibility(View.VISIBLE);
			}
			else
			{
				activityMainScreenInstance.tvMainScreenNotePermissions.setText("");
				activityMainScreenInstance.tvMainScreenNotePermissions.setVisibility(View.GONE);
			}

			if(BuildConfig.FLAVOR.equals(AutomationService.flavor_name_fdroid) && Miscellaneous.restrictedFeaturesConfiguredFdroid())
			{
				activityMainScreenInstance.tvMainScreenNoteFeaturesFromOtherFlavor.setText(R.string.settingsReferringToRestrictedFeaturesInFdroid);
				activityMainScreenInstance.tvMainScreenNoteFeaturesFromOtherFlavor.setVisibility(View.VISIBLE);
			}
			else if(BuildConfig.FLAVOR.equals(AutomationService.flavor_name_googleplay) && Miscellaneous.restrictedFeaturesConfiguredGoogle())
			{
				activityMainScreenInstance.tvMainScreenNoteFeaturesFromOtherFlavor.setText(R.string.settingsReferringToRestrictedFeaturesInGoogle);
				activityMainScreenInstance.tvMainScreenNoteFeaturesFromOtherFlavor.setVisibility(View.VISIBLE);
			}
			else
			{
				activityMainScreenInstance.tvMainScreenNoteFeaturesFromOtherFlavor.setText("");
				activityMainScreenInstance.tvMainScreenNoteFeaturesFromOtherFlavor.setVisibility(View.GONE);
			}

			if(Miscellaneous.googleToBlameForLocation(true))
			{
				activityMainScreenInstance.tvMainScreenNoteLocationImpossibleBlameGoogle.setText(R.string.locationEngineDisabledShort);
				activityMainScreenInstance.tvMainScreenNoteLocationImpossibleBlameGoogle.setVisibility(View.VISIBLE);
				activityMainScreenInstance.tvMainScreenNoteLocationImpossibleBlameGoogle.setOnClickListener(new OnClickListener()
				{
					@Override
					public void onClick(View v)
					{
						openGoogleBlamingWindow();
					}
				});
			}
			else
			{
				activityMainScreenInstance.tvMainScreenNoteLocationImpossibleBlameGoogle.setText("");
				activityMainScreenInstance.tvMainScreenNoteLocationImpossibleBlameGoogle.setVisibility(View.GONE);
				activityMainScreenInstance.tvMainScreenNoteLocationImpossibleBlameGoogle.setOnClickListener(null);
			}

			if (AutomationService.isMyServiceRunning(activityMainScreenInstance))
			{
				Miscellaneous.logEvent("i", "MainScreen", "Service is running. Updating mainscreen with this info.", 5);
				uiUpdateRunning = true;
				activityMainScreenInstance.toggleService.setChecked(true);
				uiUpdateRunning = false;

				try
				{
					PointOfInterest activePoi = PointOfInterest.getActivePoi();
					if (activePoi == null)
					{
						PointOfInterest closestPoi = PointOfInterest.getClosestPOI(LocationProvider.getInstance().getCurrentLocation());
						activityMainScreenInstance.tvActivePoi.setText("none");
						activityMainScreenInstance.tvClosestPoi.setText(closestPoi.getName());
					}
					else
					{
						activityMainScreenInstance.tvActivePoi.setText(activePoi.getName());
						activityMainScreenInstance.tvClosestPoi.setText("n./a.");
					}
				}
				catch (NullPointerException e)
				{
					if (PointOfInterest.getPointOfInterestCollection().size() > 0)
					{
						if(
								Rule.isAnyRuleUsing(Trigger_Enum.pointOfInterest)
										&&
								ActivityPermissions.havePermission(Manifest.permission.ACCESS_COARSE_LOCATION, Miscellaneous.getAnyContext())
										&&
								ActivityPermissions.havePermission(Manifest.permission.ACCESS_FINE_LOCATION, Miscellaneous.getAnyContext())
						  )
							activityMainScreenInstance.tvActivePoi.setText(activityMainScreenInstance.getResources().getString(R.string.stillGettingPosition));
						else
							activityMainScreenInstance.tvActivePoi.setText(activityMainScreenInstance.getResources().getString(R.string.locationEngineNotActive));

						activityMainScreenInstance.tvClosestPoi.setText("n./a.");
					}
					else
					{
						activityMainScreenInstance.tvActivePoi.setText(activityMainScreenInstance.getResources().getString(R.string.noPoisDefinedShort));
						activityMainScreenInstance.tvClosestPoi.setText("n./a.");
					}
				}

				try
				{
					activityMainScreenInstance.tvLastRule.setText(Rule.getLastActivatedRule().getName() + " " + activityMainScreenInstance.getResources().getString(R.string.at) + " " + Rule.getLastActivatedRuleActivationTime().toLocaleString());
					activityMainScreenInstance.updateListView();
				}
				catch (Exception e)
				{
					activityMainScreenInstance.tvLastRule.setText("n./a.");
				}

				try
				{
					activityMainScreenInstance.tvLastProfile.setText(Profile.getLastActivatedProfile().getName());
					activityMainScreenInstance.updateListView();
				}
				catch (Exception e)
				{
					activityMainScreenInstance.tvLastProfile.setText("n./a.");
				}
			}
			else
			{
				Miscellaneous.logEvent("i", "MainScreen", "Service not running. Updating mainscreen with this info.", 5);
				activityMainScreenInstance.toggleService.setChecked(false);
				activityMainScreenInstance.tvActivePoi.setText(activityMainScreenInstance.getResources().getString(R.string.serviceNotRunning));
				activityMainScreenInstance.tvClosestPoi.setText("");
				activityMainScreenInstance.tvLastRule.setText("");
				activityMainScreenInstance.tvLastProfile.setText("");
			}

//			uiUpdateRunning = true;
			if(AutomationService.isMyServiceRunning(ActivityMainScreen.getActivityMainScreenInstance()) && AutomationService.getInstance() != null)
			{
				AutomationService.getInstance().checkLockSoundChangesTimeElapsed();

				Calendar end = AutomationService.getInstance().getLockSoundChangesEnd();
				activityMainScreenInstance.tbLockSound.setChecked(end != null);
				activityMainScreenInstance.tbLockSound.setEnabled(end != null);

				if(end != null)
				{
					Calendar now = Calendar.getInstance();
					long millis = end.getTimeInMillis() - now.getTimeInMillis();
					long minutes = millis/1000/60;
					if(minutes < 60)
						activityMainScreenInstance.tvLockSoundDuration.setText(String.valueOf(minutes + " min..."));
					else
					{
						double hours = (double)minutes / 60.0;
						activityMainScreenInstance.tvLockSoundDuration.setText(String.valueOf(Math.round(hours * 100.0) / 100.0) + " h...");
					}
				}
				else
					activityMainScreenInstance.tvLockSoundDuration.setText(String.valueOf(""));
			}
			else
			{
				activityMainScreenInstance.tbLockSound.setChecked(false);
				activityMainScreenInstance.tbLockSound.setEnabled(false);
				activityMainScreenInstance.tvLockSoundDuration.setText("");
			}
			Settings.writeSettings(activityMainScreenInstance);
//			uiUpdateRunning = false;
//		}
//		else
//			Miscellaneous.logEvent("i", "ActivityMainScreen", "Window doesn't have focus. We're not updating anything.", 5);
		}
		else
			Miscellaneous.logEvent("i", "ActivityMainScreen", "Activity not running. No need to update.", 5);

		if(activityMainScreenInstance != null)
		{
			if(!Settings.hasBeenDone(Settings.constNewsOptInDone))
				newsOptIn();
			else
				activityMainScreenInstance.checkForNews();

			if(BuildConfig.FLAVOR.equals(AutomationService.flavor_name_apk) && Settings.automaticUpdateCheck)
			{
				Calendar now = Calendar.getInstance();
				if (Settings.lastUpdateCheck == Settings.default_lastUpdateCheck || now.getTimeInMillis() >= Settings.lastUpdateCheck + (long)(Settings.updateCheckFrequencyDays * 24 * 60 * 60 * 1000))
				{
					activityMainScreenInstance.checkForUpdate();
				}
			}

			Settings.considerDone(Settings.constNewsOptInDone);
			Settings.writeSettings(Miscellaneous.getAnyContext());
		}
	}

	public static void openGoogleBlamingWindow()
	{
		Intent intent = new Intent(Miscellaneous.getAnyContext(), ActivityDisplayLongMessage.class);
		String message = Miscellaneous.getAnyContext().getResources().getText(R.string.locationEngineDisabledLong).toString();
		intent.putExtra("messageTitle", Miscellaneous.getAnyContext().getResources().getString(R.string.locationDisabled));
		intent.putExtra("longMessage", message);
		intent.putExtra("messageLink", "https://server47.de/automation/fdroidMigration.html");
		ActivityMainScreen.getActivityMainScreenInstance().startActivity(intent);
	}

	static void newsOptIn()
	{
		AlertDialog.Builder builder = new AlertDialog.Builder(Miscellaneous.getAnyContext());
		builder.setMessage(Miscellaneous.getAnyContext().getResources().getString(R.string.newsOptIn));
		builder.setPositiveButton(Miscellaneous.getAnyContext().getResources().getString(R.string.yes), new DialogInterface.OnClickListener()
		{
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				Settings.displayNewsOnMainScreen = true;
				Settings.writeSettings(Miscellaneous.getAnyContext());

				try
				{
					activityMainScreenInstance.checkForNews();
				}
				catch(Exception e)
				{
					Miscellaneous.logEvent("e", "NewsOptIn", "There was a problem showing the news opt-in: " + Log.getStackTraceString(e), 2);
				}
			}
		});
		builder.setNegativeButton(Miscellaneous.getAnyContext().getResources().getString(R.string.no), null);

		builder.create().show();
	}

	@Override
	protected void onActivityResult(int requestCode, int resultCode, Intent data)
	{
		super.onActivityResult(requestCode, resultCode, data);

//		Miscellaneous.logEvent("i", "ListView", "Notifying ListViewAdapter", 4);

		if (AutomationService.isMyServiceRunning(this))
			bindToService();

		switch (requestCode)
		{
			case ActivityPermissions.requestCodeForPermissions:
				updateMainScreen();
				break;
		}

		if (AutomationService.isMyServiceRunning(this))
		{
			// Let service reload via binding interface.
			if (boundToService)
			{
				myAutomationService.serviceInterface(serviceCommands.updateNotification); //in case names got changed.
				unBindFromService();
			}
		}
		else
		{
			// Let service reload classically.
			AutomationService service = AutomationService.getInstance();
			if (service != null)
				service.applySettingsAndRules();
		}
	}

	public static void startAutomationService(Context context, boolean startAtBoot)
	{
		try
		{
			if (Rule.getRuleCollection().size() > 0)
			{
				 if(Rule.getAmountOfActivatedRules() == 0)
				 {
					Toast.makeText(context, context.getResources().getString(R.string.serviceWontStartNoActivatedRules), Toast.LENGTH_LONG).show();
					activityMainScreenInstance.toggleService.setChecked(false);
					return;
				}

				if(Miscellaneous.getTargetSDK(Miscellaneous.getAnyContext()) >= 34 && !ActivityPermissions.havePermission(Manifest.permission.FOREGROUND_SERVICE_SPECIAL_USE, context))
				{
					Toast.makeText(context, context.getResources().getString(R.string.permissionForegroundServiceTypeSpecialUseRequired), Toast.LENGTH_LONG).show();
					activityMainScreenInstance.toggleService.setChecked(false);
					return;
				}

				if (!AutomationService.isMyServiceRunning(context))
				{
					AutomationService.startAutomationService(context, startAtBoot);
				}
				else
					Miscellaneous.logEvent("w", "Service", context.getResources().getString(R.string.logServiceAlreadyRunning), 3);
			}
			else
			{
				Toast.makeText(context, context.getResources().getString(R.string.serviceWontStart), Toast.LENGTH_LONG).show();
				activityMainScreenInstance.toggleService.setChecked(false);
			}
		}
		catch (NullPointerException ne)
		{
			Toast.makeText(context, context.getResources().getString(R.string.serviceWontStart), Toast.LENGTH_LONG).show();
			activityMainScreenInstance.toggleService.setChecked(false);
		}
		catch (Exception e)
		{
			Toast.makeText(context, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
			activityMainScreenInstance.toggleService.setChecked(false);
		}
	}

	private void stopAutomationService()
	{
		if (myServiceIntent == null)
			myServiceIntent = new Intent(this, AutomationService.class);
		stopService(myServiceIntent);
	}

	@Override
	protected void onRestart()
	{
		super.onRestart();
		toggleService.setChecked(AutomationService.isMyServiceRunning(this));
		ActivityMainScreen.updateMainScreen();
	}

	@Override
	protected void onResume()
	{
		super.onResume();
		Miscellaneous.setDisplayLanguage(this);
		toggleService.setChecked(AutomationService.isMyServiceRunning(this));
		ActivityMainScreen.updateMainScreen();
		refreshBridgeStatusAsync();
		updateCallScreeningPermissionsBadge();
		updateSecurityAuditCard();
		updateDashboardCard();
		updatePipelineCard();

		if(Build.VERSION.SDK_INT >= 28 && !Settings.noticeAndroid9MicrophoneShown && Rule.isAnyRuleUsing(Trigger_Enum.noiseLevel))
		{
			Settings.noticeAndroid9MicrophoneShown = true;
			Settings.writeSettings(ActivityMainScreen.this);
			Miscellaneous.messageBox(getResources().getString(R.string.app_name), getResources().getString(R.string.android9RecordAudioNotice) + " " + getResources().getString(R.string.messageNotShownAgain), ActivityMainScreen.this).show();
		}

		if(Miscellaneous.getTargetSDK(ActivityMainScreen.this) >= 29 && !Settings.noticeAndroid10WifiShown && Rule.isAnyRuleUsing(Action.Action_Enum.setWifi))
		{
			Settings.noticeAndroid10WifiShown = true;
			Settings.writeSettings(ActivityMainScreen.this);
			Miscellaneous.messageBox(getResources().getString(R.string.app_name), getResources().getString(R.string.android10WifiToggleNotice) + " " + getResources().getString(R.string.messageNotShownAgain), ActivityMainScreen.this).show();
		}
	}

	@Override
	protected void onDestroy()
	{
		super.onDestroy();
		activityMainScreenInstance = null;
	}
	
	private void refreshBridgeStatusAsync()
	{
		if (tvBridgeHealthStatus == null)
			return;
		tvBridgeHealthStatus.setText(R.string.bridgeHealthChecking);
		tvBridgeHealthStatus.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsWarning, 0xFFD29922));

		java.util.concurrent.Executors.newSingleThreadExecutor().execute(new Runnable()
		{
			@Override
			public void run()
			{
				final LocalBridgeAction.BridgeResponse resp = LocalBridgeAction.fetchStatus(ActivityMainScreen.this);
				runOnUiThread(new Runnable()
				{
					@Override
					public void run()
					{
						if (llOverviewSkeleton != null)
							llOverviewSkeleton.setVisibility(View.GONE);
						if (srlOverviewRefresh != null && srlOverviewRefresh.isRefreshing())
							srlOverviewRefresh.setRefreshing(false);
						applyBridgeStatusToUi(resp);
					}
				});
			}
		});
	}

	private void applyBridgeStatusToUi(LocalBridgeAction.BridgeResponse resp)
	{
		if (tvBridgeHealthStatus == null || tbAiCallScreeningMaster == null)
			return;

		lastBridgeReachable = resp.reachable;
		lastBridgeEnabled = resp.reachable && resp.isCallScreeningEnabled();

		bridgeToggleUpdatingUi = true;
		if (!resp.reachable)
		{
			tvBridgeHealthStatus.setText(R.string.bridgeHealthOffline);
			tvBridgeHealthStatus.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsDanger, 0xFFF85149));
			tbAiCallScreeningMaster.setChecked(false);
		}
		else if (resp.isCallScreeningEnabled())
		{
			String ver = LocalBridgeAction.extractJsonKey(resp.body, "version");
			if (ver != null && !ver.isEmpty())
				CallScreeningConfigStore.setLastBridgeVersion(this, ver);
			tvBridgeHealthStatus.setText(R.string.bridgeScreeningOn);
			tvBridgeHealthStatus.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsSuccess, 0xFF3FB950));
			tbAiCallScreeningMaster.setChecked(true);
		}
		else
		{
			String ver = LocalBridgeAction.extractJsonKey(resp.body, "version");
			if (ver != null && !ver.isEmpty())
				CallScreeningConfigStore.setLastBridgeVersion(this, ver);
			tvBridgeHealthStatus.setText(R.string.bridgeScreeningOff);
			tvBridgeHealthStatus.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsWarning, 0xFFD29922));
			tbAiCallScreeningMaster.setChecked(false);
		}
		bridgeToggleUpdatingUi = false;
		updateSecurityAuditCard();
		updatePipelineCard();
	}

	private void updateCallScreeningPermissionsBadge()
	{
		if (tvCallScreeningPermsBadge == null)
			return;

		int missing = ActivityPermissions.getMissingCallScreeningPermissions(this).size();
		if (missing == 0)
		{
			tvCallScreeningPermsBadge.setText("Perms: ALL OK");
			tvCallScreeningPermsBadge.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsSuccess, 0xFF3FB950));
		}
		else
		{
			tvCallScreeningPermsBadge.setText("Perms: " + missing + " MISSING");
			tvCallScreeningPermsBadge.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsDanger, 0xFFF85149));
		}
	}

	private void updateGlobalStatusBanner(boolean termuxOk, boolean roleHeld, boolean serviceRunning)
	{
		if (chipGlobalStatus == null || bannerGlobalStatus == null)
			return;

		boolean panic = CallScreeningConfigStore.isPanicDisabled(this);
		int missingPerms = ActivityPermissions.getMissingCallScreeningPermissions(this).size();

		if (panic)
		{
			chipGlobalStatus.setStatus("PANIC OFF", OpsStatusChipView.Tone.DANGER, R.drawable.ic_ops_warning, false);
			bannerGlobalStatus.bind(OpsBannerView.Severity.DANGER, getString(R.string.opsGlobalPanic),
					getString(R.string.enable), v -> {
						CallScreeningConfigStore.setPanicDisabled(this, false);
						refreshBridgeStatusAsync();
					});
		}
		else if (!lastBridgeReachable)
		{
			chipGlobalStatus.setStatus("OFFLINE", OpsStatusChipView.Tone.DANGER, R.drawable.ic_ops_error, false);
			bannerGlobalStatus.bind(OpsBannerView.Severity.WARNING, getString(R.string.opsGlobalOffline),
					getString(R.string.refresh), v -> refreshBridgeStatusAsync());
		}
		else if (!termuxOk || missingPerms > 0 || !serviceRunning || Settings.allowLegacyBridgeTokenHeader)
		{
			chipGlobalStatus.setStatus("DEGRADED", OpsStatusChipView.Tone.WARNING, R.drawable.ic_ops_warning, true);
			bannerGlobalStatus.bind(OpsBannerView.Severity.WARNING, getString(R.string.opsGlobalDegraded),
					getString(R.string.opsFixAction), v -> {
						Intent intent = new Intent(this, ActivityPermissions.class);
						intent.putExtra(ActivityPermissions.intentExtraForceShowChecklist, true);
						startActivityForResult(intent, ActivityPermissions.requestCodeForPermissions);
					});
		}
		else if (lastBridgeEnabled)
		{
			chipGlobalStatus.setStatus("ONLINE", OpsStatusChipView.Tone.SUCCESS, R.drawable.ic_ops_check, true);
			bannerGlobalStatus.bind(OpsBannerView.Severity.SUCCESS, getString(R.string.opsGlobalOperational), null, null);
		}
		else
		{
			chipGlobalStatus.setStatus("STANDBY", OpsStatusChipView.Tone.INFO, R.drawable.ic_ops_info, false);
			bannerGlobalStatus.bind(OpsBannerView.Severity.INFO, getString(R.string.bridgeScreeningOff), null, null);
		}
	}

	private void updatePipelineCard()
	{
		if (stepPipeIncoming == null) return;
		long lastRun = PipelineTelemetryStore.getLastPipelineRunMs(this);
		if (tvPipelineLastRun != null)
		{
			tvPipelineLastRun.setText(lastRun > 0
					? ("Last: " + PipelineTelemetryStore.formatAgeShort(lastRun, System.currentTimeMillis()))
					: "Last: n/a");
		}
		bindPipelineStep(stepPipeIncoming, R.drawable.ic_ops_phone, getString(R.string.opsStageIncoming),
				PipelineTelemetryStore.getStage(this, PipelineTelemetryStore.STAGE_INCOMING));
		bindPipelineStep(stepPipeRuleEngine, R.drawable.ic_ops_rules, getString(R.string.opsStageRuleEngine),
				PipelineTelemetryStore.getStage(this, PipelineTelemetryStore.STAGE_RULE_ENGINE));
		bindPipelineStep(stepPipeBridge, R.drawable.ic_ops_terminal, getString(R.string.opsStageBridge),
				PipelineTelemetryStore.getStage(this, PipelineTelemetryStore.STAGE_BRIDGE));
		bindPipelineStep(stepPipeAnswer, R.drawable.ic_ops_check, getString(R.string.opsStageAnswer),
				PipelineTelemetryStore.getStage(this, PipelineTelemetryStore.STAGE_ANSWER));
		bindPipelineStep(stepPipeAiSession, R.drawable.ic_ops_play, getString(R.string.opsStageAiSession),
				PipelineTelemetryStore.getStage(this, PipelineTelemetryStore.STAGE_AI_SESSION));
		bindPipelineStep(stepPipeSummary, R.drawable.ic_ops_shield, getString(R.string.opsStageSummary),
				PipelineTelemetryStore.getStage(this, PipelineTelemetryStore.STAGE_SUMMARY));
	}

	private void bindPipelineStep(OpsPipelineStepView view, int iconRes, String label, PipelineTelemetryStore.StageSnapshot snap)
	{
		OpsPipelineStepView.StepState st;
		if (PipelineTelemetryStore.STATE_SUCCESS.equals(snap.state)) st = OpsPipelineStepView.StepState.SUCCESS;
		else if (PipelineTelemetryStore.STATE_SKIPPED.equals(snap.state)) st = OpsPipelineStepView.StepState.SKIPPED;
		else if (PipelineTelemetryStore.STATE_FAILED.equals(snap.state)) st = OpsPipelineStepView.StepState.FAILED;
		else st = OpsPipelineStepView.StepState.NA;
		view.bind(iconRes, label, st, snap.latencyMs);
	}

	private void updateSecurityAuditCard()
	{
		boolean termuxOk = ActivityPermissions.havePermission("com.termux.permission.RUN_COMMAND", this);
		boolean roleHeld = CallScreeningRoleHelper.isCallScreeningRoleHeld(this);
		boolean fgsRunning = AutomationService.isMyServiceRunning(this);
		updateGlobalStatusBanner(termuxOk, roleHeld, fgsRunning);

		if (llServicesHealthRows == null)
			return;

		llServicesHealthRows.removeAllViews();

		// 1. Bridge (version, latency, last check)
		String ver = CallScreeningConfigStore.getLastBridgeVersion(this);
		long latMs = PipelineTelemetryStore.getLastBridgeLatencyMs(this);
		long chkMs = PipelineTelemetryStore.getLastBridgeCheckMs(this);
		String bridgeMeta = (ver != null && !ver.isEmpty() ? ("v" + ver) : "v?")
				+ " • " + (latMs >= 0 ? (latMs + "ms") : "n/a")
				+ " • " + PipelineTelemetryStore.formatAgeShort(chkMs, System.currentTimeMillis());
		addServiceHealthRow(
				getString(R.string.opsSvcBridge),
				bridgeMeta,
				lastBridgeReachable ? "ONLINE" : "OFFLINE",
				lastBridgeReachable ? OpsStatusChipView.Tone.SUCCESS : OpsStatusChipView.Tone.DANGER,
				lastBridgeReachable ? null : v -> startActivity(new Intent(ActivityMainScreen.this, ActivityBridgeToken.class))
		);

		// 2. Termux permission
		addServiceHealthRow(
				getString(R.string.opsSvcTermux),
				termuxOk ? "RUN_COMMAND granted • Path allowlist ON" : "RUN_COMMAND missing",
				termuxOk ? "OK" : "FIX",
				termuxOk ? OpsStatusChipView.Tone.SUCCESS : OpsStatusChipView.Tone.DANGER,
				termuxOk ? null : v -> {
					Intent i = new Intent(ActivityMainScreen.this, ActivityPermissions.class);
					i.putExtra(ActivityPermissions.intentExtraForceShowChecklist, true);
					startActivityForResult(i, ActivityPermissions.requestCodeForPermissions);
				}
		);

		// 3. Call-screening role
		addServiceHealthRow(
				getString(R.string.opsSvcRole),
				roleHeld ? "ROLE_CALL_SCREENING held (STIR/SHAKEN ready)" : "Fallback listener active",
				roleHeld ? "HELD" : "FALLBACK",
				roleHeld ? OpsStatusChipView.Tone.SUCCESS : OpsStatusChipView.Tone.WARNING,
				roleHeld ? null : v -> startActivity(new Intent(ActivityMainScreen.this, ActivitySmartScreeningSettings.class))
		);

		// 4. Foreground Service
		addServiceHealthRow(
				getString(R.string.opsSvcForeground),
				fgsRunning ? "AutomationService active (specialUse)" : "Background rule listener stopped",
				fgsRunning ? "ONLINE" : "OFF",
				fgsRunning ? OpsStatusChipView.Tone.SUCCESS : OpsStatusChipView.Tone.WARNING,
				fgsRunning ? null : v -> startAutomationService(ActivityMainScreen.this, false)
		);

		// 5. Watchdog
		long wdMs = PipelineTelemetryStore.getLastWatchdogOkMs(this);
		boolean wdOk = !CallScreeningConfigStore.isWatchdogOfflineNotified(this) && lastBridgeReachable;
		addServiceHealthRow(
				getString(R.string.opsSvcWatchdog),
				"WorkManager 15m • Last OK: " + PipelineTelemetryStore.formatAgeShort(wdMs, System.currentTimeMillis()),
				wdOk ? "ONLINE" : "DEGRADED",
				wdOk ? OpsStatusChipView.Tone.SUCCESS : OpsStatusChipView.Tone.WARNING,
				wdOk ? null : v -> refreshBridgeStatusAsync()
		);

		// 6. Hardening Mode
		HardeningMode hMode = HardeningMode.current();
		OpsStatusChipView.Tone hTone = hMode == HardeningMode.STANDARD
				? OpsStatusChipView.Tone.WARNING
				: OpsStatusChipView.Tone.SUCCESS;
		addServiceHealthRow(
				"Hardening Mode",
				hMode.getSummary(),
				hMode.getLabel().toUpperCase(java.util.Locale.US),
				hTone,
				v -> startActivity(new Intent(ActivityMainScreen.this, ActivitySecurityPosture.class))
		);
	}

	private void addServiceHealthRow(String name, String subtitle, String chipLabel, OpsStatusChipView.Tone tone, OnClickListener fixListener)
	{
		LinearLayout row = new LinearLayout(this);
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setGravity(android.view.Gravity.CENTER_VERTICAL);
		row.setBackgroundResource(R.drawable.bg_ops_surface_raised);
		int pad = OpsThemeHelper.dp(this, 10);
		row.setPadding(pad, pad, pad, pad);
		LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
				LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
		rLp.bottomMargin = OpsThemeHelper.dp(this, 6);
		row.setLayoutParams(rLp);

		LinearLayout texts = new LinearLayout(this);
		texts.setOrientation(LinearLayout.VERTICAL);
		texts.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

		TextView tvName = new TextView(this);
		tvName.setText(name);
		tvName.setTextSize(13f);
		tvName.setTypeface(null, android.graphics.Typeface.BOLD);
		tvName.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsTextPrimary, 0xFFE6EDF3));
		texts.addView(tvName);

		TextView tvSub = new TextView(this);
		tvSub.setText(subtitle);
		tvSub.setTextSize(11f);
		tvSub.setTypeface(android.graphics.Typeface.MONOSPACE);
		tvSub.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsTextSecondary, 0xFF8B98A5));
		texts.addView(tvSub);

		row.addView(texts);

		OpsStatusChipView chip = new OpsStatusChipView(this);
		chip.setStatus(chipLabel, tone);
		row.addView(chip);

		if (fixListener != null)
		{
			Button bFix = new Button(this, null, 0, R.style.Widget_Ops_Button_Secondary);
			bFix.setText(R.string.opsFixAction);
			bFix.setTextSize(12f);
			bFix.setMinHeight(OpsThemeHelper.dp(this, 48));
			bFix.setMinWidth(OpsThemeHelper.dp(this, 56));
			bFix.setAllCaps(false);
			bFix.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsAccent, 0xFF22D3EE));
			LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
					LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
			bLp.leftMargin = OpsThemeHelper.dp(this, 6);
			bFix.setOnClickListener(fixListener);
			row.addView(bFix, bLp);
		}

		llServicesHealthRows.addView(row);
	}

	private void updateDashboardCard()
	{
		OpsMetricsHelper.OverviewMetrics stats = OpsMetricsHelper.compute(
				CallScreeningLogDb.getInstance(this).getAllLogs(200),
				System.currentTimeMillis()
		);

		if (metricScreenedToday != null)
		{
			metricScreenedToday.bind(
					getString(R.string.opsKpiScreenedToday),
					stats.screenedToday,
					"",
					stats.screenedWeek + " / 7d",
					stats.screened7d,
					OpsThemeHelper.resolveColor(this, R.attr.opsAccent, 0xFF22D3EE)
			);
		}
		if (metricSpamBlocked != null)
		{
			metricSpamBlocked.bind(
					getString(R.string.opsKpiSpamBlocked),
					stats.spamBlocked,
					"",
					"auto-blocked",
					stats.blocked7d,
					OpsThemeHelper.resolveColor(this, R.attr.opsDanger, 0xFFF85149)
			);
		}
		if (metricAvgDuration != null)
		{
			int dur = Math.max(0, stats.avgScreeningSeconds);
			metricAvgDuration.bind(
					getString(R.string.opsKpiAvgScreening),
					dur,
					stats.avgScreeningSeconds >= 0 ? "s" : " (n/a)",
					stats.avgScreeningSeconds >= 0 ? "mean active" : "no sessions",
					stats.duration7d,
					OpsThemeHelper.resolveColor(this, R.attr.opsInfo, 0xFF58A6FF)
			);
		}
		if (metricTimeSaved != null)
		{
			metricTimeSaved.bind(
					getString(R.string.opsKpiTimeSaved),
					stats.estimatedMinutesSaved,
					"m",
					"~2m / call",
					stats.saved7d,
					OpsThemeHelper.resolveColor(this, R.attr.opsSuccess, 0xFF3FB950)
			);
		}

		if (llRecentCallsContainer == null)
			return;
		llRecentCallsContainer.removeAllViews();

		if (stats.recentCalls.isEmpty())
		{
			if (emptyOverviewRecentCalls != null)
			{
				emptyOverviewRecentCalls.setVisibility(View.VISIBLE);
				emptyOverviewRecentCalls.bind(
						R.drawable.ic_ops_phone,
						getString(R.string.opsEmptyRecentTitle),
						getString(R.string.opsEmptyRecentBody),
						getString(R.string.opsEmptyRecentCta),
						v -> {
							if (getParent() instanceof ActivityMainTabLayout)
								((ActivityMainTabLayout) getParent()).switchToTabIndex(4);
							else
								startActivity(new Intent(ActivityMainScreen.this, ActivityCallScreeningLog.class));
						}
				);
			}
			return;
		}
		if (emptyOverviewRecentCalls != null)
			emptyOverviewRecentCalls.setVisibility(View.GONE);

		LayoutInflater inflater = LayoutInflater.from(this);
		for (int i = 0; i < stats.recentCalls.size(); i++)
		{
			final CallScreeningLogDb.LogEntry entry = stats.recentCalls.get(i);
			View row = inflater.inflate(R.layout.item_recent_call_ops, llRecentCallsContainer, false);

			OpsStatusChipView chipIntent = row.findViewById(R.id.chipRecentIntent);
			TextView tvUrg = row.findViewById(R.id.tvRecentUrgency);
			TextView tvTs = row.findViewById(R.id.tvRecentTimestamp);
			TextView tvCaller = row.findViewById(R.id.tvRecentCaller);
			TextView tvOutcome = row.findViewById(R.id.tvRecentOutcome);
			TextView tvSummary = row.findViewById(R.id.tvRecentSummary);

			String intentLabel = OpsMetricsHelper.normalizeIntentLabel(entry);
			OpsStatusChipView.Tone intentTone = OpsStatusChipView.Tone.NEUTRAL;
			if ("SPAM".equals(intentLabel)) intentTone = OpsStatusChipView.Tone.DANGER;
			else if ("URGENT".equals(intentLabel)) intentTone = OpsStatusChipView.Tone.WARNING;
			else if ("DELIVERY".equals(intentLabel) || "OTP".equals(intentLabel)) intentTone = OpsStatusChipView.Tone.INFO;
			else if ("PERSONAL".equals(intentLabel)) intentTone = OpsStatusChipView.Tone.SUCCESS;
			chipIntent.setStatus(intentLabel, intentTone);

			tvUrg.setText("U" + entry.urgency);
			int urgColor = entry.urgency >= 2
					? OpsThemeHelper.resolveColor(this, R.attr.opsDanger, 0xFFF85149)
					: (entry.urgency == 1
						? OpsThemeHelper.resolveColor(this, R.attr.opsWarning, 0xFFD29922)
						: OpsThemeHelper.resolveColor(this, R.attr.opsTextSecondary, 0xFF8B98A5));
			tvUrg.setTextColor(urgColor);

			tvTs.setText(entry.getFormattedTimestamp());
			tvCaller.setText(Miscellaneous.maskPhoneForDisplay(entry.callerNumber));
			tvOutcome.setText(entry.outcome);
			String sum = (entry.summary != null && !entry.summary.trim().isEmpty())
					? entry.summary.trim()
					: (entry.details != null && !entry.details.trim().isEmpty() ? entry.details.trim() : "-");
			tvSummary.setText(sum);

			row.setOnClickListener(v -> {
				Intent detail = new Intent(ActivityMainScreen.this, ActivitySessionDetail.class);
				detail.putExtra(ActivitySessionDetail.EXTRA_LOG_ID, entry.id);
				startActivity(detail);
			});

			OpsMotionHelper.fadeSlideIn(row, i * 35L);
			llRecentCallsContainer.addView(row);
		}
	}

	private void showBridgeTokenDialog()
	{
		startActivity(new Intent(this, ActivityBridgeToken.class));
	}

	private void openPrivacyPolicy()
	{
		String privacyPolicyUrl = "https://server47.de/automation/privacy.html";
		
        Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(privacyPolicyUrl));
        startActivity(browserIntent);
	}

	private void updateListView()
	{
		Miscellaneous.logEvent("i", "ListView", "Attempting to update lvRuleHistory", 4);
		try
		{
			if (lvRuleHistory.getAdapter() == null)
				lvRuleHistory.setAdapter(ruleHistoryListViewAdapter);

			ruleHistoryListViewAdapter.notifyDataSetChanged();
		}
		catch (NullPointerException e)
		{
		}
	}

	public static void showMessageBox(String title, String text)
	{
		Miscellaneous.messageBox(title, text, ActivityMainScreen.getActivityMainScreenInstance());
	}

	synchronized void checkForUpdate()
	{
		if(Settings.automaticUpdateCheck)
		{
			AsyncTasks.AsyncTaskUpdateCheck updateCheckTask = new AsyncTasks.AsyncTaskUpdateCheck();
			updateCheckTask.execute(ActivityMainScreen.this);
		}
	}

	synchronized void checkForNews()
	{
		if(Settings.displayNewsOnMainScreen)
		{
			News.AsyncTaskDownloadNews dnTask = new News.AsyncTaskDownloadNews();
			dnTask.execute(ActivityMainScreen.this);
		}
	}

	public void processNewsResult(ArrayList<News> newsToDisplay)
	{
		try
		{
			if (newsToDisplay.size() > 0)
			{
				activityMainScreenInstance.tvMainScreenNoteNews.setText(HtmlCompat.fromHtml(newsToDisplay.get(0).toStringHtml(), 0));
				activityMainScreenInstance.tvMainScreenNoteNews.setVisibility(View.VISIBLE);
			}
			else
			{
				activityMainScreenInstance.tvMainScreenNoteNews.setText("");
				activityMainScreenInstance.tvMainScreenNoteNews.setVisibility(View.GONE);
			}
		}
		catch(Exception e)
		{
			Miscellaneous.logEvent("e", "Error displaying news", Log.getStackTraceString(e), 3);
		}
	}

	public void processUpdateCheckResult(Boolean result)
	{
		if(result && !updateNoteDisplayed)
		{
			updateNoteDisplayed = true;

			AlertDialog.Builder updateNoteBuilder = new AlertDialog.Builder(ActivityMainScreen.this);
			updateNoteBuilder.setMessage(getResources().getString(R.string.updateAvailable));
			updateNoteBuilder.setPositiveButton(getResources().getString(R.string.yes), new DialogInterface.OnClickListener()
			{
				@Override
				public void onClick(DialogInterface dialogInterface, int i)
				{
					String url = "https://server47.de/automation/";
					Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
					startActivity(browserIntent);

					updateNoteDisplayed = false;
				}
			});
			updateNoteBuilder.setNegativeButton(getResources().getString(R.string.no), new DialogInterface.OnClickListener()
			{
				@Override
				public void onClick(DialogInterface dialogInterface, int i)
				{
					updateNoteDisplayed = false;
				}
			});
			updateNoteBuilder.show();
		}

		AsyncTasks.AsyncTaskUpdateCheck.checkRunning = false;
	}
}