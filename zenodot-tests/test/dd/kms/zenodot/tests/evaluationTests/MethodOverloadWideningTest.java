package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.util.Collection;

/* Auto generated unit test */

@RunWith(Parameterized.class)
public class MethodOverloadWideningTest extends EvaluationTest
{
	public MethodOverloadWideningTest(TestData testData) {
		super(testData);
	}

	@Parameterized.Parameters(name = "{0}")
	public static Collection<Object> getTestData() {
		TestClass testInstance = new TestClass();
		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder().testInstance(testInstance);

		testBuilder
			.addTest("getBooleanChar(bool)",	testInstance.getBooleanChar(testInstance.bool))
			.addTest("getBooleanChar(c)",	testInstance.getBooleanChar(testInstance.c))
			.addTest("getBooleanByte(bool)",	testInstance.getBooleanByte(testInstance.bool))
			.addTest("getBooleanByte(b)",	testInstance.getBooleanByte(testInstance.b))
			.addTest("getBooleanShort(bool)",	testInstance.getBooleanShort(testInstance.bool))
			.addTest("getBooleanShort(b)",	testInstance.getBooleanShort(testInstance.b))
			.addTest("getBooleanShort(s)",	testInstance.getBooleanShort(testInstance.s))
			.addTest("getBooleanInt(bool)",	testInstance.getBooleanInt(testInstance.bool))
			.addTest("getBooleanInt(c)",	testInstance.getBooleanInt(testInstance.c))
			.addTest("getBooleanInt(b)",	testInstance.getBooleanInt(testInstance.b))
			.addTest("getBooleanInt(s)",	testInstance.getBooleanInt(testInstance.s))
			.addTest("getBooleanInt(i)",	testInstance.getBooleanInt(testInstance.i))
			.addTest("getBooleanLong(bool)",	testInstance.getBooleanLong(testInstance.bool))
			.addTest("getBooleanLong(c)",	testInstance.getBooleanLong(testInstance.c))
			.addTest("getBooleanLong(b)",	testInstance.getBooleanLong(testInstance.b))
			.addTest("getBooleanLong(s)",	testInstance.getBooleanLong(testInstance.s))
			.addTest("getBooleanLong(i)",	testInstance.getBooleanLong(testInstance.i))
			.addTest("getBooleanLong(l)",	testInstance.getBooleanLong(testInstance.l))
			.addTest("getBooleanFloat(bool)",	testInstance.getBooleanFloat(testInstance.bool))
			.addTest("getBooleanFloat(c)",	testInstance.getBooleanFloat(testInstance.c))
			.addTest("getBooleanFloat(b)",	testInstance.getBooleanFloat(testInstance.b))
			.addTest("getBooleanFloat(s)",	testInstance.getBooleanFloat(testInstance.s))
			.addTest("getBooleanFloat(i)",	testInstance.getBooleanFloat(testInstance.i))
			.addTest("getBooleanFloat(l)",	testInstance.getBooleanFloat(testInstance.l))
			.addTest("getBooleanFloat(f)",	testInstance.getBooleanFloat(testInstance.f))
			.addTest("getBooleanDouble(bool)",	testInstance.getBooleanDouble(testInstance.bool))
			.addTest("getBooleanDouble(c)",	testInstance.getBooleanDouble(testInstance.c))
			.addTest("getBooleanDouble(b)",	testInstance.getBooleanDouble(testInstance.b))
			.addTest("getBooleanDouble(s)",	testInstance.getBooleanDouble(testInstance.s))
			.addTest("getBooleanDouble(i)",	testInstance.getBooleanDouble(testInstance.i))
			.addTest("getBooleanDouble(l)",	testInstance.getBooleanDouble(testInstance.l))
			.addTest("getBooleanDouble(f)",	testInstance.getBooleanDouble(testInstance.f))
			.addTest("getBooleanDouble(d)",	testInstance.getBooleanDouble(testInstance.d))
			.addTest("getCharByte(c)",	testInstance.getCharByte(testInstance.c))
			.addTest("getCharByte(b)",	testInstance.getCharByte(testInstance.b))
			.addTest("getCharShort(c)",	testInstance.getCharShort(testInstance.c))
			.addTest("getCharShort(b)",	testInstance.getCharShort(testInstance.b))
			.addTest("getCharShort(s)",	testInstance.getCharShort(testInstance.s))
			.addTest("getCharInt(c)",	testInstance.getCharInt(testInstance.c))
			.addTest("getCharInt(b)",	testInstance.getCharInt(testInstance.b))
			.addTest("getCharInt(s)",	testInstance.getCharInt(testInstance.s))
			.addTest("getCharInt(i)",	testInstance.getCharInt(testInstance.i))
			.addTest("getCharLong(c)",	testInstance.getCharLong(testInstance.c))
			.addTest("getCharLong(b)",	testInstance.getCharLong(testInstance.b))
			.addTest("getCharLong(s)",	testInstance.getCharLong(testInstance.s))
			.addTest("getCharLong(i)",	testInstance.getCharLong(testInstance.i))
			.addTest("getCharLong(l)",	testInstance.getCharLong(testInstance.l))
			.addTest("getCharFloat(c)",	testInstance.getCharFloat(testInstance.c))
			.addTest("getCharFloat(b)",	testInstance.getCharFloat(testInstance.b))
			.addTest("getCharFloat(s)",	testInstance.getCharFloat(testInstance.s))
			.addTest("getCharFloat(i)",	testInstance.getCharFloat(testInstance.i))
			.addTest("getCharFloat(l)",	testInstance.getCharFloat(testInstance.l))
			.addTest("getCharFloat(f)",	testInstance.getCharFloat(testInstance.f))
			.addTest("getCharDouble(c)",	testInstance.getCharDouble(testInstance.c))
			.addTest("getCharDouble(b)",	testInstance.getCharDouble(testInstance.b))
			.addTest("getCharDouble(s)",	testInstance.getCharDouble(testInstance.s))
			.addTest("getCharDouble(i)",	testInstance.getCharDouble(testInstance.i))
			.addTest("getCharDouble(l)",	testInstance.getCharDouble(testInstance.l))
			.addTest("getCharDouble(f)",	testInstance.getCharDouble(testInstance.f))
			.addTest("getCharDouble(d)",	testInstance.getCharDouble(testInstance.d))
			.addTest("getByteShort(b)",	testInstance.getByteShort(testInstance.b))
			.addTest("getByteShort(s)",	testInstance.getByteShort(testInstance.s))
			.addTest("getByteInt(c)",	testInstance.getByteInt(testInstance.c))
			.addTest("getByteInt(b)",	testInstance.getByteInt(testInstance.b))
			.addTest("getByteInt(s)",	testInstance.getByteInt(testInstance.s))
			.addTest("getByteInt(i)",	testInstance.getByteInt(testInstance.i))
			.addTest("getByteLong(c)",	testInstance.getByteLong(testInstance.c))
			.addTest("getByteLong(b)",	testInstance.getByteLong(testInstance.b))
			.addTest("getByteLong(s)",	testInstance.getByteLong(testInstance.s))
			.addTest("getByteLong(i)",	testInstance.getByteLong(testInstance.i))
			.addTest("getByteLong(l)",	testInstance.getByteLong(testInstance.l))
			.addTest("getByteFloat(c)",	testInstance.getByteFloat(testInstance.c))
			.addTest("getByteFloat(b)",	testInstance.getByteFloat(testInstance.b))
			.addTest("getByteFloat(s)",	testInstance.getByteFloat(testInstance.s))
			.addTest("getByteFloat(i)",	testInstance.getByteFloat(testInstance.i))
			.addTest("getByteFloat(l)",	testInstance.getByteFloat(testInstance.l))
			.addTest("getByteFloat(f)",	testInstance.getByteFloat(testInstance.f))
			.addTest("getByteDouble(c)",	testInstance.getByteDouble(testInstance.c))
			.addTest("getByteDouble(b)",	testInstance.getByteDouble(testInstance.b))
			.addTest("getByteDouble(s)",	testInstance.getByteDouble(testInstance.s))
			.addTest("getByteDouble(i)",	testInstance.getByteDouble(testInstance.i))
			.addTest("getByteDouble(l)",	testInstance.getByteDouble(testInstance.l))
			.addTest("getByteDouble(f)",	testInstance.getByteDouble(testInstance.f))
			.addTest("getByteDouble(d)",	testInstance.getByteDouble(testInstance.d))
			.addTest("getShortInt(c)",	testInstance.getShortInt(testInstance.c))
			.addTest("getShortInt(b)",	testInstance.getShortInt(testInstance.b))
			.addTest("getShortInt(s)",	testInstance.getShortInt(testInstance.s))
			.addTest("getShortInt(i)",	testInstance.getShortInt(testInstance.i))
			.addTest("getShortLong(c)",	testInstance.getShortLong(testInstance.c))
			.addTest("getShortLong(b)",	testInstance.getShortLong(testInstance.b))
			.addTest("getShortLong(s)",	testInstance.getShortLong(testInstance.s))
			.addTest("getShortLong(i)",	testInstance.getShortLong(testInstance.i))
			.addTest("getShortLong(l)",	testInstance.getShortLong(testInstance.l))
			.addTest("getShortFloat(c)",	testInstance.getShortFloat(testInstance.c))
			.addTest("getShortFloat(b)",	testInstance.getShortFloat(testInstance.b))
			.addTest("getShortFloat(s)",	testInstance.getShortFloat(testInstance.s))
			.addTest("getShortFloat(i)",	testInstance.getShortFloat(testInstance.i))
			.addTest("getShortFloat(l)",	testInstance.getShortFloat(testInstance.l))
			.addTest("getShortFloat(f)",	testInstance.getShortFloat(testInstance.f))
			.addTest("getShortDouble(c)",	testInstance.getShortDouble(testInstance.c))
			.addTest("getShortDouble(b)",	testInstance.getShortDouble(testInstance.b))
			.addTest("getShortDouble(s)",	testInstance.getShortDouble(testInstance.s))
			.addTest("getShortDouble(i)",	testInstance.getShortDouble(testInstance.i))
			.addTest("getShortDouble(l)",	testInstance.getShortDouble(testInstance.l))
			.addTest("getShortDouble(f)",	testInstance.getShortDouble(testInstance.f))
			.addTest("getShortDouble(d)",	testInstance.getShortDouble(testInstance.d))
			.addTest("getIntLong(c)",	testInstance.getIntLong(testInstance.c))
			.addTest("getIntLong(b)",	testInstance.getIntLong(testInstance.b))
			.addTest("getIntLong(s)",	testInstance.getIntLong(testInstance.s))
			.addTest("getIntLong(i)",	testInstance.getIntLong(testInstance.i))
			.addTest("getIntLong(l)",	testInstance.getIntLong(testInstance.l))
			.addTest("getIntFloat(c)",	testInstance.getIntFloat(testInstance.c))
			.addTest("getIntFloat(b)",	testInstance.getIntFloat(testInstance.b))
			.addTest("getIntFloat(s)",	testInstance.getIntFloat(testInstance.s))
			.addTest("getIntFloat(i)",	testInstance.getIntFloat(testInstance.i))
			.addTest("getIntFloat(l)",	testInstance.getIntFloat(testInstance.l))
			.addTest("getIntFloat(f)",	testInstance.getIntFloat(testInstance.f))
			.addTest("getIntDouble(c)",	testInstance.getIntDouble(testInstance.c))
			.addTest("getIntDouble(b)",	testInstance.getIntDouble(testInstance.b))
			.addTest("getIntDouble(s)",	testInstance.getIntDouble(testInstance.s))
			.addTest("getIntDouble(i)",	testInstance.getIntDouble(testInstance.i))
			.addTest("getIntDouble(l)",	testInstance.getIntDouble(testInstance.l))
			.addTest("getIntDouble(f)",	testInstance.getIntDouble(testInstance.f))
			.addTest("getIntDouble(d)",	testInstance.getIntDouble(testInstance.d))
			.addTest("getLongFloat(c)",	testInstance.getLongFloat(testInstance.c))
			.addTest("getLongFloat(b)",	testInstance.getLongFloat(testInstance.b))
			.addTest("getLongFloat(s)",	testInstance.getLongFloat(testInstance.s))
			.addTest("getLongFloat(i)",	testInstance.getLongFloat(testInstance.i))
			.addTest("getLongFloat(l)",	testInstance.getLongFloat(testInstance.l))
			.addTest("getLongFloat(f)",	testInstance.getLongFloat(testInstance.f))
			.addTest("getLongDouble(c)",	testInstance.getLongDouble(testInstance.c))
			.addTest("getLongDouble(b)",	testInstance.getLongDouble(testInstance.b))
			.addTest("getLongDouble(s)",	testInstance.getLongDouble(testInstance.s))
			.addTest("getLongDouble(i)",	testInstance.getLongDouble(testInstance.i))
			.addTest("getLongDouble(l)",	testInstance.getLongDouble(testInstance.l))
			.addTest("getLongDouble(f)",	testInstance.getLongDouble(testInstance.f))
			.addTest("getLongDouble(d)",	testInstance.getLongDouble(testInstance.d))
			.addTest("getFloatDouble(c)",	testInstance.getFloatDouble(testInstance.c))
			.addTest("getFloatDouble(b)",	testInstance.getFloatDouble(testInstance.b))
			.addTest("getFloatDouble(s)",	testInstance.getFloatDouble(testInstance.s))
			.addTest("getFloatDouble(i)",	testInstance.getFloatDouble(testInstance.i))
			.addTest("getFloatDouble(l)",	testInstance.getFloatDouble(testInstance.l))
			.addTest("getFloatDouble(f)",	testInstance.getFloatDouble(testInstance.f))
			.addTest("getFloatDouble(d)",	testInstance.getFloatDouble(testInstance.d));

		testBuilder
			.addTestWithError("getBooleanChar(b)")
			.addTestWithError("getBooleanChar(s)")
			.addTestWithError("getBooleanChar(i)")
			.addTestWithError("getBooleanChar(l)")
			.addTestWithError("getBooleanChar(f)")
			.addTestWithError("getBooleanChar(d)")
			.addTestWithError("getBooleanByte(c)")
			.addTestWithError("getBooleanByte(s)")
			.addTestWithError("getBooleanByte(i)")
			.addTestWithError("getBooleanByte(l)")
			.addTestWithError("getBooleanByte(f)")
			.addTestWithError("getBooleanByte(d)")
			.addTestWithError("getBooleanShort(c)")
			.addTestWithError("getBooleanShort(i)")
			.addTestWithError("getBooleanShort(l)")
			.addTestWithError("getBooleanShort(f)")
			.addTestWithError("getBooleanShort(d)")
			.addTestWithError("getBooleanInt(l)")
			.addTestWithError("getBooleanInt(f)")
			.addTestWithError("getBooleanInt(d)")
			.addTestWithError("getBooleanLong(f)")
			.addTestWithError("getBooleanLong(d)")
			.addTestWithError("getBooleanFloat(d)")
			.addTestWithError("getCharByte(bool)")
			.addTestWithError("getCharByte(s)")
			.addTestWithError("getCharByte(i)")
			.addTestWithError("getCharByte(l)")
			.addTestWithError("getCharByte(f)")
			.addTestWithError("getCharByte(d)")
			.addTestWithError("getCharShort(bool)")
			.addTestWithError("getCharShort(i)")
			.addTestWithError("getCharShort(l)")
			.addTestWithError("getCharShort(f)")
			.addTestWithError("getCharShort(d)")
			.addTestWithError("getCharInt(bool)")
			.addTestWithError("getCharInt(l)")
			.addTestWithError("getCharInt(f)")
			.addTestWithError("getCharInt(d)")
			.addTestWithError("getCharLong(bool)")
			.addTestWithError("getCharLong(f)")
			.addTestWithError("getCharLong(d)")
			.addTestWithError("getCharFloat(bool)")
			.addTestWithError("getCharFloat(d)")
			.addTestWithError("getCharDouble(bool)")
			.addTestWithError("getByteShort(bool)")
			.addTestWithError("getByteShort(c)")
			.addTestWithError("getByteShort(i)")
			.addTestWithError("getByteShort(l)")
			.addTestWithError("getByteShort(f)")
			.addTestWithError("getByteShort(d)")
			.addTestWithError("getByteInt(bool)")
			.addTestWithError("getByteInt(l)")
			.addTestWithError("getByteInt(f)")
			.addTestWithError("getByteInt(d)")
			.addTestWithError("getByteLong(bool)")
			.addTestWithError("getByteLong(f)")
			.addTestWithError("getByteLong(d)")
			.addTestWithError("getByteFloat(bool)")
			.addTestWithError("getByteFloat(d)")
			.addTestWithError("getByteDouble(bool)")
			.addTestWithError("getShortInt(bool)")
			.addTestWithError("getShortInt(l)")
			.addTestWithError("getShortInt(f)")
			.addTestWithError("getShortInt(d)")
			.addTestWithError("getShortLong(bool)")
			.addTestWithError("getShortLong(f)")
			.addTestWithError("getShortLong(d)")
			.addTestWithError("getShortFloat(bool)")
			.addTestWithError("getShortFloat(d)")
			.addTestWithError("getShortDouble(bool)")
			.addTestWithError("getIntLong(bool)")
			.addTestWithError("getIntLong(f)")
			.addTestWithError("getIntLong(d)")
			.addTestWithError("getIntFloat(bool)")
			.addTestWithError("getIntFloat(d)")
			.addTestWithError("getIntDouble(bool)")
			.addTestWithError("getLongFloat(bool)")
			.addTestWithError("getLongFloat(d)")
			.addTestWithError("getLongDouble(bool)")
			.addTestWithError("getFloatDouble(bool)");

		return testBuilder.build();
	}

