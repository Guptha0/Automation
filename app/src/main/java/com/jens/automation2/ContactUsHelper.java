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
// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Privacy-safe mailto: Contact Us chooser with opt-in redacted diagnostics preview
 * and graceful fallback when no email client is installed.
 */
public final class ContactUsHelper
{
	public enum Category
	{
		FEEDBACK("Feedback"),
		BUG_REPORT("Bug report"),
		SECURITY_REPORT("Security report"),
		QUESTION("Question");

		public final String label;

		Category(String label)
		{
			this.label = label;
		}
	}

	private ContactUsHelper() {}

	@NonNull
	public static String buildSubject(@Nullable String versionName, @Nullable Category category)
	{
		String ver = (versionName != null && !versionName.trim().isEmpty()) ? versionName.trim() : BuildConfig.VERSION_NAME;
		Category cat = category != null ? category : Category.FEEDBACK;
		return "Automation v" + ver + " - " + cat.label;
	}

	@NonNull
	public static String buildMailBody(
			@Nullable String versionName,
			@Nullable String androidRelease,
			int sdkInt,
			@Nullable Category category,
			@Nullable String projectUrl,
			@Nullable String optionalRedactedDiagnostics)
	{
		String ver = (versionName != null && !versionName.trim().isEmpty()) ? versionName.trim() : BuildConfig.VERSION_NAME;
		String rel = (androidRelease != null && !androidRelease.trim().isEmpty()) ? androidRelease.trim() : String.valueOf(sdkInt);
		StringBuilder sb = new StringBuilder();
		if (category == Category.SECURITY_REPORT)
		{
			sb.append("[Note: Do NOT include secrets, bridge tokens, passwords, or private call transcripts.]\n");
			if (projectUrl != null && !projectUrl.trim().isEmpty())
			{
				sb.append("Private advisory portal: ").append(projectUrl.trim()).append("/security/advisories\n");
			}
			sb.append('\n');
		}
		sb.append("What happened:\n\n\n");
		sb.append("Steps to reproduce:\n1. \n2. \n\n");
		sb.append("What I expected:\n\n\n");
		sb.append("---\n");
		sb.append("App version: ").append(ver).append('\n');
		sb.append("Android: ").append(rel).append(" (API ").append(sdkInt).append(')').append('\n');
		if (optionalRedactedDiagnostics != null && !optionalRedactedDiagnostics.trim().isEmpty())
		{
			sb.append("\n[Redacted Diagnostic Summary]\n");
			sb.append(DoctorDiagnosticsHelper.redactSensitiveDiagnosticFields(optionalRedactedDiagnostics.trim())).append('\n');
		}
		return sb.toString();
	}

	public static final class MailtoSpec
	{
		public final String uriString;
		public final String toAddress;
		public final String subject;
		public final String body;

		public MailtoSpec(String uriString, String toAddress, String subject, String body)
		{
			this.uriString = uriString;
			this.toAddress = toAddress;
			this.subject = subject;
			this.body = body;
		}
	}

	@NonNull
	public static MailtoSpec buildMailtoSpec(
			@NonNull String contactEmail,
			@Nullable String versionName,
			@Nullable Category category,
			@Nullable String androidRelease,
			int sdkInt,
			@Nullable String projectUrl,
			@Nullable String optionalRedactedDiagnostics)
	{
		return new MailtoSpec(
				"mailto:",
				contactEmail,
				buildSubject(versionName, category),
				buildMailBody(versionName, androidRelease, sdkInt, category, projectUrl, optionalRedactedDiagnostics)
		);
	}

	@NonNull
	public static Intent buildMailtoIntent(
			@NonNull String contactEmail,
			@Nullable String versionName,
			@Nullable Category category,
			@NonNull String body)
	{
		MailtoSpec spec = new MailtoSpec("mailto:", contactEmail, buildSubject(versionName, category), body);
		Intent intent = new Intent(Intent.ACTION_SENDTO);
		intent.setData(Uri.parse(spec.uriString));
		intent.putExtra(Intent.EXTRA_EMAIL, new String[]{ spec.toAddress });
		intent.putExtra(Intent.EXTRA_SUBJECT, spec.subject);
		intent.putExtra(Intent.EXTRA_TEXT, spec.body);
		return intent;
	}

