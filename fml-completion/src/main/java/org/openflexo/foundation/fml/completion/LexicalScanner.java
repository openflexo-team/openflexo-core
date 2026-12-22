package org.openflexo.foundation.fml.completion;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;

import org.openflexo.foundation.fml.FMLKeywords;
import org.openflexo.foundation.fml.completion.LexicalContext.BraceKind;
import org.openflexo.foundation.fml.completion.LexicalContext.CallSite;
import org.openflexo.foundation.fml.completion.LexicalContext.TechnologyRef;
import org.openflexo.foundation.fml.completion.LexicalContext.Scope;

/**
 * A small lexical reading of the text before the caret. It is what makes a completion possible on a text that does not parse
 * ({@code a.}, {@code foo(}, {@code x = }): the nesting of the braces, the tokens of the current statement and the word being typed.
 *
 * <p>
 * It ignores comments and strings, keeps the annotations out of the statement (they are read as the {@code @} site), and does not try to
 * understand the language: whatever it cannot classify is left to the contributors, or to the unit.
 * </p>
 */
final class LexicalScanner {

	static final Set<String> MODIFIERS = Set.of("public", "protected", "private", "abstract");
	private static final String OPERATOR_CHARS = "=!<>&|+-*/%:";

	private LexicalScanner() {
	}

	private static final class Frame {
		final Scope scope;
		final String openerKeyword;
		String lastEndedKeyword;

		Frame(Scope scope, String openerKeyword) {
			this.scope = scope;
			this.openerKeyword = openerKeyword;
		}
	}

	static boolean isIdentPart(char c) {
		return Character.isJavaIdentifierPart(c);
	}

