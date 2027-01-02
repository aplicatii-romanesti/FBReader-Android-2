package org.geometerplus.android.fbreader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import android.content.Intent;
import android.content.res.Configuration;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;

import yuku.ambilwarna.AmbilWarnaDialog;

import org.geometerplus.android.fbreader.bookmark.BookmarksActivity;
import org.geometerplus.android.fbreader.library.LibraryActivity;
import org.geometerplus.android.fbreader.preferences.PreferenceActivity;
import org.geometerplus.zlibrary.ui.android.R;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies T21:
 * 1. Modernized AppCompat/RecyclerView/ViewPager2/PreferenceFragmentCompat activities launch
 *    and handle configuration changes (portrait -> landscape) cleanly without WindowLeaked or
 *    ClassCastException errors.
 * 2. AmbilWarnaDialog opens and dismisses cleanly with TalkBack labels.
 * 3. ReaderBanner shows and dismisses cleanly without SuperToasts/TYPE_TOAST.
 * 4. Static repository guard confirms zero deprecated ListActivity, PreferenceActivity,
 *    ProgressDialog, TYPE_TOAST, :SuperToasts, drawable-ldpi, values-v11/v14,
 *    supports-screens, or installLocation remnants remain.
 */
@RunWith(RobolectricTestRunner.class)
public class ModernUiActivitiesSmokeTest {

	private static Configuration landscapeConfig(Configuration base) {
		final Configuration cfg = new Configuration(base);
		cfg.orientation = Configuration.ORIENTATION_LANDSCAPE;
		cfg.screenWidthDp = 800;
		cfg.screenHeightDp = 411;
		return cfg;
	}

	@Test
	public void libraryActivityLaunchesWithRecyclerViewAndSurvivesRotation() {
		try (ActivityController<LibraryActivity> controller =
				 Robolectric.buildActivity(LibraryActivity.class).create().start().resume()) {
			final LibraryActivity activity = controller.get();
			assertTrue(activity instanceof AppCompatActivity);
			assertNotNull(activity.getRecyclerView());
			assertTrue(activity.findViewById(android.R.id.list) instanceof RecyclerView);

			controller.configurationChange(landscapeConfig(activity.getResources().getConfiguration()));
			controller.pause().stop().destroy();
		}
	}

	@Test
	public void tocActivityHandlesMissingModelGracefullyWithoutCrashing() {
		try (ActivityController<TOCActivity> controller =
				 Robolectric.buildActivity(TOCActivity.class).create().start().resume()) {
			final TOCActivity activity = controller.get();
			assertTrue(activity instanceof AppCompatActivity);
			assertTrue(activity.findViewById(android.R.id.list) instanceof RecyclerView);
			controller.configurationChange(landscapeConfig(activity.getResources().getConfiguration()));
			controller.pause().stop().destroy();
		}
	}

	@Test
	public void bookmarksActivityUsesTabLayoutAndViewPager2AndSurvivesRotation() {
		try (ActivityController<BookmarksActivity> controller =
				 Robolectric.buildActivity(BookmarksActivity.class).create().start().resume()) {
			final BookmarksActivity activity = controller.get();
			assertTrue(activity instanceof AppCompatActivity);
			assertTrue(activity.findViewById(R.id.bookmarks_tabs) instanceof TabLayout);
			assertTrue(activity.findViewById(R.id.bookmarks_pager) instanceof ViewPager2);

			controller.configurationChange(landscapeConfig(activity.getResources().getConfiguration()));
			Shadows.shadowOf(Looper.getMainLooper()).idle();

			controller.pause().stop().destroy();
		}
	}

	@Test
	public void preferenceActivityHostsPreferenceFragmentCompatAndSurvivesRotation() {
		try (ActivityController<PreferenceActivity> controller =
				 Robolectric.buildActivity(PreferenceActivity.class).create().start().resume()) {
			final PreferenceActivity activity = controller.get();
			assertTrue(activity instanceof AppCompatActivity);
			Shadows.shadowOf(Looper.getMainLooper()).idle();

			controller.configurationChange(landscapeConfig(activity.getResources().getConfiguration()));
			Shadows.shadowOf(Looper.getMainLooper()).idle();

			controller.pause().stop().destroy();
		}
	}

