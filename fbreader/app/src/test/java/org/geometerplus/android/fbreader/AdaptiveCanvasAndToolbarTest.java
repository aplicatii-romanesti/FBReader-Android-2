package org.geometerplus.android.fbreader;

import java.util.List;

import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.os.Looper;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;

import org.geometerplus.zlibrary.core.library.ZLibrary;
import org.geometerplus.zlibrary.core.view.ZLView;
import org.geometerplus.zlibrary.ui.android.R;
import org.geometerplus.zlibrary.ui.android.library.ZLAndroidLibrary;
import org.geometerplus.zlibrary.ui.android.view.BitmapManagerImpl;

import org.geometerplus.fbreader.fbreader.ActionCode;
import org.geometerplus.fbreader.fbreader.FBReaderApp;
import org.geometerplus.fbreader.fbreader.options.ViewOptions;

import org.geometerplus.android.fbreader.api.MenuNode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies Epic 4 / T19 (ADR-0005):
 * <ul>
 *   <li>{@link BitmapManagerImpl} safely clamps {@code (0, 0)} resize events to {@code >= 1px}
 *       without throwing {@link IllegalArgumentException} and allocates {@link Bitmap.Config#ARGB_8888}.</li>
 *   <li>{@link MenuData} and {@link ZLAndroidLibrary} hide orientation locks on {@code sw >= 600dp}
 *       and update live window metrics dynamically on foldable/window resizes.</li>
 *   <li>{@link ShowMenuAction} toggles the in-window translucent {@link ReaderToolbarOverlay},
 *       which dismisses cleanly via {@link FBReader}'s Predictive Back stack.</li>
 * </ul>
 */
@RunWith(RobolectricTestRunner.class)
public class AdaptiveCanvasAndToolbarTest {

	@Test
	public void bitmapManagerHandlesZeroSizeAndAllocatesArgb8888() {
		final BitmapManagerImpl manager = new BitmapManagerImpl(null);

		// Phone portrait
		manager.setSize(1080, 2400);
		final Bitmap phoneBitmap = manager.getBitmap(ZLView.PageIndex.current);
		assertNotNull(phoneBitmap);
		assertEquals(1080, phoneBitmap.getWidth());
		assertEquals(2400, phoneBitmap.getHeight());
		assertEquals(Bitmap.Config.ARGB_8888, phoneBitmap.getConfig());

		// Transient 0px split-screen drag must NOT throw IllegalArgumentException
		manager.setSize(0, 0);
		assertEquals(1, manager.getWidth());
		assertEquals(1, manager.getHeight());
		final Bitmap zeroSafeBitmap = manager.getBitmap(ZLView.PageIndex.current);
		assertNotNull(zeroSafeBitmap);
		assertEquals(1, zeroSafeBitmap.getWidth());
		assertEquals(1, zeroSafeBitmap.getHeight());
		assertEquals(Bitmap.Config.ARGB_8888, zeroSafeBitmap.getConfig());

		// Unfolded foldable / tablet canvas
		manager.setSize(2208, 1840);
		final Bitmap unfoldedBitmap = manager.getBitmap(ZLView.PageIndex.current);
		assertNotNull(unfoldedBitmap);
		assertEquals(2208, unfoldedBitmap.getWidth());
		assertEquals(1840, unfoldedBitmap.getHeight());
		assertEquals(Bitmap.Config.ARGB_8888, unfoldedBitmap.getConfig());
	}

	@Test
	public void orientationLockMenuIsHiddenOnLargeScreensAndMetricsUpdateLive() {
		final Configuration phoneConfig = new Configuration();
		phoneConfig.smallestScreenWidthDp = 411;
		assertTrue(ZLAndroidLibrary.isOrientationLockAllowed(phoneConfig));
		assertTrue(
			"Phone (411dp) must include screenOrientation submenu",
			containsNodeCode(MenuData.topLevelNodes(phoneConfig), "screenOrientation")
		);

		final Configuration tabletConfig = new Configuration();
		tabletConfig.smallestScreenWidthDp = 700;
		assertFalse(ZLAndroidLibrary.isOrientationLockAllowed(tabletConfig));
		assertFalse(
			"Large screen (700dp) must hide screenOrientation submenu",
			containsNodeCode(MenuData.topLevelNodes(tabletConfig), "screenOrientation")
		);

		// Live WindowMetrics updates on foldable unfold refresh ViewOptions responsive defaults
		final ZLAndroidLibrary zlibrary = (ZLAndroidLibrary)ZLibrary.Instance();
		assertNotNull(zlibrary);

		// Folded phone: 1080x2400 @ 420dpi -> diagonal^2 / dpi^2 ~ 39.2 < 42 (single-column default)
		zlibrary.updateWindowSize(1080, 2400, 420);
		assertEquals(1080, zlibrary.getWidthInPixels());
		assertEquals(2400, zlibrary.getHeightInPixels());
		assertEquals(420, zlibrary.getDisplayDPI());

		final ViewOptions options = new ViewOptions();
		options.refreshDefaultMetrics();
		assertFalse("Compact phone dimensions should default to single-column view", options.TwoColumnView.getValue());

		// Unfolded foldable: 2208x1840 @ 374dpi -> diagonal^2 / dpi^2 ~ 59.0 >= 42 (two-column default)
		zlibrary.updateWindowSize(2208, 1840, 374);
		assertEquals(2208, zlibrary.getWidthInPixels());
		assertEquals(1840, zlibrary.getHeightInPixels());
		assertEquals(374, zlibrary.getDisplayDPI());

		options.refreshDefaultMetrics();
		assertTrue("Unfolded foldable dimensions should update TwoColumnView default to true", options.TwoColumnView.getValue());
	}

	@Test
	public void showMenuActionTogglesInWindowToolbarAndDismissesOnPredictiveBack() {
		try (ActivityController<FBReader> controller =
				 Robolectric.buildActivity(FBReader.class).create().start().resume()) {
			final FBReader activity = controller.get();
			final FBReaderApp app = (FBReaderApp)FBReaderApp.Instance();
			assertNotNull("FBReaderApp must be initialized", app);
			Shadows.shadowOf(Looper.getMainLooper()).idle();

			final View overlay = activity.findViewById(R.id.reader_toolbar_overlay);
			assertNotNull("Reader overlay toolbar view must be inflated", overlay);
			assertEquals(View.GONE, overlay.getVisibility());
			assertFalse(activity.isReaderToolbarVisible());

			// Trigger ShowMenuAction -> overlay becomes visible & registers Predictive Back interception
			app.runAction(ActionCode.SHOW_MENU);
			Shadows.shadowOf(Looper.getMainLooper()).idle();

			assertEquals(View.VISIBLE, overlay.getVisibility());
			assertTrue("Reader toolbar overlay must be visible after SHOW_MENU", activity.isReaderToolbarVisible());
			assertTrue("Visible toolbar must intercept Predictive Back", activity.shouldInterceptBack());
			assertTrue("Predictive Back callback must be registered", activity.isBackCallbackRegistered());

			// Predictive Back consumes the event and dismisses the overlay without finishing Activity
			assertTrue("handleReaderBackInvoked must dismiss visible toolbar", activity.handleReaderBackInvoked());
			Shadows.shadowOf(Looper.getMainLooper()).idle();

			assertEquals(View.GONE, overlay.getVisibility());
			assertFalse("Reader toolbar overlay must be dismissed on Back", activity.isReaderToolbarVisible());
			assertFalse("FBReader Activity must not finish when dismissing overlay toolbar", activity.isFinishing());

			// Triggering ShowMenuAction twice toggles open then closed cleanly
			app.runAction(ActionCode.SHOW_MENU);
			assertTrue(activity.isReaderToolbarVisible());
			app.runAction(ActionCode.SHOW_MENU);
			assertFalse(activity.isReaderToolbarVisible());

			controller.pause().stop().destroy();
		}
	}

	private static boolean containsNodeCode(List<MenuNode> nodes, String code) {
		for (MenuNode node : nodes) {
			if (code.equals(node.Code)) {
				return true;
			}
		}
		return false;
	}
}
