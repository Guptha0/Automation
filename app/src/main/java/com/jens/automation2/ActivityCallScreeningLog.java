// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.jens.automation2.ui.OpsEmptyStateView;
import com.jens.automation2.ui.OpsPulseDotView;
import com.jens.automation2.ui.OpsThemeHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Observability Screening Log Explorer: live search, filter chips (Outcome, Intent, Urgency, Date,
 * Contact), sticky date separator, RecyclerView + DiffUtil, inline expandable summary/transcript,
 * overflow Export/Clear menu, and FLAG_SECURE support.
 */
public class ActivityCallScreeningLog extends Activity
{
	private static final int[] RETENTION_DAY_VALUES = new int[]{7, 30, 90, 0};
	private static final String[] OUTCOME_CYCLE = new String[]{
			LogExplorerFilterHelper.OUTCOME_ALL,
			LogExplorerFilterHelper.OUTCOME_SCREENED,
			LogExplorerFilterHelper.OUTCOME_REJECTED,
			LogExplorerFilterHelper.OUTCOME_SKIPPED,
			LogExplorerFilterHelper.OUTCOME_OFFLINE
	};
	private static final String[] INTENT_CYCLE = new String[]{
			"ALL", "DELIVERY", "OTP", "SALES", "SPAM", "URGENT", "PERSONAL", "UNKNOWN"
	};

	private RecyclerView rvLogs;
	private OpsEmptyStateView emptyView;
	private TextView tvExplorerCount, tvStickyDate, tvFailsafeTimeoutLabel;
	private EditText etLogSearch;
	private SeekBar sbFailsafeTimeout;
	private Spinner spLogRetention;
	private LinearLayout llRetentionPanel;
	private Button bFilterOutcome, bFilterIntent, bFilterUrgency, bFilterDate, bFilterContact, bFilterReset;
	private boolean retentionSpinnerInitializing = true;

	private final List<CallScreeningLogDb.LogEntry> allEntries = new ArrayList<>();
	private final LogExplorerFilterHelper.FilterCriteria criteria = new LogExplorerFilterHelper.FilterCriteria();
	private final Set<Long> expandedIds = new HashSet<>();
	private LogExplorerAdapter adapter;

	private final BroadcastReceiver logUpdateReceiver = new BroadcastReceiver()
	{
		@Override
		public void onReceive(Context context, Intent intent)
		{
			reloadLogs();
		}
	};

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		AutomationApplication.applyFlagSecureIfEnabled(this);
		Miscellaneous.setDisplayLanguage(this);
		Miscellaneous.setUiTheme(this);
		setContentView(R.layout.activity_call_screening_log);

		rvLogs = findViewById(R.id.rvCallScreeningLog);
		emptyView = findViewById(R.id.emptyScreeningLogView);
		tvExplorerCount = findViewById(R.id.tvLogExplorerCount);
		tvStickyDate = findViewById(R.id.tvLogStickyDate);
		etLogSearch = findViewById(R.id.etLogSearch);
		llRetentionPanel = findViewById(R.id.llLogRetentionPanel);
		tvFailsafeTimeoutLabel = findViewById(R.id.tvFailsafeTimeoutLabel);
		sbFailsafeTimeout = findViewById(R.id.sbFailsafeTimeout);
		spLogRetention = findViewById(R.id.spLogRetention);

		bFilterOutcome = findViewById(R.id.bFilterOutcome);
		bFilterIntent = findViewById(R.id.bFilterIntent);
		bFilterUrgency = findViewById(R.id.bFilterUrgency);
		bFilterDate = findViewById(R.id.bFilterDate);
		bFilterContact = findViewById(R.id.bFilterContact);
		bFilterReset = findViewById(R.id.bFilterReset);

		Button bOpenLive = findViewById(R.id.bOpenLiveTranscript);
		if (bOpenLive != null)
			bOpenLive.setOnClickListener(v -> startActivity(new Intent(this, ActivityLiveTranscript.class)));

		ImageButton bRefresh = findViewById(R.id.bRefreshScreeningLog);
		if (bRefresh != null)
			bRefresh.setOnClickListener(v -> reloadLogs());

		ImageButton bOverflow = findViewById(R.id.bLogOverflowMenu);
		if (bOverflow != null)
			bOverflow.setOnClickListener(this::showOverflowMenu);

