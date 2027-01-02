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

import java.util.regex.Pattern;

import android.content.Context;
import android.content.DialogInterface;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.Preference;

import org.geometerplus.zlibrary.core.options.ZLStringOption;
import org.geometerplus.zlibrary.core.resources.ZLResource;
import org.geometerplus.zlibrary.ui.android.R;

public class StringPreference extends Preference {
	public static class Constraint {
		public static final Constraint LENGTH = new Constraint(
			"-{0,1}([0-9]*\\.){0,1}[0-9]+(%|em|ex|px|pt)|",
			"length"
		);
		public static final Constraint POSITIVE_LENGTH = new Constraint(
			"([0-9]*\\.){0,1}[0-9]+(%|em|ex|px|pt)|",
			"positiveLength"
		);
		public static final Constraint PERCENT = new Constraint(
			"([1-9][0-9]{1,2}%)|",
			"percent"
		);

		private final Pattern myPattern;
		public final String HintKey;

		public Constraint(String pattern, String hintKey) {
			myPattern = Pattern.compile(pattern);
			HintKey = hintKey;
		}

		public boolean matches(String text) {
			return myPattern.matcher(text).matches();
		}
	}

	private final ZLStringOption myOption;
	private final Constraint myConstraint;
	private final String myTitle;

	protected StringPreference(Context context, ZLStringOption option, Constraint constraint, ZLResource rootResource, String resourceKey) {
		super(context);
		setPersistent(false);
		setIconSpaceReserved(false);

		myOption = option;
		myConstraint = constraint;
		myTitle = rootResource.getResource(resourceKey).getValue();
		setTitle(myTitle);
		setSummary(option.getValue());
	}

	protected void setValue(String value) {
		setSummary(value);
		myOption.setValue(value);
	}

	@Override
	protected void onClick() {
		final View view = LayoutInflater.from(getContext()).inflate(R.layout.string_preference_dialog, null);
		final EditText editor = (EditText)view.findViewById(R.id.string_preference_editor);
		editor.setText(myOption.getValue());
		final TextView hintView = (TextView)view.findViewById(R.id.string_preference_hint);
		hintView.setText(ZLResource.resource("hint").getResource(myConstraint.HintKey).getValue());

		final ZLResource buttonResource = ZLResource.resource("dialog").getResource("button");
		final AlertDialog dialog = new AlertDialog.Builder(getContext())
			.setTitle(myTitle)
			.setView(view)
			.setPositiveButton(buttonResource.getResource("ok").getValue(), new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int which) {
					setValue(editor.getText().toString());
				}
			})
			.setNegativeButton(buttonResource.getResource("cancel").getValue(), null)
			.create();

		dialog.setOnShowListener(new DialogInterface.OnShowListener() {
			@Override
			public void onShow(DialogInterface d) {
				final Button okButton = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
				if (okButton != null) {
					okButton.setEnabled(myConstraint.matches(editor.getText().toString()));
					editor.addTextChangedListener(new TextWatcher() {
						@Override
						public void beforeTextChanged(CharSequence s, int start, int count, int after) {
						}

						@Override
						public void onTextChanged(CharSequence s, int start, int before, int count) {
						}

						@Override
						public void afterTextChanged(Editable s) {
							okButton.setEnabled(myConstraint.matches(editor.getText().toString()));
						}
					});
				}
			}
		});
		dialog.show();
	}
}
