package org.geometerplus.android.fbreader;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.xml.parsers.DocumentBuilderFactory;

import android.app.Application;
import android.content.ComponentName;
import android.os.IBinder;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import org.geometerplus.zlibrary.core.options.Config;
import org.geometerplus.zlibrary.core.options.ZLBooleanOption;
import org.geometerplus.zlibrary.core.options.ZLStringOption;

import org.geometerplus.fbreader.Paths;
import org.geometerplus.fbreader.book.Book;
import org.geometerplus.fbreader.book.BookCollection;
import org.geometerplus.fbreader.book.BookQuery;
import org.geometerplus.fbreader.book.Bookmark;
import org.geometerplus.fbreader.book.BookmarkQuery;
import org.geometerplus.fbreader.book.Filter;

import org.geometerplus.android.fbreader.config.InProcessConfig;
import org.geometerplus.android.fbreader.config.SQLiteConfig;
import org.geometerplus.android.fbreader.libraryService.BookCollectionShadow;
import org.geometerplus.android.fbreader.libraryService.LibraryService;
import org.geometerplus.android.fbreader.libraryService.SQLiteBooksDatabase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies Epic 4 / T18 (ADR-0007):
 * <ul>
 *   <li>All active manifest components run in the single default process (only {@code :crash} remains isolated).</li>
 *   <li>{@link InProcessConfig} is initialized synchronously during {@link Application#onCreate()} without
 *       {@code NotAvailableException} cold-read races.</li>
 *   <li>{@link BookCollectionShadow} delegates directly to the in-process {@code LibraryService} fast-path
 *       and returns 2,500+ books and 2,500+ bookmarks intact without hitting the 1 MB Binder cap.</li>
 * </ul>
 */
@RunWith(RobolectricTestRunner.class)
public class SingleProcessConsolidationAndConfigTest {

	private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";

	@Test
	public void manifestHasNoNonCrashProcessDeclarations() throws Exception {
		final File manifest = resolveAppManifest();
		assertTrue("Expected app AndroidManifest.xml at " + manifest.getAbsolutePath(), manifest.isFile());

		final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
		factory.setNamespaceAware(true);
		final Document doc = factory.newDocumentBuilder().parse(manifest);

		final Set<String> crashComponents = new HashSet<>();
		for (String tag : Arrays.asList("activity", "service", "provider", "receiver", "activity-alias")) {
			final NodeList nodes = doc.getElementsByTagName(tag);
			for (int i = 0; i < nodes.getLength(); i++) {
				final Element el = (Element)nodes.item(i);
				final String name = el.getAttributeNS(ANDROID_NS, "name");
				final String process = el.getAttributeNS(ANDROID_NS, "process");
				if (process != null && !process.isEmpty()) {
					assertEquals(
						"Only :crash process isolation is permitted, found " + process + " on " + name,
						":crash",
						process
					);
					crashComponents.add(name);
				}
			}
		}

		assertTrue(
			"FixBooksDirectoryActivity must remain isolated in :crash",
			crashComponents.contains("org.geometerplus.android.fbreader.crash.FixBooksDirectoryActivity")
		);
		assertTrue(
			"MissingNativeLibraryActivity must remain isolated in :crash",
			crashComponents.contains("org.geometerplus.android.fbreader.crash.MissingNativeLibraryActivity")
		);
	}

	@Test
	public void configIsSynchronousImmediatelyAfterApplicationOnCreate() {
		final Application app = ApplicationProvider.getApplicationContext();
		final Config config = Config.Instance();
		assertNotNull("Config.Instance() must be initialized during Application.onCreate()", config);
		assertTrue("Config must be InProcessConfig", config instanceof InProcessConfig);
		assertTrue("Config.isInitialized() must be true synchronously", config.isInitialized());

		final AtomicBoolean ranSynchronously = new AtomicBoolean(false);
		config.runOnConnect(new Runnable() {
			@Override
			public void run() {
				ranSynchronously.set(true);
			}
		});
		assertTrue("runOnConnect must execute synchronously when in-process", ranSynchronously.get());

		// Persist values into config.db, then instantiate a cold InProcessConfig with empty in-memory cache
		final ZLBooleanOption boolOpt = new ZLBooleanOption("T18SyncTest", "ShowStatusBarLike", false);
		final ZLStringOption strOpt = new ZLStringOption("T18SyncTest", "ReaderTheme", "default");
		boolOpt.setValue(true);
		strOpt.setValue("sepia-custom");

		// Simulate fresh cold start reading the same persisted config.db without any service bind
		final InProcessConfig coldConfig = new InProcessConfig(app);
		assertTrue("Fresh InProcessConfig must be initialized immediately", coldConfig.isInitialized());

		final ZLBooleanOption coldBoolOpt = new ZLBooleanOption("T18SyncTest", "ShowStatusBarLike", false);
		final ZLStringOption coldStrOpt = new ZLStringOption("T18SyncTest", "ReaderTheme", "default");
		assertTrue(
			"Cold ZLBooleanOption must synchronously read persisted true instead of default false",
			coldBoolOpt.getValue()
		);
		assertEquals(
			"Cold ZLStringOption must synchronously read persisted value instead of default",
			"sepia-custom",
			coldStrOpt.getValue()
		);

		// Clean up test group and confirm cache invalidation
		coldConfig.removeGroup("T18SyncTest");
		assertFalse("After removeGroup, option must revert to default", coldBoolOpt.getValue());
		assertEquals("default", coldStrOpt.getValue());
		assertNotNull(SQLiteConfig.getInstance(app));
	}

	@Test
	public void inProcessBookCollectionFastPathReturns2500BooksAndBookmarksIntact() {
		final Application app = ApplicationProvider.getApplicationContext();
		final int targetCount = 2500;

		final File syntheticDir = new File(app.getFilesDir(), "t18_synthetic_books");
		if (!syntheticDir.exists()) {
			assertTrue(syntheticDir.mkdirs());
		}

		final org.geometerplus.android.fbreader.libraryService.SQLiteBooksDatabase db =
			org.geometerplus.android.fbreader.libraryService.SQLiteBooksDatabase.getInstance(app);
		final org.geometerplus.fbreader.book.BookCollection rawCollection =
			new org.geometerplus.fbreader.book.BookCollection(
				org.geometerplus.fbreader.Paths.systemInfo(app),
				db,
				java.util.Collections.singletonList(syntheticDir.getAbsolutePath()),
				null
			);
		final LibraryService serviceInstance = new LibraryService();
		final IBinder binder = serviceInstance.new LibraryImplementation(db, rawCollection);
		final BookCollectionShadow shadow = new BookCollectionShadow();
		try {
			shadow.onServiceConnected(
				new ComponentName(app, LibraryService.class),
				binder
			);
			assertTrue(
				"BookCollectionShadow must activate direct in-process fast-path",
				shadow.isUsingLocalFastPath()
			);

			// Insert 2,500 synthetic Book + Bookmark records via direct in-process path
			final long now = System.currentTimeMillis();
			for (int i = 0; i < targetCount; i++) {
				final String path = new File(syntheticDir, "book_" + i + ".epub").getAbsolutePath();
				final String title = "Synthetic Orthodox Volume " + i + " — Long Metadata Padding For Binder Limit Test";
				final Book book = new Book(-1, path, title, "utf-8", "ro");
				assertTrue("saveBook(" + i + ") must succeed", shadow.saveBook(book));
			}

			final List<Book> loadedBooks = shadow.books(new BookQuery(new Filter.Empty(), targetCount + 100));
			assertEquals(
				"All 2,500 books must be returned intact without 1 MB Binder truncation",
				targetCount,
				loadedBooks.size()
			);

			for (int i = 0; i < targetCount; i++) {
				final Book book = loadedBooks.get(i);
				final Bookmark bm = new Bookmark(
					-1,
					null,
					null,
					book.getId(),
					book.getTitle(),
					"Synthetic bookmark excerpt #" + i + " — long text to ensure total payload exceeds 1 MB if serialized to XML",
					"Original text #" + i,
					now + i,
					now + i,
					now + i,
					null,
					i, 0, 0,
					i, 5, 0,
					true,
					1
				);
				shadow.saveBookmark(bm);
			}

			final List<Bookmark> loadedBookmarks = shadow.bookmarks(new BookmarkQuery(targetCount + 100));
			assertEquals(
				"All 2,500 bookmarks must be returned intact without 1 MB Binder truncation",
				targetCount,
				loadedBookmarks.size()
			);
		} finally {
			shadow.unbind();
		}
	}

	private static File resolveAppManifest() {
		final File direct = new File("src/main/AndroidManifest.xml");
		if (direct.isFile()) {
			return direct;
		}
		return new File("fbreader/app/src/main/AndroidManifest.xml");
	}
}