	static LexicalContext scan(String text, int offset) {
		int wordStart = offset;
		while (wordStart > 0 && isIdentPart(text.charAt(wordStart - 1))) {
			wordStart--;
		}
		int wordEnd = offset;
		while (wordEnd < text.length() && isIdentPart(text.charAt(wordEnd))) {
			wordEnd++;
		}
		String prefix = text.substring(wordStart, offset);
		boolean afterAt = wordStart > 0 && text.charAt(wordStart - 1) == '@';
		int qualifierStart = wordStart;
		String qualifier = null;
		if (wordStart > 0 && text.charAt(wordStart - 1) == '.') {
			qualifierStart = startOfQualifier(text, wordStart - 1);
			String q = text.substring(qualifierStart, wordStart - 1).trim();
			qualifier = q.isEmpty() ? null : q;
			if (qualifier == null) {
				qualifierStart = wordStart;
			}
		}
		int codeEnd = afterAt ? wordStart - 1 : wordStart;

		Deque<Frame> stack = new ArrayDeque<>();
		List<String> topLevel = new ArrayList<>();
		List<String> statement = new ArrayList<>();
		String lastEndedTop = null;
		int paren = 0;
		// The open parentheses of the statement: the index of the token that opens each, and the commas met since
		Deque<int[]> openParens = new ArrayDeque<>();
		int square = 0;
		boolean nonCode = false;
		LexicalContext.Comment comment = null;
		int lastTokenEnd = -1;

		int i = 0;
		while (i < codeEnd) {
			char c = text.charAt(i);
			if (Character.isWhitespace(c)) {
				i++;
			}
			else if (c == '/' && i + 1 < codeEnd && text.charAt(i + 1) == '/') {
				int eol = i;
				while (eol < text.length() && text.charAt(eol) != '\n' && text.charAt(eol) != '\r') {
					eol++;
				}
				if (eol >= codeEnd) {
					nonCode = true;
					comment = LexicalContext.Comment.LINE;
					break;
				}
				i = eol + 1;
			}
			else if (c == '/' && i + 1 < codeEnd && text.charAt(i + 1) == '*') {
				int end = text.indexOf("*/", i + 2);
				if (end < 0 || end + 2 > codeEnd) {
					nonCode = true;
					comment = text.startsWith("/**", i) ? LexicalContext.Comment.DOCUMENTATION : LexicalContext.Comment.BLOCK;
					break;
				}
				i = end + 2;
			}
			else if (c == '"' || c == '\'') {
				int end = endOfString(text, i, codeEnd);
				if (end < 0) {
					nonCode = true;
					break;
				}
				statement.add("\"\"");
				i = end;
				lastTokenEnd = i;
			}
			else if (c == '@') {
				int end = endOfAnnotation(text, i, codeEnd);
				if (end < 0) {
					// Inside the arguments of an annotation
					nonCode = true;
					break;
				}
				i = end;
			}
			else if (isIdentPart(c)) {
				int end = i;
				while (end < codeEnd && isIdentPart(text.charAt(end))) {
					end++;
				}
				statement.add(text.substring(i, end));
				i = end;
				lastTokenEnd = i;
			}
			else if (c == ';' && paren == 0) {
				String keyword = keywordOf(statement);
				if (stack.isEmpty()) {
					if (keyword != null) {
						topLevel.add(keyword);
					}
					lastEndedTop = keyword;
				}
				else {
					stack.peek().lastEndedKeyword = keyword;
				}
				statement.clear();
				openParens.clear();
				i++;
			}
			else if (c == '{') {
				String keyword = keywordOf(statement);
				stack.push(new Frame(scopeOf(statement), keyword));
				statement.clear();
				openParens.clear();
				paren = 0;
				square = 0;
				i++;
			}
			else if (c == '}') {
				if (!stack.isEmpty()) {
					Frame closed = stack.pop();
					if (stack.isEmpty()) {
						if (closed.openerKeyword != null) {
							topLevel.add(closed.openerKeyword);
						}
						lastEndedTop = closed.openerKeyword;
					}
					else {
						stack.peek().lastEndedKeyword = closed.openerKeyword;
					}
				}
				statement.clear();
				openParens.clear();
				paren = 0;
				square = 0;
				i++;
			}
			else {
				if (c == '(') {
					paren++;
					openParens.push(new int[] { statement.size(), 0 });
				}
				else if (c == ')') {
					paren = Math.max(0, paren - 1);
					if (!openParens.isEmpty()) {
						openParens.pop();
					}
				}
				else if (c == ',' && !openParens.isEmpty()) {
					openParens.peek()[1]++;
				}
				else if (c == '[') {
					square++;
				}
				else if (c == ']') {
					square = Math.max(0, square - 1);
				}
				if (OPERATOR_CHARS.indexOf(c) >= 0 && lastTokenEnd == i && !statement.isEmpty()
						&& isOperator(statement.get(statement.size() - 1))) {
					// "==", "::", "&&": one token
					statement.set(statement.size() - 1, statement.get(statement.size() - 1) + c);
				}
				else {
					statement.add(String.valueOf(c));
				}
				i++;
				lastTokenEnd = i;
			}
		}

		List<Scope> scopes = new ArrayList<>();
		String lastEnded = stack.isEmpty() ? lastEndedTop : stack.peek().lastEndedKeyword;
		stack.descendingIterator().forEachRemaining(f -> scopes.add(f.scope));
		return new LexicalContext(prefix, new TextRange(wordStart, wordEnd), qualifier, qualifierStart, afterAt,
				wordStart > 0 && text.charAt(wordStart - 1) == '.', nonCode, comment, scopes, statement, paren, callOf(statement, openParens), ClauseReader.read(statement, openParens), technologyOf(statement, openParens), square,
				lastEnded, topLevel);
	}

	/** The call that the innermost open parenthesis is the argument list of: {@code name(} not preceded by a keyword ({@code if (}, {@code where (}) */
	private static CallSite callOf(List<String> statement, Deque<int[]> openParens) {
		if (openParens.isEmpty()) {
			return null;
		}
		int open = openParens.peek()[0];
		if (open < 1 || open > statement.size() - 1 || !isName(statement.get(open - 1)) || FMLKeywords.isKeyword(statement.get(open - 1))) {
			return null;
		}
		int argument = openParens.peek()[1];
		if (open >= 2 && "new".equals(statement.get(open - 2))) {
			return new CallSite(statement.get(open - 1), null, argument, true, null);
		}
		if (isNamedCreation(statement, open)) {
			return new CallSite(statement.get(open - 3), null, argument, true, statement.get(open - 1));
		}
		String qualifier = null;
		if (open >= 3 && ".".equals(statement.get(open - 2))) {
			String before = glue(statement.subList(0, open - 2));
			String path = before + ".";
			qualifier = path.substring(startOfQualifier(path, path.length() - 1), path.length() - 1);
			qualifier = qualifier.isEmpty() ? null : qualifier;
		}
		return new CallSite(statement.get(open - 1), qualifier, argument);
	}