		LinearLayoutManager layoutManager = new LinearLayoutManager(this);
		rvLogs.setLayoutManager(layoutManager);
		adapter = new LogExplorerAdapter();
		rvLogs.setAdapter(adapter);
		rvLogs.addOnScrollListener(new RecyclerView.OnScrollListener()
		{
			@Override
			public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy)
			{
				updateStickyDate(layoutManager);
			}
		});

		etLogSearch.addTextChangedListener(new TextWatcher()
		{
			@Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
			@Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
			@Override public void afterTextChanged(Editable s)
			{
				criteria.query = s != null ? s.toString() : "";
				applyFilters();
			}
		});

		setupFilterChips();
		setupFailsafeAndRetention();
		reloadLogs();
	}

	private void setupFilterChips()
	{
		bFilterOutcome.setOnClickListener(v -> {
			int idx = 0;
			for (int i = 0; i < OUTCOME_CYCLE.length; i++)
			{
				if (OUTCOME_CYCLE[i].equals(criteria.outcomeFilter))
				{
					idx = (i + 1) % OUTCOME_CYCLE.length;
					break;
				}
			}
			criteria.outcomeFilter = OUTCOME_CYCLE[idx];
			applyFilters();
		});

		bFilterIntent.setOnClickListener(v -> {
			int idx = 0;
			for (int i = 0; i < INTENT_CYCLE.length; i++)
			{
				if (INTENT_CYCLE[i].equals(criteria.intentFilter))
				{
					idx = (i + 1) % INTENT_CYCLE.length;
					break;
				}
			}
			criteria.intentFilter = INTENT_CYCLE[idx];
			applyFilters();
		});

		bFilterUrgency.setOnClickListener(v -> {
			criteria.minUrgency = criteria.minUrgency == 0 ? 2 : 0;
			applyFilters();
		});

		bFilterDate.setOnClickListener(v -> {
			if (criteria.dateRangeDays == 0) criteria.dateRangeDays = 1;
			else if (criteria.dateRangeDays == 1) criteria.dateRangeDays = 7;
			else criteria.dateRangeDays = 0;
			applyFilters();
		});

		bFilterContact.setOnClickListener(v -> {
			if (LogExplorerFilterHelper.CONTACT_ALL.equals(criteria.contactFilter)) criteria.contactFilter = "UNKNOWN";
			else if ("UNKNOWN".equals(criteria.contactFilter)) criteria.contactFilter = "SAVED";
			else criteria.contactFilter = LogExplorerFilterHelper.CONTACT_ALL;
			applyFilters();
		});

		bFilterReset.setOnClickListener(v -> resetFilters());
		refreshFilterChipLabels();
	}

	private void resetFilters()
	{
		criteria.query = "";
		criteria.outcomeFilter = LogExplorerFilterHelper.OUTCOME_ALL;
		criteria.intentFilter = LogExplorerFilterHelper.INTENT_ALL;
		criteria.minUrgency = 0;
		criteria.dateRangeDays = 0;
		criteria.contactFilter = LogExplorerFilterHelper.CONTACT_ALL;
		etLogSearch.setText("");
		applyFilters();
	}

	private void refreshFilterChipLabels()
	{
		int accent = OpsThemeHelper.resolveColor(this, R.attr.opsAccent, 0xFF22D3EE);
		int normal = OpsThemeHelper.resolveColor(this, R.attr.opsTextPrimary, 0xFFE6EDF3);

		bFilterOutcome.setText("Outcome: " + criteria.outcomeFilter);
		bFilterOutcome.setTextColor(!LogExplorerFilterHelper.OUTCOME_ALL.equals(criteria.outcomeFilter) ? accent : normal);

		bFilterIntent.setText("Intent: " + criteria.intentFilter);
		bFilterIntent.setTextColor(!LogExplorerFilterHelper.INTENT_ALL.equals(criteria.intentFilter) ? accent : normal);

		bFilterUrgency.setText(criteria.minUrgency >= 2 ? "Urgency: U2+" : "Urgency: ALL");
		bFilterUrgency.setTextColor(criteria.minUrgency >= 2 ? accent : normal);

		bFilterDate.setText(criteria.dateRangeDays == 1 ? "Range: 24h" : (criteria.dateRangeDays == 7 ? "Range: 7d" : "Range: ALL"));
		bFilterDate.setTextColor(criteria.dateRangeDays > 0 ? accent : normal);

		bFilterContact.setText("Caller: " + criteria.contactFilter);
		bFilterContact.setTextColor(!LogExplorerFilterHelper.CONTACT_ALL.equals(criteria.contactFilter) ? accent : normal);

		bFilterReset.setVisibility(criteria.isFiltered() ? View.VISIBLE : View.GONE);
	}

	private void setupFailsafeAndRetention()
	{
		int currentTimeout = CallScreeningManager.clampTimeoutSeconds(Settings.callScreeningFailsafeTimeoutSeconds);
		sbFailsafeTimeout.setMax(45);
		sbFailsafeTimeout.setProgress(currentTimeout - 15);
		updateTimeoutLabel(currentTimeout);

		sbFailsafeTimeout.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener()
		{
			@Override
			public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser)
			{
				int seconds = 15 + progress;
				updateTimeoutLabel(seconds);
				if (fromUser)
				{
					Settings.callScreeningFailsafeTimeoutSeconds = seconds;
					Settings.writeSettings(ActivityCallScreeningLog.this);
				}
			}
			@Override public void onStartTrackingTouch(SeekBar seekBar) {}
			@Override public void onStopTrackingTouch(SeekBar seekBar) {}
		});

		String[] retentionLabels = new String[]{
				getString(R.string.retention7Days),
				getString(R.string.retention30Days),
				getString(R.string.retention90Days),
				getString(R.string.retentionNever)
		};
		ArrayAdapter<String> spAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, retentionLabels);
		spAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
		spLogRetention.setAdapter(spAdapter);

		int selectedIdx = 1;
		for (int i = 0; i < RETENTION_DAY_VALUES.length; i++)
		{
			if (RETENTION_DAY_VALUES[i] == Settings.callScreeningLogRetentionDays)
			{
				selectedIdx = i;
				break;
			}
		}
		spLogRetention.setSelection(selectedIdx);
		retentionSpinnerInitializing = false;

		spLogRetention.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener()
		{
			@Override
			public void onItemSelected(AdapterView<?> parent, View view, int position, long id)
			{
				if (retentionSpinnerInitializing) return;
				int days = RETENTION_DAY_VALUES[position];
				Settings.callScreeningLogRetentionDays = days;
				Settings.writeSettings(ActivityCallScreeningLog.this);
				if (days > 0)
					CallScreeningLogDb.getInstance(ActivityCallScreeningLog.this).purgeOlderThanDays(ActivityCallScreeningLog.this, days, System.currentTimeMillis());
				LogRetentionWorker.schedulePeriodicPurge(ActivityCallScreeningLog.this);
				reloadLogs();
			}
			@Override public void onNothingSelected(AdapterView<?> parent) {}
		});
	}

	private void showOverflowMenu(View anchor)
	{
		PopupMenu popup = new PopupMenu(this, anchor);
		popup.getMenuInflater().inflate(R.menu.menu_screening_log, popup.getMenu());
		popup.getMenu().add(0, 991, 0, "View Action Execution Traces");
		popup.setOnMenuItemClickListener(item -> {
			int id = item.getItemId();
			if (id == 991)
			{
				showExecutionTracesDialog();
				return true;
			}
			if (id == R.id.menuLogRetentionConfig)
			{
				llRetentionPanel.setVisibility(llRetentionPanel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
				return true;
			}
			if (id == R.id.menuLogExportCsv)
			{
				exportAndShare("call_screening_export.csv", "text/csv",
						CallScreeningLogDb.getInstance(this).exportAsCsv(500));
				return true;
			}
			if (id == R.id.menuLogExportJson)
			{
				exportAndShare("call_screening_export.json", "application/json",
						CallScreeningLogDb.getInstance(this).exportAsJson(500));
				return true;
			}
			if (id == R.id.menuLogClearAll)
			{
				new AlertDialog.Builder(this)
						.setTitle(R.string.clearAll)
						.setMessage(R.string.confirmClearLogs)
						.setPositiveButton(R.string.yes, (dialog, which) -> {
							CallScreeningLogDb.getInstance(this).clearLogs(this);
							reloadLogs();
						})
						.setNegativeButton(R.string.no, null)
						.show();
				return true;
			}
			return false;
		});
		popup.show();
	}

	private void showExecutionTracesDialog()
	{
		List<CallScreeningLogDb.TraceEntry> traces = CallScreeningLogDb.getInstance(this).getExecutionTraces(0, 40);
		StringBuilder sb = new StringBuilder();
		SimpleDateFormat sdf = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US);
		for (CallScreeningLogDb.TraceEntry t : traces)
		{
			sb.append(sdf.format(new Date(t.timestamp)))
					.append(" • ").append(t.ruleName)
					.append("\n  ").append(t.actionType)
					.append(" [").append(t.status).append("] ")
					.append(t.durationMs).append("ms")
					.append(t.summary != null && !t.summary.isEmpty() ? " — " + t.summary : "")
					.append("\n\n");
		}
		if (sb.length() == 0)
			sb.append("No action execution traces recorded yet.");
		new AlertDialog.Builder(this)
				.setTitle("Action Execution Traces")
				.setMessage(sb.toString())
				.setPositiveButton(android.R.string.ok, null)
				.show();
	}

	private void exportAndShare(String fileName, String mimeType, String payload)
	{
		try
		{
			File outFile = new File(getCacheDir(), fileName);
			try (FileOutputStream fos = new FileOutputStream(outFile))
			{
				fos.write(payload.getBytes(StandardCharsets.UTF_8));
				fos.flush();
			}
			Uri uri = Uri.parse("content://" + BuildConfig.APPLICATION_ID + "/" + fileName);
			Intent shareIntent = new Intent(Intent.ACTION_SEND);
			shareIntent.setType(mimeType);
			shareIntent.putExtra(Intent.EXTRA_STREAM, uri);
			shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			startActivity(Intent.createChooser(shareIntent, fileName));
		}
		catch (Exception e)
		{
			Toast.makeText(this, getString(R.string.exportFailed) + ": " + e.getMessage(), Toast.LENGTH_SHORT).show();
		}
	}

	@Override
	protected void onResume()
	{
		super.onResume();
		IntentFilter filter = new IntentFilter(CallScreeningLogDb.ACTION_LOG_UPDATED);
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
			registerReceiver(logUpdateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
		else
			registerReceiver(logUpdateReceiver, filter);
		reloadLogs();
	}

	@Override
	protected void onPause()
	{
		super.onPause();
		try { unregisterReceiver(logUpdateReceiver); }
		catch (IllegalArgumentException ignored) {}
	}

	private void updateTimeoutLabel(int seconds)
	{
		tvFailsafeTimeoutLabel.setText(getString(R.string.failsafeTimeoutLabel) + ": " + seconds + "s");
	}

	private void reloadLogs()
	{
		allEntries.clear();
		allEntries.addAll(CallScreeningLogDb.getInstance(this).getAllLogs(500));
		applyFilters();
	}

	private void applyFilters()
	{
		refreshFilterChipLabels();
		List<LogExplorerFilterHelper.LogListItem> grouped = LogExplorerFilterHelper.buildGroupedItems(
				allEntries, criteria, System.currentTimeMillis());
		adapter.submitItems(grouped);

		int eventCount = 0;
		for (LogExplorerFilterHelper.LogListItem item : grouped)
		{
			if (!item.isHeader) eventCount++;
		}
		tvExplorerCount.setText(eventCount + " / " + allEntries.size() + " events");

		if (grouped.isEmpty())
		{
			rvLogs.setVisibility(View.GONE);
			tvStickyDate.setVisibility(View.GONE);
			emptyView.setVisibility(View.VISIBLE);
			if (criteria.isFiltered() && !allEntries.isEmpty())
			{
				emptyView.bind(R.drawable.ic_ops_search, getString(R.string.opsNoFilterMatchesTitle),
						getString(R.string.opsNoFilterMatchesBody), getString(R.string.opsResetFilters), v -> resetFilters());
			}
			else
			{
				emptyView.bind(R.drawable.ic_ops_terminal, getString(R.string.emptyScreeningLog),
						getString(R.string.opsEmptyRecentBody), null, null);
			}
		}
		else
		{
			emptyView.setVisibility(View.GONE);
			rvLogs.setVisibility(View.VISIBLE);
			tvStickyDate.setVisibility(View.VISIBLE);
			tvStickyDate.setText(grouped.get(0).dateLabel);
		}
	}

	private void updateStickyDate(LinearLayoutManager lm)
	{
		int first = lm.findFirstVisibleItemPosition();
		if (first >= 0 && first < adapter.items.size())
			tvStickyDate.setText(adapter.items.get(first).dateLabel);
	}

	private class LogExplorerAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder>
	{
		private static final int TYPE_HEADER = 0;
		private static final int TYPE_ROW = 1;
		final List<LogExplorerFilterHelper.LogListItem> items = new ArrayList<>();

		void submitItems(final List<LogExplorerFilterHelper.LogListItem> newItems)
		{
			DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new DiffUtil.Callback()
			{
				@Override public int getOldListSize() { return items.size(); }
				@Override public int getNewListSize() { return newItems.size(); }

				@Override
				public boolean areItemsTheSame(int oldPos, int newPos)
				{
					LogExplorerFilterHelper.LogListItem a = items.get(oldPos);
					LogExplorerFilterHelper.LogListItem b = newItems.get(newPos);
					if (a.isHeader != b.isHeader) return false;
					if (a.isHeader) return a.dateLabel.equals(b.dateLabel);
					return a.entry != null && b.entry != null && a.entry.id == b.entry.id;
				}

				@Override
				public boolean areContentsTheSame(int oldPos, int newPos)
				{
					LogExplorerFilterHelper.LogListItem a = items.get(oldPos);
					LogExplorerFilterHelper.LogListItem b = newItems.get(newPos);
					if (a.isHeader)
						return a.dateLabel.equals(b.dateLabel) && a.groupCount == b.groupCount;
					return a.entry != null && b.entry != null
							&& a.entry.outcome.equals(b.entry.outcome)
							&& a.entry.urgency == b.entry.urgency
							&& safeEq(a.entry.intent, b.entry.intent)
							&& safeEq(a.entry.summary, b.entry.summary);
				}
			});
			items.clear();
			items.addAll(newItems);
			diff.dispatchUpdatesTo(this);
		}

		@Override
		public int getItemViewType(int position)
		{
			return items.get(position).isHeader ? TYPE_HEADER : TYPE_ROW;
		}

		@NonNull
		@Override
		public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType)
		{
			LayoutInflater inf = LayoutInflater.from(parent.getContext());
			if (viewType == TYPE_HEADER)
				return new HeaderVH(inf.inflate(R.layout.item_log_date_header, parent, false));
			return new RowVH(inf.inflate(R.layout.item_call_screening_log, parent, false));
		}

		@Override
		public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position)
		{
			LogExplorerFilterHelper.LogListItem item = items.get(position);
			if (holder instanceof HeaderVH)
			{
				HeaderVH vh = (HeaderVH) holder;
				vh.tvTitle.setText(item.dateLabel);
				vh.tvCount.setText(item.groupCount + " events");
				return;
			}

			RowVH vh = (RowVH) holder;
			final CallScreeningLogDb.LogEntry entry = item.entry;
			Context ctx = ActivityCallScreeningLog.this;

			vh.tvCaller.setText(Miscellaneous.maskPhoneForDisplay(entry.callerNumber));
			vh.tvTimestamp.setText(new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(entry.timestamp)));
			vh.tvOutcome.setText(entry.outcome);
			vh.tvIntent.setText(OpsMetricsHelper.normalizeIntentLabel(entry));
			vh.tvUrgency.setText("U" + entry.urgency);
			vh.tvMeta.setText(entry.contactStatus + "  |  Bridge: " + entry.bridgeState + (entry.encrypted ? "  |  AES" : ""));

			String detailDisplay = (entry.summary != null && !entry.summary.isEmpty())
					? entry.summary
					: (entry.details != null && !entry.details.isEmpty() ? entry.details : "-");
			vh.tvDetails.setText(detailDisplay);

			int toneColor;
			int iconRes;
			if (CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED.equals(entry.outcome))
			{
				toneColor = OpsThemeHelper.resolveColor(ctx, R.attr.opsSuccess, 0xFF3FB950);
				iconRes = R.drawable.ic_ops_check;
			}
			else if (CallScreeningLogDb.OUTCOME_FAILED.equals(entry.outcome)
					|| CallScreeningLogDb.OUTCOME_SKIPPED_BRIDGE_OFFLINE.equals(entry.outcome)
					|| CallScreeningLogDb.OUTCOME_REJECTED.equals(entry.outcome))
			{
				toneColor = OpsThemeHelper.resolveColor(ctx, R.attr.opsDanger, 0xFFF85149);
				iconRes = R.drawable.ic_ops_warning;
			}
			else
			{
				toneColor = OpsThemeHelper.resolveColor(ctx, R.attr.opsWarning, 0xFFD29922);
				iconRes = R.drawable.ic_ops_info;
			}
			vh.dotOutcome.setDotColor(toneColor);
			vh.ivOutcomeIcon.setImageResource(iconRes);
			vh.ivOutcomeIcon.setColorFilter(toneColor);
			vh.tvOutcome.setTextColor(toneColor);

			int urgColor = entry.urgency >= 2
					? OpsThemeHelper.resolveColor(ctx, R.attr.opsDanger, 0xFFF85149)
					: OpsThemeHelper.resolveColor(ctx, R.attr.opsTextSecondary, 0xFF8B98A5);
			vh.tvUrgency.setTextColor(urgColor);

			final boolean expanded = expandedIds.contains(entry.id);
			vh.llExpanded.setVisibility(expanded ? View.VISIBLE : View.GONE);
			if (expanded)
			{
				StringBuilder body = new StringBuilder();
				if (entry.summary != null && !entry.summary.isEmpty())
					body.append("Summary: ").append(entry.summary).append('\n');
				if (entry.details != null && !entry.details.isEmpty())
					body.append("Details: ").append(entry.details).append('\n');
				if (entry.transcript != null && !entry.transcript.isEmpty())
					body.append("\nTranscript:\n").append(entry.transcript);
				vh.tvExpandedBody.setText(body.length() > 0 ? body.toString().trim() : getString(R.string.opsNoSummary));
			}

			vh.itemView.setOnClickListener(v -> {
				if (expandedIds.contains(entry.id)) expandedIds.remove(entry.id);
				else expandedIds.add(entry.id);
				notifyItemChanged(vh.getAdapterPosition());
			});

			vh.bOpenDetail.setOnClickListener(v -> {
				Intent detail = new Intent(ctx, ActivitySessionDetail.class);
				detail.putExtra(ActivitySessionDetail.EXTRA_LOG_ID, entry.id);
				startActivity(detail);
			});
		}

		@Override
		public int getItemCount()
		{
			return items.size();
		}
	}

	private static boolean safeEq(String a, String b)
	{
		return (a == null && b == null) || (a != null && a.equals(b));
	}

	private static class HeaderVH extends RecyclerView.ViewHolder
	{
		final TextView tvTitle, tvCount;

		HeaderVH(@NonNull View itemView)
		{
			super(itemView);
			tvTitle = itemView.findViewById(R.id.tvLogDateHeader);
			tvCount = itemView.findViewById(R.id.tvLogDateCount);
		}
	}

	private static class RowVH extends RecyclerView.ViewHolder
	{
		final OpsPulseDotView dotOutcome;
		final ImageView ivOutcomeIcon;
		final TextView tvCaller, tvTimestamp, tvOutcome, tvIntent, tvUrgency, tvMeta, tvDetails, tvExpandedBody;
		final LinearLayout llExpanded;
		final Button bOpenDetail;

		RowVH(@NonNull View itemView)
		{
			super(itemView);
			dotOutcome = itemView.findViewById(R.id.dotLogOutcome);
			ivOutcomeIcon = itemView.findViewById(R.id.ivLogOutcomeIcon);
			tvCaller = itemView.findViewById(R.id.tvLogCaller);
			tvTimestamp = itemView.findViewById(R.id.tvLogTimestampShort);
			tvOutcome = itemView.findViewById(R.id.tvLogOutcome);
			tvIntent = itemView.findViewById(R.id.tvLogIntentChip);
			tvUrgency = itemView.findViewById(R.id.tvLogUrgencyBadge);
			tvMeta = itemView.findViewById(R.id.tvLogMeta);
			tvDetails = itemView.findViewById(R.id.tvLogDetails);
			tvExpandedBody = itemView.findViewById(R.id.tvLogExpandedBody);
			llExpanded = itemView.findViewById(R.id.llLogExpandedSection);
			bOpenDetail = itemView.findViewById(R.id.bLogOpenDetail);
		}
	}
}
