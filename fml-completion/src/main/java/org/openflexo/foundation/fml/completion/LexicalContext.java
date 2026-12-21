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

	final String prefix;
	final TextRange replaceRange;
	final String qualifier;
	final int qualifierStart;
	final boolean afterAt;
	final boolean afterDot;
	final boolean nonCode;
	final List<BraceKind> braces;
	final List<String> statement;
	final int parenDepth;
	final int squareDepth;
	final String lastEndedStatementKeyword;
	final List<String> topLevelKeywords;

	LexicalContext(String prefix, TextRange replaceRange, String qualifier, int qualifierStart, boolean afterAt, boolean afterDot, boolean nonCode, List<BraceKind> braces,
			List<String> statement, int parenDepth, int squareDepth, String lastEndedStatementKeyword, List<String> topLevelKeywords) {
		this.prefix = prefix;
		this.replaceRange = replaceRange;
		this.qualifier = qualifier;
		this.qualifierStart = qualifierStart;
		this.afterAt = afterAt;
		this.afterDot = afterDot;
		this.nonCode = nonCode;
		this.braces = List.copyOf(braces);
		this.statement = List.copyOf(statement);
		this.parenDepth = parenDepth;
		this.squareDepth = squareDepth;
		this.lastEndedStatementKeyword = lastEndedStatementKeyword;
		this.topLevelKeywords = List.copyOf(topLevelKeywords);
	}
}
