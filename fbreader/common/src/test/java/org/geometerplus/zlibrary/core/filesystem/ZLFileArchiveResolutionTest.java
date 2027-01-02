package org.geometerplus.zlibrary.core.filesystem;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;

import org.junit.BeforeClass;
import org.junit.Test;

import org.geometerplus.zlibrary.core.library.ZLibrary;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Regression tests for ZLFile.createFileByPath() archive entry resolution (ADR-0002).
 * Verifies that colon-delimited entries inside both asset-backed and physical EPUB/ZIP archives
 * resolve to ZLArchiveEntryFile rather than being swallowed by ZLResourceFile.
 */
public class ZLFileArchiveResolutionTest {

	private static final class StubResourceFile extends ZLResourceFile {
		StubResourceFile(String path) {
			super(path);
		}

		@Override
		public boolean isDirectory() {
			return false;
		}

		@Override
		public boolean exists() {
			return true;
		}

		@Override
		public long size() {
			return 0;
		}

		@Override
		public InputStream getInputStream() {
			return new ByteArrayInputStream(new byte[0]);
		}

		@Override
		public ZLFile getParent() {
			return null;
		}
	}

	@BeforeClass
	public static void initZLibraryStub() {
		if (ZLibrary.Instance() == null) {
			new ZLibrary() {
				@Override
				public ZLResourceFile createResourceFile(String path) {
					return new StubResourceFile(path);
				}

				@Override
				public ZLResourceFile createResourceFile(ZLResourceFile parent, String name) {
					return new StubResourceFile(parent.getPath() + "/" + name);
				}

				@Override
				public String getVersionName() {
					return "test";
				}

				@Override
				public String getFullVersionName() {
					return "test";
				}

				@Override
				public String getCurrentTimeString() {
					return "00:00";
				}

				@Override
				public int getDisplayDPI() {
					return 320;
				}

				@Override
				public int getWidthInPixels() {
					return 1080;
				}

				@Override
				public int getHeightInPixels() {
					return 2400;
				}

				@Override
				public List<String> defaultLanguageCodes() {
					return Collections.singletonList("en");
				}

				@Override
				public boolean supportsAllOrientations() {
					return true;
				}
			};
		}
	}

	@Test
	public void assetArchiveEntryResolvesToArchiveEntryFile() {
		final String path = "data/intro/intro-ro.epub:OEBPS/Images/HowTO.png";
		final ZLFile file = ZLFile.createFileByPath(path);

		assertNotNull(file);
		assertTrue("Expected ZLArchiveEntryFile, got " + file.getClass().getName(),
			file instanceof ZLArchiveEntryFile);
		assertEquals(path, file.getPath());
		assertEquals("HowTO.png", file.getShortName());

		final ZLFile parent = file.getParent();
		assertNotNull(parent);
		assertTrue("Expected parent ZLResourceFile, got " + parent.getClass().getName(),
			parent instanceof ZLResourceFile);
		assertEquals("data/intro/intro-ro.epub", parent.getPath());
	}

	@Test
	public void physicalArchiveEntryResolvesToArchiveEntryFile() {
		final String path = "/data/user/0/org.example.app/files/Books/test.epub:OEBPS/ch1.xhtml";
		final ZLFile file = ZLFile.createFileByPath(path);

		assertNotNull(file);
		assertTrue("Expected ZLArchiveEntryFile, got " + file.getClass().getName(),
			file instanceof ZLArchiveEntryFile);
		assertEquals(path, file.getPath());

		final ZLFile parent = file.getParent();
		assertNotNull(parent);
		assertTrue("Expected parent ZLPhysicalFile, got " + parent.getClass().getName(),
			parent instanceof ZLPhysicalFile);
		assertEquals("/data/user/0/org.example.app/files/Books/test.epub", parent.getPath());
	}

	@Test
	public void plainResourceAndPhysicalPathsStayDirect() {
		final ZLFile asset = ZLFile.createFileByPath("data/intro/intro-ro.epub");
		assertNotNull(asset);
		assertTrue(asset instanceof ZLResourceFile);

		final ZLFile physical = ZLFile.createFileByPath("/data/user/0/org.example.app/files/Books/book.epub");
		assertNotNull(physical);
		assertTrue(physical instanceof ZLPhysicalFile);

		assertNull(ZLFile.createFileByPath(null));
	}
}
