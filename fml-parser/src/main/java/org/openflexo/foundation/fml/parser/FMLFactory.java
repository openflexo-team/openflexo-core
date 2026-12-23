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

package org.openflexo.foundation.fml.parser;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import org.openflexo.foundation.fml.AbstractFMLTypingSpace;
import org.openflexo.foundation.fml.FMLModelFactory;
import org.openflexo.foundation.fml.FMLObject;
import org.openflexo.foundation.fml.FlexoBehaviour;
import org.openflexo.foundation.fml.FlexoConceptInstanceRole;
import org.openflexo.foundation.fml.FlexoRole;
import org.openflexo.foundation.fml.UseModelSlotDeclaration;
import org.openflexo.foundation.fml.annotations.FML;
import org.openflexo.foundation.fml.editionaction.EditionAction;
import org.openflexo.foundation.fml.editionaction.TechnologySpecificAction;
import org.openflexo.foundation.fml.editionaction.UnresolvedTechnologySpecificAction;
import org.openflexo.foundation.fml.UnresolvedBehaviour;
import org.openflexo.foundation.fml.UnresolvedRole;
import org.openflexo.foundation.fml.parser.node.TIdent;
import org.openflexo.foundation.fml.rt.FMLRTModelSlot;
import org.openflexo.foundation.fml.ta.FMLModelSlot;
import org.openflexo.foundation.technologyadapter.ModelSlot;
import org.openflexo.foundation.technologyadapter.TechnologyAdapter;
import org.openflexo.pamela.model.ModelEntity;

/**
 * 
 * This factory is responsible for handling FML data structures exposed by a {@link TechnologyAdapter}:
 * <ul>
 * <li>{@link ModelSlot}</li>
 * <li>{@link FlexoRole}</li>
 * <li>{@link FlexoBehaviour}</li>
 * <li>{@link EditionAction}</li>
 * </ul>
 * 
 * @author sylvain
 * 
 */
public class FMLFactory extends SemanticsAnalyzerFactory {

	private static final Logger logger = Logger.getLogger(FMLFactory.class.getPackage().getName());

	public FMLFactory(FMLCompilationUnitSemanticsAnalyzer analyzer) {
		super(analyzer);
	}

	/** The technologies every unit has, declared or not, as its model factory does (FMLModelFactory.retrieveTechnologySpecificClasses) */
	static final List<Class<? extends ModelSlot<?, ?>>> IMPLICIT_MODEL_SLOTS = List.of(FMLRTModelSlot.class, FMLModelSlot.class);

	public Class<? extends FlexoRole<?>> getRoleClass(TIdent roleIdentifier) {
		if (roleIdentifier.getText().equals(AbstractFMLTypingSpace.MODEL_INSTANCE)) {
			return FMLRTModelSlot.class;
		}
		if (roleIdentifier.getText().equals(AbstractFMLTypingSpace.CONCEPT_INSTANCE)) {
			return FlexoConceptInstanceRole.class;
		}
		for (UseModelSlotDeclaration useModelSlotDeclaration : getAnalyzer().getCompilationUnit().getUseDeclarations()) {
			// A use whose model slot class is not on the classpath has no role (CORE-D-106): it was reported as a warning
			if (useModelSlotDeclaration.getModelSlotClass() == null) {
				continue;
			}
			Class<? extends FlexoRole<?>> roleClass = getRoleClass(roleIdentifier, useModelSlotDeclaration.getModelSlotClass());
			if (roleClass != null) {
				return roleClass;
			}
		}
		for (Class<? extends ModelSlot<?, ?>> modelSlotClass : IMPLICIT_MODEL_SLOTS) {
			Class<? extends FlexoRole<?>> roleClass = getRoleClass(roleIdentifier, modelSlotClass);
			if (roleClass != null) {
				return roleClass;
			}
		}
		return null;
	}

