package dd.kms.zenodotx.newconcept;

abstract class AbstractThenRule implements Rule
{
    private final Rule  first;
    private final Rule  next;

    public AbstractThenRule(Rule first, Rule next) {
		this.first = first;
        this.next = next;
    }

    @Override
    public ParserStateMachine toStateMachine(SemanticId semanticId) {
        return new ThenRuleParserStateMachine(first, next, semanticId);
    }
}
