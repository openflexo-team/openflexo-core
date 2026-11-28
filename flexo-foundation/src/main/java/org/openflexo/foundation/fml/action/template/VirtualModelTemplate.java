/**
 * 
 * Copyright (c) 2026, Openflexo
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

package org.openflexo.foundation.fml.action.template;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.logging.Logger;

import org.openflexo.foundation.FlexoServiceManager;
import org.openflexo.foundation.OpenflexoRuntimeException;
import org.openflexo.foundation.fml.VirtualModel;
import org.openflexo.foundation.fml.action.AbstractCreateVirtualModel;
import org.openflexo.foundation.fml.action.CreateContainedVirtualModel;
import org.openflexo.foundation.fml.action.CreateTopLevelVirtualModel;
import org.openflexo.foundation.fml.annotations.DeclareVirtualModelTemplates;
import org.openflexo.foundation.technologyadapter.TechnologyAdapter;
import org.openflexo.localization.LocalizedDelegate;
import org.openflexo.toolbox.PropertyChangedSupportDefaultImplementation;

/**
 * A template of {@link VirtualModel}, offered by a {@link TechnologyAdapter} to the creation of a VirtualModel
 * ({@link CreateTopLevelVirtualModel}, {@link CreateContainedVirtualModel}).<br>
 * 
 * A {@link TechnologyAdapter} declares its templates with {@link DeclareVirtualModelTemplates}. The creation action makes one instance
 * of each template that applies to it: the instance holds the parameters of the template (the wizard binds onto them) and, once the
 * plain VirtualModel is created (name, model slots, parent concepts, properties, behaviours), {@link #apply(VirtualModel)} adds to it
 * what the template brings.<br>
 * 
 * A subclass declares a public constructor taking the creation action and its {@link TechnologyAdapter}.
 * 
 * @author sylvain
 *
 * @param <TA>
 *            the technology adapter offering this template
 */
public abstract class VirtualModelTemplate<TA extends TechnologyAdapter<TA>> extends PropertyChangedSupportDefaultImplementation {

	private static final Logger logger = Logger.getLogger(VirtualModelTemplate.class.getPackage().getName());

	private final AbstractCreateVirtualModel<?, ?, ?> action;
	private final TA technologyAdapter;

	protected VirtualModelTemplate(AbstractCreateVirtualModel<?, ?, ?> action, TA technologyAdapter) {
		this.action = action;
		this.technologyAdapter = technologyAdapter;
	}

	/**
	 * Make a new instance of a template class for an action, or null when the class does not declare the expected constructor
	 */
	public static VirtualModelTemplate<?> makeTemplate(Class<? extends VirtualModelTemplate<?>> templateClass,
			AbstractCreateVirtualModel<?, ?, ?> action, TechnologyAdapter<?> technologyAdapter) {
		for (Constructor<?> constructor : templateClass.getConstructors()) {
			Class<?>[] parameterTypes = constructor.getParameterTypes();
			if (parameterTypes.length == 2 && parameterTypes[0].isAssignableFrom(action.getClass())
					&& parameterTypes[1].isAssignableFrom(technologyAdapter.getClass())) {
				try {
					return (VirtualModelTemplate<?>) constructor.newInstance(action, technologyAdapter);
				} catch (InstantiationException | IllegalAccessException | InvocationTargetException e) {
					logger.warning("Cannot instantiate VirtualModel template " + templateClass.getSimpleName() + ": " + e);
					return null;
				}
			}
		}
		logger.warning("VirtualModel template " + templateClass.getSimpleName()
				+ " declares no public constructor (AbstractCreateVirtualModel, TechnologyAdapter)");
		return null;
	}

	/**
	 * The creation action this template takes part in
	 */
	public AbstractCreateVirtualModel<?, ?, ?> getAction() {
		return action;
	}

	public TA getTechnologyAdapter() {
		return technologyAdapter;
	}

	public FlexoServiceManager getServiceManager() {
		return action.getServiceManager();
	}

	/**
	 * The dictionary of the technology adapter offering the template
	 */
	public LocalizedDelegate getLocales() {
		return technologyAdapter.getLocales();
	}

	/**
	 * The (localized) name of the template, as offered to the user
	 */
	public abstract String getName();

	/**
	 * The (localized) description of the template, as offered to the user
	 */
	public String getDescription() {
		return null;
	}

	/**
	 * Tell whether the template may be used for the creation action it was made for (a template may for example only make sense for a
	 * contained VirtualModel)
	 */
	public boolean isApplicable() {
		return true;
	}

	/**
	 * The class of the VirtualModel to create (null for a plain {@link VirtualModel})
	 */
	public Class<? extends VirtualModel> getSpecializedVirtualModelClass() {
		return null;
	}

	/**
	 * Called when the name of the new VirtualModel changes, so that the template may derive its defaults from it
	 */
	public void virtualModelNameChanged(String newVirtualModelName) {
	}

	/**
	 * Tell whether the parameters of the template are valid
	 */
	public boolean isValid() {
		return getConfigurationErrorMessage() == null;
	}

	/**
	 * The (localized) message telling why the parameters of the template are not valid, null if they are
	 */
	public String getConfigurationErrorMessage() {
		return null;
	}

	/**
	 * Number of progress steps that {@link #apply(VirtualModel)} adds to the action
	 */
	public int getExpectedProgressSteps() {
		return 1;
	}

	/**
	 * Prepare the new VirtualModel, just after its creation and before the generic steps of the action (model slots, parent concepts,
	 * properties, behaviours): for example its abstract status, its model slot nature, its use declarations, or the options of the
	 * action itself.<br>
	 * Default implementation does nothing.
	 * 
	 * @param newVirtualModel
	 *            the VirtualModel just created
	 */
	public void initialize(VirtualModel newVirtualModel) throws OpenflexoRuntimeException {
	}

	/**
	 * Add to the new VirtualModel what the template brings (model slots, behaviours, other resources...), once the plain VirtualModel
	 * has been created
	 * 
	 * @param newVirtualModel
	 *            the VirtualModel just created
	 */
	public abstract void apply(VirtualModel newVirtualModel) throws OpenflexoRuntimeException;

	@Override
	public String toString() {
		return getClass().getSimpleName();
	}

}
