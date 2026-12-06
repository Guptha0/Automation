/*
 * Modifications Copyright (C) 2026 C V PRAJWAL GUPTHA
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 */
package com.jens.automation2;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.jens.automation2.receivers.CalendarReceiver;
import com.jens.automation2.receivers.PhoneStatusListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic multi-action execution framework replacing AsyncTask loops.
 * Enforces:
 * - Background Scheduled/Cached execution off the main thread
 * - Single-concurrent call-screening mutex
 * - Cancellable waits/delays (woken immediately by CALL_STATE_IDLE or Panic/Lockdown)
 * - Per-action timeouts, FailurePolicy (CONTINUE, STOP, RUN_CLEANUP), and guaranteed finally cleanup steps
 * - Safe single-pass placeholder substitution (data-only, no recursive expansion)
 * - Hard resource caps (max 50 actions, max 10 min total runtime, max 64 KB HTTP)
 * - Encrypted execution trace logging into CallScreeningLogDb v4
 */
public final class ActionSequencer
{
	public static final int MAX_ACTIONS_PER_SEQUENCE = 50;
	public static final long MAX_TOTAL_RUNTIME_MS = 10L * 60L * 1000L; // 10 minutes
	public static final int MAX_HTTP_RESPONSE_BYTES = 64 * 1024;
	public static final int MAX_PLACEHOLDER_LEN = 512;

	private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile(
			"\\{(caller|caller_name|time|date|rule_name|intent|urgency|summary|outcome)\\}");

	public enum FailurePolicy
	{
		CONTINUE,
		STOP,
		RUN_CLEANUP;

		public static FailurePolicy fromString(String raw)
		{
			if (raw != null)
			{
				for (FailurePolicy p : values())
				{
					if (p.name().equalsIgnoreCase(raw.trim()))
						return p;
				}
			}
			return CONTINUE;
		}
	}

	public static final class ExecutionContext
	{
		public String ruleName = "";
		public String callerNumber = "";
		public String callerName = "";
		public String intent = "";
		public int urgency = 0;
		public String summary = "";
		public String outcome = "";
		public boolean toggleAction = false;
		public boolean isCallScreeningRule = false;
		public boolean dryRun = false;
		public long logId = 0L;
		public long maxRuntimeMs = MAX_TOTAL_RUNTIME_MS;
		public int maxActions = MAX_ACTIONS_PER_SEQUENCE;
		public long timestampMs = System.currentTimeMillis();
	}

	public interface StepExecutor
	{
		/**
		 * Executes a single action step under the active sequence handle.
		 * Returning false signals a branch condition stop (remaining main actions stop; cleanup still runs).
		 */
		boolean execute(Action action, ExecutionContext ctx, SequenceHandle handle) throws Exception;
	}

	public static final class StepTrace
	{
		public final int index;
		public final String actionType;
		public final String status;
		public final long durationMs;
		public final String summary;
		public final boolean cleanup;

		public StepTrace(int index, String actionType, String status, long durationMs, String summary, boolean cleanup)
		{
			this.index = index;
			this.actionType = actionType;
			this.status = status;
			this.durationMs = durationMs;
			this.summary = summary;
			this.cleanup = cleanup;
		}
	}

	public static final class SequenceResult
	{
		public boolean completed = false;
		public boolean cancelled = false;
		public boolean abortedOnFailure = false;
		public boolean skippedByMutex = false;
		public String cancelReason = "";
		public long totalDurationMs = 0L;
		public final List<StepTrace> traces = new ArrayList<>();
	}

	public static final class SequenceHandle
	{
		public final String sequenceId = UUID.randomUUID().toString();
		public final boolean isCallScreeningSequence;
		private final Object cancelMonitor = new Object();
		private volatile boolean cancelled = false;
		private volatile String cancelReason = "";
		private volatile Thread runnerThread;

		SequenceHandle(boolean isCallScreeningSequence)
		{
			this.isCallScreeningSequence = isCallScreeningSequence;
		}

		public void cancel(String reason)
		{
			synchronized (cancelMonitor)
			{
				this.cancelled = true;
				this.cancelReason = reason != null ? reason : "Cancelled";
				cancelMonitor.notifyAll();
			}
			Thread t = this.runnerThread;
			if (t != null)
				t.interrupt();
		}

