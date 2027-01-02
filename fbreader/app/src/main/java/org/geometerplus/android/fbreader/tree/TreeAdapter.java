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

package org.geometerplus.android.fbreader.tree;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.geometerplus.fbreader.tree.FBTree;

public abstract class TreeAdapter extends RecyclerView.Adapter<TreeAdapter.ViewHolder> {
	public static class ViewHolder extends RecyclerView.ViewHolder {
		public ViewHolder(@NonNull View itemView) {
			super(itemView);
		}
	}

	private final TreeActivity<?> myActivity;
	private final List<FBTree> myItems;

	protected TreeAdapter(TreeActivity<?> activity) {
		myActivity = activity;
		myItems = Collections.synchronizedList(new ArrayList<FBTree>());
		activity.setTreeAdapter(this);
	}

	protected TreeActivity<?> getActivity() {
		return myActivity;
	}

	public void remove(final FBTree item) {
		myActivity.runOnUiThread(new Runnable() {
			public void run() {
				myItems.remove(item);
				notifyDataSetChanged();
			}
		});
	}

	public void add(final FBTree item) {
		myActivity.runOnUiThread(new Runnable() {
			public void run() {
				myItems.add(item);
				notifyDataSetChanged();
			}
		});
	}

	public void add(final int index, final FBTree item) {
		myActivity.runOnUiThread(new Runnable() {
			public void run() {
				myItems.add(index, item);
				notifyDataSetChanged();
			}
		});
	}

	public void replaceAll(final Collection<FBTree> items, final boolean invalidateViews) {
		myActivity.runOnUiThread(new Runnable() {
			public void run() {
				synchronized (myItems) {
					myItems.clear();
					myItems.addAll(items);
				}
				notifyDataSetChanged();
			}
		});
	}

	@Override
	public int getItemCount() {
		return myItems.size();
	}

	public int getCount() {
		return myItems.size();
	}

	public FBTree getItem(int position) {
		return myItems.get(position);
	}

	@Override
	public long getItemId(int position) {
		return position;
	}

	public int getIndex(FBTree item) {
		return myItems.indexOf(item);
	}

	public FBTree getFirstSelectedItem() {
		synchronized (myItems) {
			for (FBTree t : myItems) {
				if (myActivity.isTreeSelected(t)) {
					return t;
				}
			}
		}
		return null;
	}

	protected abstract View createItemView(ViewGroup parent);

	protected abstract void bindItemView(View view, FBTree tree, int position);

	@NonNull
	@Override
	public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
		return new ViewHolder(createItemView(parent));
	}

	@Override
	public void onBindViewHolder(@NonNull final ViewHolder holder, int position) {
		final FBTree tree = getItem(position);
		bindItemView(holder.itemView, tree, position);
		holder.itemView.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				final int pos = holder.getBindingAdapterPosition();
				if (pos != RecyclerView.NO_POSITION) {
					myActivity.onTreeItemClick(v, pos);
				}
			}
		});
		holder.itemView.setOnLongClickListener(new View.OnLongClickListener() {
			@Override
			public boolean onLongClick(View v) {
				final int pos = holder.getBindingAdapterPosition();
				return pos != RecyclerView.NO_POSITION && myActivity.onTreeItemLongClick(v, pos);
			}
		});
	}
}
