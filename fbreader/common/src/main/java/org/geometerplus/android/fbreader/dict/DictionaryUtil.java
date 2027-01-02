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

package org.geometerplus.android.fbreader.dict;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.widget.Toast;

import org.geometerplus.zlibrary.core.resources.ZLResource;
import org.geometerplus.android.fbreader.FBReaderMainActivity;

/**
 * Dictionary / translation lookup using Android's standard zero-SDK {@link Intent#ACTION_PROCESS_TEXT}
 * contract (replaces legacy 2012 ABBYY Lingvo and Paragon OpenDictionary SDK JARs, T20).
 */
public abstract class DictionaryUtil {

	public static void init(Activity activity, Runnable postAction) {
		if (postAction != null) {
			postAction.run();
		}
	}

	/**
	 * Normalizes text for lookup: for single-word lookups, trims leading and trailing
	 * non-letter/non-digit punctuation.
	 */
	public static String normalizeQueryText(String text, boolean singleWord) {
		if (text == null) {
			return "";
		}
		if (!singleWord) {
			return text.trim();
		}
		int start = 0;
		int end = text.length();
		while (start < end && !Character.isLetterOrDigit(text.charAt(start))) {
			++start;
		}
		while (start < end && !Character.isLetterOrDigit(text.charAt(end - 1))) {
			--end;
		}
		return start < end ? text.substring(start, end) : "";
	}

	/**
	 * Builds a standard read-only {@link Intent#ACTION_PROCESS_TEXT} intent for dictionary
	 * or translation apps without requiring third-party SDKs or {@code <queries>} declarations.
	 */
	public static Intent createProcessTextIntent(String text) {
		final Intent intent = new Intent(Intent.ACTION_PROCESS_TEXT);
		intent.setType("text/plain");
		intent.putExtra(Intent.EXTRA_PROCESS_TEXT, text);
		intent.putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true);
		return intent;
	}

	public static void openTextInDictionary(
		final FBReaderMainActivity fbreader,
		String text,
		boolean singleWord,
		int selectionTop,
		int selectionBottom,
		final Runnable outliner
	) {
		final String textToTranslate = normalizeQueryText(text, singleWord);
		if (textToTranslate.isEmpty()) {
			return;
		}

		final Intent intent = createProcessTextIntent(textToTranslate);
		fbreader.runOnUiThread(new Runnable() {
			@Override
			public void run() {
				try {
					fbreader.startActivity(intent);
					if (outliner != null) {
						outliner.run();
					}
				} catch (ActivityNotFoundException e) {
					final ZLResource errorResource = ZLResource.resource("errorMessage");
					final ZLResource dictResource = errorResource.getResource("dictionaryNotInstalled");
					final String msg = dictResource.hasValue()
						? dictResource.getValue()
						: "No dictionary or translation app installed";
					Toast.makeText(fbreader, msg, Toast.LENGTH_SHORT).show();
				}
			}
		});
	}
}
