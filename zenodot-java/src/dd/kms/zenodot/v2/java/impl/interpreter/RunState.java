package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.ExecutionBudget;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.nodes.Nodes;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.impl.classes.ClassDataProvider;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * State shared by all contexts of one run over the syntax tree
 */
final class RunState
{
	final ResolverConfiguration		config;
	final ParserSettings			settings;

	/**
	 * The mode of this run. It differs from that of the {@link #settings} for code, which always has static typing.
	 */
	final EvaluationMode			evaluationMode;
	final String					text;
	final ResolutionCache			cache;
	final ClassDataProvider			classDataProvider;

	/**
	 * Each run gets the full {@link dd.kms.zenodot.v2.core.eval.ExecutionLimits}
	 */
	final ExecutionBudget			budget;

	/**
	 * If true, then a statement with a semantic error is recorded and skipped (analysis runs)
	 */
	final boolean					tolerant;
	final boolean					collectConstructUses;

	@Nullable
	final Node						completionTarget;
	final int						caretPosition;
	private final Set<Node>			completionTargetPath	= Collections.newSetFromMap(new IdentityHashMap<>());

	/**
	 * If set, then the run ends with the {@link dd.kms.zenodot.v2.java.api.result.ExecutableArgumentInfo}
	 * when argument {@link #argumentInfoIndex} of this call is about to be evaluated
	 */
	@Nullable
	Node							argumentInfoCall;
	int								argumentInfoIndex;

	/**
	 * The methods declared in the script
	 */
	final ScriptMethods				scriptMethods			= new ScriptMethods();

	/**
	 * The result types of lambda bodies, determined during analysis
	 */
	final Map<Node, Class<?>>		lambdaResultTypes		= new IdentityHashMap<>();

	/**
	 * The type of the expression (not set for code)
	 */
	@Nullable
	Class<?>						resultType;

	final List<Diagnostic>			diagnostics				= new ArrayList<>();

	final Map<String, ConstructUse>	constructUses		= new LinkedHashMap<>();

	/**
	 * Whether a lenient analysis has left a member to the execution, so that {@link #constructUses} may be incomplete
	 */
	boolean							unresolvedUntilRuntime;

	/**
	 * The direct tags of the constructs accessed in this run. Looking them up for a method searches the methods it
	 * overrides, which is too expensive for every access in a loop. Lambdas may access constructs in other threads.
	 */
	final Map<Object, Set<String>>	tagsByConstruct		= new ConcurrentHashMap<>();

	RunState(ResolverConfiguration config, ParserSettings settings, EvaluationMode evaluationMode, String text, ResolutionCache cache, @Nullable Class<?> thisClass, boolean tolerant, boolean collectConstructUses, @Nullable Node root, @Nullable Node completionTarget, int caretPosition) {
		this.config = config;
		this.settings = settings;
		this.evaluationMode = evaluationMode;
		this.text = text;
		this.cache = cache;
		this.classDataProvider = new ClassDataProvider(settings.getImports(), thisClass);
		this.budget = ExecutionBudget.start(settings.getExecutionLimits());
		this.tolerant = tolerant;
		this.collectConstructUses = collectConstructUses;
		this.completionTarget = completionTarget;
		this.caretPosition = caretPosition;
		if (root != null && completionTarget != null) {
			for (Node node : Nodes.getPathAt(root, caretPosition)) {
				completionTargetPath.add(node);
				if (node == completionTarget) {
					break;
				}
			}
		}
	}

	boolean isCompletionTarget(Node node) {
		return node == completionTarget;
	}

	boolean containsCompletionTarget(Node node) {
		return completionTargetPath.contains(node);
	}

	void addDiagnostic(Diagnostic diagnostic) {
		if (!diagnostics.contains(diagnostic)) {
			diagnostics.add(diagnostic);
		}
	}
}
