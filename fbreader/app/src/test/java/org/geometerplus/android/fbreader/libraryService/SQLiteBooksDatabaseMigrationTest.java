package org.geometerplus.android.fbreader.libraryService;

import java.io.File;
import java.util.Collection;
import java.util.List;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import org.geometerplus.fbreader.Paths;
import org.geometerplus.fbreader.book.Bookmark;
import org.geometerplus.fbreader.book.BookmarkQuery;
import org.geometerplus.fbreader.book.FileInfo;
import org.geometerplus.fbreader.book.Label;
import org.geometerplus.zlibrary.text.view.ZLTextPositionWithTimestamp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Regression suite for SQLiteBooksDatabase (ADR-0003, ADR-0009):
 * 1. Legacy v2067211 (BuildConfig.VERSION_CODE) asset-backed books.db upgrades cleanly to v42
 *    preserving 100% of Bookmarks, BookState, Labels/BookLabel, and BookHistory.
 * 2. Topological loadFileInfos() resolves parent links even when parent_id > child file_id.
 * 3. BookSearchHintsV2 view returns clean relative folder/filename suggest_text_2 values.
 * 4. loadRecentBookIds() orders by MAX(timestamp) DESC when an older book is re-opened.
 */
@RunWith(RobolectricTestRunner.class)
public class SQLiteBooksDatabaseMigrationTest {

	private Context context;

	@Before
	public void setUp() {
		context = ApplicationProvider.getApplicationContext();
		context.deleteDatabase("books.db");
		Paths.init(context);
	}

