package org.openflexo.foundation.fml.completion.contributors;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.openflexo.foundation.fml.completion.CompletionContext;
import org.openflexo.foundation.fml.completion.CompletionContributor;
import org.openflexo.foundation.fml.completion.CompletionSink;
import org.openflexo.foundation.fml.completion.FMLCompletion;
import org.openflexo.foundation.fml.completion.LexicalContext;
import org.openflexo.foundation.fml.completion.Site;

/**
 * The keywords valid at a site, from the grammar of FML (spec chapters 3, 5, 7, 8 and 10), not the whole list of reserved words: after
 * {@code abstract} comes a declaration, not {@code if}; {@code else} is proposed after an {@code if}, and an {@code import} no more once a
 * {@code typedef} was written.
 */
public class KeywordContributor implements CompletionContributor {

	/** Below the names of the unit, which the user is more likely to want where both are valid */
	private static final double RELEVANCE = 5;

	/** The groups of the header of a unit, in the order the grammar imposes (spec 3.1) */
	private static final List<String> HEADER_GROUPS = List.of("namespace", "use", "import", "typedef");

	private static final List<String> VISIBILITIES = List.of("public", "protected", "private");

	/** What begins a member of a model or of a concept (spec 5.8) */
	private static final List<String> MEMBER_INTRODUCERS = List.of("concept", "model", "enum", "event", "exception", "create", "delete",
			"listen", "assert");

	/** What begins a statement (spec 8.1, 10.1) */
	private static final List<String> STATEMENT_KEYWORDS = List.of("if", "while", "do", "for", "return", "throw", "try", "new", "super");
	private static final List<String> ACTION_KEYWORDS = List.of("select", "delete", "log", "fire", "notify", "connect", "begin", "match",
			"end");

	private static final List<String> LITERALS = List.of("true", "false", "null");

	@Override
	public Set<Site> sites() {
		return Set.of(Site.UNIT_TOP_LEVEL, Site.IMPORT, Site.USE_DECLARATION, Site.DECLARATION_BODY, Site.INHERITANCE_CLAUSE,
				Site.STATEMENT, Site.EXPRESSION, Site.REFERENCE_TYPE, Site.CLAUSE, Site.SIGNATURE_CLAUSE);
	}

	@Override
	public void contribute(CompletionContext context, CompletionSink sink) {
		for (String keyword : keywordsAt(context)) {
			sink.add(FMLCompletion.keyword(keyword, context.replaceRange()).withRelevance(RELEVANCE));
		}
	}

	static List<String> keywordsAt(CompletionContext context) {
		List<String> out = new ArrayList<>();
		switch (context.site()) {
			case UNIT_TOP_LEVEL:
				topLevel(context, out);
				break;
			case IMPORT:
			case USE_DECLARATION:
				if (context.qualifier() == null && !context.statementTokens().contains("as") && isNameLike(context.lastToken())
						&& context.statementTokens().size() >= 2) {
					out.add("as");
				}
				break;
			case DECLARATION_BODY:
				declarationBody(context, out);
				break;
			case INHERITANCE_CLAUSE:
				out.add("extends");
				break;
			case STATEMENT:
				statement(context, out);
				break;
			case EXPRESSION:
				expression(context, out);
				break;
			case SIGNATURE_CLAUSE:
				if (context.statementTokens().contains("listen")) {
					out.add("from");
				}
				else {
					out.add("throws");
					// A creation or deletion scheme is not brought by a technology adapter
					if (!context.statementTokens().contains("create") && !context.statementTokens().contains("delete")) {
						out.add("with");
					}
				}
				break;
			case CLAUSE:
				clause(context, out);
				break;
			case REFERENCE_TYPE:
				if ("select".equals(context.lastToken())) {
					// select unique? Type from ...
					out.add("unique");
				}
				break;
			default:
				break;
		}
		return out;
	}

	private static void topLevel(CompletionContext context, List<String> out) {
		List<String> tokens = context.statementTokens();
		if (tokens.isEmpty()) {
			// The header groups still allowed: a group may repeat, but never come before one that was written
			int last = -1;
			for (String k : context.topLevelKeywords()) {
				last = Math.max(last, HEADER_GROUPS.indexOf(k));
			}
			if (context.isFollowedByNamespace()) {
				out.add("namespace");
			}
			else if (!context.isAfterAnnotation()) {
				out.addAll(HEADER_GROUPS.subList(Math.max(last, 0), HEADER_GROUPS.size()));
			}
		}
		modifiers(tokens, out);
		if (!tokens.contains("model")) {
			out.add("model");
		}
	}

	/** visibility? abstract? */
	private static void modifiers(List<String> tokens, List<String> out) {
		boolean hasVisibility = tokens.stream().anyMatch(VISIBILITIES::contains);
		if (!hasVisibility && !tokens.contains("abstract")) {
			out.addAll(VISIBILITIES);
		}
		if (!tokens.contains("abstract")) {
			out.add("abstract");
		}
	}

	private static void declarationBody(CompletionContext context, List<String> out) {
		List<String> tokens = context.statementTokens();
		modifiers(tokens, out);
		if (tokens.contains("abstract")) {
			// An abstract declaration is a model or a concept (an abstract property or method begins with a type)
			out.add("concept");
			out.add("model");
		}
		else {
			out.addAll(MEMBER_INTRODUCERS);
		}
	}

	private static void statement(CompletionContext context, List<String> out) {
		out.addAll(STATEMENT_KEYWORDS);
		out.addAll(ACTION_KEYWORDS);
		String previous = context.lastEndedStatementKeyword();
		if (context.statementTokens().isEmpty()) {
			if ("if".equals(previous) || "else".equals(previous)) {
				out.add("else");
			}
			if ("try".equals(previous) || "catch".equals(previous)) {
				out.add("catch");
				out.add("finally");
			}
		}
	}

	private static void expression(CompletionContext context, List<String> out) {
		if ("delete".equals(context.lastToken())) {
			return;
		}
		out.add("new");
		if ("throw".equals(context.lastToken())) {
			return;
		}
		out.addAll(LITERALS);
		// The initial value of a declaration is not in a body: no super, no action
		if (!context.isAmongDeclarations()) {
			out.add("super");
			if (context.isActionAllowed()) {
				out.addAll(ACTION_KEYWORDS);
			}
		}
	}

	/** What may follow the part of a select or of a match that is written (spec 10.1) */
	private static void clause(CompletionContext context, List<String> out) {
		LexicalContext.Clause clause = context.clause();
		if (clause == null) {
			return;
		}
		boolean match = "match".equals(clause.action());
		switch (clause.stage()) {
			case AFTER_TYPE:
				if (match) {
					out.add("in");
				}
				if (clause.isSelect()) {
					out.add("with");
				}
				out.add("from");
				break;
			case AFTER_IN:
				out.add("from");
				break;
			case AFTER_FROM:
				out.add("where");
				if (match) {
					out.add("unmatched");
				}
				break;
			case AFTER_WHERE:
				if (match) {
					out.add("unmatched");
				}
				break;
			default:
				break;
		}
	}

	private static boolean isNameLike(String token) {
		return token != null && !token.isEmpty() && Character.isJavaIdentifierPart(token.charAt(0));
	}
}
