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
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.ArrayList;
import java.util.List;

/**
 * Strictly schema-validated JSON rule Import / Export engine.
 * Security invariants:
 * - Blocked completely when HardeningMode == PARANOID
 * - Validates schema_version == 1, size <= 512 KB, rule count <= 200, triggers/actions <= 50
 * - Rejects retired/unknown triggers and actions (including retired noiseLevel)
 * - Validates Termux paths against TermuxCommandAction allowlist and HTTPS for openUrl
 * - Forces ALL imported rules to active = false requiring explicit user review before enabling
 */
public final class RuleJsonPortability
{
	public static final int SCHEMA_VERSION = 1;
	public static final int MAX_JSON_BYTES = 512 * 1024;
	public static final int MAX_RULES = 200;
	public static final int MAX_ITEMS_PER_RULE = 50;

	public static final class ImportPreview
	{
		public final boolean ok;
		public final String error;
		public final List<Rule> parsedRules = new ArrayList<>();
		public final List<String> sensitiveWarnings = new ArrayList<>();
		public final String summaryText;

		private ImportPreview(boolean ok, String error, String summaryText)
		{
			this.ok = ok;
			this.error = error;
			this.summaryText = summaryText;
		}
	}

	private RuleJsonPortability() {}

	@NonNull
	public static String exportRulesToJson(@Nullable List<Rule> rules)
	{
		JSONObject root = new JSONObject();
		try
		{
			root.put("schema_version", SCHEMA_VERSION);
			root.put("exported_at_ms", System.currentTimeMillis());
			JSONArray arr = new JSONArray();
			if (rules != null)
			{
				for (Rule r : rules)
				{
					if (r == null) continue;
					JSONObject ro = new JSONObject();
					ro.put("name", r.getName() != null ? r.getName() : "Unnamed");
					ro.put("active", r.isRuleActive());
					ro.put("toggle", r.isRuleToggle());

					JSONArray trigs = new JSONArray();
					if (r.getTriggerSet() != null)
					{
						for (Trigger t : r.getTriggerSet())
						{
							if (t == null || t.getTriggerType() == null) continue;
							JSONObject to = new JSONObject();
							to.put("type", t.getTriggerType().name());
							to.put("param1", t.getTriggerParameter());
							to.put("param2", t.getTriggerParameter2() != null ? t.getTriggerParameter2() : "");
							trigs.put(to);
						}
					}
					ro.put("triggers", trigs);

					JSONArray acts = new JSONArray();
					if (r.getActionSet() != null)
					{
						for (Action a : r.getActionSet())
						{
							if (a == null || a.getAction() == null) continue;
							JSONObject ao = new JSONObject();
							ao.put("type", a.getAction().name());
							ao.put("param1", a.getParameter1());
							ao.put("param2", a.getParameter2() != null ? a.getParameter2() : "");
							ao.put("timeout_ms", a.getTimeoutMs());
							ao.put("failure_policy", a.getFailurePolicy().name());
							ao.put("cleanup", a.isCleanupStep());
							acts.put(ao);
						}
					}
					ro.put("actions", acts);
					arr.put(ro);
				}
			}
			root.put("rules", arr);
		}
		catch (Exception ignored) {}
		return root.toString();
	}

