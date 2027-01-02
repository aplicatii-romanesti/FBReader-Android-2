/*
 * Copyright (C) 2010-2017 FBReader.ORG Limited <contact@fbreader.org>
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

package org.geometerplus.android.fbreader;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.text.Html;
import android.util.Log;

import androidx.core.content.FileProvider;

import org.geometerplus.zlibrary.core.filesystem.ZLPhysicalFile;
import org.geometerplus.zlibrary.core.filetypes.FileTypeCollection;
import org.geometerplus.zlibrary.core.resources.ZLResource;

import org.geometerplus.android.util.UIMessageUtil;
import org.geometerplus.fbreader.book.Book;
import org.geometerplus.fbreader.book.BookUtil;

public abstract class FBUtil {
	private static final String TAG = "FBUtil";

	public static void shareBook(Activity activity, Book book) {
		final ZLPhysicalFile file = BookUtil.fileByBook(book).getPhysicalFile();
		if (file == null) {
			// That should be impossible
			return;
		}
		try {
			// aplicatii.romanesti: Use scoped FileProvider URI instead of file:// to prevent FileUriExposedException (ADR-0004, T05)
			final String authority = activity.getPackageName() + ".fileprovider";
			final Uri uri = FileProvider.getUriForFile(activity, authority, file.javaFile());
			final CharSequence sharedFrom = Html.fromHtml(
				ZLResource.resource("sharing").getResource("sharedFrom").getValue(),
				Html.FROM_HTML_MODE_LEGACY
			);
			final Intent sendIntent = new Intent(Intent.ACTION_SEND)
				.setType(FileTypeCollection.Instance.rawMimeType(file).Name)
				.putExtra(Intent.EXTRA_SUBJECT, book.getTitle())
				.putExtra(Intent.EXTRA_TEXT, sharedFrom)
				.putExtra(Intent.EXTRA_STREAM, uri)
				.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			sendIntent.setClipData(ClipData.newRawUri(book.getTitle(), uri));

			final Intent chooser = Intent.createChooser(sendIntent, book.getTitle());
			chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			activity.startActivity(chooser);
		} catch (IllegalArgumentException e) {
			Log.w(TAG, "Cannot share book outside configured FileProvider paths: " + file.getPath(), e);
			UIMessageUtil.showErrorMessage(activity, "errorReadingFile", file.getPath());
		} catch (ActivityNotFoundException e) {
			Log.w(TAG, "No activity available to share book: " + file.getPath(), e);
			UIMessageUtil.showErrorMessage(activity, "cannotOpenBook");
		}
	}
}
