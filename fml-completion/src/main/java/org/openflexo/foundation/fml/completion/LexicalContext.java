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
	public record Scope(BraceKind kind, String introducer, String name, int arity) {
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
	 */
	public record CallSite(String name, String qualifier, int argumentIndex) {
	}

	final String prefix;
	final TextRange replaceRange;
	final String qualifier;
	final int qualifierStart;
	final boolean afterAt;
	final boolean afterDot;
	final boolean nonCode;
	final String enclosingAnnotation;
	final List<BraceKind> braces;
	final List<Scope> scopes;
	final List<String> statement;
	final int parenDepth;
	final CallSite call;
	final int squareDepth;
	final String lastEndedStatementKeyword;
	final List<String> topLevelKeywords;

	LexicalContext(String prefix, TextRange replaceRange, String qualifier, int qualifierStart, boolean afterAt, boolean afterDot, boolean nonCode, String enclosingAnnotation, List<Scope> scopes,
			List<String> statement, int parenDepth, CallSite call, int squareDepth, String lastEndedStatementKeyword, List<String> topLevelKeywords) {
		this.prefix = prefix;
		this.replaceRange = replaceRange;
		this.qualifier = qualifier;
		this.qualifierStart = qualifierStart;
		this.afterAt = afterAt;
		this.afterDot = afterDot;
		this.nonCode = nonCode;
		this.enclosingAnnotation = enclosingAnnotation;
		this.scopes = List.copyOf(scopes);
		this.braces = scopes.stream().map(Scope::kind).toList();
		this.statement = List.copyOf(statement);
		this.parenDepth = parenDepth;
		this.call = call;
		this.squareDepth = squareDepth;
		this.lastEndedStatementKeyword = lastEndedStatementKeyword;
		this.topLevelKeywords = List.copyOf(topLevelKeywords);
	}
}