	@NonNull
	public static ImportPreview parseAndValidateJson(@Nullable String jsonStr, @NonNull HardeningMode mode)
	{
		if (!mode.isRuleImportAllowed())
			return new ImportPreview(false, "Rule import is disabled in PARANOID hardening mode.", "");

		if (jsonStr == null || jsonStr.trim().isEmpty())
			return new ImportPreview(false, "Empty JSON input.", "");

		if (jsonStr.length() > MAX_JSON_BYTES)
			return new ImportPreview(false, "Import file exceeds 512 KB limit.", "");

		try
		{
			Object top = new JSONTokener(jsonStr).nextValue();
			if (!(top instanceof JSONObject))
				return new ImportPreview(false, "Root JSON must be an object.", "");
			JSONObject root = (JSONObject) top;

			int version = root.optInt("schema_version", -1);
			if (version != SCHEMA_VERSION)
				return new ImportPreview(false, "Unsupported schema_version: " + version, "");

			JSONArray rulesArr = root.optJSONArray("rules");
			if (rulesArr == null)
				return new ImportPreview(false, "Missing 'rules' array.", "");
			if (rulesArr.length() > MAX_RULES)
				return new ImportPreview(false, "Too many rules in bundle (max " + MAX_RULES + ").", "");

			List<Rule> parsed = new ArrayList<>();
			List<String> warnings = new ArrayList<>();
			StringBuilder diff = new StringBuilder();

			for (int i = 0; i < rulesArr.length(); i++)
			{
				JSONObject ro = rulesArr.optJSONObject(i);
				if (ro == null)
					return new ImportPreview(false, "Invalid rule object at index " + i, "");

				String rawName = ro.optString("name", "").trim();
				if (rawName.isEmpty() || rawName.length() > 120)
					return new ImportPreview(false, "Invalid rule name at index " + i, "");

				Rule rule = new Rule();
				rule.setName(rawName);
				// Mandatory safe invariant: ALL imported rules start DISABLED regardless of JSON "active" flag
				rule.setRuleActive(false);
				rule.setRuleToggle(ro.optBoolean("toggle", false));

				JSONArray trigsArr = ro.optJSONArray("triggers");
				JSONArray actsArr = ro.optJSONArray("actions");
				if (trigsArr == null || actsArr == null
						|| trigsArr.length() > MAX_ITEMS_PER_RULE
						|| actsArr.length() > MAX_ITEMS_PER_RULE)
				{
					return new ImportPreview(false, "Invalid trigger/action array in rule '" + rawName + "'.", "");
				}

				ArrayList<Trigger> tList = new ArrayList<>();
				for (int j = 0; j < trigsArr.length(); j++)
				{
					JSONObject to = trigsArr.optJSONObject(j);
					if (to == null)
						return new ImportPreview(false, "Malformed trigger in rule '" + rawName + "'.", "");
					String tName = to.optString("type", "").trim();
					Trigger.Trigger_Enum tEnum;
					try
					{
						tEnum = Trigger.Trigger_Enum.valueOf(tName);
					}
					catch (IllegalArgumentException iae)
					{
						return new ImportPreview(false, "Unknown trigger type: " + tName, "");
					}
					if (tEnum == Trigger.Trigger_Enum.noiseLevel)
						return new ImportPreview(false, "Retired noiseLevel trigger rejected.", "");

					Trigger trig = new Trigger();
					trig.setTriggerType(tEnum);
					trig.setTriggerParameter(to.optBoolean("param1", false));
					String p2 = to.optString("param2", "");
					if (p2.length() > 2048)
						return new ImportPreview(false, "Trigger parameter exceeds length cap.", "");
					trig.setTriggerParameter2(p2);
					trig.setParentRule(rule);
					tList.add(trig);
				}

				ArrayList<Action> aList = new ArrayList<>();
				List<String> ruleSensitive = new ArrayList<>();
				for (int j = 0; j < actsArr.length(); j++)
				{
					JSONObject ao = actsArr.optJSONObject(j);
					if (ao == null)
						return new ImportPreview(false, "Malformed action in rule '" + rawName + "'.", "");
					String aName = ao.optString("type", "").trim();
					Action.Action_Enum aEnum;
					try
					{
						aEnum = Action.Action_Enum.valueOf(aName);
					}
					catch (IllegalArgumentException iae)
					{
						return new ImportPreview(false, "Unknown action type: " + aName, "");
					}

					String p2 = ao.optString("param2", "");
					if (p2.length() > 4096)
						return new ImportPreview(false, "Action parameter exceeds length cap.", "");

					if (aEnum == Action.Action_Enum.termuxCommand)
					{
						String[] parts = p2.split(Action.actionParameter2Split, -1);
						String scriptPath = parts.length > 0 && !parts[0].trim().isEmpty()
								? parts[0].trim() : TermuxCommandAction.DEFAULT_SCRIPT_PATH;
						if (TermuxCommandAction.validateAndNormalizeScriptPath(scriptPath) == null)
							return new ImportPreview(false, "Imported rule '" + rawName + "' contains disallowed Termux script path: " + scriptPath, "");
					}
					else if (aEnum == Action.Action_Enum.openUrl)
					{
						if (!p2.trim().toLowerCase(java.util.Locale.US).startsWith("https://"))
							return new ImportPreview(false, "Imported rule '" + rawName + "' openUrl must use https://.", "");
					}

					Action act = new Action();
					act.setAction(aEnum);
					act.setParameter1(ao.optBoolean("param1", false));
					act.setParameter2(p2);
					act.setTimeoutMs(Math.min(Math.max(0L, ao.optLong("timeout_ms", 0L)), ActionSequencer.MAX_TOTAL_RUNTIME_MS));
					act.setFailurePolicy(ActionSequencer.FailurePolicy.fromString(ao.optString("failure_policy", "CONTINUE")));
					act.setCleanupStep(ao.optBoolean("cleanup", false));
					act.setParentRule(rule);
					aList.add(act);

					if (aEnum.isSensitiveAction())
						ruleSensitive.add(aEnum.name());
				}

				rule.setTriggerSet(tList);
				rule.setActionSet(aList);
				parsed.add(rule);

				diff.append("• ").append(rawName)
						.append(" (DISABLED on import, ").append(tList.size()).append(" triggers, ").append(aList.size()).append(" actions)");
				if (!ruleSensitive.isEmpty())
				{
					String warn = rawName + " contains SENSITIVE actions: " + String.join(", ", ruleSensitive);
					warnings.add(warn);
					diff.append(" [SENSITIVE: ").append(String.join(", ", ruleSensitive)).append(']');
				}
				diff.append('\n');
			}

			ImportPreview preview = new ImportPreview(true, "", diff.toString().trim());
			preview.parsedRules.addAll(parsed);
			preview.sensitiveWarnings.addAll(warnings);
			return preview;
		}
		catch (Exception e)
		{
			return new ImportPreview(false, "Invalid JSON format: " + e.getMessage(), "");
		}
	}
}
