package org.openflexo.foundation.fml.completion;

/**
 * Where the caret is, in terms of what can be written there. A site is the key of the extensibility of the engine: a case to complete is a
 * site and a {@link CompletionContributor} serving it. A site is added together with its first contributor.
 */
public enum Site {
	/** Before the model of a unit: namespaces, uses, imports, typedefs, then the modifiers and {@code model} */
	UNIT_TOP_LEVEL,
	/** In an {@code import} declaration */
	IMPORT,
	/** In a {@code use} declaration */
	USE_DECLARATION,
	/** Where a member of a model or of a concept begins: modifiers, nested declarations, behaviours, invariants */
	DECLARATION_BODY,
	/** After the name of a model or of a concept: its {@code extends} clause */
	INHERITANCE_CLAUSE,
	/** Where a statement begins, in the body of a behaviour */
	STATEMENT,
	/** In an expression, outside a binding path */
	EXPRESSION,
	/** After a dot: a member of what precedes it */
	BINDING_MEMBER,
	/** After an at sign: the name of an annotation */
	ANNOTATION_NAME,
	/** Where a type is written, primitive ones included: the arguments of a behaviour */
	TYPE,
	/** Where a reference type is written (a concept, a model, a Java class): after {@code extends}, {@code new}, {@code throws}, {@code catch (}, {@code select} */
	REFERENCE_TYPE,
	/** After the parts of a {@code select} or of a {@code match}: {@code from}, {@code where}, {@code in}, {@code unmatched} */
	CLAUSE,
	/** At the start of an argument of the {@code where} of a {@code match}: a property of the concept, which the argument gives a value to */
	MATCH_CRITERION,
	/** After {@code ALIAS::} or {@code with}: the name of a role, of an edition action, of a fetch request or of a behaviour of an adapter */
	TECHNOLOGY_OBJECT,
	/** At the start of an argument of a role, an action or a behaviour of an adapter: the name of one of its parameters */
	NAMED_ARGUMENT,
	/** In the braces of a property: its {@code get} and {@code set} behaviours */
	PROPERTY_BLOCK,
	/** After a name or a value in an expression: an operator is expected, so nothing is proposed (the help on a call stays) */
	AFTER_OPERAND,
	/** After a part of a header of a behaviour: {@code from} of a listener, {@code throws} and {@code with} after the parameters */
	SIGNATURE_CLAUSE,
	/** In a comment */
	COMMENT,
	/** In a documentation comment: its tags too */
	DOCUMENTATION_COMMENT,
	/** Nothing is known to be valid here (a comment, a string, a place that is not analysed yet): no proposal */
	NONE
}
