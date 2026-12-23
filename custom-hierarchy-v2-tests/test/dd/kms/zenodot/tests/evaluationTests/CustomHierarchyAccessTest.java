package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.common.CustomHierarchy;
import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.customhierarchy.CustomHierarchyExtension;
import dd.kms.zenodot.v2.customhierarchy.HierarchyNode;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The extension does not report its node kind itself. Zenodot reports it because the node is no Java node.
 */
public class CustomHierarchyAccessTest
{
	private static final String	EXPRESSION	= "[Excel Importer#Activity].toString()";

	@Test
	public void testHierarchyNodeIsReportedAsConstruct() {
		CodeParser parser = createParser(access -> {});
		List<ConstructUse> hierarchyUses = parser.getConstructs(EXPRESSION, null).getUses().stream()
			.filter(use -> use.getConstruct() == HierarchyNode.class)
			.collect(Collectors.toList());
		assertEquals(1, hierarchyUses.size());
		ConstructUse use = hierarchyUses.get(0);
		assertEquals("[Excel Importer#Activity]", EXPRESSION.substring(use.getStart(), use.getEnd()));
	}

	@Test
	public void testListenerIsCalledForHierarchyNode() throws Exception {
		List<Object> accessedConstructs = new ArrayList<>();
		ExpressionParser parser = createExpressionParser(access -> accessedConstructs.add(access.getConstruct()));
		assertEquals(CustomHierarchy.ACTIVITY.toString(), parser.evaluate(EXPRESSION, null));
		assertTrue(accessedConstructs.contains(HierarchyNode.class), accessedConstructs::toString);
	}

	@Test
	public void testListenerCanDenyHierarchyNode() {
		ExpressionParser parser = createExpressionParser(access -> {
			if (access.getConstruct() == HierarchyNode.class) {
				throw new SecurityException("The hierarchy is not allowed");
			}
		});
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(EXPRESSION, null));
		assertInstanceOf(SecurityException.class, e.getCause());
	}

	/**
	 * The hierarchy begins with a bracket, but {@code (name)[0]} remains an array access
	 */
	@Test
	public void testArrayAccessAfterParentheses() throws Exception {
		assertEquals(5, createParser(access -> {}).evaluate("int[] array = { 5 }; return (array)[0];"));
		assertEquals(5, createParser(access -> {}).evaluate("int[] array = { 5 }; int[] first = (int[]) array; return first[0];"));
	}

	private static CodeParser createParser(AccessListener listener) {
		return Parsers.createCodeParser(ParserSettingsBuilder.create()
			.extension(CustomHierarchyExtension.create(CustomHierarchy.ROOT))
			.extension((grammar, resolver) -> resolver.accessListener(listener))
			.build());
	}

	private static ExpressionParser createExpressionParser(AccessListener listener) {
		return Parsers.createExpressionParser(ParserSettingsBuilder.create()
			.extension(CustomHierarchyExtension.create(CustomHierarchy.ROOT))
			.extension((grammar, resolver) -> resolver.accessListener(listener))
			.build());
	}
}
