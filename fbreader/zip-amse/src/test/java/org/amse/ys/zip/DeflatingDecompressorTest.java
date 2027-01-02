package org.amse.ys.zip;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class DeflatingDecompressorTest {

	private static byte[] sha256(byte[] data) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(data);
		} catch (NoSuchAlgorithmException e) {
			throw new AssertionError(e);
		}
	}

	private static byte[] readAllBytes(InputStream is) throws IOException {
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		final byte[] buf = new byte[4096];
		int n;
		while ((n = is.read(buf)) != -1) {
			out.write(buf, 0, n);
		}
		return out.toByteArray();
	}

	private static byte[] readAllSingleBytes(InputStream is) throws IOException {
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		int b;
		while ((b = is.read()) != -1) {
			assertTrue("Single-byte read() must return unsigned 0..255", b >= 0 && b <= 255);
			out.write(b);
		}
		return out.toByteArray();
	}

	private static byte[] buildTestArchive(Map<String, byte[]> entries, boolean useDataDescriptors) throws IOException {
		final ByteArrayOutputStream baos = new ByteArrayOutputStream();
		try (ZipOutputStream zos = new ZipOutputStream(baos)) {
			for (Map.Entry<String, byte[]> e : entries.entrySet()) {
				final String name = e.getKey();
				final byte[] payload = e.getValue();
				final ZipEntry ze = new ZipEntry(name);
				if ("mimetype".equals(name)) {
					ze.setMethod(ZipEntry.STORED);
					ze.setSize(payload.length);
					ze.setCompressedSize(payload.length);
					final CRC32 crc = new CRC32();
					crc.update(payload);
					ze.setCrc(crc.getValue());
				} else {
					ze.setMethod(ZipEntry.DEFLATED);
					if (!useDataDescriptors) {
						ze.setSize(payload.length);
					}
				}
				zos.putNextEntry(ze);
				zos.write(payload);
				zos.closeEntry();
			}
		}
		return baos.toByteArray();
	}

	private static Map<String, byte[]> createMixedEntries() {
		final Map<String, byte[]> entries = new LinkedHashMap<String, byte[]>();
		entries.put("mimetype", "application/epub+zip".getBytes(StandardCharsets.UTF_8));

		final StringBuilder xhtml = new StringBuilder();
		for (int i = 0; i < 6000; ++i) {
			xhtml.append("<p>Rugăciune și citire nr. ").append(i).append(" — &nbsp; Sfânta Liturghie</p>\n");
		}
		entries.put("OEBPS/ch1.xhtml", xhtml.toString().getBytes(StandardCharsets.UTF_8));

		// High-byte values (0x80..0xFF) to verify unsigned single-byte read()
		final byte[] allByteValues = new byte[256];
		for (int i = 0; i < 256; ++i) {
			allByteValues[i] = (byte)i;
		}
		entries.put("OEBPS/Images/HowTO.png", allByteValues);

		// 128 KB incompressible random payload
		final byte[] randomData = new byte[128 * 1024];
		new Random(42L).nextBytes(randomData);
		entries.put("OEBPS/random.bin", randomData);

		// 0-byte empty deflated entry
		entries.put("OEBPS/empty.txt", new byte[0]);

		return entries;
	}

	@Test
	public void multiEntryArchiveMatchesStandardZipInputStream() throws Exception {
		final Map<String, byte[]> expected = createMixedEntries();
		final byte[] zipBytes = buildTestArchive(expected, true);

		// Reference hashes via standard java.util.zip.ZipInputStream
		final Map<String, byte[]> jdkHashes = new LinkedHashMap<String, byte[]>();
		try (java.util.zip.ZipInputStream zis = new java.util.zip.ZipInputStream(new ByteArrayInputStream(zipBytes))) {
			ZipEntry ze;
			while ((ze = zis.getNextEntry()) != null) {
				jdkHashes.put(ze.getName(), sha256(readAllBytes(zis)));
			}
		}

		final ZipFile zipFile = new ZipFile(() -> new ByteArrayInputStream(zipBytes));
		assertEquals(expected.size(), zipFile.headers().size());

		for (Map.Entry<String, byte[]> entry : expected.entrySet()) {
			final String name = entry.getKey();
			assertTrue("Entry should exist: " + name, zipFile.entryExists(name));
			assertEquals("Entry size mismatch: " + name, entry.getValue().length, zipFile.getEntrySize(name));

			final byte[] actual;
			try (InputStream is = zipFile.getInputStream(name)) {
				actual = readAllBytes(is);
			}
			assertArrayEquals("SHA-256 mismatch vs JDK ZipInputStream for " + name, jdkHashes.get(name), sha256(actual));
			assertArrayEquals("Payload mismatch for " + name, entry.getValue(), actual);
		}

		// Also verify single-byte read() handles 0xFF (255) without treating it as EOF (-1)
		try (InputStream is = zipFile.getInputStream("OEBPS/Images/HowTO.png")) {
			assertArrayEquals(expected.get("OEBPS/Images/HowTO.png"), readAllSingleBytes(is));
		}
	}

	@Test
	public void twentyFourConcurrentStreamsAcrossTwelveThreadsSucceed() throws Exception {
		final Map<String, byte[]> expected = createMixedEntries();
		final byte[] zipBytes = buildTestArchive(expected, true);
		final byte[] expectedXhtmlHash = sha256(expected.get("OEBPS/ch1.xhtml"));
		final byte[] expectedRandomHash = sha256(expected.get("OEBPS/random.bin"));

		final int streamCount = 24;
		final int threadCount = 12;
		final ZipFile zipFile = new ZipFile(() -> new ByteArrayInputStream(zipBytes));
		// Pre-read headers once before parallel open
		assertFalse(zipFile.headers().isEmpty());

		// Open all 24 InputStreams simultaneously (exceeding the legacy 10-slot static JNI array)
		final List<InputStream> openStreams = new ArrayList<InputStream>(streamCount);
		final List<byte[]> expectedHashes = new ArrayList<byte[]>(streamCount);
		for (int i = 0; i < streamCount; ++i) {
			final String target = (i % 2 == 0) ? "OEBPS/ch1.xhtml" : "OEBPS/random.bin";
			openStreams.add(zipFile.getInputStream(target));
			expectedHashes.add((i % 2 == 0) ? expectedXhtmlHash : expectedRandomHash);
		}

		final ExecutorService pool = Executors.newFixedThreadPool(threadCount);
		final CyclicBarrier barrier = new CyclicBarrier(threadCount);
		try {
			final List<Future<Void>> futures = new ArrayList<Future<Void>>(threadCount);
			for (int t = 0; t < threadCount; ++t) {
				final int first = t * 2;
				final int second = first + 1;
				futures.add(pool.submit((Callable<Void>)() -> {
					barrier.await();
					for (int idx : new int[] { first, second }) {
						try (InputStream is = openStreams.get(idx)) {
							final byte[] data = readAllBytes(is);
							assertArrayEquals("Concurrent stream #" + idx + " SHA-256 mismatch", expectedHashes.get(idx), sha256(data));
						}
					}
					return null;
				}));
			}
			for (Future<Void> f : futures) {
				f.get();
			}
		} finally {
			pool.shutdownNow();
			for (InputStream is : openStreams) {
				try {
					is.close();
				} catch (IOException ignored) {
				}
			}
		}
	}

	@Test
	public void corruptedAndTruncatedDeflateEntriesThrowCleanIOException() throws Exception {
		final Map<String, byte[]> entries = new LinkedHashMap<String, byte[]>();
		entries.put("OEBPS/doc.txt", "Repeated text to compress nicely. ".repeat(200).getBytes(StandardCharsets.UTF_8));
		final byte[] validZip = buildTestArchive(entries, false);

		// Locate entry data offset via ZipFile
		final ZipFile probe = new ZipFile(() -> new ByteArrayInputStream(validZip));
		final LocalFileHeader hdr = probe.getHeader("OEBPS/doc.txt");

		// 1. Corrupt compressed payload bytes -> must throw IOException/ZipException
		final byte[] corruptedZip = validZip.clone();
		for (int i = hdr.DataOffset; i < Math.min(corruptedZip.length, hdr.DataOffset + 16); ++i) {
			corruptedZip[i] ^= (byte)0xFF;
		}
		final ZipFile badZip = new ZipFile(() -> new ByteArrayInputStream(corruptedZip));
		try (InputStream is = badZip.getInputStream("OEBPS/doc.txt")) {
			readAllBytes(is);
			fail("Expected IOException for corrupted deflate stream");
		} catch (IOException expected) {
			assertTrue(expected.getMessage() != null && !expected.getMessage().isEmpty());
		}

		// 2. Truncated compressed stream -> must throw IOException, never hang
		final byte[] truncatedZip = new byte[hdr.DataOffset + 4];
		System.arraycopy(validZip, 0, truncatedZip, 0, truncatedZip.length);
		final ZipFile truncZip = new ZipFile(() -> new ByteArrayInputStream(truncatedZip));
		try (InputStream is = truncZip.getInputStream("OEBPS/doc.txt")) {
			readAllBytes(is);
			fail("Expected IOException for truncated deflate stream");
		} catch (IOException expected) {
			assertTrue(expected.getMessage() != null && !expected.getMessage().isEmpty());
		}
	}

	@Test
	public void bundledIntroRoEpubReadsAllEntriesWithExactSizes() throws Exception {
		// Resolve fbreader/app/src/main/assets/data/intro/intro-ro.epub relative to module dir
		File epub = new File("../app/src/main/assets/data/intro/intro-ro.epub");
		if (!epub.isFile()) {
			epub = new File("fbreader/app/src/main/assets/data/intro/intro-ro.epub");
		}
		assertTrue("Bundled intro-ro.epub not found at " + epub.getAbsolutePath(), epub.isFile());

		final ZipFile zipFile = new ZipFile(epub);
		assertTrue("Expected META-INF/container.xml", zipFile.entryExists("META-INF/container.xml"));

		int entryCount = 0;
		for (LocalFileHeader header : zipFile.headers()) {
			if (header.FileName == null || header.FileName.endsWith("/")) {
				continue;
			}
			entryCount++;
			try (InputStream is = zipFile.getInputStream(header.FileName)) {
				final byte[] content = readAllBytes(is);
				assertEquals("Byte count mismatch for " + header.FileName, header.UncompressedSize, content.length);
			}
		}
		assertTrue("Expected multiple entries in intro-ro.epub", entryCount >= 4);
	}
}
