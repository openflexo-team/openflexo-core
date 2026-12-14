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

package org.openflexo.foundation.fml.rt.action;

import java.util.Vector;
import java.util.logging.Logger;

import org.openflexo.foundation.DataModification;
import org.openflexo.foundation.FlexoEditor;
import org.openflexo.foundation.OpenflexoRuntimeException;
import org.openflexo.foundation.FlexoObject;
import org.openflexo.foundation.FlexoObservable;
import org.openflexo.foundation.FlexoObserver;
import org.openflexo.foundation.action.FlexoAction;
import org.openflexo.foundation.action.FlexoActionFactory;
import org.openflexo.foundation.fml.CreationScheme;
import org.openflexo.foundation.fml.FlexoBehaviourArgument;
import org.openflexo.foundation.fml.VirtualModel;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.fml.rt.FMLRTTechnologyAdapter;
import org.openflexo.foundation.action.InvalidParametersException;
import org.openflexo.foundation.fml.rt.FMLRTVirtualModelInstance;
import org.openflexo.foundation.fml.rt.VirtualModelInstance;
import org.openflexo.foundation.fml.rt.rm.FMLRTVirtualModelInstanceResource;
import org.openflexo.foundation.fml.rt.rm.FMLRTVirtualModelInstanceResourceFactory;
import org.openflexo.foundation.resource.FlexoResourceCenter;
import org.openflexo.foundation.resource.JarResourceCenter;
import org.openflexo.foundation.resource.RepositoryFolder;
import org.openflexo.foundation.resource.SaveResourceException;
import org.openflexo.pamela.exceptions.ModelDefinitionException;
import org.openflexo.toolbox.StringUtils;

/**
 * This action is called to create a regular {@link FMLRTVirtualModelInstance} either as top level in a repository folder, or as a contained
 * {@link FMLRTVirtualModelInstance} in a container {@link FMLRTVirtualModelInstance}
 * 
 * @author sylvain
 *
 * @param <T>
 *            type of container (a repository folder or a container FMLRTVirtualModelInstance)
 */
