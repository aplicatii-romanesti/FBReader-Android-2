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
import java.util.Collections;
import java.util.List;

import org.fbreader.util.Pair;

import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.geometerplus.android.util.OrientationUtil;
import org.geometerplus.android.util.UIMessageUtil;
import org.geometerplus.android.util.UIUtil;
import org.geometerplus.android.util.WindowInsetsUtil;

import org.geometerplus.fbreader.tree.FBTree;

import org.geometerplus.android.fbreader.api.FBReaderIntents;
import org.geometerplus.android.fbreader.util.AndroidImageSynchronizer;

public abstract class TreeActivity<T extends FBTree> extends AppCompatActivity {
	private static final String OPEN_TREE_ACTION = FBReaderIntents.ACTION_PREFIX + ".OPEN_TREE";

	public static final String TREE_KEY_KEY = "TreeKey";
	public static final String SELECTED_TREE_KEY_KEY = "SelectedTreeKey";
	public static final String HISTORY_KEY = "HistoryKey";

	public final AndroidImageSynchronizer ImageSynchronizer = new AndroidImageSynchronizer(this);

	private RecyclerView myRecyclerView;
	private TreeAdapter myTreeAdapter;

	private T myCurrentTree;
	// we store the key separately because
	// it will be changed in case of myCurrentTree.removeSelf() call
	private FBTree.Key myCurrentKey;
	private final List<FBTree.Key> myHistory =
		Collections.synchronizedList(new ArrayList<FBTree.Key>());

	// FBReader-Android-2: Dynamic SDK 36+ Predictive Back callback registered only while myHistory is non-empty (T07)
	private boolean myBackCallbackRegistered = false;
	private final OnBackInvokedCallback myBackInvokedCallback = new OnBackInvokedCallback() {
		@Override
		public void onBackInvoked() {
			if (!navigateUpInTree()) {
				finish();
			}
		}
	};

	@Override
	protected void onCreate(Bundle icicle) {
		super.onCreate(icicle);
		Thread.setDefaultUncaughtExceptionHandler(
			new org.geometerplus.zlibrary.ui.android.library.UncaughtExceptionHandler(this)
		);

		myRecyclerView = new RecyclerView(this);
		myRecyclerView.setId(android.R.id.list);
		myRecyclerView.setLayoutManager(new LinearLayoutManager(this));
		myRecyclerView.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
		setContentView(myRecyclerView);

		// FBReader-Android-2: Apply bottom nav-bar/IME and horizontal display-cutout insets on SDK 36+ (T08, T21)
		WindowInsetsUtil.applyListViewInsets(myRecyclerView, false, true);
		updateBackInvokedCallbackState();
	}

	@Override
	protected void onStart() {
		super.onStart();
		OrientationUtil.setOrientation(this, getIntent());
	}

	@Override
	protected void onDestroy() {
		unregisterBackInvokedCallback();
		ImageSynchronizer.clear();

		super.onDestroy();
	}

	public RecyclerView getRecyclerView() {
		return myRecyclerView;
	}

	public void setTreeAdapter(TreeAdapter adapter) {
		myTreeAdapter = adapter;
		if (myRecyclerView != null) {
			myRecyclerView.setAdapter(adapter);
		}
	}

	public TreeAdapter getTreeAdapter() {
		return myTreeAdapter;
	}

	protected void setSelection(int position) {
		if (myRecyclerView != null && position >= 0) {
			myRecyclerView.scrollToPosition(position);
		}
	}

	protected void onTreeItemClick(View view, int position) {
	}

	protected boolean onTreeItemLongClick(View view, int position) {
		return false;
	}

	protected T getCurrentTree() {
		return myCurrentTree;
	}

	@Override
	protected void onNewIntent(final Intent intent) {
		OrientationUtil.setOrientation(this, intent);
		if (OPEN_TREE_ACTION.equals(intent.getAction())) {
			runOnUiThread(new Runnable() {
				public void run() {
					init(intent);
				}
			});
		} else {
			super.onNewIntent(intent);
		}
	}

	protected abstract T getTreeByKey(FBTree.Key key);
	public abstract boolean isTreeSelected(FBTree tree);

	protected boolean isTreeInvisible(FBTree tree) {
		return false;
	}

	protected boolean navigateUpInTree() {
		FBTree parent = null;
		synchronized (myHistory) {
			while (parent == null && !myHistory.isEmpty()) {
				parent = getTreeByKey(myHistory.remove(myHistory.size() - 1));
			}
		}
		if (parent == null && myCurrentTree != null) {
			parent = myCurrentTree.Parent;
		}
		if (parent != null && !isTreeInvisible(parent)) {
			openTree(parent, myCurrentTree, false);
			updateBackInvokedCallbackState();
			return true;
		}
		updateBackInvokedCallbackState();
		return false;
	}

