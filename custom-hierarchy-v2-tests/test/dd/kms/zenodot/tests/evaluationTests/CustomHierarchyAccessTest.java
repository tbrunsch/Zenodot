package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.common.CustomHierarchy;
import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.customhierarchy.CustomHierarchyExtension;
import dd.kms.zenodot.v2.customhierarchy.HierarchyNode;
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
		ExpressionParser parser = createParser(access -> {});
		List<ConstructUse> hierarchyUses = parser.getConstructs(EXPRESSION, false, null).stream()
			.filter(use -> use.getConstruct() == HierarchyNode.class)
			.collect(Collectors.toList());
		assertEquals(1, hierarchyUses.size());
		ConstructUse use = hierarchyUses.get(0);
		assertEquals("[Excel Importer#Activity]", EXPRESSION.substring(use.getStart(), use.getEnd()));
	}

	@Test
	public void testListenerIsCalledForHierarchyNode() throws Exception {
		List<Object> accessedConstructs = new ArrayList<>();
		ExpressionParser parser = createParser(access -> accessedConstructs.add(access.getConstruct()));
		assertEquals(CustomHierarchy.ACTIVITY.toString(), parser.evaluate(EXPRESSION, null));
		assertTrue(accessedConstructs.contains(HierarchyNode.class), accessedConstructs::toString);
	}

	@Test
	public void testListenerCanDenyHierarchyNode() {
		ExpressionParser parser = createParser(access -> {
			if (access.getConstruct() == HierarchyNode.class) {
				throw new SecurityException("The hierarchy is not allowed");
			}
		});
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(EXPRESSION, null));
		assertInstanceOf(SecurityException.class, e.getCause());
	}

	private static ExpressionParser createParser(AccessListener listener) {
		return Parsers.createExpressionParser(ParserSettingsBuilder.create()
			.extension(CustomHierarchyExtension.create(CustomHierarchy.ROOT))
			.extension((grammar, resolver) -> resolver.accessListener(listener))
			.build());
	}
}
