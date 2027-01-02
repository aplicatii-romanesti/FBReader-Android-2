/*
 * Copyright (C) 2026 FBReader-Android-2 Contributors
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

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.res.AssetManager;

import org.geometerplus.zlibrary.ui.android.R;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.geometerplus.android.fbreader.libraryService.BookCollectionShadow;
import org.geometerplus.fbreader.Paths;

/**
 * Extracts and synchronizes bundled EPUBs from APK assets (data/SDCard/Books/)
 * into permission-free app-private storage (context.getFilesDir()/Books).
 *
 * Replaces the legacy FBReaderApp.copyBooksToSDCard() + CountDownLatch startup flow:
 * - Never blocks the UI thread or shows dialogs when already up to date.
 * - Preserves subfolder structure (needed by BookSearchHintsV2).
 * - Diffs via size + CRC32 manifest to skip unchanged files, atomically replace updated
 *   books, and remove bundled books dropped from newer APKs without touching user files.
 */
public final class BundledBooksSyncManager {
	private static final String TAG = "BundledBooksSync";
	public static final String BUNDLED_ASSETS_ROOT = "data/SDCard/Books";
	private static final String MANIFEST_FILE_NAME = ".bundled_manifest";
	private static final int BUFFER_SIZE = 32 * 1024;

	private static final Object LOCK = new Object();
	private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

	private static boolean sSyncInProgress = false;
	private static final List<Runnable> sPendingCallbacks = new ArrayList<>();
	private static WeakReference<Activity> sActiveActivity = new WeakReference<>(null);
	private static WeakReference<AlertDialog> sProgressDialog = new WeakReference<>(null);
	private static WeakReference<ProgressBar> sProgressBar = new WeakReference<>(null);
	private static WeakReference<TextView> sProgressMessage = new WeakReference<>(null);

	static final class ManifestEntry {
		final long size;
		final long crc32;
		final boolean extracted;

		ManifestEntry(long size, long crc32, boolean extracted) {
			this.size = size;
			this.crc32 = crc32;
			this.extracted = extracted;
		}
	}

	private BundledBooksSyncManager() {
	}

