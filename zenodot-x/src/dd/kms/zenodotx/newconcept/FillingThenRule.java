package dd.kms.zenodotx.newconcept;

public class FillingThenRule extends AbstractThenRule implements FillingRule
{
    public FillingThenRule(Rule first, Rule next) {
        super(first, next);
    }
}