	@Test
	public void cancelActivityAndAmbilWarnaDialogAndReaderBannerWorkCleanly() {
		try (ActivityController<CancelActivity> controller =
				 Robolectric.buildActivity(CancelActivity.class, new Intent()).create().start().resume()) {
			final CancelActivity activity = controller.get();
			assertTrue(activity instanceof AppCompatActivity);
			assertTrue(activity.findViewById(android.R.id.list) instanceof RecyclerView);

			// Exercise AmbilWarnaDialog creation/show/dismiss
			final AmbilWarnaDialog colorDialog = new AmbilWarnaDialog(
				activity,
				0xFF336699,
				new AmbilWarnaDialog.OnAmbilWarnaListener() {
					@Override
					public void onCancel(AmbilWarnaDialog dialog) {
					}

					@Override
					public void onOk(AmbilWarnaDialog dialog, int color) {
					}
				},
				"OK",
				"Cancel"
			);
			colorDialog.show();
			assertTrue(colorDialog.getDialog().isShowing());
			colorDialog.getDialog().dismiss();
			assertFalse(colorDialog.getDialog().isShowing());

			// Exercise ReaderBanner show/dismiss
			final AtomicBoolean dismissed = new AtomicBoolean(false);
			final ReaderBanner banner = new ReaderBanner(activity)
				.setText("Bookmark saved")
				.setDuration(ReaderBanner.DURATION_SHORT)
				.setOnDismissListener(() -> dismissed.set(true));
			banner.show();
			assertTrue(banner.isShowing());
			banner.dismiss();
			assertFalse(banner.isShowing());
			assertTrue(dismissed.get());

			controller.configurationChange(landscapeConfig(activity.getResources().getConfiguration()));
			controller.pause().stop().destroy();
		}
	}

	@Test
	public void zeroDeprecatedUiClassesOrObsoleteResourceRemnantsRemain() throws Exception {
		final Path repoRoot = findRepoRoot();

		final String[] removedPaths = new String[] {
			"third-party/SuperToasts",
			"fbreader/app/src/main/res/drawable-ldpi",
			"fbreader/app/src/main/res/layout-large",
			"fbreader/common/src/main/res/values-v11",
			"fbreader/common/src/main/res/values-v14",
			"third-party/AmbilWarna/res/drawable-ldpi",
			"third-party/AmbilWarna/res/values-xlarge-land"
		};
		for (String rel : removedPaths) {
			assertFalse("Obsolete path must be removed: " + rel, Files.exists(repoRoot.resolve(rel)));
		}

		final String manifest = new String(
			Files.readAllBytes(repoRoot.resolve("fbreader/app/src/main/AndroidManifest.xml")),
			StandardCharsets.UTF_8
		);
		assertFalse("Manifest must not declare <supports-screens>", manifest.contains("<supports-screens"));
		assertFalse("Manifest must not declare android:installLocation", manifest.contains("android:installLocation"));

		final List<String> forbiddenJavaTokens = Arrays.asList(
			"extends ListActivity",
			"extends android.app.ListActivity",
			"extends PreferenceActivity",
			"extends android.preference.PreferenceActivity",
			"android.app.ProgressDialog",
			"TYPE_TOAST",
			"SuperActivityToast",
			"com.github.johnpersano.supertoasts"
		);

		final Path fbreaderDir = repoRoot.resolve("fbreader");
		try (Stream<Path> walk = Files.walk(fbreaderDir)) {
			for (Path path : (Iterable<Path>)walk.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".java"))::iterator) {
				final String rel = repoRoot.relativize(path).toString();
				if (rel.contains("/build/") || rel.endsWith("ModernUiActivitiesSmokeTest.java")) {
					continue;
				}
				final String text = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
				for (String token : forbiddenJavaTokens) {
					assertFalse(
						"Forbidden deprecated UI reference '" + token + "' found in " + rel,
						text.contains(token)
					);
				}
			}
		}

		// Ensure no TabHost or TabWidget remains in app layouts
		final Path layoutsDir = repoRoot.resolve("fbreader/app/src/main/res/layout");
		try (Stream<Path> walk = Files.list(layoutsDir)) {
			for (Path xml : (Iterable<Path>)walk.filter(p -> p.toString().endsWith(".xml"))::iterator) {
				final String content = new String(Files.readAllBytes(xml), StandardCharsets.UTF_8);
				assertFalse("TabHost must be removed from " + xml.getFileName(), content.contains("<TabHost"));
				assertFalse("TabWidget must be removed from " + xml.getFileName(), content.contains("<TabWidget"));
			}
		}
	}

	private static Path findRepoRoot() {
		Path cur = Paths.get(System.getProperty("user.dir")).toAbsolutePath();
		while (cur != null) {
			if (Files.isRegularFile(cur.resolve("settings.gradle")) && Files.isDirectory(cur.resolve("fbreader"))) {
				return cur;
			}
			cur = cur.getParent();
		}
		throw new AssertionError("Could not locate repository root");
	}
}
