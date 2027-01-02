/*
 * Copyright (C) 2009-2017 FBReader.ORG Limited <contact@fbreader.org>
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA
 * 02110-1301, USA.
 */

package org.geometerplus.android.fbreader.preferences;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

import android.content.Context;
import android.text.Html;
import android.text.method.LinkMovementMethod;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.Preference;

import org.geometerplus.zlibrary.core.filesystem.ZLFile;
import org.geometerplus.zlibrary.core.resources.ZLResource;

class ThirdPartyLibrariesPreference extends Preference {
	private final String myTitle;

	ThirdPartyLibrariesPreference(Context context, ZLResource resource, String key) {
		super(context);
		setPersistent(false);
		setIconSpaceReserved(false);
		myTitle = resource.getResource(key).getValue();
		setTitle(myTitle);
	}

	@Override
	protected void onClick() {
		final TextView textView = new TextView(getContext());
		final StringBuilder html = new StringBuilder();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(
			ZLFile.createFileByPath("data/licences.html").getInputStream()
		))) {
			String line;
			while ((line = reader.readLine()) != null) {
				html.append(line);
			}
		} catch (IOException ignored) {
		}
		textView.setText(Html.fromHtml(html.toString(), Html.FROM_HTML_MODE_LEGACY));
		final int pad = Math.round(16 * getContext().getResources().getDisplayMetrics().density);
		textView.setPadding(pad, pad, pad, pad);
		textView.setMovementMethod(new LinkMovementMethod());

		final ScrollView scrollView = new ScrollView(getContext());
		scrollView.addView(textView);

		new AlertDialog.Builder(getContext())
			.setTitle(myTitle)
			.setView(scrollView)
			.setPositiveButton(ZLResource.resource("dialog").getResource("button").getResource("ok").getValue(), null)
			.show();
	}
}
