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

import android.content.Context;

import androidx.preference.EditTextPreference;
import androidx.preference.Preference;

import org.geometerplus.zlibrary.core.resources.ZLResource;

public abstract class ZLStringPreference extends EditTextPreference {
	private String myValue;

	protected ZLStringPreference(Context context, ZLResource rootResource, String resourceKey) {
		super(context);
		setPersistent(false);
		setIconSpaceReserved(false);

		final ZLResource resource = rootResource.getResource(resourceKey);
		setTitle(resource.getValue());
		setDialogTitle(resource.getValue());
		final ZLResource buttonResource = ZLResource.resource("dialog").getResource("button");
		setPositiveButtonText(buttonResource.getResource("ok").getValue());
		setNegativeButtonText(buttonResource.getResource("cancel").getValue());

		setOnPreferenceChangeListener(new OnPreferenceChangeListener() {
			@Override
			public boolean onPreferenceChange(Preference preference, Object newValue) {
				setValue(newValue != null ? newValue.toString() : "");
				return false;
			}
		});
	}

	protected void setValue(String value) {
		setSummary(value);
		setText(value);
		myValue = value;
	}

	protected final String getValue() {
		return myValue;
	}
}
