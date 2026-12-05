// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.jens.automation2.ui.OpsEmptyStateView;
import com.jens.automation2.ui.OpsStatusChipView;
import com.jens.automation2.ui.OpsThemeHelper;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Detailed screening session telemetry view: timeline events, caller vs AI transcript bubbles,
 * intent/urgency metadata, and quick actions (Call back, VIP, Block, Reply SMS, Copy, Share).
 */
public class ActivitySessionDetail extends AppCompatActivity
{
	public static final String EXTRA_LOG_ID = "extra_log_id";

	private CallScreeningLogDb.LogEntry entry;

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		AutomationApplication.applyFlagSecureIfEnabled(this);
		Settings.readFromPersistentStorage(this);
		Miscellaneous.setDisplayLanguage(this);
		OpsThemeHelper.applyTheme(this);
		setContentView(R.layout.activity_session_detail);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		long logId = getIntent().getLongExtra(EXTRA_LOG_ID, -1L);
		entry = CallScreeningLogDb.getInstance(this).getLogById(logId);
		if (entry == null)
		{
			Toast.makeText(this, R.string.emptyScreeningLog, Toast.LENGTH_SHORT).show();
			finish();
			return;
		}

		ImageButton bBack = findViewById(R.id.bSessionBack);
		if (bBack != null) bBack.setOnClickListener(v -> finish());

		OpsStatusChipView chipOutcome = findViewById(R.id.chipDetailOutcome);
		OpsStatusChipView chipIntent = findViewById(R.id.chipDetailIntent);
		TextView tvUrgency = findViewById(R.id.tvDetailUrgency);
		TextView tvCaller = findViewById(R.id.tvDetailCaller);
		TextView tvMeta = findViewById(R.id.tvDetailMeta);
		TextView tvSummary = findViewById(R.id.tvDetailSummary);
		LinearLayout llTimeline = findViewById(R.id.llDetailTimeline);
		LinearLayout llBubbles = findViewById(R.id.llDetailTranscriptBubbles);
		OpsEmptyStateView emptyTranscript = findViewById(R.id.emptyDetailTranscript);

		chipOutcome.setStatus(shortOutcome(entry.outcome), toneForOutcome(entry.outcome), iconForOutcome(entry.outcome), false);
		String intentLabel = OpsMetricsHelper.normalizeIntentLabel(entry);
		chipIntent.setStatus(intentLabel, toneForIntent(intentLabel), R.drawable.ic_ops_terminal, false);

		tvUrgency.setText("U" + entry.urgency);
		int urgColor = entry.urgency >= 2
				? OpsThemeHelper.resolveColor(this, R.attr.opsDanger, 0xFFF85149)
				: (entry.urgency == 1
					? OpsThemeHelper.resolveColor(this, R.attr.opsWarning, 0xFFD29922)
					: OpsThemeHelper.resolveColor(this, R.attr.opsTextSecondary, 0xFF8B98A5));
		tvUrgency.setTextColor(urgColor);

		tvCaller.setText(Miscellaneous.maskPhoneForDisplay(entry.callerNumber));
		tvMeta.setText(entry.getFormattedTimestamp()
				+ "  |  " + (entry.contactStatus != null ? entry.contactStatus : "Unknown")
				+ "  |  Bridge: " + (entry.bridgeState != null ? entry.bridgeState : "Unknown")
				+ (entry.encrypted ? "  |  AES-256-GCM" : ""));

		String summaryText = (entry.summary != null && !entry.summary.trim().isEmpty())
				? entry.summary.trim()
				: ((entry.details != null && !entry.details.trim().isEmpty()) ? entry.details.trim() : getString(R.string.opsNoSummary));
		tvSummary.setText(summaryText);