public abstract class CreateFMLRTVirtualModelInstance<A extends CreateFMLRTVirtualModelInstance<A>>
		extends FlexoAction<A, FlexoObject, FlexoObject> implements FlexoObserver {

	private static final Logger logger = Logger.getLogger(CreateFMLRTVirtualModelInstance.class.getPackage().getName());

	private FMLRTVirtualModelInstance newVirtualModelInstance;

	private String newVirtualModelInstanceName;
	private VirtualModel virtualModel;
	private RepositoryFolder<FMLRTVirtualModelInstanceResource, ?> targetFolder;
	private CreationScheme creationScheme;
	private CreationSchemeAction creationSchemeAction;

	private boolean skipChoosePopup = false;

	private boolean openAfterCreation = true;

	protected CreateFMLRTVirtualModelInstance(FlexoActionFactory<A, FlexoObject, FlexoObject> actionType, FlexoObject focusedObject,
			Vector<FlexoObject> globalSelection, FlexoEditor editor) {
		super(actionType, focusedObject, globalSelection, editor);
	}

	@Override
	protected void doAction(Object context) throws OpenflexoRuntimeException {
		logger.info("Add virtual model instance in view " + getFocusedObject() + " creationSchemeAction=" + creationSchemeAction);

		// System.out.println("VirtualModelBeeing created: " + getVirtualModel());
		/*if (creationSchemeAction != null && creationSchemeAction.getCreationScheme() != null) {
			System.out.println("FML: " + creationSchemeAction.getCreationScheme().getFMLRepresentation());
		}*/

		// System.out.println("getNewVirtualModelInstanceName()=" + getNewVirtualModelInstanceName());
		String invalidityReason = getInvalidityReason();
		if (invalidityReason != null) {
			// An invalid parameter of the action, no longer a RuntimeException of the JDK (CORE-D-77)
			throw new InvalidParametersException(getLocales().localizedForKey(invalidityReason));
		}

		/*int index = 1;
		String baseName = getNewVirtualModelInstanceName();
		while (!isValidVirtualModelInstanceName(getNewVirtualModelInstanceName())) {
			newVirtualModelInstanceName = baseName + index;
			index++;
		}*/

		FMLRTVirtualModelInstanceResource newVirtualModelInstanceResource = makeVirtualModelInstanceResource();

		newVirtualModelInstance = newVirtualModelInstanceResource.getVirtualModelInstance();

		if (getContainerVirtualModelInstance() != null) {
			newVirtualModelInstance.initializeDefaultValues(getContainerVirtualModelInstance());
		}
		else {
			newVirtualModelInstance.initializeDefaultValues(newVirtualModelInstance);
		}

		logger.info("Added virtual model instance " + newVirtualModelInstance + " in container " + getFocusedObject());

		// System.out.println("OK, we have created the file " + newVirtualModelInstanceResource.getFile().getAbsolutePath());
		// System.out.println("OK, we have created the VirtualModelInstanceResource " + newVirtualModelInstanceResource.getURI() + "
		// delegate="
		// + newVirtualModelInstanceResource.getIODelegate().stringRepresentation());

		// System.out.println("creationSchemeAction=" + creationSchemeAction);

		// We init the new VMI using a creation scheme
		if (creationSchemeAction != null) {

			// System.out.println("We now execute " + creationSchemeAction);
			// System.out.println("FML=" + creationSchemeAction.getCreationScheme().getFMLRepresentation());

			creationSchemeAction.assignNewFlexoConceptInstance(newVirtualModelInstance);
			creationSchemeAction.setFocusedObject(newVirtualModelInstance);
			creationSchemeAction.doAction();
			creationSchemeAction.rethrowUncheckedFailure();
			if (creationSchemeAction.getThrownException() != null) {
				throw creationSchemeAction.getThrownException();
			}

		}

		// We add the FMLRTVirtualModelInstance to the view
		if (getContainerVirtualModelInstance() != null) {
			getContainerVirtualModelInstance().addToVirtualModelInstances(newVirtualModelInstance);
		}

		// System.out.println("Now, we try to synchronize the new virtual model instance");

		if (newVirtualModelInstance.isSynchronizable()) {
			// System.out.println("Go for it");
			newVirtualModelInstance.synchronize(getEditor());
		}

		// System.out.println("Saving file again...");
		newVirtualModelInstanceResource.save();
	}

	public int getStepsNumber() {
		if (virtualModel == null) {
			return 1;
		}
		else if (!getVirtualModel().hasCreationScheme()) {
			return virtualModel.getModelSlots().size() + 1;
		}
		else {
			return virtualModel.getModelSlots().size() + 2;
		}
	}

	@Override
	public boolean isValid() {
		return getInvalidityReason() == null;
	}

	/**
	 * Return the reason why this action cannot be performed with its current parameters, as a localization key, or null when it can.<br>
	 * The name of the new instance is the name of its resource, hence the name of its file in a file-system resource center.
	 * 
	 * @return a localization key, or null
	 */
	public String getInvalidityReason() {
		if (getVirtualModel() == null) {
			return "no_virtual_model_type_selected";
		}
		if (getVirtualModel().isAbstract()) {
			return "an_abstract_virtual_model_cannot_be_instantiated";
		}
		if (getContainerVirtualModelInstance() == null) {
			if (getFolder() == null) {
				return "no_folder_selected_for_virtual_model_instance";
			}
			FlexoResourceCenter<?> folderResourceCenter = getFolder().getResourceRepository().getResourceCenter();
			if (folderResourceCenter instanceof JarResourceCenter) {
				return "no_virtual_model_instance_can_be_created_in_a_jar";
			}
		}
		if (StringUtils.isEmpty(getNewVirtualModelInstanceName())) {
			return "no_virtual_model_instance_name_defined";
		}
		if (!isValidVirtualModelInstanceName(getNewVirtualModelInstanceName())) {
			return "a_virtual_model_instance_with_that_name_already_exists";
		}
		return null;
	}

	public FMLRTVirtualModelInstance getNewVirtualModelInstance() {
		return newVirtualModelInstance;
	}

	public VirtualModel getVirtualModel() {
		return virtualModel;
	}

	public void setVirtualModel(VirtualModel virtualModel) {
		if (virtualModel != this.virtualModel) {
			this.virtualModel = virtualModel;
			setChanged();
			notifyObservers(new DataModification<>("isActionValidable", false, true));
		}
	}

	/**
	 * Return a boolean indicating if all options are enough to execute the action
	 * 
	 * @return
	 */
	public boolean isActionValidable() {

		if (!isValid()) {
			return false;
		}
		if (getVirtualModel() == null) {
			return false;
		}
		if (getVirtualModel().hasCreationScheme()) {
			if (getCreationScheme() == null) {
				return false;
			}
			if (getCreationSchemeAction() == null) {
				return false;
			}
			if (!getCreationSchemeAction().areRequiredParametersSetAndValid()) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Return the name of the new {@link VirtualModelInstance}: the name of its resource, hence the name of its file in a file-system
	 * resource center
	 * 
	 * @return
	 */
	public String getNewVirtualModelInstanceName() {
		return newVirtualModelInstanceName;
	}

	public void setNewVirtualModelInstanceName(String newVirtualModelInstanceName) {
		String oldVirtualModelInstanceName = this.newVirtualModelInstanceName;
		this.newVirtualModelInstanceName = newVirtualModelInstanceName;
		getPropertyChangeSupport().firePropertyChange("newVirtualModelInstanceName", oldVirtualModelInstanceName,
				newVirtualModelInstanceName);
	}

	public CreationScheme getCreationScheme() {
		return creationScheme;
	}

	public void setCreationScheme(CreationScheme creationScheme) {
		boolean wasValidable = isActionValidable();
		this.creationScheme = creationScheme;
		if (creationScheme != null) {
			creationSchemeAction = new CreationSchemeAction(creationScheme,
					getFocusedObject() instanceof FMLRTVirtualModelInstance ? (VirtualModelInstance<?, ?>) getFocusedObject() : null, null,
					this);
			/*creationSchemeAction = CreationSchemeAction.actionType.makeNewEmbeddedAction(
					getFocusedObject() instanceof FMLRTVirtualModelInstance ? (VirtualModelInstance<?, ?>) getFocusedObject() : null, null,
					this);
			creationSchemeAction.setCreationScheme(creationScheme);*/
			creationSchemeAction.addObserver(this);
			getPropertyChangeSupport().firePropertyChange("creationSchemeAction", null, creationSchemeAction);
		}
		else {
			creationSchemeAction = null;
		}
		getPropertyChangeSupport().firePropertyChange("creationScheme", null, creationScheme);
		getPropertyChangeSupport().firePropertyChange("creationSchemeAction", null, creationScheme);
		getPropertyChangeSupport().firePropertyChange("isActionValidable", wasValidable, isActionValidable());

	}

	public void setParameterValue(FlexoBehaviourArgument parameter, Object value) {
		if (creationSchemeAction != null) {
			creationSchemeAction.setParameterValue(parameter, value);
		}
	}

	@Override
	public void update(FlexoObservable observable, DataModification<?> dataModification) {
		if (dataModification.propertyName().equals(FlexoBehaviourAction.PARAMETER_VALUE_CHANGED)) {
			setChanged();
			notifyObservers(new DataModification<>("isActionValidable", false, true));
		}
	}

	public CreationSchemeAction getCreationSchemeAction() {
		return creationSchemeAction;
	}

	/**
	 * Return the VirtualModel of the container of currently created {@link FMLRTVirtualModelInstance}.<br>
	 * Note that if we are creating a top-level FMLRTVirtualModelInstance, container might be null, and this method will return null
	 * 
	 * @return
	 */
	public VirtualModel getContainerVirtualModel() {
		if (getContainerVirtualModelInstance() != null) {
			return getContainerVirtualModelInstance().getVirtualModel();
		}
		return null;
	}

	/**
	 * Return the VirtualModel resource of the container of currently created {@link FMLRTVirtualModelInstance}.<br>
	 * Note that if we are creating a top-level FMLRTVirtualModelInstance, container might be null, and this method will return null
	 * 
	 * @return
	 */
	public CompilationUnitResource getContainerVirtualModelResource() {
		if (getContainerVirtualModel() != null) {
			return getContainerVirtualModel().getResource();
		}
		return null;
	}

	/**
	 * Return the {@link VirtualModelInstance} acting as container of currently created {@link VirtualModelInstance}.<br>
	 * 
	 * Note that if we are creating a plain FMLRTVirtualModelInstance (in a folder for example), container might be null
	 * 
	 * @return
	 */
	public VirtualModelInstance<?, ?> getContainerVirtualModelInstance() {
		if (getFocusedObject() instanceof VirtualModelInstance) {
			return (VirtualModelInstance<?, ?>) getFocusedObject();
		}
		return null;
	}

	/**
	 * Return the folder in which the new top-level {@link VirtualModelInstance} is to be created: the focused folder if the action was
	 * called on a folder, otherwise the folder set with {@link #setFolder(RepositoryFolder)}
	 * 
	 * @return
	 */
	public <I> RepositoryFolder<FMLRTVirtualModelInstanceResource, I> getFolder() {
		if (getFocusedObject() instanceof RepositoryFolder) {
			return (RepositoryFolder<FMLRTVirtualModelInstanceResource, I>) getFocusedObject();
		}
		return (RepositoryFolder<FMLRTVirtualModelInstanceResource, I>) targetFolder;
	}

	/**
	 * Tell if the folder of the new instance is to be chosen: this action was called neither on a folder nor on a container instance (for
	 * instance on the {@link VirtualModel} to instantiate)
	 * 
	 * @return
	 */
	public boolean isFolderToBeChosen() {
		return getContainerVirtualModelInstance() == null && !(getFocusedObject() instanceof RepositoryFolder);
	}

	/**
	 * Set the folder in which the new top-level {@link VirtualModelInstance} is to be created, when the action is not called on a folder
	 * (for instance when it is called on the {@link VirtualModel} to instantiate)
	 * 
	 * @param folder
	 */
	public void setFolder(RepositoryFolder<FMLRTVirtualModelInstanceResource, ?> folder) {
		if (folder != targetFolder) {
			RepositoryFolder<FMLRTVirtualModelInstanceResource, ?> oldValue = targetFolder;
			targetFolder = folder;
			getPropertyChangeSupport().firePropertyChange("folder", oldValue, folder);
		}
	}

	/*public boolean isVisible(VirtualModel virtualModel) {
		return true;
	}*/

	/**
	 * Return resource center on which this action applies
	 * 
	 * @return
	 */
	public FlexoResourceCenter<?> getResourceCenter() {
		if (getContainerVirtualModelInstance() != null) {
			return getContainerVirtualModelInstance().getResource().getResourceCenter();
		}
		if (getFolder() != null) {
			return getFolder().getResourceRepository().getResourceCenter();
		}
		return null;
	}

	public boolean skipChoosePopup() {
		return skipChoosePopup;
	}

	public void setSkipChoosePopup(boolean skipChoosePopup) {
		this.skipChoosePopup = skipChoosePopup;
	}

	public boolean openAfterCreation() {
		return openAfterCreation;
	}

	public void setOpenAfterCreation(boolean openAfterCreation) {
		if (openAfterCreation != this.openAfterCreation) {
			this.openAfterCreation = openAfterCreation;
			getPropertyChangeSupport().firePropertyChange("openAfterCreation", !openAfterCreation, openAfterCreation);
		}
	}

	/**
	 * Return boolean indicating if proposed name is a valid as name for the new FMLRTVirtualModelInstance
	 * 
	 * @param proposedName
	 * @return
	 */
	public boolean isValidVirtualModelInstanceName(String proposedName) {
		if (getContainerVirtualModelInstance() != null) {
			return getContainerVirtualModelInstance().isValidVirtualModelInstanceName(proposedName);
		}
		if (getFolder() != null) {
			return getFolder().getResourceWithName(proposedName) == null;
		}

		return false;
	}

	/**
	 * Effective build of the resource to be created
	 * 
	 * @return
	 * @throws SaveResourceException
	 */
	public FMLRTVirtualModelInstanceResource makeVirtualModelInstanceResource() throws SaveResourceException {

		FMLRTTechnologyAdapter fmlRTTechnologyAdapter = getServiceManager().getTechnologyAdapterService()
				.getTechnologyAdapter(FMLRTTechnologyAdapter.class);
		FMLRTVirtualModelInstanceResourceFactory factory = fmlRTTechnologyAdapter.getFMLRTVirtualModelInstanceResourceFactory();

		FMLRTVirtualModelInstanceResource returned = null;
		try {
			if (getContainerVirtualModelInstance() != null) {
				returned = factory.makeContainedFMLRTVirtualModelInstanceResource(getNewVirtualModelInstanceName(),
						getVirtualModel().getResource(),
						(FMLRTVirtualModelInstanceResource) getContainerVirtualModelInstance().getResource(),
						fmlRTTechnologyAdapter.getTechnologyContextManager(), true);
			}
			else if (getFolder() != null) {
				returned = factory.makeTopLevelFMLRTVirtualModelInstanceResource(getNewVirtualModelInstanceName(), null,
						getVirtualModel().getResource(), getFolder(), true);
			}

			return returned;
		} catch (ModelDefinitionException e) {
			e.printStackTrace();
			return null;
		}

	}

	public boolean isVisible(VirtualModel virtualModel) {
		return true;
	}

}
