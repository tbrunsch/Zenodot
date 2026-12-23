package dd.kms.zenodot.v2.java.api;

import com.google.common.primitives.Primitives;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.impl.common.Conversions;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A modifiable collection of variables that scripts can read and, if not final, write. An assignment in a script
 * changes the variable immediately, so it remains if the script fails later.<br>
 * <br>
 * This class is not thread-safe. Threads that evaluate texts at the same time should have their own variables if any of them
 * writes, see {@link CompiledExpression#evaluate(Object, Variables)}.
 */
public final class Variables
{
	public static Variables create() {
		return new Variables();
	}

	private final Map<String, Variable>	variables	= new LinkedHashMap<>();

	private Variables() {}

	/**
	 * Creates a variable whose declared type is the class of {@code value} ({@code null} for the null type)
	 *
	 * @throws IllegalArgumentException if a variable with that name already exists
	 */
	public Variables createVariable(String name, @Nullable Object value, boolean isFinal) {
		return createVariable(name, value == null ? null : value.getClass(), value, isFinal);
	}

	/**
	 * Creates a variable with a declared type, to which the value is converted if both are numeric. If the class is generic,
	 * its type arguments are unknown: use {@link #createVariable(String, JavaType, Object, boolean)} to declare them.
	 *
	 * @throws IllegalArgumentException if a variable with that name already exists or if the value is not
	 * assignable to the type
	 */
	public Variables createVariable(String name, @Nullable Class<?> type, @Nullable Object value, boolean isFinal) {
		return createVariable(name, JavaTypes.withUnknownArguments(type), value, isFinal);
	}

	/**
	 * Creates a variable with a declared type that can have type arguments, e.g.
	 * {@code JavaTypes.parameterized(List.class, Channel.class)}. Only the class of the value is checked, not whether
	 * its elements match the type arguments.
	 *
	 * @throws IllegalArgumentException if a variable with that name already exists or if the value is not
	 * assignable to the type
	 */
	public Variables createVariable(String name, JavaType type, @Nullable Object value, boolean isFinal) {
		if (variables.containsKey(name)) {
			throw new IllegalArgumentException("Variable '" + name + "' already exists");
		}
		variables.put(name, new Variable(type, convert(value, type.toClass()), isFinal));
		return this;
	}

	/**
	 * @throws IllegalArgumentException if no variable with this name exists
	 */
	@Nullable
	public Object getValue(String name) {
		return getVariable(name).value;
	}

	/**
	 * Returns the class of the declared type of the variable or {@code null} for the null type
	 *
	 * @throws IllegalArgumentException if no variable with this name exists
	 */
	@Nullable
	public Class<?> getType(String name) {
		return getVariable(name).type.toClass();
	}

	/**
	 * Returns the declared type of the variable with its type arguments
	 *
	 * @throws IllegalArgumentException if no variable with this name exists
	 */
	public JavaType getJavaType(String name) {
		return getVariable(name).type;
	}

	/**
	 * @throws IllegalArgumentException if no variable with this name exists
	 */
	public boolean isFinal(String name) {
		return getVariable(name).isFinal;
	}

	/**
	 * Sets the value of a non-final variable. Its declared type does not change.
	 *
	 * @throws IllegalArgumentException if no variable with this name exists, if it is final or if the value is not
	 * assignable to its declared type
	 */
	public void setValue(String name, @Nullable Object value) {
		Variable variable = getVariable(name);
		if (variable.isFinal) {
			throw new IllegalArgumentException("Variable '" + name + "' is final");
		}
		variable.value = convert(value, variable.type.toClass());
	}

	/**
	 * A script relies on the value having the declared type, so {@code 7} becomes {@code 7.0} for a {@code double}
	 */
	@Nullable
	private static Object convert(@Nullable Object value, @Nullable Class<?> type) {
		if (type == null) {
			return value;
		}
		try {
			return Conversions.convert(value, value == null ? type : Primitives.unwrap(type));
		} catch (NullPointerException | ClassCastException e) {
			throw new IllegalArgumentException("Value '" + value + "' is not assignable to type " + type.getName(), e);
		}
	}

	public Collection<String> getNames() {
		return Collections.unmodifiableSet(variables.keySet());
	}

	private Variable getVariable(String name) {
		Variable variable = variables.get(name);
		if (variable == null) {
			throw new IllegalArgumentException("Variable '" + name + "' does not exist");
		}
		return variable;
	}

	private static class Variable
	{
		private final JavaType	type;
		@Nullable
		private Object			value;
		private final boolean	isFinal;

		Variable(JavaType type, @Nullable Object value, boolean isFinal) {
			this.type = type;
			this.value = value;
			this.isFinal = isFinal;
		}
	}
}
