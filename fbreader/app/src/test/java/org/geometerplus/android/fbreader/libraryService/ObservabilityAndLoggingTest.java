package org.geometerplus.android.fbreader.libraryService;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import android.content.Context;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.net.Uri;
import android.util.Log;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLog;

import org.geometerplus.android.fbreader.config.SQLiteConfig;
import org.geometerplus.android.fbreader.search.BookSearchHintProvider;
import org.geometerplus.fbreader.book.BooksDatabase;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Automated verification for Epic 6 observability & logging tasks (T24, T25, T27):
 * 1. SQLiteBooksDatabase logs structured warnings when executeAsTransaction/getHash/setHash fail.
 * 2. SQLiteConfig stays silent on normal missing keys (SQLiteDoneException) and warns on DB errors.
 * 3. BookSearchHintProvider returns null cleanly and warns when the shared DB is unavailable.
 * 4. XMLSerializer logs a structured warning on malformed XML instead of dumping System.err.
 * 5. Static source checks enforce T24 (FULL native debug symbols), T25 (zero-overhead ZLLogger/JNI),
 *    and T27 (zero System.err.println in live core data paths).
 */
@RunWith(RobolectricTestRunner.class)
public class ObservabilityAndLoggingTest {

	private Context context;

	@Before
	public void setUp() {
		context = ApplicationProvider.getApplicationContext();
		context.deleteDatabase("books.db");
		context.deleteDatabase("config.db");
		ShadowLog.clear();
	}

	private static boolean hasLog(String tag, int minPriority, String substring) {
		for (ShadowLog.LogItem item : ShadowLog.getLogsForTag(tag)) {
			if (item.type >= minPriority && item.msg != null && item.msg.contains(substring)) {
				return true;
			}
		}
		return false;
	}

	private static Path repoRoot() {
		Path dir = Paths.get(System.getProperty("user.dir")).toAbsolutePath();
		while (dir != null && !Files.isRegularFile(dir.resolve("settings.gradle"))) {
			dir = dir.getParent();
		}
		assertTrue("Could not locate repository root from " + System.getProperty("user.dir"), dir != null);
		return dir;
	}

	@Test
	public void sqliteBooksDatabaseLogsWarningsWhenDbOperationsFail() {
		final SQLiteBooksDatabase db = new SQLiteBooksDatabase(context);
		db.getDatabase().close();
		ShadowLog.clear();

		final boolean[] ran = new boolean[1];
		db.executeAsTransaction(() -> ran[0] = true);
		assertTrue("Action should still run if beginTransaction fails", ran[0]);
		assertTrue(
			"executeAsTransaction must warn when beginTransaction fails",
			hasLog("SQLiteBooksDatabase", Log.WARN, "Failed to begin DB transaction")
		);

		ShadowLog.clear();
		try {
			db.getHash(42L, 0L);
			fail("Expected BooksDatabase.NotAvailable when DB is closed");
		} catch (BooksDatabase.NotAvailable expected) {
			// expected
		}
		assertTrue(
			"getHash must log warning before throwing NotAvailable",
			hasLog("SQLiteBooksDatabase", Log.WARN, "BookHash read failed for bookId=42")
		);

		ShadowLog.clear();
		try {
			db.setHash(42L, "deadbeef");
			fail("Expected BooksDatabase.NotAvailable when DB is closed");
		} catch (BooksDatabase.NotAvailable expected) {
			// expected
		}
		assertTrue(
			"setHash must log warning before throwing NotAvailable",
			hasLog("SQLiteBooksDatabase", Log.WARN, "BookHash write failed for bookId=42")
		);
	}

	@Test
	public void sqliteConfigSilentOnMissingKeyAndWarnsOnUnexpectedSqlErrors() {
		final SQLiteConfig config = new SQLiteConfig(context);
		ShadowLog.clear();

		// Normal missing key -> SQLiteDoneException must remain completely silent
		assertNull(config.getValue("nonexistent_group", "nonexistent_key"));
		assertTrue(
			"Missing config keys must not spam warnings",
			ShadowLog.getLogsForTag("SQLiteConfig").isEmpty()
		);

		// Drop config table via a separate handle so subsequent query throws genuine SQLException
		final android.database.sqlite.SQLiteDatabase raw =
			context.openOrCreateDatabase("config.db", Context.MODE_PRIVATE, null);
		raw.execSQL("DROP TABLE config");
		raw.close();

		ShadowLog.clear();
		final List<String> vals = config.requestAllValuesForGroup("test_group");
		assertTrue(vals.isEmpty());
		assertTrue(
			"Unexpected SQLException in SQLiteConfig must emit Log.w",
			hasLog("SQLiteConfig", Log.WARN, "Failed to list config values for group: test_group")
		);
	}

