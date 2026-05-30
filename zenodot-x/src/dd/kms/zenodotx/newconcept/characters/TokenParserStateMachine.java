package dd.kms.zenodotx.newconcept.characters;

import dd.kms.zenodotx.newconcept.ParserStateMachineResult;

public interface TokenParserStateMachine
{
	ParserStateMachineResult consume(char c, TextConsumer textConsumer);
}
