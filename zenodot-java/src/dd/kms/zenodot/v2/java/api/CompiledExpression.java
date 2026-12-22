package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.common.Nullable;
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
	 * The uses of constructs in the text, tagged or not, with their source range and tags. A host can check them,
	 * e.g. against a list of allowed constructs, before it evaluates the text.
	 */
	public List<ConstructUse> getConstructs() {
		return compiled.getConstructs();
	}
}
