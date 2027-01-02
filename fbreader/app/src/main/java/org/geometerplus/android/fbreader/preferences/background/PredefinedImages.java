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

import java.util.List;

import android.content.Intent;
import android.graphics.drawable.BitmapDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.geometerplus.zlibrary.core.filesystem.ZLFile;
import org.geometerplus.zlibrary.core.resources.ZLResource;
import org.geometerplus.zlibrary.ui.android.R;

import org.geometerplus.fbreader.fbreader.WallpapersUtil;

public class PredefinedImages extends AppCompatActivity {
	private final ZLResource myResource = ZLResource.resource("Preferences").getResource("colors").getResource("background");

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setTitle(myResource.getValue());

		final RecyclerView recyclerView = new RecyclerView(this);
		recyclerView.setId(android.R.id.list);
		recyclerView.setLayoutManager(new LinearLayoutManager(this));
		recyclerView.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
		setContentView(recyclerView);

		recyclerView.setAdapter(new PredefinedImagesAdapter(WallpapersUtil.predefinedWallpaperFiles()));
	}

	private class PredefinedImagesAdapter extends RecyclerView.Adapter<PredefinedImagesAdapter.ViewHolder> {
		private final List<ZLFile> myFiles;

		class ViewHolder extends RecyclerView.ViewHolder {
			final TextView titleView;
			final View previewWidget;

			ViewHolder(@NonNull View itemView) {
				super(itemView);
				titleView = (TextView)itemView.findViewById(R.id.background_predefined_item_title);
				previewWidget = itemView.findViewById(R.id.background_predefined_item_preview);
			}
		}

		PredefinedImagesAdapter(List<ZLFile> files) {
			myFiles = files;
		}

		@Override
		public int getItemCount() {
			return myFiles.size();
		}

		@NonNull
		@Override
		public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
			final View view = LayoutInflater.from(parent.getContext())
				.inflate(R.layout.background_predefined_item, parent, false);
			return new ViewHolder(view);
		}

		@Override
		public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
			final ZLFile file = myFiles.get(position);
			final String name = file.getShortName();
			final int dotIndex = name.indexOf('.');
			final String key = dotIndex > 0 ? name.substring(0, dotIndex) : name;
			holder.titleView.setText(myResource.getResource(key).getValue());
			try {
				holder.previewWidget.setBackground(
					new BitmapDrawable(getResources(), file.getInputStream())
				);
			} catch (Throwable ignored) {
			}
			holder.itemView.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					setResult(RESULT_OK, new Intent().putExtra(
						BackgroundPreference.VALUE_KEY,
						file.getPath()
					));
					finish();
				}
			});
		}
	}
}
