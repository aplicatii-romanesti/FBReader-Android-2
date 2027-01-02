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

package org.geometerplus.fbreader;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import android.content.Context;
import android.content.res.Resources;

import org.fbreader.common.R;

/**
 * Declarative brand and feature configuration loaded from {@code res/values/brand_config.xml}
 * (ADR-0006, T14, T22). Uses compile-time {@code R} references so R8 resource shrinking preserves
 * all brand resources cleanly and overrides from {@code :app} / {@code -Pbrand} apply automatically.
 */
public final class BrandConfig {
	public static final class Values {
		public final String firstBundledBookPath;
		public final String forcedLocale;
		public final String crashReportEmail;
		public final String aboutWebsiteUrl;
		public final String defaultFingerScrolling;
		public final double defaultFontScale;
		public final int defaultScreenBrightness;
		public final boolean enableImmersiveSticky;
		public final boolean enableClutterFreeMenu;
		public final boolean enableNetworkLibrary;
		public final boolean enableTips;
		public final boolean enableExternalFileIntents;
		public final boolean libraryFileTreeFirst;
		public final boolean openBookDirectlyFromLibrary;

		public Values(
			String firstBundledBookPath,
			String forcedLocale,
			String crashReportEmail,
			String aboutWebsiteUrl,
			String defaultFingerScrolling,
			double defaultFontScale,
			int defaultScreenBrightness,
			boolean enableImmersiveSticky,
			boolean enableClutterFreeMenu,
			boolean enableNetworkLibrary,
			boolean enableTips,
			boolean enableExternalFileIntents
		) {
			this(
				firstBundledBookPath,
				forcedLocale,
				crashReportEmail,
				aboutWebsiteUrl,
				defaultFingerScrolling,
				defaultFontScale,
				defaultScreenBrightness,
				enableImmersiveSticky,
				enableClutterFreeMenu,
				enableNetworkLibrary,
				enableTips,
				enableExternalFileIntents,
				false,
				true
			);
		}

		public Values(
			String firstBundledBookPath,
			String forcedLocale,
			String crashReportEmail,
			String aboutWebsiteUrl,
			String defaultFingerScrolling,
			double defaultFontScale,
			int defaultScreenBrightness,
			boolean enableImmersiveSticky,
			boolean enableClutterFreeMenu,
			boolean enableNetworkLibrary,
			boolean enableTips,
			boolean enableExternalFileIntents,
			boolean libraryFileTreeFirst,
			boolean openBookDirectlyFromLibrary
		) {
			this.firstBundledBookPath = firstBundledBookPath != null ? firstBundledBookPath.trim() : "";
			this.forcedLocale = forcedLocale != null ? forcedLocale.trim() : "";
			this.crashReportEmail = crashReportEmail != null ? crashReportEmail.trim() : "";
			this.aboutWebsiteUrl = aboutWebsiteUrl != null ? aboutWebsiteUrl.trim() : "";
			this.defaultFingerScrolling =
				(defaultFingerScrolling != null && !defaultFingerScrolling.trim().isEmpty())
					? defaultFingerScrolling.trim()
					: "byTapAndFlick";
			this.defaultFontScale = defaultFontScale > 0.0 ? defaultFontScale : 1.0;
			this.defaultScreenBrightness = Math.max(0, Math.min(100, defaultScreenBrightness));
			this.enableImmersiveSticky = enableImmersiveSticky;
			this.enableClutterFreeMenu = enableClutterFreeMenu;
			this.enableNetworkLibrary = enableNetworkLibrary;
			this.enableTips = enableTips;
			this.enableExternalFileIntents = enableExternalFileIntents;
			this.libraryFileTreeFirst = libraryFileTreeFirst;
			this.openBookDirectlyFromLibrary = openBookDirectlyFromLibrary;
		}
	}

	private static final Values DEFAULTS = new Values(
		"",
		"",
		"contact@fbreader.org",
		"https://fbreader.org/",
		"byTapAndFlick",
		1.0,
		0,
		false,
		false,
		false,
		false,
		true,
		false,
		true
	);

	private static volatile Values ourValues = DEFAULTS;
	private static final AtomicInteger ourVersion = new AtomicInteger(0);

	private BrandConfig() {
	}

