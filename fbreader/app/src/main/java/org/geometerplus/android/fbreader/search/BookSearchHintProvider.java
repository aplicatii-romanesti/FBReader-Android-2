package org.geometerplus.android.fbreader.search;

import java.util.Locale;

import org.geometerplus.android.fbreader.libraryService.SQLiteBooksDatabase;

import android.app.SearchManager;
import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.UriMatcher;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteQueryBuilder;
import android.net.Uri;
import android.provider.BaseColumns;
import android.util.Log;

public class BookSearchHintProvider extends ContentProvider {
	private static final String TAG = "BookSearchHints";

	// MIME types used for searching words or looking up a single definition
	public static final String WORDS_MIME_TYPE = ContentResolver.CURSOR_DIR_BASE_TYPE
			+ "/vnd.fbreader.search";
	public static final String DEFINITION_MIME_TYPE = ContentResolver.CURSOR_ITEM_BASE_TYPE
			+ "/vnd.fbreader.search";

	// UriMatcher codes
	private static final int SEARCH_WORDS = 0;
	private static final int GET_WORD = 1;
	private static final int SEARCH_SUGGEST = 2;
	private static final int REFRESH_SHORTCUT = 3;

	private volatile String myAuthority;
	private volatile UriMatcher myUriMatcher;

	/**
	 * Builds a UriMatcher bound dynamically to the manifest-declared provider authority
	 * (ADR-0006, T14) instead of a static {@code <clinit>} constant.
	 */
	private static UriMatcher buildUriMatcher(String authority) {
		final UriMatcher matcher = new UriMatcher(UriMatcher.NO_MATCH);
		if (authority == null || authority.isEmpty()) {
			return matcher;
		}
		// to get definitions...
		matcher.addURI(authority, "dictionary", SEARCH_WORDS);
		matcher.addURI(authority, "dictionary/#", GET_WORD);
		// to get suggestions...
		matcher.addURI(authority, SearchManager.SUGGEST_URI_PATH_QUERY,
				SEARCH_SUGGEST);
		matcher.addURI(authority, SearchManager.SUGGEST_URI_PATH_QUERY + "/*",
				SEARCH_SUGGEST);

		matcher.addURI(authority, SearchManager.SUGGEST_URI_PATH_SHORTCUT,
				REFRESH_SHORTCUT);
		matcher.addURI(authority, SearchManager.SUGGEST_URI_PATH_SHORTCUT
				+ "/*", REFRESH_SHORTCUT);
		return matcher;
	}

	@Override
	public void attachInfo(Context context, ProviderInfo info) {
		// Must initialize authority and UriMatcher BEFORE super.attachInfo(),
		// because Android invokes onCreate() inside super.attachInfo().
		if (info != null && info.authority != null && !info.authority.isEmpty()) {
			final int sep = info.authority.indexOf(';');
			final String primaryAuthority = sep == -1 ? info.authority : info.authority.substring(0, sep);
			myAuthority = primaryAuthority;
			myUriMatcher = buildUriMatcher(primaryAuthority);
		}
		super.attachInfo(context, info);
	}

	public String getAuthority() {
		return myAuthority;
	}

	private UriMatcher getUriMatcher() {
		UriMatcher matcher = myUriMatcher;
		if (matcher == null) {
			final Context context = getContext();
			final String fallback = context != null
					? context.getPackageName() + ".BookSearchHintProvider"
					: "";
			matcher = buildUriMatcher(fallback);
			myUriMatcher = matcher;
		}
		return matcher;
	}

	@Override
	public int delete(Uri uri, String selection, String[] selectionArgs) {
		throw new UnsupportedOperationException();
	}

	@Override
	public String getType(Uri uri) {
		switch (getUriMatcher().match(uri)) {
		case SEARCH_WORDS:
			return WORDS_MIME_TYPE;
		case GET_WORD:
			return DEFINITION_MIME_TYPE;
		case SEARCH_SUGGEST:
			return SearchManager.SUGGEST_MIME_TYPE;
		case REFRESH_SHORTCUT:
			return SearchManager.SHORTCUT_MIME_TYPE;
		default:
			throw new IllegalArgumentException("Unknown URL " + uri);
		}
	}

	@Override
	public Uri insert(Uri uri, ContentValues values) {
		throw new UnsupportedOperationException();
	}

	@Override
	public boolean onCreate() {
		return true;
	}

	// FBReader-Android-2: BookSearchHintProvider now runs in :libraryService and shares
	// the single WAL-enabled SQLiteBooksDatabase connection (no cross-process locking or resetDbConnection hack).
	private SQLiteDatabase getSharedDatabase() {
		final Context context = getContext();
		if (context == null) {
			return null;
		}
		return SQLiteBooksDatabase.getInstance(context).getDatabase();
	}

	private Cursor queryHints(String selection, String[] selectionArgs,
			String[] columns) {
		final SQLiteDatabase db = getSharedDatabase();
		if (db == null) {
			Log.w(TAG, "Shared SQLiteDatabase unavailable for query");
			return null;
		}

		final SQLiteQueryBuilder builder = new SQLiteQueryBuilder();
		builder.setTables(SQLiteBooksDatabase.BOOK_SEARCH_HINTS_VIEW);

		String[] effectiveArgs = null;
		if (selectionArgs != null) {
			effectiveArgs = new String[selectionArgs.length];
			System.arraycopy(selectionArgs, 0, effectiveArgs, 0, selectionArgs.length);
			if (effectiveArgs.length > 0 && effectiveArgs[0] != null) {
				effectiveArgs[0] = "%" + effectiveArgs[0].toUpperCase(Locale.ROOT) + "%";
			}
		}

		final Cursor cursor = builder.query(db, columns, selection,
				effectiveArgs, null, null, null);
		if (cursor == null) {
			return null;
		}
		if (!cursor.moveToFirst()) {
			cursor.close();
			return null;
		}
		return cursor;
	}

	@Override
	public Cursor query(Uri uri, String[] projection, String selection,
			String[] selectionArgs, String sortOrder) {
		final int match = getUriMatcher().match(uri);
		switch (match) {
		case SEARCH_SUGGEST:
		case SEARCH_WORDS:
			if (selectionArgs == null) {
				throw new IllegalArgumentException(
						"selectionArgs must be provided for the Uri: " + uri);
			}
			break;
		case GET_WORD:
		case REFRESH_SHORTCUT:
			break;
		default:
			throw new IllegalArgumentException("Unknown Uri: " + uri);
		}

		return queryHints(selection, selectionArgs, new String[] {
				BaseColumns._ID, SearchManager.SUGGEST_COLUMN_TEXT_1,
				SearchManager.SUGGEST_COLUMN_TEXT_2,
				SearchManager.SUGGEST_COLUMN_INTENT_EXTRA_DATA });
	}

	@Override
	public int update(Uri uri, ContentValues values, String selection,
			String[] selectionArgs) {
		throw new UnsupportedOperationException();
	}

}
