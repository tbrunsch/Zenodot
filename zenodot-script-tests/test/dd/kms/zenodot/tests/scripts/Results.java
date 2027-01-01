package dd.kms.zenodot.tests.scripts;

import java.util.List;
import java.util.Map;

/**
 * Compares the results of two different programs for the same task. Numbers may have different types and a small rounding error.
 */
final class Results
{
	private static final double	TOLERANCE	= 1e-9;

	static boolean areEqual(Object a, Object b) {
		if (a instanceof Number && b instanceof Number) {
			double x = ((Number) a).doubleValue();
			double y = ((Number) b).doubleValue();
			return x == y || Math.abs(x - y) <= TOLERANCE * Math.max(Math.abs(x), Math.abs(y));
		}
		if (a instanceof List && b instanceof List) {
			List<?> x = (List<?>) a;
			List<?> y = (List<?>) b;
			boolean isEqual = x.size() == y.size();
			for (int i = 0; isEqual && i < x.size(); i++) {
				isEqual = areEqual(x.get(i), y.get(i));
			}
			return isEqual;
		}
		if (a instanceof Map && b instanceof Map) {
			Map<?, ?> x = (Map<?, ?>) a;
			Map<?, ?> y = (Map<?, ?>) b;
			return x.keySet().equals(y.keySet()) && x.keySet().stream().allMatch(key -> areEqual(x.get(key), y.get(key)));
		}
		return a != null && a.equals(b);
	}
}
