package dd.kms.zenodot.v2.java.api.result.codecompletions;

import dd.kms.zenodot.v2.java.common.GeneralizedField;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;

public interface CodeCompletionField extends CodeCompletion
{
	GeneralizedField getField();
}
