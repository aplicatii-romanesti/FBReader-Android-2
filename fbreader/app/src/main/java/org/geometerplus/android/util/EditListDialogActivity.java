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

import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.geometerplus.zlibrary.core.resources.ZLResource;
import org.geometerplus.zlibrary.ui.android.R;

public abstract class EditListDialogActivity extends AppCompatActivity {
	public static final int REQ_CODE = 1;

	public interface Key {
		String LIST           = "edit_list.list";
		String ALL_ITEMS_LIST = "edit_list.all_items_list";
		String ACTIVITY_TITLE = "edit_list.title";
	}

	protected ArrayList<String> myEditList;
	private final ArrayList<String> myContextMenuItems = new ArrayList<>();
	protected ZLResource myResource;
	private RecyclerView myRecyclerView;
	private EditListAdapter myAdapter;

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);

		final Intent intent = getIntent();
		myEditList = intent.getStringArrayListExtra(Key.LIST);
		if (myEditList == null) {
			myEditList = new ArrayList<>();
		}
		setTitle(intent.getStringExtra(Key.ACTIVITY_TITLE));
		setResult(RESULT_CANCELED);

		final ZLResource editListResource = ZLResource.resource("dialog").getResource("editList");
		myContextMenuItems.add(editListResource.getResource("edit").getValue());
		myContextMenuItems.add(editListResource.getResource("remove").getValue());
	}

	protected void parseUIElements() {
		myRecyclerView = (RecyclerView)findViewById(android.R.id.list);
		if (myRecyclerView != null) {
			myRecyclerView.setLayoutManager(new LinearLayoutManager(this));
			myRecyclerView.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
		}

		final ZLResource buttonResource = ZLResource.resource("dialog").getResource("button");
		final Button okButton = (Button)findViewById(R.id.edit_dialog_button_ok);
		if (okButton != null) {
			okButton.setText(buttonResource.getResource("ok").getValue());
			okButton.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					setResult(RESULT_OK, new Intent().putExtra(Key.LIST, myEditList));
					finish();
				}
			});
		}
		final Button cancelButton = (Button)findViewById(R.id.edit_dialog_button_cancel);
		if (cancelButton != null) {
			cancelButton.setText(buttonResource.getResource("cancel").getValue());
			cancelButton.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					setResult(RESULT_CANCELED);
					finish();
				}
			});
		}
	}

	protected void setEditListAdapter(EditListAdapter adapter) {
		myAdapter = adapter;
		if (myRecyclerView != null) {
			myRecyclerView.setAdapter(adapter);
		}
	}

	protected EditListAdapter getEditListAdapter() {
		return myAdapter;
	}

	protected void showItemContextMenuDialog(final int position) {
		new AlertDialog.Builder(EditListDialogActivity.this)
			.setTitle(myEditList.get(position))
			.setItems(myContextMenuItems.toArray(new String[0]), new DialogInterface.OnClickListener() {
				public void onClick(DialogInterface dialog, int which) {
					onChooseContextMenu(which, position);
				}
			}).create().show();
	}

	protected abstract void onChooseContextMenu(int index, int itemPosition);

	protected void onClick(int position) {
		showItemContextMenuDialog(position);
	}

	protected void onLongClick(int position) {
		// can be overridden in children
	}

	protected class EditListAdapter extends RecyclerView.Adapter<EditListAdapter.ViewHolder> {
		class ViewHolder extends RecyclerView.ViewHolder {
			final TextView titleView;
			final View deleteButton;

			ViewHolder(@NonNull View itemView) {
				super(itemView);
				titleView = (TextView)itemView.findViewById(R.id.edit_item_title);
				deleteButton = itemView.findViewById(R.id.edit_item_remove);
			}
		}

		@Override
		public int getItemCount() {
			return myEditList.size();
		}

		public String getItem(int position) {
			return myEditList.get(position);
		}

		@NonNull
		@Override
		public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
			final View view = LayoutInflater.from(EditListDialogActivity.this)
				.inflate(R.layout.edit_list_dialog_item, parent, false);
			return new ViewHolder(view);
		}

		@Override
		public void onBindViewHolder(@NonNull final ViewHolder holder, int position) {
			holder.titleView.setText(getItem(position));
			holder.itemView.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					final int pos = holder.getBindingAdapterPosition();
					if (pos != RecyclerView.NO_POSITION) {
						EditListDialogActivity.this.onClick(pos);
					}
				}
			});
			holder.itemView.setOnLongClickListener(new View.OnLongClickListener() {
				@Override
				public boolean onLongClick(View v) {
					final int pos = holder.getBindingAdapterPosition();
					if (pos != RecyclerView.NO_POSITION) {
						EditListDialogActivity.this.onLongClick(pos);
					}
					return true;
				}
			});
		}
	}
}
