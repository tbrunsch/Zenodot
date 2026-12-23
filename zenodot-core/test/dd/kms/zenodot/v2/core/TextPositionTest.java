package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.parser.TextPosition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TextPositionTest
{
	@Test
	void testLineEnds() {
		assertEquals("line 1, column 1", TextPosition.of("", 0).toString());
		assertEquals("line 1, column 3", TextPosition.of("ab\nc", 2).toString());
		assertEquals("line 2, column 1", TextPosition.of("ab\nc", 3).toString());
		assertEquals("line 2, column 2", TextPosition.of("ab\r\nc", 5).toString());
		assertEquals("line 3, column 1", TextPosition.of("\r\rc", 2).toString());
		assertThrows(IllegalArgumentException.class, () -> TextPosition.of("ab", 3));
	}
}
