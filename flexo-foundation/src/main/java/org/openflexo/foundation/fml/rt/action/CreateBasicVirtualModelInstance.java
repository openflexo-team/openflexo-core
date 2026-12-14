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

import org.openflexo.foundation.FlexoEditor;
import org.openflexo.foundation.FlexoObject;
import org.openflexo.foundation.FlexoObject.FlexoObjectImpl;
import org.openflexo.foundation.action.FlexoActionFactory;
import org.openflexo.foundation.action.TechnologySpecificFlexoAction;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.VirtualModel;
import org.openflexo.foundation.fml.rt.FMLRTTechnologyAdapter;
import org.openflexo.foundation.fml.rt.FMLRTVirtualModelInstance;
import org.openflexo.foundation.fml.rt.FMLRTVirtualModelInstanceRepository;
import org.openflexo.foundation.fml.rt.VirtualModelInstance;
import org.openflexo.foundation.resource.JarResourceCenter;
import org.openflexo.foundation.resource.RepositoryFolder;

/**
 * This action is called to create a regular {@link FMLRTVirtualModelInstance} either as top level in a repository folder, or as a contained
 * {@link FMLRTVirtualModelInstance} in a container {@link FMLRTVirtualModelInstance}.<br>
 * 
 * It is offered by two factories:
 * <ul>
 * <li>{@link #actionType} ({@code New > Instantiate virtual model}), on a repository folder or on a container {@link VirtualModelInstance}: the
 * {@link VirtualModel} is chosen in the wizard;</li>
 * <li>{@link #instantiateActionType} ({@code Instantiate}), on a top-level, non-abstract {@link VirtualModel} or on its
 * {@link FMLCompilationUnit}: the {@link VirtualModel} is the focused one, and the folder of the new instance is chosen in the wizard (by
 * default the root folder of the instances of the resource center of the {@link VirtualModel}).</li>
 * </ul>
 * The new instance has no title: its name is the name of its resource (its file name in a file-system resource center).
 * 
 * @author sylvain
 */
