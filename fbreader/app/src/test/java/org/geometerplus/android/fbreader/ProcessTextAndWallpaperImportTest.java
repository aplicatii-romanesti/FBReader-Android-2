package org.geometerplus.android.fbreader;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import android.app.Application;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowContentResolver;
import org.robolectric.shadows.ShadowToast;

import org.geometerplus.android.fbreader.dict.DictionaryUtil;
import org.geometerplus.android.fbreader.preferences.background.Chooser;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies T20:
 * 1. Dictionary lookup uses standard Android {@link Intent#ACTION_PROCESS_TEXT} with graceful
 *    {@link ActivityNotFoundException} handling (replacing legacy Lingvo/Paragon JARs).
 * 2. SAF custom wallpaper import copies a {@code content://} PNG stream into
 *    {@code <filesDir>/Wallpapers/}.
 * 3. Zero legacy {@code .jar} files remain under {@code fbreader/app/libs/} or
 *    {@code fbreader/common/libs/}, and retired third-party modules are absent.
 */
@RunWith(RobolectricTestRunner.class)
public class ProcessTextAndWallpaperImportTest {

	public static class RecordingActivity extends FBReaderMainActivity {
		Intent lastStartedIntent;
		boolean throwActivityNotFound;

		@Override
		public void startActivity(Intent intent) {
			lastStartedIntent = intent;
			if (throwActivityNotFound) {
				throw new ActivityNotFoundException("No handler for ACTION_PROCESS_TEXT");
			}
		}

		@Override
		public void hideDictionarySelection() {
		}
	}

	@Test
	public void openTextInDictionaryFiresActionProcessTextForSingleWordAndPhrase() {
		try (ActivityController<RecordingActivity> controller =
				 Robolectric.buildActivity(RecordingActivity.class).create()) {
			final RecordingActivity activity = controller.get();
			final AtomicBoolean outlined = new AtomicBoolean(false);

			DictionaryUtil.openTextInDictionary(
				activity,
				"\"Rugăciune,\"",
				true,
				10,
				50,
				new Runnable() {
					@Override
					public void run() {
						outlined.set(true);
					}
				}
			);

			assertNotNull("Expected ACTION_PROCESS_TEXT intent to be launched", activity.lastStartedIntent);
			assertEquals(Intent.ACTION_PROCESS_TEXT, activity.lastStartedIntent.getAction());
			assertEquals("text/plain", activity.lastStartedIntent.getType());
			assertEquals(
				"Rugăciune",
				activity.lastStartedIntent.getStringExtra(Intent.EXTRA_PROCESS_TEXT)
			);
			assertTrue(
				activity.lastStartedIntent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
			);
			assertTrue("Expected outliner runnable to run on successful launch", outlined.get());

			// Multi-word phrase preserves internal whitespace
			activity.lastStartedIntent = null;
			DictionaryUtil.openTextInDictionary(activity, "  Doamne miluiește  ", false, 10, 50, null);
			assertNotNull(activity.lastStartedIntent);
			assertEquals(
				"Doamne miluiește",
				activity.lastStartedIntent.getStringExtra(Intent.EXTRA_PROCESS_TEXT)
			);
		}
	}

	@Test
	public void openTextInDictionaryHandlesMissingHandlerGracefully() {
		try (ActivityController<RecordingActivity> controller =
				 Robolectric.buildActivity(RecordingActivity.class).create()) {
			final RecordingActivity activity = controller.get();
			activity.throwActivityNotFound = true;
			final AtomicBoolean outlined = new AtomicBoolean(false);

			DictionaryUtil.openTextInDictionary(
				activity,
				"Psaltirea",
				true,
				0,
				20,
				new Runnable() {
					@Override
					public void run() {
						outlined.set(true);
					}
				}
			);

			assertNotNull(activity.lastStartedIntent);
			assertEquals(Intent.ACTION_PROCESS_TEXT, activity.lastStartedIntent.getAction());
			assertFalse("Outliner should not run when startActivity throws ActivityNotFoundException", outlined.get());
			assertNotNull("Fallback toast should be shown when no handler is installed", ShadowToast.getTextOfLatestToast());
		}
	}

	@Test
	public void safWallpaperImportCopiesContentUriPngIntoAppPrivateWallpapersDir() throws Exception {
		final Application app = ApplicationProvider.getApplicationContext();
		final Uri contentUri = Uri.parse("content://com.example.documents/document/parchment.png");
		final byte[] fakePng = new byte[] {
			(byte)0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
			0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
		};

		final ShadowContentResolver shadowResolver = Shadows.shadowOf(app.getContentResolver());
		shadowResolver.registerInputStream(contentUri, new ByteArrayInputStream(fakePng));

		final Intent pickerIntent = Chooser.createWallpaperPickerIntent();
		assertEquals(Intent.ACTION_OPEN_DOCUMENT, pickerIntent.getAction());
		assertTrue(pickerIntent.hasCategory(Intent.CATEGORY_OPENABLE));
		assertEquals("image/*", pickerIntent.getType());

		final File imported = Chooser.importWallpaper(app, contentUri);
		assertNotNull("Expected wallpaper import to succeed", imported);
		assertTrue("Imported wallpaper file must exist", imported.isFile());
		assertEquals(
			new File(app.getFilesDir(), "Wallpapers").getCanonicalFile(),
			imported.getParentFile().getCanonicalFile()
		);
		assertTrue("Expected .png extension on imported wallpaper", imported.getName().endsWith(".png"));
		assertArrayEquals(fakePng, Files.readAllBytes(imported.toPath()));
	}

	@Test
	public void zeroLegacyJarsAndRetiredThirdPartyModulesRemain() throws Exception {
		final Path repoRoot = findRepoRoot();
		final List<String> remainingJars = new ArrayList<String>();
		for (String libsRel : new String[] { "fbreader/app/libs", "fbreader/common/libs" }) {
			final Path libsDir = repoRoot.resolve(libsRel);
			if (Files.isDirectory(libsDir)) {
				try (Stream<Path> walk = Files.walk(libsDir)) {
					walk.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".jar"))
						.forEach(p -> remainingJars.add(repoRoot.relativize(p).toString()));
				}
			}
		}
		assertTrue("No legacy .jar files may remain under app/libs or common/libs: " + remainingJars, remainingJars.isEmpty());
		assertFalse(
			"third-party/drag-sort-listview must be deleted",
			Files.exists(repoRoot.resolve("third-party/drag-sort-listview"))
		);
		assertFalse(
			"third-party/android-filechooser must be deleted",
			Files.exists(repoRoot.resolve("third-party/android-filechooser"))
		);
		assertTrue(
			"gradle/libs.versions.toml must exist",
			Files.isRegularFile(repoRoot.resolve("gradle/libs.versions.toml"))
		);
	}

	private static Path findRepoRoot() {
		Path cur = Paths.get(System.getProperty("user.dir")).toAbsolutePath();
		while (cur != null) {
			if (Files.isRegularFile(cur.resolve("settings.gradle")) && Files.isDirectory(cur.resolve("fbreader"))) {
				return cur;
			}
			cur = cur.getParent();
		}
		throw new AssertionError("Could not locate repository root from " + System.getProperty("user.dir"));
	}
}
