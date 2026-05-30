package dd.kms.zenodotx.newconcept.characters;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodotx.common.Pair;
import dd.kms.zenodotx.newconcept.ParserStateMachineResult;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;

public class OrTokenRule implements TokenRule
{
	private final List<TokenRule>	tokenRules;

	public OrTokenRule(Collection<TokenRule> tokenRules) {
		this.tokenRules = ImmutableList.copyOf(tokenRules);
	}

	@Override
	public TokenParserStateMachine createStateMachine() {
		return new OrTokenParserStateMachine(tokenRules);
	}

	private static class OrTokenParserStateMachine implements TokenParserStateMachine
	{
		private final List<Pair<TokenParserStateMachine, TextConsumer>> stateMachineTextConsumerPairs	= new ArrayList<>();

		OrTokenParserStateMachine(List<TokenRule> tokenRules) {
			for (TokenRule tokenRule : tokenRules) {
				stateMachineTextConsumerPairs.add(new Pair<>(tokenRule.createStateMachine(), new DefaultTextConsumer()));
			}
		}

		@Override
		public ParserStateMachineResult consume(char c, TextConsumer textConsumer) {
			Iterator<Pair<TokenParserStateMachine, TextConsumer>> iter = stateMachineTextConsumerPairs.iterator();
			List<TextConsumer> potentialResultTextConsumers = null;
			while (iter.hasNext()) {
				Pair<TokenParserStateMachine, TextConsumer> pair = iter.next();
				TokenParserStateMachine stateMachine = pair.getFirst();
				TextConsumer individualTextConsumer = pair.getSecond();
				ParserStateMachineResult result = stateMachine.consume(c, individualTextConsumer);
				if (result == ParserStateMachineResult.REACHED_END) {
					if (potentialResultTextConsumers == null) {
						potentialResultTextConsumers = new ArrayList<>();
					}
					potentialResultTextConsumers.add(individualTextConsumer);
					iter.remove();
				} else if (result == ParserStateMachineResult.UNEXPECTED) {
					iter.remove();
				}
			}
			if (stateMachineTextConsumerPairs.isEmpty()) {
				if (potentialResultTextConsumers == null) {
					return ParserStateMachineResult.UNEXPECTED;
				}
				TextConsumer resultTextConsumer = potentialResultTextConsumers.get(0);
				textConsumer.consume(resultTextConsumer.getText());
				return ParserStateMachineResult.REACHED_END;
			}
			return ParserStateMachineResult.CONSUMED;
		}
	}
}
