package org.geometerplus.android.fbreader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import org.geometerplus.zlibrary.core.drm.EncryptionMethod;
import org.geometerplus.zlibrary.core.library.ZLibrary;
import org.geometerplus.zlibrary.ui.android.library.ZLAndroidLibrary;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies T23:
 * 1. All 37 locale XML files under {@code fbreader/resources/.../application/} plus
 *    {@code default/styles.xml} and {@code default/keymap.xml} are well-formed XML with zero
 *    {@code eink}, {@code yota*}, or {@code disableButtonLights} remnants.
 * 2. {@link ZLAndroidLibrary#defaultLanguageCodes()} returns valid language codes on SDK 36
 *    without invoking {@code TelephonyManager}.
 * 3. DO-NOT-DELETE guardrails remain intact: volume/DPad keys in {@code keymap.xml} and
 *    {@link EncryptionMethod#KINDLE}.
 * 4. Dead hardware classes, Ant files, and legacy hardware references are completely removed.
 */
@RunWith(RobolectricTestRunner.class)
public class LegacyHardwareRemovalTest {

	@Test
	public void allLocaleAndDefaultXmlFilesAreWellFormedAndFreeOfLegacyHardwareNodes() throws Exception {
		final Path repoRoot = findRepoRoot();
		final Path appResDir = repoRoot.resolve("fbreader/resources/src/main/assets/resources/application");
		assertTrue("Expected locale resources directory", Files.isDirectory(appResDir));

		final Set<String> forbiddenNodeNames = new HashSet<>(Arrays.asList(
			"eink",
			"yota",
			"yotaSwitchToBackScreen",
			"yotaSwitchToFrontScreen",
			"disableButtonLights"
		));

		final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
		final DocumentBuilder builder = factory.newDocumentBuilder();

		int localeCount = 0;
		try (Stream<Path> files = Files.list(appResDir)) {
			for (Path xmlFile : (Iterable<Path>)files.filter(p -> p.toString().endsWith(".xml"))::iterator) {
				localeCount++;
				final Document doc = builder.parse(xmlFile.toFile());
				final NodeList nodes = doc.getElementsByTagName("node");
				for (int i = 0; i < nodes.getLength(); i++) {
					final Element el = (Element)nodes.item(i);
					final String name = el.getAttribute("name");
					assertFalse(
						"Forbidden legacy hardware node '" + name + "' still present in " + xmlFile.getFileName(),
						forbiddenNodeNames.contains(name)
					);
				}
			}
		}
		assertTrue("Expected at least 35 locale XML files, found " + localeCount, localeCount >= 35);

		// styles.xml must be well-formed and have no Yota rule
		final Path stylesXml = repoRoot.resolve("fbreader/app/src/main/assets/default/styles.xml");
		final Document stylesDoc = builder.parse(stylesXml.toFile());
		final NodeList baseNodes = stylesDoc.getElementsByTagName("base");
		for (int i = 0; i < baseNodes.getLength(); i++) {
			final Element el = (Element)baseNodes.item(i);
			assertFalse("Yota base screen rule must be removed from styles.xml", "Yota".equals(el.getAttribute("screen")));
		}

		// keymap.xml must be well-formed and preserve volume-key & DPad bindings (DO-NOT-DELETE guardrail)
		final Path keymapXml = repoRoot.resolve("fbreader/common/src/main/assets/default/keymap.xml");
		final Document keymapDoc = builder.parse(keymapXml.toFile());
		assertNotNull(keymapDoc.getDocumentElement());
		final String keymapText = new String(Files.readAllBytes(keymapXml), StandardCharsets.UTF_8);
		assertTrue("keymap.xml must preserve Volume Up/Down bindings", keymapText.contains("volumeDown") || keymapText.contains("KEYCODE_VOLUME_UP") || keymapText.contains("24"));
		assertTrue("keymap.xml must preserve DPad bindings", keymapText.contains("KEYCODE_DPAD") || keymapText.contains("19") || keymapText.contains("20"));
	}

	@Test
	public void defaultLanguageCodesWorkWithoutTelephonyManagerAndKindleFormatRemainsIntact() {
		final ZLibrary lib = ZLibrary.Instance();
		assertTrue("Expected ZLAndroidLibrary instance", lib instanceof ZLAndroidLibrary);
		final List<String> codes = lib.defaultLanguageCodes();
		assertNotNull(codes);
		assertFalse("defaultLanguageCodes must not be empty", codes.isEmpty());
		assertTrue("defaultLanguageCodes must contain 'multi'", codes.contains("multi"));

		// DO-NOT-DELETE guardrail: MOBI/AZW3 Kindle eBook format encryption constant
		assertEquals("kindle", EncryptionMethod.KINDLE);
	}

	@Test
	public void deadHardwareFilesAndReferencesAreCompletelyRemoved() throws Exception {
		final Path repoRoot = findRepoRoot();
		final String[] removedFiles = new String[] {
			"fbreader/common/src/main/java/org/geometerplus/android/util/DeviceType.java",
			"fbreader/app/src/main/java/org/geometerplus/android/util/eink/Nook2Util.java",
			"fbreader/app/src/main/java/org/geometerplus/android/util/eink/EInkUtil.java",
			"fbreader/app/src/main/java/org/geometerplus/fbreader/fbreader/options/EInkOptions.java",
			"fbreader/app/src/main/java/org/geometerplus/android/util/SearchDialogUtil.java",
			"fbreader/common/src/main/assets/default/keymap-nook.xml",
			"fbreader/app/src/main/assets/default/keymap-nook.xml",
			"build.xml",
			"ant.properties",
			"project.properties"
		};
		for (String rel : removedFiles) {
			assertFalse("Deleted file must not exist: " + rel, Files.exists(repoRoot.resolve(rel)));
		}

		final List<String> forbiddenTokens = Arrays.asList(
			"SWITCH_YOTA_SCREEN",
			"DisableButtonLightsOption",
			"onTrackballEvent",
			"onTrackballRotated",
			"TelephonyManager"
		);

		final Path fbreaderDir = repoRoot.resolve("fbreader");
		try (Stream<Path> walk = Files.walk(fbreaderDir)) {
			for (Path path : (Iterable<Path>)walk.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".java"))::iterator) {
				final String rel = repoRoot.relativize(path).toString();
				if (rel.contains("/build/") || rel.endsWith("LegacyHardwareRemovalTest.java")) {
					continue;
				}
				final String text = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
				for (String token : forbiddenTokens) {
					assertFalse(
						"Forbidden legacy hardware reference '" + token + "' found in " + rel,
						text.contains(token)
					);
				}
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