public class CreateBasicVirtualModelInstance extends CreateFMLRTVirtualModelInstance<CreateBasicVirtualModelInstance>
		implements TechnologySpecificFlexoAction<FMLRTTechnologyAdapter> {

	private static final Logger logger = Logger.getLogger(CreateBasicVirtualModelInstance.class.getPackage().getName());

	public static FlexoActionFactory<CreateBasicVirtualModelInstance, FlexoObject, FlexoObject> actionType = new FlexoActionFactory<CreateBasicVirtualModelInstance, FlexoObject, FlexoObject>(
			"instantiate_virtual_model", FlexoActionFactory.newMenu, FlexoActionFactory.defaultGroup, FlexoActionFactory.ADD_ACTION_TYPE) {

		/**
		 * Factory method
		 */
		@Override
		public CreateBasicVirtualModelInstance makeNewAction(FlexoObject focusedObject, Vector<FlexoObject> globalSelection,
				FlexoEditor editor) {
			return new CreateBasicVirtualModelInstance(focusedObject, globalSelection, editor);
		}

		@Override
		public boolean isVisibleForSelection(FlexoObject container, Vector<FlexoObject> globalSelection) {
			if (container instanceof VirtualModelInstance || container instanceof RepositoryFolder) {
				return true;
			}
			return false;
		}

		@Override
		public boolean isEnabledForSelection(FlexoObject container, Vector<FlexoObject> globalSelection) {
			return isVisibleForSelection(container, globalSelection);
		}

	};

	/**
	 * Instantiate a {@link VirtualModel}: offered on a top-level, non-abstract {@link VirtualModel} or on its {@link FMLCompilationUnit}
	 */
	public static FlexoActionFactory<CreateBasicVirtualModelInstance, FlexoObject, FlexoObject> instantiateActionType = new FlexoActionFactory<CreateBasicVirtualModelInstance, FlexoObject, FlexoObject>(
			"instantiate", FlexoActionFactory.defaultGroup, FlexoActionFactory.NORMAL_ACTION_TYPE) {

		/**
		 * Factory method
		 */
		@Override
		public CreateBasicVirtualModelInstance makeNewAction(FlexoObject focusedObject, Vector<FlexoObject> globalSelection,
				FlexoEditor editor) {
			return new CreateBasicVirtualModelInstance(this, focusedObject, globalSelection, editor);
		}

		@Override
		public boolean isVisibleForSelection(FlexoObject object, Vector<FlexoObject> globalSelection) {
			return isInstantiable(getInstantiatedVirtualModel(object));
		}

		@Override
		public boolean isEnabledForSelection(FlexoObject object, Vector<FlexoObject> globalSelection) {
			return isVisibleForSelection(object, globalSelection);
		}

	};

	static {
		FlexoObjectImpl.addActionForClass(CreateBasicVirtualModelInstance.actionType, RepositoryFolder.class);
		FlexoObjectImpl.addActionForClass(CreateBasicVirtualModelInstance.actionType, VirtualModelInstance.class);
		FlexoObjectImpl.addActionForClass(CreateBasicVirtualModelInstance.instantiateActionType, VirtualModel.class);
		FlexoObjectImpl.addActionForClass(CreateBasicVirtualModelInstance.instantiateActionType, FMLCompilationUnit.class);
	}

	/**
	 * Return the {@link VirtualModel} that {@link #instantiateActionType} instantiates for this focused object: the object itself, or the
	 * {@link VirtualModel} of a {@link FMLCompilationUnit}
	 * 
	 * @param object
	 * @return
	 */
	public static VirtualModel getInstantiatedVirtualModel(FlexoObject object) {
		if (object instanceof VirtualModel) {
			return (VirtualModel) object;
		}
		if (object instanceof FMLCompilationUnit) {
			return ((FMLCompilationUnit) object).getVirtualModel();
		}
		return null;
	}

	/**
	 * Tell if a {@link VirtualModel} can be instantiated as a top-level {@link VirtualModelInstance}: it must be neither contained in
	 * another {@link VirtualModel} (its instances live in an instance of its container) nor abstract.<br>
	 * Cheap, as required on each right-click: the container is read on the resource, which loads nothing.
	 * 
	 * @param virtualModel
	 * @return
	 */
	public static boolean isInstantiable(VirtualModel virtualModel) {
		if (virtualModel == null || virtualModel.isAbstract()) {
			return false;
		}
		if (virtualModel.getResource() != null) {
			return virtualModel.getResource().getContainer() == null;
		}
		return virtualModel.getContainerVirtualModel() == null;
	}

	protected CreateBasicVirtualModelInstance(FlexoObject focusedObject, Vector<FlexoObject> globalSelection, FlexoEditor editor) {
		this(actionType, focusedObject, globalSelection, editor);
	}

	private CreateBasicVirtualModelInstance(FlexoActionFactory<CreateBasicVirtualModelInstance, FlexoObject, FlexoObject> factory,
			FlexoObject focusedObject, Vector<FlexoObject> globalSelection, FlexoEditor editor) {
		super(factory, focusedObject, globalSelection, editor);
		VirtualModel instantiated = getInstantiatedVirtualModel(focusedObject);
		if (instantiated != null) {
			setVirtualModel(instantiated);
			if (instantiated.getResource() != null && instantiated.getResource().getResourceCenter() != null
					&& instantiated.getServiceManager() != null) {
				FMLRTTechnologyAdapter fmlRTTechnologyAdapter = instantiated.getServiceManager().getTechnologyAdapterService()
						.getTechnologyAdapter(FMLRTTechnologyAdapter.class);
				FMLRTVirtualModelInstanceRepository<?> repository = fmlRTTechnologyAdapter
						.getVirtualModelInstanceRepository(instantiated.getResource().getResourceCenter());
				// No default folder in a jar: nothing can be created there, the user chooses one
				if (repository != null && !(instantiated.getResource().getResourceCenter() instanceof JarResourceCenter)) {
					setFolder(repository.getRootFolder());
				}
			}
		}
	}

	@Override
	public Class<? extends FMLRTTechnologyAdapter> getTechnologyAdapterClass() {
		return FMLRTTechnologyAdapter.class;
	}

}
