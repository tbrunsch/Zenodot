package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.SyntaxException;

import java.util.Collection;

public class FieldArrayTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		CompletionTestBuilder testBuilder = new CompletionTestBuilder().testInstance(testInstance);

		final String hashCode = "hashCode()";
		testBuilder
			.addTest("member[",			"xyz", hashCode, "xyzw", "member", "xy")
			.addTest("member[x",		"xyz", "xyzw", "xy", hashCode, "member")
			.addTest("member[xy",		"xy", "xyz", "xyzw", hashCode, "member")
			.addTest("member[xyz",		"xyz", "xyzw", "xy", hashCode, "member")
			.addTest("member[xyzw",		"xyzw", "xyz", "xy", hashCode, "member")
			.addTest("member[mem",		"member", "xyz", hashCode, "xyzw", "xy")
			.addTest("member[xyz].",	"member", "xy", "xyz", "xyzw")
			.addTest("member[xyzw].x",	"xy", "xyz", "xyzw", "member")
			.addTest("member.le",		"length")
			.addInsertionTest("mem^[xyzw].x",	'^', "member[xyzw].x")
			.addInsertionTest("memb^.le",		'^',	"member.le");

		testBuilder
			.addTestWithError("xy[",				SemanticException.class)
			.addTestWithError("xyz[",				SemanticException.class)
			.addTestWithError("xyzw[",				SemanticException.class)
			.addTestWithError("member[xy].",		SemanticException.class)
			.addTestWithError("member[xyz]",	-1, IllegalStateException.class)
			.addTestWithError("member[xyz)",		SyntaxException.class);

		return testBuilder.build();
	}

	private static class TestClass
	{
		private String		xy		= "xy";
		private int			xyz		= 7;
		private char		xyzw	= 'W';

		private TestClass[]	member	= null;
	}
}
