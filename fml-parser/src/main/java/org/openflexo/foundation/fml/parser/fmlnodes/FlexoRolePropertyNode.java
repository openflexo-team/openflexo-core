/**
 * 
 * Copyright (c) 2019, Openflexo
 * 
 * This file is part of FML-parser, a component of the software infrastructure 
 * developed at Openflexo.
 * 
 * 
 * Openflexo is dual-licensed under the European Union Public License (EUPL, either 
 * version 1.1 of the License, or any later version ), which is available at 
 * https://joinup.ec.europa.eu/software/page/eupl/licence-eupl
 * and the GNU General Public License (GPL, either version 3 of the License, or any 
 * later version), which is available at http://www.gnu.org/licenses/gpl.html .
 * 
 * You can redistribute it and/or modify under the terms of either of these licenses
 * 
 * If you choose to redistribute it and/or modify under the terms of the GNU GPL, you
 * must include the following additional permission.
 *
 *          Additional permission under GNU GPL version 3 section 7
 *
 *          If you modify this Program, or any covered work, by linking or 
 *          combining it with software containing parts covered by the terms 
 *          of EPL 1.0, the licensors of this Program grant you additional permission
 *          to convey the resulting work. * 
 * 
 * This software is distributed in the hope that it will be useful, but WITHOUT ANY 
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A 
 * PARTICULAR PURPOSE. 
 *
 * See http://www.openflexo.org/license.html for details.
 * 
 * 
 * Please contact Openflexo (openflexo-contacts@openflexo.org)
 * or visit www.openflexo.org if you need additional information.
 * 
 */

package org.openflexo.foundation.fml.parser.fmlnodes;

import java.lang.reflect.Type;
import java.util.logging.Logger;

import org.openflexo.p2pp.RawSource.RawSourceFragment;
import org.openflexo.foundation.fml.parser.node.PVariableDeclarator;
import org.openflexo.foundation.fml.parser.node.PExpression;
import org.openflexo.foundation.fml.parser.node.AInitializerExpressionVariableDeclarator;
import org.openflexo.foundation.fml.parser.ExpressionFactory;
import org.openflexo.connie.DataBinding.BindingDefinitionType;
import org.openflexo.connie.DataBinding;
import org.openflexo.foundation.InvalidNameException;
import org.openflexo.foundation.fml.FMLPropertyValue;
import org.openflexo.foundation.fml.FlexoConceptInstanceRole;
import org.openflexo.foundation.fml.FlexoConceptInstanceType;
import org.openflexo.foundation.fml.FlexoRole;
import org.openflexo.foundation.fml.UnresolvedRole;
import org.openflexo.foundation.fml.parser.FMLCompilationUnitSemanticsAnalyzer;
import org.openflexo.foundation.fml.parser.TypeFactory;
import org.openflexo.foundation.fml.parser.node.AFmlFullyQualifiedInnerConceptDecl;
import org.openflexo.foundation.fml.parser.node.AFmlInnerConceptDecl;
import org.openflexo.foundation.fml.parser.node.AJavaInnerConceptDecl;
import org.openflexo.foundation.fml.parser.node.PInnerConceptDecl;
import org.openflexo.p2pp.PrettyPrintContext.Indentation;

/**
 * Represents a {@link FlexoRole} declaration in FML source code
 * 
 * <pre>
 *    | {fml} visibility? type cardinality? identifier kw_with [role]:identifier fml_parameters? semi
 *    | {fml_fully_qualified} visibility? type cardinality? identifier kw_with [ta_id]:identifier colon_colon [role]:identifier fml_parameters? semi
 * </pre>
 * 
 * @author sylvain
 * 
 */
public class FlexoRolePropertyNode<N extends PInnerConceptDecl, R extends FlexoRole<?>> extends AbstractRolePropertyNode<N, R> {

	private static final Logger logger = Logger.getLogger(FlexoRolePropertyNode.class.getPackage().getName());

	public FlexoRolePropertyNode(N astNode, FMLCompilationUnitSemanticsAnalyzer analyzer) {
		super(astNode, analyzer);
	}

	public FlexoRolePropertyNode(R modelSlot, FMLCompilationUnitSemanticsAnalyzer analyzer) {
		super(modelSlot, analyzer);
	}

