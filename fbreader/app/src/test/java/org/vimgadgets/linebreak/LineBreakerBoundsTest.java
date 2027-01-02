package org.vimgadgets.linebreak;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * JVM unit tests for LineBreaker JNI bounds validation (T10 / F-NAT-05).
 */
public class LineBreakerBoundsTest {

	@Test
	public void validFullAndSubrangeBoundsPass() {
		assertTrue(LineBreakerBounds.validateCharArrayBounds("hello".toCharArray(), 0, 5, new byte[5]));
		assertTrue(LineBreakerBounds.validateCharArrayBounds("hello".toCharArray(), 2, 3, new byte[3]));
		assertTrue(LineBreakerBounds.validateStringBounds("hello", new byte[5]));
	}

	@Test
	public void zeroLengthIsNoOp() {
		assertFalse(LineBreakerBounds.validateCharArrayBounds("hello".toCharArray(), 5, 0, new byte[0]));
		assertFalse(LineBreakerBounds.validateCharArrayBounds(new char[0], 0, 0, new byte[0]));
		assertFalse(LineBreakerBounds.validateStringBounds("", new byte[0]));
	}

	@Test(expected = IllegalArgumentException.class)
	public void undersizedBreaksArrayForCharArrayThrows() {
		LineBreakerBounds.validateCharArrayBounds("hello".toCharArray(), 0, 5, new byte[4]);
	}

	@Test(expected = IllegalArgumentException.class)
	public void undersizedBreaksArrayForStringThrows() {
		LineBreakerBounds.validateStringBounds("hello", new byte[4]);
	}

	@Test(expected = IllegalArgumentException.class)
	public void offsetPlusLengthExceedingDataThrows() {
		LineBreakerBounds.validateCharArrayBounds("hello".toCharArray(), 3, 3, new byte[3]);
	}

	@Test(expected = IllegalArgumentException.class)
	public void integerOverflowOffsetPlusLengthThrows() {
		LineBreakerBounds.validateCharArrayBounds("hello".toCharArray(), Integer.MAX_VALUE, 2, new byte[2]);
	}

	@Test(expected = IllegalArgumentException.class)
	public void negativeOffsetThrows() {
		LineBreakerBounds.validateCharArrayBounds("hello".toCharArray(), -1, 2, new byte[2]);
	}

	@Test(expected = IllegalArgumentException.class)
	public void nullArraysThrow() {
		LineBreakerBounds.validateCharArrayBounds(null, 0, 0, new byte[0]);
	}
}
