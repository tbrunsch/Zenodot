package dd.kms.zenodot.v2.java.common;

/**
 * Scans the constructors of a class optionally considering a minimum access modifier.
 */
public interface ConstructorScannerBuilder
{
	static ConstructorScannerBuilder create() {
		return new dd.kms.zenodot.v2.java.impl.common.ConstructorScannerBuilderImpl();
	}

	ConstructorScannerBuilder minimumAccessModifier(AccessModifier minimumAccessModifier);

	ConstructorScanner build();
}
