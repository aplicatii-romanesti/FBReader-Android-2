package org.geometerplus.android.fbreader;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowContentResolver;

import org.geometerplus.fbreader.Paths;
import org.geometerplus.zlibrary.core.filesystem.ZLFile;
import org.geometerplus.zlibrary.core.filesystem.ZLPhysicalFile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for zero-permission SAF ExternalBookImporter:
 * 1. Normal import & SHA-256 deduplication preserving bookmarks/storage
 * 2. Path traversal & NUL/control-byte sanitization defense
 * 3. Non-destructive coexistence with BundledBooksSyncManager upgrade sync (T17, ADR-0004).
 */
@RunWith(RobolectricTestRunner.class)
public class ExternalBookImporterTest {

	private static final String TEST_AUTHORITY = "org.fbreader.open.test.saf.provider";

	public static class MockSafProvider extends ContentProvider {
		static final Map<String, String> DISPLAY_NAMES = new HashMap<>();
		static final Map<String, String> MIME_TYPES = new HashMap<>();
		static final Map<String, byte[]> PAYLOADS = new HashMap<>();

		@Override
		public boolean onCreate() {
			return true;
		}

		@Override
		public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
			final String key = uri.toString();
			final MatrixCursor cursor = new MatrixCursor(new String[] {
				OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE
			});
			final String name = DISPLAY_NAMES.get(key);
			final byte[] payload = PAYLOADS.get(key);
			if (name != null || payload != null) {
				cursor.addRow(new Object[] {
					name, payload != null ? (long)payload.length : 0L
				});
			}
			return cursor;
		}

		@Override
		public String getType(Uri uri) {
			return MIME_TYPES.get(uri.toString());
		}

		@Override
		public ParcelFileDescriptor openFile(Uri uri, String mode) {
			throw new UnsupportedOperationException();
		}

		@Override
		public Uri insert(Uri uri, ContentValues values) {
			throw new UnsupportedOperationException();
		}

		@Override
		public int delete(Uri uri, String selection, String[] selectionArgs) {
			throw new UnsupportedOperationException();
		}

