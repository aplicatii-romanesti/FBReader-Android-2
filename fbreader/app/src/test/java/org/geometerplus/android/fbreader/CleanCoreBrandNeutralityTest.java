package org.geometerplus.android.fbreader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import org.junit.Test;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies that the Clean Open-Source FBReader-Android-2 core under {@code fbreader/} and
 * {@code third-party/} contains zero hardcoded white-label brand identifiers (T15, ADR-0006).
 */
public class CleanCoreBrandNeutralityTest {

	// Assembled programmatically so this test file itself stays brand-neutral.
	private static final List<String> FORBIDDEN_TOKENS = Arrays.asList(
		"molit" + "felnic",
		"nico" + "lae",
		"aplicatii." + "romanesti",
		"biblioteca" + "ortodoxa",
		"getFirstFileBook" + "ReplaceTOKEN"
	);

	private static final List<String> BINARY_EXTENSIONS = Arrays.asList(
		".png", ".jpg", ".jpeg", ".webp", ".gif", ".ico",
		".jar", ".so", ".a", ".o", ".apk", ".aab", ".dex", ".class",
		".epub", ".zip", ".gz", ".ttf", ".otf", ".fb2"
	);

	@Test
	public void fbreaderAndThirdPartyContainZeroHardcodedBrandIdentifiers() throws IOException {
		Path candidate = Paths.get("").toAbsolutePath();
		while (candidate != null && !Files.exists(candidate.resolve("settings.gradle"))) {
			candidate = candidate.getParent();
		}
		assertNotNull("Could not locate repository root containing settings.gradle", candidate);
		final Path repoRoot = candidate;

		final List<String> offenders = new ArrayList<>();
		for (String dirName : Arrays.asList("fbreader", "third-party")) {
			final Path baseDir = repoRoot.resolve(dirName);
			if (!Files.isDirectory(baseDir)) {
				continue;
			}
			try (Stream<Path> walk = Files.walk(baseDir)) {
				walk.filter(Files::isRegularFile)
					.filter(p -> !isBuildOutputPath(baseDir.relativize(p)))
					.filter(p -> !isBinaryFile(p.getFileName().toString()))
					.forEach(p -> {
						try {
							final String content = new String(
								Files.readAllBytes(p), StandardCharsets.UTF_8
							).toLowerCase(Locale.ROOT);
							for (String token : FORBIDDEN_TOKENS) {
								if (content.contains(token.toLowerCase(Locale.ROOT))) {
									offenders.add(repoRoot.relativize(p) + " [token=" + token + "]");
								}
							}
						} catch (IOException e) {
							throw new RuntimeException(e);
						}
					});
			}
		}

		assertTrue(
			"Clean OSS Core must contain zero white-label brand tokens under fbreader/ and third-party/, found:\n"
				+ String.join("\n", offenders),
			offenders.isEmpty()
		);
	}

	private static boolean isBuildOutputPath(Path relativePath) {
		for (Path segment : relativePath) {
			final String name = segment.toString();
			if ("build".equals(name) || ".cxx".equals(name) || "obj".equals(name)
				|| "libs".equals(name) || "fat".equals(name) || ".gradle".equals(name)) {
				return true;
			}
		}
		return false;
	}

	private static boolean isBinaryFile(String fileName) {
		final String lower = fileName.toLowerCase(Locale.ROOT);
		for (String ext : BINARY_EXTENSIONS) {
			if (lower.endsWith(ext)) {
				return true;
			}
		}
		return false;
	}
}
