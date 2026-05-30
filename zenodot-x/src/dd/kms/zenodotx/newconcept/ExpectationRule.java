package dd.kms.zenodotx.newconcept;

public class ExpectationRule implements FillingRule
{
    private final String expectedString;

    public ExpectationRule(String expectedString) {
        this.expectedString = expectedString;
    }

    @Override
    public ParserStateMachine toStateMachine(SemanticId ignored) {
        return new ExpectationParserStateMachine();
    }

    private class ExpectationParserStateMachine extends AbstractFillingStateMachine
    {
        private int pos = 0;

        @Override
        public ParserStateMachineResult consume(char c) {
            if (pos >= expectedString.length()) {
                return ParserStateMachineResult.REACHED_END;
            }
            return c == expectedString.charAt(pos++)
                ? ParserStateMachineResult.CONSUMED
                : ParserStateMachineResult.UNEXPECTED;
        }
    }
}
