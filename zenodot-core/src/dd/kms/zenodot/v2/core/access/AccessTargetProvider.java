package dd.kms.zenodot.v2.core.access;

import java.util.List;

/**
 * Tells what an access causes depending on its values, e.g. that {@code app.create(Label.class)} creates a {@code Label}:
 * <pre>
 * call -&gt; Collections.singletonList(AccessTarget.call(call.getArgument(0)))
 * </pre>
 * Zenodot handles each {@link AccessTarget} like an access in the text: it has its own tags, the listeners are informed about it before the
 * actual call, and it is part of the report. {@link Access#getCause()} returns the access that has caused it.<br>
 * <br>
 * A provider is called before the access takes place, and also when a text is only checked. So it must not change anything. In a check, most
 * values are not known yet, see {@link AccessCall}. If a provider throws an exception, the target is an {@link UnknownTarget}.
 */
@FunctionalInterface
public interface AccessTargetProvider
{
	/**
	 * @return the targets, possibly none
	 */
	List<AccessTarget> getTargets(AccessCall call) throws Exception;
}