	public Class<? extends FlexoRole<?>> getRoleClass(TIdent taIdentifier, TIdent roleIdentifier) {
		Class<? extends ModelSlot<?, ?>> modelSlotClass = getModelSlotClass(taIdentifier);
		if (modelSlotClass != null) {
			return getRoleClass(roleIdentifier, modelSlotClass);
		}
		return null;
	}

	private Class<? extends ModelSlot<?, ?>> getModelSlotClass(TIdent taIdentifier) {
		for (UseModelSlotDeclaration useModelSlotDeclaration : getAnalyzer().getCompilationUnit().getUseDeclarations()) {
			if (taIdentifier.getText().equals(useModelSlotDeclaration.getAbbrev())) {
				return useModelSlotDeclaration.getModelSlotClass();
			}
		}
		return null;
	}

	private Class<? extends FlexoRole<?>> getRoleClass(TIdent roleIdentifier, Class<? extends ModelSlot<?, ?>> modelSlotClass) {

		return getServiceManager().getTechnologyAdapterService().getFlexoRole(modelSlotClass, roleIdentifier.getText());

		/*if (roleIdentifier.getText().equals(modelSlotClass.getSimpleName())) {
			return modelSlotClass;
		}
		
		for (Class<? extends FlexoRole<?>> roleClass : getServiceManager().getTechnologyAdapterService()
				.getAvailableFlexoRoleTypes(modelSlotClass)) {
			if (roleIdentifier.getText().equals(roleClass.getSimpleName())) {
				return roleClass;
			}
		}
		
		return null;*/
	}

	public String serializeTAId(ModelSlot<?, ?> modelSlot) {
		return serializeTAId((Class) modelSlot.getClass());
	}

	public String serializeTAId(Class<? extends ModelSlot<?, ?>> modelSlotClass) {
		for (UseModelSlotDeclaration useModelSlotDeclaration : getAnalyzer().getCompilationUnit().getUseDeclarations()) {
			// A use whose model slot class is not on the classpath (CORE-D-106)
			if (useModelSlotDeclaration.getModelSlotClass() == null || modelSlotClass == null) {
				continue;
			}
			if (useModelSlotDeclaration.getModelSlotClass().isAssignableFrom(modelSlotClass)) {
				return useModelSlotDeclaration.getAbbrev();
			}
		}
		return null;
	}

	public String serializeTAId(FlexoRole<?> role) {
		if (role instanceof UnresolvedRole) {
			return ((UnresolvedRole) role).getTAId();
		}
		Class<? extends ModelSlot<?, ?>> modelSlotClass = getModelSlotClass(role);
		return serializeTAId(modelSlotClass);

	}

	public String serializeTAId(FlexoBehaviour behaviour) {
		if (behaviour instanceof UnresolvedBehaviour) {
			return ((UnresolvedBehaviour) behaviour).getTAId();
		}
		Class<? extends ModelSlot<?, ?>> modelSlotClass = getModelSlotClass(behaviour);
		return serializeTAId(modelSlotClass);

	}

	public String serializeTAId(TechnologySpecificAction<?, ?> editionAction) {
		if (editionAction instanceof UnresolvedTechnologySpecificAction) {
			return ((UnresolvedTechnologySpecificAction) editionAction).getTAId();
		}
		Class<? extends ModelSlot<?, ?>> modelSlotClass = getModelSlotClass(editionAction);
		return serializeTAId(modelSlotClass);

	}

	public Class<? extends ModelSlot<?, ?>> getModelSlotClass(FlexoRole<?> role) {
		if (role instanceof ModelSlot) {
			return (Class<? extends ModelSlot<?, ?>>) role.getClass();
		}
		for (TechnologyAdapter<?> ta : getAnalyzer().getServiceManager().getTechnologyAdapterService().getTechnologyAdapters()) {
			for (Class<? extends ModelSlot<?, ?>> modelSlotClass : ta.getAvailableModelSlotTypes()) {
				for (Class<? extends FlexoRole<?>> roleClass : getAnalyzer().getServiceManager().getTechnologyAdapterService()
						.getAvailableFlexoRoleTypes(modelSlotClass)) {
					if (roleClass.isAssignableFrom(role.getClass())) {
						return modelSlotClass;
					}
				}

			}
		}
		return null;
	}

