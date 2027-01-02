package org.geometerplus.android.fbreader;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Process;
import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import org.geometerplus.zlibrary.core.library.ZLibrary;
import org.geometerplus.zlibrary.core.options.Config;
import org.geometerplus.zlibrary.core.view.ZLView;
import org.geometerplus.zlibrary.ui.android.R;
import org.geometerplus.zlibrary.ui.android.library.ZLAndroidLibrary;
import org.geometerplus.zlibrary.ui.android.view.BitmapManagerImpl;

import org.geometerplus.fbreader.fbreader.ActionCode;
import org.geometerplus.fbreader.fbreader.FBReaderApp;

import org.geometerplus.android.fbreader.config.InProcessConfig;
import org.geometerplus.android.fbreader.libraryService.BookCollectionShadow;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Connected-device instrumentation tests for Epic 4 (T18 & T19):
 * <ul>
 *   <li>Single-process consolidation (only default app process active during reader & library bind).</li>
 *   <li>Synchronous {@link InProcessConfig} and in-process {@link BookCollectionShadow} fast-path
 *       against real {@code LibraryService} + {@code libNativeFormats-v4.so}.</li>
 *   <li>Live {@link ZLAndroidLibrary} WindowMetrics, {@link Bitmap.Config#ARGB_8888} / 0px canvas safety,
 *       and translucent in-window {@link ReaderToolbarOverlay} toggle + Predictive Back dismissal.</li>
 * </ul>
 */
@RunWith(AndroidJUnit4.class)
public class Epic4SingleProcessAndAdaptiveUiAndroidTest {

	@Test
	public void inProcessConfigAndLibraryServiceFastPathRunInSingleProcess() throws Exception {
		final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

		final Config config = Config.Instance();
		assertNotNull("Config.Instance() must be initialized synchronously", config);
		assertTrue("Config must be InProcessConfig", config instanceof InProcessConfig);
		assertTrue("Config.isInitialized() must be true", config.isInitialized());

		final BookCollectionShadow shadow = new BookCollectionShadow();
		final CountDownLatch boundLatch = new CountDownLatch(1);
		final AtomicBoolean fastPath = new AtomicBoolean(false);
		try {
			InstrumentationRegistry.getInstrumentation().runOnMainSync(new Runnable() {
				@Override
				public void run() {
					shadow.bindToService(context, new Runnable() {
						@Override
						public void run() {
							fastPath.set(shadow.isUsingLocalFastPath());
							boundLatch.countDown();
						}
					});
				}
			});
			assertTrue("LibraryService must bind within 10s", boundLatch.await(10, TimeUnit.SECONDS));
			assertTrue("BookCollectionShadow must use in-process LocalLibraryInterface fast-path", fastPath.get());

			final ActivityManager am = (ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
			if (am != null && am.getRunningAppProcesses() != null) {
				final String pkg = context.getPackageName();
				int myPkgProcesses = 0;
				for (ActivityManager.RunningAppProcessInfo info : am.getRunningAppProcesses()) {
					if (info.processName != null && info.processName.startsWith(pkg)) {
						assertEquals(
							"Unexpected extra process spawned: " + info.processName,
							pkg,
							info.processName
						);
						assertEquals(Process.myPid(), info.pid);
						myPkgProcesses++;
					}
				}
				assertEquals("Exactly 1 app process must be running", 1, myPkgProcesses);
			}
		} finally {
			InstrumentationRegistry.getInstrumentation().runOnMainSync(new Runnable() {
				@Override
				public void run() {
					shadow.unbind();
				}
			});
		}
	}

	@Test
	public void readerLiveWindowMetricsArgb8888CanvasAndOverlayToolbarWorkOnDevice() {
		try (ActivityScenario<FBReader> scenario = ActivityScenario.launch(FBReader.class)) {
			scenario.onActivity(new ActivityScenario.ActivityAction<FBReader>() {
				@Override
				public void perform(FBReader activity) {
					final ZLAndroidLibrary zlibrary = (ZLAndroidLibrary)ZLibrary.Instance();
					assertNotNull(zlibrary);
					assertTrue("Live WindowMetrics width must be > 0", zlibrary.getWidthInPixels() > 0);
					assertTrue("Live WindowMetrics height must be > 0", zlibrary.getHeightInPixels() > 0);
					assertTrue("Live WindowMetrics DPI must be > 0", zlibrary.getDisplayDPI() > 0);

					// Verify BitmapManagerImpl 0px clamp and ARGB_8888 on real Android Graphics stack
					final BitmapManagerImpl bm = new BitmapManagerImpl(null);
					bm.setSize(0, 0);
					final Bitmap b0 = bm.getBitmap(ZLView.PageIndex.current);
					assertEquals(1, b0.getWidth());
					assertEquals(1, b0.getHeight());
					assertEquals(Bitmap.Config.ARGB_8888, b0.getConfig());

					final FBReaderApp app = (FBReaderApp)FBReaderApp.Instance();
					assertNotNull(app);

					final View overlay = activity.findViewById(R.id.reader_toolbar_overlay);
					assertNotNull(overlay);
					assertEquals(View.GONE, overlay.getVisibility());

					app.runAction(ActionCode.SHOW_MENU);
					assertEquals(View.VISIBLE, overlay.getVisibility());
					assertTrue(activity.isReaderToolbarVisible());
					assertTrue(activity.shouldInterceptBack());

					assertTrue(activity.handleReaderBackInvoked());
					assertEquals(View.GONE, overlay.getVisibility());
					assertFalse(activity.isReaderToolbarVisible());
					assertFalse(activity.isFinishing());
				}
			});
		}
	}
}
