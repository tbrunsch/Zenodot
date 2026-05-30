package dd.kms.zenodotx.newconcept;

public interface ParserStateMachine {
	ParserStateMachineResult consume(char c);

	Node getASTNode();
}
