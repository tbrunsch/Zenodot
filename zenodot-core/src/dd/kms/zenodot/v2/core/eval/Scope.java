package dd.kms.zenodot.v2.core.eval;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * A variable scope with an optional parent scope. Lookups search this scope first and then the parent.
 * {@code V} is what the language stores per variable, e.g. just the value or a value with a declared type.
 */
public final class Scope<V>
{
	@Nullable
	private final Scope<V>		parent;
	private final Map<String, V>	variables	= new LinkedHashMap<>();

	public Scope() {
		this(null);
	}

	public Scope(@Nullable Scope<V> parent) {
		this.parent = parent;
	}

	/**
	 * Creates a child scope, e.g. for a block or the body of a lambda
	 */
	public Scope<V> createChild() {
		return new Scope<>(this);
	}

	@Nullable
	public Scope<V> getParent() {
		return parent;
	}

	/**
	 * Declares a variable in this scope
	 *
	 * @throws IllegalArgumentException if a variable with this name is already declared in this scope
	 */
	public void declare(String name, V variable) {
		if (variables.containsKey(name)) {
			throw new IllegalArgumentException("Variable '" + name + "' is already defined");
		}
		variables.put(name, variable);
	}

	/**
	 * Replaces the variable stored under {@code name} in the scope that declares it
	 *
	 * @throws IllegalArgumentException if no variable with this name is declared
	 */
	public void update(String name, V variable) {
		for (Scope<V> scope = this; scope != null; scope = scope.parent) {
			if (scope.variables.containsKey(name)) {
				scope.variables.put(name, variable);
				return;
			}
		}
		throw new IllegalArgumentException("Unknown variable '" + name + "'");
	}

	/**
	 * Returns the variable of the innermost scope that declares {@code name}, or {@code null} if there is none. If variables can be
	 * {@code null}, use {@link #isDeclared(String)} to tell these cases apart.
	 */
	@Nullable
	public V lookup(String name) {
		for (Scope<V> scope = this; scope != null; scope = scope.parent) {
			if (scope.variables.containsKey(name)) {
				return scope.variables.get(name);
			}
		}
		return null;
	}

	/**
	 * Returns whether this scope or one of its parents declares {@code name}
	 */
	public boolean isDeclared(String name) {
		for (Scope<V> scope = this; scope != null; scope = scope.parent) {
			if (scope.isDeclaredLocally(name)) {
				return true;
			}
		}
		return false;
	}

	public boolean isDeclaredLocally(String name) {
		return variables.containsKey(name);
	}

	/**
	 * Returns the names of all visible variables, inner scopes first
	 */
	public Set<String> getNames() {
		Set<String> names = new LinkedHashSet<>();
		for (Scope<V> scope = this; scope != null; scope = scope.parent) {
			names.addAll(scope.variables.keySet());
		}
		return names;
	}
}
