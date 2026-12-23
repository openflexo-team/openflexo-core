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

import java.lang.reflect.Type;
import java.util.function.Function;

import org.openflexo.foundation.fml.rt.ActorReference;
import org.openflexo.foundation.fml.rt.FMLRTTechnologyAdapter;
import org.openflexo.foundation.fml.rt.FlexoConceptInstance;
import org.openflexo.foundation.technologyadapter.ModelSlot;
import org.openflexo.foundation.technologyadapter.TechnologyAdapter;
import org.openflexo.foundation.technologyadapter.TechnologyAdapterService;
import org.openflexo.pamela.annotations.DefineValidationRule;
import org.openflexo.pamela.annotations.Getter;
import org.openflexo.pamela.annotations.ImplementationClass;
import org.openflexo.pamela.annotations.ModelEntity;
import org.openflexo.pamela.annotations.PropertyIdentifier;
import org.openflexo.pamela.annotations.Setter;
import org.openflexo.pamela.validation.ValidationError;
import org.openflexo.pamela.validation.ValidationIssue;
import org.openflexo.pamela.validation.ValidationRule;
import org.openflexo.toolbox.JavaUtils;

/**
 * A role or a model slot declared with a kind that cannot be resolved ({@code JSONDocument network with JSONModelSlot();}): its
 * technology adapter is not on the classpath, or the kind is unknown (CORE-D-106). The counterpart, for roles, of {@link UnresolvedBehaviour}
 * and of {@link org.openflexo.foundation.fml.editionaction.UnresolvedTechnologySpecificAction}.<br>
 * 
 * The role keeps what was written so that it is printed back unchanged, by the normalized print too: the technology identifier when the
 * kind was qualified, the kind, and the text of its parameters. Its type, name, visibility and cardinality are those of any role, so that
 * the rest of the unit resolves; it is reported by validation, and holds no value at run time.
 */
@ModelEntity
@ImplementationClass(UnresolvedRole.UnresolvedRoleImpl.class)
public interface UnresolvedRole extends FlexoRole<Object> {

	@PropertyIdentifier(type = String.class)
	public static final String TA_ID_KEY = "TAId";
	@PropertyIdentifier(type = String.class)
	public static final String ROLE_KIND_KEY = "roleKind";
	@PropertyIdentifier(type = String.class)
	public static final String PARAMETERS_TEXT_KEY = "parametersText";

	@Override
	@Getter(value = TYPE_KEY, isStringConvertable = true)
	public Type getType();

	@Override
	@Setter(TYPE_KEY)
	public void setType(Type type);

	/**
	 * @return the identifier of the technology, as written before {@code ::}; null when the kind was not qualified
	 */
	@Getter(value = TA_ID_KEY)
	public String getTAId();

	@Setter(TA_ID_KEY)
	public void setTAId(String TAId);

	/**
	 * @return the kind of role as written after {@code with} ({@code JSONModelSlot})
	 */
	@Getter(value = ROLE_KIND_KEY)
	public String getRoleKind();

	@Setter(ROLE_KIND_KEY)
	public void setRoleKind(String roleKind);

	/**
	 * @return the parameters of the kind as written, parentheses included ({@code ()}, {@code (a=1)}); null when there were none
	 */
	@Getter(value = PARAMETERS_TEXT_KEY)
	public String getParametersText();

	@Setter(PARAMETERS_TEXT_KEY)
	public void setParametersText(String parametersText);

	/**
	 * @return the declaration that would resolve the kind, as to be written ({@code use org.openflexo.ta.json.JSONModelSlot as JSON;}): its
	 *         technology adapter is there, but the unit does not declare it; null when a {@code use} is not what is missing
	 */
	public String getMissingUseDeclaration();

	public static abstract class UnresolvedRoleImpl extends FlexoRoleImpl<Object> implements UnresolvedRole {

		private Type type;

		@Override
		public Type getType() {
			return type;
		}

