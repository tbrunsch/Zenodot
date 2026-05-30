package dd.kms.zenodotx.newconcept.characters;

import java.util.function.Predicate;

public interface CharacterTokenRule extends TokenRule
{
	Predicate<Character> getPredicate();
}
