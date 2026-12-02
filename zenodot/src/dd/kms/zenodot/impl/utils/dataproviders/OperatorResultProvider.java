package dd.kms.zenodot.impl.utils.dataproviders;

import com.google.common.collect.ImmutableSet;
import dd.kms.zenodot.api.settings.EvaluationMode;
import dd.kms.zenodot.api.settings.operators.OperatorException;
import dd.kms.zenodot.framework.common.ObjectInfoProvider;
import dd.kms.zenodot.framework.wrappers.InfoProvider;
import dd.kms.zenodot.framework.wrappers.ObjectInfo;

import java.util.Set;

/**
 * Utility class for evaluating unary and binary operators
 */
public class OperatorResultProvider
{
	public static final OperatorResultProvider	DYNAMIC_OPERATOR_RESULT_PROVIDER	= new OperatorResultProvider(ObjectInfoProvider.DYNAMIC_OBJECT_INFO_PROVIDER, EvaluationMode.DYNAMIC_TYPING);

	private static final Set<Class<?>>	INTEGRAL_PRIMITIVE_CLASSES			= ImmutableSet.of(char.class, byte.class, short.class, int.class, long.class);
	private static final Set<Class<?>>	FLOATING_POINT_PRIMITIVE_CLASSES	= ImmutableSet.of(float.class, double.class);
	private static final Set<Class<?>>	NUMERIC_PRIMITIVE_CLASSES			= ImmutableSet.<Class<?>>builder().addAll(INTEGRAL_PRIMITIVE_CLASSES).addAll(FLOATING_POINT_PRIMITIVE_CLASSES).build();

	private final ObjectInfoProvider	objectInfoProvider;
	private final EvaluationMode		evaluationMode;

	public OperatorResultProvider(ObjectInfoProvider objectInfoProvider, EvaluationMode evaluationMode) {
		this.objectInfoProvider = objectInfoProvider;
		this.evaluationMode = evaluationMode;
	}

	private boolean isEvaluate() {
		return evaluationMode != EvaluationMode.STATIC_TYPING;
	}

	public ObjectInfo getInstanceOfInfo(ObjectInfo lhs, Class<?> rhs) throws OperatorException {
		Class<?> lhsClass = getClass(lhs);
		if (lhsClass != null && lhsClass.isPrimitive()) {
			throw new OperatorException("Cannot cast '" + lhsClass + "' to '" + rhs + "'");
		}
		Object result = InfoProvider.INDETERMINATE_VALUE;
		Object lhsObject = lhs.getObject();
		if (isEvaluate() && lhsObject != InfoProvider.INDETERMINATE_VALUE) {
			result = rhs.isInstance(lhsObject);
		} else if (lhsClass == null) {
			result = false;
		}
		return InfoProvider.createObjectInfo(result, boolean.class);
	}

	/*
	 * Utility Methods
	 */
	private Class<?> getClass(ObjectInfo objectInfo) {
		return objectInfoProvider.getType(objectInfo);
	}
}
