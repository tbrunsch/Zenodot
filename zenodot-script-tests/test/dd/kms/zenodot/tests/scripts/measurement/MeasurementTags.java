package dd.kms.zenodot.tests.scripts.measurement;

import dd.kms.zenodot.v2.core.access.TagFile;
import dd.kms.zenodot.v2.core.access.TagFileException;
import dd.kms.zenodot.v2.tagfiles.JavaTagFile;

/**
 * The security tags of the API for measurement data. Changing and adding data is harmless, but deleting and exporting is not.
 */
public final class MeasurementTags
{
	private static final String	PACKAGE	= "dd.kms.zenodot.tests.scripts.measurement";

	private static final String	TEXT	= String.join("\n",
		"tag file v1.0",
		"@tag deletion; security // Deletes measurement data",
		"@knownPackage " + PACKAGE,
		"@method " + PACKAGE + ".Channel#delete(); deletion",
		"@method " + PACKAGE + ".Group#delete(); deletion",
		"@method " + PACKAGE + ".Project#export(*); file modification");

	public static JavaTagFile load() throws TagFileException {
		return JavaTagFile.load(TagFile.parse(TEXT));
	}
}
