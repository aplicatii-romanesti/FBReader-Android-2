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

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.util.Log;

import org.geometerplus.android.fbreader.libraryService.BookCollectionShadow;
import org.geometerplus.fbreader.Paths;
import org.geometerplus.fbreader.book.Book;

/**
 * Zero-permission Storage Access Framework (SAF) and {@code content://} external book importer
 * (ADR-0004, ADR-0006, T17). Streams external URIs off the UI thread into
 * {@code <filesDir>/Books/Imported/} with strict display-name path-traversal sanitization,
 * stream size bounds, and SHA-256 content deduplication to preserve bookmarks across re-imports.
 */
public final class ExternalBookImporter {
	private static final String TAG = "ExternalBookImporter";

	public static final String IMPORTED_SUBDIR = "Imported";
	public static final long MAX_IMPORT_BYTES = 512L * 1024L * 1024L;
	private static final int COPY_BUFFER_SIZE = 32 * 1024;
	private static final int MAX_FILENAME_LENGTH = 160;
	private static final String TEMP_SUFFIX = ".import.tmp";

	public static final String[] SUPPORTED_MIME_TYPES = new String[] {
		"application/epub+zip",
		"application/x-fictionbook+xml",
		"application/fb2+zip",
		"application/x-mobipocket-ebook",
		"application/rtf",
		"text/rtf",
		"text/plain",
		"text/html"
	};

	private static final Set<String> SUPPORTED_EXTENSIONS = Collections.unmodifiableSet(
		new HashSet<String>(Arrays.asList(
			".epub", ".fb2", ".fb2.zip", ".mobi", ".prc", ".azw", ".azw3",
			".rtf", ".txt", ".html", ".htm", ".xhtml", ".oeb", ".zip"
		))
	);

	private static final ExecutorService IO_EXECUTOR = Executors.newSingleThreadExecutor();
	private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

	private ExternalBookImporter() {
	}

	public static final class ImportResult {
		public final File file;
		public final String sha256Hex;
		public final boolean deduplicated;

		public ImportResult(File file, String sha256Hex, boolean deduplicated) {
			this.file = file;
			this.sha256Hex = sha256Hex;
			this.deduplicated = deduplicated;
		}
	}

	public interface Callback {
		void onImported(Book book, ImportResult result);
		void onError(Exception error);
	}

	/**
	 * Builds a zero-permission {@link Intent#ACTION_OPEN_DOCUMENT} picker intent for supported eBook formats.
	 */
	public static Intent createOpenDocumentIntent() {
		final Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
		intent.addCategory(Intent.CATEGORY_OPENABLE);
		intent.setType("*/*");
		intent.putExtra(Intent.EXTRA_MIME_TYPES, SUPPORTED_MIME_TYPES);
		return intent;
	}

	/**
	 * Returns (and creates if needed) the canonical {@code <filesDir>/Books/Imported} directory.
	 */
	public static File getImportedDirectory(Context context) throws IOException {
		Paths.init(context);
		final String booksDirPath = Paths.internalBooksDirectory();
		if (booksDirPath == null || booksDirPath.isEmpty()) {
			throw new IOException("Internal books directory is not initialized");
		}
		final File importedDir = new File(booksDirPath, IMPORTED_SUBDIR).getCanonicalFile();
		if (!importedDir.exists() && !importedDir.mkdirs()) {
			throw new IOException("Unable to create imported books directory: " + importedDir);
		}
		if (!importedDir.isDirectory()) {
			throw new IOException("Imported books path is not a directory: " + importedDir);
		}
		return importedDir;
	}

	/**
	 * Sanitizes an untrusted ContentProvider {@link OpenableColumns#DISPLAY_NAME} against
	 * path traversal ({@code ..}, {@code /}, {@code \}, NUL/control bytes) and guarantees
	 * a supported eBook extension.
	 */
	public static String sanitizeDisplayName(String rawName, String mimeType) {
		String name = rawName == null ? "" : rawName;
		// Strip NUL bytes and ASCII control characters
		final StringBuilder cleaned = new StringBuilder(name.length());
		for (int i = 0; i < name.length(); i++) {
			final char c = name.charAt(i);
			if (c >= 0x20 && c != 0x7F) {
				cleaned.append(c);
			}
		}
		name = cleaned.toString().trim();

		// Take only the terminal path segment across both POSIX and Windows separators
		final int lastSlash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
		if (lastSlash >= 0) {
			name = name.substring(lastSlash + 1);
		}

		// Defang any traversal or illegal filename characters
		name = name.replace("..", "_");
		name = name.replaceAll("[/\\\\:*?\"<>|]", "_").trim();
		while (name.startsWith(".")) {
			name = name.substring(1).trim();
		}

		final String inferredExt = extensionForMimeType(mimeType);
		if (name.isEmpty() || "_".equals(name)) {
			name = "imported_book" + inferredExt;
		} else if (!hasSupportedExtension(name)) {
			name = name + inferredExt;
		}

		if (name.length() > MAX_FILENAME_LENGTH) {
			final String ext = extractSupportedExtension(name);
			final int maxBase = Math.max(16, MAX_FILENAME_LENGTH - ext.length());
			name = name.substring(0, Math.min(name.length() - ext.length(), maxBase)) + ext;
		}
		return name;
	}

