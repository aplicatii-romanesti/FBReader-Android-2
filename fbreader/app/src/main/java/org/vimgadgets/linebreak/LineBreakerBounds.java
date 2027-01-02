package org.vimgadgets.linebreak;

// aplicatii.romanesti: pure-Java JNI boundary validator for LineBreaker (T10 / F-NAT-05)
final class LineBreakerBounds {
	private LineBreakerBounds() {
	}

	/**
	 * Validates array bounds before crossing into native LineBreak-v2.
	 * @return true if non-empty work should proceed, false if length == 0 (no-op).
	 * @throws IllegalArgumentException if arguments are null or out of bounds.
	 */
	static boolean validateCharArrayBounds(char[] data, int offset, int length, byte[] breaks) {
		if (data == null || breaks == null) {
			throw new IllegalArgumentException("data and breaks must not be null");
		}
		if (offset < 0 || length < 0 || offset > data.length - length || breaks.length < length) {
			throw new IllegalArgumentException(
				"Invalid line break bounds: offset=" + offset + ", length=" + length
					+ ", data.length=" + data.length + ", breaks.length=" + breaks.length
			);
		}
		return length > 0;
	}

	/**
	 * Validates String/breaks bounds before crossing into native LineBreak-v2.
	 * @return true if non-empty work should proceed, false if string is empty (no-op).
	 * @throws IllegalArgumentException if arguments are null or breaks is undersized.
	 */
	static boolean validateStringBounds(String data, byte[] breaks) {
		if (data == null || breaks == null) {
			throw new IllegalArgumentException("data and breaks must not be null");
		}
		final int length = data.length();
		if (breaks.length < length) {
			throw new IllegalArgumentException(
				"Invalid line break bounds: string.length=" + length + ", breaks.length=" + breaks.length
			);
		}
		return length > 0;
	}
}