		public boolean isCancelled()
		{
			return cancelled;
		}

		public String getCancelReason()
		{
			return cancelReason;
		}

		/**
		 * Cancellable wait helper used by Wait/Delay actions and tests. Returns true if full duration elapsed, false if cancelled.
		 */
		public boolean awaitMillis(long durationMs)
		{
			if (durationMs <= 0L)
				return !cancelled;
			long deadline = System.currentTimeMillis() + durationMs;
			synchronized (cancelMonitor)
			{
				while (!cancelled)
				{
					long remaining = deadline - System.currentTimeMillis();
					if (remaining <= 0L)
						return true;
					try
					{
						cancelMonitor.wait(Math.min(remaining, 250L));
					}
					catch (InterruptedException e)
					{
						Thread.currentThread().interrupt();
						return !cancelled;
					}
				}
			}
			return false;
		}
	}

	private static final AtomicInteger THREAD_SEQ = new AtomicInteger(1);
	private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(new ThreadFactory()
	{
		@Override
		public Thread newThread(@NonNull Runnable r)
		{
			Thread t = new Thread(r, "ActionSequencer-" + THREAD_SEQ.getAndIncrement());
			t.setDaemon(true);
			return t;
		}
	});

	private static final ConcurrentHashMap<String, SequenceHandle> ACTIVE_SEQUENCES = new ConcurrentHashMap<>();
	private static final AtomicBoolean CALL_SCREENING_MUTEX = new AtomicBoolean(false);
	private static final ThreadLocal<SequenceHandle> CURRENT_HANDLE = new ThreadLocal<>();
	private static final ThreadLocal<ExecutionContext> CURRENT_CONTEXT = new ThreadLocal<>();

	private ActionSequencer() {}

	@Nullable
	public static SequenceHandle currentHandle()
	{
		return CURRENT_HANDLE.get();
	}

	@Nullable
	public static ExecutionContext currentExecutionContext()
	{
		return CURRENT_CONTEXT.get();
	}

	/**
	 * Cancellable wait honoring the currently executing sequence handle when invoked inside an Action.
	 */
	public static boolean awaitInCurrentSequence(long ms)
	{
		SequenceHandle handle = CURRENT_HANDLE.get();
		if (handle != null)
			return handle.awaitMillis(ms);
		try
		{
			Thread.sleep(Math.max(0L, ms));
			return true;
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			return false;
		}
	}

	public static int cancelActiveCallSequences(String reason)
	{
		int count = 0;
		for (Map.Entry<String, SequenceHandle> entry : ACTIVE_SEQUENCES.entrySet())
		{
			SequenceHandle h = entry.getValue();
			if (h != null && h.isCallScreeningSequence && !h.isCancelled())
			{
				h.cancel(reason != null ? reason : "CALL_STATE_IDLE");
				count++;
			}
		}
		return count;
	}

	public static int cancelAllSequences(String reason)
	{
		int count = 0;
		for (SequenceHandle h : ACTIVE_SEQUENCES.values())
		{
			if (h != null && !h.isCancelled())
			{
				h.cancel(reason != null ? reason : "CANCEL_ALL");
				count++;
			}
		}
		return count;
	}

	public static int getActiveSequenceCount()
	{
		return ACTIVE_SEQUENCES.size();
	}

	/**
	 * Safely substitutes supported `{placeholder}` variables using literal bounded values.
	 * Single-pass replacement ensures data containing `{...}` is never recursively expanded.
	 */
	@NonNull
	public static String substitutePlaceholders(@Nullable String template, @Nullable ExecutionContext ctx)
	{
		if (template == null || template.isEmpty() || ctx == null || template.indexOf('{') < 0)
			return template != null ? template : "";

		Date tsDate = new Date(ctx.timestampMs > 0 ? ctx.timestampMs : System.currentTimeMillis());
		String timeStr = new SimpleDateFormat("HH:mm:ss", Locale.US).format(tsDate);
		String dateStr = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(tsDate);

		Matcher m = PLACEHOLDER_PATTERN.matcher(template);
		StringBuffer sb = new StringBuffer(template.length());
		while (m.find())
		{
			String key = m.group(1);
			String val = "";
			if ("caller".equals(key)) val = boundLiteral(ctx.callerNumber);
			else if ("caller_name".equals(key)) val = boundLiteral(ctx.callerName);
			else if ("time".equals(key)) val = timeStr;
			else if ("date".equals(key)) val = dateStr;
			else if ("rule_name".equals(key)) val = boundLiteral(ctx.ruleName);
			else if ("intent".equals(key)) val = boundLiteral(ctx.intent);
			else if ("urgency".equals(key)) val = String.valueOf(ctx.urgency);
			else if ("summary".equals(key)) val = boundLiteral(ctx.summary);
			else if ("outcome".equals(key)) val = boundLiteral(ctx.outcome);
			m.appendReplacement(sb, Matcher.quoteReplacement(val));
		}
		m.appendTail(sb);
		return sb.toString();
	}

