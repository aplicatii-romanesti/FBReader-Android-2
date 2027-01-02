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

package org.geometerplus.android.fbreader.preferences.background;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.BitmapDrawable;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

import org.geometerplus.zlibrary.core.filesystem.ZLFile;
import org.geometerplus.zlibrary.core.resources.ZLResource;
import org.geometerplus.zlibrary.core.util.ZLColor;
import org.geometerplus.zlibrary.ui.android.R;
import org.geometerplus.zlibrary.ui.android.util.ZLAndroidColorUtil;

import org.geometerplus.fbreader.fbreader.options.ColorProfile;

public class BackgroundPreference extends Preference {
	static final String VALUE_KEY = "fbreader.background.value";
	static final String COLOR_KEY = "fbreader.background.color";

	private final ZLResource myResource;
	private final ColorProfile myProfile;
	private final int myRequestCode;

	public BackgroundPreference(Context context, ColorProfile profile, ZLResource resource, int requestCode) {
		super(context);
		setPersistent(false);
		setIconSpaceReserved(false);
		setLayoutResource(R.layout.background_preference);

		myResource = resource;
		myProfile = profile;
		myRequestCode = requestCode;
	}

	@Override
	public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
		super.onBindViewHolder(holder);

		final TextView titleView = (TextView)holder.findViewById(R.id.background_preference_title);
		if (titleView != null) {
			titleView.setText(myResource.getValue());
		}

		final TextView summaryView = (TextView)holder.findViewById(R.id.background_preference_summary);
		final View previewWidget = holder.findViewById(R.id.background_preference_widget);
		final String value = myProfile.WallpaperOption.getValue();
		if (value.length() == 0) {
			if (summaryView != null) {
				summaryView.setText(myResource.getResource("solidColor").getValue());
			}
			if (previewWidget != null) {
				previewWidget.setBackgroundColor(
					ZLAndroidColorUtil.rgb(myProfile.BackgroundOption.getValue())
				);
			}
		} else {
			if (summaryView != null) {
				if (value.startsWith("/")) {
					summaryView.setText(value.substring(value.lastIndexOf("/") + 1));
				} else {
					final String key =
						value.substring(value.lastIndexOf("/") + 1, value.lastIndexOf("."));
					summaryView.setText(myResource.getResource(key).getValue());
				}
			}
			if (previewWidget != null) {
				try {
					previewWidget.setBackground(
						new BitmapDrawable(
							getContext().getResources(),
							ZLFile.createFileByPath(value).getInputStream()
						)
					);
				} catch (Throwable t) {
					// ignore
				}
			}
		}
	}

	@Override
	protected void onClick() {
		final Intent call = new Intent(getContext(), Chooser.class)
			.putExtra(VALUE_KEY, myProfile.WallpaperOption.getValue());

		final ZLColor color = myProfile.BackgroundOption.getValue();
		if (color != null) {
			call.putExtra(COLOR_KEY, ZLAndroidColorUtil.rgb(color));
		}

		if (getContext() instanceof Activity) {
			((Activity)getContext()).startActivityForResult(call, myRequestCode);
		}
	}

	public void update(Intent data) {
		final String value = data.getStringExtra(VALUE_KEY);
		if (value != null) {
			myProfile.WallpaperOption.setValue(value);
		}
		final int color = data.getIntExtra(COLOR_KEY, -1);
		if (color != -1) {
			myProfile.BackgroundOption.setValue(new ZLColor(color));
		}
		notifyChanged();
	}
}
