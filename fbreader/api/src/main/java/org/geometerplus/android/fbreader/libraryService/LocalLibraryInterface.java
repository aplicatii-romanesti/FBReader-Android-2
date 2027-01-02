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

import java.util.List;

import org.geometerplus.zlibrary.text.view.ZLTextPositionWithTimestamp;

import org.geometerplus.fbreader.book.*;

/**
 * Direct in-process fast-path implemented by {@code LibraryService.LibraryImplementation}
 * when running inside the same OS process as {@link BookCollectionShadow} (ADR-0007, T18).
 *
 * <p>Bypasses XML string marshaling and Binder's 1 MB transaction buffer limit so large
 * libraries and bookmark lists never suffer {@code TransactionTooLargeException} truncation.
 */
public interface LocalLibraryInterface {
	void resetDirect(boolean force);
	IBookCollection.Status statusDirect();
	int sizeDirect();

	List<Book> booksDirect(BookQuery query);
	boolean hasBooksDirect(Filter filter);
	List<Book> recentlyAddedBooksDirect(int count);
	List<Book> recentlyOpenedBooksDirect(int count);
	Book getRecentBookDirect(int index);
	Book getBookByFileDirect(String path);
	Book getBookByIdDirect(long id);
	Book getBookByUidDirect(UID uid);
	Book getBookByHashDirect(String hash);

	List<Author> authorsDirect();
	List<Tag> tagsDirect();
	boolean hasSeriesDirect();
	List<String> seriesDirect();
	List<String> titlesDirect(BookQuery query);
	List<String> firstTitleLettersDirect();

	boolean saveBookDirect(Book book);
	boolean canRemoveBookDirect(Book book, boolean deleteFromDisk);
	void removeBookDirect(Book book, boolean deleteFromDisk);
	void addToRecentlyOpenedDirect(Book book);
	void removeFromRecentlyOpenedDirect(Book book);

	List<String> labelsDirect();
	void deleteBookLabelByUuidDirect(String uuid);
	List<String> deletedBookLabelUidsDirect(int limit, int page);
	void purgeBookLabelsDirect(List<String> uids);

	String getHashDirect(Book book, boolean force);
	void setHashDirect(Book book, String hash);

	ZLTextPositionWithTimestamp getStoredPositionDirect(long bookId);
	void storePositionDirect(long bookId, ZLTextPositionWithTimestamp position);

	boolean isHyperlinkVisitedDirect(Book book, String linkId);
	void markHyperlinkAsVisitedDirect(Book book, String linkId);

	String getCoverUrlDirect(String path);
	String getDescriptionDirect(Book book);

	List<Bookmark> bookmarksDirect(BookmarkQuery query);
	Bookmark saveBookmarkDirect(Bookmark bookmark);
	void deleteBookmarkDirect(Bookmark bookmark);
	List<String> deletedBookmarkUidsDirect();
	void purgeBookmarksDirect(List<String> uids);

	HighlightingStyle getHighlightingStyleDirect(int styleId);
	List<HighlightingStyle> highlightingStylesDirect();
	void saveHighlightingStyleDirect(HighlightingStyle style);
	int getDefaultHighlightingStyleIdDirect();
	void setDefaultHighlightingStyleIdDirect(int styleId);

	void rescanDirect(String path);
	List<IBookCollection.FormatDescriptor> formatsDirect();
	boolean setActiveFormatsDirect(List<String> formatIds);
}