	protected void updateBackInvokedCallbackState() {
		if (isDestroyed()) {
			unregisterBackInvokedCallback();
			return;
		}
		final boolean shouldIntercept;
		synchronized (myHistory) {
			shouldIntercept = !myHistory.isEmpty();
		}
		if (shouldIntercept && !myBackCallbackRegistered) {
			getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
				OnBackInvokedDispatcher.PRIORITY_DEFAULT,
				myBackInvokedCallback
			);
			myBackCallbackRegistered = true;
		} else if (!shouldIntercept && myBackCallbackRegistered) {
			unregisterBackInvokedCallback();
		}
	}

	private void unregisterBackInvokedCallback() {
		if (myBackCallbackRegistered) {
			getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(myBackInvokedCallback);
			myBackCallbackRegistered = false;
		}
	}

	boolean isBackCallbackRegistered() {
		return myBackCallbackRegistered;
	}

	@Override
	public boolean onKeyDown(int keyCode, KeyEvent event) {
		// FBReader-Android-2: Support hardware keyboard Escape without double-firing OnBackInvokedCallback on KEYCODE_BACK (T07)
		if (keyCode == KeyEvent.KEYCODE_ESCAPE && navigateUpInTree()) {
			return true;
		}

		return super.onKeyDown(keyCode, event);
	}

	public void openTree(final FBTree tree) {
		openTree(tree, null, true);
	}

	public void clearHistory() {
		runOnUiThread(new Runnable() {
			public void run() {
				myHistory.clear();
				updateBackInvokedCallbackState();
			}
		});
	}

	protected void onCurrentTreeChanged() {
	}

	protected void openTree(final FBTree tree, final FBTree treeToSelect, final boolean storeInHistory) {
		switch (tree.getOpeningStatus()) {
			case WAIT_FOR_OPEN:
			case ALWAYS_RELOAD_BEFORE_OPENING:
				final String messageKey = tree.getOpeningStatusMessage();
				if (messageKey != null) {
					UIUtil.createExecutor(TreeActivity.this, messageKey).execute(
						new Runnable() {
							public void run() {
								tree.waitForOpening();
							}
						},
						new Runnable() {
							public void run() {
								openTreeInternal(tree, treeToSelect, storeInHistory);
							}
						}
					);
				} else {
					tree.waitForOpening();
					openTreeInternal(tree, treeToSelect, storeInHistory);
				}
				break;
			default:
				openTreeInternal(tree, treeToSelect, storeInHistory);
				break;
		}
	}

	private void setTitleAndSubtitle(Pair<String, String> pair) {
		if (pair.Second != null) {
			setTitle(pair.First + " - " + pair.Second);
		} else {
			setTitle(pair.First);
		}
	}

	@SuppressWarnings("unchecked")
	protected void init(Intent intent) {
		final FBTree.Key key = (FBTree.Key)intent.getSerializableExtra(TREE_KEY_KEY);
		final FBTree.Key selectedKey = (FBTree.Key)intent.getSerializableExtra(SELECTED_TREE_KEY_KEY);
		myCurrentTree = getTreeByKey(key);
		// not myCurrentKey = key because key might be null
		myCurrentKey = myCurrentTree.getUniqueKey();
		final TreeAdapter adapter = getTreeAdapter();
		adapter.replaceAll(myCurrentTree.subtrees(), false);
		setTitleAndSubtitle(myCurrentTree.getTreeTitle());
		final FBTree selectedTree =
			selectedKey != null ? getTreeByKey(selectedKey) : adapter.getFirstSelectedItem();
		final int index = adapter.getIndex(selectedTree);
		if (index != -1) {
			setSelection(index);
			myRecyclerView.post(new Runnable() {
				public void run() {
					setSelection(index);
				}
			});
		}

		myHistory.clear();
		final ArrayList<FBTree.Key> history =
			(ArrayList<FBTree.Key>)intent.getSerializableExtra(HISTORY_KEY);
		if (history != null) {
			myHistory.addAll(history);
		}
		updateBackInvokedCallbackState();
		onCurrentTreeChanged();
	}

	private void openTreeInternal(FBTree tree, FBTree treeToSelect, boolean storeInHistory) {
		switch (tree.getOpeningStatus()) {
			case READY_TO_OPEN:
			case ALWAYS_RELOAD_BEFORE_OPENING:
				if (storeInHistory && !myCurrentKey.equals(tree.getUniqueKey())) {
					myHistory.add(myCurrentKey);
				}
				updateBackInvokedCallbackState();
				onNewIntent(new Intent(this, getClass())
					.setAction(OPEN_TREE_ACTION)
					.putExtra(TREE_KEY_KEY, tree.getUniqueKey())
					.putExtra(
						SELECTED_TREE_KEY_KEY,
						treeToSelect != null ? treeToSelect.getUniqueKey() : null
					)
					.putExtra(HISTORY_KEY, new ArrayList<FBTree.Key>(myHistory))
				);
				break;
			case CANNOT_OPEN:
				UIMessageUtil.showErrorMessage(TreeActivity.this, tree.getOpeningStatusMessage());
				break;
		}
	}
}
