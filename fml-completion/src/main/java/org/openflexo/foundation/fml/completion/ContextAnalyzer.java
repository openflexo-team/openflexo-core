package org.openflexo.foundation.fml.completion;

import java.util.List;
import java.util.Set;

import org.openflexo.foundation.fml.FMLKeywords;


/** Decides the {@link Site} of a request from the lexical reading of its text */
final class ContextAnalyzer {

	private static final Set<String> CONTROL_HEADERS = Set.of("if", "while", "for");

	private static final Set<String> OPERANDS = Set.of("this", "super", "true", "false", "null", "int", "short", "long", "float", "double",
			"char", "byte", "boolean");
	private static final Set<String> PRIMITIVES = Set.of("int", "short", "long", "float", "double", "char", "byte", "boolean");

	private ContextAnalyzer() {
	}

	static CompletionContext analyze(CompletionRequest request) {
		LexicalContext lexical = LexicalScanner.scan(request.text(), request.offset());
		Site site = siteOf(lexical);
		if (site == Site.EXPRESSION && endsWithOperand(lexical.statement)) {
			site = Site.AFTER_OPERAND;
		}
		return new CompletionContext(request, site, lexical);
	}

	/** A name or a value is written: what comes next is an operator, not another name */
	private static boolean endsWithOperand(List<String> st) {
		if (st.isEmpty()) {
			return false;
		}
		String last = st.get(st.size() - 1);
		if (OPERANDS.contains(last) || "\"\"".equals(last)) {
			return true;
		}
		return !last.isEmpty() && Character.isJavaIdentifierPart(last.charAt(0)) && !FMLKeywords.isKeyword(last);
	}

	/** The braces that follow the type and the name of a property, among the members of a concept */
	private static boolean isPropertyBlock(LexicalContext lx) {
		int size = lx.scopes.size();
		if (size < 2 || lx.scopes.get(size - 2).kind() != LexicalContext.BraceKind.DECLARATIONS) {
			return false;
		}
		LexicalContext.Scope scope = lx.scopes.get(size - 1);
		String type = scope.introducer();
		return scope.arity() < 0 && type != null && (!FMLKeywords.isKeyword(type) || PRIMITIVES.contains(type));
	}

