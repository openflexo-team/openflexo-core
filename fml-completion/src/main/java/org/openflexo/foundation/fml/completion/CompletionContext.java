package org.openflexo.foundation.fml.completion;

import java.lang.reflect.Type;
import java.util.List;

import org.openflexo.connie.Bindable;

/**
 * Where the caret is and what is known about it, computed once per request by {@link ContextAnalyzer} and read by the contributors.
 *
 * <p>
 * Today it comes from the text alone ({@link #site()}, the prefix, the qualifier, the tokens of the current statement); what the unit knows
 * (the type of the qualifier, the binding model, the enclosing object) is added with the contributors that need it.
 * </p>
 */
public final class CompletionContext {

	private final CompletionRequest request;
	private final Site site;
	private final LexicalContext lexical;
	private Bindable bindable;
	private boolean bindableRead;
	private Type qualifierType;
	private boolean qualifierTypeRead;
	private List<CallCandidate> callCandidates;
	private boolean callCandidatesRead;

	CompletionContext(CompletionRequest request, Site site, LexicalContext lexical) {
		this.request = request;
		this.site = site;
		this.lexical = lexical;
	}

	/** @return the unit of the last good parse, or null when the request has none */
	public org.openflexo.foundation.fml.FMLCompilationUnit unit() {
		return request.unit();
	}

	public CompletionRequest request() {
		return request;
	}

	public Site site() {
		return site;
	}

	/** @return the word typed before the caret, possibly empty */
	public String prefix() {
		return lexical.prefix;
	}

	/** @return what a proposal replaces: the word around the caret */
	public TextRange replaceRange() {
		return lexical.replaceRange;
	}

	/** @return the expression before the dot that precedes the word ({@code a.b} for {@code a.b.fo|}), or null */
	public String qualifier() {
		return lexical.qualifier;
	}

	/**
	 * @return the object of the unit that holds the caret, seen as the context of the bindings written there (its binding model and its
	 *         binding factory); null when the request has no unit. Computed on first use.
	 */
	public Bindable bindable() {
		if (!bindableRead) {
			bindable = UnitReader.bindableAt(request, lexical);
			bindableRead = true;
		}
		return bindable;
	}

	/** @return the type of {@link #qualifier()} in the context of the caret; null when there is no qualifier or when it does not resolve */
	public Type qualifierType() {
		if (!qualifierTypeRead) {
			qualifierType = lexical.qualifier == null ? null : UnitReader.typeOf(lexical.qualifier, bindable());
			qualifierTypeRead = true;
		}
		return qualifierType;
	}

	/** @return a bindable with the binding model and the factory of {@link #bindable()}, that is safe to build bindings on */
	public Bindable disconnectedBindable() {
		return bindable() == null ? null : UnitReader.disconnectedFrom(bindable());
	}

	/** @return the call whose arguments the caret is in ({@code first.greet("a", |}), or null */
	public LexicalContext.CallSite callSite() {
		return lexical.call;
	}

	/** @return what that call may be calling (the overloads), empty when unknown. Computed on first use. */
	public List<CallCandidate> callCandidates() {
		if (!callCandidatesRead) {
			callCandidates = UnitReader.candidatesOf(lexical.call, bindable());
			callCandidatesRead = true;
		}
		return callCandidates;
	}

	/** @return the types the argument at the caret may have, one for each overload that has such an argument; empty when unknown */
	public List<Type> expectedArgumentTypes() {
		List<Type> expected = new java.util.ArrayList<>();
		if (lexical.call != null) {
			for (CallCandidate candidate : callCandidates()) {
				if (candidate.parameters().size() > lexical.call.argumentIndex()
						&& candidate.parameters().get(lexical.call.argumentIndex()).type() != null) {
					expected.add(candidate.parameters().get(lexical.call.argumentIndex()).type());
				}
			}
		}
		return expected;
	}

	/** @return the annotation whose arguments the caret is in ({@code UI} for {@code @UI(@|}), or null */
	public String enclosingAnnotation() {
		return lexical.enclosingAnnotation;
	}

	/** @return true when the caret is before or after the braces of every declaration: the place of the annotations of the model */
	public boolean isAtTopLevel() {
		return lexical.braces.isEmpty();
	}

	/** @return the tokens of the current statement before the word, without its annotations ({@code public}, {@code abstract}, {@code concept}...) */
	public List<String> statementTokens() {
		return lexical.statement;
	}

	/** @return the last token before the word, or null at the start of a statement */
	public String lastToken() {
		return lexical.statement.isEmpty() ? null : lexical.statement.get(lexical.statement.size() - 1);
	}

	/**
	 * @return the first keyword (modifiers apart) of the statement that ended last at the level of the caret ({@code if} after
	 *         {@code if (a) b;}, {@code try} after a {@code try} block), or null
	 */
	public String lastEndedStatementKeyword() {
		return lexical.lastEndedStatementKeyword;
	}

	/** @return the first keywords of the top-level declarations that are over: {@code use}, {@code import}, {@code model}... */
	public List<String> topLevelKeywords() {
		return lexical.topLevelKeywords;
	}

	/**
	 * @return true when an edition action ({@code select}, {@code log}...) is accepted at the caret: where a statement begins, and on the
	 *         right of an assignment, after {@code return}, or after the colon of an enhanced {@code for}
	 */
	public boolean isActionAllowed() {
		if (site == Site.STATEMENT) {
			return true;
		}
		if (site != Site.EXPRESSION) {
			return false;
		}
		String last = lastToken();
		return lexical.parenDepth == 0 && ("=".equals(last) || "return".equals(last)) || ":".equals(last);
	}
}
