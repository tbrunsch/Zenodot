package dd.kms.zenodot.v2.java.api.result.codecompletions;

import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.common.GeneralizedExecutable;

public interface CodeCompletionMethod extends CodeCompletion
{
	/**
	 * Returns a method of a class or a method declared in the script
	 */
	GeneralizedExecutable getMethod();
}
