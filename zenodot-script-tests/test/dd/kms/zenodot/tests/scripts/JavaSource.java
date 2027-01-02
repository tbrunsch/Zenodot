package dd.kms.zenodot.tests.scripts;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a script into a Java class, so that {@code javac} can compile it: the methods of the script become static methods, its statements
 * the method {@code run()}. If a method behind a variable of the script uses it, the variable becomes a field. A script that is
 * taken apart in a wrong way does not compile, so this cannot lead to a wrong result without notice.
 */
final class JavaSource
{
	private static final String		MODIFIERS	= "(?:(?:public|private|static|final)\\s+)*";
	private static final String		TYPE		= "[\\w.]+(?:\\s*<[^(={;]*>)?(?:\\s*\\[\\s*])*";
	private static final Pattern	COMMENT		= Pattern.compile("^\\s*(?://[^\\n\\r]*(?:[\\n\\r]|$)|/\\*.*?\\*/)", Pattern.DOTALL);
	private static final Pattern	METHOD		= Pattern.compile("(?!(?:new|return|else)\\b)" + MODIFIERS + "(" + TYPE + "\\s+\\w+\\s*\\([^)]*\\)\\s*(?:throws\\s[^{]+)?\\{.*})", Pattern.DOTALL);
	private static final Pattern	VARIABLE	= Pattern.compile("(?!return\\b)(?:final\\s+)?(" + TYPE + ")\\s+(\\w+)\\s*=\\s*(.*)", Pattern.DOTALL);

	/**
	 * @param inputs	the declarations of the variables given to the script, e.g. {@code int limit = 3;}
	 */
	static String create(String className, String imports, List<String> inputs, String script) {
		StringBuilder scriptImports = new StringBuilder();
		StringBuilder members = new StringBuilder();
		List<String> statements = new ArrayList<>();
		// the methods before each statement end at this position of "members"
		List<Integer> precedingMembers = new ArrayList<>();
		for (String part : split(script)) {
			String code = removeLeadingComments(part);
			Matcher method = METHOD.matcher(code);
			if (code.startsWith("import ")) {
				scriptImports.append(code).append('\n');
			} else if (method.matches()) {
				members.append("static ").append(method.group(1)).append('\n');
			} else {
				statements.add(code);
				precedingMembers.add(members.length());
			}
		}
		StringBuilder body = new StringBuilder();
		String methods = members.toString();
		for (int i = 0; i < statements.size(); i++) {
			String statement = statements.get(i);
			Matcher variable = VARIABLE.matcher(statement);
			if (variable.matches() && Pattern.compile("\\b" + variable.group(2) + "\\b").matcher(methods.substring(precedingMembers.get(i))).find()) {
				String type = variable.group(1);
				String initializer = variable.group(3);
				members.append("static ").append(type).append(' ').append(variable.group(2)).append(";\n");
				body.append(variable.group(2)).append(" = ").append(initializer.startsWith("{") ? "new " + type + " " : "").append(initializer).append('\n');
			} else {
				body.append(statement).append('\n');
			}
		}
		for (String input : inputs) {
			members.append("static ").append(input).append('\n');
		}
		return imports + scriptImports + "public class " + className + " {\n" + members
			+ "public static Object run() throws Exception {\n" + body + "}\n}\n";
	}

	/**
	 * Splits a script after each {@code ;} and <code>}</code> that is not inside of brackets
	 */
	private static List<String> split(String script) {
		List<String> parts = new ArrayList<>();
		int depth = 0;
		int start = 0;
		int pos = 0;
		while (pos < script.length()) {
			char c = script.charAt(pos);
			int end = pos + 1;
			if (script.startsWith("//", pos)) {
				end = endOfLine(script, pos);
			} else if (script.startsWith("/*", pos)) {
				end = endOf(script, "*/", pos + 2);
			} else if (c == '"' || c == '\'') {
				end = endOfLiteral(script, pos);
			} else if (c == '(' || c == '[' || c == '{') {
				depth++;
			} else if (c == ')' || c == ']' || c == '}') {
				depth--;
			}
			boolean isInitializer = c == '}' && removeBlanks(script.substring(end)).startsWith(";");
			if (depth == 0 && (c == ';' || c == '}' && !isInitializer)) {
				parts.add(script.substring(start, end));
				start = end;
			}
			pos = end;
		}
		parts.add(script.substring(start));
		return parts;
	}

	private static int endOfLine(String script, int pos) {
		int end = pos;
		while (end < script.length() && script.charAt(end) != '\n' && script.charAt(end) != '\r') {
			end++;
		}
		return end;
	}

	private static int endOf(String script, String terminator, int pos) {
		int index = script.indexOf(terminator, pos);
		return index < 0 ? script.length() : index + terminator.length();
	}

	private static int endOfLiteral(String script, int pos) {
		char quote = script.charAt(pos);
		int end = pos + 1;
		while (script.charAt(end) != quote) {
			end += script.charAt(end) == '\\' ? 2 : 1;
		}
		return end + 1;
	}

	private static String removeLeadingComments(String part) {
		String code = part;
		Matcher comment = COMMENT.matcher(code);
		while (comment.find()) {
			code = code.substring(comment.end());
			comment = COMMENT.matcher(code);
		}
		return removeBlanks(code);
	}

	/**
	 * In contrast to {@code trim()}, this keeps control characters, which are no valid Java
	 */
	private static String removeBlanks(String code) {
		return code.replaceAll("^\\s+|\\s+$", "");
	}
}
