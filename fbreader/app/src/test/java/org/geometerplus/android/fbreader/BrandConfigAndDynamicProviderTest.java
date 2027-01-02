package org.geometerplus.android.fbreader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import android.app.SearchManager;
import android.content.Context;
import android.content.pm.ProviderInfo;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import org.geometerplus.fbreader.BrandConfig;
import org.geometerplus.fbreader.book.BookUtil;
import org.geometerplus.zlibrary.core.filesystem.ZLFile;
import org.geometerplus.zlibrary.core.language.ZLLanguageUtil;
import org.geometerplus.android.fbreader.search.BookSearchHintProvider;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Verifies declarative BrandConfig hooks, dynamic BookSearchHintProvider authority binding
 * in attachInfo(), locale gating, and centralization of intent action prefixes (T14, ADR-0006).
 */
@RunWith(RobolectricTestRunner.class)
public class BrandConfigAndDynamicProviderTest {

	private Context context;
	private Locale savedDefaultLocale;

	@Before
	public void setUp() {
		context = ApplicationProvider.getApplicationContext();
		savedDefaultLocale = Locale.getDefault();
		org.geometerplus.fbreader.Paths.init(context);
		BrandConfig.resetForTesting();
	}

	@After
	public void tearDown() {
		Locale.setDefault(savedDefaultLocale);
		BrandConfig.resetForTesting();
	}

	@Test
	public void bookSearchHintProviderBindsAuthorityDynamicallyInAttachInfo() {
		final String customAuthority = "org.custom.brand.BookSearchHintProvider";
		final ProviderInfo info = new ProviderInfo();
		info.authority = customAuthority;

		final BookSearchHintProvider provider = new BookSearchHintProvider();
		provider.attachInfo(context, info);

		assertEquals(customAuthority, provider.getAuthority());

		final Uri suggestUri = Uri.parse(
			"content://" + customAuthority + "/" + SearchManager.SUGGEST_URI_PATH_QUERY + "/test"
		);
		assertEquals(SearchManager.SUGGEST_MIME_TYPE, provider.getType(suggestUri));
		// Query executes cleanly against the dynamic authority (empty DB -> null cursor, no Unknown Uri exception)
		assertNull(provider.query(suggestUri, null, "upper(suggest_text_1) like ?1", new String[] { "test" }, null));

		final Uri unrelatedUri = Uri.parse(
			"content://org.unrelated.other.BookSearchHintProvider/" + SearchManager.SUGGEST_URI_PATH_QUERY + "/test"
		);
		try {
			provider.getType(unrelatedUri);
			fail("Expected IllegalArgumentException for unrelated provider authority");
		} catch (IllegalArgumentException expected) {
			assertNotNull(expected.getMessage());
			assertTrue(expected.getMessage().contains("Unknown URL"));
		}

		try (android.database.Cursor ignored = provider.query(unrelatedUri, null, null, new String[] { "test" }, null)) {
			fail("Expected IllegalArgumentException for unrelated query authority");
		} catch (IllegalArgumentException expected) {
			assertNotNull(expected.getMessage());
			assertTrue(expected.getMessage().contains("Unknown Uri"));
		}
	}

