package dd.kms.zenodot.v2.java.api.result.codecompletions;

import dd.kms.zenodot.v2.java.api.result.CodeCompletion;

import java.lang.reflect.Method;

public interface CodeCompletionMethod extends CodeCompletion
{
	Method getMethod();
}
