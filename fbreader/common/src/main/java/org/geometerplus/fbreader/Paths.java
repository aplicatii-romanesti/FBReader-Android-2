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

package org.geometerplus.fbreader;

import java.io.*;
import java.util.*;

import android.annotation.TargetApi;
import android.content.Context;
import android.os.Build;
import android.os.Environment;

import org.fbreader.util.IOUtil;

import org.geometerplus.zlibrary.core.options.ZLIntegerOption;
import org.geometerplus.zlibrary.core.options.ZLStringOption;
import org.geometerplus.zlibrary.core.options.ZLStringListOption;
import org.geometerplus.zlibrary.core.util.SystemInfo;

public abstract class Paths {
	// aplicatii.romanesti: app-private books directory (context.getFilesDir()/Books), initialized in ZLAndroidApplication.onCreate()
	private static volatile String ourInternalBooksDirectory;

	public static void init(Context context) {
		if (context == null) {
			return;
		}
		ourInternalBooksDirectory = resolveInternalBooksDirectory(context.getApplicationContext());
	}

	public static String internalBooksDirectory(Context context) {
		if (context != null) {
			final String dir = resolveInternalBooksDirectory(context.getApplicationContext());
			if (dir != null) {
				ourInternalBooksDirectory = dir;
				return dir;
			}
		}
		return internalBooksDirectory();
	}

	public static String internalBooksDirectory() {
		return ourInternalBooksDirectory;
	}

	private static String resolveInternalBooksDirectory(Context context) {
		if (context == null) {
			return null;
		}
		final File filesDir = context.getFilesDir();
		if (filesDir == null) {
			return null;
		}
		final File booksDir = new File(filesDir, "Books");
		if (!booksDir.exists()) {
			booksDir.mkdirs();
		}
		try {
			return booksDir.getCanonicalPath();
		} catch (IOException e) {
			return booksDir.getAbsolutePath();
		}
	}

	public static ZLStringListOption BookPathOption =
		pathOption("BooksDirectory", defaultBookDirectory());

	public static ZLStringListOption FontPathOption =
		pathOption("FontPathOption", cardDirectory() + "/Fonts");

	public static ZLStringListOption WallpaperPathOption =
		pathOption("WallpapersDirectory", cardDirectory() + "/Wallpapers");

	private static ZLStringOption ourTempDirectoryOption =
		new ZLStringOption("Files", "TemporaryDirectory", "");

	public static ZLStringOption TempDirectoryOption(Context context) {
		//if ("".equals(ourTempDirectoryOption.getValue()) //replaced by aplicatii.romanesti to force no sdcard!
//		String x=Environment.getExternalStorageDirectory().getPath(); //temp test
//		if ("".equals(ourTempDirectoryOption.getValue()) || ourTempDirectoryOption.getValue().startsWith(Environment.getExternalStorageDirectory().getPath())) {
//			ourTempDirectoryOption.setValue(internalTempDirectoryValue(context));
//		}
        ourTempDirectoryOption.setValue(internalTempDirectoryValue(context));
		return ourTempDirectoryOption;
	}

	private static String internalTempDirectoryValue(Context context) {
		String value = getExternalCacheDirPath(context);
		if (value == null && context != null) {
			final File cacheDir = context.getCacheDir();
			if (cacheDir != null) {
				cacheDir.mkdirs();
				if (cacheDir.exists() && cacheDir.isDirectory()) {
					value = cacheDir.getPath();
				}
			}
		}
		return value != null ? value : (mainBookDirectory() + "/.FBReader");
	}

	@TargetApi(Build.VERSION_CODES.FROYO)
	private static String getExternalCacheDirPath(Context context) {
		final File d = context != null ? context.getExternalCacheDir() : null;
		if (d != null) {
			d.mkdirs();
			if (d.exists() && d.isDirectory()) {
				return d.getPath();
			}
		}
		return null;
	}

	public static ZLStringOption DownloadsDirectoryOption() {
		return new ZLStringOption("Files", "DownloadsDirectory", mainBookDirectory());
	}

	public static ZLIntegerOption BookCollectionVersionOption() {//aplicatii.romanesti -> config BookCollectionVersion
		return new ZLIntegerOption("Files", "BookCollectionVersion", 0);
	}

	private static void addDirToList(List<String> list, String candidate) {
		if (candidate == null || !candidate.startsWith("/")) {
			return;
		}
		for (int count = 0; count < 5; ++count) {
			while (candidate.endsWith("/")) {
				candidate = candidate.substring(0, candidate.length() - 1);
			}
			final File f = new File(candidate);
			try {
				final String canonical = f.getCanonicalPath();
				if (canonical.equals(candidate)) {
					break;
				}
				candidate = canonical;
			} catch (Throwable t) {
				return;
			}
		}
		while (candidate.endsWith("/")) {
			candidate = candidate.substring(0, candidate.length() - 1);
		}
		if (!"".equals(candidate) && !list.contains(candidate) && new File(candidate).canRead()) {
			list.add(candidate);
		}
	}

	public static List<String> allCardDirectories() {
		final List<String> dirs = new LinkedList<String>();
		dirs.add(cardDirectory());
		addDirToList(dirs, System.getenv("SECONDARY_STORAGE"));
		/*
		BufferedReader reader = null;
		try {
			reader = new BufferedReader(new FileReader("/system/etc/vold.fstab"));
			String line;
			while ((line = reader.readLine()) != null) {
				final int hashIndex = line.indexOf("#");
				if (hashIndex >= 0) {
					line = line.substring(0, hashIndex);
				}
				final String[] parts = line.split("\\s+");
				if (parts.length >= 5) {
					addDirToList(dirs, parts[2]);
				}
			}
		} catch (Throwable e) {
		} finally {
			IOUtil.closeQuietly(reader);
		}
		*/
		return dirs;
	}

