package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.common.ResettableTestClass;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.util.ArrayList;
import java.util.Collection;

import static org.junit.runners.Parameterized.Parameters;

/* Auto generated unit test */

@RunWith(Parameterized.class)
public class UnaryOperatorAllPermutationsTest extends EvaluationTest
{
	public UnaryOperatorAllPermutationsTest(TestData testData) {
		super(testData);
	}

	@Parameters(name = "{0}")
	public static Collection<Object> getTestData() {
		TestClass testInstance = new TestClass();
		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder().testInstance(testInstance);

		collectTestDataForPrefixOperatorsWithAssignment(testBuilder, testInstance);
		collectTestDataForSignOperators(testBuilder, testInstance);
		collectTestDataForNegationOperators(testBuilder, testInstance);

		return testBuilder.build();
	}

	private static void collectTestDataForPrefixOperatorsWithAssignment(EvaluationTestBuilder testBuilder, TestClass testInstance) {
		testBuilder
			.addTest("++cAssignable",	++testInstance.cAssignable)
			.addTest("++CASSIGNABLE",	++testInstance.CASSIGNABLE)
			.addTest("++bAssignable",	++testInstance.bAssignable)
			.addTest("++BASSIGNABLE",	++testInstance.BASSIGNABLE)
			.addTest("++sAssignable",	++testInstance.sAssignable)
			.addTest("++SASSIGNABLE",	++testInstance.SASSIGNABLE)
			.addTest("++iAssignable",	++testInstance.iAssignable)
			.addTest("++IASSIGNABLE",	++testInstance.IASSIGNABLE)
			.addTest("++lAssignable",	++testInstance.lAssignable)
			.addTest("++LASSIGNABLE",	++testInstance.LASSIGNABLE)
			.addTest("++fAssignable",	++testInstance.fAssignable)
			.addTest("++FASSIGNABLE",	++testInstance.FASSIGNABLE)
			.addTest("++dAssignable",	++testInstance.dAssignable)
			.addTest("++DASSIGNABLE",	++testInstance.DASSIGNABLE)
		;

		testBuilder
			.addTest("--cAssignable",	--testInstance.cAssignable)
			.addTest("--CASSIGNABLE",	--testInstance.CASSIGNABLE)
			.addTest("--bAssignable",	--testInstance.bAssignable)
			.addTest("--BASSIGNABLE",	--testInstance.BASSIGNABLE)
			.addTest("--sAssignable",	--testInstance.sAssignable)
			.addTest("--SASSIGNABLE",	--testInstance.SASSIGNABLE)
			.addTest("--iAssignable",	--testInstance.iAssignable)
			.addTest("--IASSIGNABLE",	--testInstance.IASSIGNABLE)
			.addTest("--lAssignable",	--testInstance.lAssignable)
			.addTest("--LASSIGNABLE",	--testInstance.LASSIGNABLE)
			.addTest("--fAssignable",	--testInstance.fAssignable)
			.addTest("--FASSIGNABLE",	--testInstance.FASSIGNABLE)
			.addTest("--dAssignable",	--testInstance.dAssignable)
			.addTest("--DASSIGNABLE",	--testInstance.DASSIGNABLE)
		;


		testBuilder
			.addTestWithError("++boolAssignable")
			.addTestWithError("++BOOLASSIGNABLE")
			.addTestWithError("++strAssignable")
			.addTestWithError("++oAssignable")
		;

		testBuilder
			.addTestWithError("--boolAssignable")
			.addTestWithError("--BOOLASSIGNABLE")
			.addTestWithError("--strAssignable")
			.addTestWithError("--oAssignable")
		;

	}

