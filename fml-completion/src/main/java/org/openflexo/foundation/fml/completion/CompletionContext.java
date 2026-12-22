package org.openflexo.foundation.fml.completion;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.openflexo.connie.Bindable;
import org.openflexo.connie.BindingModel;
import org.openflexo.connie.BindingVariable;
import org.openflexo.connie.type.TypeUtils;
import org.openflexo.foundation.fml.FlexoConcept;
import org.openflexo.foundation.fml.editionaction.FetchRequestCondition;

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
	private Bindable disconnected;
	private boolean disconnectedRead;
	private BindingModel candidateModel;
	private List<CallCandidate> callCandidates;
	private boolean callCandidatesRead;
	private Type valueType;
	private boolean valueTypeRead;
	private static final Map<String, Type> PRIMITIVES = Map.of("boolean", Boolean.TYPE, "char", Character.TYPE, "byte", Byte.TYPE, "short",
			Short.TYPE, "int", Integer.TYPE, "long", Long.TYPE, "float", Float.TYPE, "double", Double.TYPE, "String", String.class);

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
			qualifierType = lexical.qualifier == null ? null : UnitReader.typeOf(lexical.qualifier, disconnectedBindable());
			qualifierTypeRead = true;
		}
		return qualifierType;
	}

	/** @return a bindable with the binding model and the factory of {@link #bindable()}, that is safe to build bindings on */
	public Bindable disconnectedBindable() {
		if (!disconnectedRead) {
			disconnectedRead = true;
			if (bindable() != null) {
				disconnected = UnitReader.disconnectedFrom(bindable());
				addCandidateOfSelect();
			}
		}
		return disconnected;
	}

	/** In the {@code where} of a {@code select}, the candidate under examination is {@code selected}, of the type looked for */
	private void addCandidateOfSelect() {
		LexicalContext.Clause clause = lexical.clause;
		if (clause == null || !clause.isSelect() || clause.stage() != LexicalContext.Clause.Stage.IN_WHERE) {
			return;
		}
		FlexoConcept concept = clauseConcept();
		BindingModel base = disconnected.getBindingModel();
		if (concept == null || base == null) {
			return;
		}
		// Based on the model of the unit: it listens to it until disposed of
		candidateModel = new BindingModel(base);
		candidateModel.addToBindingVariables(new BindingVariable(FetchRequestCondition.SELECTED, concept.getInstanceType(), false));
		disconnected = UnitReader.withBindingModel(disconnected, candidateModel);
	}

	/** What a reference type must be, according to what precedes it */
	public enum TypeExpectation {
		/** Any type */
		ANY,
		/** After {@code fire new} */
		EVENT,
		/** After {@code throw new} */
		EXCEPTION,
		/** In a {@code catch} or a {@code throws}: an exception or a built-in error type */
		EXCEPTION_OR_ERROR,
		/** After {@code select}: what has instances */
		CONCEPT
	}

	public TypeExpectation typeExpectation() {
		List<String> t = lexical.statement;
		if (site != Site.REFERENCE_TYPE || t.isEmpty()) {
			return TypeExpectation.ANY;
		}
		String last = t.get(t.size() - 1);
		String before = t.size() > 1 ? t.get(t.size() - 2) : null;
		if ("listen".equals(last)) {
			return TypeExpectation.EVENT;
		}
		if ("new".equals(last)) {
			return "fire".equals(before) ? TypeExpectation.EVENT : "throw".equals(before) ? TypeExpectation.EXCEPTION : TypeExpectation.ANY;
		}
		if ("select".equals(last) || "unique".equals(last) && "select".equals(before) || "match".equals(last)) {
			return TypeExpectation.CONCEPT;
		}
		if ("(".equals(last) && "catch".equals(before) || t.contains("throws")) {
			return TypeExpectation.EXCEPTION_OR_ERROR;
		}
		return TypeExpectation.ANY;
	}

	/** @return the type written before the braces of the property the caret is in ({@link Site#PROPERTY_BLOCK}) */
	public String propertyBlockType() {
		if (lexical.scopes.isEmpty()) {
			return null;
		}
		LexicalContext.Scope scope = lexical.scopes.get(lexical.scopes.size() - 1);
		return scope.type() != null ? scope.type() : scope.introducer();
	}

	/** @return what the caret writes about a technology adapter ({@code ALIAS::|}), or null */
	public LexicalContext.TechnologyRef technology() {
		return lexical.technology;
	}

	/** @return true in the members of a model or of a concept, false in the body of a behaviour */
	public boolean isAmongDeclarations() {
		return !lexical.braces.isEmpty() && lexical.braces.get(lexical.braces.size() - 1) == LexicalContext.BraceKind.DECLARATIONS;
	}

	/** @return the {@code select} or {@code match} the caret is in, or null */
	public LexicalContext.Clause clause() {
		return lexical.clause;
	}

	/** @return the concept that the {@link #clause()} looks for, or null when unknown */
	public FlexoConcept clauseConcept() {
		if (lexical.clause == null || request.unit() == null) {
			return null;
		}
		// A nested concept of another unit is written Model$Concept: its own name is enough here
		String name = lexical.clause.typeName();
		name = name.substring(Math.max(name.lastIndexOf('$'), name.lastIndexOf('.')) + 1);
		return request.unit().lookupFlexoConceptWithName(name);
	}

	/** Releases what the context listens to; the engine calls it once the request is answered */
	void dispose() {
		if (candidateModel != null) {
			candidateModel.delete();
			candidateModel = null;
		}
	}

	/** @return the call whose arguments the caret is in ({@code first.greet("a", |}), or null */
	public LexicalContext.CallSite callSite() {
		return lexical.call;
	}

	/** @return what that call may be calling (the overloads), empty when unknown. Computed on first use. */
	public List<CallCandidate> callCandidates() {
		if (!callCandidatesRead) {
			callCandidates = UnitReader.candidatesOf(lexical.call, disconnectedBindable(), unit());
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

	/** @return true when the caret is before or after the braces of every declaration: the place of the annotations of the model */
	public boolean isAtTopLevel() {
		return lexical.braces.isEmpty();
	}

	/**
	 * @return true when a name of that type is what is expected where the caret is: the argument of a call, the right side of an assignment or of
	 *         an initial value, the value of a {@code return}, the collection of a {@code for}
	 */
	public boolean isExpected(Type type) {
		if (type == null) {
			return false;
		}
		if (lexical.call != null) {
			return expectedArgumentTypes().stream().anyMatch(expected -> TypeUtils.isTypeAssignableFrom(expected, type));
		}
		List<String> t = lexical.statement;
		if (t.size() >= 4 && "for".equals(t.get(0)) && ":".equals(t.get(t.size() - 1))) {
			Type element = typeNamed(t.get(2));
			if (element == null || !(type instanceof ParameterizedType collection) || collection.getActualTypeArguments().length != 1) {
				return false;
			}
			Class<?> base = TypeUtils.getBaseClass(type);
			return base != null && Iterable.class.isAssignableFrom(base)
					&& TypeUtils.isTypeAssignableFrom(element, collection.getActualTypeArguments()[0]);
		}
		Type expected = valueType();
		return expected != null && expected != Object.class && TypeUtils.isTypeAssignableFrom(expected, type);
	}

	/** The type of the value being written after {@code =} or {@code return}; computed on first use */
	private Type valueType() {
		if (!valueTypeRead) {
			valueTypeRead = true;
			List<String> t = lexical.statement;
			if (!t.isEmpty() && "return".equals(t.get(t.size() - 1))) {
				valueType = typeNamed(returnTypeName());
			}
			else if (t.size() >= 2 && "=".equals(t.get(t.size() - 1))) {
				List<String> left = t.subList(0, t.size() - 1);
				int size = left.size();
				if (size >= 2 && isName(left.get(size - 1)) && isName(left.get(size - 2))) {
					// "Type name =": a declaration says the type
					valueType = typeNamed(left.get(size - 2));
				}
				else {
					valueType = UnitReader.typeOf(String.join("", left), disconnectedBindable());
				}
			}
		}
		return valueType;
	}

	private static boolean isName(String token) {
		return !token.isEmpty() && Character.isJavaIdentifierStart(token.charAt(0));
	}

	/** @return the return type written in the header of the behaviour whose body holds the caret, or null */
	private String returnTypeName() {
		List<LexicalContext.Scope> scopes = lexical.scopes;
		for (int i = 1; i < scopes.size(); i++) {
			if (scopes.get(i - 1).kind() == LexicalContext.BraceKind.DECLARATIONS && scopes.get(i).kind() == LexicalContext.BraceKind.BLOCK) {
				return scopes.get(i).introducer();
			}
		}
		return null;
	}

	/** The primitive types, {@code String} and the concepts: what a name alone designates */
	private Type typeNamed(String name) {
		if (name == null) {
			return null;
		}
		Type primitive = PRIMITIVES.get(name);
		if (primitive != null) {
			return primitive;
		}
		FlexoConcept concept = unit() != null ? unit().lookupFlexoConceptWithName(name) : null;
		return concept != null ? concept.getInstanceType() : null;
	}

	/** @return true when what follows the word being typed, on its line, begins with {@code token}: it is already written */
	public boolean isFollowedBy(String token) {
		String text = request.text();
		int i = replaceRange().end();
		while (i < text.length() && (text.charAt(i) == ' ' || text.charAt(i) == '\t')) {
			i++;
		}
		return text.startsWith(token, i);
	}

	/** @return true when an annotation is written above the caret, at the top of the unit: the header is over */
	public boolean isAfterAnnotation() {
		return Pattern.compile("(?m)^[ \t]*@").matcher(request.text().substring(0, replaceRange().start())).find();
	}

	/** @return true when a {@code namespace} is declared below the caret: nothing else of the header may be written above it */
	public boolean isFollowedByNamespace() {
		return Pattern.compile("(?m)^[ \t]*namespace\\b").matcher(request.text().substring(replaceRange().end())).find();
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
