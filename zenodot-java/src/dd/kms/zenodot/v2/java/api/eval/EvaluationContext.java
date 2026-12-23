package dd.kms.zenodot.v2.java.api.eval;

import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.java.api.completion.CompletionRequest;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.types.JavaType;

import java.util.List;

/**
 * Gives node handlers access to the evaluation: evaluating child nodes, the policy of the current run,
 * variables, errors, code completion and tags.<br>
 * <br>
 * <b>Runs and policies:</b> A text is processed by one or more runs over the syntax tree. An <i>analysis</i>
 * run checks the text and computes types without side effects; an <i>execution</i> run computes the result.
 * Which values are computed depends on the evaluation mode (see {@link #isEvaluateValues()},
 * {@link #isExecuteSideEffects()} and {@link #isUseRuntimeTypes()}). Handlers must respect these flags.
 */
public interface EvaluationContext
{
	/**
	 * Evaluates a node without expectation. The result may be an object, a type, a package or void.
	 */
	Value evaluate(Node node);

	Value evaluate(Node node, Expectation expectation);

	/**
	 * Evaluates a node that must yield an object
	 */
	Value evaluateObject(Node node);

	Value evaluateObject(Node node, Expectation expectation);

	/**
	 * The expectation the current node is evaluated with
	 */
	Expectation getExpectation();

	/**
	 * Whether values are computed. If not, every object is {@link Value#INDETERMINATE} and only types
	 * are computed.
	 */
	boolean isEvaluateValues();

	/**
	 * Whether code with side effects (method calls, constructors, assignments) is executed
	 */
	boolean isExecuteSideEffects();

	/**
	 * Whether members are looked up in the runtime type of objects instead of their declared type
	 */
	boolean isUseRuntimeTypes();

	/**
	 * Whether this is an execution run (as opposed to an analysis run)
	 */
	boolean isExecution();

	/**
	 * Creates an object value. If values are not evaluated, then the value is indeterminate.
	 */
	Value createValue(@Nullable Object object, JavaType declaredType);

	/**
	 * Returns the type members are looked up in: the runtime type if runtime types are used and the
	 * object is known, else the declared type
	 */
	JavaType getEffectiveType(Value value);

	/**
	 * The value of {@code this}
	 */
	Value getThis();

	/**
	 * The settings of the parser with the evaluation mode of the current run: for code, it is always
	 * {@link dd.kms.zenodot.v2.java.api.settings.EvaluationMode#STATIC_TYPING}
	 */
	ParserSettings getSettings();

	/**
	 * The text that is evaluated
	 */
	String getText();

	/*
	 * Variables
	 */
	@Nullable
	Value lookupVariable(String name);

	/**
	 * Declares a local variable in the current scope
	 */
	void declareVariable(Node node, String name, Value value, boolean isFinal);

	/**
	 * Returns a context with a new scope for local variables
	 */
	EvaluationContext withNewScope();

	/**
	 * Returns a context that only computes types (no values, no side effects). Used for bodies of loops,
	 * branches and lambdas during analysis.
	 */
	EvaluationContext typesOnly();

	/*
	 * Errors
	 */

	/**
	 * Creates a semantic error for {@code node} that the handler has to throw
	 */
	NodeException error(Node node, String message);

	NodeException error(Node node, String message, Throwable cause);

	/*
	 * Code completion
	 */

	/**
	 * Returns whether {@code node} is the node the caret is on in a completion run
	 */
	boolean isCompletionTarget(Node node);

	/**
	 * Returns whether the node the caret is on lies within {@code node}
	 */
	boolean containsCompletionTarget(Node node);

	/**
	 * If {@code node} is the completion target, then the completion providers registered for its class are
	 * asked for completions and the run ends with them. Otherwise, nothing happens.
	 *
	 * @param qualifier	the value of the qualifier, e.g. of {@code a} when completing {@code a.b}, or
	 *                  {@code null} for unqualified names
	 */
	void completeIfTarget(Node node, @Nullable Value qualifier, Expectation expectation);

	/**
	 * Like {@link #completeIfTarget(Node, Value, Expectation)}, but the completion providers get the given name
	 * context instead of {@link CompletionRequest.NameContext#EXPRESSION}. Extensions use it with a name context of
	 * their own (see {@link CompletionRequest.NameContext}).
	 */
	void completeIfTarget(Node node, @Nullable Value qualifier, Expectation expectation, CompletionRequest.NameContext nameContext);

	/**
	 * Accesses field {@code name} of {@code target} (also a static field, an inner class or a subpackage if
	 * {@code target} is a type or a package) or, if {@code arguments} is not {@code null}, calls method
	 * {@code name} with these arguments. This is what {@code target.name} and {@code target.name(arguments)}
	 * do, but for a target that has already been evaluated, e.g. by an operator like {@code ?.}.
	 * {@code node} is the node of the whole access. Offers completions if {@code name} is the completion target.
	 */
	Value accessMember(Node node, Value target, NameNode name, @Nullable List<Node> arguments);

	/**
	 * Like {@link #completeIfTarget(Node, Value, Expectation)}, but for names of types: only classes and
	 * packages are suggested
	 *
	 * @param qualifier	the package or type that qualifies the name, or {@code null}
	 */
	void completeTypeIfTarget(Node node, @Nullable Value qualifier);

	/*
	 * Constructs and tags
	 */

	/**
	 * Records that {@code node} refers to {@code construct} (a package name, class, field, method,
	 * constructor or node class) for the report of construct uses after analysis. {@code kind} says what the script does
	 * with it. Zenodot records the node class
	 * of every node an extension handles as {@link AccessKind#CALL}; a handler only calls this for other constructs.
	 */
	void recordConstruct(Node node, Object construct, AccessKind kind);

	/**
	 * In runs with side effects, informs the access listeners before {@code construct} is accessed. A listener may
	 * block the access by throwing an exception, which ends the run. Zenodot calls this for the node class of every node an extension
	 * handles; a handler only calls this for other constructs, e.g. to pass details as arguments.
	 */
	void beforeAccess(Node node, Object construct, AccessKind kind, @Nullable Object instance, Object[] arguments);
}
