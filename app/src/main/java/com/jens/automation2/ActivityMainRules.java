package com.jens.automation2;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.AdapterView.OnItemLongClickListener;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.jens.automation2.AutomationService.serviceCommands;
import com.jens.automation2.receivers.DateTimeListener;
import com.jens.automation2.ui.OpsStatusChipView;

import java.util.ArrayList;

public class ActivityMainRules extends ActivityGeneric
{
	public static final String intentNameRuleName = "ruleName";
	private ListView ruleListView;
	ArrayList<Rule> ruleList = new ArrayList<>();
	private ArrayAdapter<Rule> ruleListViewAdapter;
	public static Rule ruleToEdit;
	protected static ActivityMainRules instance = null;

	public static final int requestCodeCreateRule = 3000;
	public static final int requestCodeChangeRule = 4000;
	private static final int REQ_SENSITIVE_ENABLE = 9410;
	private static final int REQ_EXPORT_RULES_JSON = 9411;
	private static final int REQ_IMPORT_RULES_JSON = 9412;
	private Rule pendingEnableRule = null;

	public static ActivityMainRules getInstance()
	{
		if(instance == null)
			instance = new ActivityMainRules();

		return instance;
	}

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Miscellaneous.setDisplayLanguage(this);
		Miscellaneous.setUiTheme(this);
		setContentView(R.layout.main_rule_layout);

		instance = this;

		Button bAddRule = (Button)findViewById(R.id.bAddRule);
		bAddRule.setOnClickListener(new OnClickListener()
		{			
			@Override
			public void onClick(View v)
			{
				ruleToEdit = null;
				Intent startAddRuleIntent = new Intent(ActivityMainRules.this, ActivityManageRule.class);
				startActivityForResult(startAddRuleIntent, requestCodeCreateRule);
			}
		});

		View bImportJson = findViewById(R.id.bImportRulesJson);
		if (bImportJson != null)
		{
			bImportJson.setOnClickListener(v -> {
				if (!HardeningMode.current().isRuleImportAllowed())
				{
					Toast.makeText(ActivityMainRules.this, "Rule import disabled in PARANOID mode.", Toast.LENGTH_LONG).show();
					return;
				}
				Intent openIntent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
				openIntent.addCategory(Intent.CATEGORY_OPENABLE);
				openIntent.setType("application/json");
				startActivityForResult(openIntent, REQ_IMPORT_RULES_JSON);
			});
		}

		View bExportJson = findViewById(R.id.bExportRulesJson);
		if (bExportJson != null)
		{
			bExportJson.setOnClickListener(v -> {
				Intent createIntent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
				createIntent.addCategory(Intent.CATEGORY_OPENABLE);
				createIntent.setType("application/json");
				createIntent.putExtra(Intent.EXTRA_TITLE, "automation_rules_export.json");
				startActivityForResult(createIntent, REQ_EXPORT_RULES_JSON);
			});
		}

		ruleListViewAdapter = new RuleArrayAdapter(this, R.layout.view_for_rule_listview, ruleList);
		ruleListView = (ListView)findViewById(R.id.lvRuleList);
		ruleListView.setClickable(true);

		ruleListView.setOnItemLongClickListener(new OnItemLongClickListener()
		{
			@Override
			public boolean onItemLongClick(AdapterView<?> arg0, View arg1, int arg2, long arg3)
			{
				getRuleDialog((Rule)ruleListView.getItemAtPosition(arg2)).show();
				return false;
			}
		});

		if(Settings.executeRulesAndProfilesWithSingleClick)
		{
			ruleListView.setOnItemClickListener(new AdapterView.OnItemClickListener()
			{
				@Override
				public void onItemClick(AdapterView<?> parent, View view, int position, long id)
				{
					if(AutomationService.isMyServiceRunning(ActivityMainRules.this))
					{
						AutomationService runContext = AutomationService.getInstance();
						if(runContext != null)
						{
							Rule rule = (Rule)ruleListView.getItemAtPosition(position);
							rule.activate(runContext, true);
						}
					}
				}
			});
		}

		updateListView();
		