	public static void init(Context context) {
		if (context == null) {
			return;
		}
		final Resources res = context.getResources();
		if (res == null) {
			return;
		}

		final String firstBundledBookPath = readString(res, R.string.first_bundled_book_path, DEFAULTS.firstBundledBookPath);
		final String forcedLocale = readString(res, R.string.forced_locale, DEFAULTS.forcedLocale);
		final String crashReportEmail = readString(res, R.string.crash_report_email, DEFAULTS.crashReportEmail);
		final String aboutWebsiteUrl = readString(res, R.string.about_website_url, DEFAULTS.aboutWebsiteUrl);
		final String defaultFingerScrolling = readString(res, R.string.default_finger_scrolling, DEFAULTS.defaultFingerScrolling);
		final double fontScale = parseFontScale(
			readString(res, R.string.default_font_scale, Double.toString(DEFAULTS.defaultFontScale))
		);
		final int brightness = readInteger(res, R.integer.default_screen_brightness, DEFAULTS.defaultScreenBrightness);
		final boolean immersiveSticky = readBool(res, R.bool.enable_immersive_sticky, DEFAULTS.enableImmersiveSticky);
		final boolean clutterFreeMenu = readBool(res, R.bool.enable_clutter_free_menu, DEFAULTS.enableClutterFreeMenu);
		final boolean networkLibrary = readBool(res, R.bool.enable_network_library, DEFAULTS.enableNetworkLibrary);
		final boolean tips = readBool(res, R.bool.enable_tips, DEFAULTS.enableTips);
		final boolean externalFileIntents = readBool(res, R.bool.enable_external_file_intents, DEFAULTS.enableExternalFileIntents);
		final boolean libraryFileTreeFirst = readBool(res, R.bool.library_file_tree_first, DEFAULTS.libraryFileTreeFirst);
		final boolean openBookDirectly = readBool(res, R.bool.open_book_directly_from_library, DEFAULTS.openBookDirectlyFromLibrary);

		ourValues = new Values(
			firstBundledBookPath,
			forcedLocale,
			crashReportEmail,
			aboutWebsiteUrl,
			defaultFingerScrolling,
			fontScale,
			brightness,
			immersiveSticky,
			clutterFreeMenu,
			networkLibrary,
			tips,
			externalFileIntents,
			libraryFileTreeFirst,
			openBookDirectly
		);
		ourVersion.incrementAndGet();
	}

	private static double parseFontScale(String raw) {
		try {
			final double parsed = Double.parseDouble(raw.trim());
			if (parsed > 0.0 && Double.isFinite(parsed)) {
				return parsed;
			}
		} catch (NumberFormatException ignored) {
		}
		return DEFAULTS.defaultFontScale;
	}

	public static void setValuesForTesting(Values values) {
		ourValues = values != null ? values : DEFAULTS;
		ourVersion.incrementAndGet();
	}

	public static void resetForTesting() {
		ourValues = DEFAULTS;
		ourVersion.incrementAndGet();
	}

	public static int version() {
		return ourVersion.get();
	}

	public static Values values() {
		return ourValues;
	}

	public static String firstBundledBookPath() {
		return ourValues.firstBundledBookPath;
	}

	public static String forcedLocale() {
		return ourValues.forcedLocale;
	}

	public static Locale parseForcedLocale() {
		final String code = ourValues.forcedLocale;
		if (code == null || code.isEmpty()) {
			return null;
		}
		final int sep = code.indexOf('_') != -1 ? code.indexOf('_') : code.indexOf('-');
		try {
			final Locale.Builder builder = new Locale.Builder();
			if (sep == -1) {
				return builder.setLanguage(code).build();
			}
			final String language = code.substring(0, sep);
			final String region = code.substring(sep + 1);
			builder.setLanguage(language);
			if (!region.isEmpty()) {
				builder.setRegion(region);
			}
			return builder.build();
		} catch (RuntimeException ignored) {
			return null;
		}
	}

	public static String crashReportEmail() {
		return ourValues.crashReportEmail;
	}

	public static String aboutWebsiteUrl() {
		return ourValues.aboutWebsiteUrl;
	}

	public static String defaultFingerScrolling() {
		return ourValues.defaultFingerScrolling;
	}

	public static double defaultFontScale() {
		return ourValues.defaultFontScale;
	}

	public static int defaultScreenBrightness() {
		return ourValues.defaultScreenBrightness;
	}

	public static boolean enableImmersiveSticky() {
		return ourValues.enableImmersiveSticky;
	}

	public static boolean enableClutterFreeMenu() {
		return ourValues.enableClutterFreeMenu;
	}

	public static boolean enableNetworkLibrary() {
		return ourValues.enableNetworkLibrary;
	}

	public static boolean enableTips() {
		return ourValues.enableTips;
	}

	public static boolean enableExternalFileIntents() {
		return ourValues.enableExternalFileIntents;
	}

	public static boolean libraryFileTreeFirst() {
		return ourValues.libraryFileTreeFirst;
	}

	public static boolean openBookDirectlyFromLibrary() {
		return ourValues.openBookDirectlyFromLibrary;
	}

	private static String readString(Resources res, int id, String fallback) {
		try {
			return res.getString(id);
		} catch (Resources.NotFoundException e) {
			return fallback;
		}
	}

	private static int readInteger(Resources res, int id, int fallback) {
		try {
			return res.getInteger(id);
		} catch (Resources.NotFoundException e) {
			return fallback;
		}
	}

	private static boolean readBool(Resources res, int id, boolean fallback) {
		try {
			return res.getBoolean(id);
		} catch (Resources.NotFoundException e) {
			return fallback;
		}
	}
}
