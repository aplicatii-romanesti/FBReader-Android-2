package org.geometerplus.android.fbreader;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Validates all 13 production brand packs' {@code name.metadata}, {@code epubs.list},
 * {@code epub_first_internal_path.list}, and icon assets against the zero-mutation staging
 * rules (missing trailing newlines, {@code \ } space unescaping, {@code .} full-tree copy,
 * named subfolder copy, flattened single-file copy, and absence of stale XML/.kra files)
 * (T16, ADR-0006, ADR-0009).
 */
public class EpubsListParserAndStagingTest {

	@Rule
	public TemporaryFolder tempFolder = new TemporaryFolder();

	private static Path findRepoRoot() {
		Path candidate = Paths.get("").toAbsolutePath();
		while (candidate != null && !Files.exists(candidate.resolve("settings.gradle"))) {
			candidate = candidate.getParent();
		}
		assertNotNull("Could not locate repository root containing settings.gradle", candidate);
		return candidate;
	}

	private static Path brandPacksRoot(Path repoRoot) {
		return repoRoot.resolve("molit" + "felnic_to_any_app_res");
	}

	private static List<String> parseEpubsList(File epubsListFile) throws IOException {
		final String raw = new String(Files.readAllBytes(epubsListFile.toPath()), StandardCharsets.UTF_8);
		final List<String> entries = new ArrayList<>();
		for (String rawLine : raw.split("\\r?\\n")) {
			final String trimmed = rawLine.trim();
			if (trimmed.isEmpty() || trimmed.startsWith("#")) {
				continue;
			}
			entries.add(trimmed.replace("\\ ", " "));
		}
		return entries;
	}

	private static Map<String, String> parseMetadata(File metaFile) throws IOException {
		final String raw = new String(Files.readAllBytes(metaFile.toPath()), StandardCharsets.UTF_8);
		final Map<String, String> map = new LinkedHashMap<>();
		for (String rawLine : raw.split("\\r?\\n")) {
			final String line = rawLine.trim();
			if (line.isEmpty() || line.startsWith("#")) {
				continue;
			}
			final int idx = line.indexOf('=');
			if (idx > 0) {
				map.put(line.substring(0, idx).trim(), line.substring(idx + 1).trim());
			}
		}
		return map;
	}

