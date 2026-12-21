package dd.kms.zenodot.v2.customhierarchy.impl;

import dd.kms.zenodot.v2.core.grammar.PrefixParselet;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.customhierarchy.HierarchyNameNode;
import dd.kms.zenodot.v2.customhierarchy.HierarchyNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the names of a hierarchy reference as raw characters because they may contain any character,
 * including whitespace
 */
public final class CustomHierarchyParselet implements PrefixParselet
{
	private final char	hierarchySeparator;
	private final char	hierarchyEnd;

	public CustomHierarchyParselet(char hierarchySeparator, char hierarchyEnd) {
		this.hierarchySeparator = hierarchySeparator;
		this.hierarchyEnd = hierarchyEnd;
	}

	@Override
	public Node parse(Parser parser, Token token) {
		String text = parser.getText();
		int position = token.getEnd();
		List<HierarchyNameNode> path = new ArrayList<>();
		while (true) {
			int nameStart = position;
			while (position < text.length() && text.charAt(position) != hierarchySeparator && text.charAt(position) != hierarchyEnd) {
				position++;
			}
			path.add(new HierarchyNameNode(nameStart, position, text.substring(nameStart, position)));
			if (position == text.length()) {
				parser.reportError(position, position, "Expected '" + hierarchySeparator + "' or '" + hierarchyEnd + "'", true);
				parser.setPosition(position);
				return new HierarchyNode(token.getStart(), position, path, false);
			}
			char c = text.charAt(position++);
			if (c == hierarchyEnd) {
				parser.setPosition(position);
				return new HierarchyNode(token.getStart(), position, path, true);
			}
		}
	}
}
