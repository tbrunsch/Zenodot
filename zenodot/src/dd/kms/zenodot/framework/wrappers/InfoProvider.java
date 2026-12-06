package dd.kms.zenodot.framework.wrappers;

import dd.kms.zenodot.api.common.*;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public class InfoProvider
{
	public static final Object 		INDETERMINATE_VALUE = new IndeterminateValue();

	public static final Class<?>	NO_TYPE				= null;

	public static final ObjectInfo	NULL_LITERAL		= createObjectInfo(null, NO_TYPE);

	public static ExecutableInfo getExecutableInfo(Executable executable) {
		return executable.isVarArgs()
			? new VariadicExecutableInfo(executable)
			: new RegularExecutableInfo(executable);
	}

	public static ClassInfo createClassInfo(Class<?> clazz) {
		return createClassInfoUnchecked(clazz.getName());
	}

	public static ClassInfo createClassInfoUnchecked(String qualifiedClassName) {
		return new ClassInfo(qualifiedClassName);
	}

	public static ObjectInfo createObjectInfo(Object object) {
		return createObjectInfo(object, object == null ? NO_TYPE : object.getClass());
	}

	public static ObjectInfo createObjectInfo(Object object, Class<?> declaredType) {
		return createObjectInfo(object, declaredType, null);
	}

	public static ObjectInfo createObjectInfo(Object object, Class<?> declaredType, ObjectInfo.ValueSetter valueSetter) {
		return new ObjectInfo(object, declaredType, valueSetter);
	}

	public static FieldInfo createFieldInfo(GeneralizedField field) {
		return new FieldInfo(field);
	}

	public static List<FieldInfo> getFieldInfos(Class<?> type, FieldScanner fieldScanner) {
		List<GeneralizedField> fields = fieldScanner.getFields(type);
		List<FieldInfo> fieldInfos = new ArrayList<>(fields.size());
		for (GeneralizedField field : fields) {
			FieldInfo fieldInfo = createFieldInfo(field);
			fieldInfos.add(fieldInfo);
		}
		return fieldInfos;
	}

	public static List<ExecutableInfo> getMethodInfos(Class<?> type, MethodScanner methodScanner) {
		List<Method> methods = methodScanner.getMethods(type);
		List<ExecutableInfo> executableInfos = new ArrayList<>(methods.size());
		for (Method method : methods) {
			executableInfos.add(getExecutableInfo(method));
		}
		return executableInfos;
	}

	public static List<ExecutableInfo> getConstructorInfos(Class<?> type, ConstructorScanner constructorScanner) {
		List<Constructor<?>> constructors = constructorScanner.getConstructors(type);
		List<ExecutableInfo> executableInfos = new ArrayList<>(constructors.size());
		for (Constructor<?> constructor : constructors) {
			executableInfos.add(getExecutableInfo(constructor));
		}
		return executableInfos;
	}

	public static String getObjectDescription(Object object) {
		return	object == null								? "NULL" :
				object == InfoProvider.INDETERMINATE_VALUE	? "indeterminate value"
															: object.toString();
	}

	public static String getTypeDescription(Class<?> clazz) {
		return clazz == InfoProvider.NO_TYPE ? "null" : clazz.getSimpleName();
	}

	private static class IndeterminateValue
	{
		@Override
		public String toString() {
			return "indeterminate";
		}
	}
}