	/** {@code new Name::scheme(}, with the parenthesis at {@code open} */
	private static boolean isNamedCreation(List<String> statement, int open) {
		return open >= 4 && "::".equals(statement.get(open - 2)) && "new".equals(statement.get(open - 4));
	}

	/** The tokens written back with no space, except between two words, which would run together ({@code return item} is not {@code returnitem}) */
	private static String glue(List<String> tokens) {
		StringBuilder sb = new StringBuilder();
		for (String token : tokens) {
			if (sb.length() > 0 && !token.isEmpty() && isIdentPart(sb.charAt(sb.length() - 1)) && isIdentPart(token.charAt(0))) {
				sb.append(' ');
			}
			sb.append(token);
		}
		return sb.toString();
	}

	/** {@code ALIAS::}, {@code with }, or the arguments of {@code ALIAS::Kind(} and of {@code with Kind(} */
	private static TechnologyRef technologyOf(List<String> statement, Deque<int[]> openParens) {
		String last = statement.isEmpty() ? null : statement.get(statement.size() - 1);
		if (!openParens.isEmpty()) {
			int open = openParens.peek()[0];
			if (("(".equals(last) || ",".equals(last)) && open >= 2 && isName(statement.get(open - 1))) {
				String keyword = statement.get(open - 1);
				if ("::".equals(statement.get(open - 2)) && open >= 3 && !isNamedCreation(statement, open)) {
					return new TechnologyRef(statement.get(open - 3), keyword, givenNames(statement, open));
				}
				if ("with".equals(statement.get(open - 2))) {
					return new TechnologyRef(null, keyword, givenNames(statement, open));
				}
			}
			return null;
		}
		if ("::".equals(last) && statement.size() >= 2) {
			return new TechnologyRef(statement.get(statement.size() - 2), null, List.of());
		}
		if ("with".equals(last)) {
			return new TechnologyRef(null, null, List.of());
		}
		return null;
	}

	/** The names of the arguments already given: the word before each {@code =} after the parenthesis at {@code open} */
	private static List<String> givenNames(List<String> statement, int open) {
		List<String> names = new ArrayList<>();
		for (int i = open + 1; i + 1 < statement.size(); i++) {
			if ("=".equals(statement.get(i + 1)) && isName(statement.get(i))) {
				names.add(statement.get(i));
			}
		}
		return names;
	}

	private static boolean isOperator(String token) {
		return !token.isEmpty() && OPERATOR_CHARS.indexOf(token.charAt(0)) >= 0;
	}

	/** @return the first token of a statement that is not a modifier, or null */
	static String keywordOf(List<String> statement) {
		for (String t : statement) {
			if (!MODIFIERS.contains(t)) {
				return t;
			}
		}
		return null;
	}

	private static final Set<String> DECLARING_KEYWORDS = Set.of("model", "concept", "event", "exception");

	/** What a brace opens, and the name its header gives to it */
	private static Scope scopeOf(List<String> header) {
		for (int i = 0; i < header.size(); i++) {
			String t = header.get(i);
			if (DECLARING_KEYWORDS.contains(t)) {
				String name = i + 1 < header.size() && isName(header.get(i + 1)) ? header.get(i + 1) : null;
				return new Scope(BraceKind.DECLARATIONS, t, name, -1);
			}
			if ("enum".equals(t)) {
				return new Scope(BraceKind.OTHER, t, i + 1 < header.size() && isName(header.get(i + 1)) ? header.get(i + 1) : null, -1);
			}
		}
		String introducer = keywordOf(header);
		int open = header.indexOf("(");
		if (open <= 0) {
			// "List<Box> boxes {": what is written before the name is the type of a property
			return new Scope(BraceKind.BLOCK, introducer, null, -1, typeBefore(header));
		}
		// A behaviour: the name is the identifier before the first parenthesis (create::init(...) is named init)
		String name = isName(header.get(open - 1)) ? header.get(open - 1) : null;
		return new Scope(BraceKind.BLOCK, introducer, name, arityOf(header, open));
	}

