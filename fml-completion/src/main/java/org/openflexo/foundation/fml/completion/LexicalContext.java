package org.openflexo.foundation.fml.completion;

import java.util.List;

/**
 * What a reading of the text before the caret tells, with no parse: the word being typed, the qualifier before it, and where the caret is in
 * the nesting of the braces and in the current statement. Built by {@link LexicalScanner}.
 */
public final class LexicalContext {

	/** What a brace opens */
	public enum BraceKind {
		/** The members of a model, a concept, an event, an exception */
		DECLARATIONS,
		/** A body of statements: behaviour, {@code if}, {@code while}... */
		BLOCK,
		/** Anything else (the values of an enum) */
		OTHER
	}

	/**
	 * A brace that is open at the caret, and what its header says: the name of the declaration it belongs to, which is what lets the unit give
	 * the object that holds the caret without depending on any position of an older text.
	 *
	 * @param kind
	 *            what the brace opens
	 * @param introducer
	 *            the first keyword of the header that is not a modifier ({@code concept}, {@code create}...), or the name of a method; null for
	 *            an anonymous block
	 * @param name
	 *            the name of the model or of the concept ({@code concept Item}), the name of the behaviour ({@code twice()},
	 *            {@code create::init()}); null when the header has none
	 * @param arity
	 *            the number of arguments of the behaviour, -1 when the header has no parenthesis
	 */
	public record Scope(BraceKind kind, String introducer, String name, int arity, String type) {
		public Scope(BraceKind kind, String introducer, String name, int arity) {
			this(kind, introducer, name, arity, null);
		}
	}

	/**
	 * The call whose arguments the caret is in: {@code first.greet("a", |} is the call of {@code greet} on {@code first}, at its second argument
	 *
	 * @param name
	 *            what is called
	 * @param qualifier
	 *            the expression it is called on ({@code first}), or null for a bare call
	 * @param argumentIndex
	 *            the argument the caret is in, from 0
	 * @param creation
	 *            {@code new Name(}: the name is a concept, and what is called is one of its creation schemes
	 * @param scheme
	 *            the name of the creation scheme of {@code new Name::scheme(}, or null
	 */
	public record CallSite(String name, String qualifier, int argumentIndex, boolean creation, String scheme) {
		public CallSite(String name, String qualifier, int argumentIndex) {
			this(name, qualifier, argumentIndex, false, null);
		}
	}

	/**
	 * The {@code select}, {@code match} or {@code begin match} the caret is in (spec 10.2, 10.9)
	 *
	 * @param action
	 *            {@code select}, {@code match} or {@code begin match}
	 * @param typeName
	 *            the type looked for, as written ({@code Article}, {@code Other$Item})
	 * @param stage
	 *            where the caret is in the clause
	 * @param atStartOfCriterion
	 *            directly in the parentheses of the {@code where}, at the start of an argument
	 */
	public record Clause(String action, String typeName, Stage stage, boolean atStartOfCriterion) {
		public enum Stage {
			/** After the type: {@code from} comes next */
			AFTER_TYPE,
			/** After the matching set of a {@code match}: {@code from} comes next */
			AFTER_IN,
			/** After the source: {@code where} or {@code unmatched} */
			AFTER_FROM,
			/** Inside the parentheses of the {@code where} */
			IN_WHERE,
			/** After the closed {@code where} of a match: {@code unmatched} */
			AFTER_WHERE
		}

		public boolean isSelect() {
			return "select".equals(action);
		}
	}

	/**
	 * What the caret is writing about a technology adapter: {@code ALIAS::|}, {@code with |} or the arguments of {@code ALIAS::Kind(|}
	 *
	 * @param alias
	 *            the alias of the {@code use} declaration, or null when none is written ({@code with ConceptInstance(|})
	 * @param keyword
	 *            the name of the role, of the action or of the behaviour whose arguments the caret is in, or null when it is being written
	 * @param given
	 *            the names of the arguments already written
	 */
	public record TechnologyRef(String alias, String keyword, List<String> given) {
	}

	/** The kind of comment the caret is in */
	public enum Comment {
		LINE, BLOCK, DOCUMENTATION
	}

	final String prefix;
	final TextRange replaceRange;
	final String qualifier;
	final int qualifierStart;
	final boolean afterAt;
	final boolean afterDot;
	final boolean nonCode;
	final Comment comment;
	final List<BraceKind> braces;
	final List<Scope> scopes;
	final List<String> statement;
	final int parenDepth;
	final CallSite call;
	final Clause clause;
	final TechnologyRef technology;
	final int squareDepth;
	final String lastEndedStatementKeyword;
	final List<String> topLevelKeywords;

	LexicalContext(String prefix, TextRange replaceRange, String qualifier, int qualifierStart, boolean afterAt, boolean afterDot, boolean nonCode, Comment comment, List<Scope> scopes,
			List<String> statement, int parenDepth, CallSite call, Clause clause, TechnologyRef technology, int squareDepth, String lastEndedStatementKeyword, List<String> topLevelKeywords) {
		this.prefix = prefix;
		this.replaceRange = replaceRange;
		this.qualifier = qualifier;
		this.qualifierStart = qualifierStart;
		this.afterAt = afterAt;
		this.afterDot = afterDot;
		this.nonCode = nonCode;
		this.comment = comment;
		this.scopes = List.copyOf(scopes);
		this.braces = scopes.stream().map(Scope::kind).toList();
		this.statement = List.copyOf(statement);
		this.parenDepth = parenDepth;
		this.call = call;
		this.clause = clause;
		this.technology = technology;
		this.squareDepth = squareDepth;
		this.lastEndedStatementKeyword = lastEndedStatementKeyword;
		this.topLevelKeywords = List.copyOf(topLevelKeywords);
	}
}
