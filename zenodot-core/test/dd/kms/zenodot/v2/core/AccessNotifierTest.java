package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.access.AccessTarget;
import dd.kms.zenodot.v2.core.access.AccessTargets;
import dd.kms.zenodot.v2.core.access.Tags;
import dd.kms.zenodot.v2.core.eval.AccessNotifier;
import dd.kms.zenodot.v2.core.eval.RunGuard;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An evaluator that uses neither {@link dd.kms.zenodot.v2.core.eval.Evaluator} nor the Java layer
 */
class AccessNotifierTest
{
	private static final String	TEXT	= "run(load)";
	private static final Node	NODE	= new ErrorNode(0, TEXT.length(), "");

	private final List<String>	accesses	= new ArrayList<>();

	@Test
	void testListenersAreInformedAboutTargets() throws IOException {
		access(access -> accesses.add(access.getConstruct() + " " + access.getTags() + " " + access.getExpression()));
		assertEquals(Arrays.asList("run [] run(load)", "load [file] run(load)"), accesses);
	}

	@Test
	void testDenialIsExceptionOfCaller() {
		IllegalStateException refusal = new IllegalStateException("refused");
		IOException e = assertThrows(IOException.class, () -> access(access -> {
			accesses.add(access.getConstruct().toString());
			if (access.getTags().contains("file")) {
				throw refusal;
			}
		}));
		assertEquals("Access to load has been denied: refused", e.getMessage());
		assertSame(refusal, e.getCause());
		assertEquals(Arrays.asList("run", "load"), accesses);
	}

	/**
	 * Inheritance is expensive, so a loop must not search it for each access
	 */
	@Test
	void testTagsAreSearchedOnce() {
		List<Object> searches = new ArrayList<>();
		Tags tags = Tags.builder().tag("Number", "number").inheritance((construct, targetClass) -> {
			searches.add(targetClass);
			return targetClass == Integer.class ? Collections.singleton("Number") : Collections.emptySet();
		}).build();
		AccessNotifier notifier = new AccessNotifier(TEXT, tags, AccessTargets.NONE, Collections.emptyList());
		for (int i = 0; i < 3; i++) {
			assertEquals(Collections.singleton("number"), notifier.createUse(NODE, NODE, "print", AccessKind.CALL, Integer.class).getTags());
			assertEquals(Collections.emptySet(), notifier.createUse(NODE, NODE, "print", AccessKind.CALL, String.class).getTags());
			assertEquals(Collections.emptySet(), notifier.createUse(NODE, NODE, "print", AccessKind.CALL, null).getTags());
		}
		assertEquals(Arrays.asList(Integer.class, String.class, null), searches);
	}

	/**
	 * Accesses "run" with the argument "load", which is a function as well
	 */
	private static void access(AccessListener listener) throws IOException {
		AccessTargets targets = AccessTargets.builder().provider("run", call -> Collections.singletonList(AccessTarget.call(call.getArgument(0)))).build();
		AccessNotifier notifier = new AccessNotifier(TEXT, Tags.builder().tag("load", "file").build(), targets, Collections.singletonList(listener));
		RunGuard.<Object, IOException>run(Optional.empty(), guard -> {
			notifier.beforeAccess(guard, NODE, NODE, "run", AccessKind.CALL, null, new Object[]{ "load" }, IOException::new);
			return null;
		});
	}
}
