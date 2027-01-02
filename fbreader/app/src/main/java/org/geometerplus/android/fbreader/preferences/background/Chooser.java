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

package org.geometerplus.android.fbreader.preferences.background;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import yuku.ambilwarna.AmbilWarnaDialog;

import org.geometerplus.zlibrary.core.resources.ZLResource;
import org.geometerplus.zlibrary.ui.android.R;

import org.geometerplus.android.util.UIMessageUtil;

public class Chooser extends AppCompatActivity {
	public static final int REQUEST_PREDEFINED = 1;
	public static final int REQUEST_OPEN_DOCUMENT = 2;
	private static final int COPY_BUFFER_SIZE = 16384;
	private static final long MAX_WALLPAPER_BYTES = 20L * 1024L * 1024L;

	private final ZLResource myResource = ZLResource.resource("Preferences").getResource("colors").getResource("background");

	public static Intent createWallpaperPickerIntent() {
		final Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
		intent.addCategory(Intent.CATEGORY_OPENABLE);
		intent.setType("image/*");
		return intent;
	}

	/**
	 * Imports a user-selected image URI via SAF into app-private {@code <filesDir>/Wallpapers/}.
	 */
	public static File importWallpaper(Context context, Uri uri) throws IOException {
		if (context == null || uri == null) {
			return null;
		}
		final ContentResolver resolver = context.getContentResolver();
		final File wallpapersDir = new File(context.getFilesDir(), "Wallpapers");
		if (!wallpapersDir.exists() && !wallpapersDir.mkdirs()) {
			throw new IOException("Cannot create wallpapers directory: " + wallpapersDir);
		}

		final String fileName = sanitizeWallpaperFileName(queryDisplayName(resolver, uri), resolver.getType(uri));
		final File outFile = new File(wallpapersDir, fileName);
		final File tempFile = new File(wallpapersDir, fileName + ".tmp");

		long totalBytes = 0L;
		try (InputStream in = resolver.openInputStream(uri)) {
			if (in == null) {
				return null;
			}
			try (OutputStream out = new FileOutputStream(tempFile)) {
				final byte[] buffer = new byte[COPY_BUFFER_SIZE];
				int read;
				while ((read = in.read(buffer)) != -1) {
					totalBytes += read;
					if (totalBytes > MAX_WALLPAPER_BYTES) {
						throw new IOException("Wallpaper image exceeds maximum allowed size");
					}
					out.write(buffer, 0, read);
				}
				out.flush();
			}
		} catch (IOException | RuntimeException e) {
			//noinspection ResultOfMethodCallIgnored
			tempFile.delete();
			if (e instanceof IOException) {
				throw (IOException)e;
			}
			throw new IOException("Failed to import wallpaper", e);
		}

		if (totalBytes == 0L) {
			//noinspection ResultOfMethodCallIgnored
			tempFile.delete();
			return null;
		}
		if (outFile.exists()) {
			//noinspection ResultOfMethodCallIgnored
			outFile.delete();
		}
		if (!tempFile.renameTo(outFile)) {
			//noinspection ResultOfMethodCallIgnored
			tempFile.delete();
			throw new IOException("Failed to finalize imported wallpaper: " + outFile);
		}
		return outFile;
	}

	private static String queryDisplayName(ContentResolver resolver, Uri uri) {
		try (Cursor cursor = resolver.query(uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null)) {
			if (cursor != null && cursor.moveToFirst()) {
				final int col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
				if (col >= 0) {
					return cursor.getString(col);
				}
			}
		} catch (Exception ignored) {
		}
		return uri.getLastPathSegment();
	}

	private static String sanitizeWallpaperFileName(String rawName, String mimeType) {
		String base = rawName != null ? new File(rawName).getName() : "";
		base = base.replaceAll("[^A-Za-z0-9._-]", "_");
		while (base.startsWith(".")) {
			base = base.substring(1);
		}
		if (base.isEmpty()) {
			base = "wallpaper_" + System.currentTimeMillis();
		}
		final String lower = base.toLowerCase(Locale.ROOT);
		if (!lower.endsWith(".png") && !lower.endsWith(".jpg") && !lower.endsWith(".jpeg") && !lower.endsWith(".webp")) {
			if ("image/jpeg".equalsIgnoreCase(mimeType)) {
				base = base + ".jpg";
			} else if ("image/webp".equalsIgnoreCase(mimeType)) {
				base = base + ".webp";
			} else {
				base = base + ".png";
			}
		}
		return base;
	}

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setTitle(myResource.getValue());