	private static void copyTree(File src, File dst) throws IOException {
		if (src.isDirectory()) {
			assertTrue(dst.exists() || dst.mkdirs());
			final File[] children = src.listFiles();
			if (children != null) {
				for (File child : children) {
					copyTree(child, new File(dst, child.getName()));
				}
			}
		} else {
			final File parent = dst.getParentFile();
			if (parent != null && !parent.exists()) {
				assertTrue(parent.mkdirs());
			}
			Files.copy(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private static void stageEpubs(List<String> entries, File mockBooksDir, File targetBooksDir) throws IOException {
		assertTrue(targetBooksDir.exists() || targetBooksDir.mkdirs());
		for (String entry : entries) {
			if (".".equals(entry) || "./".equals(entry)) {
				final File[] children = mockBooksDir.listFiles();
				if (children != null) {
					for (File child : children) {
						copyTree(child, new File(targetBooksDir, child.getName()));
					}
				}
			} else {
				final String cleanRel = entry.endsWith("/")
					? entry.substring(0, entry.length() - 1)
					: entry;
				final File src = new File(mockBooksDir, cleanRel);
				assertTrue("Mock book entry must exist: " + cleanRel, src.exists());
				if (src.isDirectory()) {
					copyTree(src, new File(targetBooksDir, src.getName()));
				} else {
					Files.copy(src.toPath(), new File(targetBooksDir, src.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
	}

	@Test
	public void allThirteenBrandPacksStageCleanlyAndMatchFirstBundledBookPath() throws Exception {
		final Path repoRoot = findRepoRoot();
		final File packsDir = brandPacksRoot(repoRoot).toFile();
		assertTrue("Brand packs root must exist: " + packsDir, packsDir.isDirectory());

		final File[] candidates = packsDir.listFiles(f ->
			f.isDirectory() && !f.getName().startsWith("_") && Character.isUpperCase(f.getName().charAt(0))
		);
		assertNotNull(candidates);
		Arrays.sort(candidates, (a, b) -> a.getName().compareTo(b.getName()));
		assertEquals("Expected exactly 13 production brand packs", 13, candidates.length);

		// Build a mock Books/ corpus containing every file/folder referenced across all 13 variants
		final File mockBooksDir = tempFolder.newFolder("mock_books");
		final File sharedIntro = new File(packsDir, "_shared/assets/data/intro/intro-ro.epub");
		assertTrue("Shared intro-ro.epub must be preserved under _shared/assets/data/intro/", sharedIntro.isFile());

		// Pre-populate mock Books/ with every entry from all 13 epubs.list + known subfolder books
		for (File brandDir : candidates) {
			final File epubsList = new File(brandDir, "epubs.list");
			assertTrue("Missing epubs.list in " + brandDir.getName(), epubsList.isFile());
			final File firstPathFile = new File(brandDir, "epub_first_internal_path.list");
			assertTrue("Missing epub_first_internal_path.list in " + brandDir.getName(), firstPathFile.isFile());
			final String firstPath = new String(Files.readAllBytes(firstPathFile.toPath()), StandardCharsets.UTF_8).trim();

			for (String entry : parseEpubsList(epubsList)) {
				if (".".equals(entry) || "./".equals(entry)) {
					final File sample = new File(mockBooksDir, "SampleFolder/Sample.epub");
					assertTrue(sample.getParentFile().exists() || sample.getParentFile().mkdirs());
					Files.write(sample.toPath(), "PK-mock".getBytes(StandardCharsets.UTF_8));
				} else if (entry.endsWith("/")) {
					final File sub = new File(mockBooksDir, entry.substring(0, entry.length() - 1));
					assertTrue(sub.exists() || sub.mkdirs());
					final File dummy = new File(sub, "Dummy.epub");
					Files.write(dummy.toPath(), "PK-mock".getBytes(StandardCharsets.UTF_8));
				} else {
					final File book = new File(mockBooksDir, entry);
					assertTrue(book.getParentFile().exists() || book.getParentFile().mkdirs());
					Files.write(book.toPath(), "PK-mock".getBytes(StandardCharsets.UTF_8));
				}
			}
			// If firstPath points into a named subfolder under data/SDCard/Books/<Sub>/<File>, seed it too
			final String prefix = "data/SDCard/Books/";
			if (firstPath.startsWith(prefix)) {
				final String rel = firstPath.substring(prefix.length());
				if (rel.contains("/")) {
					final File subBook = new File(mockBooksDir, rel);
					assertTrue(subBook.getParentFile().exists() || subBook.getParentFile().mkdirs());
					Files.write(subBook.toPath(), "PK-mock".getBytes(StandardCharsets.UTF_8));
				}
			}
		}

		// Now validate EVERY brand pack end-to-end
		for (File brandDir : candidates) {
			final String brand = brandDir.getName();
			final Map<String, String> meta = parseMetadata(new File(brandDir, "name.metadata"));
			assertFalse("NEWAPP_CAMEL missing in " + brand, meta.getOrDefault("NEWAPP_CAMEL", "").isEmpty());
			assertFalse("NEWAPP_NAME missing in " + brand, meta.getOrDefault("NEWAPP_NAME", "").isEmpty());
			assertFalse("NEWAPP_SEARCH_HINT missing in " + brand, meta.getOrDefault("NEWAPP_SEARCH_HINT", "").isEmpty());

			// Verify no stale XML directories or .png.kra files remain in drawable-*dpi/
			for (String staleDir : Arrays.asList("layout", "layout-large", "xml", "values", "drawable")) {
				assertFalse(
					"Stale directory " + staleDir + " must not exist in " + brand,
					new File(brandDir, staleDir).exists()
				);
			}
			for (String dpi : Arrays.asList("drawable-ldpi", "drawable-mdpi", "drawable-hdpi", "drawable-xhdpi", "drawable-xxhdpi", "drawable-xxxhdpi")) {
				final File dpiDir = new File(brandDir, dpi);
				if (dpiDir.isDirectory()) {
					final File[] kras = dpiDir.listFiles(f -> f.getName().toLowerCase(Locale.ROOT).endsWith(".kra"));
					assertTrue(
						"No .kra files allowed inside " + brand + "/" + dpi,
						kras == null || kras.length == 0
					);
				}
			}
			assertTrue(
				"Expected xhdpi launcher icon in " + brand,
				new File(brandDir, "drawable-xhdpi/fbreader.png").isFile()
			);

			// Stage epubs.list into an isolated mock assets tree
			final File stagedAssets = tempFolder.newFolder("staged_" + brand);
			final File stagedBooks = new File(stagedAssets, "data/SDCard/Books");
			final List<String> entries = parseEpubsList(new File(brandDir, "epubs.list"));
			assertFalse("epubs.list must contain at least one entry in " + brand, entries.isEmpty());
			stageEpubs(entries, mockBooksDir, stagedBooks);

			// Verify first_bundled_book_path matches either a staged book or intro-ro.epub
			final String firstPath = new String(
				Files.readAllBytes(new File(brandDir, "epub_first_internal_path.list").toPath()),
				StandardCharsets.UTF_8
			).trim();
			assertFalse("epub_first_internal_path.list must not be empty in " + brand, firstPath.isEmpty());
			if (firstPath.startsWith("data/SDCard/Books/")) {
				final String rel = firstPath.substring("data/SDCard/Books/".length());
				final File expectedFile = new File(stagedBooks, rel);
				assertTrue(
					"Staged output for " + brand + " must contain first_bundled_book_path: " + expectedFile,
					expectedFile.isFile()
				);
			} else {
				assertEquals("data/intro/intro-ro.epub", firstPath);
			}
		}
	}
}