		@Override
		public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
			throw new UnsupportedOperationException();
		}
	}

	private Context context;
	private ShadowContentResolver shadowResolver;
	private byte[] introEpubBytes;

	@Before
	public void setUp() throws Exception {
		context = ApplicationProvider.getApplicationContext();
		Paths.init(context);
		MockSafProvider.DISPLAY_NAMES.clear();
		MockSafProvider.MIME_TYPES.clear();
		MockSafProvider.PAYLOADS.clear();

		Robolectric.buildContentProvider(MockSafProvider.class).create(TEST_AUTHORITY);
		shadowResolver = Shadows.shadowOf(context.getContentResolver());

		// Clean Imported directory before each test
		final File importedDir = ExternalBookImporter.getImportedDirectory(context);
		deleteRecursively(importedDir);
		assertTrue(importedDir.mkdirs());

		// Read bundled intro-ro.epub bytes from APK assets
		try (InputStream is = context.getAssets().open("data/intro/intro-ro.epub")) {
			introEpubBytes = is.readAllBytes();
		}
		assertTrue("intro-ro.epub asset must be non-empty", introEpubBytes.length > 0);
	}

	@After
	public void tearDown() {
		MockSafProvider.DISPLAY_NAMES.clear();
		MockSafProvider.MIME_TYPES.clear();
		MockSafProvider.PAYLOADS.clear();
	}

	private Uri registerMockUri(String path, String displayName, String mimeType, byte[] data) {
		final Uri uri = Uri.parse("content://" + TEST_AUTHORITY + "/" + path);
		MockSafProvider.DISPLAY_NAMES.put(uri.toString(), displayName);
		MockSafProvider.MIME_TYPES.put(uri.toString(), mimeType);
		MockSafProvider.PAYLOADS.put(uri.toString(), data);
		shadowResolver.registerInputStreamSupplier(uri, () -> new ByteArrayInputStream(data));
		return uri;
	}

	private static void deleteRecursively(File f) {
		if (f == null || !f.exists()) {
			return;
		}
		if (f.isDirectory()) {
			final File[] children = f.listFiles();
			if (children != null) {
				for (File child : children) {
					deleteRecursively(child);
				}
			}
		}
		//noinspection ResultOfMethodCallIgnored
		f.delete();
	}

	@Test
	public void importFromContentUriWritesOnceDeduplicatesOnSecondImportAndProducesZLPhysicalFile() throws Exception {
		final Uri uri1 = registerMockUri("doc/1", "MySampleBook.epub", "application/epub+zip", introEpubBytes);
		final Uri uri2 = registerMockUri("doc/2", "MySampleBook_copy.epub", "application/epub+zip", introEpubBytes);

		final File importedDir = ExternalBookImporter.getImportedDirectory(context);
		final ExternalBookImporter.ImportResult first = ExternalBookImporter.importFromUriSync(context, uri1);
		assertFalse("First import must not be flagged as deduplicated", first.deduplicated);
		assertTrue("Imported file must exist", first.file.isFile());
		assertEquals(importedDir.getCanonicalPath(), first.file.getParentFile().getCanonicalPath());
		assertEquals("MySampleBook.epub", first.file.getName());
		assertEquals(introEpubBytes.length, first.file.length());

		final ZLFile zlFile = ZLFile.createFileByPath(first.file.getCanonicalPath());
		assertNotNull(zlFile);
		final ZLPhysicalFile physical = zlFile.getPhysicalFile();
		assertNotNull("Imported book must resolve as a first-class ZLPhysicalFile", physical);
		assertTrue(physical.exists());

		// Second import of identical bytes (even under a different DISPLAY_NAME) must reuse the existing file
		final ExternalBookImporter.ImportResult second = ExternalBookImporter.importFromUriSync(context, uri2);
		assertTrue("Identical bytes must deduplicate to existing file", second.deduplicated);
		assertEquals(first.file.getCanonicalPath(), second.file.getCanonicalPath());
		assertEquals(first.sha256Hex, second.sha256Hex);

		final File[] filesInImported = importedDir.listFiles();
		assertNotNull(filesInImported);
		assertEquals("Only one file should exist in Books/Imported after duplicate import", 1, filesInImported.length);
	}

	@Test
	public void maliciousDisplayNamesCannotEscapeImportedDirectory() throws Exception {
		final File importedDir = ExternalBookImporter.getImportedDirectory(context);
		final String canonicalPrefix = importedDir.getCanonicalPath() + File.separator;

		final byte[] payload1 = "PK\003\004evil1".getBytes(StandardCharsets.UTF_8);
		final byte[] payload2 = "PK\003\004evil2".getBytes(StandardCharsets.UTF_8);

		final Uri evil1 = registerMockUri("evil/1", "../../shared_prefs/evil.epub", "application/epub+zip", payload1);
		final Uri evil2 = registerMockUri("evil/2", "..\u0000/test.epub", "application/epub+zip", payload2);

		final ExternalBookImporter.ImportResult res1 = ExternalBookImporter.importFromUriSync(context, evil1);
		assertTrue(
			"Traversal display name escaped Imported dir: " + res1.file.getCanonicalPath(),
			res1.file.getCanonicalPath().startsWith(canonicalPrefix)
		);
		assertEquals("evil.epub", res1.file.getName());

		final ExternalBookImporter.ImportResult res2 = ExternalBookImporter.importFromUriSync(context, evil2);
		assertTrue(
			"NUL-byte traversal display name escaped Imported dir: " + res2.file.getCanonicalPath(),
			res2.file.getCanonicalPath().startsWith(canonicalPrefix)
		);
		assertEquals("test.epub", res2.file.getName());

		// Also verify direct sanitization edge cases
		assertEquals("imported_book.epub", ExternalBookImporter.sanitizeDisplayName("../..", "application/epub+zip"));
		assertEquals("book.fb2", ExternalBookImporter.sanitizeDisplayName("C:\\Windows\\System32\\book", "application/x-fictionbook+xml"));
	}

	@Test
	public void bundledBooksSyncUpgradeNeverPrunesUserImportedBooks() throws Exception {
		final Uri userUri = registerMockUri("user/book", "PersonalBook.epub", "application/epub+zip", introEpubBytes);
		final ExternalBookImporter.ImportResult imported = ExternalBookImporter.importFromUriSync(context, userUri);
		assertTrue(imported.file.isFile());

		// Simulate an old bundled book tracked in .bundled_manifest that gets removed on app upgrade
		final File booksRoot = new File(Paths.internalBooksDirectory());
		final File staleBundled = new File(booksRoot, "OldCategory/StaleBundled.epub");
		assertTrue(staleBundled.getParentFile().exists() || staleBundled.getParentFile().mkdirs());
		try (FileOutputStream fos = new FileOutputStream(staleBundled)) {
			fos.write("old-bundled".getBytes(StandardCharsets.UTF_8));
		}
		final Map<String, BundledBooksSyncManager.ManifestEntry> prevManifest = new HashMap<>();
		prevManifest.put(
			"OldCategory/StaleBundled.epub",
			new BundledBooksSyncManager.ManifestEntry(staleBundled.length(), 12345L, false)
		);
		final File manifestFile = new File(booksRoot, ".bundled_manifest");
		BundledBooksSyncManager.saveManifest(manifestFile, prevManifest);

		// Simulate upgrade pruning: remove obsolete bundled entry and empty parents, while leaving Books/Imported intact
		assertTrue(staleBundled.delete());
		BundledBooksSyncManager.pruneEmptyParents(staleBundled.getParentFile(), booksRoot);

		assertFalse("Obsolete bundled category folder must be pruned", staleBundled.getParentFile().exists());
		assertTrue("User-imported book in Books/Imported/ must survive upgrade sync", imported.file.isFile());
		assertEquals(introEpubBytes.length, imported.file.length());
	}

	@Test
	public void openDocumentIntentUsesZeroPermissionSafPicker() {
		final Intent intent = ExternalBookImporter.createOpenDocumentIntent();
		assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.getAction());
		assertTrue(intent.hasCategory(Intent.CATEGORY_OPENABLE));
		assertEquals("*/*", intent.getType());
		final String[] mimes = intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES);
		assertNotNull(mimes);
		assertTrue(mimes.length >= 6);
	}
}
