package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.tags.TaggedConstruct;
import dd.kms.zenodot.v2.java.impl.interpreter.Interpreter;

import java.util.List;

/**
 * An analysed expression or code that can be evaluated several times, also for different {@code this}
 * objects. Members are resolved once per call site and runtime classes.
 */
public class CompiledExpression
{
	final Interpreter.Compiled	compiled;

	CompiledExpression(Interpreter.Compiled compiled) {
		this.compiled = compiled;
	}

	/**
	 * Returns the type of the expression as determined during compilation, or {@code null} for code
	 */
	@Nullable
	public Class<?> getResultType() {
		return compiled.getResultType();
	}

	@Nullable
	public Object evaluate(@Nullable Object thisValue) throws ParseException {
		return compiled.execute(Interpreter.thisValue(thisValue));
	}

	/**
	 * The tagged constructs the text refers to
	 */
	public List<TaggedConstruct> getTaggedConstructs() {
		return compiled.getTaggedConstructs();
	}
}
