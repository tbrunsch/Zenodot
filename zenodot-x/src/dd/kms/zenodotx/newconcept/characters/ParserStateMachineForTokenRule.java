package dd.kms.zenodotx.newconcept.characters;

import dd.kms.zenodotx.newconcept.*;

public class ParserStateMachineForTokenRule implements ParserStateMachine
{
	private final TokenParserStateMachine	tokenParserStateMachine;

	private final TokenNode	node;

	public ParserStateMachineForTokenRule(TokenParserStateMachine tokenParserStateMachine, SemanticId semanticId) {
		this.tokenParserStateMachine = tokenParserStateMachine;
		this.node = new TokenNode(semanticId);
	}

	@Override
	public ParserStateMachineResult consume(char c) {
		return tokenParserStateMachine.consume(c, node.textConsumer);
	}

	@Override
	public Node getASTNode() {
		return node;
	}

	private static class TokenNode extends AbstractNode
	{
		private final SemanticId	semanticId;

		final TextConsumer			textConsumer	= new DefaultTextConsumer();

		TokenNode(SemanticId semanticId) {
			this.semanticId = semanticId;
		}
	}
}