	/** The type written in the header of a property: its tokens without the modifiers and without the name */
	private static String typeBefore(List<String> header) {
		List<String> tokens = new ArrayList<>(header);
		tokens.removeIf(MODIFIERS::contains);
		return tokens.size() < 2 ? null : glue(tokens.subList(0, tokens.size() - 1));
	}

	/** The arguments between the parenthesis that begins at {@code open} and its closing one: top-level commas plus one, 0 for none */
	private static int arityOf(List<String> header, int open) {
		int depth = 0;
		int commas = 0;
		boolean any = false;
		for (int i = open; i < header.size(); i++) {
			String t = header.get(i);
			if (t.equals("(")) {
				depth++;
			}
			else if (t.equals(")")) {
				depth--;
				if (depth == 0) {
					break;
				}
			}
			else if (t.chars().allMatch(c -> c == '<')) {
				depth += t.length();
				any = true;
			}
			else if (t.chars().allMatch(c -> c == '>')) {
				depth -= t.length();
			}
			else if (t.equals(",") && depth == 1) {
				commas++;
			}
			else {
				any = true;
			}
		}
		return any ? commas + 1 : 0;
	}

	private static boolean isName(String token) {
		return !token.isEmpty() && Character.isJavaIdentifierStart(token.charAt(0));
	}

	/** @return the index after the closing quote, or -1 when the string is not closed before {@code limit} */
	private static int endOfString(String text, int start, int limit) {
		char quote = text.charAt(start);
		int i = start + 1;
		while (i < limit) {
			char c = text.charAt(i);
			if (c == '\\') {
				i += 2;
			}
			else if (c == quote) {
				return i + 1;
			}
			else if (c == '\n' || c == '\r') {
				return -1;
			}
			else {
				i++;
			}
		}
		return -1;
	}

	/** @return the index after an annotation ({@code @Name} or {@code @Name(...)}), or -1 when its arguments are not closed before {@code limit} */
	private static int endOfAnnotation(String text, int start, int limit) {
		int i = start + 1;
		while (i < limit && (isIdentPart(text.charAt(i)) || text.charAt(i) == '.')) {
			i++;
		}
		int j = i;
		while (j < limit && Character.isWhitespace(text.charAt(j))) {
			j++;
		}
		if (j >= limit || text.charAt(j) != '(') {
			return i;
		}
		int depth = 0;
		while (j < limit) {
			char c = text.charAt(j);
			if (c == '"') {
				int end = endOfString(text, j, limit);
				if (end < 0) {
					return -1;
				}
				j = end;
				continue;
			}
			if (c == '(') {
				depth++;
			}
			else if (c == ')') {
				depth--;
				if (depth == 0) {
					return j + 1;
				}
			}
			j++;
		}
		return -1;
	}

	/** @return where the expression before a dot starts: identifiers and dots, with balanced parentheses and brackets (a call, an index) */
	private static int startOfQualifier(String text, int dot) {
		int i = dot;
		while (i > 0) {
			char c = text.charAt(i - 1);
			if (isIdentPart(c) || c == '.') {
				i--;
			}
			else if (c == ')' || c == ']') {
				char open = c == ')' ? '(' : '[';
				int depth = 0;
				int k = i - 1;
				while (k >= 0) {
					char d = text.charAt(k);
					if (d == c) {
						depth++;
					}
					else if (d == open) {
						depth--;
						if (depth == 0) {
							break;
						}
					}
					k--;
				}
				if (k < 0) {
					break;
				}
				i = k;
			}
			else {
				break;
			}
		}
		return i;
	}
}
