package org.geometerplus.android.util;

import java.time.Duration;

import android.graphics.Insets;
import android.graphics.Rect;
import android.os.Looper;
import android.view.DisplayCutout;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ListView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;

import org.geometerplus.android.fbreader.FBReaderMolitfelnic;
import org.geometerplus.android.fbreader.bookmark.BookmarksActivity;
import org.geometerplus.android.fbreader.library.BookInfoActivity;
import org.geometerplus.fbreader.fbreader.FBReaderApp;
import org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_molitfelnic.R;
import org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_molitfelnic.view.ZLAndroidWidget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies Android 16+ (SDK 36+) Edge-to-Edge WindowInsets & DisplayCutout safe padding
 * across reader canvas, BookInfoActivity, BookmarksActivity, and leak-free focus lifecycle (T08, ADR-0005).
 */
@RunWith(RobolectricTestRunner.class)
public class WindowInsetsEdgeToEdgeTest {

	private static final int TEST_CUTOUT_TOP = 88;
	private static final int TEST_NAV_BOTTOM = 132;

	private static WindowInsets createSyntheticInsets(boolean barsVisible) {
		final Insets cutoutInsets = Insets.of(0, TEST_CUTOUT_TOP, 0, 0);
		final Insets statusInsets = Insets.of(0, TEST_CUTOUT_TOP, 0, 0);
		final Insets navInsets = Insets.of(0, 0, 0, TEST_NAV_BOTTOM);
		final DisplayCutout cutout = new DisplayCutout(
			cutoutInsets,
			null,
			new Rect(480, 0, 600, TEST_CUTOUT_TOP),
			null,
			null
		);
		return new WindowInsets.Builder()
			.setDisplayCutout(cutout)
			.setInsetsIgnoringVisibility(WindowInsets.Type.displayCutout(), cutoutInsets)
			.setInsets(WindowInsets.Type.displayCutout(), cutoutInsets)
			.setInsetsIgnoringVisibility(WindowInsets.Type.statusBars(), statusInsets)
			.setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), navInsets)
			.setInsets(WindowInsets.Type.statusBars(), barsVisible ? statusInsets : Insets.NONE)
			.setInsets(WindowInsets.Type.navigationBars(), barsVisible ? navInsets : Insets.NONE)
			.setVisible(WindowInsets.Type.statusBars(), barsVisible)
			.setVisible(WindowInsets.Type.navigationBars(), barsVisible)
			.build();
	}

	@Test
	public void computeReaderSafeInsetsPreservesCutoutInImmersiveAndIncludesBarsWhenVisible() {
		final WindowInsets immersiveInsets = createSyntheticInsets(false);
		final Insets safeImmersive = WindowInsetsUtil.computeReaderSafeInsets(immersiveInsets, true);
		assertEquals("Immersive mode must still guard top punch-hole cutout", TEST_CUTOUT_TOP, safeImmersive.top);
		assertEquals("Immersive mode should allow full bottom edge when no bottom cutout", 0, safeImmersive.bottom);

		final WindowInsets visibleBarInsets = createSyntheticInsets(true);
		final Insets safeVisible = WindowInsetsUtil.computeReaderSafeInsets(visibleBarInsets, false);
		assertEquals(TEST_CUTOUT_TOP, safeVisible.top);
		assertEquals(TEST_NAV_BOTTOM, safeVisible.bottom);
	}

	@Test
	public void bookInfoActivityAppliesTopAndBottomSystemBarPaddingIdempotently() {
		final WindowInsets insets = createSyntheticInsets(true);
		try (ActivityController<BookInfoActivity> controller =
				 Robolectric.buildActivity(BookInfoActivity.class).create()) {
			final BookInfoActivity activity = controller.get();
			final View root = activity.findViewById(R.id.book_info_root);
			final View scrollView = activity.findViewById(R.id.book_info_scrollview);
			final View buttonPanel = activity.findViewById(R.id.book_info_button_panel);
			assertNotNull(root);
			assertNotNull(scrollView);
			assertNotNull(buttonPanel);

			root.dispatchApplyWindowInsets(insets);
			final int firstBottom = buttonPanel.getPaddingBottom();
			final int firstTop = scrollView.getPaddingTop();
			assertTrue("book_info_button_panel bottom padding must be >= 132, was " + firstBottom, firstBottom >= TEST_NAV_BOTTOM);
			assertTrue("book_info_scrollview top padding must be >= 88, was " + firstTop, firstTop >= TEST_CUTOUT_TOP);

			// Second dispatch must be idempotent (never double-add padding)
			root.dispatchApplyWindowInsets(insets);
			assertEquals(firstBottom, buttonPanel.getPaddingBottom());
			assertEquals(firstTop, scrollView.getPaddingTop());

			controller.destroy();
		}
	}

	@Test
	public void bookmarksActivityAppliesTopCutoutPaddingToTabsAndBottomPaddingToLists() {
		final WindowInsets insets = createSyntheticInsets(true);
		try (ActivityController<BookmarksActivity> controller =
				 Robolectric.buildActivity(BookmarksActivity.class).create()) {
			final BookmarksActivity activity = controller.get();
			final View tabHost = activity.findViewById(R.id.bookmarks_tabhost);
			final ListView thisBookList = activity.findViewById(R.id.bookmarks_this_book);
			assertNotNull(tabHost);
			assertNotNull(thisBookList);

			tabHost.dispatchApplyWindowInsets(insets);
			assertTrue("Bookmarks tabs container top padding must be >= 88, was " + tabHost.getPaddingTop(), tabHost.getPaddingTop() >= TEST_CUTOUT_TOP);
			assertTrue("Bookmarks ListView bottom padding must be >= 132, was " + thisBookList.getPaddingBottom(), thisBookList.getPaddingBottom() >= TEST_NAV_BOTTOM);

			controller.destroy();
		}
	}

	@Test
	public void readerProtectsTopCutoutInImmersiveModeAndLeavesZeroPendingCallbacksOnDestroy() {
		final WindowInsets immersiveInsets = createSyntheticInsets(false);
		try (ActivityController<FBReaderMolitfelnic> controller =
				 Robolectric.buildActivity(FBReaderMolitfelnic.class).create().start().resume()) {
			final FBReaderMolitfelnic activity = controller.get();
			final View root = activity.findViewById(R.id.root_view);
			final ZLAndroidWidget widget = activity.findViewById(R.id.main_view);
			assertNotNull(root);
			assertNotNull(widget);

			// Exercise window focus gain (previously posted leaking 2500ms anonymous Handler Runnable)
			activity.onWindowFocusChanged(true);
			root.dispatchApplyWindowInsets(immersiveInsets);

			assertTrue(
				"ZLAndroidWidget top safe inset must be >= 88 even in immersive mode, was " + widget.getSafeAreaInsets().top,
				widget.getSafeAreaInsets().top >= TEST_CUTOUT_TOP
			);
			final FBReaderApp app = (FBReaderApp)FBReaderApp.Instance();
			assertNotNull(app);
			assertTrue(
				"FBView top margin must include cutout safe inset (>= 88), was " + app.BookTextView.getTopMargin(),
				app.BookTextView.getTopMargin() >= TEST_CUTOUT_TOP
			);

			controller.pause().stop().destroy();
		}

		Shadows.shadowOf(Looper.getMainLooper()).idle();
		assertEquals(
			"Destroying FBReaderMolitfelnic must leave zero pending delayed callbacks on Main Looper",
			Duration.ZERO,
			Shadows.shadowOf(Looper.getMainLooper()).getNextScheduledTaskTime()
		);
	}
}
