package org.amse.ys.zip;

import java.io.*;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

// aplicatii.romanesti: retired libDeflatingDecompressor-v3.so JNI in favor of thread-safe java.util.zip.Inflater(true) (T12)
class DeflatingDecompressor extends Decompressor {
	// common variables
	private MyBufferedInputStream myStream;
	private int myCompressedAvailable;
	private int myAvailable;

	private static final int IN_BUFFER_SIZE = 2048;
	private static final int OUT_BUFFER_SIZE = 32768;
	private static final byte[] DUMMY_INPUT = new byte[] { 0 };

	private final byte[] myInBuffer = new byte[IN_BUFFER_SIZE];
	private final byte[] myOutBuffer = new byte[OUT_BUFFER_SIZE];
	private int myOutBufferOffset;
	private int myOutBufferLength;

	private Inflater myInflater;
	private boolean myDummyByteFed;

	public DeflatingDecompressor(MyBufferedInputStream inputStream, LocalFileHeader header) {
		super();
		reset(inputStream, header);
	}

	void reset(MyBufferedInputStream inputStream, LocalFileHeader header) {
		endInflating();

		myStream = inputStream;
		myCompressedAvailable = header.CompressedSize;
		if (myCompressedAvailable <= 0) {
			myCompressedAvailable = Integer.MAX_VALUE;
		}
		myAvailable = header.UncompressedSize;
		if (myAvailable <= 0) {
			myAvailable = Integer.MAX_VALUE;
		}

		myOutBufferOffset = OUT_BUFFER_SIZE;
		myOutBufferLength = 0;
		myDummyByteFed = false;

		myInflater = new Inflater(true);
	}

	void endInflating() {
		if (myInflater != null) {
			myInflater.end();
			myInflater = null;
		}
	}

	void release() {
		endInflating();
		myStream = null;
	}

	@Override
	public int available() {
		return myAvailable;
	}

	@Override
	public int read(byte[] b, int off, int len) throws IOException {
		if (myAvailable <= 0) {
			return -1;
		}
		if (len > myAvailable) {
			len = myAvailable;
		}
		for (int toFill = len; toFill > 0; ) {
			if (myOutBufferLength == 0) {
				fillOutBuffer();
			}
			if (myOutBufferLength == 0) {
				len -= toFill;
				break;
			}
			final int ready = (toFill < myOutBufferLength) ? toFill : myOutBufferLength;
			if (b != null) {
				System.arraycopy(myOutBuffer, myOutBufferOffset, b, off, ready);
			}
			off += ready;
			myOutBufferOffset += ready;
			toFill -= ready;
			myOutBufferLength -= ready;
		}
		if (len > 0) {
			myAvailable -= len;
			return len;
		} else {
			myAvailable = 0;
			return -1;
		}
	}

	@Override
	public int read() throws IOException {
		if (myAvailable <= 0) {
			return -1;
		}
		if (myOutBufferLength == 0) {
			fillOutBuffer();
		}
		if (myOutBufferLength == 0) {
			myAvailable = 0;
			return -1;
		}
		--myAvailable;
		--myOutBufferLength;
		return myOutBuffer[myOutBufferOffset++] & 0xFF;
	}

	private void fillOutBuffer() throws IOException {
		if (myInflater == null) {
			return;
		}

		while (myOutBufferLength == 0) {
			if (myInflater.needsInput()) {
				if (myDummyByteFed) {
					endInflating();
					throw new ZipException("Unexpected end of compressed zip stream at offset " + myStream.offset());
				}
				final int toRead = (myCompressedAvailable < IN_BUFFER_SIZE) ? myCompressedAvailable : IN_BUFFER_SIZE;
				final int readLen = (toRead > 0) ? myStream.read(myInBuffer, 0, toRead) : -1;
				if (readLen <= 0) {
					myCompressedAvailable = 0;
					myDummyByteFed = true;
					myInflater.setInput(DUMMY_INPUT, 0, 1);
				} else {
					if (readLen < toRead) {
						myCompressedAvailable = 0;
					} else {
						myCompressedAvailable -= readLen;
					}
					myInflater.setInput(myInBuffer, 0, readLen);
				}
			}

			final int out;
			try {
				out = myInflater.inflate(myOutBuffer, 0, OUT_BUFFER_SIZE);
			} catch (DataFormatException e) {
				endInflating();
				throw new ZipException("Cannot inflate zip-compressed block at offset " + myStream.offset() + ": " + e.getMessage());
			}

			if (myInflater.needsDictionary()) {
				endInflating();
				throw new ZipException("Zip stream unexpectedly requires preset dictionary");
			}

			myOutBufferOffset = 0;
			myOutBufferLength = out;

			if (myInflater.finished()) {
				final int remaining = myInflater.getRemaining();
				final int unusedFromStream = myDummyByteFed ? Math.max(0, remaining - 1) : remaining;
				endInflating();
				if (unusedFromStream > 0) {
					myStream.backSkip(unusedFromStream);
				}
				break;
			}
		}
	}
}
