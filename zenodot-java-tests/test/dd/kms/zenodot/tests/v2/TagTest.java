package dd.kms.zenodot.tests.v2;

import com.google.common.collect.ImmutableSet;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import org.junit.jupiter.api.Test;

import java.util.stream.Collectors;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class TagTest
{
	private static final String	WRITE_ACCESS	= "write access";
	private static final String	DANGEROUS		= "dangerous";

	@Test
	public void testTaggedConstructsAreReportedWithEffectiveTags() throws Exception {
		Method deleteAll = TestClass.class.getDeclaredMethod("deleteAll");
		CodeParser parser = createParser(deleteAll, new ArrayList<>(), false);
		String code = "int n = count(); deleteAll(); return n;";
		List<ConstructUse> taggedConstructs = parser.getConstructs(code, new TestClass()).getUses().stream()
			.filter(use -> !use.getTags().isEmpty())
			.collect(Collectors.toList());
		assertEquals(1, taggedConstructs.size());
		ConstructUse taggedConstruct = taggedConstructs.get(0);
		assertEquals(deleteAll, taggedConstruct.getConstruct());
		assertEquals("deleteAll", code.substring(taggedConstruct.getStart(), taggedConstruct.getEnd()));
		// results carry the direct tags; "dangerous" is a parent tag of "write access"
		assertEquals(ImmutableSet.of(WRITE_ACCESS), taggedConstruct.getTags());
		assertEquals(ImmutableSet.of(WRITE_ACCESS, DANGEROUS), parser.getTags().getEffectiveTags(taggedConstruct.getTags()));
	}

	@Test
	public void testListenerIsCalledBeforeAccess() throws Exception {
		Method deleteAll = TestClass.class.getDeclaredMethod("deleteAll");
		List<Object> accessedConstructs = new ArrayList<>();
		TestClass testInstance = new TestClass();
		createParser(deleteAll, accessedConstructs, false).evaluate("deleteAll();", testInstance);
		assertEquals(1, accessedConstructs.size());
		assertEquals(deleteAll, accessedConstructs.get(0));
		assertEquals(0, testInstance.count());
	}

	@Test
	public void testListenerCanBlockAccess() throws Exception {
		Method deleteAll = TestClass.class.getDeclaredMethod("deleteAll");
		TestClass testInstance = new TestClass();
		CodeParser parser = createParser(deleteAll, new ArrayList<>(), true);
		assertThrows(EvaluationException.class, () -> parser.evaluate("deleteAll();", testInstance));
		assertEquals(3, testInstance.count());
	}

	/**
	 * Several extensions can form a circle together, so it can only be found when all of them are known
	 */
	@Test
	public void testCircularRelations() {
		ParserSettings settings = ParserSettingsBuilder.create()
			.tagRelation(WRITE_ACCESS, DANGEROUS)
			.extension((grammar, resolver) -> resolver.tagRelation(DANGEROUS, WRITE_ACCESS))
			.build();
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Parsers.createCodeParser(settings));
		assertEquals("Circular tag relation: write access -> dangerous -> write access", e.getMessage());
	}

	private static CodeParser createParser(Method taggedMethod, List<Object> accessedConstructs, boolean block) {
		return Parsers.createCodeParser(ParserSettingsBuilder.create()
			.reportUnknownPackages(false)
			.minimumMethodAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.extension((grammar, resolver) -> resolver
				.tag(taggedMethod, WRITE_ACCESS)
				.tagRelation(WRITE_ACCESS, DANGEROUS)
				.accessListener(access -> {
					if (access.getTags(true).contains(DANGEROUS)) {
						if (block) {
							throw new SecurityException("Access to " + access.getConstruct() + " denied");
						}
						accessedConstructs.add(access.getConstruct());
					}
				}))
			.build());
	}

	static class TestClass
	{
		private final List<String>	elements	= new ArrayList<>(java.util.Arrays.asList("a", "b", "c"));

		int count() {
			return elements.size();
		}

		void deleteAll() {
			elements.clear();
		}
	}
}