	public Class<? extends ModelSlot<?, ?>> getModelSlotClass(FlexoBehaviour behaviour) {
		for (TechnologyAdapter<?> ta : getAnalyzer().getServiceManager().getTechnologyAdapterService().getTechnologyAdapters()) {
			for (Class<? extends ModelSlot<?, ?>> modelSlotClass : ta.getAvailableModelSlotTypes()) {
				for (Class<? extends FlexoBehaviour> behaviourClass : getAnalyzer().getServiceManager().getTechnologyAdapterService()
						.getAvailableFlexoBehaviourTypes(modelSlotClass)) {
					if (behaviourClass.isAssignableFrom(behaviour.getClass())) {
						return modelSlotClass;
					}
				}

			}
		}
		return null;
	}

	public Class<? extends ModelSlot<?, ?>> getModelSlotClass(TechnologySpecificAction<?, ?> editionAction) {
		for (TechnologyAdapter<?> ta : getAnalyzer().getServiceManager().getTechnologyAdapterService().getTechnologyAdapters()) {
			for (Class<? extends ModelSlot<?, ?>> modelSlotClass : ta.getAvailableModelSlotTypes()) {
				for (Class<? extends EditionAction> editionActionClass : getAnalyzer().getServiceManager().getTechnologyAdapterService()
						.getAvailableEditionActionTypes(modelSlotClass)) {
					if (editionActionClass.isAssignableFrom(editionAction.getClass())) {
						return modelSlotClass;
					}
				}

			}
		}
		return null;
	}

	public Class<? extends FlexoBehaviour> getBehaviourClass(TIdent behaviourIdentifier) {
		for (UseModelSlotDeclaration useModelSlotDeclaration : getAnalyzer().getCompilationUnit().getUseDeclarations()) {
			// A use whose model slot class is not on the classpath has no behaviour (CORE-D-106)
			if (useModelSlotDeclaration.getModelSlotClass() == null) {
				continue;
			}
			Class<? extends FlexoBehaviour> behaviourClass = getBehaviourClass(behaviourIdentifier,
					useModelSlotDeclaration.getModelSlotClass());
			if (behaviourClass != null) {
				return behaviourClass;
			}
		}
		for (Class<? extends ModelSlot<?, ?>> modelSlotClass : IMPLICIT_MODEL_SLOTS) {
			Class<? extends FlexoBehaviour> behaviourClass = getBehaviourClass(behaviourIdentifier, modelSlotClass);
			if (behaviourClass != null) {
				return behaviourClass;
			}
		}
		return null;
	}

	public Class<? extends FlexoBehaviour> getBehaviourClass(TIdent taIdentifier, TIdent behaviourIdentifier) {
		Class<? extends ModelSlot<?, ?>> modelSlotClass = getModelSlotClass(taIdentifier);
		if (modelSlotClass != null) {
			return getBehaviourClass(behaviourIdentifier, modelSlotClass);
		}
		return null;
	}

	private Class<? extends FlexoBehaviour> getBehaviourClass(TIdent behaviourIdentifier,
			Class<? extends ModelSlot<?, ?>> modelSlotClass) {
		return getServiceManager().getTechnologyAdapterService().getFlexoBehaviour(modelSlotClass, behaviourIdentifier.getText());
	}

