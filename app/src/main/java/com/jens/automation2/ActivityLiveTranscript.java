// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.jens.automation2.ui.OpsStatusChipView;

import java.util.Locale;
import java.util.concurrent.Executors;

/**
 * Live AI Call Transcript terminal stream polling GET /v2/sessions/{id} every 1.5s while active,
 * showing connection state, speaking turn indicator, live duration timer, auto-scroll toggle,
 * and big Take Over (handoff) / End Call controls. Protected by FLAG_SECURE when enabled.
 */
public class ActivityLiveTranscript extends Activity
{
	public static final String EXTRA_SESSION_ID = "extra_session_id";
	public static final String EXTRA_CALLER = "extra_caller";
	private static final long POLL_INTERVAL_MS = 1500L;

	private TextView tvLiveSessionMeta, tvLiveTranscriptBody, tvLiveDurationTimer;
	private OpsStatusChipView chipLiveConnectionState, chipSpeakingIndicator;
	private CheckBox cbLiveAutoScroll;
	private ScrollView svLiveTranscript;
	private Button bTakeOverCall, bEndLiveCall;

	private String sessionId;
	private String callerNumber;
	private boolean polling = true;
	private long sessionStartMs = System.currentTimeMillis();

	private final Handler mainHandler = new Handler(Looper.getMainLooper());
	private final Runnable pollRunnable = new Runnable()
	{
		@Override
		public void run()
		{
			if (!polling) return;
			pollOnceAsync();
		}
	};

	private final Runnable timerRunnable = new Runnable()
	{
		@Override
		public void run()
		{
			if (!polling) return;
			long elapsedSec = Math.max(0L, (System.currentTimeMillis() - sessionStartMs) / 1000L);
			tvLiveDurationTimer.setText(String.format(Locale.US, "%02d:%02d", elapsedSec / 60L, elapsedSec % 60L));
			mainHandler.postDelayed(this, 1000L);
		}
	};

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		AutomationApplication.applyFlagSecureIfEnabled(this);
		Settings.readFromPersistentStorage(this);
		Miscellaneous.setDisplayLanguage(this);
		Miscellaneous.setUiTheme(this);
		setContentView(R.layout.activity_live_transcript);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		tvLiveSessionMeta = findViewById(R.id.tvLiveSessionMeta);
		tvLiveTranscriptBody = findViewById(R.id.tvLiveTranscriptBody);
		tvLiveDurationTimer = findViewById(R.id.tvLiveDurationTimer);
		chipLiveConnectionState = findViewById(R.id.chipLiveConnectionState);
		chipSpeakingIndicator = findViewById(R.id.chipSpeakingIndicator);
		cbLiveAutoScroll = findViewById(R.id.cbLiveAutoScroll);
		svLiveTranscript = findViewById(R.id.svLiveTranscript);
		bTakeOverCall = findViewById(R.id.bTakeOverCall);
		bEndLiveCall = findViewById(R.id.bEndLiveCall);

		sessionId = getIntent().getStringExtra(EXTRA_SESSION_ID);
		if (sessionId == null || sessionId.isEmpty())
			sessionId = BridgeSessionManager.getActiveSessionId();
		callerNumber = getIntent().getStringExtra(EXTRA_CALLER);
		if (callerNumber == null || callerNumber.isEmpty())
			callerNumber = BridgeSessionManager.getActiveCallerNumber();

		tvLiveSessionMeta.setText(getString(
				R.string.liveSessionHeader,
				Miscellaneous.maskPhoneForDisplay(callerNumber),
				sessionId != null ? sessionId : "none"
		));

		bTakeOverCall.setOnClickListener(v -> {
			polling = false;
			BridgeSessionManager.handoffActiveSession(ActivityLiveTranscript.this, sessionId);
			Toast.makeText(ActivityLiveTranscript.this, R.string.handoffActivatedToast, Toast.LENGTH_SHORT).show();
			finish();
		});

		bEndLiveCall.setOnClickListener(v -> {
			polling = false;
			BridgeSessionManager.endActiveSession(ActivityLiveTranscript.this, sessionId);
			Toast.makeText(ActivityLiveTranscript.this, R.string.callEndedToast, Toast.LENGTH_SHORT).show();
			finish();
		});

