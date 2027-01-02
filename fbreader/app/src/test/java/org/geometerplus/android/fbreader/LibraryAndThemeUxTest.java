package org.geometerplus.android.fbreader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;

import android.app.Application;
import android.content.Intent;
import android.content.res.Configuration;

import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;

import org.geometerplus.android.fbreader.api.FBReaderIntents;
import org.geometerplus.android.fbreader.library.BookInfoActivity;
import org.geometerplus.android.fbreader.library.LibraryActivity;
import org.geometerplus.fbreader.BrandConfig;
import org.geometerplus.fbreader.book.Book;
import org.geometerplus.fbreader.fbreader.options.ColorProfile;
import org.geometerplus.fbreader.fbreader.options.MiscOptions;
import org.geometerplus.fbreader.fbreader.options.ViewOptions;
import org.geometerplus.fbreader.library.FileFirstLevelTree;
import org.geometerplus.fbreader.library.LibraryTree;
import org.geometerplus.fbreader.library.RootTree;
import org.geometerplus.fbreader.tree.FBTree;
import org.geometerplus.zlibrary.core.options.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies T22:
 * 1. {@link RootTree} places {@link FileFirstLevelTree} at index 0 when
 *    {@code library_file_tree_first == true} (and at the end when {@code false}).
 * 2. Tapping a book item in {@link LibraryActivity} launches {@link FBReader} directly
 *    when {@code OpenBookDirectlyFromLibraryOption == true}, and launches
 *    {@link BookInfoActivity} when {@code false}.
 * 3. Fresh install under {@link Configuration#UI_MODE_NIGHT_YES} selects
 *    {@link ColorProfile#NIGHT} and {@link Configuration#UI_MODE_NIGHT_NO} selects
 *    {@link ColorProfile#DAY}.
 * 4. Static XML audit confirms zero {@code android:textColor="#FFFFFF"} literals remain
 *    in theme-dependent list/dialog item layouts.
 */
@RunWith(RobolectricTestRunner.class)
public class LibraryAndThemeUxTest {

	private int savedUiMode;

	@Before
	public void setUp() {
		final Application app = ApplicationProvider.getApplicationContext();
		savedUiMode = app.getResources().getConfiguration().uiMode;
		BrandConfig.resetForTesting();
	}

	@After
	public void tearDown() {
		final Application app = ApplicationProvider.getApplicationContext();
		app.getResources().getConfiguration().uiMode = savedUiMode;
		BrandConfig.resetForTesting();
		Config.Instance().removeGroup("Options");
	}

	@Test
	public void rootTreePlacesFileFirstLevelTreeFirstWhenConfigured() {
		BrandConfig.setValuesForTesting(new BrandConfig.Values(
			"", "", "contact@fbreader.org", "https://fbreader.org/",
			"byTapAndFlick", 1.0, 0, false, false, false, false, true,
			true, true
		));
		final RootTree whiteLabelRoot = new RootTree(null, null);
		final List<FBTree> wlChildren = whiteLabelRoot.subtrees();
		assertFalse(wlChildren.isEmpty());
		assertTrue(
			"Expected FileFirstLevelTree at index 0 when library_file_tree_first=true, got " + wlChildren.get(0).getClass().getSimpleName(),
			wlChildren.get(0) instanceof FileFirstLevelTree
		);

		BrandConfig.setValuesForTesting(new BrandConfig.Values(
			"", "", "contact@fbreader.org", "https://fbreader.org/",
			"byTapAndFlick", 1.0, 0, false, false, false, false, true,
			false, true
		));
		final RootTree cleanCoreRoot = new RootTree(null, null);
		final List<FBTree> ccChildren = cleanCoreRoot.subtrees();
		assertFalse(ccChildren.isEmpty());
		assertFalse("Expected FileFirstLevelTree NOT at index 0 when library_file_tree_first=false", ccChildren.get(0) instanceof FileFirstLevelTree);
		assertTrue(
			"Expected FileFirstLevelTree at end when library_file_tree_first=false",
			ccChildren.get(ccChildren.size() - 1) instanceof FileFirstLevelTree
		);
	}

	@Test
	public void libraryBookTapOpensReaderDirectlyOrBookInfoBasedOnOption() {
		final Book book = new Book(42L, "/tmp/test_direct_open.epub", "Liturghier", "utf-8", "ro");
		final LibraryTree stubBookTree = new LibraryTree(null, null) {
			@Override
			public String getName() {
				return book.getTitle();
			}

			@Override
			public String getSummary() {
				return "";
			}

			@Override
			public Book getBook() {
				return book;
			}

			@Override
			protected String getStringId() {
				return "@StubBook";
			}
		};

		// Case 1: OpenBookDirectlyFromLibraryOption == true -> launches FBReader directly
		new MiscOptions().OpenBookDirectlyFromLibraryOption.setValue(true);
		try (ActivityController<LibraryActivity> controller =
				 Robolectric.buildActivity(LibraryActivity.class).create()) {
			final LibraryActivity activity = controller.get();
			activity.handleLibraryTreeClick(stubBookTree);

			final Intent started = Shadows.shadowOf(activity).getNextStartedActivity();
			assertNotNull("Expected direct tap to start FBReader", started);
			assertEquals(FBReader.class.getName(), started.getComponent().getClassName());
			assertEquals(FBReaderIntents.Action.VIEW, started.getAction());
			controller.destroy();
		}

		// Case 2: OpenBookDirectlyFromLibraryOption == false -> launches BookInfoActivity
		new MiscOptions().OpenBookDirectlyFromLibraryOption.setValue(false);
		try (ActivityController<LibraryActivity> controller =
				 Robolectric.buildActivity(LibraryActivity.class).create()) {
			final LibraryActivity activity = controller.get();
			activity.handleLibraryTreeClick(stubBookTree);

			final Intent started = Shadows.shadowOf(activity).getNextStartedActivity();
			assertNotNull("Expected tap with direct-open disabled to start BookInfoActivity", started);
			assertEquals(BookInfoActivity.class.getName(), started.getComponent().getClassName());
			controller.destroy();
		}
	}

	@Test
	public void freshInstallFollowsSystemDarkModeForDefaultColorProfile() {
		final Application app = ApplicationProvider.getApplicationContext();
		final Configuration cfg = app.getResources().getConfiguration();

		// Night mode -> ColorProfile.NIGHT
		Config.Instance().removeGroup("Options");
		cfg.uiMode = (cfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_YES;
		final ViewOptions nightOptions = new ViewOptions();
		assertEquals(ColorProfile.NIGHT, nightOptions.ColorProfileName.getValue());

		// Day mode -> ColorProfile.DAY
		Config.Instance().removeGroup("Options");
		cfg.uiMode = (cfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_NO;
		final ViewOptions dayOptions = new ViewOptions();
		assertEquals(ColorProfile.DAY, dayOptions.ColorProfileName.getValue());

		// Manual user override still takes precedence over system mode
		dayOptions.ColorProfileName.setValue(ColorProfile.NIGHT);
		assertEquals(ColorProfile.NIGHT, new ViewOptions().ColorProfileName.getValue());
	}

	@Test
	public void themeDependentLayoutsHaveZeroHardcodedWhiteTextColor() throws Exception {
		final Path repoRoot = findRepoRoot();
		final Path layoutsDir = repoRoot.resolve("fbreader/app/src/main/res/layout");
		assertTrue(Files.isDirectory(layoutsDir));

		try (Stream<Path> files = Files.list(layoutsDir)) {
			for (Path xml : (Iterable<Path>)files.filter(p -> p.toString().endsWith(".xml"))::iterator) {
				final String name = xml.getFileName().toString();
				if ("reader_toolbar_overlay.xml".equals(name)) {
					continue;
				}
				final String content = new String(Files.readAllBytes(xml), StandardCharsets.UTF_8);
				assertFalse(
					"Hardcoded android:textColor=\"#FFFFFF\" found in " + name,
					content.contains("android:textColor=\"#FFFFFF\"")
						|| content.contains("android:textColor=\"#ffffff\"")
				);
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
