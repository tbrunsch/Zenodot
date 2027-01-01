package dd.kms.zenodot.v2.core.access;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;

/**
 * The {@link AccessTargetProvider}s of a language or a host, registered for constructs like {@link Tags}
 */
public final class AccessTargets
{
	public static final AccessTargets	NONE	= builder().build();

	/**
	 * Targets can have targets, e.g. {@code Method.invoke} can call {@code Method.invoke}, even without end
	 */
	private static final int	MAX_DEPTH				= 10;

	private static final int	MAX_NUM_CACHED_ENTRIES	= 10_000;

	public static Builder builder() {
		return new Builder();
	}

	private final Map<Object, List<AccessTargetProvider>>				providersByConstruct	= new HashMap<>();
	private final List<AccessTargetProvider>							generalProviders;
	private final BiFunction<Object, Class<?>, ? extends Collection<?>>	inheritance;

	/**
	 * Searching the constructs a construct inherits from takes long compared to an access
	 */
	private final Map<List<Object>, List<AccessTargetProvider>>			cache					= new ConcurrentHashMap<>();

	private AccessTargets(Builder builder) {
		builder.providersByConstruct.forEach((construct, providers) -> providersByConstruct.put(construct, new ArrayList<>(providers)));
		this.generalProviders = new ArrayList<>(builder.generalProviders);
		this.inheritance = builder.inheritance;
	}

	/**
	 * Returns true if a provider is registered for {@code construct}. General providers do not count.
	 *
	 * @param targetClass	see {@link Tags#getTags(Object, Class, boolean)}
	 */
	public boolean hasProviders(Object construct, @Nullable Class<?> targetClass) {
		return !getProviders(construct, targetClass).isEmpty();
	}

	private List<AccessTargetProvider> getProviders(Object construct, @Nullable Class<?> targetClass) {
		if (providersByConstruct.isEmpty()) {
			return Collections.emptyList();
		}
		if (cache.size() > MAX_NUM_CACHED_ENTRIES) {
			cache.clear();
		}
		return cache.computeIfAbsent(Arrays.asList(construct, targetClass), key -> {
			// a construct can inherit the same provider in several ways
			Set<AccessTargetProvider> providers = new LinkedHashSet<>(providersByConstruct.getOrDefault(construct, Collections.emptyList()));
			for (Object ancestor : inheritance.apply(construct, targetClass)) {
				providers.addAll(providersByConstruct.getOrDefault(ancestor, Collections.emptyList()));
			}
			return providers.isEmpty() ? Collections.emptyList() : new ArrayList<>(providers);
		});
	}

	/**
	 * Calls {@code visitor} for {@code access}, then for its targets, each followed by its own targets. If the visitor throws an exception, e.g.
	 * because a listener denies an access, the providers of this access are not called anymore.
	 */
	public <E extends Exception> void visit(Access access, Visitor<E> visitor) throws E {
		visit(access, visitor, 0);
	}

	private <E extends Exception> void visit(Access access, Visitor<E> visitor, int depth) throws E {
		visitor.visit(access);
		if (access.getConstruct() instanceof UnknownTarget) {
			return;
		}
		ConstructUse use = access.getUse();
		for (List<AccessTargetProvider> providers : Arrays.asList(getProviders(use.getConstruct(), use.getTargetClass()), generalProviders)) {
			for (AccessTargetProvider provider : providers) {
				for (AccessTarget target : getTargets(provider, access, depth)) {
					visit(new Access(access, target), visitor, depth + 1);
				}
			}
		}
	}

	private static List<AccessTarget> getTargets(AccessTargetProvider provider, Access access, int depth) {
		List<AccessTarget> targets;
		try {
			targets = new ArrayList<>(provider.getTargets(new AccessCall(access)));
			targets.forEach(Objects::requireNonNull);
		} catch (AccessCall.UnknownValueException e) {
			return Collections.singletonList(AccessTarget.unknown(e.getMessage()));
		} catch (Exception | StackOverflowError | LinkageError e) {
			return Collections.singletonList(AccessTarget.unknown("The provider has failed: " + e));
		}
		return targets.isEmpty() || depth < MAX_DEPTH ? targets : Collections.singletonList(AccessTarget.unknown("More than " + MAX_DEPTH + " nested targets"));
	}

	@FunctionalInterface
	public interface Visitor<E extends Exception>
	{
		void visit(Access access) throws E;
	}

	public static final class Builder
	{
		private final Map<Object, List<AccessTargetProvider>>			providersByConstruct	= new HashMap<>();
		private final List<AccessTargetProvider>						generalProviders		= new ArrayList<>();
		private BiFunction<Object, Class<?>, ? extends Collection<?>>	inheritance				= (construct, targetClass) -> Collections.emptyList();

		private Builder() {}

		/**
		 * Registers a provider for a construct and, like a tag, for all constructs that inherit from it. Several providers for one construct are
		 * all called.
		 */
		public Builder provider(Object construct, AccessTargetProvider provider) {
			providersByConstruct.computeIfAbsent(Objects.requireNonNull(construct), c -> new ArrayList<>()).add(Objects.requireNonNull(provider));
			return this;
		}

		/**
		 * Registers a provider for all accesses, e.g. for a rule of the language. It should be fast.
		 */
		public Builder generalProvider(AccessTargetProvider provider) {
			generalProviders.add(Objects.requireNonNull(provider));
			return this;
		}

		/**
		 * See {@link Tags.Builder#inheritance(BiFunction)}. Usually, both are the same.
		 */
		public Builder inheritance(BiFunction<Object, Class<?>, ? extends Collection<?>> inheritance) {
			this.inheritance = inheritance;
			return this;
		}

		public AccessTargets build() {
			return new AccessTargets(this);
		}
	}
}
