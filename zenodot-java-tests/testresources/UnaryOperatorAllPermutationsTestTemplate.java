package $TEST_PACKAGE$;

import dd.kms.zenodot.tests.common.ResettableTestClass;
import $TEST_PACKAGE$.framework.EvaluationTest;
import $TEST_PACKAGE$.framework.EvaluationTestBuilder;
import $TEST_PACKAGE$.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.util.ArrayList;
import java.util.Collection;

import static org.junit.runners.Parameterized.Parameters;

/* Auto generated unit test */

@RunWith(Parameterized.class)
public class $CLASS_NAME$ extends EvaluationTest
{
	public $CLASS_NAME$(TestData testData) {
		super(testData);
	}

	@Parameters(name = "{0}")
	public static Collection<Object> getTestData() {
		$TEST_INSTANCE_CLASS$ $TEST_INSTANCE_NAME$ = new $TEST_INSTANCE_CLASS$();
		EvaluationTestBuilder $TEST_BUILDER_NAME$ = new EvaluationTestBuilder().testInstance($TEST_INSTANCE_NAME$);

$TEST_COLLECTION_METHOD_CALLS$

		return $TEST_BUILDER_NAME$.build();
	}
$TEST_COLLECTION_METHODS$

	private static class $TEST_INSTANCE_CLASS$ implements ResettableTestClass
	{
		final boolean	$BOOLEAN_VARIABLE$ = false;
		final char		$CHAR_VARIABLE$ = 51;
		final byte		$BYTE_VARIABLE$ = 43;
		final short		$SHORT_VARIABLE$ = 21;
		final int		$INT_VARIABLE$ = 67;
		final long		$LONG_VARIABLE$ = 35;
		final float		$FLOAT_VARIABLE$ = 27.3f;
		final double	$DOUBLE_VARIABLE$ = 42.7;
		final Boolean	$BOOLEAN_VARIABLE_BOXED$ = $BOOLEAN_VARIABLE$;
		final Character	$CHAR_VARIABLE_BOXED$ = $CHAR_VARIABLE$;
		final Byte		$BYTE_VARIABLE_BOXED$ = $BYTE_VARIABLE$;
		final Short		$SHORT_VARIABLE_BOXED$ = $SHORT_VARIABLE$;
		final Integer	$INT_VARIABLE_BOXED$ = $INT_VARIABLE$;
		final Long		$LONG_VARIABLE_BOXED$ = $LONG_VARIABLE$;
		final Float		$FLOAT_VARIABLE_BOXED$ = $FLOAT_VARIABLE$;
		final Double	$DOUBLE_VARIABLE_BOXED$ = $DOUBLE_VARIABLE$;
		final String	$STRING_VARIABLE$ = "s1";
		final Object	$OBJECT_VARIABLE$ = new ArrayList<>();

		boolean		$BOOLEAN_VARIABLE_FOR_ASSIGNMENT$;
		char		$CHAR_VARIABLE_FOR_ASSIGNMENT$;
		byte		$BYTE_VARIABLE_FOR_ASSIGNMENT$;
		short		$SHORT_VARIABLE_FOR_ASSIGNMENT$;
		int			$INT_VARIABLE_FOR_ASSIGNMENT$;
		long		$LONG_VARIABLE_FOR_ASSIGNMENT$;
		float		$FLOAT_VARIABLE_FOR_ASSIGNMENT$;
		double		$DOUBLE_VARIABLE_FOR_ASSIGNMENT$;
		Boolean		$BOOLEAN_VARIABLE_BOXED_FOR_ASSIGNMENT$;
		Character	$CHAR_VARIABLE_BOXED_FOR_ASSIGNMENT$;
		Byte		$BYTE_VARIABLE_BOXED_FOR_ASSIGNMENT$;
		Short		$SHORT_VARIABLE_BOXED_FOR_ASSIGNMENT$;
		Integer		$INT_VARIABLE_BOXED_FOR_ASSIGNMENT$;
		Long		$LONG_VARIABLE_BOXED_FOR_ASSIGNMENT$;
		Float		$FLOAT_VARIABLE_BOXED_FOR_ASSIGNMENT$;
		Double		$DOUBLE_VARIABLE_BOXED_FOR_ASSIGNMENT$;
		String		$STRING_VARIABLE_FOR_ASSIGNMENT$;
		Object		$OBJECT_VARIABLE_FOR_ASSIGNMENT$;

		$TEST_INSTANCE_CLASS$() {
			reset();
		}

		@Override
		public void reset() {
			$BOOLEAN_VARIABLE_FOR_ASSIGNMENT$ = false;
			$CHAR_VARIABLE_FOR_ASSIGNMENT$ = 0;
			$BYTE_VARIABLE_FOR_ASSIGNMENT$ = 0;
			$SHORT_VARIABLE_FOR_ASSIGNMENT$ = 0;
			$INT_VARIABLE_FOR_ASSIGNMENT$ = 0;
			$LONG_VARIABLE_FOR_ASSIGNMENT$ = 0;
			$FLOAT_VARIABLE_FOR_ASSIGNMENT$ = 0;
			$DOUBLE_VARIABLE_FOR_ASSIGNMENT$ = 0;
			$BOOLEAN_VARIABLE_BOXED_FOR_ASSIGNMENT$ = false;
			$CHAR_VARIABLE_BOXED_FOR_ASSIGNMENT$ = 0;
			$BYTE_VARIABLE_BOXED_FOR_ASSIGNMENT$ = 0;
			$SHORT_VARIABLE_BOXED_FOR_ASSIGNMENT$ = 0;
			$INT_VARIABLE_BOXED_FOR_ASSIGNMENT$ = 0;
			$LONG_VARIABLE_BOXED_FOR_ASSIGNMENT$ = 0L;
			$FLOAT_VARIABLE_BOXED_FOR_ASSIGNMENT$ = 0f;
			$DOUBLE_VARIABLE_BOXED_FOR_ASSIGNMENT$ = 0d;
			$STRING_VARIABLE_FOR_ASSIGNMENT$ = null;
			$OBJECT_VARIABLE_FOR_ASSIGNMENT$ = null;
		}
	}
}
