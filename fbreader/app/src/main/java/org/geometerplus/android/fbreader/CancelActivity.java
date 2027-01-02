/*
 * Copyright (C) 2010-2017 FBReader.ORG Limited <contact@fbreader.org>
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

package org.geometerplus.android.fbreader;

import java.util.ArrayList;
import java.util.List;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.fbreader.util.android.ViewUtil;

import org.geometerplus.zlibrary.ui.android.R;

import org.geometerplus.fbreader.fbreader.options.CancelMenuHelper;

import org.geometerplus.android.fbreader.api.FBReaderIntents;
import org.geometerplus.android.fbreader.libraryService.BookCollectionShadow;
import org.geometerplus.android.util.WindowInsetsUtil;

public class CancelActivity extends AppCompatActivity {
	public static String ACTIONS_KEY = "fbreader.cancel.actions";

	private final BookCollectionShadow myCollection = new BookCollectionShadow();
	private final List<CancelMenuHelper.ActionDescription> myActions = new ArrayList<>();
	private RecyclerView myRecyclerView;

	@Override
	protected void onCreate(Bundle icicle) {
		super.onCreate(icicle);
		supportRequestWindowFeature(Window.FEATURE_NO_TITLE);

		myRecyclerView = new RecyclerView(this);
		myRecyclerView.setId(android.R.id.list);
		myRecyclerView.setLayoutManager(new LinearLayoutManager(this));
		myRecyclerView.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
		setContentView(myRecyclerView);
		WindowInsetsUtil.applyListViewInsets(myRecyclerView, false, false);

		myActions.clear();
		final Intent intent = getIntent();
		@SuppressWarnings("unchecked")
		final List<CancelMenuHelper.ActionDescription> actions = intent != null
			? (List<CancelMenuHelper.ActionDescription>)intent.getSerializableExtra(ACTIONS_KEY)
			: null;
		if (actions != null) {
			myActions.addAll(actions);
		}
	}

	@Override
	protected void onStart() {
		super.onStart();
		if (!myActions.isEmpty()) {
			myRecyclerView.setAdapter(new ActionListAdapter(myActions));
		} else {
			myCollection.bindToService(this, new Runnable() {
				public void run() {
					if (isFinishing() || isDestroyed()) {
						return;
					}
					myActions.clear();
					myActions.addAll(new CancelMenuHelper().getActionsList(myCollection));
					myRecyclerView.setAdapter(new ActionListAdapter(myActions));
				}
			});
		}
	}

	@Override
	protected void onDestroy() {
		myCollection.unbind();
		super.onDestroy();
	}

	private class ActionListAdapter extends RecyclerView.Adapter<ActionListAdapter.ViewHolder> {
		private final List<CancelMenuHelper.ActionDescription> myItems;

		class ViewHolder extends RecyclerView.ViewHolder {
			final TextView titleView;
			final TextView summaryView;

			ViewHolder(@NonNull View itemView) {
				super(itemView);
				titleView = ViewUtil.findTextView(itemView, R.id.cancel_item_title);
				summaryView = ViewUtil.findTextView(itemView, R.id.cancel_item_summary);
			}
		}

		ActionListAdapter(List<CancelMenuHelper.ActionDescription> actions) {
			myItems = new ArrayList<>(actions);
		}

		@Override
		public int getItemCount() {
			return myItems.size();
		}

		@NonNull
		@Override
		public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
			final View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.cancel_item, parent, false);
			return new ViewHolder(view);
		}

		@Override
		public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
			final CancelMenuHelper.ActionDescription item = myItems.get(position);
			holder.titleView.setText(item.Title);
			if (item.Summary != null) {
				holder.summaryView.setVisibility(View.VISIBLE);
				holder.summaryView.setText(item.Summary);
				holder.titleView.setLayoutParams(new LinearLayout.LayoutParams(
					LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
				));
			} else {
				holder.summaryView.setVisibility(View.GONE);
				holder.titleView.setLayoutParams(new LinearLayout.LayoutParams(
					LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT
				));
			}
			holder.itemView.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					final Intent data = new Intent();
					data.putExtra(FBReaderIntents.Key.TYPE, item.Type.name());
					if (item instanceof CancelMenuHelper.BookmarkDescription) {
						FBReaderIntents.putBookmarkExtra(
							data, ((CancelMenuHelper.BookmarkDescription)item).getBookmark()
						);
					}
					setResult(RESULT_FIRST_USER, data);
					finish();
				}
			});
		}
	}
}
