package org.geometerplus.android.fbreader;

import java.lang.reflect.Field;
import java.util.List;

import android.app.Application;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.shadows.ShadowApplication;

import org.geometerplus.android.fbreader.api.ApiListener;
import org.geometerplus.android.fbreader.api.ApiServerImplementation;
import org.geometerplus.android.fbreader.api.FBReaderIntents;
import org.geometerplus.android.fbreader.config.ConfigInterface;
import org.geometerplus.android.fbreader.config.ConfigService;
import org.geometerplus.android.fbreader.libraryService.LibraryService;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

/**
 * Verifies IPC broadcast package scoping, absence of ghost DataService/SyncService lifecycle calls,
 * and hardened receiver / manifest boundaries (T06, T20, ADR-0004).
 */
@RunWith(RobolectricTestRunner.class)
public class IpcAndManifestSecurityTest {

	private static final String DATA_SERVICE_CLASS = "org.geometerplus.android.fbreader.httpd.DataService";
	private static final String SYNC_SERVICE_CLASS = "org.geometerplus.android.fbreader.sync.SyncService";

	@Test
	public void sqliteConfigBroadcastsAreScopedToDefaultPackage() throws Exception {
		final Application app = ApplicationProvider.getApplicationContext();
		final ShadowApplication shadowApp = Shadows.shadowOf(app);
		shadowApp.clearBroadcastIntents();

		final ServiceController<ConfigService> controller =
			Robolectric.buildService(ConfigService.class).create();
		try {
			final IBinder binder = controller.get().onBind(new Intent(FBReaderIntents.Action.CONFIG_SERVICE));
			assertNotNull(binder);
			final ConfigInterface config = ConfigInterface.Stub.asInterface(binder);
			config.setValue("TestGroup", "TestOption", "TestValue");

			final Intent changeIntent = findBroadcastByAction(
				shadowApp.getBroadcastIntents(),
				FBReaderIntents.Event.CONFIG_OPTION_CHANGE
			);
			assertNotNull("CONFIG_OPTION_CHANGE broadcast must be emitted", changeIntent);
			assertEquals(
				"CONFIG_OPTION_CHANGE must be scoped to FBReaderIntents.DEFAULT_PACKAGE",
				FBReaderIntents.DEFAULT_PACKAGE,
				changeIntent.getPackage()
			);
			assertEquals("TestGroup", changeIntent.getStringExtra("group"));
			assertEquals("TestOption", changeIntent.getStringExtra("name"));
			assertEquals("TestValue", changeIntent.getStringExtra("value"));
		} finally {
			controller.destroy();
		}
	}

	@Test
	public void apiServerSendEventBroadcastIsScopedToDefaultPackage() {
		final Application app = ApplicationProvider.getApplicationContext();
		final ShadowApplication shadowApp = Shadows.shadowOf(app);
		shadowApp.clearBroadcastIntents();

		ApiServerImplementation.sendEvent(app, ApiListener.EVENT_READ_MODE_OPENED);

		final Intent apiIntent = findBroadcastByAction(
			shadowApp.getBroadcastIntents(),
			FBReaderIntents.Action.API_CALLBACK
		);
		assertNotNull("API_CALLBACK broadcast must be emitted", apiIntent);
		assertEquals(
			"API_CALLBACK must be scoped to FBReaderIntents.DEFAULT_PACKAGE",
			FBReaderIntents.DEFAULT_PACKAGE,
			apiIntent.getPackage()
		);
	}

	@Test
	public void libraryServiceAndReaderHoldNoGhostDataServiceConnections() {
		for (Field field : LibraryService.class.getDeclaredFields()) {
			assertFalse(
				"LibraryService must not hold a DataService.Connection field",
				field.getType().getName().startsWith(DATA_SERVICE_CLASS)
			);
		}
		for (Field field : FBReader.class.getDeclaredFields()) {
			assertFalse(
				"FBReader must not hold a DataService.Connection field",
				field.getType().getName().startsWith(DATA_SERVICE_CLASS)
			);
		}
	}

	@Test
	public void readerActivityDoesNotBindDataServiceOrStartSyncService() {
		final Application app = ApplicationProvider.getApplicationContext();
		final ShadowApplication shadowApp = Shadows.shadowOf(app);
		shadowApp.clearStartedServices();

		try (ActivityController<FBReader> controller =
				 Robolectric.buildActivity(FBReader.class).create().start().resume()) {
			for (ServiceConnection conn : shadowApp.getBoundServiceConnections()) {
				assertFalse(
					"FBReader must not bind ghost DataService.Connection",
					conn.getClass().getName().startsWith(DATA_SERVICE_CLASS)
				);
			}

			Intent started;
			while ((started = shadowApp.getNextStartedService()) != null) {
				final String className = started.getComponent() != null
					? started.getComponent().getClassName()
					: "";
				final String action = started.getAction() != null ? started.getAction() : "";
				assertFalse(
					"FBReader must not start ghost SyncService",
					SYNC_SERVICE_CLASS.equals(className)
						|| FBReaderIntents.Action.SYNC_START.equals(action)
						|| FBReaderIntents.Action.SYNC_QUICK_SYNC.equals(action)
				);
				assertNotEquals(
					"FBReader must not start ghost DataService",
					DATA_SERVICE_CLASS,
					className
				);
			}
			assertNull(shadowApp.getNextStartedService());

			controller.pause().stop().destroy();
		}

		// Verify onPause also did not start SyncService
		Intent afterPause;
		while ((afterPause = shadowApp.getNextStartedService()) != null) {
			final String action = afterPause.getAction() != null ? afterPause.getAction() : "";
			assertNotEquals(
				"onPause must not start SyncService quickSync",
				FBReaderIntents.Action.SYNC_QUICK_SYNC,
				action
			);
		}
	}

	private static Intent findBroadcastByAction(List<Intent> broadcasts, String action) {
		Intent match = null;
		for (Intent intent : broadcasts) {
			if (action.equals(intent.getAction())) {
				match = intent;
			}
		}
		return match;
	}
}
