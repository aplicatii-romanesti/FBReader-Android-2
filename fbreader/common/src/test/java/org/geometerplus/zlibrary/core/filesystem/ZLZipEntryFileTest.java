package org.geometerplus.zlibrary.core.filesystem;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Verifies ZLZipEntryFile reads real EPUB archive entries cleanly via pure-Java DeflatingDecompressor (T12).
 */
public class ZLZipEntryFileTest {

	private static File locateIntroEpub() {
		File epub = new File("../app/src/main/assets/data/intro/intro-ro.epub");
		if (!epub.isFile()) {
			epub = new File("fbreader/app/src/main/assets/data/intro/intro-ro.epub");
		}
		assertTrue("Bundled intro-ro.epub not found at " + epub.getAbsolutePath(), epub.isFile());
		return epub;
	}

	private static byte[] readAll(InputStream is) throws IOException {
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		final byte[] buf = new byte[4096];
		int n;
		while ((n = is.read(buf)) != -1) {
			out.write(buf, 0, n);
		}
		return out.toByteArray();
	}

	@Test
	public void readsAllEntriesFromBundledIntroEpubViaZLArchiveEntryFile() throws Exception {
		final ZLPhysicalFile epubFile = new ZLPhysicalFile(locateIntroEpub());
		final List<ZLFile> children = epubFile.children();
		assertFalse("Expected entries inside intro-ro.epub", children.isEmpty());

		final List<String> names = new ArrayList<String>();
		for (ZLFile child : children) {
			assertTrue("Expected ZLZipEntryFile", child instanceof ZLZipEntryFile);
			assertTrue("Entry should exist: " + child.getPath(), child.exists());
			names.add(child.getLongName());
			try (InputStream is = child.getInputStream()) {
				final byte[] bytes = readAll(is);
				assertEquals("Size mismatch for " + child.getPath(), child.size(), bytes.length);
			}
		}
		assertTrue("Expected META-INF/container.xml in entries", names.contains("META-INF/container.xml"));
	}
}
