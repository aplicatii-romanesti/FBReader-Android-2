/*
 * Copyright (C) 2007-2017 FBReader.ORG Limited <contact@fbreader.org>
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

package org.geometerplus.android.util;

import java.util.ArrayList;

import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import org.geometerplus.zlibrary.core.resources.ZLResource;
import org.geometerplus.zlibrary.ui.android.R;

public class EditTagsDialogActivity extends EditListDialogActivity {
	public static final int REQ_CODE = 1;

	private static final String TAG_NAME_FILTER = "[\\p{L}0-9_\\-& ]*";
	private AutoCompleteTextView myInputField;
	private int myEditPosition = -1;

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.edit_tags_dialog);

		myResource = ZLResource.resource("dialog").getResource("editTags");

		final Intent intent = getIntent();
		ArrayList<String> allTagsList = intent.getStringArrayListExtra(Key.ALL_ITEMS_LIST);
		if (allTagsList == null) {
			allTagsList = new ArrayList<>();
		}

		myInputField = (AutoCompleteTextView)findViewById(R.id.edit_tags_input_field);
		myInputField.setHint(myResource.getResource("addTag").getValue());
		myInputField.setOnEditorActionListener(new TextView.OnEditorActionListener() {
			public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
				if (actionId == EditorInfo.IME_ACTION_DONE) {
					addTag(myInputField.getText().toString(), myEditPosition);
					myInputField.setText("");
					myEditPosition = -1;
					return false;
				}
				return true;
			}
		});
		myInputField.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, allTagsList));

		parseUIElements();
		setEditListAdapter(new TagsAdapter());
		setResult(RESULT_CANCELED);
	}

	private void addTag(String tag, int position) {
		if (tag.length() != 0) {
			final String[] tags = tag.split(",");
			if (position < 0) {
				for (String s : tags) {
					s = s.trim();
					if (!myEditList.contains(s) && s.matches(TAG_NAME_FILTER)) {
						myEditList.add(s);
					}
				}
			} else {
				final String s = tags[0].trim();
				if (s.matches(TAG_NAME_FILTER)) {
					myEditList.set(position, s);
				}
			}
			if (getEditListAdapter() != null) {
				getEditListAdapter().notifyDataSetChanged();
			}
		}
	}

	@Override
	protected void onChooseContextMenu(int index, int itemPosition) {
		switch (index) {
			case 0:
				editTag(itemPosition);
				break;
			case 1:
				showTagRemoveDialog(itemPosition);
				break;
		}
	}

	private void editTag(int position) {
		myEditPosition = position;
		final String s = getEditListAdapter().getItem(position);
		myInputField.setText(s);
		myInputField.setSelection(myInputField.getText().length());
		myInputField.requestFocus();
		final InputMethodManager imm = (InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
		if (imm != null) {
			imm.showSoftInput(myInputField, InputMethodManager.SHOW_IMPLICIT);
		}
	}

	private class TagsAdapter extends EditListAdapter {
		@Override
		public void onBindViewHolder(@NonNull final ViewHolder holder, int position) {
			super.onBindViewHolder(holder, position);
			holder.deleteButton.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					final int pos = holder.getBindingAdapterPosition();
					if (pos != RecyclerView.NO_POSITION) {
						showTagRemoveDialog(pos);
					}
				}
			});
		}
	}

	protected void showTagRemoveDialog(final int index) {
		if (index < 0 || index >= myEditList.size() || myResource == null) {
			return;
		}

		final ZLResource resource = myResource.getResource("removeTag");
		final ZLResource buttonResource = ZLResource.resource("dialog").getResource("button");
		new AlertDialog.Builder(EditTagsDialogActivity.this)
			.setCancelable(false)
			.setTitle(resource.getValue())
			.setMessage(resource.getResource("message").getValue().replace("%s", myEditList.get(index)))
			.setPositiveButton(buttonResource.getResource("yes").getValue(), new DialogInterface.OnClickListener() {
				public void onClick(DialogInterface dialog, int id) {
					myEditList.remove(index);
					if (getEditListAdapter() != null) {
						getEditListAdapter().notifyDataSetChanged();
					}
				}
			})
			.setNegativeButton(buttonResource.getResource("cancel").getValue(), null)
			.create().show();
	}
}
