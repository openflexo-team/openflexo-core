package org.openflexo.foundation.fml.completion;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;

import org.openflexo.foundation.fml.completion.LexicalContext.BraceKind;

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
		final BraceKind kind;
		final String openerKeyword;
		String lastEndedKeyword;

		Frame(BraceKind kind, String openerKeyword) {
			this.kind = kind;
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
		int square = 0;
		boolean nonCode = false;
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
					break;
				}
				i = eol + 1;
			}
			else if (c == '/' && i + 1 < codeEnd && text.charAt(i + 1) == '*') {
				int end = text.indexOf("*/", i + 2);
				if (end < 0 || end + 2 > codeEnd) {
					nonCode = true;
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
				i++;
			}
			else if (c == '{') {
				String keyword = keywordOf(statement);
				stack.push(new Frame(classify(statement), keyword));
				statement.clear();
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
				paren = 0;
				square = 0;
				i++;
			}
			else {
				if (c == '(') {
					paren++;
				}
				else if (c == ')') {
					paren = Math.max(0, paren - 1);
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

		List<BraceKind> braces = new ArrayList<>();
		String lastEnded = stack.isEmpty() ? lastEndedTop : stack.peek().lastEndedKeyword;
		stack.descendingIterator().forEachRemaining(f -> braces.add(f.kind));
		return new LexicalContext(prefix, new TextRange(wordStart, wordEnd), qualifier, qualifierStart, afterAt,
				wordStart > 0 && text.charAt(wordStart - 1) == '.', nonCode, braces, statement, paren, square,
				lastEnded, topLevel);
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

	private static BraceKind classify(List<String> statement) {
		for (String t : statement) {
			switch (t) {
				case "model":
				case "concept":
				case "event":
				case "exception":
					return BraceKind.DECLARATIONS;
				case "enum":
					return BraceKind.OTHER;
				default:
					break;
			}
		}
		return BraceKind.BLOCK;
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
