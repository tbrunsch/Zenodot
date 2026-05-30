package dd.kms.zenodotx.newconcept;

public interface ParserState
{
	static ParserState create(String description) {
		return new ParserState() {
			@Override
			public String toString() {
				return description;
			}
		};
	}
}
