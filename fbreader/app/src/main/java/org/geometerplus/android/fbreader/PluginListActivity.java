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

import java.lang.reflect.Field;
import java.util.LinkedList;
import java.util.List;

import org.xml.sax.Attributes;
import org.xml.sax.helpers.DefaultHandler;

import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.fbreader.util.android.ViewUtil;

import org.geometerplus.zlibrary.core.filesystem.ZLFile;
import org.geometerplus.zlibrary.core.resources.ZLResource;
import org.geometerplus.zlibrary.core.util.XmlUtil;
import org.geometerplus.zlibrary.ui.android.R;

import org.geometerplus.android.util.PackageUtil;
import org.geometerplus.android.util.WindowInsetsUtil;

public class PluginListActivity extends AppCompatActivity {
	private final ZLResource myResource = ZLResource.resource("plugins");

	@Override
	protected void onCreate(Bundle icicle) {
		super.onCreate(icicle);
		setTitle(myResource.getValue());

		final RecyclerView recyclerView = new RecyclerView(this);
		recyclerView.setId(android.R.id.list);
		recyclerView.setLayoutManager(new LinearLayoutManager(this));
		recyclerView.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
		setContentView(recyclerView);
		WindowInsetsUtil.applyListViewInsets(recyclerView, false, false);

		recyclerView.setAdapter(new PluginListAdapter());
	}

	private static class Plugin {
		final String Id;
		final String PackageName;

		Plugin(String id, String packageName) {
			Id = id;
			PackageName = packageName;
		}
	}

	private class Reader extends DefaultHandler {
		final PackageManager myPackageManager = getPackageManager();
		final List<Plugin> myPlugins;

		Reader(List<Plugin> plugins) {
			myPlugins = plugins;
		}

		@Override
		public void startElement(String uri, String localName, String qName, Attributes attributes) {
			if ("plugin".equals(localName)) {
				final String id = attributes.getValue("id");
				final String packageName = attributes.getValue("package");
				try {
					myPackageManager.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES);
				} catch (PackageManager.NameNotFoundException e) {
					myPlugins.add(new Plugin(id, packageName));
				}
			}
		}
	}

	private class PluginListAdapter extends RecyclerView.Adapter<PluginListAdapter.ViewHolder> {
		private final List<Plugin> myPlugins = new LinkedList<>();

		class ViewHolder extends RecyclerView.ViewHolder {
			final ImageView iconView;
			final TextView titleView;
			final TextView summaryView;

			ViewHolder(@NonNull View itemView) {
				super(itemView);
				iconView = (ImageView)itemView.findViewById(R.id.plugin_item_icon);
				titleView = ViewUtil.findTextView(itemView, R.id.plugin_item_title);
				summaryView = ViewUtil.findTextView(itemView, R.id.plugin_item_summary);
			}
		}

		PluginListAdapter() {
			XmlUtil.parseQuietly(
				ZLFile.createFileByPath("default/plugins.xml"),
				new Reader(myPlugins)
			);
		}

		@Override
		public int getItemCount() {
			return myPlugins.isEmpty() ? 1 : myPlugins.size();
		}

		@NonNull
		@Override
		public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
			final View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.plugin_item, parent, false);
			return new ViewHolder(view);
		}

		@Override
		public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
			final Plugin plugin = myPlugins.isEmpty() ? null : myPlugins.get(position);
			if (plugin != null) {
				final ZLResource resource = myResource.getResource(plugin.Id);
				holder.titleView.setText(resource.getValue());
				holder.summaryView.setVisibility(View.VISIBLE);
				holder.summaryView.setText(resource.getResource("summary").getValue());
				holder.iconView.setVisibility(View.VISIBLE);
				int iconId = R.drawable.fbreader;
				try {
					final Field f = R.drawable.class.getField("plugin_" + plugin.Id);
					iconId = f.getInt(R.drawable.class);
				} catch (Throwable t) {
					t.printStackTrace();
				}
				holder.iconView.setImageResource(iconId);
				holder.itemView.setOnClickListener(new View.OnClickListener() {
					@Override
					public void onClick(View v) {
						finish();
						PackageUtil.installFromMarket(PluginListActivity.this, plugin.PackageName);
					}
				});
			} else {
				final ZLResource resource = myResource.getResource("noMorePlugins");
				holder.titleView.setText(resource.getValue());
				holder.summaryView.setVisibility(View.GONE);
				holder.iconView.setVisibility(View.GONE);
				holder.itemView.setOnClickListener(null);
			}
		}
	}
}