		if (sessionId == null || sessionId.isEmpty())
		{
			polling = false;
			tvLiveTranscriptBody.setText(R.string.noActiveScreeningSession);
			chipLiveConnectionState.setStatus("IDLE", OpsStatusChipView.Tone.NEUTRAL, R.drawable.ic_ops_info, false);
			chipSpeakingIndicator.setStatus(getString(R.string.opsListeningTurn), OpsStatusChipView.Tone.NEUTRAL);
		}
		else
		{
			chipLiveConnectionState.setStatus("LIVE", OpsStatusChipView.Tone.SUCCESS, R.drawable.ic_ops_terminal, true);
			chipSpeakingIndicator.setStatus(getString(R.string.opsAiSpeaking), OpsStatusChipView.Tone.INFO, R.drawable.ic_ops_play, true);
			mainHandler.post(timerRunnable);
			pollOnceAsync();
		}
	}

	private void pollOnceAsync()
	{
		final String sid = sessionId;
		Executors.newSingleThreadExecutor().execute(() -> {
			final BridgeSessionManager.SessionSnapshot snap = BridgeSessionManager.pollSessionOnce(ActivityLiveTranscript.this, sid);
			runOnUiThread(() -> {
				if (snap.ok)
				{
					tvLiveSessionMeta.setText("Caller: " + Miscellaneous.maskPhoneForDisplay(callerNumber)
							+ "  |  State: " + snap.state
							+ "  |  Intent: " + snap.intent
							+ "  |  U" + snap.urgency);

					String display = !snap.formattedTranscript.isEmpty()
							? snap.formattedTranscript
							: snap.summary;
					if (!display.isEmpty())
					{
						tvLiveTranscriptBody.setText(display);
						updateSpeakingIndicator(display);
						if (cbLiveAutoScroll != null && cbLiveAutoScroll.isChecked() && svLiveTranscript != null)
							svLiveTranscript.post(() -> svLiveTranscript.fullScroll(View.FOCUS_DOWN));
					}

					if ("done".equalsIgnoreCase(snap.state) || "failed".equalsIgnoreCase(snap.state))
					{
						polling = false;
						chipLiveConnectionState.setStatus(snap.state.toUpperCase(Locale.US),
								"done".equalsIgnoreCase(snap.state) ? OpsStatusChipView.Tone.INFO : OpsStatusChipView.Tone.DANGER,
								R.drawable.ic_ops_check, false);
					}
					else
					{
						chipLiveConnectionState.setStatus("LIVE", OpsStatusChipView.Tone.SUCCESS, R.drawable.ic_ops_terminal, true);
					}
				}
				else
				{
					chipLiveConnectionState.setStatus("OFFLINE", OpsStatusChipView.Tone.DANGER, R.drawable.ic_ops_error, false);
				}

				if (polling)
					mainHandler.postDelayed(pollRunnable, POLL_INTERVAL_MS);
			});
		});
	}

	private void updateSpeakingIndicator(String transcript)
	{
		if (chipSpeakingIndicator == null || transcript == null) return;
		String[] lines = transcript.trim().split("\\r?\\n");
		if (lines.length == 0) return;
		String last = lines[lines.length - 1].toLowerCase(Locale.US);
		if (last.startsWith("ai:") || last.startsWith("[ai]") || last.contains("assistant"))
		{
			chipSpeakingIndicator.setStatus(getString(R.string.opsAiSpeaking), OpsStatusChipView.Tone.INFO, R.drawable.ic_ops_play, polling);
		}
		else if (last.startsWith("caller:") || last.startsWith("[caller]"))
		{
			chipSpeakingIndicator.setStatus(getString(R.string.opsCallerSpeaking), OpsStatusChipView.Tone.WARNING, R.drawable.ic_ops_phone, polling);
		}
		else
		{
			chipSpeakingIndicator.setStatus(getString(R.string.opsListeningTurn), OpsStatusChipView.Tone.NEUTRAL, R.drawable.ic_ops_info, polling);
		}
	}

	@Override
	protected void onDestroy()
	{
		super.onDestroy();
		polling = false;
		mainHandler.removeCallbacks(pollRunnable);
		mainHandler.removeCallbacks(timerRunnable);
	}
}