	private static void collectTestDataForSignOperators(EvaluationTestBuilder testBuilder, TestClass testInstance) {
		testBuilder
			.addTest("+c",	+testInstance.c)
			.addTest("+C",	+testInstance.C)
			.addTest("+b",	+testInstance.b)
			.addTest("+B",	+testInstance.B)
			.addTest("+s",	+testInstance.s)
			.addTest("+S",	+testInstance.S)
			.addTest("+i",	+testInstance.i)
			.addTest("+I",	+testInstance.I)
			.addTest("+l",	+testInstance.l)
			.addTest("+L",	+testInstance.L)
			.addTest("+f",	+testInstance.f)
			.addTest("+F",	+testInstance.F)
			.addTest("+d",	+testInstance.d)
			.addTest("+D",	+testInstance.D)
		;

		testBuilder
			.addTest("-c",	-testInstance.c)
			.addTest("-C",	-testInstance.C)
			.addTest("-b",	-testInstance.b)
			.addTest("-B",	-testInstance.B)
			.addTest("-s",	-testInstance.s)
			.addTest("-S",	-testInstance.S)
			.addTest("-i",	-testInstance.i)
			.addTest("-I",	-testInstance.I)
			.addTest("-l",	-testInstance.l)
			.addTest("-L",	-testInstance.L)
			.addTest("-f",	-testInstance.f)
			.addTest("-F",	-testInstance.F)
			.addTest("-d",	-testInstance.d)
			.addTest("-D",	-testInstance.D)
		;


		testBuilder
			.addTestWithError("+bool")
			.addTestWithError("+BOOL")
			.addTestWithError("+str")
			.addTestWithError("+o")
		;

		testBuilder
			.addTestWithError("-bool")
			.addTestWithError("-BOOL")
			.addTestWithError("-str")
			.addTestWithError("-o")
		;

	}

	private static void collectTestDataForNegationOperators(EvaluationTestBuilder testBuilder, TestClass testInstance) {
		testBuilder
			.addTest("!bool",	!testInstance.bool)
			.addTest("!BOOL",	!testInstance.BOOL)
		;

		testBuilder
			.addTest("~c",	~testInstance.c)
			.addTest("~C",	~testInstance.C)
			.addTest("~b",	~testInstance.b)
			.addTest("~B",	~testInstance.B)
			.addTest("~s",	~testInstance.s)
			.addTest("~S",	~testInstance.S)
			.addTest("~i",	~testInstance.i)
			.addTest("~I",	~testInstance.I)
			.addTest("~l",	~testInstance.l)
			.addTest("~L",	~testInstance.L)
		;


		testBuilder
			.addTestWithError("!c")
			.addTestWithError("!C")
			.addTestWithError("!b")
			.addTestWithError("!B")
			.addTestWithError("!s")
			.addTestWithError("!S")
			.addTestWithError("!i")
			.addTestWithError("!I")
			.addTestWithError("!l")
			.addTestWithError("!L")
			.addTestWithError("!f")
			.addTestWithError("!F")
			.addTestWithError("!d")
			.addTestWithError("!D")
			.addTestWithError("!str")
			.addTestWithError("!o")
		;

		testBuilder
			.addTestWithError("~bool")
			.addTestWithError("~BOOL")
			.addTestWithError("~f")
			.addTestWithError("~F")
			.addTestWithError("~d")
			.addTestWithError("~D")
			.addTestWithError("~str")
			.addTestWithError("~o")
		;

	}

	private static class TestClass implements ResettableTestClass
	{
		final boolean	bool = false;
		final char		c = 51;
		final byte		b = 43;
		final short		s = 21;
		final int		i = 67;
		final long		l = 35;
		final float		f = 27.3f;
		final double	d = 42.7;
		final Boolean	BOOL = bool;
		final Character	C = c;
		final Byte		B = b;
		final Short		S = s;
		final Integer	I = i;
		final Long		L = l;
		final Float		F = f;
		final Double	D = d;
		final String	str = "s1";
		final Object	o = new ArrayList<>();

		boolean		boolAssignable;
		char		cAssignable;
		byte		bAssignable;
		short		sAssignable;
		int			iAssignable;
		long		lAssignable;
		float		fAssignable;
		double		dAssignable;
		Boolean		BOOLASSIGNABLE;
		Character	CASSIGNABLE;
		Byte		BASSIGNABLE;
		Short		SASSIGNABLE;
		Integer		IASSIGNABLE;
		Long		LASSIGNABLE;
		Float		FASSIGNABLE;
		Double		DASSIGNABLE;
		String		strAssignable;
		Object		oAssignable;

		TestClass() {
			reset();
		}

		@Override
		public void reset() {
			boolAssignable = false;
			cAssignable = 0;
			bAssignable = 0;
			sAssignable = 0;
			iAssignable = 0;
			lAssignable = 0;
			fAssignable = 0;
			dAssignable = 0;
			BOOLASSIGNABLE = false;
			CASSIGNABLE = 0;
			BASSIGNABLE = 0;
			SASSIGNABLE = 0;
			IASSIGNABLE = 0;
			LASSIGNABLE = 0L;
			FASSIGNABLE = 0f;
			DASSIGNABLE = 0d;
			strAssignable = null;
			oAssignable = null;
		}
	}
}