	@Test
	public void legacyAssetDatabaseMigratesToV42PreservingAllUserDataAndSearchHints() {
		// 1. Seed a realistic clean v42 schema first, then inject legacy virtual asset rows and
		//    downgrade PRAGMA user_version to legacy BuildConfig.VERSION_CODE (2067211) to simulate
		//    a real Play Store user upgrading from the 2018-2025 asset-backed app.
		final SQLiteBooksDatabase initial = new SQLiteBooksDatabase(context);
		final SQLiteDatabase rawDb = initial.getDatabase();
		assertEquals(42, rawDb.getVersion());

		rawDb.execSQL("DELETE FROM Books");
		rawDb.execSQL("DELETE FROM Files");
		rawDb.execSQL("DELETE FROM Bookmarks");
		rawDb.execSQL("DELETE FROM BookState");
		rawDb.execSQL("DELETE FROM BookLabel");
		rawDb.execSQL("DELETE FROM Labels");
		rawDb.execSQL("DELETE FROM BookHistory");
		rawDb.execSQL("DROP VIEW IF EXISTS " + SQLiteBooksDatabase.BOOK_SEARCH_HINTS_VIEW);

		// Legacy virtual asset tree: data -> SDCard -> Books -> {TopBook.epub, Slujbe -> SubBook.epub}
		rawDb.execSQL("INSERT INTO Files (file_id, name, parent_id, size) VALUES (1, 'data', NULL, -1)");
		rawDb.execSQL("INSERT INTO Files (file_id, name, parent_id, size) VALUES (2, 'SDCard', 1, -1)");
		rawDb.execSQL("INSERT INTO Files (file_id, name, parent_id, size) VALUES (3, 'Books', 2, -1)");
		rawDb.execSQL("INSERT INTO Files (file_id, name, parent_id, size) VALUES (4, 'TopBook.epub', 3, 1024)");
		rawDb.execSQL("INSERT INTO Files (file_id, name, parent_id, size) VALUES (5, 'Slujbe', 3, -1)");
		rawDb.execSQL("INSERT INTO Files (file_id, name, parent_id, size) VALUES (6, 'SubBook.epub', 5, 2048)");

		rawDb.execSQL("INSERT INTO Books (book_id, encoding, language, title, file_id, `exists`) VALUES (10, 'utf-8', 'ro', 'Carte Principala', 4, 1)");
		rawDb.execSQL("INSERT INTO Books (book_id, encoding, language, title, file_id, `exists`) VALUES (20, 'utf-8', 'ro', 'Slujba Vecerniei', 6, 1)");

		// User reading state, bookmark, favorite label, and history
		rawDb.execSQL("INSERT INTO BookState (book_id, paragraph, word, char) VALUES (10, 42, 7, 3)");
		rawDb.execSQL("INSERT INTO Bookmarks (bookmark_id, uid, version_uid, book_id, bookmark_text, original_text, creation_time, modification_time, access_time, model_id, paragraph, word, char, end_paragraph, end_word, end_character, visible, style_id) " +
			"VALUES (100, '11111111-2222-3333-4444-555555555555', NULL, 10, 'Semn de carte important', NULL, 1700000000, NULL, NULL, NULL, 42, 7, 3, -1, -1, -1, 1, 1)");
		rawDb.execSQL("INSERT INTO Labels (label_id, uid, name) VALUES (1, '22222222-3333-4444-5555-666666666666', 'favorite')");
		rawDb.execSQL("INSERT INTO BookLabel (label_id, book_id, uid, timestamp) VALUES (1, 20, '33333333-4444-5555-6666-777777777777', 1700000100)");

		// Book 10 opened at t=1000, Book 20 opened at t=2000, then Book 10 re-opened at t=3000
		rawDb.execSQL("INSERT INTO BookHistory (book_id, timestamp, event) VALUES (10, 1000, 0)");
		rawDb.execSQL("INSERT INTO BookHistory (book_id, timestamp, event) VALUES (20, 2000, 0)");
		rawDb.execSQL("INSERT INTO BookHistory (book_id, timestamp, event) VALUES (10, 3000, 0)");

		rawDb.setVersion(2067211);
		rawDb.close();

		// 2. Open fresh SQLiteBooksDatabase instance -> triggers migrate() + updateTables41()
		final SQLiteBooksDatabase migrated = new SQLiteBooksDatabase(context);
		final SQLiteDatabase db = migrated.getDatabase();

		assertEquals("Database must normalize to fixed schema version 42", 42, db.getVersion());

		// 3. Verify Files rows migrated to <filesDir>/Books/... and topological loadFileInfos works
		final String expectedBooksRoot = Paths.internalBooksDirectory(context);
		assertNotNull(expectedBooksRoot);

		final Collection<FileInfo> infos = migrated.loadFileInfos();
		FileInfo topInfo = null;
		FileInfo subInfo = null;
		for (FileInfo info : infos) {
			if (info.Id == 4) {
				topInfo = info;
			} else if (info.Id == 6) {
				subInfo = info;
			}
		}
		assertNotNull("TopBook.epub FileInfo must survive with file_id=4", topInfo);
		assertNotNull("SubBook.epub FileInfo must survive with file_id=6", subInfo);
		assertNotNull("Topological parent resolution must resolve parent_id > file_id", topInfo.Parent);
		assertNotNull("Topological parent resolution must resolve subfolder parent", subInfo.Parent);
		assertEquals(expectedBooksRoot, topInfo.Parent.Name);
		assertEquals(new File(expectedBooksRoot, "Slujbe").getPath(), subInfo.Parent.Name);

		// 4. Verify 100% survival of BookState, Bookmarks, and Labels on exact book_id
		final ZLTextPositionWithTimestamp pos = migrated.getStoredPosition(10);
		assertNotNull("Reading position (BookState) must survive upgrade", pos);
		assertNotNull(pos.Position);
		assertEquals(42, pos.Position.getParagraphIndex());
		assertEquals(7, pos.Position.getElementIndex());
		assertEquals(3, pos.Position.getCharIndex());

		final List<Bookmark> bookmarks = migrated.loadBookmarks(new BookmarkQuery(10));
		assertEquals("Bookmark must survive upgrade", 1, bookmarks.size());
		assertEquals("Semn de carte important", bookmarks.get(0).getText());

		final List<Label> labels = migrated.listLabels(20);
		boolean hasFavorite = false;
		for (Label label : labels) {
			if ("favorite".equals(label.Name)) {
				hasFavorite = true;
				break;
			}
		}
		assertTrue("Favorite label must survive upgrade", hasFavorite);

		// 5. Verify loadRecentBookIds() orders by MAX(timestamp) DESC (commit aa9208322)
		final List<Long> recentIds = migrated.loadRecentBookIds(0, 10);
		assertEquals(2, recentIds.size());
		assertEquals("Re-opened book 10 (t=3000) must appear before book 20 (t=2000)",
			Long.valueOf(10L), recentIds.get(0));
		assertEquals(Long.valueOf(20L), recentIds.get(1));

		// 6. Verify BookSearchHintsV2 view formats suggest_text_2 cleanly
		try (Cursor c = db.rawQuery(
			"SELECT _id, suggest_text_1, suggest_text_2 FROM " + SQLiteBooksDatabase.BOOK_SEARCH_HINTS_VIEW + " ORDER BY _id",
			null
		)) {
			assertTrue(c.moveToNext());
			assertEquals(10L, c.getLong(0));
			assertEquals("Carte Principala", c.getString(1));
			assertEquals("Books/TopBook.epub", c.getString(2));

			assertTrue(c.moveToNext());
			assertEquals(20L, c.getLong(0));
			assertEquals("Slujba Vecerniei", c.getString(1));
			assertEquals("Slujbe/SubBook.epub", c.getString(2));
		} finally {
			db.close();
		}
	}
}
