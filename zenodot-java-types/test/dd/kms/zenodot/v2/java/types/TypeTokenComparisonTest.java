package dd.kms.zenodot.v2.java.types;

import com.google.common.reflect.TypeToken;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * Compares the return types of the public methods of {@link GenericTypesTest.Types}, and of the methods of these return
 * types, with Guava's {@link TypeToken}, an independent implementation
 */
class TypeTokenComparisonTest
{
	private static final int	MAX_DEPTH	= 3;

	/**
	 * Calls for which {@code TypeToken} deviates from Java:
	 * <ul>
	 *     <li>It ignores the bound of {@code Box<T extends Number>} for {@code Box<? super Integer>}.</li>
	 *     <li>It does not erase the members of a raw {@code Box}.</li>
	 *     <li>For {@code Class<? super T>}, the result {@code T[]} of {@code getEnumConstants()} is an {@code Object}
	 *     instead of an {@code Object[]}.</li>
	 * </ul>
	 */
	private static boolean deviatesFromJava(String path) {
		return path.startsWith("superBox.") || path.startsWith("rawBox.") || path.endsWith(".getSuperclass.getEnumConstants");
	}

	private static final class Call
	{
		final String		path;
		final TypeToken<?>	typeToken;
		final JavaType		type;
		final int			depth;

		Call(String path, TypeToken<?> typeToken, JavaType type, int depth) {
			this.path = path;
			this.typeToken = typeToken;
			this.type = type;
			this.depth = depth;
		}
	}

	@Test
	void testReturnTypes() {
		Deque<Call> calls = new ArrayDeque<>();
		for (Field field : GenericTypesTest.Types.class.getFields()) {
			calls.add(new Call(field.getName(), TypeToken.of(field.getGenericType()), JavaTypes.of(field.getGenericType()), 0));
		}
		int numComparedTypes = 0;
		List<String> differences = new ArrayList<>();
		Set<String> visitedTypes = new HashSet<>();
		while (!calls.isEmpty()) {
			Call call = calls.poll();
			for (Method method : call.type.toClass().getMethods()) {
				if (Modifier.isStatic(method.getModifiers()) || method.isBridge()) {
					continue;
				}
				TypeToken<?> expectedType = call.typeToken.resolveType(method.getGenericReturnType());
				JavaType type = GenericTypes.getMemberType(call.type, method.getDeclaringClass(), method.getGenericReturnType());
				String path = call.path + "." + method.getName();
				numComparedTypes++;
				if (expectedType.getRawType() != type.toClass()) {
					if (deviatesFromJava(path)) {
						continue;
					}
					differences.add(path + ": TypeToken " + expectedType + ", GenericTypes " + type);
				} else if (call.depth < MAX_DEPTH && !type.getTypeArguments().isEmpty() && visitedTypes.add(type + " / " + expectedType.getRawType())) {
					calls.add(new Call(path, expectedType, type, call.depth + 1));
				}
			}
		}
		Assertions.assertTrue(numComparedTypes > 1000, "Only " + numComparedTypes + " types compared");
		Assertions.assertEquals(Collections.emptyList(), differences);
	}
}
