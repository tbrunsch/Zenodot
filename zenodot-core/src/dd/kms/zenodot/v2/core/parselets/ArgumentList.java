package dd.kms.zenodot.v2.core.parselets;

import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The arguments of a call and where they are separated in the text, e.g. for an editor that shows the parameter at the caret.
 * {@link Parselets#parseArgumentList} creates it.
 */
public final class ArgumentList
{
	private final List<Node>	arguments;
	private final int			start;
	private final int			end;
	private final List<Integer>	separatorEnds;

	/**
	 * @param start	the position after the opening bracket
	 * @param end	the position before the closing bracket, or {@link Integer#MAX_VALUE} if it is missing
	 */
	ArgumentList(List<Node> arguments, int start, int end, List<Integer> separatorEnds) {
		this.arguments = Collections.unmodifiableList(new ArrayList<>(arguments));
		this.start = start;
		this.end = end;
		this.separatorEnds = separatorEnds;
	}

	/**
	 * Returns the empty argument list of an incomplete call that lacks the opening bracket, e.g. {@code target.<String>name}
	 */
	public static ArgumentList missing() {
		return new ArgumentList(Collections.emptyList(), Integer.MAX_VALUE, Integer.MAX_VALUE, Collections.emptyList());
	}

	public List<Node> getArguments() {
		return arguments;
	}

	/**
	 * Returns the index of the argument at {@code position}, or -1 if the position is not between the brackets. In
	 * {@code f(a, b)}, the index is 0 up to the comma and 1 after it. If there is no argument at all, then it is 0.
	 */
	public int getArgumentIndex(int position) {
		if (position < start || position > end) {
			return -1;
		}
		return (int) separatorEnds.stream().filter(separatorEnd -> separatorEnd <= position).count();
	}
}