	public static String cardDirectory() {
		if (Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
			return Environment.getExternalStorageDirectory().getPath();
		}

		final List<String> dirNames = new LinkedList<String>();
		BufferedReader reader = null;
		try {
			reader = new BufferedReader(new FileReader("/proc/self/mounts"));
			String line;
			while ((line = reader.readLine()) != null) {
				final String[] parts = line.split("\\s+");
				if (parts.length >= 4 &&
					parts[2].toLowerCase().indexOf("fat") >= 0 &&
					parts[3].indexOf("rw") >= 0) {
					final File fsDir = new File(parts[1]);
					if (fsDir.isDirectory() && fsDir.canWrite()) {
						dirNames.add(fsDir.getPath());
					}
				}
			}
		} catch (Throwable e) {
		} finally {
			IOUtil.closeQuietly(reader);
		}

		for (String dir : dirNames) {
			if (dir.toLowerCase().indexOf("media") > 0) {
				return dir;
			}
		}
		if (dirNames.size() > 0) {
			return dirNames.get(0);
		}

		return Environment.getExternalStorageDirectory().getPath();
	}

	private static String defaultBookDirectory() {
		// aplicatii.romanesti: default to permission-free app-private files/Books
		final String internalDir = ourInternalBooksDirectory;
		return internalDir != null ? internalDir : (cardDirectory() + "/Books");
	}

	private static boolean isLegacyExternalBooksPath(String dir) {
		if (dir == null || dir.isEmpty()) {
			return false;
		}
		final String trimmed = dir.endsWith("/") ? dir.substring(0, dir.length() - 1) : dir;
		if ("/sdcard/Books".equals(trimmed) ||
			"/mnt/sdcard/Books".equals(trimmed) ||
			"/storage/emulated/0/Books".equals(trimmed)) {
			return true;
		}
		try {
			final String externalBooks = Environment.getExternalStorageDirectory().getPath() + "/Books";
			if (externalBooks.equals(trimmed)) {
				return true;
			}
		} catch (Throwable ignored) {
		}
		return false;
	}

	// aplicatii.romanesti: migrate persisted BooksDirectory / DownloadsDirectory away from dead /sdcard/Books
	public static void migrateBookPathIfNeeded(Context context) {
		final String internalDir = internalBooksDirectory(context);
		if (internalDir == null || internalDir.isEmpty()) {
			return;
		}
		final List<String> current = BookPathOption.getValue();
		final List<String> updated = new ArrayList<String>();
		updated.add(internalDir);
		for (String entry : current) {
			if (entry == null || entry.isEmpty() || internalDir.equals(entry)) {
				continue;
			}
			if (isLegacyExternalBooksPath(entry) && !new File(entry).canRead()) {
				continue;
			}
			if (!updated.contains(entry)) {
				updated.add(entry);
			}
		}
		if (!updated.equals(current)) {
			BookPathOption.setValue(updated);
		}
		final ZLStringOption downloadsOption = DownloadsDirectoryOption();
		final String downloadsDir = downloadsOption.getValue();
		if (downloadsDir == null || downloadsDir.isEmpty() ||
			(isLegacyExternalBooksPath(downloadsDir) && !new File(downloadsDir).canRead())) {
			downloadsOption.setValue(internalDir);
		}
	}

	private static ZLStringListOption pathOption(String key, String defaultDirectory) {
		final ZLStringListOption option = new ZLStringListOption(
			"Files", key, Collections.<String>emptyList(), "\n"
		);
		if (option.getValue().isEmpty()) {
			option.setValue(Collections.singletonList(defaultDirectory));
		}
		return option;
	}

	public static List<String> bookPath() {
		final List<String> path = new ArrayList<String>();
		final String internalDir = ourInternalBooksDirectory;
		if (internalDir != null && !internalDir.isEmpty()) {
			path.add(internalDir);
		}
		for (String entry : BookPathOption.getValue()) {
			if (entry == null || entry.isEmpty() || path.contains(entry)) {
				continue;
			}
			if (internalDir != null && isLegacyExternalBooksPath(entry) && !new File(entry).canRead()) {
				continue;
			}
			path.add(entry);
		}
		final String downloadsDirectory = DownloadsDirectoryOption().getValue();
		if (downloadsDirectory != null && !downloadsDirectory.isEmpty() && !path.contains(downloadsDirectory)) {
			if (!(internalDir != null && isLegacyExternalBooksPath(downloadsDirectory) && !new File(downloadsDirectory).canRead())) {
				path.add(downloadsDirectory);
			}
		}
		return path;
	}

	public static String mainBookDirectory() {
		final String internalDir = ourInternalBooksDirectory;
		if (internalDir != null && !internalDir.isEmpty()) {
			return internalDir;
		}
		final List<String> bookPath = BookPathOption.getValue();
		return bookPath.isEmpty() ? defaultBookDirectory() : bookPath.get(0);
	}

	public static SystemInfo systemInfo(Context context) {
		final Context appContext = context.getApplicationContext();
		return new SystemInfo() {
			public String tempDirectory() {
				final String value = ourTempDirectoryOption.getValue();
				if (!"".equals(value)) {
					return value;
				}//aplicatii.romanesti - this is for caching, so we don't evaluate again and again system temp folder.
				return internalTempDirectoryValue(appContext);
			}

			public String networkCacheDirectory() {
				return tempDirectory() + "/cache";
			}
		};
	}

	public static String systemShareDirectory() {
		return "/system/usr/share/FBReader";
	}
}
