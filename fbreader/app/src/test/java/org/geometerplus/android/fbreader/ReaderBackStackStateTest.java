package org.geometerplus.android.fbreader;

import android.os.Looper;
import android.view.KeyEvent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;

import org.geometerplus.fbreader.fbreader.ActionCode;
import org.geometerplus.fbreader.fbreader.FBReaderApp;
import org.geometerplus.fbreader.fbreader.options.CancelMenuHelper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies FBReaderMolitfelnic Predictive Back priority order (T07, ADR-0005):
 * 1. Dismiss open PopupPanel first,
 * 2. Jump back from footnote/internal link view second,
 * 3. Intercept for CancelMenu only when multiple cancel actions exist; unregister at root otherwise.
 */
@RunWith(RobolectricTestRunner.class)
public class ReaderBackStackStateTest {

	@Test
	public void readerBackPriorityOrderAndRootPassthrough() throws Exception {
		try (ActivityController<FBReaderMolitfelnic> controller =
				 Robolectric.buildActivity(FBReaderMolitfelnic.class).create().start().resume()) {
			final FBReaderMolitfelnic activity = controller.get();
			final FBReaderApp app = (FBReaderApp)FBReaderApp.Instance();
			assertNotNull("FBReaderApp must be initialized", app);
			Shadows.shadowOf(Looper.getMainLooper()).idle();

			// Disable cancel menu items so only "Close" remains -> root should NOT intercept back
			final CancelMenuHelper helper = new CancelMenuHelper();
			helper.ShowLibraryItemOption.setValue(false);
			helper.ShowSearchLocalLibraryItemOption.setValue(false);
			helper.ShowPreviousBookItemOption.setValue(false);
			helper.ShowPositionItemsOption.setValue(false);
			app.keyBindings().getOption(KeyEvent.KEYCODE_BACK, false).setValue(ActionCode.SHOW_CANCEL_MENU);
			activity.updateBackInvokedCallbackState();

			assertFalse(
				"Single-action cancel menu (Close only) must not intercept back",
				activity.shouldInterceptBack()
			);
			assertFalse(
				"Callback must be unregistered when no popup/jump/cancel menu exists",
				activity.isBackCallbackRegistered()
			);

			// 1. Showing a popup must register interception and Back must hide the popup first
			app.showPopup(TextSearchPopup.ID);
			Shadows.shadowOf(Looper.getMainLooper()).idle();
			assertNotNull(app.getActivePopup());
			assertTrue("Active popup must trigger back interception", activity.shouldInterceptBack());
			assertTrue("Callback must be registered while popup is visible", activity.isBackCallbackRegistered());

			assertTrue("handleReaderBackInvoked must consume back to hide popup", activity.handleReaderBackInvoked());
			Shadows.shadowOf(Looper.getMainLooper()).idle();
			assertNull("Popup must be dismissed on back", app.getActivePopup());
			assertFalse("Activity must not finish after dismissing popup", activity.isFinishing());
			assertFalse("Callback must unregister once popup closes at root", activity.isBackCallbackRegistered());

			// 2. Switching to FootnoteView makes canJumpBack() == true; Back must jump back to BookTextView
			final java.lang.reflect.Method setView =
				org.geometerplus.zlibrary.core.application.ZLApplication.class.getDeclaredMethod(
					"setView",
					org.geometerplus.zlibrary.core.view.ZLView.class
				);
			setView.setAccessible(true);
			setView.invoke(app, app.FootnoteView);
			Shadows.shadowOf(Looper.getMainLooper()).idle();
			assertTrue("FootnoteView must report canJumpBack() == true", app.canJumpBack());
			assertTrue("canJumpBack() must trigger back interception", activity.shouldInterceptBack());
			assertTrue("Callback must register when canJumpBack() is true", activity.isBackCallbackRegistered());

			assertTrue("handleReaderBackInvoked must consume back for jumpBack()", activity.handleReaderBackInvoked());
			Shadows.shadowOf(Looper.getMainLooper()).idle();
			assertEquals("jumpBack() must restore BookTextView", app.BookTextView, app.getTextView());
			assertFalse("canJumpBack() must be false after returning to BookTextView", app.canJumpBack());
			assertFalse("Callback must unregister once back at root", activity.isBackCallbackRegistered());

			// 3. Re-enabling CancelMenu items (multi-action) must re-register interception
			helper.ShowLibraryItemOption.setValue(true);
			activity.updateBackInvokedCallbackState();
			assertTrue("Multi-action CancelMenu must intercept back", activity.shouldInterceptBack());
			assertTrue("Callback must register for multi-action CancelMenu", activity.isBackCallbackRegistered());

			// 4. Binding Back key to ActionCode.EXIT must unregister callback for native Predictive Back-to-Home
			app.keyBindings().getOption(KeyEvent.KEYCODE_BACK, false).setValue(ActionCode.EXIT);
			activity.updateBackInvokedCallbackState();
			assertFalse("EXIT binding must allow native Predictive Back passthrough", activity.shouldInterceptBack());
			assertFalse("Callback must unregister for EXIT binding", activity.isBackCallbackRegistered());

			// Restore defaults
			app.keyBindings().getOption(KeyEvent.KEYCODE_BACK, false).setValue(ActionCode.SHOW_CANCEL_MENU);
			helper.ShowLibraryItemOption.setValue(true);
			helper.ShowSearchLocalLibraryItemOption.setValue(true);

			controller.pause().stop().destroy();
			assertFalse("onDestroy() must unregister callback", activity.isBackCallbackRegistered());
		}
	}
}