	private static boolean hasSupportedExtension(String fileName) {
		return !extractSupportedExtension(fileName).isEmpty();
	}

	private static String extractSupportedExtension(String fileName) {
		final String lower = fileName.toLowerCase(Locale.ROOT);
		if (lower.endsWith(".fb2.zip")) {
			return ".fb2.zip";
		}
		final int dot = lower.lastIndexOf('.');
		if (dot <= 0) {
			return "";
		}
		final String ext = lower.substring(dot);
		return SUPPORTED_EXTENSIONS.contains(ext) ? ext : "";
	}

	private static String extensionForMimeType(String mimeType) {
		if (mimeType == null) {
			return ".epub";
		}
		final String lower = mimeType.toLowerCase(Locale.ROOT);
		if (lower.contains("epub")) {
			return ".epub";
		}
		if (lower.contains("fb2+zip")) {
			return ".fb2.zip";
		}
		if (lower.contains("fictionbook") || lower.contains("fb2")) {
			return ".fb2";
		}
		if (lower.contains("mobipocket") || lower.contains("mobi")) {
			return ".mobi";
		}
		if (lower.contains("rtf")) {
			return ".rtf";
		}
		if (lower.contains("html")) {
			return ".html";
		}
		if (lower.contains("text/plain")) {
			return ".txt";
		}
		return ".epub";
	}