	private static class TestClass
	{
		private final boolean	bool	= true;
		private final char		c		= 'c';
		private final byte		b		= 1;
		private final short		s		= 2;
		private final int		i		= 3;
		private final long		l		= 4L;
		private final float		f		= 5f;
		private final double	d		= 6d;

		private boolean getBooleanChar(boolean bool) { return bool; }
		private char getBooleanChar(char c) { return c; }

		private boolean getBooleanByte(boolean bool) { return bool; }
		private byte getBooleanByte(byte b) { return b; }

		private boolean getBooleanShort(boolean bool) { return bool; }
		private short getBooleanShort(short s) { return s; }

		private boolean getBooleanInt(boolean bool) { return bool; }
		private int getBooleanInt(int i) { return i; }

		private boolean getBooleanLong(boolean bool) { return bool; }
		private long getBooleanLong(long l) { return l; }

		private boolean getBooleanFloat(boolean bool) { return bool; }
		private float getBooleanFloat(float f) { return f; }

		private boolean getBooleanDouble(boolean bool) { return bool; }
		private double getBooleanDouble(double d) { return d; }

		private char getCharByte(char c) { return c; }
		private byte getCharByte(byte b) { return b; }

		private char getCharShort(char c) { return c; }
		private short getCharShort(short s) { return s; }