		populateTimeline(llTimeline);
		populateTranscriptBubbles(llBubbles, emptyTranscript);
		setupActions();
	}

	private void populateTimeline(LinearLayout container)
	{
		if (container == null) return;
		container.removeAllViews();
		String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(entry.timestamp));
		addTimelineRow(container, ts, "INCOMING", "Contact: " + (entry.contactStatus != null ? entry.contactStatus : "Unknown"));
		addTimelineRow(container, ts, "BRIDGE", "State: " + (entry.bridgeState != null ? entry.bridgeState : "Unknown"));
		addTimelineRow(container, ts, "DECISION", entry.outcome + (entry.details != null && !entry.details.isEmpty() ? (" — " + entry.details) : ""));
	}

	private void addTimelineRow(LinearLayout container, String ts, String tag, String msg)
	{
		LinearLayout row = new LinearLayout(this);
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setPadding(0, OpsThemeHelper.dp(this, 4), 0, OpsThemeHelper.dp(this, 4));

		TextView tvTs = new TextView(this);
		tvTs.setTypeface(Typeface.MONOSPACE);
		tvTs.setTextSize(12f);
		tvTs.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsTextSecondary, 0xFF8B98A5));
		tvTs.setText(ts + "  ");
		row.addView(tvTs);

		TextView tvTag = new TextView(this);
		tvTag.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
		tvTag.setTextSize(12f);
		tvTag.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsAccent, 0xFF22D3EE));
		tvTag.setText("[" + tag + "] ");
		row.addView(tvTag);

		TextView tvMsg = new TextView(this);
		tvMsg.setTextSize(13f);
		tvMsg.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsTextPrimary, 0xFFE6EDF3));
		tvMsg.setText(msg);
		tvMsg.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
		row.addView(tvMsg);

		container.addView(row);
	}

	private void populateTranscriptBubbles(LinearLayout container, OpsEmptyStateView emptyView)
	{
		if (container == null) return;
		container.removeAllViews();
		String raw = entry.transcript != null ? entry.transcript.trim() : "";
		if (raw.isEmpty())
		{
			if (emptyView != null)
			{
				emptyView.setVisibility(View.VISIBLE);
				emptyView.bind(R.drawable.ic_ops_terminal, getString(R.string.opsNoTranscriptTitle), getString(R.string.opsNoTranscriptBody), null, null);
			}
			return;
		}
		if (emptyView != null)
			emptyView.setVisibility(View.GONE);

		String baseTs = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(entry.timestamp));
		for (String line : raw.split("\\r?\\n"))
		{
			String trimmed = line.trim();
			if (trimmed.isEmpty()) continue;

			boolean isAi = trimmed.toLowerCase(Locale.US).startsWith("ai:")
					|| trimmed.toLowerCase(Locale.US).startsWith("[ai]")
					|| trimmed.toLowerCase(Locale.US).startsWith("assistant:");

			LinearLayout wrapper = new LinearLayout(this);
			wrapper.setOrientation(LinearLayout.VERTICAL);
			wrapper.setGravity(isAi ? Gravity.END : Gravity.START);
			LinearLayout.LayoutParams wrapLp = new LinearLayout.LayoutParams(
					LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
			wrapLp.bottomMargin = OpsThemeHelper.dp(this, 8);
			wrapper.setLayoutParams(wrapLp);

			LinearLayout bubble = new LinearLayout(this);
			bubble.setOrientation(LinearLayout.VERTICAL);
			bubble.setBackgroundResource(isAi ? R.drawable.bg_ops_card : R.drawable.bg_ops_surface_raised);
			int pad = OpsThemeHelper.dp(this, 10);
			bubble.setPadding(pad, pad, pad, pad);

			TextView tvSpeaker = new TextView(this);
			tvSpeaker.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
			tvSpeaker.setTextSize(11f);
			tvSpeaker.setTextColor(isAi
					? OpsThemeHelper.resolveColor(this, R.attr.opsAccent, 0xFF22D3EE)
					: OpsThemeHelper.resolveColor(this, R.attr.opsWarning, 0xFFD29922));
			tvSpeaker.setText((isAi ? "AI" : "CALLER") + " • " + baseTs);
			bubble.addView(tvSpeaker);

			TextView tvText = new TextView(this);
			tvText.setTextSize(14f);
			tvText.setTextColor(OpsThemeHelper.resolveColor(this, R.attr.opsTextPrimary, 0xFFE6EDF3));
			tvText.setText(trimmed);
			bubble.addView(tvText);

			LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
					LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
			bubble.setLayoutParams(bLp);
			wrapper.addView(bubble);
			container.addView(wrapper);
		}
	}

	private void setupActions()
	{
		String number = Miscellaneous.sanitizePhoneNumber(entry.callerNumber);
		Button bCall = findViewById(R.id.bDetailCallBack);
		Button bVip = findViewById(R.id.bDetailAddVip);
		Button bBlock = findViewById(R.id.bDetailBlock);
		Button bSms = findViewById(R.id.bDetailReplySms);
		Button bCopy = findViewById(R.id.bDetailCopy);
		Button bShare = findViewById(R.id.bDetailShare);

		if (bCall != null)
		{
			bCall.setOnClickListener(v -> {
				if (number.isEmpty()) return;
				startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))));
			});
		}

		if (bVip != null)
		{
			bVip.setOnClickListener(v -> {
				if (number.isEmpty()) return;
				CallScreeningConfigStore.addNumberToAllowlist(this, number);
				Toast.makeText(this, getString(R.string.vipAddedToast, number), Toast.LENGTH_SHORT).show();
			});
		}

		if (bBlock != null)
		{
			bBlock.setOnClickListener(v -> {
				if (number.isEmpty()) return;
				CallScreeningConfigStore.addNumberToBlocklist(this, number);
				Toast.makeText(this, getString(R.string.blockedAddedToast, number), Toast.LENGTH_SHORT).show();
			});
		}

		if (bSms != null)
		{
			if (!ActivityPermissions.isPermissionDeclaredInManifest(this, Manifest.permission.SEND_SMS))
			{
				bSms.setVisibility(View.GONE);
			}
			else
			{
				bSms.setOnClickListener(v -> {
					if (number.isEmpty()) return;
					startActivity(new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))));
				});
			}
		}

		String formatted = "Caller: " + Miscellaneous.maskPhoneForDisplay(entry.callerNumber) + "\nTime: " + entry.getFormattedTimestamp()
				+ "\nOutcome: " + entry.outcome + "\nIntent: " + OpsMetricsHelper.normalizeIntentLabel(entry)
				+ " (U" + entry.urgency + ")\nSummary: " + (entry.summary != null ? entry.summary : "")
				+ (entry.transcript != null && !entry.transcript.isEmpty() ? "\n\nTranscript:\n" + entry.transcript : "");

		if (bCopy != null)
		{
			bCopy.setOnClickListener(v -> {
				ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
				if (cm != null)
				{
					cm.setPrimaryClip(ClipData.newPlainText("Call Screening Summary", formatted));
					Toast.makeText(this, R.string.opsCopiedToast, Toast.LENGTH_SHORT).show();
				}
			});
		}

		if (bShare != null)
		{
			bShare.setOnClickListener(v -> {
				Intent share = new Intent(Intent.ACTION_SEND);
				share.setType("text/plain");
				share.putExtra(Intent.EXTRA_TEXT, formatted);
				startActivity(Intent.createChooser(share, getString(R.string.opsShare)));
			});
		}
	}

	private static String shortOutcome(String outcome)
	{
		if (CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED.equals(outcome)) return "SCREENED";
		if (CallScreeningLogDb.OUTCOME_REJECTED.equals(outcome)) return "REJECTED";
		if (CallScreeningLogDb.OUTCOME_FAILED.equals(outcome) || CallScreeningLogDb.OUTCOME_SKIPPED_BRIDGE_OFFLINE.equals(outcome)) return "OFFLINE";
		if (CallScreeningLogDb.OUTCOME_RING_THROUGH.equals(outcome)) return "RING";
		return "SKIPPED";
	}

	private static OpsStatusChipView.Tone toneForOutcome(String outcome)
	{
		if (CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED.equals(outcome)) return OpsStatusChipView.Tone.SUCCESS;
		if (CallScreeningLogDb.OUTCOME_REJECTED.equals(outcome) || CallScreeningLogDb.OUTCOME_FAILED.equals(outcome)
				|| CallScreeningLogDb.OUTCOME_SKIPPED_BRIDGE_OFFLINE.equals(outcome)) return OpsStatusChipView.Tone.DANGER;
		if (CallScreeningLogDb.OUTCOME_RING_THROUGH.equals(outcome)) return OpsStatusChipView.Tone.INFO;
		return OpsStatusChipView.Tone.WARNING;
	}

	private static int iconForOutcome(String outcome)
	{
		if (CallScreeningLogDb.OUTCOME_ANSWERED_SCREENED.equals(outcome)) return R.drawable.ic_ops_check;
		if (CallScreeningLogDb.OUTCOME_REJECTED.equals(outcome) || CallScreeningLogDb.OUTCOME_FAILED.equals(outcome)) return R.drawable.ic_ops_warning;
		return R.drawable.ic_ops_info;
	}

	private static OpsStatusChipView.Tone toneForIntent(String intent)
	{
		if ("SPAM".equals(intent)) return OpsStatusChipView.Tone.DANGER;
		if ("URGENT".equals(intent)) return OpsStatusChipView.Tone.WARNING;
		if ("DELIVERY".equals(intent) || "OTP".equals(intent)) return OpsStatusChipView.Tone.INFO;
		if ("PERSONAL".equals(intent)) return OpsStatusChipView.Tone.SUCCESS;
		return OpsStatusChipView.Tone.NEUTRAL;
	}
}
