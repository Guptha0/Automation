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

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 7 pre-built automation & AI call-screening templates ready to inspect and install
 * (start disabled by default for sensitive actions until user reviews/approves).
 */
public final class RuleTemplatesLibrary
{
	public static final class TemplateSpec
	{
		public final String id;
		public final String title;
		public final String summary;
		public final TemplateBuilder builder;

		public TemplateSpec(String id, String title, String summary, TemplateBuilder builder)
		{
			this.id = id;
			this.title = title;
			this.summary = summary;
			this.builder = builder;
		}
	}

	public interface TemplateBuilder
	{
		@NonNull Rule build();
	}

	private RuleTemplatesLibrary() {}

	@NonNull
	public static List<TemplateSpec> getTemplates()
	{
		List<TemplateSpec> list = new ArrayList<>();

		list.add(new TemplateSpec(
				"ai_screen_unknown",
				"1. AI Screen Unknown Callers",
				"Wait 2s -> Answer Call -> Speakerphone ON -> Local Bridge -> Cleanup Speakerphone OFF",
				() -> {
					Rule r = baseRule("AI Screen Unknown Callers");
					r.getTriggerSet().add(phoneTrigger(r, Trigger.triggerPhoneCallStateRinging,
							Trigger.triggerPhoneCallDirectionIncoming, Trigger.triggerPhoneCallNumberUnknown));
					r.getActionSet().add(action(r, Action.Action_Enum.answerPhoneCall, true, "2", 15_000L, ActionSequencer.FailurePolicy.RUN_CLEANUP, false));
					r.getActionSet().add(action(r, Action.Action_Enum.setSpeakerphone, true, String.valueOf(CallControlAction.AUDIO_MODE_IN_COMMUNICATION), 5_000L, ActionSequencer.FailurePolicy.CONTINUE, false));
					r.getActionSet().add(action(r, Action.Action_Enum.localBridge, true, LocalBridgeAction.DEFAULT_STATUS_URL, 10_000L, ActionSequencer.FailurePolicy.RUN_CLEANUP, false));
					r.getActionSet().add(action(r, Action.Action_Enum.setSpeakerphone, false, String.valueOf(CallControlAction.AUDIO_MODE_IN_COMMUNICATION), 5_000L, ActionSequencer.FailurePolicy.CONTINUE, true));
					return r;
				}
		));

		list.add(new TemplateSpec(
				"delivery_quick_screen",
				"2. Delivery / Package Quick Screen",
				"Answer unknown caller (1s), post Urgent alert with {caller}, run AI bridge + cleanup audio",
				() -> {
					Rule r = baseRule("Delivery Quick Screen");
					r.getTriggerSet().add(phoneTrigger(r, Trigger.triggerPhoneCallStateRinging,
							Trigger.triggerPhoneCallDirectionIncoming, Trigger.triggerPhoneCallNumberUnknown));
					r.getActionSet().add(action(r, Action.Action_Enum.answerPhoneCall, true, "1", 10_000L, ActionSequencer.FailurePolicy.RUN_CLEANUP, false));
					r.getActionSet().add(action(r, Action.Action_Enum.createNotification, false,
							"Delivery Screening" + Action.actionParameter2Split + "Screening {caller}" + Action.actionParameter2Split + "URGENT",
							3_000L, ActionSequencer.FailurePolicy.CONTINUE, false));
					r.getActionSet().add(action(r, Action.Action_Enum.localBridge, true, LocalBridgeAction.DEFAULT_STATUS_URL, 10_000L, ActionSequencer.FailurePolicy.RUN_CLEANUP, false));
					r.getActionSet().add(action(r, Action.Action_Enum.setSpeakerphone, false, String.valueOf(CallControlAction.AUDIO_MODE_IN_COMMUNICATION), 5_000L, ActionSequencer.FailurePolicy.CONTINUE, true));
					return r;
				}
		));

		list.add(new TemplateSpec(
				"telemarketer_auto_reject",
				"3. Telemarketer Prefix Auto-Reject",
				"Reject incoming calls matching +1800* prefix and record an encrypted log entry",
				() -> {
					Rule r = baseRule("Telemarketer Prefix Reject");
					r.getTriggerSet().add(phoneTrigger(r, Trigger.triggerPhoneCallStateRinging,
							Trigger.triggerPhoneCallDirectionIncoming, "+1800*"));
					r.getActionSet().add(action(r, Action.Action_Enum.stopPhoneCall, false, "", 5_000L, ActionSequencer.FailurePolicy.CONTINUE, false));
					r.getActionSet().add(action(r, Action.Action_Enum.writeLogEntry, false, "Auto-rejected prefix match {caller}", 3_000L, ActionSequencer.FailurePolicy.CONTINUE, false));
					return r;
				}
		));

		list.add(new TemplateSpec(
				"night_mode_dnd",
				"4. Night Mode DND + VIP Only",
				"Switch to Priority DND during quiet hours and record status change",
				() -> {
					Rule r = baseRule("Night Mode DND");
					Trigger tf = new Trigger();
					tf.setTriggerType(Trigger.Trigger_Enum.timeFrame);
					tf.setTriggerParameter(true);
					tf.setTriggerParameter2("22:00" + Trigger.triggerParameter2Split + "07:00" + Trigger.triggerParameter2Split + "1234567");
					tf.setParentRule(r);
					r.getTriggerSet().add(tf);
					r.getActionSet().add(action(r, Action.Action_Enum.setRingerOrDnd, false, "dnd_on", 3_000L, ActionSequencer.FailurePolicy.CONTINUE, false));
					r.getActionSet().add(action(r, Action.Action_Enum.writeLogEntry, false, "Night Mode DND enabled", 3_000L, ActionSequencer.FailurePolicy.CONTINUE, false));
					return r;
				}
		));

		list.add(new TemplateSpec(
				"missed_call_auto_sms",
				"5. Missed Call Auto-SMS Reply",
				"Wait 2s after missed incoming call -> send rate-limited SMS to {caller}",
				() -> {
					Rule r = baseRule("Missed Call Auto-SMS");
					r.getTriggerSet().add(phoneTrigger(r, Trigger.triggerPhoneCallStateMissed,
							Trigger.triggerPhoneCallDirectionIncoming, Trigger.triggerPhoneCallNumberUnknown));
					r.getActionSet().add(action(r, Action.Action_Enum.waitBeforeNextAction, false, "2000", 5_000L, ActionSequencer.FailurePolicy.STOP, false));
					r.getActionSet().add(action(r, Action.Action_Enum.sendTextMessage, false,
							"{caller}" + Actions.smsSeparator + "Sorry I missed your call. Please reply by text." + Actions.smsSeparator + "sms",
							10_000L, ActionSequencer.FailurePolicy.CONTINUE, false));
					r.getActionSet().add(action(r, Action.Action_Enum.writeLogEntry, false, "Missed call auto-SMS sent to {caller}", 3_000L, ActionSequencer.FailurePolicy.CONTINUE, false));
					return r;
				}
		));

		list.add(new TemplateSpec(
				"bridge_offline_watch",
				"6. Bridge Offline Fail-Open Alert",
				"When loopback bridge goes offline, post local notification confirming calls ring through",
				() -> {
					Rule r = baseRule("Bridge Offline Watch");
					Trigger t = new Trigger();
					t.setTriggerType(Trigger.Trigger_Enum.bridgeStatusChanged);
					t.setTriggerParameter(false);
					t.setTriggerParameter2("offline");
					t.setParentRule(r);
					r.getTriggerSet().add(t);
					r.getActionSet().add(action(r, Action.Action_Enum.createNotification, false,
							"Bridge Offline (Fail-Open)" + Action.actionParameter2Split + "Calls will ring normally until Termux bridge restarts.",
							3_000L, ActionSequencer.FailurePolicy.CONTINUE, false));
					return r;
				}
		));

		list.add(new TemplateSpec(
				"spam_auto_quarantine",
				"7. Spam Session Blocklist Quarantine",
				"When screening session finishes with intent=spam, add {caller} to Blocklist",
				() -> {
					Rule r = baseRule("Spam Blocklist Quarantine");
					Trigger t = new Trigger();
					t.setTriggerType(Trigger.Trigger_Enum.screeningSessionFinished);
					t.setTriggerParameter(true);
					t.setTriggerParameter2("spam");
					t.setParentRule(r);
					r.getTriggerSet().add(t);
					r.getActionSet().add(action(r, Action.Action_Enum.modifyCallerList, false, "BLOCKLIST;{caller}", 3_000L, ActionSequencer.FailurePolicy.CONTINUE, false));
					r.getActionSet().add(action(r, Action.Action_Enum.writeLogEntry, false, "Auto-blocked spam caller {caller}", 3_000L, ActionSequencer.FailurePolicy.CONTINUE, false));
					return r;
				}
		));

		return list;
	}

	private static Rule baseRule(String name)
	{
		Rule r = new Rule();
		r.setName(name);
		// Safe default: templates install disabled until user confirms readiness & sensitive gate
		r.setRuleActive(false);
		r.setTriggerSet(new ArrayList<>());
		r.setActionSet(new ArrayList<>());
		return r;
	}

	private static Trigger phoneTrigger(Rule r, String state, String dir, String numberFilter)
	{
		Trigger t = new Trigger();
		t.setTriggerType(Trigger.Trigger_Enum.phoneCall);
		t.setTriggerParameter(false);
		t.setTriggerParameter2(state + Trigger.triggerParameter2Split + dir + Trigger.triggerParameter2Split + numberFilter);
		t.setParentRule(r);
		return t;
	}

	private static Action action(
			Rule r,
			Action.Action_Enum type,
			boolean p1,
			String p2,
			long timeoutMs,
			ActionSequencer.FailurePolicy policy,
			boolean cleanup)
	{
		Action a = new Action();
		a.setAction(type);
		a.setParameter1(p1);
		a.setParameter2(p2);
		a.setTimeoutMs(timeoutMs);
		a.setFailurePolicy(policy);
		a.setCleanupStep(cleanup);
		a.setParentRule(r);
		return a;
	}
}
