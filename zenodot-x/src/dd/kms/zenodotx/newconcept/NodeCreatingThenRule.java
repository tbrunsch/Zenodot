package dd.kms.zenodotx.newconcept;

public class NodeCreatingThenRule extends AbstractThenRule implements NodeCreatingRule
{
    public NodeCreatingThenRule(Rule first, Rule next) {
        super(first, next);
    }
}
