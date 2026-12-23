/**
 * 
 * Copyright (c) 2014, Openflexo
 * 
 * This file is part of Flexo-foundation, a component of the software infrastructure 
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

package org.openflexo.foundation.fml.editionaction;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.openflexo.pamela.validation.ValidationWarning;
import org.openflexo.pamela.validation.ValidationRule;
import org.openflexo.pamela.validation.ValidationIssue;
import org.openflexo.pamela.validation.FixProposal;
import org.openflexo.foundation.fml.rt.CandidateEvaluationContext;
import org.openflexo.foundation.fml.rt.error.FMLEvaluation;
import org.openflexo.foundation.fml.rt.error.FMLExecutionException;
import java.util.logging.Logger;

import org.openflexo.connie.DataBinding;
import org.openflexo.connie.DataBinding.BindingDefinitionType;
import org.openflexo.foundation.fml.FlexoConcept;
import org.openflexo.foundation.fml.FlexoConceptObject;
import org.openflexo.foundation.fml.binding.FetchRequestConditionBindingModel;
import org.openflexo.foundation.fml.rt.RunTimeEvaluationContext;
import org.openflexo.foundation.fml.validation.BindingIsRequiredAndMustBeValid;
import org.openflexo.logging.FlexoLogger;
import org.openflexo.pamela.annotations.DefineValidationRule;
import org.openflexo.pamela.annotations.Getter;
import org.openflexo.pamela.annotations.ImplementationClass;
import org.openflexo.pamela.annotations.ModelEntity;
import org.openflexo.pamela.annotations.PropertyIdentifier;
import org.openflexo.pamela.annotations.Setter;

/**
 * An AbstractInvariant represents a structural constraint attached to an FlexoConcept
 * 
 * @author sylvain
 * 
 */
@ModelEntity
@ImplementationClass(FetchRequestCondition.FetchRequestConditionImpl.class)
public interface FetchRequestCondition extends FlexoConceptObject {

	public static final String SELECTED = "selected";

	@PropertyIdentifier(type = AbstractFetchRequest.class)
	public static final String ACTION_KEY = "action";

	@PropertyIdentifier(type = DataBinding.class)
	public static final String CONDITION_KEY = "condition";

	@Getter(value = ACTION_KEY /*, inverse = FetchRequest.CONDITIONS_KEY*/)
	public AbstractFetchRequest<?, ?, ?, ?> getAction();

	@Setter(ACTION_KEY)
	public void setAction(AbstractFetchRequest<?, ?, ?, ?> action);

	@Getter(value = CONDITION_KEY)
	public DataBinding<Boolean> getCondition();

	@Setter(CONDITION_KEY)
	public void setCondition(DataBinding<Boolean> condition);

	public boolean evaluateCondition(final Object proposedFetchResult, final RunTimeEvaluationContext evaluationContext)
			throws FMLExecutionException;

	public static abstract class FetchRequestConditionImpl extends FlexoConceptObjectImpl implements FetchRequestCondition {

		protected static final Logger logger = FlexoLogger.getLogger(FetchRequestCondition.class.getPackage().getName());

		// private FetchRequest fetchRequest;
		private DataBinding<Boolean> condition;

		public FetchRequestConditionImpl() {
			super();
		}

		@Override
		public FlexoConcept getFlexoConcept() {
			if (getAction() != null) {
				return getAction().getFlexoConcept();
			}
			return null;
		}

		private FetchRequestConditionBindingModel bindingModel;

		@Override
		public FetchRequestConditionBindingModel getBindingModel() {
			if (bindingModel == null) {
				bindingModel = new FetchRequestConditionBindingModel(this);
			}
			return bindingModel;
		}

		@Override
		public DataBinding<Boolean> getCondition() {
			if (condition == null) {
				condition = new DataBinding<>(this, Boolean.class, BindingDefinitionType.GET);
				condition.setBindingName("condition");
			}
			return condition;
		}

		@Override
		public void setCondition(DataBinding<Boolean> condition) {
			if (condition != null) {
				condition.setOwner(this);
				condition.setBindingName("condition");
				condition.setDeclaredType(Boolean.class);
				condition.setBindingDefinitionType(BindingDefinitionType.GET);
			}
			this.condition = condition;
		}

		@Override
		public boolean evaluateCondition(final Object proposedFetchResult, final RunTimeEvaluationContext evaluationContext)
				throws FMLExecutionException {
			// A failure, or a null, is an error, no longer a candidate left out (CORE-F-11)
			return FMLEvaluation.evaluateCondition(getCondition(),
					new CandidateEvaluationContext(SELECTED, proposedFetchResult, evaluationContext), this);
		}

		@Override
		public void revalidateBindings() {
			super.revalidateBindings();
			getCondition().rebuild();
		}

	}

	@DefineValidationRule
	public static class ConditionBindingIsRequiredAndMustBeValid extends BindingIsRequiredAndMustBeValid<FetchRequestCondition> {
		public ConditionBindingIsRequiredAndMustBeValid() {
			super("'condition'_binding_is_not_valid", FetchRequestCondition.class);
		}

		@Override
		public DataBinding<Boolean> getBinding(FetchRequestCondition object) {
			return object.getCondition();
		}
	}

	/**
	 * A condition is a test: it is written with {@code ==}. A {@code =} is the former notation, read as {@code ==} and reported here. The fix
	 * writes the condition again from the model, which holds the comparison.
	 */
	@DefineValidationRule
	public static class AssignmentNotationInConditionIsDeprecated
			extends ValidationRule<AssignmentNotationInConditionIsDeprecated, FetchRequestCondition> {

		// A string or character literal, skipped, or a '=' which is not part of another operator
		private static final Pattern ASSIGN = Pattern
				.compile("\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|(?<![=!<>+\\-*/%&|^])=(?!=)");

		public AssignmentNotationInConditionIsDeprecated() {
			super(FetchRequestCondition.class, "assignment_notation_in_condition_is_deprecated");
		}

		/** True when the text of a condition compares with a '=' */
		public static boolean usesAssignmentNotation(String text) {
			if (text == null) {
				return false;
			}
			Matcher m = ASSIGN.matcher(text);
			while (m.find()) {
				if (m.group().equals("=")) {
					return true;
				}
			}
			return false;
		}

		@Override
		public ValidationIssue<AssignmentNotationInConditionIsDeprecated, FetchRequestCondition> applyValidation(
				FetchRequestCondition condition) {
			if (!condition.getCondition().isSet() || !usesAssignmentNotation(condition.getCondition().getPrettyPrint())) {
				return null;
			}
			return new ValidationWarning<>(this, condition, "use_==_to_compare_in_a_condition", new UseEquals(this));
		}

		protected static class UseEquals extends FixProposal<AssignmentNotationInConditionIsDeprecated, FetchRequestCondition> {

			public UseEquals(AssignmentNotationInConditionIsDeprecated rule) {
				super("replace_=_with_==");
			}

			@Override
			protected void fixAction() {
				DataBinding<Boolean> condition = getValidable().getCondition();
				String text = condition.toString();
				// An expression equal to the current one would keep the text it was typed with: forget it first
				condition.setExpression(null);
				condition.setUnparsedBinding(text);
			}
		}
	}

}
