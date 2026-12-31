package dd.kms.zenodot.v2.core.access;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Thrown if the text of a {@link TagFile} is not correct. Contains all errors of the file.
 */
public final class TagFileException extends Exception
{
	private final List<TagFileProblem>	errors;

	public TagFileException(List<TagFileProblem> errors) {
		super(errors.stream().map(TagFileProblem::toString).collect(Collectors.joining(System.lineSeparator())));
		this.errors = Collections.unmodifiableList(new ArrayList<>(errors));
	}

	/**
	 * The errors, sorted by their lines
	 */
	public List<TagFileProblem> getErrors() {
		return errors;
	}
}