		@Override
		public void setType(Type type) {
			if (requireChange(getType(), type)) {
				Type oldValue = this.type;
				this.type = type;
				notifyChange(TYPE_KEY, oldValue, type);
				notifyResultingTypeChanged();
			}
		}

		@Override
		public String getMissingUseDeclaration() {
			TechnologyAdapterService service = getServiceManager() != null ? getServiceManager().getTechnologyAdapterService() : null;
			return getMissingUseDeclaration(this, getTAId(), modelSlotClass -> service.getFlexoRole(modelSlotClass, getRoleKind()));
		}

		/**
		 * @param kindLookup
		 *            gives the class of the kind in the technology of a model slot class, or null
		 */
		static String getMissingUseDeclaration(FMLObject object, String taId,
				Function<Class<? extends ModelSlot<?, ?>>, Class<?>> kindLookup) {
			FMLCompilationUnit unit = object.getDeclaringCompilationUnit();
			if (unit == null || object.getServiceManager() == null) {
				return null;
			}
			// The declarations of the unit itself: a kind is resolved with them only
			for (UseModelSlotDeclaration use : unit.getUseDeclarations()) {
				if (use.getModelSlotClass() != null && kindLookup.apply(use.getModelSlotClass()) != null
						|| taId != null && taId.equals(use.getAbbrev())) {
					return null;
				}
			}
			// The model slot class that is itself the kind, else the first one that has it, by name (always the same answer)
			Class<? extends ModelSlot<?, ?>> missing = null;
			TechnologyAdapter<?> missingTechnology = null;
			for (TechnologyAdapter<?> ta : object.getServiceManager().getTechnologyAdapterService().getTechnologyAdapters()) {
				for (Class<? extends ModelSlot<?, ?>> modelSlotClass : ta.getAvailableModelSlotTypes()) {
					Class<?> found = kindLookup.apply(modelSlotClass);
					if (found != null && (missing == null || found == modelSlotClass
							|| kindLookup.apply(missing) != missing && modelSlotClass.getName().compareTo(missing.getName()) < 0)) {
						missing = modelSlotClass;
						missingTechnology = ta;
					}
				}
			}
			return missing == null ? null
					: "use " + missing.getName() + " as "
							+ (taId != null ? taId : JavaUtils.getConstantJavaName(missingTechnology.getIdentifier())) + ";";
		}

		@Override
		public boolean defaultBehaviourIsToBeDeleted() {
			return false;
		}

		/**
		 * The technology of the kind is not known. FML-RT, always available, is answered as for a {@link BasicProperty}: null would fail in
		 * {@link #getRoleTechnologyAdapter()}, whose registry does not accept a null key
		 */
		@Override
		public Class<? extends TechnologyAdapter> getRoleTechnologyAdapterClass() {
			return FMLRTTechnologyAdapter.class;
		}

		/**
		 * An unresolved role holds no value: there is nothing to copy
		 */
		@Override
		public RoleCloningStrategy defaultCloningStrategy() {
			return RoleCloningStrategy.Ignore;
		}

		/**
		 * An unresolved role holds no value: only reached when a unit that does not validate is executed
		 */
		@Override
		public ActorReference<Object> makeActorReference(Object object, FlexoConceptInstance fci) {
			throw new UnsupportedOperationException(
					"Role " + getName() + " cannot hold a value: its kind " + getRoleKind() + " cannot be resolved (technology adapter missing?)");
		}
	}

	@DefineValidationRule
	public static class RoleMustBeResolved extends ValidationRule<RoleMustBeResolved, UnresolvedRole> {
		public RoleMustBeResolved() {
			super(UnresolvedRole.class, "role_must_be_resolved");
		}

		@Override
		public ValidationIssue<RoleMustBeResolved, UnresolvedRole> applyValidation(UnresolvedRole role) {
			if (role.getMissingUseDeclaration() != null) {
				return new ValidationError<>(this, role, "cannot_resolve_role_($validable.roleKind)_without_($validable.missingUseDeclaration)");
			}
			return new ValidationError<>(this, role, "cannot_resolve_role_($validable.roleKind)");
		}
	}
}