	private static String boundLiteral(String raw)
	{
		if (raw == null)
			return "";
		String clean = raw.replace('\r', ' ').replace('\n', ' ');
		if (clean.length() > MAX_PLACEHOLDER_LEN)
			return clean.substring(0, MAX_PLACEHOLDER_LEN);
		return clean;
	}

	public static ExecutionContext buildRuleContext(@Nullable Context context, @NonNull Rule rule, boolean toggleAction)
	{
		ExecutionContext ctx = new ExecutionContext();
		ctx.ruleName = rule.getName() != null ? rule.getName() : "";
		ctx.toggleAction = toggleAction;
		ctx.callerNumber = Miscellaneous.sanitizePhoneNumber(PhoneStatusListener.getLastPhoneNumber());
		ctx.isCallScreeningRule = isCallRelatedRule(rule);
		if (context != null)
		{
			try
			{
				BridgeSessionManager.SessionSnapshot snap = BridgeSessionManager.getLatestSnapshot();
				if (snap != null)
				{
					ctx.intent = snap.intent != null ? snap.intent : "";
					ctx.urgency = snap.urgency;
					ctx.summary = snap.summary != null ? snap.summary : "";
					ctx.outcome = snap.state != null ? snap.state : "";
				}
			}
			catch (Throwable ignored) {}
		}
		return ctx;
	}

	public static boolean isCallRelatedRule(@Nullable Rule rule)
	{
		if (rule == null)
			return false;
		if (rule.getTriggerSet() != null)
		{
			for (Trigger t : rule.getTriggerSet())
			{
				if (t != null && t.getTriggerType() == Trigger.Trigger_Enum.phoneCall)
					return true;
			}
		}
		if (rule.getActionSet() != null)
		{
			for (Action a : rule.getActionSet())
			{
				if (a != null && (a.getAction() == Action.Action_Enum.answerPhoneCall
						|| a.getAction() == Action.Action_Enum.stopPhoneCall
						|| a.getAction() == Action.Action_Enum.setSpeakerphone
						|| a.getAction() == Action.Action_Enum.localBridge))
					return true;
			}
		}
		return false;
	}

	/**
	 * Executes an entire Rule asynchronously on ActionSequencer's managed pool, preserving
	 * getsGreenLight/CalendarEvent/run-history semantics.
	 */
	public static SequenceHandle activateRuleAsync(
			@NonNull final Rule rule,
			@NonNull final AutomationService automationService,
			final boolean force)
	{
		final boolean callRule = isCallRelatedRule(rule);
		final SequenceHandle handle = new SequenceHandle(callRule);
		ACTIVE_SEQUENCES.put(handle.sequenceId, handle);

		EXECUTOR.execute(new Runnable()
		{
			@Override
			public void run()
			{
				boolean activated = false;
				try
				{
					if (!force && !rule.getsGreenLight(automationService))
					{
						return;
					}
					if (!SensitiveActionGate.verifyRuleIntegrityForExecution(automationService, rule))
					{
						return;
					}
					if (LockdownManager.isLockdownActive(automationService) && SensitiveActionGate.containsSensitiveAction(rule))
					{
						SecurityEventStore.log(automationService, SecurityEventStore.Severity.WARN,
								"LOCKDOWN_BLOCKED_RULE",
								"Blocked sensitive rule '" + rule.getName() + "' during Security Lockdown.");
						return;
					}
					if (Looper.myLooper() == null)
						Looper.prepare();

					rule.setLastExecution(Calendar.getInstance());
					boolean doToggle = rule.isRuleToggle() && rule.isActuallyToggable();

					if (rule.hasTriggerOfType(Trigger.Trigger_Enum.calendarEvent))
					{
						for (CalendarReceiver.CalendarEvent event : CalendarReceiver.getApplyingCalendarEvents(rule))
						{
							if (!CalendarReceiver.hasEventBeenUsedInRule(rule, event))
							{
								CalendarReceiver.addUsedPair(new CalendarReceiver.RuleEventPair(rule, event));
								break;
							}
						}
					}

					ExecutionContext execCtx = buildRuleContext(automationService, rule, doToggle);
					runSequenceSync(automationService, rule.getActionSet(), execCtx, handle, defaultExecutor(automationService));

					Rule.recordExecutedRuleInHistory(rule);
					activated = true;
				}
				catch (Exception e)
				{
					try { Miscellaneous.logEvent("e", "ActionSequencer", "Rule activation error: " + e.getMessage(), 1); }
					catch (Throwable ignored) {}
				}
				finally
				{
					ACTIVE_SEQUENCES.remove(handle.sequenceId);
					if (activated)
					{
						new Handler(Looper.getMainLooper()).post(new Runnable()
						{
							@Override
							public void run()
							{
								AutomationService.updateNotification();
								ActivityMainScreen.updateMainScreen();
							}
						});
					}
				}
			}
		});
		return handle;
	}

