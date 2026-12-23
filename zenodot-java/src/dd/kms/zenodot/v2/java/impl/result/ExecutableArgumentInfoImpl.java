package dd.kms.zenodot.v2.java.impl.result;

import com.google.common.collect.ImmutableMap;
import dd.kms.zenodot.v2.java.api.result.ExecutableArgumentInfo;
import dd.kms.zenodot.v2.java.common.GeneralizedExecutable;

import java.util.Map;

public class ExecutableArgumentInfoImpl implements ExecutableArgumentInfo
{
	private final int									currentArgumentIndex;
	private final Map<GeneralizedExecutable, Boolean>	applicableExecutableOverloads;

	public ExecutableArgumentInfoImpl(int currentArgumentIndex, Map<GeneralizedExecutable, Boolean> applicableExecutableOverloads) {
		this.currentArgumentIndex = currentArgumentIndex;
		this.applicableExecutableOverloads = ImmutableMap.copyOf(applicableExecutableOverloads);
	}

	@Override
	public int getCurrentArgumentIndex() {
		return currentArgumentIndex;
	}

	@Override
	public Map<GeneralizedExecutable, Boolean> getApplicableExecutableOverloads() {
		return applicableExecutableOverloads;
	}
}
