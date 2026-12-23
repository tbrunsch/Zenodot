package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.java.types.GenericTypes;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.TypeInference;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Caches resolution results per node and key (e.g. the runtime classes of the receiver and the arguments of
 * a call). A compiled expression keeps its cache, so members are resolved once per call site and runtime
 * classes.<br>
 * The keys must not contain open types, because these change while type arguments are inferred. This is checked by
 * assertions, i.e. in tests.
 */
final class ResolutionCache
{
	private final Map<Node, Map<Object, Object>>	cache			= new ConcurrentHashMap<>();
	private final Map<List<Object>, JavaType>		runtimeTypes	= new ConcurrentHashMap<>();

	@SuppressWarnings("unchecked")
	<T> T get(Node node, Object key, Supplier<T> resolver) {
		assert isClosed(key) : "Open type in " + key;
		Map<Object, Object> nodeCache = cache.computeIfAbsent(node, n -> new ConcurrentHashMap<>());
		Object result = nodeCache.get(key);
		if (result == null) {
			result = resolver.get();
			nodeCache.put(key, result);
		}
		return (T) result;
	}

	@Nullable
	@SuppressWarnings("unchecked")
	<T> T getIfPresent(Node node, Object key) {
		assert isClosed(key) : "Open type in " + key;
		Map<Object, Object> nodeCache = cache.get(node);
		return nodeCache == null ? null : (T) nodeCache.get(key);
	}

	boolean contains(Node node, Object key) {
		assert isClosed(key) : "Open type in " + key;
		Map<Object, Object> nodeCache = cache.get(node);
		return nodeCache != null && nodeCache.containsKey(key);
	}

	/**
	 * See {@link GenericTypes#getRuntimeType}. The result does not depend on the node.
	 */
	JavaType getRuntimeType(JavaType declaredType, Class<?> runtimeClass) {
		assert isClosed(declaredType) : "Open type " + declaredType;
		return declaredType.getTypeArguments().isEmpty()
			? GenericTypes.getRuntimeType(declaredType, runtimeClass)
			: runtimeTypes.computeIfAbsent(Arrays.asList(declaredType, runtimeClass), key -> GenericTypes.getRuntimeType(declaredType, runtimeClass));
	}

	void put(Node node, Object key, Object value) {
		assert isClosed(key) : "Open type in " + key;
		cache.computeIfAbsent(node, n -> new ConcurrentHashMap<>()).put(key, value);
	}

	/**
	 * Returns whether a key, i.e. a type, a list or another object, contains no open types
	 */
	static boolean isClosed(@Nullable Object key) {
		if (key instanceof Collection) {
			return ((Collection<?>) key).stream().allMatch(ResolutionCache::isClosed);
		}
		return !(key instanceof JavaType) || !TypeInference.containsVariables((JavaType) key);
	}
}