		private char getCharInt(char c) { return c; }
		private int getCharInt(int i) { return i; }

		private char getCharLong(char c) { return c; }
		private long getCharLong(long l) { return l; }

		private char getCharFloat(char c) { return c; }
		private float getCharFloat(float f) { return f; }

		private char getCharDouble(char c) { return c; }
		private double getCharDouble(double d) { return d; }

		private byte getByteShort(byte b) { return b; }
		private short getByteShort(short s) { return s; }

		private byte getByteInt(byte b) { return b; }
		private int getByteInt(int i) { return i; }

		private byte getByteLong(byte b) { return b; }
		private long getByteLong(long l) { return l; }

		private byte getByteFloat(byte b) { return b; }
		private float getByteFloat(float f) { return f; }

		private byte getByteDouble(byte b) { return b; }
		private double getByteDouble(double d) { return d; }

		private short getShortInt(short s) { return s; }
		private int getShortInt(int i) { return i; }

		private short getShortLong(short s) { return s; }
		private long getShortLong(long l) { return l; }

		private short getShortFloat(short s) { return s; }
		private float getShortFloat(float f) { return f; }

		private short getShortDouble(short s) { return s; }
		private double getShortDouble(double d) { return d; }

		private int getIntLong(int i) { return i; }
		private long getIntLong(long l) { return l; }

		private int getIntFloat(int i) { return i; }
		private float getIntFloat(float f) { return f; }

		private int getIntDouble(int i) { return i; }
		private double getIntDouble(double d) { return d; }

		private long getLongFloat(long l) { return l; }
		private float getLongFloat(float f) { return f; }

		private long getLongDouble(long l) { return l; }
		private double getLongDouble(double d) { return d; }

		private float getFloatDouble(float f) { return f; }
		private double getFloatDouble(double d) { return d; }
	}
}
