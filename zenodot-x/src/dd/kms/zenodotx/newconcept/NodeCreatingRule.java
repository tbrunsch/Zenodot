package dd.kms.zenodotx.newconcept;

public interface NodeCreatingRule extends Rule
{
	default NodeCreatingRule then(FillingRule next) {
		return new NodeCreatingThenRule(this, next);
	}
}
