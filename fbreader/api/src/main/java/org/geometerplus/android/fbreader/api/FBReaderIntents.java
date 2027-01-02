/*
 * Copyright (C) 2009-2017 FBReader.ORG Limited <contact@fbreader.org>
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA
 * 02110-1301, USA.
 */

package org.geometerplus.android.fbreader.api;

import android.content.Intent;

import org.geometerplus.fbreader.book.*;

public abstract class FBReaderIntents {
	public static final String DEFAULT_PACKAGE = BuildConfig.FBREADER_DEFAULT_PACKAGE;
	public static final String ACTION_PREFIX = BuildConfig.FBREADER_ACTION_PREFIX;

	public interface Action {
		String API                              = ACTION_PREFIX + ".API";
		String API_CALLBACK                     = ACTION_PREFIX + ".API_CALLBACK";
		String VIEW                             = ACTION_PREFIX + ".VIEW";
		String CANCEL_MENU                      = ACTION_PREFIX + ".CANCEL_MENU";
		String CONFIG_SERVICE                   = ACTION_PREFIX + ".CONFIG_SERVICE";
		String LIBRARY_SERVICE                  = ACTION_PREFIX + ".LIBRARY_SERVICE";
		String BOOK_INFO                        = ACTION_PREFIX + ".BOOK_INFO";
		String LIBRARY                          = ACTION_PREFIX + ".LIBRARY";
		String EXTERNAL_LIBRARY                 = ACTION_PREFIX + ".EXTERNAL_LIBRARY";
		String BOOKMARKS                        = ACTION_PREFIX + ".BOOKMARKS";
		String EXTERNAL_BOOKMARKS               = ACTION_PREFIX + ".EXTERNAL_BOOKMARKS";
		String PREFERENCES                      = ACTION_PREFIX + ".PREFERENCES";
		String NETWORK_LIBRARY                  = ACTION_PREFIX + ".NETWORK_LIBRARY";
		String OPEN_NETWORK_CATALOG             = ACTION_PREFIX + ".OPEN_NETWORK_CATALOG";
		String ERROR                            = ACTION_PREFIX + ".ERROR";
		String CRASH                            = ACTION_PREFIX + ".CRASH";
		String PLUGIN                           = ACTION_PREFIX + ".PLUGIN";
		String CLOSE                            = ACTION_PREFIX + ".CLOSE";
		String PLUGIN_CRASH                     = ACTION_PREFIX + ".PLUGIN_CRASH";
		String EDIT_STYLES                      = ACTION_PREFIX + ".EDIT_STYLES";
		String EDIT_BOOKMARK                    = ACTION_PREFIX + ".EDIT_BOOKMARK";
		String SWITCH_YOTA_SCREEN               = ACTION_PREFIX + ".SWITCH_YOTA_SCREEN";

		String SYNC_START                       = ACTION_PREFIX + ".sync.START";
		String SYNC_STOP                        = ACTION_PREFIX + ".sync.STOP";
		String SYNC_SYNC                        = ACTION_PREFIX + ".sync.SYNC";
		String SYNC_QUICK_SYNC                  = ACTION_PREFIX + ".sync.QUICK_SYNC";

		String PLUGIN_VIEW                      = ACTION_PREFIX + ".plugin.VIEW";
		String PLUGIN_KILL                      = ACTION_PREFIX + ".plugin.KILL";
		String PLUGIN_CONNECT_COVER_SERVICE     = ACTION_PREFIX + ".plugin.CONNECT_COVER_SERVICE";
	}

	public interface Event {
		String CONFIG_OPTION_CHANGE             = "fbreader.config_service.option_change_event";

		String LIBRARY_BOOK                     = "fbreader.library_service.book_event";
		String LIBRARY_BUILD                    = "fbreader.library_service.build_event";
		String LIBRARY_COVER_READY              = "fbreader.library_service.cover_ready";

		String SYNC_UPDATED                     = "android.fbreader.event.sync.UPDATED";
	}

	public interface Key {
		String BOOK                             = "fbreader.book";
		String BOOKMARK                         = "fbreader.bookmark";
		String PLUGIN                           = "fbreader.plugin";
		String TYPE                             = "fbreader.type";
	}

	public static Intent defaultInternalIntent(String action) {
		return internalIntent(action).addCategory(Intent.CATEGORY_DEFAULT);
	}

	public static Intent internalIntent(String action) {
		return new Intent(action).setPackage(DEFAULT_PACKAGE);
	}

	public static void putBookExtra(Intent intent, String key, Book book) {
		intent.putExtra(key, SerializerUtil.serialize(book));
	}

	public static void putBookExtra(Intent intent, Book book) {
		putBookExtra(intent, Key.BOOK, book);
	}

	public static <B extends AbstractBook> B getBookExtra(Intent intent, String key, AbstractSerializer.BookCreator<B> creator) {
		return SerializerUtil.deserializeBook(intent.getStringExtra(key), creator);
	}

	public static <B extends AbstractBook> B getBookExtra(Intent intent, AbstractSerializer.BookCreator<B> creator) {
		return getBookExtra(intent, Key.BOOK, creator);
	}

	public static void putBookmarkExtra(Intent intent, String key, Bookmark bookmark) {
		intent.putExtra(key, SerializerUtil.serialize(bookmark));
	}

	public static void putBookmarkExtra(Intent intent, Bookmark bookmark) {
		putBookmarkExtra(intent, Key.BOOKMARK, bookmark);
	}

	public static Bookmark getBookmarkExtra(Intent intent, String key) {
		return SerializerUtil.deserializeBookmark(intent.getStringExtra(key));
	}

	public static Bookmark getBookmarkExtra(Intent intent) {
		return getBookmarkExtra(intent, Key.BOOKMARK);
	}
}