	public static void showContactChooserDialog(@NonNull Activity activity)
	{
		String email = activity.getString(R.string.contact_email);
		String projectUrl = activity.getString(R.string.project_url);
		int pad = (int) (16 * activity.getResources().getDisplayMetrics().density);

		LinearLayout root = new LinearLayout(activity);
		root.setOrientation(LinearLayout.VERTICAL);
		root.setPadding(pad, pad, pad, pad);

		TextView tvAddr = new TextView(activity);
		tvAddr.setText("To: " + email);
		tvAddr.setTextIsSelectable(true);
		tvAddr.setPadding(0, 0, 0, pad / 2);
		root.addView(tvAddr);

		TextView tvCatLabel = new TextView(activity);
		tvCatLabel.setText(R.string.contactChooseCategory);
		root.addView(tvCatLabel);

		RadioGroup group = new RadioGroup(activity);
		Category[] cats = Category.values();
		for (int i = 0; i < cats.length; i++)
		{
			RadioButton rb = new RadioButton(activity);
			rb.setId(View.generateViewId());
			rb.setTag(cats[i]);
			rb.setText(cats[i].label);
			rb.setMinHeight((int) (48 * activity.getResources().getDisplayMetrics().density));
			group.addView(rb);
			if (i == 0) rb.setChecked(true);
		}
		root.addView(group);

		TextView tvSecReminder = new TextView(activity);
		String secMsg = activity.getString(R.string.contactSecurityReminder);
		if (projectUrl != null && !projectUrl.trim().isEmpty())
		{
			secMsg += "\nGitHub Private Vulnerability Reporting is also supported once repository is published.";
		}
		tvSecReminder.setText(secMsg);
		tvSecReminder.setVisibility(View.GONE);
		tvSecReminder.setPadding(0, pad / 2, 0, pad / 2);
		root.addView(tvSecReminder);

		CheckBox cbDiag = new CheckBox(activity);
		cbDiag.setText(R.string.contactIncludeDiag);
		cbDiag.setChecked(false);
		cbDiag.setMinHeight((int) (48 * activity.getResources().getDisplayMetrics().density));
		root.addView(cbDiag);

		CheckBox cbModel = new CheckBox(activity);
		cbModel.setText(R.string.contactIncludeModel);
		cbModel.setChecked(false);
		cbModel.setEnabled(false);
		cbModel.setMinHeight((int) (48 * activity.getResources().getDisplayMetrics().density));
		root.addView(cbModel);

		Button bPreview = new Button(activity);
		bPreview.setText(R.string.contactPreviewDiag);
		bPreview.setEnabled(false);
		bPreview.setMinHeight((int) (48 * activity.getResources().getDisplayMetrics().density));
		root.addView(bPreview);

		group.setOnCheckedChangeListener((g, checkedId) -> {
			RadioButton selected = g.findViewById(checkedId);
			Category cat = selected != null && selected.getTag() instanceof Category
					? (Category) selected.getTag() : Category.FEEDBACK;
			tvSecReminder.setVisibility(cat == Category.SECURITY_REPORT ? View.VISIBLE : View.GONE);
		});

		cbDiag.setOnCheckedChangeListener((btn, checked) -> {
			cbModel.setEnabled(checked);
			if (!checked) cbModel.setChecked(false);
			bPreview.setEnabled(checked);
		});

		bPreview.setOnClickListener(v -> {
			String summary = DoctorDiagnosticsHelper.buildMinimalContactDiagnosticSummary(activity, cbModel.isChecked());
			new AlertDialog.Builder(activity)
					.setTitle("Redacted Diagnostic Preview")
					.setMessage(summary)
					.setPositiveButton(android.R.string.ok, null)
					.show();
		});

		new AlertDialog.Builder(activity)
				.setTitle(R.string.contactDialogTitle)
				.setView(root)
				.setNegativeButton(android.R.string.cancel, null)
				.setPositiveButton(R.string.contactOpenMail, (d, w) -> {
					RadioButton sel = group.findViewById(group.getCheckedRadioButtonId());
					Category cat = sel != null && sel.getTag() instanceof Category
							? (Category) sel.getTag() : Category.FEEDBACK;
					String diag = cbDiag.isChecked()
							? DoctorDiagnosticsHelper.buildMinimalContactDiagnosticSummary(activity, cbModel.isChecked())
							: null;
					String body = buildMailBody(
							BuildConfig.VERSION_NAME,
							Build.VERSION.RELEASE,
							Build.VERSION.SDK_INT,
							cat,
							projectUrl,
							diag
					);
					Intent mailIntent = buildMailtoIntent(email, BuildConfig.VERSION_NAME, cat, body);
					try
					{
						activity.startActivity(mailIntent);
					}
					catch (ActivityNotFoundException noMail)
					{
						showNoEmailFallbackDialog(activity, email);
					}
				})
				.show();
	}

	public static void showNoEmailFallbackDialog(@NonNull Activity activity, @NonNull String email)
	{
		new AlertDialog.Builder(activity)
				.setTitle(R.string.contactNoEmailTitle)
				.setMessage("No email client was found on this device.\n\nContact address:\n" + email)
				.setPositiveButton(R.string.contactCopyAddress, (d, w) -> {
					ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
					if (cm != null)
					{
						cm.setPrimaryClip(ClipData.newPlainText("Contact Email", email));
						Toast.makeText(activity, R.string.contactAddressCopied, Toast.LENGTH_SHORT).show();
					}
				})
				.setNegativeButton(R.string.aboutCloseButton, null)
				.show();
	}
}