	private static Site siteOf(LexicalContext lx) {
		if (lx.comment != null) {
			return lx.comment == LexicalContext.Comment.DOCUMENTATION ? Site.DOCUMENTATION_COMMENT : Site.COMMENT;
		}
		if (lx.nonCode || lx.squareDepth > 0) {
			return Site.NONE;
		}
		if (lx.afterDot && lx.qualifier == null) {
			// A dot after something that is not a path (a literal, a space): no member is known to follow it
			return Site.NONE;
		}
		if (lx.afterAt) {
			return annotationSite(lx);
		}
		List<String> st = lx.statement;
		String keyword = LexicalScanner.keywordOf(st);
		if (lx.qualifier == null && lx.technology != null && !lx.braces.isEmpty()) {
			if (lx.technology.keyword() != null) {
				return Site.NAMED_ARGUMENT;
			}
			return Site.TECHNOLOGY_OBJECT;
		}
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
				if (isPropertyBlock(lx)) {
					if (st.isEmpty()) {
						return Site.PROPERTY_BLOCK;
					}
					return st.size() == 2 && "set".equals(st.get(0)) && "(".equals(st.get(1)) ? Site.TYPE : Site.NONE;
				}
				return blockSite(lx, st, keyword);
			default:
				return Site.NONE;
		}
	}

	/** An annotation precedes a declaration (spec 11.2): not a statement, nor an argument, nor a local variable */
	private static Site annotationSite(LexicalContext lx) {
		if (lx.parenDepth > 0 || !lx.braces.isEmpty() && lx.braces.get(lx.braces.size() - 1) != LexicalContext.BraceKind.DECLARATIONS) {
			return Site.NONE;
		}
		return Site.ANNOTATION_NAME;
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
		String last = st.isEmpty() ? null : st.get(st.size() - 1);
		if (lx.qualifier == null) {
			boolean listSeparator = ",".equals(last);
			if (st.contains("extends") && ("extends".equals(last) || listSeparator && !st.contains("(") && !st.contains("throws"))) {
				return Site.REFERENCE_TYPE;
			}
			if (st.contains("throws") && ("throws".equals(last) || listSeparator)) {
				return Site.REFERENCE_TYPE;
			}
			// The arguments of a behaviour: required? type name, ...
			if (lx.parenDepth == 1 && st.contains("(") && !st.contains("with") && !st.contains("listen")
					&& ("(".equals(last) || listSeparator || "required".equals(last))) {
				return Site.TYPE;
			}
		}
		if (lx.qualifier == null && !lx.braces.isEmpty() && isTypeArgument(st)) {
			return Site.REFERENCE_TYPE;
		}
		// listen Event from expression (spec 7.7)
		if (!lx.braces.isEmpty() && "listen".equals(keyword)) {
			if (lx.qualifier == null && st.size() == 1) {
				return Site.REFERENCE_TYPE;
			}
			if (lx.qualifier == null && st.size() == 2) {
				return Site.SIGNATURE_CLAUSE;
			}
			if (st.contains("from")) {
				return lx.qualifier != null ? Site.BINDING_MEMBER : Site.EXPRESSION;
			}
		}
		// After the parameters of a behaviour
		if (lx.qualifier == null && !lx.braces.isEmpty() && lx.parenDepth == 0 && ")".equals(last) && !st.contains("with")
				&& !st.contains("throws") && !st.contains("=") && !"assert".equals(keyword)) {
			return Site.SIGNATURE_CLAUSE;
		}
		// The initial value of a property, the default value of an argument
		if (!lx.braces.isEmpty() && st.contains("=")) {
			return lx.qualifier != null ? Site.BINDING_MEMBER : Site.EXPRESSION;
		}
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

	/** {@code List<|}: after the {@code <} of a type, whose name begins with a capital ({@code i < |} is a comparison) */
	private static boolean isTypeArgument(List<String> st) {
		int size = st.size();
		return size >= 2 && "<".equals(st.get(size - 1)) && Character.isUpperCase(st.get(size - 2).charAt(0));
	}

	private static Site blockSite(LexicalContext lx, List<String> st, String keyword) {
		if (lx.qualifier == null && isReferenceTypePlace(lx, st)) {
			return Site.REFERENCE_TYPE;
		}
		if (lx.qualifier == null && lx.clause != null) {
			switch (lx.clause.stage()) {
				case IN_WHERE:
					// A where of a match gives properties of the concept; one of a select is an expression on selected
					return lx.clause.atStartOfCriterion() && !lx.clause.isSelect() ? Site.MATCH_CRITERION : Site.EXPRESSION;
				case AFTER_FROM:
				case AFTER_TYPE:
				case AFTER_IN:
				case AFTER_WHERE:
					return Site.CLAUSE;
				default:
					break;
			}
		}
		if (lx.parenDepth > 0 || keyword != null && !isStatementStart(st)) {
			return lx.qualifier != null ? Site.BINDING_MEMBER : Site.EXPRESSION;
		}
		return lx.qualifier != null ? Site.BINDING_MEMBER : Site.STATEMENT;
	}

	/** After {@code new}, {@code catch (} and {@code select} (with its {@code unique}): a reference type is expected */
	private static boolean isReferenceTypePlace(LexicalContext lx, List<String> st) {
		if (st.isEmpty()) {
			return false;
		}
		String last = st.get(st.size() - 1);
		String beforeLast = st.size() > 1 ? st.get(st.size() - 2) : null;
		return "match".equals(last) || isTypeArgument(st) || "new".equals(last) || "instanceof".equals(last) || "as".equals(last) || "select".equals(last) || "unique".equals(last) && "select".equals(beforeLast)
				|| lx.parenDepth == 1 && "(".equals(last) && "catch".equals(beforeLast);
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
