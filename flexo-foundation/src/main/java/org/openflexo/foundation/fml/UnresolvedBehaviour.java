/**
 * 
 * Copyright (c) 2015, Openflexo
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

package org.openflexo.foundation.fml;

import org.openflexo.pamela.annotations.Getter;
import org.openflexo.pamela.annotations.ImplementationClass;
import org.openflexo.pamela.annotations.ModelEntity;
import org.openflexo.pamela.annotations.PropertyIdentifier;
import org.openflexo.pamela.annotations.Setter;
import org.openflexo.foundation.technologyadapter.TechnologyAdapterService;
import org.openflexo.pamela.annotations.DefineValidationRule;
import org.openflexo.pamela.validation.ValidationError;
import org.openflexo.pamela.validation.ValidationIssue;
import org.openflexo.pamela.validation.ValidationRule;

/**
 * A behaviour declared with a kind that cannot be resolved ({@code void foo() with JSON::JSONBehaviour() { ... }}): its technology adapter
 * is not on the classpath, or the kind is unknown (CORE-D-106). The counterpart, for behaviours, of
 * {@link org.openflexo.foundation.fml.editionaction.UnresolvedTechnologySpecificAction}.<br>
 * 
 * The behaviour keeps what was written so that it is printed back unchanged: the technology identifier when the kind was qualified, the
 * kind, and the text of its parameters. Its signature and its body are parsed as those of any behaviour, so that the rest of the unit
 * resolves; it is reported by validation.
 */
@ModelEntity
@ImplementationClass(UnresolvedBehaviour.UnresolvedBehaviourImpl.class)
public interface UnresolvedBehaviour extends FlexoBehaviour {

	@PropertyIdentifier(type = String.class)
	public static final String TA_ID_KEY = "TAId";
	@PropertyIdentifier(type = String.class)
	public static final String BEHAVIOUR_KIND_KEY = "behaviourKind";
	@PropertyIdentifier(type = String.class)
	public static final String PARAMETERS_TEXT_KEY = "parametersText";

	/**
	 * @return the identifier of the technology, as written before {@code ::}; null when the kind was not qualified
	 */
	@Getter(value = TA_ID_KEY)
	public String getTAId();

	@Setter(TA_ID_KEY)
	public void setTAId(String TAId);

	/**
	 * @return the kind of behaviour as written after {@code with} ({@code JSONBehaviour})
	 */
	@Getter(value = BEHAVIOUR_KIND_KEY)
	public String getBehaviourKind();

	@Setter(BEHAVIOUR_KIND_KEY)
	public void setBehaviourKind(String behaviourKind);

	/**
	 * @return the parameters of the kind as written, parentheses included ({@code (a=1)}); null when there were none
	 */
	@Getter(value = PARAMETERS_TEXT_KEY)
	public String getParametersText();

	@Setter(PARAMETERS_TEXT_KEY)
	public void setParametersText(String parametersText);

	/**
	 * @return the declaration that would resolve the kind (see {@link UnresolvedRole#getMissingUseDeclaration()}), or null
	 */
	public String getMissingUseDeclaration();

	public static abstract class UnresolvedBehaviourImpl extends FlexoBehaviourImpl implements UnresolvedBehaviour {

		@Override
		public String getMissingUseDeclaration() {
			TechnologyAdapterService service = getServiceManager() != null ? getServiceManager().getTechnologyAdapterService() : null;
			return UnresolvedRole.UnresolvedRoleImpl.getMissingUseDeclaration(this, getTAId(),
					modelSlotClass -> service.getFlexoBehaviour(modelSlotClass, getBehaviourKind()));
		}
	}

	@DefineValidationRule
	public static class BehaviourMustBeResolved extends ValidationRule<BehaviourMustBeResolved, UnresolvedBehaviour> {
		public BehaviourMustBeResolved() {
			super(UnresolvedBehaviour.class, "behaviour_must_be_resolved");
		}

		@Override
		public ValidationIssue<BehaviourMustBeResolved, UnresolvedBehaviour> applyValidation(UnresolvedBehaviour behaviour) {
			if (behaviour.getMissingUseDeclaration() != null) {
				return new ValidationError<>(this, behaviour,
						"cannot_resolve_behaviour_($validable.behaviourKind)_without_($validable.missingUseDeclaration)");
			}
			return new ValidationError<>(this, behaviour, "cannot_resolve_behaviour_($validable.behaviourKind)");
		}
	}
}
