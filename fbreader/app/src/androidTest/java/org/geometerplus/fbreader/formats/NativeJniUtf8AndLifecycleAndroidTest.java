package org.geometerplus.fbreader.formats;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.geometerplus.fbreader.Paths;
import org.geometerplus.fbreader.book.Book;
import org.geometerplus.fbreader.bookmodel.BookModel;
import org.geometerplus.zlibrary.core.filesystem.ZLPhysicalFile;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Connected JNI UTF-8 surrogate pair, invalid-byte sanitization, and local-ref stress test (T11).
 */
@RunWith(AndroidJUnit4.class)
public class NativeJniUtf8AndLifecycleAndroidTest {
	private Context myContext;
	private PluginCollection myPlugins;

	@Before
	public void setUp() {
		myContext = ApplicationProvider.getApplicationContext();
		myPlugins = PluginCollection.Instance(Paths.systemInfo(myContext));
	}

	private static void writeEntry(ZipOutputStream zos, String name, byte[] content) throws IOException {
		zos.putNextEntry(new ZipEntry(name));
		zos.write(content);
		zos.closeEntry();
	}

	private File createUnicodeStressEpub(String fileName, byte[] opfBytes, byte[] ncxBytes) throws IOException {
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

			writeEntry(zos, "META-INF/container.xml", (
				"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
				+ "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">\n"
				+ "  <rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>\n"
				+ "</container>"
			).getBytes(StandardCharsets.UTF_8));
			writeEntry(zos, "OEBPS/content.opf", opfBytes);
			writeEntry(zos, "OEBPS/toc.ncx", ncxBytes);
			writeEntry(zos, "OEBPS/ch1.xhtml", (
				"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
				+ "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>Test</title></head><body>\n"
				+ "<p>Rugăciuni și Învățături 📖 𝌆</p>\n"
				+ "</body></html>"
			).getBytes(StandardCharsets.UTF_8));
		}
		return file;
	}

	@Test
	public void fourByteUtf8EmojisAnd250IterationLocalRefLoopSucceedWithoutCheckJniAbort() throws Exception {
		final String expectedTitle = "Carte \uD83D\uDCD6 Ortodoxă \uD834\uDF06";
		final String opf =
			"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
			+ "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\" unique-identifier=\"id\">\n"
			+ "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">\n"
			+ "    <dc:title>" + expectedTitle + "</dc:title>\n"
			+ "    <dc:creator>Rugăciuni și Învățături</dc:creator>\n"
			+ "    <dc:subject>Categorie \uD83D\uDCD6</dc:subject>\n"
			+ "    <dc:language>ro</dc:language>\n"
			+ "  </metadata>\n"
			+ "  <manifest>\n"
			+ "    <item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>\n"
			+ "    <item id=\"c1\" href=\"ch1.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
			+ "  </manifest>\n"
			+ "  <spine toc=\"ncx\"><itemref idref=\"c1\"/></spine>\n"
			+ "</package>";
		final String ncx =
			"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
			+ "<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\">\n"
			+ "  <navMap><navPoint id=\"p1\" playOrder=\"1\"><navLabel><text>Capitol 📖 1</text></navLabel><content src=\"ch1.xhtml\"/></navPoint></navMap>\n"
			+ "</ncx>";

		final File epub = createUnicodeStressEpub(
			"t11_unicode_stress.epub",
			opf.getBytes(StandardCharsets.UTF_8),
			ncx.getBytes(StandardCharsets.UTF_8)
		);
		try {
			final ZLPhysicalFile zlFile = new ZLPhysicalFile(epub);
			final FormatPlugin plugin = myPlugins.getPlugin(zlFile);
			assertNotNull("Expected EPUB plugin", plugin);

			for (int i = 0; i < 250; ++i) {
				final Book book = new Book(-1, zlFile.getPath(), null, null, null);
				plugin.readMetainfo(book);
				assertEquals("Iteration " + i + " title mismatch", expectedTitle, book.getTitle());
				final BookModel model = BookModel.createModel(book, plugin);
				assertNotNull("Iteration " + i + " model null", model.getTextModel());
			}
		} finally {
			//noinspection ResultOfMethodCallIgnored
			epub.delete();
		}
	}

	@Test
	public void malformedRawUtf8BytesInMetadataAreSanitizedWithoutAbort() throws Exception {
		// Build a TXT/HTML file containing invalid raw UTF-8 bytes (0xFF, overlong 0xC0 0xAF) in <title>
		final ByteArrayOutputStream html = new ByteArrayOutputStream();
		html.write("<html><head><title>BadByte".getBytes(StandardCharsets.UTF_8));
		html.write(new byte[] { (byte)0xFF, (byte)0xC0, (byte)0xAF });
		html.write("End</title></head><body><p>Text</p></body></html>".getBytes(StandardCharsets.UTF_8));

		final File htmlFile = new File(myContext.getCacheDir(), "t11_malformed_utf8.html");
		try (FileOutputStream fos = new FileOutputStream(htmlFile)) {
			fos.write(html.toByteArray());
		}
		try {
			final ZLPhysicalFile zlFile = new ZLPhysicalFile(htmlFile);
			final FormatPlugin plugin = myPlugins.getPlugin(zlFile);
			assertNotNull("Expected HTML plugin", plugin);

			final Book book = new Book(-1, zlFile.getPath(), null, null, null);
			plugin.readMetainfo(book);
			assertTrue("Title should be parsed safely without CheckJNI abort", book.getTitle() != null);
		} finally {
			//noinspection ResultOfMethodCallIgnored
			htmlFile.delete();
		}
	}
}
