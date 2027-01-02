/*
 * Copyright (C) 2007-2017 FBReader.ORG Limited <contact@fbreader.org>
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

package org.geometerplus.android.fbreader.libraryService;

import java.util.*;

import android.app.Service;
import android.content.*;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Log;

import org.geometerplus.zlibrary.core.options.Config;

import org.geometerplus.zlibrary.text.view.ZLTextPositionWithTimestamp;

import org.geometerplus.fbreader.book.*;

import org.geometerplus.android.fbreader.api.FBReaderIntents;

public class BookCollectionShadow extends AbstractBookCollection<Book> implements ServiceConnection {
	private static final String TAG = "BookCollectionShadow";

	private volatile Context myContext;
	private volatile LibraryInterface myInterface;
	// FBReader-Android-2: Direct in-process fast-path bypassing XML-over-Binder 1 MB cap (ADR-0007, T18)
	private volatile LocalLibraryInterface myLocalInterface;
	private volatile long myConnectionTimestamp = -1;
	private final List<Runnable> myOnBindActions = new LinkedList<Runnable>();

	private final BroadcastReceiver myReceiver = new BroadcastReceiver() {
		public void onReceive(Context context, Intent intent) {
			if (!hasListeners()) {
				return;
			}

			try {
				final String type = intent.getStringExtra("type");
				if (FBReaderIntents.Event.LIBRARY_BOOK.equals(intent.getAction())) {
					final Book book = SerializerUtil.deserializeBook(intent.getStringExtra("book"), BookCollectionShadow.this);
					fireBookEvent(BookEvent.valueOf(type), book);
				} else {
					fireBuildEvent(Status.valueOf(type));
				}
			} catch (Exception e) {
				Log.w(TAG, "Failed to handle library event broadcast", e);
			}
		}
	};

	public boolean isUsingLocalFastPath() {
		return myLocalInterface != null;
	}

	public synchronized boolean bindToService(Context context, Runnable onBindAction) {
		if (myInterface != null && context != null && myContext == context) {
			if (onBindAction != null) {
				Config.Instance().runOnConnect(onBindAction);
			}
			return true;
		} else {
			if (onBindAction != null) {
				synchronized (myOnBindActions) {
					myOnBindActions.add(onBindAction);
				}
			}

			if (context == null) {
				return false;
			}

			final long ts = System.currentTimeMillis();
			if (myContext == context && ts <= myConnectionTimestamp + 1000) {
				return true;
			} else {
				myConnectionTimestamp = ts;
			}

			final boolean result = context.bindService(
				FBReaderIntents.internalIntent(FBReaderIntents.Action.LIBRARY_SERVICE),
				this,
				Service.BIND_AUTO_CREATE
			);
			if (result) {
				myContext = context;
			} else {
				myConnectionTimestamp = -1;
			}
			return result;
		}
	}

	public synchronized void unbind() {
		if (myContext != null) {
			try {
				myContext.unregisterReceiver(myReceiver);
			} catch (IllegalArgumentException e) {
				// called before regisration, that's ok
			} catch (Exception e) {
				Log.w(TAG, "Failed to unregister library broadcast receiver", e);
			}
			try {
				myContext.unbindService(this);
			} catch (Exception e) {
				Log.w(TAG, "Failed to unbind LibraryService", e);
			}
		}
		myInterface = null;
		myLocalInterface = null;
		myConnectionTimestamp = -1;
		myContext = null;
	}

	public synchronized void reset(boolean force) {
		if (myLocalInterface != null) {
			myLocalInterface.resetDirect(force);
			return;
		}
		if (myInterface != null) {
			try {
				myInterface.reset(force);
			} catch (RemoteException e) {
				Log.e(TAG, "RemoteException in reset", e);
			}
		}
	}

	public synchronized int size() {
		if (myLocalInterface != null) {
			return myLocalInterface.sizeDirect();
		}
		if (myInterface == null) {
			return 0;
		}
		try {
			return myInterface.size();
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in size", e);
			return 0;
		}
	}

	public synchronized Status status() {
		if (myLocalInterface != null) {
			return myLocalInterface.statusDirect();
		}
		if (myInterface == null) {
			return Status.NotStarted;
		}
		try {
			return Status.valueOf(myInterface.status());
		} catch (Throwable t) {
			Log.e(TAG, "Error querying library status", t);
			return Status.NotStarted;
		}
	}

	public List<Book> books(final BookQuery query) {
		return listCall(new ListCallable<Book>() {
			public List<Book> call() throws RemoteException {
				if (myLocalInterface != null) {
					return myLocalInterface.booksDirect(query);
				}
				return SerializerUtil.deserializeBookList(
					myInterface.books(SerializerUtil.serialize(query)), BookCollectionShadow.this
				);
			}
		});
	}

	public synchronized boolean hasBooks(Filter filter) {
		if (myLocalInterface != null) {
			return myLocalInterface.hasBooksDirect(filter);
		}
		if (myInterface == null) {
			return false;
		}
		try {
			return myInterface.hasBooks(SerializerUtil.serialize(new BookQuery(filter, 1)));
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in hasBooks", e);
			return false;
		}
	}

	public List<Book> recentlyAddedBooks(final int count) {
		return listCall(new ListCallable<Book>() {
			public List<Book> call() throws RemoteException {
				if (myLocalInterface != null) {
					return myLocalInterface.recentlyAddedBooksDirect(count);
				}
				return SerializerUtil.deserializeBookList(
					myInterface.recentlyAddedBooks(count), BookCollectionShadow.this
				);
			}
		});
	}

	public List<Book> recentlyOpenedBooks(final int count) {
		return listCall(new ListCallable<Book>() {
			public List<Book> call() throws RemoteException {
				if (myLocalInterface != null) {
					return myLocalInterface.recentlyOpenedBooksDirect(count);
				}
				return SerializerUtil.deserializeBookList(
					myInterface.recentlyOpenedBooks(count), BookCollectionShadow.this
				);
			}
		});
	}

	public synchronized Book getRecentBook(int index) {
		if (myLocalInterface != null) {
			return myLocalInterface.getRecentBookDirect(index);
		}
		if (myInterface == null) {
			return null;
		}
		try {
			return SerializerUtil.deserializeBook(myInterface.getRecentBook(index), this);
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in getRecentBook", e);
			return null;
		}
	}

	public synchronized Book getBookByFile(String path) {
		if (myLocalInterface != null) {
			return myLocalInterface.getBookByFileDirect(path);
		}
		if (myInterface == null) {
			return null;
		}
		try {
			return SerializerUtil.deserializeBook(myInterface.getBookByFile(path), this);
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in getBookByFile", e);
			return null;
		}
	}

	public synchronized Book getBookById(long id) {
		if (myLocalInterface != null) {
			return myLocalInterface.getBookByIdDirect(id);
		}
		if (myInterface == null) {
			return null;
		}
		try {
			return SerializerUtil.deserializeBook(myInterface.getBookById(id), this);
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in getBookById", e);
			return null;
		}
	}

	public synchronized Book getBookByUid(UID uid) {
		if (myLocalInterface != null) {
			return myLocalInterface.getBookByUidDirect(uid);
		}
		if (myInterface == null) {
			return null;
		}
		try {
			return SerializerUtil.deserializeBook(myInterface.getBookByUid(uid.Type, uid.Id), this);
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in getBookByUid", e);
			return null;
		}
	}

	public synchronized Book getBookByHash(String hash) {
		if (myLocalInterface != null) {
			return myLocalInterface.getBookByHashDirect(hash);
		}
		if (myInterface == null) {
			return null;
		}
		try {
			return SerializerUtil.deserializeBook(myInterface.getBookByHash(hash), this);
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in getBookByHash", e);
			return null;
		}
	}

	public List<Author> authors() {
		return listCall(new ListCallable<Author>() {
			public List<Author> call() throws RemoteException {
				if (myLocalInterface != null) {
					return myLocalInterface.authorsDirect();
				}
				final List<String> strings = myInterface.authors();
				final List<Author> authors = new ArrayList<Author>(strings.size());
				for (String s : strings) {
					authors.add(Util.stringToAuthor(s));
				}
				return authors;
			}
		});
	}

	public List<Tag> tags() {
		return listCall(new ListCallable<Tag>() {
			public List<Tag> call() throws RemoteException {
				if (myLocalInterface != null) {
					return myLocalInterface.tagsDirect();
				}
				final List<String> strings = myInterface.tags();
				final List<Tag> tags = new ArrayList<Tag>(strings.size());
				for (String s : strings) {
					tags.add(Util.stringToTag(s));
				}
				return tags;
			}
		});
	}

	public synchronized boolean hasSeries() {
		if (myLocalInterface != null) {
			return myLocalInterface.hasSeriesDirect();
		}
		if (myInterface != null) {
			try {
				return myInterface.hasSeries();
			} catch (RemoteException e) {
				Log.e(TAG, "RemoteException in hasSeries", e);
			}
		}
		return false;
	}

	public List<String> series() {
		return listCall(new ListCallable<String>() {
			public List<String> call() throws RemoteException {
				if (myLocalInterface != null) {
					return myLocalInterface.seriesDirect();
				}
				return myInterface.series();
			}
		});
	}

	public List<String> titles(final BookQuery query) {
		return listCall(new ListCallable<String>() {
			public List<String> call() throws RemoteException {
				if (myLocalInterface != null) {
					return myLocalInterface.titlesDirect(query);
				}
				return myInterface.titles(SerializerUtil.serialize(query));
			}
		});
	}

	public List<String> firstTitleLetters() {
		return listCall(new ListCallable<String>() {
			public List<String> call() throws RemoteException {
				if (myLocalInterface != null) {
					return myLocalInterface.firstTitleLettersDirect();
				}
				return myInterface.firstTitleLetters();
			}
		});
	}

	public synchronized boolean saveBook(Book book) {
		if (myLocalInterface != null) {
			return myLocalInterface.saveBookDirect(book);
		}
		if (myInterface == null) {
			return false;
		}
		try {
			return myInterface.saveBook(SerializerUtil.serialize(book));
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in saveBook", e);
			return false;
		}
	}

	public synchronized boolean canRemoveBook(Book book, boolean deleteFromDisk) {
		if (myLocalInterface != null) {
			return myLocalInterface.canRemoveBookDirect(book, deleteFromDisk);
		}
		if (myInterface == null) {
			return false;
		}
		try {
			return myInterface.canRemoveBook(SerializerUtil.serialize(book), deleteFromDisk);
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in canRemoveBook", e);
			return false;
		}
	}

	public synchronized void removeBook(Book book, boolean deleteFromDisk) {
		if (myLocalInterface != null) {
			myLocalInterface.removeBookDirect(book, deleteFromDisk);
			return;
		}
		if (myInterface != null) {
			try {
				myInterface.removeBook(SerializerUtil.serialize(book), deleteFromDisk);
			} catch (RemoteException e) {
				Log.e(TAG, "RemoteException in removeBook", e);
			}
		}
	}

	public synchronized void addToRecentlyOpened(Book book) {
		if (myLocalInterface != null) {
			myLocalInterface.addToRecentlyOpenedDirect(book);
			return;
		}
		if (myInterface != null) {
			try {
				myInterface.addToRecentlyOpened(SerializerUtil.serialize(book));
			} catch (RemoteException e) {
				Log.e(TAG, "RemoteException in addToRecentlyOpened", e);
			}
		}
	}

	public synchronized void removeFromRecentlyOpened(Book book) {
		if (myLocalInterface != null) {
			myLocalInterface.removeFromRecentlyOpenedDirect(book);
			return;
		}
		if (myInterface != null) {
			try {
				myInterface.removeFromRecentlyOpened(SerializerUtil.serialize(book));
			} catch (RemoteException e) {
				Log.e(TAG, "RemoteException in removeFromRecentlyOpened", e);
			}
		}
	}

	public List<String> labels() {
		return listCall(new ListCallable<String>() {
			public List<String> call() throws RemoteException {
				if (myLocalInterface != null) {
					return myLocalInterface.labelsDirect();
				}
				return myInterface.labels();
			}
		});
	}

	public synchronized void deleteBookLabelByUuid(String uuid) {
		if (myLocalInterface != null) {
			myLocalInterface.deleteBookLabelByUuidDirect(uuid);
			return;
		}
		if (myInterface != null) {
			try {
				myInterface.deleteBookLabelByUuid(uuid);
			} catch (RemoteException e) {
				Log.e(TAG, "RemoteException in deleteBookLabelByUuid", e);
			}
		}
	}

	public synchronized List<String> deletedBookLabelUids(final int limit, final int page) {
		return listCall(new ListCallable<String>() {
			public List<String> call() throws RemoteException {
				if (myLocalInterface != null) {
					return myLocalInterface.deletedBookLabelUidsDirect(limit, page);
				}
				return myInterface.deletedBookLabelUids(limit, page);
			}
		});
	}

	public void purgeBookLabels(List<String> uids) {
		if (myLocalInterface != null) {
			myLocalInterface.purgeBookLabelsDirect(uids);
			return;
		}
		if (myInterface != null) {
			try {
				myInterface.purgeBookLabels(uids);
			} catch (RemoteException e) {
				Log.e(TAG, "RemoteException in purgeBookLabels", e);
			}
		}
	}

	public String getHash(Book book, boolean force) {
		if (myLocalInterface != null) {
			return myLocalInterface.getHashDirect(book, force);
		}
		if (myInterface == null) {
			return null;
		}
		try {
			return myInterface.getHash(SerializerUtil.serialize(book), force);
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in getHash", e);
			return null;
		}
	}

	public void setHash(Book book, String hash) {
		if (myLocalInterface != null) {
			myLocalInterface.setHashDirect(book, hash);
			return;
		}
		if (myInterface == null) {
			return;
		}
		try {
			myInterface.setHash(SerializerUtil.serialize(book), hash);
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in setHash", e);
		}
	}

	public synchronized ZLTextPositionWithTimestamp getStoredPosition(long bookId) {
		if (myLocalInterface != null) {
			return myLocalInterface.getStoredPositionDirect(bookId);
		}
		if (myInterface == null) {
			return null;
		}

		try {
			final PositionWithTimestamp pos = myInterface.getStoredPosition(bookId);
			if (pos == null) {
				return null;
			}

			return new ZLTextPositionWithTimestamp(
				pos.ParagraphIndex, pos.ElementIndex, pos.CharIndex, pos.Timestamp
			);
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in getStoredPosition", e);
			return null;
		}
	}

	public synchronized void storePosition(final long bookId, final ZLTextPositionWithTimestamp position) {
		if (position == null) {
			return;
		}
		if (myLocalInterface != null) {
			myLocalInterface.storePositionDirect(bookId, position);
			return;
		}

		bindToService(myContext, new Runnable() {
			public void run() {
				if (myLocalInterface != null) {
					myLocalInterface.storePositionDirect(bookId, position);
					return;
				}
				try {
					myInterface.storePosition(bookId, new PositionWithTimestamp(position));
				} catch (RemoteException e) {
					Log.e(TAG, "RemoteException in storePosition", e);
				}
			}
		});
	}

	public synchronized boolean isHyperlinkVisited(Book book, String linkId) {
		if (myLocalInterface != null) {
			return myLocalInterface.isHyperlinkVisitedDirect(book, linkId);
		}
		if (myInterface == null) {
			return false;
		}

		try {
			return myInterface.isHyperlinkVisited(SerializerUtil.serialize(book), linkId);
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in isHyperlinkVisited", e);
			return false;
		}
	}

	public synchronized void markHyperlinkAsVisited(Book book, String linkId) {
		if (myLocalInterface != null) {
			myLocalInterface.markHyperlinkAsVisitedDirect(book, linkId);
			return;
		}
		if (myInterface != null) {
			try {
				myInterface.markHyperlinkAsVisited(SerializerUtil.serialize(book), linkId);
			} catch (RemoteException e) {
				Log.e(TAG, "RemoteException in markHyperlinkAsVisited", e);
			}
		}
	}

	@Override
	public String getCoverUrl(Book book) {
		if (myLocalInterface != null) {
			return myLocalInterface.getCoverUrlDirect(book.getPath());
		}
		if (myInterface == null) {
			return null;
		}
		try {
			return myInterface.getCoverUrl(book.getPath());
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in getCoverUrl", e);
			return null;
		}
	}

	@Override
	public String getDescription(Book book) {
		if (myLocalInterface != null) {
			return myLocalInterface.getDescriptionDirect(book);
		}
		if (myInterface == null) {
			return null;
		}
		try {
			return myInterface.getDescription(SerializerUtil.serialize(book));
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in getDescription", e);
			return null;
		}
	}

	@Override
	public List<Bookmark> bookmarks(final BookmarkQuery query) {
		return listCall(new ListCallable<Bookmark>() {
			public List<Bookmark> call() throws RemoteException {
				if (myLocalInterface != null) {
					return myLocalInterface.bookmarksDirect(query);
				}
				return SerializerUtil.deserializeBookmarkList(
					myInterface.bookmarks(SerializerUtil.serialize(query))
				);
			}
		});
	}

	public synchronized void saveBookmark(final Bookmark bookmark) {
		if (myLocalInterface != null) {
			final Bookmark saved = myLocalInterface.saveBookmarkDirect(bookmark);
			if (saved != null && saved != bookmark) {
				bookmark.update(saved);
			}
			return;
		}
		bindToService(myContext, new Runnable() {
			public void run() {
				if (myLocalInterface != null) {
					final Bookmark saved = myLocalInterface.saveBookmarkDirect(bookmark);
					if (saved != null && saved != bookmark) {
						bookmark.update(saved);
					}
					return;
				}
				try {
					bookmark.update(SerializerUtil.deserializeBookmark(
						myInterface.saveBookmark(SerializerUtil.serialize(bookmark))
					));
				} catch (RemoteException e) {
					Log.e(TAG, "RemoteException in saveBookmark", e);
				}
			}
		});
	}

	public synchronized void deleteBookmark(Bookmark bookmark) {
		if (myLocalInterface != null) {
			myLocalInterface.deleteBookmarkDirect(bookmark);
			return;
		}
		if (myInterface != null) {
			try {
				myInterface.deleteBookmark(SerializerUtil.serialize(bookmark));
			} catch (RemoteException e) {
				Log.e(TAG, "RemoteException in deleteBookmark", e);
			}
		}
	}

	public synchronized List<String> deletedBookmarkUids() {
		return listCall(new ListCallable<String>() {
			public List<String> call() throws RemoteException {
				if (myLocalInterface != null) {
					return myLocalInterface.deletedBookmarkUidsDirect();
				}
				return myInterface.deletedBookmarkUids();
			}
		});
	}

	public void purgeBookmarks(List<String> uids) {
		if (myLocalInterface != null) {
			myLocalInterface.purgeBookmarksDirect(uids);
			return;
		}
		if (myInterface != null) {
			try {
				myInterface.purgeBookmarks(uids);
			} catch (RemoteException e) {
				Log.e(TAG, "RemoteException in purgeBookmarks", e);
			}
		}
	}

	public synchronized HighlightingStyle getHighlightingStyle(int styleId) {
		if (myLocalInterface != null) {
			return myLocalInterface.getHighlightingStyleDirect(styleId);
		}
		if (myInterface == null) {
			return null;
		}
		try {
			return SerializerUtil.deserializeStyle(myInterface.getHighlightingStyle(styleId));
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in getHighlightingStyle", e);
			return null;
		}
	}

	public List<HighlightingStyle> highlightingStyles() {
		return listCall(new ListCallable<HighlightingStyle>() {
			public List<HighlightingStyle> call() throws RemoteException {
				if (myLocalInterface != null) {
					return myLocalInterface.highlightingStylesDirect();
				}
				return SerializerUtil.deserializeStyleList(myInterface.highlightingStyles());
			}
		});
	}

	public synchronized void saveHighlightingStyle(HighlightingStyle style) {
		if (myLocalInterface != null) {
			myLocalInterface.saveHighlightingStyleDirect(style);
			return;
		}
		if (myInterface != null) {
			try {
				myInterface.saveHighlightingStyle(SerializerUtil.serialize(style));
			} catch (RemoteException e) {
				Log.e(TAG, "RemoteException in saveHighlightingStyle", e);
			}
		}
	}

	public int getDefaultHighlightingStyleId() {
		if (myLocalInterface != null) {
			return myLocalInterface.getDefaultHighlightingStyleIdDirect();
		}
		if (myInterface == null) {
			return 1;
		}
		try {
			return myInterface.getDefaultHighlightingStyleId();
		} catch (RemoteException e) {
			Log.e(TAG, "RemoteException in getDefaultHighlightingStyleId", e);
			return 1;
		}
	}

	public void setDefaultHighlightingStyleId(int styleId) {
		if (myLocalInterface != null) {
			myLocalInterface.setDefaultHighlightingStyleIdDirect(styleId);
			return;
		}
		if (myInterface != null) {
			try {
				myInterface.setDefaultHighlightingStyleId(styleId);
			} catch (RemoteException e) {
				Log.e(TAG, "RemoteException in setDefaultHighlightingStyleId", e);
			}
		}
	}

	public synchronized void rescan(String path) {
		if (myLocalInterface != null) {
			myLocalInterface.rescanDirect(path);
			return;
		}
		if (myInterface != null) {
			try {
				myInterface.rescan(path);
			} catch (RemoteException e) {
				Log.e(TAG, "RemoteException in rescan", e);
			}
		}
	}

	public List<FormatDescriptor> formats() {
		return listCall(new ListCallable<FormatDescriptor>() {
			public List<FormatDescriptor> call() throws RemoteException {
				if (myLocalInterface != null) {
					return myLocalInterface.formatsDirect();
				}
				final List<String> serialized = myInterface.formats();
				final List<FormatDescriptor> formats =
					new ArrayList<FormatDescriptor>(serialized.size());
				for (String s : serialized) {
					formats.add(Util.stringToFormatDescriptor(s));
				}
				return formats;
			}
		});
	}

	public synchronized boolean setActiveFormats(List<String> formats) {
		if (myLocalInterface != null) {
			return myLocalInterface.setActiveFormatsDirect(formats);
		}
		if (myInterface != null) {
			try {
				return myInterface.setActiveFormats(formats);
			} catch (RemoteException e) {
				Log.e(TAG, "RemoteException in setActiveFormats", e);
			}
		}
		return false;
	}

	private interface ListCallable<T> {
		List<T> call() throws RemoteException;
	}

	private synchronized <T> List<T> listCall(ListCallable<T> callable) {
		if (myLocalInterface == null && myInterface == null) {
			return Collections.emptyList();
		}
		try {
			return callable.call();
		} catch (Exception e) {
			Log.e(TAG, "Library query failed", e);
			return Collections.emptyList();
		} catch (Throwable e) {
			Log.e(TAG, "Unexpected error in library query", e);
			return Collections.emptyList();
		}
	}

	// method from ServiceConnection interface
	public void onServiceConnected(ComponentName name, IBinder service) {
		synchronized (this) {
			myInterface = LibraryInterface.Stub.asInterface(service);
			myLocalInterface = service instanceof LocalLibraryInterface
				? (LocalLibraryInterface)service
				: null;
			myConnectionTimestamp = -1;
		}

		final List<Runnable> actions;
		synchronized (myOnBindActions) {
			actions = new ArrayList<Runnable>(myOnBindActions);
			myOnBindActions.clear();
		}
		for (Runnable a : actions) {
			Config.Instance().runOnConnect(a);
		}

		if (myContext != null) {
			myContext.registerReceiver(myReceiver, new IntentFilter(FBReaderIntents.Event.LIBRARY_BOOK), Context.RECEIVER_NOT_EXPORTED); //FBReader-Android-2 added Context.RECEIVER_NOT_EXPORTED pt Andoird 14
			myContext.registerReceiver(myReceiver, new IntentFilter(FBReaderIntents.Event.LIBRARY_BUILD), Context.RECEIVER_NOT_EXPORTED); //FBReader-Android-2 added Context.RECEIVER_NOT_EXPORTED pt Andoird 14
		}
	}

	// method from ServiceConnection interface
	public synchronized void onServiceDisconnected(ComponentName name) {
		myInterface = null;
		myLocalInterface = null;
	}

	public Book createBook(long id, String url, String title, String encoding, String language) {
		return new Book(id, url.substring("file://".length()), title, encoding, language);
	}
}