	@Override
	public R buildModelObjectFromAST(PInnerConceptDecl astNode) {

		Type type = TypeFactory.makeType(getPType(), getSemanticsAnalyzer().getTypingSpace());

		Class<? extends FlexoRole<?>> roleClass = null;
		if (astNode instanceof AFmlInnerConceptDecl) {
			roleClass = getFMLFactory().getRoleClass(((AFmlInnerConceptDecl) astNode).getRole());
		}
		if (astNode instanceof AFmlFullyQualifiedInnerConceptDecl) {
			roleClass = getFMLFactory().getRoleClass(((AFmlFullyQualifiedInnerConceptDecl) astNode).getTaId(),
					((AFmlFullyQualifiedInnerConceptDecl) astNode).getRole());
		}
		if (astNode instanceof AJavaInnerConceptDecl && type instanceof FlexoConceptInstanceType) {
			// In this case this is a FlexoConceptInstanceRole
			roleClass = FlexoConceptInstanceRole.class;
		}
		if (roleClass == null && (astNode instanceof AFmlInnerConceptDecl || astNode instanceof AFmlFullyQualifiedInnerConceptDecl)) {
			// A kind of role that cannot be resolved: its technology adapter is not on the classpath, or the kind is unknown (CORE-D-106).
			// It is kept as written, reported by validation
			roleClass = UnresolvedRole.class;
		}
		if (roleClass == null) {
			throwIssue("Cannot find roleClass", getFragment(astNode));
			return null;
		}

		R returned = (R) getFactory().newInstance(roleClass);
		if (returned instanceof UnresolvedRole) {
			UnresolvedRole unresolved = (UnresolvedRole) returned;
			if (astNode instanceof AFmlFullyQualifiedInnerConceptDecl) {
				unresolved.setTAId(((AFmlFullyQualifiedInnerConceptDecl) astNode).getTaId().getText());
			}
			unresolved.setRoleKind(getRoleFragment().getRawText());
			if (getFMLParameters() != null) {
				unresolved.setParametersText(getFMLParametersFragment().getRawText());
			}
		}
		returned.setVisibility(getVisibility(getPVisibility()));
		try {
			returned.setName(getLidentifierName().getText());
		} catch (InvalidNameException e) {
			throwIssue("Invalid name: " + (getLidentifierName().getText()));
		}
		returned.setCardinality(getCardinality(getPCardinality(), returned));
		returned.setType(type);
		// The initializer of a declaration written in the Java style ("Person first = new Person();") is the default value of the
		// role (CORE-D-51)
		PExpression initializerExpression = getJavaInitializerExpression();
		if (initializerExpression != null) {
			DataBinding defaultValueExpression = ExpressionFactory.makeDataBinding(initializerExpression, returned,
					BindingDefinitionType.GET, Object.class, getSemanticsAnalyzer(), this);
			returned.setDefaultValue(defaultValueExpression);
		}
		buildInitializer(getJavaVariableDeclarator(), returned);
		return returned;
	}

	private PVariableDeclarator getJavaVariableDeclarator() {
		if (getASTNode() instanceof AJavaInnerConceptDecl) {
			return ((AJavaInnerConceptDecl) getASTNode()).getVariableDeclarator();
		}
		return null;
	}

	private PExpression getJavaInitializerExpression() {
		return getInitializerExpression(getJavaVariableDeclarator());
	}

	private RawSourceFragment getInitializerAssignFragment() {
		if (getJavaVariableDeclarator() instanceof AInitializerExpressionVariableDeclarator) {
			return getFragment(((AInitializerExpressionVariableDeclarator) getJavaVariableDeclarator()).getAssign());
		}
		return null;
	}

	private RawSourceFragment getInitializerExpressionFragment() {
		PExpression expression = getJavaInitializerExpression();
		return expression != null ? getFragment(expression) : null;
	}

	/** The default value is written as an initializer of a declaration in the Java style, which has no 'with' clause */
	private boolean writesInitializer() {
		return getModelObject() != null && getModelObject().getDefaultValue() != null && getModelObject().getDefaultValue().isSet()
				&& !requiresWithClause();
	}