		final RecyclerView recyclerView = new RecyclerView(this);
		recyclerView.setId(android.R.id.list);
		recyclerView.setLayoutManager(new LinearLayoutManager(this));
		recyclerView.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
		setContentView(recyclerView);

		final ZLResource chooserResource = myResource.getResource("chooser");
		final List<String> items = Arrays.asList(
			chooserResource.getResource("solidColor").getValue(),
			chooserResource.getResource("predefined").getValue(),
			chooserResource.getResource("selectFile").getValue()
		);
		recyclerView.setAdapter(new ChooserAdapter(items));
	}

	private final AmbilWarnaDialog.OnAmbilWarnaListener myColorChooserListener =
		new AmbilWarnaDialog.OnAmbilWarnaListener() {
			@Override
			public void onOk(AmbilWarnaDialog dialog, int color) {
				final Intent result = new Intent()
					.putExtra(BackgroundPreference.VALUE_KEY, "")
					.putExtra(BackgroundPreference.COLOR_KEY, color);
				setResult(RESULT_OK, result);
				finish();
			}

			@Override
			public void onCancel(AmbilWarnaDialog dialog) {
			}
		};

	private void handleOptionClick(int position) {
		switch (position) {
			case 0:
			{
				final ZLResource buttonResource =
					ZLResource.resource("dialog").getResource("button");
				new AmbilWarnaDialog(
					this,
					getIntent().getIntExtra(BackgroundPreference.COLOR_KEY, 0),
					myColorChooserListener,
					buttonResource.getResource("ok").getValue(),
					buttonResource.getResource("cancel").getValue()
				).show();
				break;
			}
			case 1:
				startActivityForResult(new Intent(this, PredefinedImages.class), REQUEST_PREDEFINED);
				break;
			case 2:
				try {
					startActivityForResult(createWallpaperPickerIntent(), REQUEST_OPEN_DOCUMENT);
				} catch (ActivityNotFoundException e) {
					UIMessageUtil.showErrorMessage(this, "cannotOpenBook");
				}
				break;
		}
	}

	@Override
	protected void onActivityResult(int requestCode, int resultCode, Intent data) {
		super.onActivityResult(requestCode, resultCode, data);
		if (resultCode == RESULT_OK && data != null) {
			switch (requestCode) {
				case REQUEST_PREDEFINED:
					setResult(RESULT_OK, data);
					finish();
					break;
				case REQUEST_OPEN_DOCUMENT:
					final Uri uri = data.getData();
					if (uri != null) {
						try {
							final File imported = importWallpaper(this, uri);
							if (imported != null) {
								setResult(RESULT_OK, new Intent().putExtra(
									BackgroundPreference.VALUE_KEY, imported.getAbsolutePath()
								));
								finish();
							}
						} catch (IOException e) {
							UIMessageUtil.showMessageText(this, e.getMessage());
						}
					}
					break;
			}
		}
	}

	private class ChooserAdapter extends RecyclerView.Adapter<ChooserAdapter.ViewHolder> {
		private final List<String> myItems;

		class ViewHolder extends RecyclerView.ViewHolder {
			final TextView titleView;

			ViewHolder(@NonNull View itemView) {
				super(itemView);
				titleView = (TextView)itemView.findViewById(R.id.background_chooser_item_title);
			}
		}

		ChooserAdapter(List<String> items) {
			myItems = items;
		}

		@Override
		public int getItemCount() {
			return myItems.size();
		}

		@NonNull
		@Override
		public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
			final View view = LayoutInflater.from(parent.getContext())
				.inflate(R.layout.background_chooser_item, parent, false);
			return new ViewHolder(view);
		}

		@Override
		public void onBindViewHolder(@NonNull final ViewHolder holder, int position) {
			holder.titleView.setText(myItems.get(position));
			holder.itemView.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					final int pos = holder.getBindingAdapterPosition();
					if (pos != RecyclerView.NO_POSITION) {
						handleOptionClick(pos);
					}
				}
			});
		}
	}
}