	@NonNull
	public static StepExecutor defaultExecutor(@Nullable final Context androidContext)
	{
		return new StepExecutor()
		{
			@Override
			public boolean execute(Action action, ExecutionContext ctx, SequenceHandle handle)
			{
				if (ctx.dryRun)
					return true;
				if (action.getAction() == Action.Action_Enum.waitBeforeNextAction)
				{
					long waitMs = 0L;
					try
					{
						if (action.getParameter2() != null && !action.getParameter2().trim().isEmpty())
							waitMs = Long.parseLong(action.getParameter2().trim());
					}
					catch (NumberFormatException ignored) {}
					long capped = Math.min(Math.max(0L, waitMs), MAX_TOTAL_RUNTIME_MS);
					return handle.awaitMillis(capped);
				}
				return action.runWithResult(androidContext, ctx.toggleAction);
			}
		};
	}

	/**
	 * Synchronous sequence runner designed for background worker threads and direct JUnit testing.
	 */
	@NonNull
	public static SequenceResult runSequenceSync(
			@Nullable Context androidContext,
			@Nullable List<Action> rawActions,
			@Nullable ExecutionContext inputCtx,
			@Nullable SequenceHandle externalHandle,
			@Nullable StepExecutor executor)
	{
		ExecutionContext ctx = inputCtx != null ? inputCtx : new ExecutionContext();
		SequenceHandle handle = externalHandle != null ? externalHandle : new SequenceHandle(ctx.isCallScreeningRule);
		StepExecutor stepExec = executor != null ? executor : defaultExecutor(androidContext);
		SequenceResult result = new SequenceResult();

		boolean registeredHere = false;
		if (!ACTIVE_SEQUENCES.containsKey(handle.sequenceId))
		{
			ACTIVE_SEQUENCES.put(handle.sequenceId, handle);
			registeredHere = true;
		}

		boolean acquiredMutex = false;
		if (ctx.isCallScreeningRule)
		{
			acquiredMutex = CALL_SCREENING_MUTEX.compareAndSet(false, true);
			if (!acquiredMutex)
			{
				result.skippedByMutex = true;
				result.traces.add(new StepTrace(-1, "MUTEX", "SKIPPED", 0L,
						"Overlapping call screening sequence skipped (single-concurrent mutex)", false));
				if (registeredHere)
					ACTIVE_SEQUENCES.remove(handle.sequenceId);
				return result;
			}
		}

		long startTotalMs = System.currentTimeMillis();
		long effectiveMaxRuntime = Math.min(Math.max(1000L, ctx.maxRuntimeMs), MAX_TOTAL_RUNTIME_MS);
		int effectiveMaxActions = Math.min(Math.max(1, ctx.maxActions), MAX_ACTIONS_PER_SEQUENCE);

		PowerManager.WakeLock wakeLock = null;
		if (androidContext != null && !ctx.dryRun)
		{
			try
			{
				PowerManager pm = (PowerManager) androidContext.getSystemService(Context.POWER_SERVICE);
				if (pm != null)
				{
					wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, BuildConfig.APPLICATION_ID + ":ActionSequencer");
					wakeLock.acquire(effectiveMaxRuntime);
				}
			}
			catch (Throwable ignored) {}
		}

