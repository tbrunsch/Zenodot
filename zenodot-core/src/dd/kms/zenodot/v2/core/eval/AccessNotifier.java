package dd.kms.zenodot.v2.core.eval;

import dd.kms.zenodot.v2.core.access.Access;
import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.access.AccessTargets;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.access.Tags;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Informs the access listeners about the accesses of one run and everything they cause (see {@link AccessTargets}). The timeout of the run stands
 * still meanwhile. {@link EvaluationRun} and the Java layer use this class. Only languages with an evaluator of their own need it.
 */
public final class AccessNotifier
{
	private final String					text;
	private final Tags						tags;
	private final AccessTargets				accessTargets;
	private final List<AccessListener>		listeners;

	/**
	 * Searching the tags of a construct takes long compared to an access, and a script can access the same construct in a loop
	 */
	private final Map<Object, Set<String>>	tagsByConstruct	= new ConcurrentHashMap<>();

	/**
	 * @param text	the text that is evaluated
	 */
	public AccessNotifier(String text, Tags tags, AccessTargets accessTargets, List<AccessListener> listeners) {
		this.text = text;
		this.tags = tags;
		this.accessTargets = accessTargets;
		this.listeners = Collections.unmodifiableList(new ArrayList<>(listeners));
	}

	/**
	 * Creates the use of a construct without informing a listener, e.g. for a report. The parameters are those of {@link ConstructUse}.
	 */
	public ConstructUse createUse(Node node, Node expression, Object construct, AccessKind kind, @Nullable Class<?> targetClass) {
		return new ConstructUse(text, node, expression, construct, kind, tags, targetClass, getTags(construct, targetClass));
	}

	/**
	 * Informs the listeners. If one of them throws an exception, then the access is denied. The caller has to make sure that this ends the run,
	 * even if the script or the called code catches the exception.
	 *
	 * @param guard			the guard of the run or, for a lambda that is called after its end, of this call
	 * @param node			the part of the text that names the construct
	 * @param expression	the whole expression
	 * @param instance		the object the construct is accessed on, or {@code null}
	 * @param denial		creates the exception for a denied access
	 */
	public <E extends Exception> void beforeAccess(RunGuard guard, Node node, Node expression, Object construct, AccessKind kind, @Nullable Object instance, Object[] arguments, Denial<E> denial) throws E {
		if (listeners.isEmpty()) {
			return;
		}
		ConstructUse use = createUse(node, expression, construct, kind, instance == null ? null : instance.getClass());
		Access access = new Access(use, instance, Collections.unmodifiableList(Arrays.asList(arguments)));
		accessTargets.<E>visit(access, a -> informListeners(guard, node, a, denial));
	}

	private <E extends Exception> void informListeners(RunGuard guard, Node node, Access access, Denial<E> denial) throws E {
		guard.<Object, E>pauseTimeout(text, node, g -> {
			for (AccessListener listener : listeners) {
				try {
					listener.beforeAccess(access);
				} catch (Throwable t) {
					throw denial.toException("Access to " + access.getConstruct() + " has been denied: " + t.getMessage(), t);
				}
			}
			return null;
		});
	}

	/**
	 * The result depends on the class of the object, see {@link Tags#getTags(Object, Class, boolean)}
	 */
	private Set<String> getTags(Object construct, @Nullable Class<?> targetClass) {
		if (tags.isEmpty()) {
			return Collections.emptySet();
		}
		Object key = targetClass == null ? construct : Arrays.asList(construct, targetClass);
		return tagsByConstruct.computeIfAbsent(key, k -> tags.getTags(construct, targetClass, false));
	}

	@FunctionalInterface
	public interface Denial<E extends Exception>
	{
		/**
		 * @param cause	what the listener has thrown
		 */
		E toException(String message, Throwable cause);
	}
}
