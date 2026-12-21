package org.openflexo.foundation.fml.completion;

import java.util.List;
import java.util.Set;


/** Decides the {@link Site} of a request from the lexical reading of its text */
final class ContextAnalyzer {

	private static final Set<String> CONTROL_HEADERS = Set.of("if", "while", "for");

	private ContextAnalyzer() {
	}

	static CompletionContext analyze(CompletionRequest request) {
		LexicalContext lexical = LexicalScanner.scan(request.text(), request.offset());
		return new CompletionContext(request, siteOf(lexical), lexical);
	}

	private static Site siteOf(LexicalContext lx) {
		if (lx.nonCode || lx.squareDepth > 0) {
			return Site.NONE;
		}
		if (lx.afterDot && lx.qualifier == null) {
			// A dot after something that is not a path (a literal, a space): no member is known to follow it
			return Site.NONE;
		}
		if (lx.afterAt) {
			return Site.ANNOTATION_NAME;
		}
		List<String> st = lx.statement;
		String keyword = LexicalScanner.keywordOf(st);
		if (lx.braces.isEmpty()) {
			return topLevelSite(lx, st, keyword);
		}
		switch (lx.braces.get(lx.braces.size() - 1)) {
			case DECLARATIONS:
				if (keyword == null) {
					return lx.qualifier == null ? Site.DECLARATION_BODY : Site.NONE;
				}
				return declarationHeaderSite(st, keyword, lx);
			case BLOCK:
				return blockSite(lx, st, keyword);
			default:
				return Site.NONE;
		}
	}

	private static Site topLevelSite(LexicalContext lx, List<String> st, String keyword) {
		if (lx.topLevelKeywords.contains("model")) {
			return Site.NONE;
		}
		if (keyword == null) {
			return lx.qualifier == null ? Site.UNIT_TOP_LEVEL : Site.NONE;
		}
		switch (keyword) {
			case "import":
				return Site.IMPORT;
			case "use":
				return Site.USE_DECLARATION;
			default:
				return declarationHeaderSite(st, keyword, lx);
		}
	}

	/** After {@code model} or {@code concept} and its name: the extends clause; anything else of a header is not analysed */
	private static Site declarationHeaderSite(List<String> st, String keyword, LexicalContext lx) {
		if (lx.qualifier == null && ("model".equals(keyword) || "concept".equals(keyword)) && declarationTokens(st) == 2
				&& isName(st.get(st.size() - 1))) {
			return Site.INHERITANCE_CLAUSE;
		}
		return Site.NONE;
	}

	private static int declarationTokens(List<String> st) {
		int n = 0;
		for (String t : st) {
			if (!LexicalScanner.MODIFIERS.contains(t)) {
				n++;
			}
		}
		return n;
	}

	private static boolean isName(String token) {
		return !token.isEmpty() && Character.isJavaIdentifierStart(token.charAt(0));
	}

	private static Site blockSite(LexicalContext lx, List<String> st, String keyword) {
		if (lx.parenDepth > 0 || keyword != null && !isStatementStart(st)) {
			return lx.qualifier != null ? Site.BINDING_MEMBER : Site.EXPRESSION;
		}
		return lx.qualifier != null ? Site.BINDING_MEMBER : Site.STATEMENT;
	}

	/** The statement so far is empty, an {@code else}, or the header of an {@code if}/{@code while}/{@code for} that is closed */
	private static boolean isStatementStart(List<String> st) {
		if (st.isEmpty()) {
			return true;
		}
		if (st.size() == 1 && "else".equals(st.get(0))) {
			return true;
		}
		return CONTROL_HEADERS.contains(st.get(0)) && ")".equals(st.get(st.size() - 1));
	}
}
