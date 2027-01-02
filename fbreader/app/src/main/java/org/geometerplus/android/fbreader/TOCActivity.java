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

package org.geometerplus.android.fbreader;

import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.fbreader.util.android.ViewUtil;

import org.geometerplus.zlibrary.core.application.ZLApplication;
import org.geometerplus.zlibrary.core.resources.ZLResource;
import org.geometerplus.zlibrary.core.tree.ZLTree;

import org.geometerplus.zlibrary.ui.android.R;

import org.geometerplus.fbreader.bookmodel.TOCTree;
import org.geometerplus.fbreader.fbreader.FBReaderApp;

import org.geometerplus.android.util.OrientationUtil;
import org.geometerplus.android.util.WindowInsetsUtil;

public class TOCActivity extends AppCompatActivity {
	private TOCAdapter myAdapter;
	private ZLTree<?> mySelectedItem;

	@Override
	protected void onCreate(Bundle bundle) {
		super.onCreate(bundle);

		Thread.setDefaultUncaughtExceptionHandler(
			new org.geometerplus.zlibrary.ui.android.library.UncaughtExceptionHandler(this)
		);

		supportRequestWindowFeature(Window.FEATURE_NO_TITLE);

		final RecyclerView recyclerView = new RecyclerView(this);
		recyclerView.setId(android.R.id.list);
		recyclerView.setLayoutManager(new LinearLayoutManager(this));
		recyclerView.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
		setContentView(recyclerView);

		// FBReader-Android-2: Apply SDK 36+ system-bar & display-cutout insets to TOC RecyclerView (T08, T21)
		WindowInsetsUtil.applyListViewInsets(recyclerView, true, false);

		final FBReaderApp fbreader = (FBReaderApp)ZLApplication.Instance();
		if (fbreader == null || fbreader.Model == null) {
			finish();
			return;
		}
		final TOCTree root = fbreader.Model.TOCTree;
		myAdapter = new TOCAdapter(recyclerView, root);
		final TOCTree treeToSelect = fbreader.getCurrentTOCElement();
		myAdapter.selectItem(treeToSelect);
		mySelectedItem = treeToSelect;
	}

	@Override
	protected void onStart() {
		super.onStart();
		OrientationUtil.setOrientation(this, getIntent());
	}

	@Override
	protected void onNewIntent(Intent intent) {
		super.onNewIntent(intent);
		OrientationUtil.setOrientation(this, intent);
	}

	private final class TOCAdapter extends ZLTreeAdapter {
		TOCAdapter(RecyclerView parent, TOCTree root) {
			super(parent, root);
		}

		@Override
		protected View createItemView(ViewGroup parent) {
			return LayoutInflater.from(parent.getContext()).inflate(R.layout.toc_tree_item, parent, false);
		}

		@Override
		protected void bindItemView(View view, ZLTree<?> rawTree) {
			final TOCTree tree = (TOCTree)rawTree;
			view.setBackgroundColor(tree == mySelectedItem ? 0x40808080 : 0);
			setIcon(ViewUtil.findImageView(view, R.id.toc_tree_item_icon), tree);
			ViewUtil.findTextView(view, R.id.toc_tree_item_text).setText(tree.getText());
		}

		@Override
		protected boolean onTreeItemLongClick(final ZLTree<?> rawTree, View anchorView) {
			final TOCTree tree = (TOCTree)rawTree;
			if (!tree.hasChildren()) {
				return false;
			}
			final ZLResource resource = ZLResource.resource("tocView");
			final String[] items = new String[] {
				resource.getResource(isOpen(tree) ? "collapseTree" : "expandTree").getValue(),
				resource.getResource("readText").getValue()
			};
			new AlertDialog.Builder(TOCActivity.this)
				.setTitle(tree.getText())
				.setItems(items, new DialogInterface.OnClickListener() {
					@Override
					public void onClick(DialogInterface dialog, int which) {
						if (which == 0) {
							runTreeItem(tree);
						} else if (which == 1) {
							openBookText(tree);
						}
					}
				})
				.show();
			return true;
		}

		void openBookText(TOCTree tree) {
			final TOCTree.Reference reference = tree.getReference();
			if (reference != null) {
				finish();
				final FBReaderApp fbreader = (FBReaderApp)ZLApplication.Instance();
				fbreader.addInvisibleBookmark();
				fbreader.BookTextView.gotoPosition(reference.ParagraphIndex, 0, 0);
				fbreader.showBookTextView();
				fbreader.storePosition();
			}
		}

		@Override
		protected boolean runTreeItem(ZLTree<?> tree) {
			if (super.runTreeItem(tree)) {
				return true;
			}
			openBookText((TOCTree)tree);
			return true;
		}
	}
}
