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
import org.vimgadgets.linebreak.LineBreaker;

import java.io.File;
import java.io.FileOutputStream;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.fail;

/**
 * Connected native hardening tests for OleStorage sector shifts and LineBreaker JNI bounds (T10).
 */
@RunWith(AndroidJUnit4.class)
public class NativeParsersFuzzAndBoundsAndroidTest {
	private Context myContext;
	private PluginCollection myPlugins;

	@Before
	public void setUp() {
		myContext = ApplicationProvider.getApplicationContext();
		myPlugins = PluginCollection.Instance(Paths.systemInfo(myContext));
	}

	@Test
	public void lineBreakerHandlesEdgeBoundsSafely() {
		final LineBreaker breaker = new LineBreaker("ro");

		// Zero length must be a safe no-op
		breaker.setLineBreaks(new char[0], 0, 0, new byte[0]);
		breaker.setLineBreaks("abc".toCharArray(), 3, 0, new byte[0]);
		breaker.setLineBreaks("", new byte[0]);

		// Exact offset + length == data.length
		final char[] text = "Sfânta Liturghie".toCharArray();
		final byte[] breaks = new byte[text.length - 7];
		breaker.setLineBreaks(text, 7, text.length - 7, breaks);

		// Undersized breaks array must throw IllegalArgumentException cleanly (never corrupt heap)
		try {
			breaker.setLineBreaks(text, 0, text.length, new byte[text.length - 1]);
			fail("Expected IllegalArgumentException for undersized breaks array");
		} catch (IllegalArgumentException expected) {
		}

		try {
			breaker.setLineBreaks("Sfânta Liturghie", new byte[2]);
			fail("Expected IllegalArgumentException for undersized String breaks array");
		} catch (IllegalArgumentException expected) {
		}
	}

	private void verifyMalformedOleSectorShiftFailsCleanly(String name, int sectorShift, int miniSectorShift) throws Exception {
		final byte[] ole = new byte[512];
		// MS-CFB signature: D0 CF 11 E0 A1 B1 1A E1
		ole[0] = (byte)0xD0;
		ole[1] = (byte)0xCF;
		ole[2] = (byte)0x11;
		ole[3] = (byte)0xE0;
		ole[4] = (byte)0xA1;
		ole[5] = (byte)0xB1;
		ole[6] = (byte)0x1A;
		ole[7] = (byte)0xE1;
		// uSectorShift (LE uint16 at 0x1e)
		ole[0x1e] = (byte)(sectorShift & 0xFF);
		ole[0x1f] = (byte)((sectorShift >> 8) & 0xFF);
		// uMiniSectorShift (LE uint16 at 0x20)
		ole[0x20] = (byte)(miniSectorShift & 0xFF);
		ole[0x21] = (byte)((miniSectorShift >> 8) & 0xFF);

		final File doc = new File(myContext.getCacheDir(), name);
		try (FileOutputStream fos = new FileOutputStream(doc)) {
			fos.write(ole);
		}
		try {
			final ZLPhysicalFile zlFile = new ZLPhysicalFile(doc);
			final FormatPlugin plugin = myPlugins.getPlugin(zlFile);
			assertNotNull("Expected DOC plugin", plugin);

			final Book book = new Book(-1, zlFile.getPath(), null, null, null);
			try {
				plugin.readMetainfo(book);
				BookModel.createModel(book, plugin);
			} catch (BookReadingException ignored) {
				// Expected graceful rejection
			}
		} finally {
			doc.delete();
		}
	}

	@Test
	public void malformedDocOleSectorShiftsRejectGracefullyWithoutCrash() throws Exception {
		verifyMalformedOleSectorShiftFailsCleanly("t10_ole_shift31.doc", 0x001F, 6);
		verifyMalformedOleSectorShiftFailsCleanly("t10_ole_shift24.doc", 0x0018, 6);
		verifyMalformedOleSectorShiftFailsCleanly("t10_ole_shift0.doc", 0x0000, 6);
	}
}
