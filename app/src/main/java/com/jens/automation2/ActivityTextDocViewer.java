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
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Bundled offline document & legal viewer supporting optional keyword filtering
 * and external HTTPS links via ACTION_VIEW (no WebView, no telemetry).
 */
public class ActivityTextDocViewer extends Activity
{
	public static final String EXTRA_TITLE = "doc_title";
	public static final String EXTRA_ASSET_NAME = "doc_asset_name";
	public static final String EXTRA_INLINE_TEXT = "doc_inline_text";
	public static final String EXTRA_ENABLE_SEARCH = "doc_enable_search";
	public static final String EXTRA_SHOW_NO_WARRANTY = "doc_show_no_warranty";
	public static final String EXTRA_ONLINE_URL = "doc_online_url";

	private String fullText = "";
	private TextView tvDocBody;

	public static Intent newAssetIntent(
			Context context,
			String title,
			String assetName,
			boolean enableSearch,
			boolean showNoWarranty,
			String onlineHttpsUrl)
	{
		Intent i = new Intent(context, ActivityTextDocViewer.class);
		i.putExtra(EXTRA_TITLE, title);
		i.putExtra(EXTRA_ASSET_NAME, assetName);
		i.putExtra(EXTRA_ENABLE_SEARCH, enableSearch);
		i.putExtra(EXTRA_SHOW_NO_WARRANTY, showNoWarranty);
		if (onlineHttpsUrl != null)
			i.putExtra(EXTRA_ONLINE_URL, onlineHttpsUrl);
		return i;
	}

	public static Intent newInlineIntent(Context context, String title, String inlineText)
	{
		Intent i = new Intent(context, ActivityTextDocViewer.class);
		i.putExtra(EXTRA_TITLE, title);
		i.putExtra(EXTRA_INLINE_TEXT, inlineText);
		return i;
	}

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		Miscellaneous.setDisplayLanguage(this);
		Miscellaneous.setUiTheme(this);
		setContentView(R.layout.activity_text_doc_viewer);
		AutomationApplication.applySystemBarInsetsIfTopLevel(this);

		ImageButton bBack = findViewById(R.id.bDocViewerBack);
		if (bBack != null) bBack.setOnClickListener(v -> finish());

		TextView tvTitle = findViewById(R.id.tvDocViewerTitle);
		tvDocBody = findViewById(R.id.tvDocBody);
		LinearLayout llSearch = findViewById(R.id.llDocSearchBar);
		EditText etSearch = findViewById(R.id.etDocSearch);
		LinearLayout llWarranty = findViewById(R.id.llDocWarrantyBar);
		Button bReadOnline = findViewById(R.id.bDocReadOnline);

		String title = getIntent().getStringExtra(EXTRA_TITLE);
		if (tvTitle != null && title != null)
			tvTitle.setText(title);

		String assetName = getIntent().getStringExtra(EXTRA_ASSET_NAME);
		String inlineText = getIntent().getStringExtra(EXTRA_INLINE_TEXT);
		if (assetName != null && !assetName.isEmpty())
			fullText = loadAssetText(assetName);
		else if (inlineText != null)
			fullText = inlineText;

		tvDocBody.setText(fullText);

		boolean searchEnabled = getIntent().getBooleanExtra(EXTRA_ENABLE_SEARCH, false);
		if (searchEnabled && llSearch != null && etSearch != null)
		{
			llSearch.setVisibility(View.VISIBLE);
			etSearch.addTextChangedListener(new TextWatcher()
			{
				@Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
				@Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
				@Override
				public void afterTextChanged(Editable s)
				{
					filterText(s != null ? s.toString() : "");
				}
			});
		}

		boolean showWarranty = getIntent().getBooleanExtra(EXTRA_SHOW_NO_WARRANTY, false);
		String onlineUrl = getIntent().getStringExtra(EXTRA_ONLINE_URL);
		if ((showWarranty || (onlineUrl != null && onlineUrl.startsWith("https://"))) && llWarranty != null)
		{
			llWarranty.setVisibility(View.VISIBLE);
			if (bReadOnline != null)
			{
				if (onlineUrl != null && onlineUrl.startsWith("https://"))
				{
					bReadOnline.setVisibility(View.VISIBLE);
					bReadOnline.setOnClickListener(v -> openHttpsUrl(onlineUrl));
				}
				else
				{
					bReadOnline.setVisibility(View.GONE);
				}
			}
		}
	}

	private void filterText(String query)
	{
		String q = query != null ? query.trim().toLowerCase(Locale.US) : "";
		if (q.isEmpty())
		{
			tvDocBody.setText(fullText);
			return;
		}
		StringBuilder filtered = new StringBuilder();
		for (String line : fullText.split("\n"))
		{
			if (line.toLowerCase(Locale.US).contains(q))
				filtered.append(line).append('\n');
		}
		tvDocBody.setText(filtered.length() > 0 ? filtered.toString() : "No matching lines for \"" + query.trim() + "\".");
	}

	private String loadAssetText(String assetName)
	{
		StringBuilder sb = new StringBuilder();
		try (BufferedReader br = new BufferedReader(new InputStreamReader(getAssets().open(assetName), StandardCharsets.UTF_8)))
		{
			String line;
			while ((line = br.readLine()) != null)
				sb.append(line).append('\n');
		}
		catch (Exception e)
		{
			return "Unable to load bundled document (" + assetName + ").";
		}
		return sb.toString();
	}

	private void openHttpsUrl(String url)
	{
		if (url == null || !url.startsWith("https://"))
			return;
		try
		{
			startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
		}
		catch (ActivityNotFoundException e)
		{
			Toast.makeText(this, "No browser available to open " + url, Toast.LENGTH_SHORT).show();
		}
	}
}