	public static int getAppVersionCode(Context context) {
		try {
			final PackageInfo pinfo = context.getPackageManager().getPackageInfo(
				context.getPackageName(), 0
			);
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
				return (int)pinfo.getLongVersionCode();
			}
			@SuppressWarnings("deprecation")
			final int legacyCode = pinfo.versionCode;
			return legacyCode;
		} catch (Exception e) {
			Log.e(TAG, "Failed to read package versionCode", e);
			return 0;
		}
	}

	/**
	 * Fast check (must be called after ConfigService is connected) to determine whether
	 * bundled EPUB extraction/sync needs to run.
	 */
	public static boolean isSyncNeeded(Context context) {
		final Context appContext = context.getApplicationContext();
		final int apkVersion = getAppVersionCode(appContext);
		final int syncedVersion = Paths.BookCollectionVersionOption().getValue();
		if (apkVersion > 0 && apkVersion != syncedVersion) {
			return true;
		}

		final String booksDirPath = Paths.internalBooksDirectory(appContext);
		if (booksDirPath == null) {
			return false;
		}
		final File manifestFile = new File(booksDirPath, MANIFEST_FILE_NAME);
		if (!manifestFile.exists()) {
			return hasTopLevelBundledAssets(appContext.getAssets());
		}
		return false;
	}

	private static boolean hasTopLevelBundledAssets(AssetManager assets) {
		try {
			final String[] entries = assets.list(BUNDLED_ASSETS_ROOT);
			return entries != null && entries.length > 0;
		} catch (IOException e) {
			return false;
		}
	}

	/**
	 * Runs bundled book extraction asynchronously if needed, then invokes {@code onComplete}
	 * on the main thread. If already up to date, invokes {@code onComplete} immediately without
	 * spawning a thread or showing any dialog.
	 */
	public static void syncIfNeeded(
		final Activity activity,
		final BookCollectionShadow collection,
		final Runnable onComplete
	) {
		final Context appContext = activity.getApplicationContext();
		Paths.migrateBookPathIfNeeded(appContext);

		synchronized (LOCK) {
			if (sSyncInProgress) {
				if (onComplete != null) {
					sPendingCallbacks.add(onComplete);
				}
				sActiveActivity = new WeakReference<Activity>(activity);
				return;
			}

			if (!isSyncNeeded(appContext)) {
				if (onComplete != null) {
					onComplete.run();
				}
				return;
			}

			sSyncInProgress = true;
			sActiveActivity = new WeakReference<Activity>(activity);
			if (onComplete != null) {
				sPendingCallbacks.add(onComplete);
			}
		}

		final Thread worker = new Thread("BundledBooksSync") {
			@Override
			public void run() {
				performSync(appContext, collection);
			}
		};
		worker.start();
	}

	public static void onActivityDestroyed(final Activity activity) {
		if (activity == null) {
			return;
		}
		synchronized (LOCK) {
			final Activity current = sActiveActivity.get();
			if (current == activity) {
				sActiveActivity = new WeakReference<Activity>(null);
				dismissProgressDialogOnMain();
			}
		}
	}

	private static void performSync(final Context appContext, final BookCollectionShadow collection) {
		final int apkVersion = getAppVersionCode(appContext);
		try {
			final String booksDirPath = Paths.internalBooksDirectory(appContext);
			if (booksDirPath == null) {
				Log.e(TAG, "Internal books directory is unavailable");
				return;
			}
			final File booksDir = new File(booksDirPath);
			if (!booksDir.exists() && !booksDir.mkdirs()) {
				Log.e(TAG, "Failed to create internal books directory: " + booksDirPath);
				return;
			}

			final AssetManager assets = appContext.getAssets();
			final List<String> assetRelPaths = new ArrayList<String>();
			collectAssetFiles(assets, BUNDLED_ASSETS_ROOT, "", assetRelPaths);
			Collections.sort(assetRelPaths);

			if (assetRelPaths.isEmpty()) {
				Log.i(TAG, "No bundled books found under assets/" + BUNDLED_ASSETS_ROOT);
				if (apkVersion > 0) {
					Paths.BookCollectionVersionOption().setValue(apkVersion);
				}
				return;
			}

			showProgressDialogOnMain(assetRelPaths.size());

			final File manifestFile = new File(booksDir, MANIFEST_FILE_NAME);
			final Map<String, ManifestEntry> prevManifest = loadManifest(manifestFile);
			final Map<String, ManifestEntry> newManifest = new LinkedHashMap<String, ManifestEntry>();
			final byte[] buffer = new byte[BUFFER_SIZE];

			int extractedCount = 0;
			int skippedCount = 0;
			int deletedCount = 0;
			int processed = 0;

			for (String relPath : assetRelPaths) {
				final String assetPath = BUNDLED_ASSETS_ROOT + "/" + relPath;
				final File destFile = new File(booksDir, relPath);
				final ManifestEntry prevEntry = prevManifest.get(relPath);

				final ManifestEntry syncedEntry = syncSingleAsset(
					assets, assetPath, destFile, prevEntry, buffer
				);
				newManifest.put(relPath, syncedEntry);
				if (syncedEntry.extracted) {
					extractedCount++;
				} else {
					skippedCount++;
				}

				processed++;
				updateProgressOnMain(processed, assetRelPaths.size());
			}

			// Remove bundled books that existed in previous APK version but were removed in this APK
			for (String oldRelPath : prevManifest.keySet()) {
				if (!newManifest.containsKey(oldRelPath)) {
					final File oldFile = new File(booksDir, oldRelPath);
					if (oldFile.exists() && oldFile.delete()) {
						deletedCount++;
						pruneEmptyParents(oldFile.getParentFile(), booksDir);
					}
				}
			}

			saveManifest(manifestFile, newManifest);

			if (apkVersion > 0) {
				Paths.BookCollectionVersionOption().setValue(apkVersion);
			}

			Log.i(TAG, "Bundled books sync complete (version=" + apkVersion
				+ ", total=" + assetRelPaths.size()
				+ ", extracted=" + extractedCount
				+ ", skipped=" + skippedCount
				+ ", deleted=" + deletedCount + ")");

			Paths.migrateBookPathIfNeeded(appContext);
			if (collection != null) {
				collection.reset(true);
			}
		} catch (Throwable t) {
			Log.e(TAG, "Failed to sync bundled books", t);
		} finally {
			finishSyncOnMain();
		}
	}

	private static void collectAssetFiles(
		AssetManager assets,
		String assetRoot,
		String relPrefix,
		List<String> outRelPaths
	) throws IOException {
		final String currentAssetPath = relPrefix.isEmpty() ? assetRoot : (assetRoot + "/" + relPrefix);
		final String[] children = assets.list(currentAssetPath);
		if (children == null || children.length == 0) {
			if (!relPrefix.isEmpty() && isReadableAssetFile(assets, currentAssetPath)) {
				outRelPaths.add(relPrefix);
			}
			return;
		}
		for (String child : children) {
			if (child == null || child.isEmpty() || child.startsWith(".")) {
				continue;
			}
			final String childRel = relPrefix.isEmpty() ? child : (relPrefix + "/" + child);
			collectAssetFiles(assets, assetRoot, childRel, outRelPaths);
		}
	}

	private static boolean isReadableAssetFile(AssetManager assets, String assetPath) {
		InputStream in = null;
		try {
			in = assets.open(assetPath);
			return true;
		} catch (IOException e) {
			return false;
		} finally {
			closeQuietly(in);
		}
	}

	static ManifestEntry syncSingleAsset(
		AssetManager assets,
		String assetPath,
		File destFile,
		ManifestEntry prevEntry,
		byte[] buffer
	) throws IOException {
		final File parentDir = destFile.getParentFile();
		if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
			throw new IOException("Failed to create directory: " + parentDir);
		}

		if (destFile.exists() && destFile.isFile()) {
			final ManifestEntry assetEntry = computeAssetMetrics(assets, assetPath, buffer);
			if (destFile.length() == assetEntry.size) {
				final long existingCrc = (prevEntry != null && prevEntry.size == assetEntry.size)
					? prevEntry.crc32
					: computeFileCrc32(destFile, buffer);
				if (existingCrc == assetEntry.crc32) {
					return assetEntry;
				}
			}
		}

		// Atomic write: extract to hidden .tmp file in the same directory, then rename
		final File tmpFile = new File(parentDir, "." + destFile.getName() + ".tmp");
		final CRC32 crc = new CRC32();
		long totalBytes = 0;
		InputStream in = null;
		OutputStream out = null;
		boolean success = false;
		try {
			in = assets.open(assetPath);
			out = new FileOutputStream(tmpFile);
			int read;
			while ((read = in.read(buffer)) != -1) {
				out.write(buffer, 0, read);
				crc.update(buffer, 0, read);
				totalBytes += read;
			}
			out.flush();
			out.close();
			out = null;

			if (!tmpFile.renameTo(destFile)) {
				if (destFile.exists() && !destFile.delete()) {
					throw new IOException("Failed to remove existing file: " + destFile);
				}
				if (!tmpFile.renameTo(destFile)) {
					throw new IOException("Failed to rename " + tmpFile + " to " + destFile);
				}
			}
			success = true;
			return new ManifestEntry(totalBytes, crc.getValue(), true);
		} finally {
			closeQuietly(in);
			closeQuietly(out);
			if (!success && tmpFile.exists()) {
				//noinspection ResultOfMethodCallIgnored
				tmpFile.delete();
			}
		}
	}

	private static ManifestEntry computeAssetMetrics(
		AssetManager assets,
		String assetPath,
		byte[] buffer
	) throws IOException {
		final CRC32 crc = new CRC32();
		long totalBytes = 0;
		InputStream in = null;
		try {
			in = assets.open(assetPath);
			int read;
			while ((read = in.read(buffer)) != -1) {
				crc.update(buffer, 0, read);
				totalBytes += read;
			}
			return new ManifestEntry(totalBytes, crc.getValue(), false);
		} finally {
			closeQuietly(in);
		}
	}

	private static long computeFileCrc32(File file, byte[] buffer) throws IOException {
		final CRC32 crc = new CRC32();
		InputStream in = null;
		try {
			in = new FileInputStream(file);
			int read;
			while ((read = in.read(buffer)) != -1) {
				crc.update(buffer, 0, read);
			}
			return crc.getValue();
		} finally {
			closeQuietly(in);
		}
	}

	static Map<String, ManifestEntry> loadManifest(File manifestFile) {
		final Map<String, ManifestEntry> map = new LinkedHashMap<>();
		if (!manifestFile.exists()) {
			return map;
		}
		BufferedReader reader = null;
		try {
			reader = new BufferedReader(new InputStreamReader(
				new FileInputStream(manifestFile), StandardCharsets.UTF_8
			));
			String line;
			while ((line = reader.readLine()) != null) {
				final String[] parts = line.split("\t");
				if (parts.length == 3) {
					try {
						final long size = Long.parseLong(parts[1]);
						final long crc = Long.parseLong(parts[2]);
						map.put(parts[0], new ManifestEntry(size, crc, false));
					} catch (NumberFormatException ignored) {
					}
				}
			}
		} catch (IOException e) {
			Log.w(TAG, "Failed to read bundled manifest", e);
		} finally {
			closeQuietly(reader);
		}
		return map;
	}

	static void saveManifest(File manifestFile, Map<String, ManifestEntry> entries) {
		final File tmpFile = new File(manifestFile.getParentFile(), MANIFEST_FILE_NAME + ".tmp");
		BufferedWriter writer = null;
		boolean success = false;
		try {
			writer = new BufferedWriter(new OutputStreamWriter(
				new FileOutputStream(tmpFile), StandardCharsets.UTF_8
			));
			for (Map.Entry<String, ManifestEntry> entry : entries.entrySet()) {
				final ManifestEntry m = entry.getValue();
				writer.write(entry.getKey());
				writer.write('\t');
				writer.write(Long.toString(m.size));
				writer.write('\t');
				writer.write(Long.toString(m.crc32));
				writer.newLine();
			}
			writer.flush();
			writer.close();
			writer = null;

			if (!tmpFile.renameTo(manifestFile)) {
				if (manifestFile.exists()) {
					//noinspection ResultOfMethodCallIgnored
					manifestFile.delete();
				}
				//noinspection ResultOfMethodCallIgnored
				tmpFile.renameTo(manifestFile);
			}
			success = true;
		} catch (IOException e) {
			Log.w(TAG, "Failed to save bundled manifest", e);
		} finally {
			closeQuietly(writer);
			if (!success && tmpFile.exists()) {
				//noinspection ResultOfMethodCallIgnored
				tmpFile.delete();
			}
		}
	}

	static void pruneEmptyParents(File dir, File stopAt) {
		File current = dir;
		while (current != null && !current.equals(stopAt)) {
			final String[] list = current.list();
			if (list != null && list.length == 0) {
				if (!current.delete()) {
					break;
				}
				current = current.getParentFile();
			} else {
				break;
			}
		}
	}

	private static void showProgressDialogOnMain(final int max) {
		MAIN_HANDLER.post(new Runnable() {
			@Override
			public void run() {
				synchronized (LOCK) {
					if (!sSyncInProgress) {
						return;
					}
					final Activity activity = sActiveActivity.get();
					if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
						return;
					}
					final AlertDialog existingDialog = sProgressDialog.get();
					if (existingDialog != null && existingDialog.isShowing()) {
						final ProgressBar bar = sProgressBar.get();
						if (bar != null) {
							bar.setMax(max);
						}
						return;
					}
					try {
						final int paddingPx = Math.round(
							20 * activity.getResources().getDisplayMetrics().density
						);
						final LinearLayout container = new LinearLayout(activity);
						container.setOrientation(LinearLayout.VERTICAL);
						container.setPadding(paddingPx, paddingPx, paddingPx, paddingPx);

						final TextView messageView = new TextView(activity);
						messageView.setText(activity.getString(R.string.bundled_books_sync_progress, 0, max));
						container.addView(messageView);

						final ProgressBar progressBar = new ProgressBar(
							activity, null, android.R.attr.progressBarStyleHorizontal
						);
						progressBar.setIndeterminate(false);
						progressBar.setMax(Math.max(1, max));
						progressBar.setProgress(0);
						final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
							LinearLayout.LayoutParams.MATCH_PARENT,
							LinearLayout.LayoutParams.WRAP_CONTENT
						);
						lp.topMargin = paddingPx / 2;
						container.addView(progressBar, lp);

						final AlertDialog dialog = new AlertDialog.Builder(activity)
							.setTitle(activity.getString(R.string.bundled_books_sync_title))
							.setView(container)
							.setCancelable(false)
							.create();
						dialog.show();

						sProgressDialog = new WeakReference<>(dialog);
						sProgressBar = new WeakReference<>(progressBar);
						sProgressMessage = new WeakReference<>(messageView);
					} catch (Throwable t) {
						Log.w(TAG, "Unable to show sync progress dialog", t);
					}
				}
			}
		});
	}

	private static void updateProgressOnMain(final int current, final int max) {
		MAIN_HANDLER.post(new Runnable() {
			@Override
			public void run() {
				synchronized (LOCK) {
					final Activity activity = sActiveActivity.get();
					if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
						return;
					}
					final ProgressBar bar = sProgressBar.get();
					if (bar != null) {
						bar.setProgress(current);
					}
					final TextView messageView = sProgressMessage.get();
					if (messageView != null) {
						messageView.setText(
							activity.getString(R.string.bundled_books_sync_progress, current, max)
						);
					}
				}
			}
		});
	}

	private static void dismissProgressDialogLocked() {
		final AlertDialog dialog = sProgressDialog.get();
		if (dialog != null) {
			try {
				if (dialog.isShowing()) {
					dialog.dismiss();
				}
			} catch (Throwable ignored) {
			}
		}
		sProgressDialog = new WeakReference<>(null);
		sProgressBar = new WeakReference<>(null);
		sProgressMessage = new WeakReference<>(null);
	}

	private static void dismissProgressDialogOnMain() {
		MAIN_HANDLER.post(new Runnable() {
			@Override
			public void run() {
				synchronized (LOCK) {
					dismissProgressDialogLocked();
				}
			}
		});
	}

	private static void finishSyncOnMain() {
		MAIN_HANDLER.post(new Runnable() {
			@Override
			public void run() {
				final List<Runnable> callbacks;
				synchronized (LOCK) {
					sSyncInProgress = false;
					dismissProgressDialogLocked();
					callbacks = new ArrayList<>(sPendingCallbacks);
					sPendingCallbacks.clear();
				}
				for (Runnable callback : callbacks) {
					try {
						callback.run();
					} catch (Throwable t) {
						Log.e(TAG, "Error in post-sync callback", t);
					}
				}
			}
		});
	}

	private static void closeQuietly(java.io.Closeable closeable) {
		if (closeable != null) {
			try {
				closeable.close();
			} catch (IOException ignored) {
			}
		}
	}
}