	/**
	 * Lookup the {@link TechnologySpecificAction} class referenced by supplied taIdentifier and editionActionIdentifier
	 * 
	 * @param taIdentifier
	 *            identify TechnologyAdapter
	 * @param editionActionIdentifier
	 *            identify TechnologySpecificAction by its FML keyword as defined in @FML tag
	 * @return
	 */
	public Class<? extends TechnologySpecificAction<?, ?>> getEditionActionClass(TIdent taIdentifier,
			TIdent editionActionIdentifier) {
		Class<? extends ModelSlot<?, ?>> modelSlotClass = getModelSlotClass(taIdentifier);
		if (modelSlotClass != null) {
			Class<? extends TechnologySpecificAction<?, ?>> returned = getEditionActionClass(editionActionIdentifier, modelSlotClass);
			if (returned != null) {
				return returned;
			}
		}
		return UnresolvedTechnologySpecificAction.class;
	}

	/**
	 * Lookup the {@link TechnologySpecificAction} class referenced by supplied editionActionIdentifier
	 * 
	 * @param editionActionIdentifier
	 *            identify TechnologySpecificAction by its FML keyword as defined in @FML tag
	 * @param modelSlotClass
	 *            class of addressed model slot
	 * @return
	 */
	private Class<? extends TechnologySpecificAction<?, ?>> getEditionActionClass(TIdent editionActionIdentifier,
			Class<? extends ModelSlot<?, ?>> modelSlotClass) {
		return getServiceManager().getTechnologyAdapterService().getEditionAction(modelSlotClass, editionActionIdentifier.getText());
	}

	/**
	 * Return the corresponding {@link Class} for a given type identifier (the value beeing declared in the @FML tag)
	 * 
	 * @param objectIdentifier
	 * @return
	 */
	public Class<? extends FMLObject> getFMLObjectClass(TIdent objectIdentifier) {
		for (UseModelSlotDeclaration useModelSlotDeclaration : getAnalyzer().getCompilationUnit().getUseDeclarations()) {
			// A use whose model slot class is not on the classpath has no object (CORE-D-106)
			if (useModelSlotDeclaration.getModelSlotClass() == null) {
				continue;
			}
			Class<? extends FMLObject> objectClass = getFMLObjectClass(objectIdentifier, useModelSlotDeclaration.getModelSlotClass());
			if (objectClass != null) {
				return objectClass;
			}
		}

		// Otherwise, look in the whole model factory
		return findFMLObjectClass(objectIdentifier.getText());

	}

	/**
	 * Return the corresponding {@link Class} for a given TA and type identifiers (the value beeing declared in the @FML tag)
	 * 
	 * @param taIdentifier
	 * @param objectIdentifier
	 * @return
	 */
	public Class<? extends FMLObject> getFMLObjectClass(TIdent taIdentifier, TIdent objectIdentifier) {
		Class<? extends ModelSlot<?, ?>> modelSlotClass = getModelSlotClass(taIdentifier);
		if (modelSlotClass != null) {
			Class<? extends FMLObject> returned = getFMLObjectClass(objectIdentifier, modelSlotClass);
			if (returned != null)
				return returned;
		}

		// Otherwise, look in the whole model factory
		return findFMLObjectClass(objectIdentifier.getText());
	}

	private Class<? extends FMLObject> getFMLObjectClass(TIdent objectIdentifier, Class<? extends ModelSlot<?, ?>> modelSlotClass) {

		return getServiceManager().getTechnologyAdapterService().getFMLObject(modelSlotClass, objectIdentifier.getText());

	}

	private Map<String, Class<? extends FMLObject>> fmlObjects = new HashMap<>();

	private Class<? extends FMLObject> findFMLObjectClass(String classIndentifier) {
		if (fmlObjects.get(classIndentifier) == null) {
			FMLModelFactory modelFactory = getCompilationUnit().getFMLModelFactory();
			Iterator<ModelEntity> entities = modelFactory.getModelContext().getEntities();
			while (entities.hasNext()) {
				Class<? extends FMLObject> objectClass = entities.next().getImplementedInterface();
				FML annotation = objectClass.getAnnotation(FML.class);
				if (annotation != null && annotation.value().equals(classIndentifier)) {
					fmlObjects.put(classIndentifier, objectClass);
					return objectClass;
				}
			}
		}
		return fmlObjects.get(classIndentifier);
	}
}
