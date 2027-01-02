package org.geometerplus.android.fbreader;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.os.StrictMode;

import androidx.core.content.FileProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;

import org.geometerplus.fbreader.book.Book;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies FBUtil.shareBook() uses scoped FileProvider content:// URIs with read URI grants
 * instead of file:// URIs that crash with FileUriExposedException on Android 7+/16+ (T05, ADR-0004).
 */
@RunWith(RobolectricTestRunner.class)
public class FBUtilShareBookTest {

	private StrictMode.VmPolicy previousVmPolicy;
	private ActivityController<Activity> activityController;
	private Activity activity;

	@Before
	public void setUp() throws Exception {
		clearFileProviderCache();
		previousVmPolicy = StrictMode.getVmPolicy();
		StrictMode.setVmPolicy(
			new StrictMode.VmPolicy.Builder()
				.detectFileUriExposure()
				.penaltyDeath()
				.build()
		);
		activityController = Robolectric.buildActivity(Activity.class).create();
		activity = activityController.get();
	}

	@After
	public void tearDown() throws Exception {
		Shadows.shadowOf(Looper.getMainLooper()).idle();
		StrictMode.setVmPolicy(previousVmPolicy);
		if (activityController != null) {
			activityController.destroy();
		}
		clearFileProviderCache();
	}

	private static void clearFileProviderCache() throws Exception {
		// Robolectric assigns a fresh dataDir per test method while FileProvider.sCache is static.
		final Field cacheField = FileProvider.class.getDeclaredField("sCache");
		cacheField.setAccessible(true);
		final Object cache = cacheField.get(null);
		if (cache instanceof Map) {
			((Map<?, ?>)cache).clear();
		}
	}

	@Test
	public void shareBookUsesScopedFileProviderContentUriWithReadGrant() throws Exception {
		final File booksDir = new File(activity.getFilesDir(), "Books/Slujbe");
		assertTrue(booksDir.mkdirs() || booksDir.isDirectory());
		final File epubFile = new File(booksDir, "TestBook.epub");
		try (FileOutputStream fos = new FileOutputStream(epubFile)) {
			fos.write("PK\003\004dummy-epub".getBytes(StandardCharsets.UTF_8));
		}

		final Book book = new Book(1L, epubFile.getAbsolutePath(), "Test Book", "utf-8", "ro");
		// Verify FileProvider resolves the URI directly before exercising FBUtil.shareBook
		final Uri resolved = androidx.core.content.FileProvider.getUriForFile(
			activity,
			activity.getPackageName() + ".fileprovider",
			epubFile
		);
		assertNotNull(resolved);
		FBUtil.shareBook(activity, book);

		final Intent chooserIntent = Shadows.shadowOf(activity).getNextStartedActivity();
		assertNotNull("shareBook must launch a chooser intent", chooserIntent);
		assertEquals(Intent.ACTION_CHOOSER, chooserIntent.getAction());

		final Intent innerIntent = chooserIntent.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
		assertNotNull("Chooser must wrap an ACTION_SEND intent", innerIntent);
		assertEquals(Intent.ACTION_SEND, innerIntent.getAction());
		assertEquals("Test Book", innerIntent.getStringExtra(Intent.EXTRA_SUBJECT));

		final Uri streamUri = innerIntent.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
		assertNotNull("EXTRA_STREAM URI must be set", streamUri);
		assertEquals("content", streamUri.getScheme());
		assertEquals(activity.getPackageName() + ".fileprovider", streamUri.getAuthority());
		assertTrue(
			"URI path should be scoped under /books/ and end with TestBook.epub, was: " + streamUri.getPath(),
			streamUri.getPath() != null && streamUri.getPath().endsWith("/Slujbe/TestBook.epub")
		);
		assertTrue(
			"FLAG_GRANT_READ_URI_PERMISSION must be set on inner ACTION_SEND intent",
			(innerIntent.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0
		);
		assertNotNull("ClipData should carry the shared URI for Android Sharesheet", innerIntent.getClipData());
		assertEquals(streamUri, innerIntent.getClipData().getItemAt(0).getUri());
	}

	@Test
	public void shareBookOutsideConfiguredPathsFailsGracefullyWithoutCrashing() throws Exception {
		final File outsideFile = File.createTempFile("outside_fileprovider", ".epub");
		try {
			final Book book = new Book(2L, outsideFile.getAbsolutePath(), "Outside Book", "utf-8", "ro");
			FBUtil.shareBook(activity, book);
			assertNull(
				"Out-of-scope file must not launch a share intent or crash",
				Shadows.shadowOf(activity).getNextStartedActivity()
			);
		} finally {
			//noinspection ResultOfMethodCallIgnored
			outsideFile.delete();
		}
	}
}