	@Test
	public void getFirstFileResolvesConfiguredBundledBookOrFallsBackToHelpFile() throws Exception {
		// 1. Empty first_bundled_book_path -> falls back directly to localized data/intro/intro-*.epub
		Locale.setDefault(Locale.US);
		BrandConfig.setValuesForTesting(new BrandConfig.Values(
			"", "", "contact@fbreader.org", "https://fbreader.org/",
			"byTapAndFlick", 1.0, 0, false, false, false, false, true
		));
		final ZLFile fallback = BookUtil.getFirstFile();
		assertNotNull(fallback);
		assertTrue(
			"Expected intro fallback path, got: " + fallback.getPath(),
			fallback.getPath().startsWith("data/intro/intro-")
		);

		// 2. Non-empty first_bundled_book_path -> resolves physical <filesDir>/Books/Test.epub
		final String internalBooksDir = org.geometerplus.fbreader.Paths.internalBooksDirectory();
		assertNotNull(internalBooksDir);
		final File testEpub = new File(internalBooksDir, "Test.epub");
		final File parent = testEpub.getParentFile();
		if (parent != null && !parent.exists()) {
			assertTrue(parent.mkdirs());
		}
		try (FileOutputStream fos = new FileOutputStream(testEpub)) {
			fos.write("PK\003\004test".getBytes(StandardCharsets.UTF_8));
		}
		try {
			BrandConfig.setValuesForTesting(new BrandConfig.Values(
				"data/SDCard/Books/Test.epub", "", "contact@fbreader.org", "https://fbreader.org/",
				"byTapAndFlick", 1.0, 0, false, false, false, false, true
			));
			final ZLFile resolved = BookUtil.getFirstFile();
			assertNotNull(resolved);
			assertEquals(testEpub.getCanonicalPath(), resolved.getPath());
		} finally {
			//noinspection ResultOfMethodCallIgnored
			testEpub.delete();
		}
	}

	@Test
	public void forcedLocaleGatesSystemLocalePreservationVsOverride() {
		// Empty forced_locale preserves system Locale.US and Locale.GERMANY
		BrandConfig.setValuesForTesting(new BrandConfig.Values(
			"", "", "contact@fbreader.org", "https://fbreader.org/",
			"byTapAndFlick", 1.0, 0, false, false, false, false, true
		));

		Locale.setDefault(Locale.US);
		assertEquals("en", ZLLanguageUtil.defaultLanguageCode());
		assertEquals(Locale.US, Locale.getDefault());
		assertEquals("data/intro/intro-en.epub", BookUtil.getHelpFile().getPath());

		Locale.setDefault(Locale.GERMANY);
		assertEquals("de", ZLLanguageUtil.defaultLanguageCode());
		assertEquals(Locale.GERMANY, Locale.getDefault());

		// Non-empty forced_locale = "ro_RO" locks default locale to Romanian
		BrandConfig.setValuesForTesting(new BrandConfig.Values(
			"", "ro_RO", "contact@fbreader.org", "https://fbreader.org/",
			"byFlick", 1.5, 75, true, true, false, false, false
		));
		Locale.setDefault(Locale.US);
		assertEquals("ro", ZLLanguageUtil.defaultLanguageCode());
		assertEquals("ro", Locale.getDefault().getLanguage());
		assertEquals("RO", Locale.getDefault().getCountry());
		assertEquals("data/intro/intro-ro.epub", BookUtil.getHelpFile().getPath());
	}

	@Test
	public void noJavaSourceOutsideBuildConfigContainsHardcodedMfbreaderPrefix() throws IOException {
		Path root = Paths.get("").toAbsolutePath();
		while (root != null && !Files.exists(root.resolve("settings.gradle"))) {
			root = root.getParent();
		}
		assertNotNull("Could not locate repository root containing settings.gradle", root);

		final Path fbreaderDir = root.resolve("fbreader");
		final List<String> offenders = new ArrayList<>();
		try (Stream<Path> walk = Files.walk(fbreaderDir)) {
			walk.filter(Files::isRegularFile)
				.filter(p -> p.toString().endsWith(".java"))
				.filter(p -> !p.toString().contains("/build/"))
				.filter(p -> !p.getFileName().toString().equals("BrandConfigAndDynamicProviderTest.java"))
				.filter(p -> !p.getFileName().toString().equals("CleanCoreBrandNeutralityTest.java"))
				.forEach(p -> {
					try {
						final String content = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
						if (content.toLowerCase(Locale.ROOT).contains("mfbreader")) {
							offenders.add(fbreaderDir.relativize(p).toString());
						}
					} catch (IOException e) {
						throw new RuntimeException(e);
					}
				});
		}

		assertTrue(
			"Found hardcoded 'mfbreader' in Java sources (must use FBReaderIntents.ACTION_PREFIX): " + offenders,
			offenders.isEmpty()
		);
	}
}
