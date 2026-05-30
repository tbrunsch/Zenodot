package dd.kms.zenodotx.newconcept;

public interface FillingRule extends Rule
{
	default FillingRule then(FillingRule next) {
		return new FillingThenRule(this, next);
	}

	default NodeCreatingRule then(NodeCreatingRule next) {
		return new NodeCreatingThenRule(this, next);
	}
}