	/*
	 *   | {fml} visibility? type cardinality? identifier kw_with [role]:identifier fml_parameters? semi
	 *   | {fml_fully_qualified} visibility? type cardinality? identifier kw_with [ta_id]:identifier colon_colon [role]:identifier fml_parameters? semi
	 */
	@Override
	public void definePrettyPrint(boolean hasParsedVersion) {
		super.definePrettyPrint(hasParsedVersion);

		// @formatter:off
		append(dynamicContents(() -> getVisibilityAsString(getModelObject().getVisibility()), SPACE), getVisibilityFragment());
		append(dynamicContents(() -> serializeType(getModelObject().getType())).keepingParsedTextWhileUnchanged(), getTypeFragment());
		append(cardinalityContents(() -> getModelObject().getCardinality(), () -> getPCardinality()), getCardinalityFragment());
		append(dynamicContents(SPACE, () -> getModelObject().getName(), SPACE), getNameFragment());

		// TODO : handle case where no parameter is required and where no 'with' clause is required
		/*when(() -> requiresWithClause())
				.thenAppend(staticContents("", "with", SPACE), null)
				.thenAppend(when(() -> isFullQualified())
						.thenAppend(dynamicContents(() -> getFMLFactory().serializeTAId(getModelObject())), getTaIdFragment())
						.thenAppend(staticContents("::"), getColonColonFragment()))
				.thenAppend(dynamicContents(() -> serializeFlexoRoleName(getModelObject())), getRoleFragment())
				.thenAppend(when(() -> hasFMLProperties())
						.thenAppend(staticContents("("), getFMLParametersLParFragment())
						.thenAppend(childrenContents("", "",() -> getModelObject().getFMLPropertyValues(getFactory()), ", ", "", Indentation.DoNotIndent, FMLPropertyValue.class))
						.thenAppend(staticContents(")"), getFMLParametersRParFragment()))
				.thenAppend(staticContents(";"), getSemiFragment());*/

		// A declaration written in the Java style ("ConceptB b;") has no 'with' clause: it is written only once the role is no longer the
		// default one (CORE-D-33)
		when(() -> requiresWithClause()).thenAppend(staticContents("", "with", SPACE), getWithFragment());
		when(() -> requiresWithClause() && isFullQualified())
				.thenAppend(dynamicContents(() -> getFMLFactory().serializeTAId(getModelObject())), getTaIdFragment())
				.thenAppend(staticContents("::"), getColonColonFragment());
		// The name of the role keeps the text written ("FlexoConceptInstanceRole" for "ConceptInstance") while it does not change
		when(() -> requiresWithClause())
				.thenAppend(dynamicContents(() -> serializeFlexoRoleName(getModelObject())).keepingParsedTextWhileUnchanged(), getRoleFragment());
		// An unresolved role prints its parameters as they were written (CORE-D-106)
		when(() -> isUnresolved() && getUnresolvedParametersText() != null)
				.thenAppend(dynamicContents(() -> getUnresolvedParametersText()), getFMLParametersFragment());
		when(() -> !isUnresolved() && requiresWithClause() && requiresFMLParameters())
				.thenAppend(staticContents("("), getFMLParametersLParFragment())
				.thenAppend(childrenContents("", "",() -> getModelObject().getFMLPropertyValues(getFactory()), ",", "", Indentation.DoNotIndent, FMLPropertyValue.class))
				.thenAppend(staticContents(")"), getFMLParametersRParFragment());
		// The initializer of a declaration in the Java style, which has no 'with' clause (CORE-D-51)
		when(() -> writesInitializer()).thenAppend(staticContents("", "=", SPACE), getInitializerAssignFragment())
				.thenAppend(bindingContents(() -> getModelObject().getDefaultValue()), getInitializerExpressionFragment());
		when(() -> hasInitializer() && !requiresWithClause()).thenAppend(staticContents("", "=", SPACE), getInitializerActionAssignFragment(getJavaVariableDeclarator()))
				.thenAppend(childContents("", () -> getModelObject().getInitializer(), "", Indentation.DoNotIndent));
		append(staticContents(";"), getSemiFragment());
		// @formatter:on
	}

	protected boolean isUnresolved() {
		return getModelObject() instanceof UnresolvedRole;
	}

	protected String getUnresolvedParametersText() {
		return ((UnresolvedRole) getModelObject()).getParametersText();
	}

	/** The FML properties of the role that have a value */
	private boolean hasFMLPropertyValues() {
		return getModelObject() != null && getModelObject().getFMLPropertyValues(getFactory()) != null
				&& !getModelObject().getFMLPropertyValues(getFactory()).isEmpty();
	}

	/**
	 * The 'with' clause is written, except for a declaration written in the Java style ("ConceptB b;") whose role is still the default one: a
	 * concept instance role without property value
	 */
	protected boolean requiresWithClause() {
		if (getASTNode() instanceof AJavaInnerConceptDecl) {
			return !(getModelObject() instanceof FlexoConceptInstanceRole) || hasFMLPropertyValues();
		}
		return true;
	}

	/**
	 * The parameters of the role ("(container=this)") are written when the source has them, or when a property has a value; a clause written
	 * without parentheses ("with FlexoConceptInstanceRole") stays so while no property has a value. An object created by a model change
	 * writes them as before
	 */
	protected boolean requiresFMLParameters() {
		if (getASTNode() != null) {
			return getFMLParameters() != null || hasFMLPropertyValues();
		}
		return hasFMLProperties();
	}

}
