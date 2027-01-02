package org.geometerplus.android.fbreader;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import org.geometerplus.fbreader.Paths;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for BundledBooksSyncManager manifest diffing, atomic extraction,
 * empty-assets fallback, and non-destructive pruning (ADR-0002, ADR-0009).
 */
@RunWith(RobolectricTestRunner.class)
public class BundledBooksSyncManagerTest {

	@Rule
	public TemporaryFolder tempFolder = new TemporaryFolder();

	private Context context;

	@Before
	public void setUp() {
		context = ApplicationProvider.getApplicationContext();
		Paths.init(context);
	}

	@After
	public void tearDown() {
		BundledBooksSyncManager.onActivityDestroyed(null);
	}

	@Test
	public void manifestRoundTripPreservesPathsSizesAndCrc32() throws Exception {
		final File manifestFile = new File(tempFolder.getRoot(), ".bundled_manifest");
		final Map<String, BundledBooksSyncManager.ManifestEntry> expected = new LinkedHashMap<>();
		expected.put("Slujbe/Book One.epub", new BundledBooksSyncManager.ManifestEntry(12345L, 0x1A2B3C4DL, true));
		expected.put("TopLevel.epub", new BundledBooksSyncManager.ManifestEntry(987654L, 0xDEADBEEFL, false));

		BundledBooksSyncManager.saveManifest(manifestFile, expected);
		assertTrue("Manifest file must be atomically created", manifestFile.exists());

		final Map<String, BundledBooksSyncManager.ManifestEntry> loaded =
			BundledBooksSyncManager.loadManifest(manifestFile);

		assertEquals(2, loaded.size());
		assertNotNull(loaded.get("Slujbe/Book One.epub"));
		assertEquals(12345L, loaded.get("Slujbe/Book One.epub").size);
		assertEquals(0x1A2B3C4DL, loaded.get("Slujbe/Book One.epub").crc32);
		assertNotNull(loaded.get("TopLevel.epub"));
		assertEquals(987654L, loaded.get("TopLevel.epub").size);
		assertEquals(0xDEADBEEFL, loaded.get("TopLevel.epub").crc32);
	}

	@Test
	public void syncSingleAssetExtractsOnceThenSkipsUnchangedByCrc32() throws Exception {
		// Use bundled intro-ro.epub asset (always present in APK assets even in clean checkouts)
		final String assetPath = "data/intro/intro-ro.epub";
		final File destFile = new File(tempFolder.getRoot(), "Books/intro-ro.epub");
		final byte[] buffer = new byte[16 * 1024];

		// First sync must extract atomically
		final BundledBooksSyncManager.ManifestEntry first =
			BundledBooksSyncManager.syncSingleAsset(context.getAssets(), assetPath, destFile, null, buffer);
		assertTrue("First sync must extract file", first.extracted);
		assertTrue("Extracted file must exist", destFile.exists());
		assertEquals(destFile.length(), first.size);
		assertTrue("CRC32 must be non-zero", first.crc32 != 0L);

		// Second sync with matching manifest entry must skip re-writing
		final BundledBooksSyncManager.ManifestEntry second =
			BundledBooksSyncManager.syncSingleAsset(context.getAssets(), assetPath, destFile, first, buffer);
		assertFalse("Unchanged file with matching size + CRC32 must be skipped", second.extracted);
		assertEquals(first.size, second.size);
		assertEquals(first.crc32, second.crc32);

		// Corrupting destination bytes (same or different size) must trigger atomic re-extraction
		try (FileOutputStream fos = new FileOutputStream(destFile)) {
			fos.write("corrupted-content".getBytes(StandardCharsets.UTF_8));
		}
		final BundledBooksSyncManager.ManifestEntry third =
			BundledBooksSyncManager.syncSingleAsset(context.getAssets(), assetPath, destFile, first, buffer);
		assertTrue("Modified/corrupted destination file must be re-extracted", third.extracted);
		assertEquals(first.size, third.size);
		assertEquals(first.crc32, third.crc32);
	}

	@Test
	public void pruneEmptyParentsRemovesOnlyEmptySubfoldersAndPreservesUserImports() throws Exception {
		final File booksRoot = tempFolder.newFolder("Books");
		final File oldBundledDir = new File(booksRoot, "OldCategory/Nested");
		assertTrue(oldBundledDir.mkdirs());

		final File importedDir = new File(booksRoot, "Imported");
		assertTrue(importedDir.mkdirs());
		final File userBook = new File(importedDir, "user-imported.epub");
		try (FileOutputStream fos = new FileOutputStream(userBook)) {
			fos.write("user-book".getBytes(StandardCharsets.UTF_8));
		}

		BundledBooksSyncManager.pruneEmptyParents(oldBundledDir, booksRoot);

		assertFalse("Empty nested subfolder must be pruned", oldBundledDir.exists());
		assertFalse("Empty parent folder must be pruned", new File(booksRoot, "OldCategory").exists());
		assertTrue("Books root itself must NOT be deleted", booksRoot.exists());
		assertTrue("User-imported file must remain untouched", userBook.exists());
	}
}
