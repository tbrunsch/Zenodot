package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Caches resolution results per node and key (e.g. the runtime classes of the receiver and the arguments of
 * a call). A compiled expression keeps its cache, so members are resolved once per call site and runtime
 * classes.
 */
final class ResolutionCache
{
	private final Map<Node, Map<Object, Object>>	cache	= new ConcurrentHashMap<>();

	@SuppressWarnings("unchecked")
	<T> T get(Node node, Object key, Supplier<T> resolver) {
		Map<Object, Object> nodeCache = cache.computeIfAbsent(node, n -> new ConcurrentHashMap<>());
		Object result = nodeCache.get(key);
		if (result == null) {
			result = resolver.get();
			nodeCache.put(key, result);
		}
		return (T) result;
	}

	boolean contains(Node node, Object key) {
		Map<Object, Object> nodeCache = cache.get(node);
		return nodeCache != null && nodeCache.containsKey(key);
	}

	void put(Node node, Object key, Object value) {
		cache.computeIfAbsent(node, n -> new ConcurrentHashMap<>()).put(key, value);
	}
}