	@Test
	public void bookSearchHintProviderWarnsWhenDatabaseUnavailable() {
		final BookSearchHintProvider provider = new BookSearchHintProvider();
		final ProviderInfo info = new ProviderInfo();
		info.authority = "org.fbreader.open.search.test";
		// Attach with null context so getSharedDatabase() returns null
		provider.attachInfo(null, info);
		ShadowLog.clear();

		final Uri queryUri = Uri.parse("content://org.fbreader.open.search.test/search_suggest_query");
		final Cursor cursor = provider.query(queryUri, null, "suggest_text_1 LIKE ?", new String[] { "test" }, null);
		assertNull(cursor);
		assertTrue(
			"BookSearchHintProvider must warn when shared SQLiteDatabase is unavailable",
			hasLog("BookSearchHints", Log.WARN, "Shared SQLiteDatabase unavailable")
		);
	}

	@Test
	public void xmlSerializerUsesStructuredLoggingWithoutPrintStackTrace() throws Exception {
		// Note: android.util.Xml.parse relies on native libexpat in ART (verified in connected androidTest);
		// on host Robolectric JVM, verify statically that all 5 SAXException catches use Log.w without System.err/printStackTrace.
		final String src = readUtf8(
			repoRoot().resolve("fbreader/api/src/main/java/org/geometerplus/fbreader/book/XMLSerializer.java")
		);
		assertFalse("XMLSerializer must not call System.err.println", src.contains("System.err.println"));
		assertFalse("XMLSerializer must not call printStackTrace()", src.contains(".printStackTrace("));
		assertTrue("XMLSerializer must log BookQuery failures via Log.w", src.contains("Log.w(TAG, \"Failed to deserialize BookQuery XML\", e)"));
		assertTrue("XMLSerializer must log BookmarkQuery failures via Log.w", src.contains("Log.w(TAG, \"Failed to deserialize BookmarkQuery XML\", e)"));
		assertTrue("XMLSerializer must log Book failures via Log.w", src.contains("Log.w(TAG, \"Failed to deserialize Book XML\", e)"));
		assertTrue("XMLSerializer must log Bookmark failures via Log.w", src.contains("Log.w(TAG, \"Failed to deserialize Bookmark XML\", e)"));
		assertTrue("XMLSerializer must log HighlightingStyle failures via Log.w", src.contains("Log.w(TAG, \"Failed to deserialize HighlightingStyle XML\", e)"));
	}

	private static String readUtf8(Path path) throws Exception {
		return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
	}

	@Test
	public void staticChecksEnforceT24T25AndT27Invariants() throws Exception {
		final Path root = repoRoot();

		// T24: FULL native debug symbols enabled in :app release buildType
		final String appGradle = readUtf8(root.resolve("fbreader/app/build.gradle"));
		assertTrue("fbreader/app/build.gradle must set debugSymbolLevel = 'FULL'", appGradle.contains("debugSymbolLevel = 'FULL'"));

		// T25: ZLLogger fast-path, no redundant '%' -> '%%' copy, no active CSS-SELECTOR registration
		final String androidLogger = readUtf8(
			root.resolve("fbreader/text-formats/src/main/jni/NativeFormats/android/zlibrary/core/logger/ZLLogger.cpp")
		);
		assertFalse("ZLLogger.cpp must not escape '%' to '%%'", androidLogger.contains("\"%%\""));
		assertTrue("ZLLogger.cpp must check myRegisteredClasses.empty()", androidLogger.contains("myRegisteredClasses.empty()"));

		final String styleSheetParser = readUtf8(
			root.resolve("fbreader/text-formats/src/main/jni/NativeFormats/common/fbreader/formats/css/StyleSheetParser.cpp")
		);
		assertFalse(
			"StyleSheetParser.cpp must not unconditionally register CSS-SELECTOR",
			styleSheetParser.contains("\tZLLogger::Instance().registerClass(\"CSS-SELECTOR\")")
		);

		final String jniEnvelope = readUtf8(
			root.resolve("fbreader/text-formats/src/main/jni/NativeFormats/android/JniEnvelope.cpp")
		);
		assertFalse(
			"JniEnvelope.cpp must not unconditionally call ZLLogger::Instance().println",
			jniEnvelope.contains("ZLLogger::Instance().println")
		);

		// T27: No unstructured System.err.println in live core data paths
		for (String relPath : new String[] {
			"fbreader/app/src/main/java/org/geometerplus/android/fbreader/libraryService/LibraryService.java",
			"fbreader/app/src/main/java/org/geometerplus/android/fbreader/libraryService/SQLiteBooksDatabase.java",
			"fbreader/app/src/main/java/org/geometerplus/zlibrary/ui/android/view/ZLAndroidWidget.java",
			"fbreader/api/src/main/java/org/geometerplus/fbreader/book/XMLSerializer.java",
			"fbreader/common/src/main/java/org/geometerplus/zlibrary/ui/android/library/UncaughtExceptionHandler.java"
		}) {
			final String src = readUtf8(root.resolve(relPath));
			assertFalse("System.err.println must be removed from " + relPath, src.contains("System.err.println"));
		}
	}
}
