package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.eval.Scope;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScopeTest
{
	/**
	 * A variable can be {@code null}. It still hides the outer one.
	 */
	@Test
	void testNull() {
		Scope<Object> outer = new Scope<>();
		outer.declare("x", 1);
		Scope<Object> inner = outer.createChild();
		assertEquals(1, inner.lookup("x"));
		inner.declare("x", null);
		assertNull(inner.lookup("x"));
		assertEquals(1, outer.lookup("x"));
	}

	@Test
	void testIsDeclared() {
		Scope<Object> outer = new Scope<>();
		outer.declare("x", null);
		Scope<Object> inner = outer.createChild();
		assertTrue(inner.isDeclared("x"));
		assertFalse(inner.isDeclaredLocally("x"));
		assertFalse(inner.isDeclared("y"));
	}
}