	/**
	 * Synchronously streams {@code uri} into {@code <filesDir>/Books/Imported/}, enforcing
	 * canonical containment, size bounds, and SHA-256 deduplication. Call only off the UI thread.
	 */
	public static ImportResult importFromUriSync(Context context, Uri uri) throws IOException {
		if (context == null || uri == null) {
			throw new IOException("Context and URI must be non-null");
		}
		final Context appContext = context.getApplicationContext();
		final ContentResolver resolver = appContext.getContentResolver();
		final File importedDir = getImportedDirectory(appContext);
		final String canonicalRootPrefix = importedDir.getCanonicalPath() + File.separator;

		String displayName = null;
		long reportedSize = -1L;
		try (Cursor cursor = resolver.query(
			uri,
			new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE },
			null,
			null,
			null
		)) {
			if (cursor != null && cursor.moveToFirst()) {
				final int nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
				if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
					displayName = cursor.getString(nameIdx);
				}
				final int sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE);
				if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
					reportedSize = cursor.getLong(sizeIdx);
				}
			}
		} catch (RuntimeException e) {
			Log.w(TAG, "Unable to query OpenableColumns for " + uri, e);
		}

		if (reportedSize > MAX_IMPORT_BYTES) {
			throw new IOException("Book exceeds maximum allowed import size (" + reportedSize + " bytes)");
		}
		final long usableSpace = importedDir.getUsableSpace();
		if (reportedSize > 0 && usableSpace > 0 && reportedSize > usableSpace) {
			throw new IOException("Insufficient internal storage space to import book");
		}

		if (displayName == null || displayName.trim().isEmpty()) {
			displayName = uri.getLastPathSegment();
		}
		final String mimeType = resolver.getType(uri);
		final String safeFileName = sanitizeDisplayName(displayName, mimeType);

		final File tmpFile = new File(importedDir, ".tmp-" + UUID.randomUUID() + TEMP_SUFFIX).getCanonicalFile();
		if (!tmpFile.getPath().startsWith(canonicalRootPrefix)) {
			throw new IOException("Temporary file escaped imported directory");
		}

		long totalBytes = 0L;
		final String sha256Hex;
		boolean movedOrDeleted = false;
		try {
			final MessageDigest digest = newSha256();
			final InputStream input = resolver.openInputStream(uri);
			if (input == null) {
				throw new IOException("Unable to open input stream for URI: " + uri);
			}
			try (InputStream in = input; FileOutputStream out = new FileOutputStream(tmpFile)) {
				final byte[] buffer = new byte[COPY_BUFFER_SIZE];
				int read;
				while ((read = in.read(buffer)) != -1) {
					totalBytes += read;
					if (totalBytes > MAX_IMPORT_BYTES) {
						throw new IOException("Stream exceeded maximum allowed import size");
					}
					digest.update(buffer, 0, read);
					out.write(buffer, 0, read);
				}
				out.flush();
			}
			if (totalBytes == 0L) {
				throw new IOException("Imported file is empty");
			}
			sha256Hex = toHex(digest.digest());

			// Check for an existing byte-identical book in Books/Imported/ to reuse bookmarks & storage
			final File existingMatch = findMatchingImportedFile(importedDir, totalBytes, sha256Hex);
			if (existingMatch != null) {
				//noinspection ResultOfMethodCallIgnored
				tmpFile.delete();
				movedOrDeleted = true;
				return new ImportResult(existingMatch.getCanonicalFile(), sha256Hex, true);
			}

			final File targetFile = resolveUniqueTargetFile(importedDir, safeFileName, canonicalRootPrefix);
			if (!tmpFile.renameTo(targetFile)) {
				throw new IOException("Failed to atomically move imported file to " + targetFile);
			}
			movedOrDeleted = true;
			return new ImportResult(targetFile.getCanonicalFile(), sha256Hex, false);
		} finally {
			if (!movedOrDeleted && tmpFile.exists()) {
				//noinspection ResultOfMethodCallIgnored
				tmpFile.delete();
			}
		}
	}

	/**
	 * Imports {@code uri} on a background thread, registers the book with {@code collection},
	 * and delivers the result on the main thread.
	 */
	public static void importAsync(
		final Context context,
		final Uri uri,
		final BookCollectionShadow collection,
		final Callback callback
	) {
		final Context appContext = context.getApplicationContext();
		IO_EXECUTOR.execute(new Runnable() {
			@Override
			public void run() {
				try {
					final ImportResult result = importFromUriSync(appContext, uri);
					MAIN_HANDLER.post(new Runnable() {
						@Override
						public void run() {
							if (collection == null) {
								if (callback != null) {
									callback.onImported(null, result);
								}
								return;
							}
							collection.bindToService(appContext, new Runnable() {
								@Override
								public void run() {
									final Book book = collection.getBookByFile(result.file.getAbsolutePath());
									if (book != null) {
										collection.saveBook(book);
									}
									if (callback != null) {
										callback.onImported(book, result);
									}
								}
							});
						}
					});
				} catch (final Exception e) {
					Log.w(TAG, "Failed to import external book URI: " + uri, e);
					MAIN_HANDLER.post(new Runnable() {
						@Override
						public void run() {
							if (callback != null) {
								callback.onError(e);
							}
						}
					});
				}
			}
		});
	}

	private static File resolveUniqueTargetFile(File importedDir, String safeFileName, String canonicalRootPrefix)
		throws IOException {
		File candidate = new File(importedDir, safeFileName).getCanonicalFile();
		if (!candidate.getPath().startsWith(canonicalRootPrefix)) {
			throw new IOException("Target path escaped imported books directory: " + safeFileName);
		}
		if (!candidate.exists()) {
			return candidate;
		}
		final String ext = extractSupportedExtension(safeFileName);
		final String stem = ext.isEmpty()
			? safeFileName
			: safeFileName.substring(0, safeFileName.length() - ext.length());
		for (int suffix = 2; suffix <= 9999; suffix++) {
			final String numbered = stem + "_" + suffix + ext;
			candidate = new File(importedDir, numbered).getCanonicalFile();
			if (!candidate.getPath().startsWith(canonicalRootPrefix)) {
				throw new IOException("Target path escaped imported books directory: " + numbered);
			}
			if (!candidate.exists()) {
				return candidate;
			}
		}
		throw new IOException("Too many imported files with name: " + safeFileName);
	}

	private static File findMatchingImportedFile(File importedDir, long expectedSize, String expectedSha256Hex) {
		final File[] files = importedDir.listFiles();
		if (files == null) {
			return null;
		}
		Arrays.sort(files);
		for (File f : files) {
			if (!f.isFile() || f.getName().endsWith(TEMP_SUFFIX)) {
				continue;
			}
			if (f.length() != expectedSize) {
				continue;
			}
			try {
				if (expectedSha256Hex.equals(computeSha256Hex(f))) {
					return f;
				}
			} catch (IOException ignored) {
			}
		}
		return null;
	}

	private static String computeSha256Hex(File file) throws IOException {
		final MessageDigest digest = newSha256();
		try (FileInputStream in = new FileInputStream(file)) {
			final byte[] buffer = new byte[COPY_BUFFER_SIZE];
			int read;
			while ((read = in.read(buffer)) != -1) {
				digest.update(buffer, 0, read);
			}
		}
		return toHex(digest.digest());
	}

	private static MessageDigest newSha256() throws IOException {
		try {
			return MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IOException("SHA-256 algorithm unavailable", e);
		}
	}

	private static String toHex(byte[] bytes) {
		final char[] hexChars = "0123456789abcdef".toCharArray();
		final char[] out = new char[bytes.length * 2];
		for (int i = 0; i < bytes.length; i++) {
			final int v = bytes[i] & 0xFF;
			out[i * 2] = hexChars[v >>> 4];
			out[i * 2 + 1] = hexChars[v & 0x0F];
		}
		return new String(out);
	}
}
