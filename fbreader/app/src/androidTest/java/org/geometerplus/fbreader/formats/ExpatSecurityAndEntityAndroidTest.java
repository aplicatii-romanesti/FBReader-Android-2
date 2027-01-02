package org.geometerplus.fbreader.formats;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.geometerplus.fbreader.Paths;
import org.geometerplus.fbreader.book.Book;
import org.geometerplus.fbreader.bookmodel.BookModel;
import org.geometerplus.zlibrary.core.filesystem.ZLPhysicalFile;
import org.geometerplus.zlibrary.text.model.ZLTextModel;
import org.geometerplus.zlibrary.text.model.ZLTextParagraph;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Connected native XML security & HTML entity regression tests for vendored libexpat 2.11.0 (T09).
 */
@RunWith(AndroidJUnit4.class)
public class ExpatSecurityAndEntityAndroidTest {
	private Context myContext;
	private PluginCollection myPlugins;

	@Before
	public void setUp() {
		myContext = ApplicationProvider.getApplicationContext();
		myPlugins = PluginCollection.Instance(Paths.systemInfo(myContext));
	}

	private File writeTempEpub(String fileName, String opfXml, String xhtmlContent) throws IOException {
		final File file = new File(myContext.getCacheDir(), fileName);
		try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(file))) {
			final byte[] mime = "application/epub+zip".getBytes(StandardCharsets.UTF_8);
			final ZipEntry mimeEntry = new ZipEntry("mimetype");
			mimeEntry.setMethod(ZipEntry.STORED);
			mimeEntry.setSize(mime.length);
			mimeEntry.setCompressedSize(mime.length);
			final CRC32 crc = new CRC32();
			crc.update(mime);
			mimeEntry.setCrc(crc.getValue());
			zos.putNextEntry(mimeEntry);
			zos.write(mime);
			zos.closeEntry();

			writeEntry(zos, "META-INF/container.xml",
				"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
				+ "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">\n"
				+ "  <rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>\n"
				+ "</container>");
			writeEntry(zos, "OEBPS/content.opf", opfXml);
			writeEntry(zos, "OEBPS/ch1.xhtml", xhtmlContent);
		}
		return file;
	}

	private static void writeEntry(ZipOutputStream zos, String name, String content) throws IOException {
		zos.putNextEntry(new ZipEntry(name));
		zos.write(content.getBytes(StandardCharsets.UTF_8));
		zos.closeEntry();
	}

	private static String extractAllText(ZLTextModel model) {
		final StringBuilder sb = new StringBuilder();
		for (int i = 0; i < model.getParagraphsNumber(); ++i) {
			final ZLTextParagraph p = model.getParagraph(i);
			for (ZLTextParagraph.EntryIterator it = p.iterator(); it.next(); ) {
				if (it.getType() == ZLTextParagraph.Entry.TEXT) {
					sb.append(it.getTextData(), it.getTextOffset(), it.getTextLength());
				}
			}
			sb.append('\n');
		}
		return sb.toString();
	}

	@Test
	public void validNamedHtmlEntitiesAndRomanianDiacriticsRenderIntact() throws Exception {
		final String opf =
			"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
			+ "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\" unique-identifier=\"id\">\n"
			+ "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">\n"
			+ "    <dc:title>Test Entități</dc:title>\n"
			+ "    <dc:language>ro</dc:language>\n"
			+ "  </metadata>\n"
			+ "  <manifest><item id=\"c1\" href=\"ch1.xhtml\" media-type=\"application/xhtml+xml\"/></manifest>\n"
			+ "  <spine><itemref idref=\"c1\"/></spine>\n"
			+ "</package>";
		final String xhtml =
			"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
			+ "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>Cap</title></head><body>\n"
			+ "<p>&laquo;Rugăciune&nbsp;&mdash;&nbsp;ăâîșțĂÂÎȘȚ&raquo;</p>\n"
			+ "</body></html>";

		final File epub = writeTempEpub("t09_entities.epub", opf, xhtml);
		try {
			final ZLPhysicalFile zlFile = new ZLPhysicalFile(epub);
			final FormatPlugin plugin = myPlugins.getPlugin(zlFile);
			assertNotNull("Expected OEB/EPUB plugin", plugin);

			final Book book = new Book(-1, zlFile.getPath(), null, null, null);
			plugin.readMetainfo(book);
			assertTrue(book.getTitle().contains("Entități"));

			final BookModel model = BookModel.createModel(book, plugin);
			final String rendered = extractAllText(model.getTextModel());
			assertTrue("Expected resolved &laquo;/&raquo;: " + rendered, rendered.contains("\u00AB") && rendered.contains("\u00BB"));
			assertTrue("Expected resolved &mdash;: " + rendered, rendered.contains("\u2014"));
			assertTrue("Expected Romanian diacritics: " + rendered, rendered.contains("ăâîșțĂÂÎȘȚ"));
		} finally {
			epub.delete();
		}
	}

	@Test
	public void billionLaughsDtdBombFailsFastWithoutCrashOrOom() throws Exception {
		final String bombFb2 =
			"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
			+ "<!DOCTYPE FictionBook [\n"
			+ "  <!ENTITY lol \"lol\">\n"
			+ "  <!ENTITY lol1 \"&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;\">\n"
			+ "  <!ENTITY lol2 \"&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;\">\n"
			+ "  <!ENTITY lol3 \"&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;\">\n"
			+ "  <!ENTITY lol4 \"&lol3;&lol3;&lol3;&lol3;&lol3;&lol3;&lol3;&lol3;&lol3;&lol3;\">\n"
			+ "  <!ENTITY lol5 \"&lol4;&lol4;&lol4;&lol4;&lol4;&lol4;&lol4;&lol4;&lol4;&lol4;\">\n"
			+ "  <!ENTITY lol6 \"&lol5;&lol5;&lol5;&lol5;&lol5;&lol5;&lol5;&lol5;&lol5;&lol5;\">\n"
			+ "  <!ENTITY lol7 \"&lol6;&lol6;&lol6;&lol6;&lol6;&lol6;&lol6;&lol6;&lol6;&lol6;\">\n"
			+ "  <!ENTITY lol8 \"&lol7;&lol7;&lol7;&lol7;&lol7;&lol7;&lol7;&lol7;&lol7;&lol7;\">\n"
			+ "  <!ENTITY lol9 \"&lol8;&lol8;&lol8;&lol8;&lol8;&lol8;&lol8;&lol8;&lol8;&lol8;\">\n"
			+ "]>\n"
			+ "<FictionBook xmlns=\"http://www.gribuser.ru/xml/fictionbook/2.0\">\n"
			+ "  <description><title-info><book-title>&lol9;</book-title></title-info></description>\n"
			+ "  <body><section><p>&lol9;</p></section></body>\n"
			+ "</FictionBook>";

		final File fb2 = new File(myContext.getCacheDir(), "t09_billion_laughs.fb2");
		try (FileOutputStream fos = new FileOutputStream(fb2)) {
			fos.write(bombFb2.getBytes(StandardCharsets.UTF_8));
		}
		try {
			final ZLPhysicalFile zlFile = new ZLPhysicalFile(fb2);
			final FormatPlugin plugin = myPlugins.getPlugin(zlFile);
			assertNotNull("Expected FB2 plugin", plugin);

			final Book book = new Book(-1, zlFile.getPath(), null, null, null);
			final long startMs = System.currentTimeMillis();
			try {
				plugin.readMetainfo(book);
				BookModel.createModel(book, plugin);
			} catch (BookReadingException ignored) {
				// Expected graceful rejection
			}
			final long elapsedMs = System.currentTimeMillis() - startMs;
			assertTrue("Billion Laughs parsing must abort quickly (< 1000 ms), took " + elapsedMs + " ms", elapsedMs < 1000L);
		} finally {
			fb2.delete();
		}
	}

	@Test
	public void externalSystemEntityTraversalLeaksZeroLocalFileContent() throws Exception {
		final String xxeFb2 =
			"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
			+ "<!DOCTYPE FictionBook SYSTEM \"/etc/hosts\" [\n"
			+ "  <!ENTITY xxe SYSTEM \"file:///proc/self/maps\">\n"
			+ "  <!ENTITY hosts SYSTEM \"file:///etc/hosts\">\n"
			+ "]>\n"
			+ "<FictionBook xmlns=\"http://www.gribuser.ru/xml/fictionbook/2.0\">\n"
			+ "  <description><title-info><book-title>SafeTitle &hosts; &xxe;</book-title></title-info></description>\n"
			+ "  <body><section><p>Body &hosts; &xxe;</p></section></body>\n"
			+ "</FictionBook>";

		final File fb2 = new File(myContext.getCacheDir(), "t09_xxe.fb2");
		try (FileOutputStream fos = new FileOutputStream(fb2)) {
			fos.write(xxeFb2.getBytes(StandardCharsets.UTF_8));
		}
		try {
			final ZLPhysicalFile zlFile = new ZLPhysicalFile(fb2);
			final FormatPlugin plugin = myPlugins.getPlugin(zlFile);
			assertNotNull("Expected FB2 plugin", plugin);

			final Book book = new Book(-1, zlFile.getPath(), null, null, null);
			try {
				plugin.readMetainfo(book);
			} catch (BookReadingException ignored) {
			}
			final String title = book.getTitle() != null ? book.getTitle() : "";
			assertFalse("XXE leaked /etc/hosts into title", title.contains("localhost") || title.contains("127.0.0.1"));
			assertFalse("XXE leaked /proc/self/maps into title", title.contains("r-xp") || title.contains("libNativeFormats"));
		} finally {
			fb2.delete();
		}
	}
}
