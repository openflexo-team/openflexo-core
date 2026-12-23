package org.openflexo.foundation.fml.completion.contributors;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.openflexo.foundation.fml.completion.TextEdit;
import org.openflexo.foundation.fml.completion.TextRange;

/**
 * Where an {@code import} is added in a unit, in the order the grammar imposes (spec 3.1: namespaces, uses, imports, typedefs): after the last
 * import, else after the last {@code use}, else after the last {@code namespace}, else before the first declaration and its documentation comment, the other comments left above.
 */
final class ImportPlace {

	private static final Pattern DECLARATION = Pattern.compile("(?m)^[ \\t]*(namespace|use|import)\\b[^;{]*;");
	private static final Pattern JAVA_IMPORT = Pattern.compile("(?m)^[ \\t]*import[ \\t]+([\\w.$]+)(?:[ \\t]+as[ \\t]+(\\w+))?[ \\t]*;");

	private final String text;
	/** The text with its comments and strings blanked, the same length: a {@code ;} or a keyword in them is not read */
	private final String code;

	ImportPlace(String text) {
		this.text = text;
		this.code = blank(text);
	}

	/** @return the fully qualified names and the simple (or given) names already imported */
	Set<String> importedNames() {
		Set<String> names = new HashSet<>();
		importedClasses().forEach((name, qualified) -> {
			names.add(name);
			names.add(qualified);
		});
		return names;
	}

	/** @return the classes the text imports: their fully qualified name by simple (or given) name, in the order of the text */
	Map<String, String> importedClasses() {
		Map<String, String> classes = new LinkedHashMap<>();
		Matcher matcher = JAVA_IMPORT.matcher(code);
		while (matcher.find()) {
			String qualified = matcher.group(1);
			classes.put(matcher.group(2) != null ? matcher.group(2) : qualified.substring(qualified.lastIndexOf('.') + 1), qualified);
		}
		return classes;
	}

	/** @return the edit that adds the import of a class */
	TextEdit add(String qualified) {
		return addImport(qualified);
	}

	/** @return the edit that adds the import of a model (spec 3.5.2) */
	TextEdit addModel(String uri) {
		return addImport("[\"" + uri + "\"]");
	}

	/** @return true when the text already designates the resource of that address */
	boolean designates(String uri) {
		return text.contains("[\"" + uri + "\"]") || text.contains("[\"" + uri + "\":");
	}

	private TextEdit addImport(String imported) {
		Matcher matcher = DECLARATION.matcher(code);
		int after = -1;
		int rank = -1;
		while (matcher.find()) {
			int found = "import".equals(matcher.group(1)) ? 2 : "use".equals(matcher.group(1)) ? 1 : 0;
			// The last of the latest group written
			if (found >= rank) {
				rank = found;
				after = matcher.end();
			}
		}
		if (after >= 0) {
			return new TextEdit(TextRange.empty(after), "\nimport " + imported + ";");
		}
		int first = 0;
		while (first < code.length() && Character.isWhitespace(code.charAt(first))) {
			first++;
		}
		return new TextEdit(TextRange.empty(aboveDocumentation(first)), "import " + imported + ";\n\n");
	}

	/**
	 * @return where to write above the declaration that begins at {@code declaration}: before its documentation comment, which stays with it;
	 *         the comments above that one stay above
	 */
	private int aboveDocumentation(int declaration) {
		int end = declaration;
		while (end > 0 && Character.isWhitespace(text.charAt(end - 1))) {
			end--;
		}
		if (text.startsWith("*/", end - 2)) {
			int start = text.lastIndexOf("/*", end - 2);
			if (start >= 0 && text.startsWith("/**", start)) {
				return start;
			}
		}
		return declaration;
	}

	private static String blank(String text) {
		char[] out = text.toCharArray();
		int i = 0;
		while (i < out.length) {
			char c = out[i];
			if (c == '/' && i + 1 < out.length && out[i + 1] == '/') {
				while (i < out.length && out[i] != '\n') {
					out[i++] = ' ';
				}
			}
			else if (c == '/' && i + 1 < out.length && out[i + 1] == '*') {
				int end = text.indexOf("*/", i + 2);
				end = end < 0 ? out.length : end + 2;
				while (i < end) {
					if (out[i] != '\n') {
						out[i] = ' ';
					}
					i++;
				}
			}
			else if (c == '"') {
				i++;
				while (i < out.length && out[i] != '"' && out[i] != '\n') {
					if (out[i] == '\\' && i + 1 < out.length) {
						out[i++] = '_';
					}
					out[i++] = '_';
				}
				i++;
			}
			else {
				i++;
			}
		}
		return new String(out);
	}
}
