package dd.kms.zenodot.impl.settings;

import com.google.common.collect.ImmutableMap;
import dd.kms.zenodot.api.common.AccessModifier;
import dd.kms.zenodot.api.common.Nullable;
import dd.kms.zenodot.api.debug.ParserLogger;
import dd.kms.zenodot.api.settings.*;
import dd.kms.zenodot.api.settings.extensions.ParserExtension;
import dd.kms.zenodot.api.settings.operators.binary.BinaryOperatorRegistry;
import dd.kms.zenodot.api.settings.operators.unary.UnaryOperatorRegistry;
import dd.kms.zenodot.impl.settings.operators.binary.BinaryOperatorRegistryImpl;
import dd.kms.zenodot.impl.settings.operators.unary.UnaryOperatorRegistryImpl;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

class ParserSettingsImpl implements ParserSettings
{
	private final CompletionMode						completionMode;
	private final Imports								imports;
	private final AccessModifier						minimumFieldAccessModifier;
	private final AccessModifier						minimumMethodAccessModifier;
	private final EvaluationMode						evaluationMode;
	private final boolean 								considerAllClassesForClassCompletions;
	private final UnaryOperatorRegistry					unaryOperatorRegistry;
	private final BinaryOperatorRegistry				binaryOperatorRegistry;
	private final Map<String, ParserExtension>			parserExtensions;
	private final ParserLogger 							logger;

	ParserSettingsImpl(CompletionMode completionMode, Set<Class<?>> importedClasses, Set<String> importedPackages, AccessModifier minimumFieldAccessModifier, AccessModifier minimumMethodAccessModifier, EvaluationMode evaluationMode, boolean considerAllClassesForClassCompletions, UnaryOperatorRegistry unaryOperatorRegistry, BinaryOperatorRegistry binaryOperatorRegistry, Map<String, ParserExtension> parserExtensions, ParserLogger logger) {
		this.completionMode = completionMode;
		this.imports = new ImportsImpl(importedClasses, importedPackages);
		this.minimumFieldAccessModifier = minimumFieldAccessModifier;
		this.minimumMethodAccessModifier = minimumMethodAccessModifier;
		this.evaluationMode = evaluationMode;
		this.considerAllClassesForClassCompletions = considerAllClassesForClassCompletions;
		this.unaryOperatorRegistry = new UnaryOperatorRegistryImpl(unaryOperatorRegistry);
		this.binaryOperatorRegistry = binaryOperatorRegistry;
		this.parserExtensions = ImmutableMap.copyOf(parserExtensions);
		this.logger = logger;
	}

	@Override
	public CompletionMode getCompletionMode() {
		return completionMode;
	}

	@Override
	public Imports getImports() {
		return imports;
	}

	@Override
	public AccessModifier getMinimumFieldAccessModifier() {
		return minimumFieldAccessModifier;
	}

	@Override
	public AccessModifier getMinimumMethodAccessModifier() {
		return minimumMethodAccessModifier;
	}

	@Override
	public EvaluationMode getEvaluationMode() {
		return evaluationMode;
	}

	@Override
	public boolean isConsiderAllClassesForClassCompletions() {
		return considerAllClassesForClassCompletions;
	}

	@Override
	public UnaryOperatorRegistry getUnaryOperatorRegistry() {
		return new UnaryOperatorRegistryImpl(unaryOperatorRegistry);
	}

	@Override
	public BinaryOperatorRegistry getBinaryOperatorRegistry() {
		return new BinaryOperatorRegistryImpl(binaryOperatorRegistry);
	}

	@Override
	public Collection<String> getParserExtensionNames() {
		return parserExtensions.keySet();
	}

	@Override
	@Nullable
	public ParserExtension getParserExtension(String extensionName) {
		return parserExtensions.get(extensionName);
	}

	@Override
	public ParserLogger getLogger() {
		return logger;
	}

	@Override
	public ParserSettingsBuilder builder() {
		return new ParserSettingsBuilderImpl(this);
	}
}
