package dd.kms.zenodotx.newconcept;

public interface SemanticId
{
	static SemanticId create(String description) {
		return new SemanticId() {
			@Override
			public String toString() {
				return description;
			}
		};
	}
}