		this.storeServiceReferenceInVariable();
	}
	
	private static class RuleHolder
	{
		public ImageView ivActiveInactive;
		public TextView tvRuleName;
		public OpsStatusChipView chipReadiness;
	}
	
	private static class RuleArrayAdapter extends ArrayAdapter<Rule>
	{
		public RuleArrayAdapter(Context context, int resource, ArrayList<Rule> objects)
		{
			super(context, resource, objects);
		}

		@Override
		public View getView(int position, View convertView, ViewGroup parent)
		{	
		    View v = convertView;
		    RuleHolder holder = new RuleHolder();
		    if (convertView == null)
		    {
		        LayoutInflater inflater = (LayoutInflater) this.getContext().getSystemService(Context.LAYOUT_INFLATER_SERVICE);
		        v = inflater.inflate(R.layout.view_for_rule_listview, null);
		        holder.tvRuleName = (TextView) v.findViewById(R.id.tvRuleName);
		        holder.ivActiveInactive = (ImageView) v.findViewById(R.id.ivActiveInactive);
		        holder.chipReadiness = (OpsStatusChipView) v.findViewById(R.id.chipRuleReadiness);
		        v.setTag(holder);
		    }
		    else
		        holder = (RuleHolder) v.getTag();
		 
		    final Rule r = Rule.getRuleCollection().get(position);
		    holder.tvRuleName.setText(r.getName());
		    RuleReadinessEvaluator.ReadinessReport readiness = RuleReadinessEvaluator.evaluate(r, getContext());
		    if (holder.chipReadiness != null)
		    {
		        if (!r.isRuleActive())
		            holder.chipReadiness.setStatus("PAUSED", OpsStatusChipView.Tone.NEUTRAL, R.drawable.ic_ops_shield, false);
		        else if (readiness.status == RuleReadinessEvaluator.ReadinessStatus.READY)
		            holder.chipReadiness.setStatus("READY", OpsStatusChipView.Tone.SUCCESS, R.drawable.ic_ops_check, false);
		        else if (readiness.status == RuleReadinessEvaluator.ReadinessStatus.PARTIAL)
		            holder.chipReadiness.setStatus("PARTIAL", OpsStatusChipView.Tone.WARNING, R.drawable.ic_ops_warning, false);
		        else
		            holder.chipReadiness.setStatus("BLOCKED", OpsStatusChipView.Tone.DANGER, R.drawable.ic_ops_error, false);

		        holder.chipReadiness.setOnClickListener(view -> {
		            if (getContext() instanceof ActivityMainRules)
		                ((ActivityMainRules) getContext()).showRuleReadinessDialog(r, readiness);
		        });
		    }
		    if(r.isRuleActive())
			{
				if (readiness.status != RuleReadinessEvaluator.ReadinessStatus.BLOCKED)
					holder.ivActiveInactive.setImageResource(R.drawable.status_active);
				else
					holder.ivActiveInactive.setImageResource(R.drawable.status_unable);
			}
			else
				holder.ivActiveInactive.setImageResource(R.drawable.status_inactive);

		    return v;
		}
	}

	@Override
	protected void onResume()
	{
		super.onResume();
		Miscellaneous.setDisplayLanguage(this);
	}
	
	@Override
	protected void onActivityResult(int requestCode, int resultCode, Intent data)
	{
		super.onActivityResult(requestCode, resultCode, data);
		if(AutomationService.isMyServiceRunning(this))
			bindToService();
		
		if(requestCode == requestCodeCreateRule) //add Rule
		{
			ruleToEdit = null; //clear cache
			updateListView();
		}
		
		if(requestCode == requestCodeChangeRule) //editRule
		{
			ruleToEdit = null; //clear cache
			updateListView();
		}

		handleImportExportOrSensitiveResult(requestCode, resultCode, data);
		
		AutomationService service = AutomationService.getInstance();
		if(service != null)
			service.applySettingsAndRules();
		
		if(boundToService && AutomationService.isMyServiceRunning(this))
		{
			myAutomationService.serviceInterface(serviceCommands.updateNotification); //in case names got changed.
			unBindFromService();
		}
	}
	
	private AlertDialog getRuleDialog(final Rule ruleThisIsAbout)
	{
		AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(this);
		alertDialogBuilder.setTitle(getResources().getString(R.string.whatToDoWithRule));

		String toggleEnabled;
		if(ruleThisIsAbout.isRuleActive())
			toggleEnabled = getResources().getString(R.string.disable);
		else
			toggleEnabled = getResources().getString(R.string.enable);

		alertDialogBuilder.setItems(new String[]{ getResources().getString(R.string.runManually), getResources().getString(R.string.edit), getResources().getString(R.string.deleteCapital), toggleEnabled, getResources().getString(R.string.clone), "Check Readiness / Fix Permissions", "Test Rule Now (Simulate)" }, new DialogInterface.OnClickListener()
		{			
			@Override
			public void onClick(DialogInterface dialog, int which)
			{
				switch(which)
				{
					case 0:
						if(AutomationService.isMyServiceRunning(ActivityMainRules.this))
						{
							AutomationService runContext = AutomationService.getInstance();
							if(runContext != null)
							{
								Miscellaneous.logEvent("i", "ActivityMainRules", "Initiating manual execution of rule " + ruleThisIsAbout.getName(), 3);
								ruleThisIsAbout.activate(runContext, true);
								break;
							}
						}
						Toast.makeText(ActivityMainRules.this, getResources().getString(R.string.serviceHasToRunForThat), Toast.LENGTH_LONG).show();
						break;
					case 1:
						Intent manageSpecificRuleIntent = new Intent (ActivityMainRules.this, ActivityManageRule.class);
						manageSpecificRuleIntent.putExtra(intentNameRuleName, ruleThisIsAbout.getName());
						startActivityForResult(manageSpecificRuleIntent, requestCodeChangeRule);
						break;
					case 2:
						AlertDialog.Builder deleteDialog = new AlertDialog.Builder(ActivityMainRules.this);
						deleteDialog.setMessage(getResources().getString(R.string.areYouSure));
						deleteDialog.setPositiveButton(getResources().getString(R.string.yes), new DialogInterface.OnClickListener()
						{
							@Override
							public void onClick(DialogInterface dialogInterface, int i)
							{
								if(ruleThisIsAbout.delete())
								{
									ruleToEdit = null; //clear cache
									updateListView();
								}
							}
						});
						deleteDialog.setNegativeButton(getResources().getString(R.string.no), new DialogInterface.OnClickListener()
						{
							@Override
							public void onClick(DialogInterface dialogInterface, int i)
							{

							}
						});

						deleteDialog.show();
						break;
					case 3:
						ruleToEdit = ruleThisIsAbout;
						boolean enabling = !ruleToEdit.isRuleActive();
						if (enabling && SensitiveActionGate.containsSensitiveAction(ruleToEdit)
								&& HardeningMode.current().requiresBiometricForSensitiveActions())
						{
							pendingEnableRule = ruleToEdit;
							Intent confirm = new Intent(ActivityMainRules.this, ActivitySensitiveConfirm.class);
							confirm.putExtra(ActivitySensitiveConfirm.EXTRA_TITLE, "Enable Sensitive Rule: " + ruleToEdit.getName());
							confirm.putExtra(ActivitySensitiveConfirm.EXTRA_SUMMARY,
									"Rule contains sensitive actions: " + String.join(", ", SensitiveActionGate.listSensitiveActionNames(ruleToEdit)));
							startActivityForResult(confirm, REQ_SENSITIVE_ENABLE);
							break;
						}
						applyRuleEnableToggle(ruleToEdit, enabling);
						break;
					case 4:
						ruleToEdit = ruleThisIsAbout;
						if(ruleToEdit.cloneRule(ActivityMainRules.this))
						{
							ruleToEdit = null; //clear cache
							updateListView();
						}
						break;
					case 5:
						showRuleReadinessDialog(ruleThisIsAbout, RuleReadinessEvaluator.evaluate(ruleThisIsAbout, ActivityMainRules.this));
						break;
					case 6:
					{
						ActionSequencer.ExecutionContext ctx = new ActionSequencer.ExecutionContext();
						ctx.ruleName = ruleThisIsAbout.getName();
						ctx.callerNumber = "+15550199999";
						ctx.dryRun = true;
						ctx.intent = "simulated";
						ActionSequencer.SequenceResult seq = ActionSequencer.runSequenceSync(
								ActivityMainRules.this, ruleThisIsAbout.getActionSet(), ctx, null, null);
						StringBuilder trace = new StringBuilder();
						for (ActionSequencer.StepTrace st : seq.traces)
						{
							trace.append(st.index + 1).append(". ").append(st.actionType)
									.append(" -> ").append(st.status)
									.append(" (").append(st.durationMs).append("ms)\n");
						}
						if (trace.length() == 0)
							trace.append("Rule has 0 actions.");
						new MaterialAlertDialogBuilder(ActivityMainRules.this)
								.setTitle("Dry-Run Trace: " + ruleThisIsAbout.getName())
								.setMessage(trace.toString())
								.setPositiveButton(android.R.string.ok, null)
								.show();
						break;
					}
				}
			}
		});
		AlertDialog alertDialog = alertDialogBuilder.create();
		
		return alertDialog;
	}

	public void showRuleReadinessDialog(final Rule rule, final RuleReadinessEvaluator.ReadinessReport report)
	{
		if (report == null || report.missingItems.isEmpty())
		{
			new AlertDialog.Builder(this)
					.setTitle(rule.getName() + " — READY")
					.setMessage("All triggers, actions, and dependencies for this rule are satisfied.")
					.setPositiveButton(android.R.string.ok, null)
					.show();
			return;
		}

		final String[] labels = new String[report.missingItems.size()];
		for (int i = 0; i < report.missingItems.size(); i++)
		{
			RuleReadinessEvaluator.MissingRequirement req = report.missingItems.get(i);
			labels[i] = "[" + (req.blocking ? "BLOCKED" : "ADVISORY") + "] " + req.title + "\n" + req.detail;
		}

		new AlertDialog.Builder(this)
				.setTitle(rule.getName() + " — " + report.status.name() + " (Tap item to fix)")
				.setItems(labels, (dialog, which) -> {
					RuleReadinessEvaluator.MissingRequirement req = report.missingItems.get(which);
					if (req.fixType == RuleReadinessEvaluator.FixType.RUNTIME_PERMISSION)
					{
						ArrayList<String> perms = new ArrayList<>();
						perms.add(req.permissionOrKey);
						ActivityPermissions.requestSpecificPermission(req.permissionOrKey);
					}
					else if (req.fixType == RuleReadinessEvaluator.FixType.RESTRICTED_SETTINGS)
					{
						RestrictedSettingsHelper.showRestrictedSettingsDialog(ActivityMainRules.this, req.title, null);
					}
					else if (req.fixType == RuleReadinessEvaluator.FixType.SPECIAL_ACCESS)
					{
						if (android.Manifest.permission.WRITE_SECURE_SETTINGS.equals(req.permissionOrKey))
							RestrictedSettingsHelper.openAppDetailsSettings(ActivityMainRules.this);
						else
							ActivityPermissions.requestSpecificPermission(req.permissionOrKey);
					}
					else if (req.fixType == RuleReadinessEvaluator.FixType.BRIDGE_OFFLINE)
					{
						startActivity(new Intent(ActivityMainRules.this, ActivityBridgeToken.class));
					}
					else if (req.fixType == RuleReadinessEvaluator.FixType.TERMUX_SETUP)
					{
						startActivity(new Intent(ActivityMainRules.this, ActivityManageActionTermuxCommand.class));
					}
					else if (req.fixType == RuleReadinessEvaluator.FixType.HARDENING_MODE)
					{
						startActivity(new Intent(ActivityMainRules.this, ActivitySecurityPosture.class));
					}
					else
					{
						Toast.makeText(ActivityMainRules.this, req.detail, Toast.LENGTH_LONG).show();
					}
				})
				.setNeutralButton("App Info / Revoke", (d, w) -> RestrictedSettingsHelper.openAppDetailsSettings(ActivityMainRules.this))
				.setNegativeButton(R.string.aboutCloseButton, null)
				.show();
	}
	
	public void updateListView()
	{
		Miscellaneous.logEvent("i", "ListView", "Attempting to update RuleListView", 4);

		ruleList.clear();
		for(Rule r : Rule.getRuleCollection())
			ruleList.add(r);

		try
		{
			if(ruleListView.getAdapter() == null)
				ruleListView.setAdapter(ruleListViewAdapter);
			
			ruleListViewAdapter.notifyDataSetChanged();
		}
		catch(NullPointerException e)
		{}
	}

	private void applyRuleEnableToggle(Rule targetRule, boolean enabling)
	{
		if (targetRule == null) return;
		targetRule.setRuleActive(enabling);
		if (targetRule.change(ActivityMainRules.this))
		{
			if (enabling)
				SensitiveActionGate.recordApprovedRuleFingerprint(ActivityMainRules.this, targetRule);
			ruleToEdit = null;
			updateListView();
			if (enabling)
			{
				RuleReadinessEvaluator.ReadinessReport report = RuleReadinessEvaluator.evaluate(targetRule, ActivityMainRules.this);
				if (!report.missingItems.isEmpty())
					showRuleReadinessDialog(targetRule, report);
			}
		}
	}

	private void handleImportExportOrSensitiveResult(int requestCode, int resultCode, Intent data)
	{
		if (requestCode == REQ_SENSITIVE_ENABLE && resultCode == RESULT_OK && pendingEnableRule != null)
		{
			Rule target = pendingEnableRule;
			pendingEnableRule = null;
			applyRuleEnableToggle(target, true);
		}
		else if (requestCode == REQ_EXPORT_RULES_JSON && resultCode == RESULT_OK && data != null && data.getData() != null)
		{
			try (java.io.OutputStream os = getContentResolver().openOutputStream(data.getData()))
			{
				if (os != null)
				{
					String json = RuleJsonPortability.exportRulesToJson(Rule.getRuleCollection());
					os.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
					os.flush();
					Toast.makeText(this, "Exported " + Rule.getRuleCollection().size() + " rules to JSON.", Toast.LENGTH_SHORT).show();
				}
			}
			catch (Exception e)
			{
				Toast.makeText(this, "Export failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
			}
		}
		else if (requestCode == REQ_IMPORT_RULES_JSON && resultCode == RESULT_OK && data != null && data.getData() != null)
		{
			try (java.io.InputStream is = getContentResolver().openInputStream(data.getData());
				 java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream())
			{
				if (is == null) return;
				byte[] buf = new byte[4096];
				int read;
				while ((read = is.read(buf)) != -1)
				{
					baos.write(buf, 0, read);
					if (baos.size() > RuleJsonPortability.MAX_JSON_BYTES) break;
				}
				RuleJsonPortability.ImportPreview preview = RuleJsonPortability.parseAndValidateJson(
						baos.toString("UTF-8"), HardeningMode.current());
				if (!preview.ok)
				{
					Toast.makeText(this, preview.error, Toast.LENGTH_LONG).show();
					return;
				}
				String msg = preview.summaryText;
				if (!preview.sensitiveWarnings.isEmpty())
					msg += "\n\nWARNINGS:\n" + String.join("\n", preview.sensitiveWarnings);
				new MaterialAlertDialogBuilder(this)
						.setTitle("Review JSON Import (" + preview.parsedRules.size() + " rules)")
						.setMessage(msg + "\n\nAll imported rules will start DISABLED.")
						.setPositiveButton("Import Disabled", (d, w) -> {
							for (Rule r : preview.parsedRules)
							{
								r.setRuleActive(false);
								r.create(ActivityMainRules.this);
							}
							updateListView();
							SecurityEventStore.log(ActivityMainRules.this, SecurityEventStore.Severity.INFO,
									"RULES_IMPORTED_JSON", "Imported " + preview.parsedRules.size() + " disabled rules.");
							Toast.makeText(this, "Imported " + preview.parsedRules.size() + " disabled rules.", Toast.LENGTH_SHORT).show();
						})
						.setNegativeButton(R.string.cancel, null)
						.show();
			}
			catch (Exception e)
			{
				Toast.makeText(this, "Import error: " + e.getMessage(), Toast.LENGTH_LONG).show();
			}
		}
	}
}