package org.openflexo.foundation.lsp.navigation;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the documentation comment of a declaration from the text of an FML unit (the parser keeps no comment): the {@code /** ... *}{@code /}
 * comment that comes right before the declaration, its annotations ({@code @URI("...")}, {@code @Description("a (b)")}...) skipped. Any
 * other comment, or any other token, in between means no documentation. The text is cut into tokens first, so that a parenthesis or a
 * comment marker inside a string is not taken for one.
 */
class DocumentationComments {

	private enum Kind {
		DOC_COMMENT, COMMENT, STRING, IDENTIFIER, AT, OPEN, CLOSE, OTHER
	}

	private static class Token {
		final Kind kind;
		final int start;
		final int end;

		Token(Kind kind, int start, int end) {
			this.kind = kind;
			this.start = start;
			this.end = end;
		}
	}

	/**
	 * @param text
	 *            the text of the unit
	 * @param declarationStart
	 *            the offset where the declaration (after its annotations) starts: the line of its name
	 * @return the documentation, its stars and margins removed; null when there is none or it is empty
	 */
	static String before(String text, int declarationStart) {
		List<Token> tokens = tokenize(text, declarationStart);
		int i = tokens.size() - 1;
		// Skip the annotations, from the last one: @ name, optionally followed by its parenthesized arguments
		while (i >= 0) {
			int j = i;
			if (tokens.get(j).kind == Kind.CLOSE) {
				int depth = 0;
				for (; j >= 0; j--) {
					if (tokens.get(j).kind == Kind.CLOSE) {
						depth++;
					}
					else if (tokens.get(j).kind == Kind.OPEN && --depth == 0) {
						break;
					}
				}
				j--;
			}
			if (j >= 1 && tokens.get(j).kind == Kind.IDENTIFIER && tokens.get(j - 1).kind == Kind.AT) {
				i = j - 2;
			}
			else {
				break;
			}
		}
		if (i < 0 || tokens.get(i).kind != Kind.DOC_COMMENT) {
			return null;
		}
		Token comment = tokens.get(i);
		String body = text.substring(comment.start + 3, Math.max(comment.start + 3, comment.end - 2));
		StringBuilder result = new StringBuilder();
		for (String row : body.split("\\r\\n|\\r|\\n")) {
			String cleaned = row.replaceFirst("^\\s*\\*?\\s?", "").replaceFirst("\\s+$", "");
			if (result.length() > 0 || !cleaned.isEmpty()) {
				result.append(cleaned).append('\n');
			}
		}
		String documentation = result.toString().trim();
		return documentation.isEmpty() ? null : documentation;
	}

	/** The tokens of the text before an offset (whitespace left out) */
	private static List<Token> tokenize(String text, int limit) {
		List<Token> tokens = new ArrayList<>();
		int i = 0;
		int length = Math.min(limit, text.length());
		while (i < length) {
			char c = text.charAt(i);
			if (Character.isWhitespace(c)) {
				i++;
			}
			else if (c == '/' && i + 1 < length && text.charAt(i + 1) == '*') {
				int end = text.indexOf("*/", i + 2);
				end = end < 0 ? length : Math.min(end + 2, length);
				// "/**/" is an empty comment, not a documentation comment with no text
				boolean doc = i + 2 < length && text.charAt(i + 2) == '*' && !text.startsWith("/**/", i);
				tokens.add(new Token(doc ? Kind.DOC_COMMENT : Kind.COMMENT, i, end));
				i = end;
			}
			else if (c == '/' && i + 1 < length && text.charAt(i + 1) == '/') {
				int end = text.indexOf('\n', i);
				end = end < 0 ? length : end;
				tokens.add(new Token(Kind.COMMENT, i, end));
				i = end;
			}
			else if (c == '"' || c == '\'') {
				int end = i + 1;
				while (end < length && text.charAt(end) != c) {
					end += text.charAt(end) == '\\' ? 2 : 1;
				}
				end = Math.min(end + 1, length);
				tokens.add(new Token(Kind.STRING, i, end));
				i = end;
			}
			else if (Character.isJavaIdentifierStart(c)) {
				int end = i + 1;
				while (end < length && Character.isJavaIdentifierPart(text.charAt(end))) {
					end++;
				}
				tokens.add(new Token(Kind.IDENTIFIER, i, end));
				i = end;
			}
			else {
				tokens.add(new Token(c == '@' ? Kind.AT : c == '(' ? Kind.OPEN : c == ')' ? Kind.CLOSE : Kind.OTHER, i, i + 1));
				i++;
			}
		}
		return tokens;
	}
}
