package org.geometerplus.android.fbreader.tree;

import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;

import org.geometerplus.fbreader.tree.FBTree;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Verifies TreeActivity dynamic Predictive Back registration, subtree pop behavior,
 * and root-level passthrough unregistration on Android 16+ (T07, ADR-0005).
 */
@RunWith(RobolectricTestRunner.class)
public class TreeActivityBackNavigationTest {

	public static final class StubTree extends FBTree {
		private final String myId;
		private final String myName;

		StubTree(String id, String name) {
			super();
			myId = id;
			myName = name;
		}

		StubTree(StubTree parent, String id, String name) {
			super(parent);
			myId = id;
			myName = name;
		}

		@Override
		public String getName() {
			return myName;
		}

		@Override
		public String getSummary() {
			return "";
		}

		@Override
		protected String getStringId() {
			return myId;
		}
	}

	public static final class TestTreeActivity extends TreeActivity<StubTree> {
		StubTree rootTree;
		StubTree subFolder;
		StubTree deepFolder;

		@Override
		protected void onCreate(Bundle icicle) {
			super.onCreate(icicle);
			rootTree = new StubTree("root", "Biblioteca");
			subFolder = new StubTree(rootTree, "slujbe", "Slujbe");
			deepFolder = new StubTree(subFolder, "vecernie", "Vecernie");

			new TreeAdapter(this) {
				@Override
				public View getView(int position, View convertView, ViewGroup parent) {
					final TextView view = convertView instanceof TextView
						? (TextView)convertView
						: new TextView(TestTreeActivity.this);
					view.setText(getItem(position).getName());
					return view;
				}
			};
			init(getIntent());
		}

		@Override
		protected StubTree getTreeByKey(FBTree.Key key) {
			if (key == null) {
				return rootTree;
			}
			final FBTree found = rootTree.getSubtree(key.Id);
			if (found instanceof StubTree) {
				return (StubTree)found;
			}
			if (deepFolder.getUniqueKey().equals(key)) {
				return deepFolder;
			}
			if (subFolder.getUniqueKey().equals(key)) {
				return subFolder;
			}
			return rootTree;
		}

		@Override
		public boolean isTreeSelected(FBTree tree) {
			return false;
		}
	}

	@Test
	public void predictiveBackRegistersInSubtreesPopsToParentAndUnregistersAtRoot() {
		final Intent startIntent = new Intent();
		try (ActivityController<TestTreeActivity> controller =
				 Robolectric.buildActivity(TestTreeActivity.class, startIntent).create().start().resume()) {
			final TestTreeActivity activity = controller.get();
			Shadows.shadowOf(Looper.getMainLooper()).idle();

			// At root with empty history: must NOT intercept back so system predictive back plays natively
			assertEquals(activity.rootTree, activity.getCurrentTree());
			assertFalse("Callback must not be registered at root", activity.isBackCallbackRegistered());

			// Navigate into Slujbe/ -> history non-empty -> callback MUST register
			activity.openTree(activity.subFolder);
			Shadows.shadowOf(Looper.getMainLooper()).idle();
			assertEquals(activity.subFolder, activity.getCurrentTree());
			assertTrue("Callback must be registered inside subfolder", activity.isBackCallbackRegistered());

			// Navigate deeper into Slujbe/Vecernie/
			activity.openTree(activity.deepFolder);
			Shadows.shadowOf(Looper.getMainLooper()).idle();
			assertEquals(activity.deepFolder, activity.getCurrentTree());
			assertTrue("Callback must remain registered in nested subfolder", activity.isBackCallbackRegistered());

			// First back pops deepFolder -> subFolder without finishing Activity
			assertTrue("navigateUpInTree must consume back inside deepFolder", activity.navigateUpInTree());
			Shadows.shadowOf(Looper.getMainLooper()).idle();
			assertFalse("Activity must not finish when popping subfolder", activity.isFinishing());
			assertEquals(activity.subFolder, activity.getCurrentTree());
			assertTrue("Callback must remain registered while history still has root", activity.isBackCallbackRegistered());

			// Second back pops subFolder -> rootTree and unregisters callback
			assertTrue("navigateUpInTree must consume back inside subFolder", activity.navigateUpInTree());
			Shadows.shadowOf(Looper.getMainLooper()).idle();
			assertFalse("Activity must not finish when popping to root", activity.isFinishing());
			assertEquals(activity.rootTree, activity.getCurrentTree());
			assertFalse("Callback must be unregistered upon returning to root", activity.isBackCallbackRegistered());

			// Navigating back in and calling clearHistory() must immediately unregister
			activity.openTree(activity.subFolder);
			Shadows.shadowOf(Looper.getMainLooper()).idle();
			assertTrue(activity.isBackCallbackRegistered());
			activity.clearHistory();
			Shadows.shadowOf(Looper.getMainLooper()).idle();
			assertFalse("clearHistory() must unregister Predictive Back callback", activity.isBackCallbackRegistered());

			controller.pause().stop().destroy();
			assertFalse("onDestroy() must unregister Predictive Back callback", activity.isBackCallbackRegistered());
		}
	}
}