		List<Action> actions = rawActions != null ? rawActions : Collections.<Action>emptyList();
		List<Action> mainSteps = new ArrayList<>();
		List<Action> cleanupSteps = new ArrayList<>();
		int capCount = Math.min(actions.size(), effectiveMaxActions);
		for (int i = 0; i < capCount; i++)
		{
			Action a = actions.get(i);
			if (a == null) continue;
			if (a.isCleanupStep()) cleanupSteps.add(a);
			else mainSteps.add(a);
		}

		CURRENT_HANDLE.set(handle);
		CURRENT_CONTEXT.set(ctx);
		handle.runnerThread = Thread.currentThread();

		boolean abortedByStop = false;
		try
		{
			for (int i = 0; i < mainSteps.size(); i++)
			{
				if (handle.isCancelled())
				{
					result.cancelled = true;
					result.cancelReason = handle.getCancelReason();
					break;
				}
				if (System.currentTimeMillis() - startTotalMs >= effectiveMaxRuntime)
				{
					result.cancelled = true;
					result.cancelReason = "MAX_RUNTIME_EXCEEDED";
					handle.cancel(result.cancelReason);
					break;
				}

				Action action = mainSteps.get(i);
				String actionName = action.getAction() != null ? action.getAction().name() : "UNKNOWN";
				if (!ctx.dryRun && LockdownManager.isLockdownActive(androidContext)
						&& action.getAction() != null && action.getAction().isSensitiveAction())
				{
					StepTrace lockTrace = new StepTrace(i, actionName, "BLOCKED_LOCKDOWN", 0L,
							"Blocked sensitive action during Security Lockdown", false);
					result.traces.add(lockTrace);
					persistTrace(androidContext, ctx, lockTrace);
					result.abortedOnFailure = true;
					break;
				}
				long stepStart = System.currentTimeMillis();
				StepOutcome outcome = runSingleStepWithTimeout(action, ctx, handle, stepExec);
				long stepDur = Math.max(0L, System.currentTimeMillis() - stepStart);

				StepTrace trace = new StepTrace(i, actionName, outcome.status, stepDur, outcome.summary, false);
				result.traces.add(trace);
				persistTrace(androidContext, ctx, trace);

				if (handle.isCancelled())
				{
					result.cancelled = true;
					result.cancelReason = handle.getCancelReason();
					break;
				}

				if ("BRANCH_FALSE".equals(outcome.status))
				{
					break;
				}

				if ("FAILED".equals(outcome.status) || "TIMEOUT".equals(outcome.status))
				{
					FailurePolicy policy = action.getFailurePolicy();
					if (policy == FailurePolicy.STOP)
					{
						result.abortedOnFailure = true;
						abortedByStop = true;
						break;
					}
					else if (policy == FailurePolicy.RUN_CLEANUP)
					{
						result.abortedOnFailure = true;
						break;
					}
				}
			}

			if (actions.size() > effectiveMaxActions)
			{
				StepTrace capTrace = new StepTrace(effectiveMaxActions, "CAP_LIMIT", "SKIPPED", 0L,
						"Sequence capped at " + effectiveMaxActions + " actions", false);
				result.traces.add(capTrace);
				persistTrace(androidContext, ctx, capTrace);
			}
		}
		finally
		{
			// Guarantee finally/cleanup actions run on normal completion, RUN_CLEANUP, branch stop, and cancellation,
			// while still protecting hardware audio routing if aborted abruptly by STOP.
			try
			{
				if (!abortedByStop || !cleanupSteps.isEmpty())
				{
					for (int c = 0; c < cleanupSteps.size(); c++)
					{
						Action cleanup = cleanupSteps.get(c);
						String cName = cleanup.getAction() != null ? cleanup.getAction().name() : "CLEANUP";
						long cStart = System.currentTimeMillis();
						String cStatus = "CLEANUP_OK";
						String cSummary = "Cleanup executed";
						try
						{
							if (ctx.dryRun)
							{
								cStatus = "DRY_RUN";
								cSummary = "Simulated cleanup: " + cName;
							}
							else
							{
								stepExec.execute(cleanup, ctx, handle);
							}
						}
						catch (Exception ce)
						{
							cStatus = "CLEANUP_FAILED";
							cSummary = ce.getClass().getSimpleName() + ": " + String.valueOf(ce.getMessage());
						}
						long cDur = Math.max(0L, System.currentTimeMillis() - cStart);
						StepTrace ct = new StepTrace(mainSteps.size() + c, cName, cStatus, cDur, cSummary, true);
						result.traces.add(ct);
						persistTrace(androidContext, ctx, ct);
					}
				}
			}
			finally
			{
				handle.runnerThread = null;
				CURRENT_HANDLE.remove();
				CURRENT_CONTEXT.remove();
				if (wakeLock != null && wakeLock.isHeld())
				{
					try { wakeLock.release(); } catch (Throwable ignored) {}
				}
				if (acquiredMutex)
					CALL_SCREENING_MUTEX.set(false);
				if (registeredHere)
					ACTIVE_SEQUENCES.remove(handle.sequenceId);
				result.totalDurationMs = Math.max(0L, System.currentTimeMillis() - startTotalMs);
				result.completed = !result.cancelled && !result.abortedOnFailure;
			}
		}
		return result;
	}

	private static final class StepOutcome
	{
		final String status;
		final String summary;

		StepOutcome(String status, String summary)
		{
			this.status = status;
			this.summary = summary;
		}
	}

	private static StepOutcome runSingleStepWithTimeout(
			final Action action,
			final ExecutionContext ctx,
			final SequenceHandle handle,
			final StepExecutor stepExec)
	{
		if (ctx.dryRun)
		{
			return new StepOutcome("DRY_RUN", "Simulated " + (action.getAction() != null ? action.getAction().name() : "action"));
		}

		long timeoutMs = action.getTimeoutMs();
		if (timeoutMs <= 0L || action.getAction() == Action.Action_Enum.waitBeforeNextAction)
		{
			try
			{
				boolean cont = stepExec.execute(action, ctx, handle);
				if (handle.isCancelled())
					return new StepOutcome("CANCELLED", handle.getCancelReason());
				return new StepOutcome(cont ? "OK" : "BRANCH_FALSE", cont ? "Completed" : "Branch condition false");
			}
			catch (Exception e)
			{
				return new StepOutcome("FAILED", e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()));
			}
		}

		Future<Boolean> future = EXECUTOR.submit(new Callable<Boolean>()
		{
			@Override
			public Boolean call() throws Exception
			{
				CURRENT_HANDLE.set(handle);
				CURRENT_CONTEXT.set(ctx);
				try
				{
					return stepExec.execute(action, ctx, handle);
				}
				finally
				{
					CURRENT_HANDLE.remove();
					CURRENT_CONTEXT.remove();
				}
			}
		});
		try
		{
			Boolean res = future.get(timeoutMs, TimeUnit.MILLISECONDS);
			boolean cont = res != null && res;
			if (handle.isCancelled())
				return new StepOutcome("CANCELLED", handle.getCancelReason());
			return new StepOutcome(cont ? "OK" : "BRANCH_FALSE", cont ? "Completed" : "Branch condition false");
		}
		catch (TimeoutException te)
		{
			future.cancel(true);
			return new StepOutcome("TIMEOUT", "Exceeded timeout " + timeoutMs + "ms");
		}
		catch (InterruptedException ie)
		{
			future.cancel(true);
			Thread.currentThread().interrupt();
			return new StepOutcome("CANCELLED", "Interrupted");
		}
		catch (Exception e)
		{
			Throwable cause = e.getCause() != null ? e.getCause() : e;
			return new StepOutcome("FAILED", cause.getClass().getSimpleName() + ": " + String.valueOf(cause.getMessage()));
		}
	}

	private static void persistTrace(@Nullable Context context, @NonNull ExecutionContext ctx, @NonNull StepTrace trace)
	{
		if (context == null || ctx.dryRun)
			return;
		try
		{
			CallScreeningLogDb.getInstance(context).insertExecutionTrace(
					ctx.logId,
					ctx.ruleName,
					System.currentTimeMillis(),
					trace.actionType,
					trace.status,
					trace.durationMs,
					trace.summary
			);
		}
		catch (Throwable ignored) {}
	}
}
