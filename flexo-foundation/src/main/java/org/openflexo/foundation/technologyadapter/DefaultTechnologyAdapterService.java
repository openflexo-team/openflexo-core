/**
 * 
 * Copyright (c) 2013-2015, Openflexo
 * Copyright (c) 2012-2012, AgileBirds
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

package org.openflexo.foundation.technologyadapter;

import java.io.PrintStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.openflexo.connie.type.CustomType;
import org.openflexo.connie.type.CustomTypeFactory;
import org.openflexo.foundation.FlexoService;
import org.openflexo.foundation.FlexoServiceImpl;
import org.openflexo.foundation.FlexoServiceManager;
import org.openflexo.foundation.fml.ActionScheme;
import org.openflexo.foundation.fml.CreationScheme;
import org.openflexo.foundation.fml.DeletionScheme;
import org.openflexo.foundation.fml.FMLObject;
import org.openflexo.foundation.fml.FMLTechnologyAdapter;
import org.openflexo.foundation.fml.FlexoBehaviour;
import org.openflexo.foundation.fml.FlexoRole;
import org.openflexo.foundation.fml.TechnologySpecificType;
import org.openflexo.foundation.fml.annotations.DeclareEditionActions;
import org.openflexo.foundation.fml.annotations.DeclareFetchRequests;
import org.openflexo.foundation.fml.annotations.DeclareFlexoBehaviours;
import org.openflexo.foundation.fml.annotations.DeclareFlexoRoles;
import org.openflexo.foundation.fml.annotations.DeclareTechnologySpecificTypes;
import org.openflexo.foundation.fml.annotations.FML;
import org.openflexo.foundation.fml.annotations.FMLAttribute;
import org.openflexo.foundation.fml.editionaction.AbstractFetchRequest;
import org.openflexo.foundation.fml.editionaction.EditionAction;
import org.openflexo.foundation.fml.editionaction.FetchRequest;
import org.openflexo.foundation.fml.editionaction.TechnologySpecificAction;
import org.openflexo.foundation.fml.rt.FMLRTTechnologyAdapter;
import org.openflexo.foundation.nature.ProjectNatureService;
import org.openflexo.foundation.resource.DefaultResourceCenterService.ResourceCenterAdded;
import org.openflexo.foundation.resource.DefaultResourceCenterService.ResourceCenterRemoved;
import org.openflexo.foundation.resource.FlexoResource;
import org.openflexo.foundation.resource.FlexoResourceCenter;
import org.openflexo.foundation.resource.FlexoResourceCenterService;
import org.openflexo.foundation.resource.FlexoResourceType;
import org.openflexo.foundation.resource.ITechnologySpecificFlexoResourceFactory;
import org.openflexo.foundation.resource.ResourceData;
import org.openflexo.foundation.resource.ResourceRepository;
import org.openflexo.foundation.resource.ResourceRepositoryImpl;
import org.openflexo.foundation.task.FlexoTask;
import org.openflexo.foundation.task.Progress;
import org.openflexo.pamela.PamelaMetaModel;
import org.openflexo.pamela.PamelaMetaModelLibrary;
import org.openflexo.pamela.exceptions.ModelDefinitionException;
import org.openflexo.pamela.factory.PamelaModelFactory;
import org.openflexo.pamela.model.ModelEntity;
import org.openflexo.pamela.model.ModelProperty;
import org.openflexo.toolbox.StringUtils;

/**
 * Default implementation for {@link ProjectNatureService}
 * 
 * @author sylvain
 * 
 */
public abstract class DefaultTechnologyAdapterService extends FlexoServiceImpl implements TechnologyAdapterService {

	private static final Logger logger = Logger.getLogger(DefaultTechnologyAdapterService.class.getPackage().getName());

	private Map<Class<?>, TechnologyAdapter> loadedAdapters;

	private Map<Class<? extends ModelSlot<?, ?>>, List<Class<? extends FlexoRole<?>>>> availableFlexoRoleTypes;
	private Map<Class<? extends ModelSlot<?, ?>>, List<Class<? extends FlexoBehaviour>>> availableFlexoBehaviourTypes;
	private Map<Class<? extends ModelSlot<?, ?>>, List<Class<? extends EditionAction>>> availableEditionActionTypes;
	private Map<Class<? extends ModelSlot<?, ?>>, List<Class<? extends FMLObject>>> availableFMLObjectsTypes;
	private Map<Class<? extends ModelSlot<?, ?>>, List<Class<? extends AbstractFetchRequest<?, ?, ?, ?>>>> availableAbstractFetchRequestActionTypes;
	private Map<Class<? extends ModelSlot<?, ?>>, List<Class<? extends FetchRequest<?, ?, ?>>>> availableFetchRequestActionTypes;

	private Map<Class<? extends TechnologyAdapter<?>>, List<Class<? extends TechnologySpecificType>>> availableTechnologySpecificTypes;

	/** By model slot class (a type: by technology adapter class), then by keyword: a keyword means nothing outside its technology (CORE-D-119) */
	private Map<Class<?>, Map<String, Class<? extends FlexoBehaviour>>> availableBehavioursByFMLKeyword;
	private Map<Class<?>, Map<String, Class<? extends FlexoRole<?>>>> availableRolesByFMLKeyword;
	private Map<Class<?>, Map<String, Class<? extends EditionAction>>> availableEditionActionsByFMLKeyword;
	private Map<Class<?>, Map<String, Class<? extends FMLObject>>> availableFMLObjectsByFMLKeyword;
	private Map<Class<?>, Map<String, Class<? extends TechnologySpecificType>>> availableTechnologySpecificTypesByFMLKeyword;

	// private Map<Class<? extends ModelSlot<?,?>>, List<Class<? extends FlexoBehaviourArgument>>> availableFlexoBehaviourParameterTypes;

	public static TechnologyAdapterService getNewInstance(FlexoResourceCenterService resourceCenterService) {
		try {
			PamelaModelFactory factory = new PamelaModelFactory(TechnologyAdapterService.class);
			factory.setImplementingClassForInterface(DefaultTechnologyAdapterService.class, TechnologyAdapterService.class);
			TechnologyAdapterService returned = factory.newInstance(TechnologyAdapterService.class);
			returned.setFlexoResourceCenterService(resourceCenterService);
			// returned.loadAvailableTechnologyAdapters();
			return returned;
		} catch (ModelDefinitionException e) {
			e.printStackTrace();
		}
		return null;
	}

	/**
	 * Load all available technology adapters<br>
	 * Retrieve all {@link TechnologyAdapter} available from classpath. <br>
	 * Map contains the TechnologyAdapter class name as key and the TechnologyAdapter itself as value.
	 * 
	 * @return the retrieved TechnologyModuleDefinition map.
	 */
	public void loadAvailableTechnologyAdapters() {

		// Load all other technology adapters found in the classpath (using java ServiceLoader)
		// (Those TA are found using META-INF informations collected in classpath)
		List<TechnologyAdapter<?>> availableAdapters = instantiateAvailableTechnologyAdapters();

		if (loadedAdapters == null) {

			loadedAdapters = new Hashtable<>();

			logger.info("Loading available technology adapters...");

			// First load the FML technology adapter
			FMLTechnologyAdapter fmlTechnologyAdapter = new FMLTechnologyAdapter();
			registerTechnologyAdapter(fmlTechnologyAdapter);

			// First load the FML@runtime technology adapter
			FMLRTTechnologyAdapter fmlRTTechnologyAdapter = new FMLRTTechnologyAdapter();
			registerTechnologyAdapter(fmlRTTechnologyAdapter);

			// Then the other TA
			for (TechnologyAdapter<?> technologyAdapter : availableAdapters)
				registerTechnologyAdapter(technologyAdapter);
			logger.info("Loading available technology adapters. Done.");
		}
		else {
			for (TechnologyAdapter<?> technologyAdapter : availableAdapters) {
				if (!loadedAdapters.containsKey(technologyAdapter.getClass())) {
					registerTechnologyAdapter(technologyAdapter);
				}
				logger.info("Loading available technology adapters. Done.");
			}
		}

	}

	private static final int MAX_ADAPTER_FAILURES = 1000;

	/**
	 * Instantiates the technology adapters found in the classpath. One that cannot be (its class or a library it needs is missing, its
	 * constructor fails) is left out with an error in the log: the application starts with the others.
	 */
	private static List<TechnologyAdapter<?>> instantiateAvailableTechnologyAdapters() {
		List<TechnologyAdapter<?>> returned = new ArrayList<>();
		Iterator<TechnologyAdapter> adapters = ServiceLoader.load(TechnologyAdapter.class).iterator();
		// Bounded: were the classpath itself unreadable, the iterator would fail forever without going on
		for (int failures = 0; failures < MAX_ADAPTER_FAILURES; failures++) {
			// Both calls may fail for one adapter; the iterator then goes on with the next one
			try {
				while (adapters.hasNext()) {
					returned.add(adapters.next());
				}
				return returned;
			} catch (ServiceConfigurationError | LinkageError e) {
				// LinkageError: thrown as it is when the superclass or an interface of the adapter is missing
				logger.log(Level.SEVERE, "A technology adapter cannot be loaded, it will not be available: " + e.getMessage(), e);
			}
		}
		logger.severe("Too many technology adapters cannot be loaded, the next ones are ignored");
		return returned;
	}

	private void registerTechnologyAdapter(TechnologyAdapter<?> technologyAdapter) {
		logger.fine("Found " + technologyAdapter);
		technologyAdapter.setTechnologyAdapterService(this);
		addToTechnologyAdapters(technologyAdapter);

		logger.info("Load " + technologyAdapter.getName() + " as " + technologyAdapter.getClass());

		if (loadedAdapters.containsKey(technologyAdapter.getClass())) {
			logger.severe("Cannot include TechnologyAdapter with classname '" + technologyAdapter.getClass().getName()
					+ "' because it already exists !!!! A TechnologyAdapter name MUST be unique !");
		}
		else {
			loadedAdapters.put(technologyAdapter.getClass(), technologyAdapter);
		}
	}

	/**
	 * Return loaded technology adapter mapping supplied class<br>
	 * If adapter is not loaded, return null
	 * 
	 * @param technologyAdapterClass
	 * @return
	 */
	@Override
	public <TA extends TechnologyAdapter<TA>> TA getTechnologyAdapter(Class<TA> technologyAdapterClass) {
		return (TA) loadedAdapters.get(technologyAdapterClass);
	}

	/**
	 * Iterates over loaded technology adapters
	 * 
	 * @return
	 */
	public Collection<TechnologyAdapter> getLoadedAdapters() {
		return loadedAdapters.values();
	}

	/**
	 * Return the {@link TechnologyContextManager} for this technology for this technology shared by all {@link FlexoResourceCenter}
	 * declared in the scope of {@link FlexoResourceCenterService}
	 * 
	 * @return
	 */
	@Override
	public <TA extends TechnologyAdapter<TA>> TechnologyContextManager<TA> getTechnologyContextManager(TA technologyAdapter) {
		if (technologyAdapter == null) {
			return null;
		}
		return technologyAdapter.getTechnologyContextManager();
	}

	@Override
	public void receiveNotification(FlexoService caller, ServiceNotification notification) {
		if (caller instanceof FlexoResourceCenterService) {
			if (notification instanceof ResourceCenterAdded) {
				FlexoResourceCenter<?> rc = ((ResourceCenterAdded) notification).getAddedResourceCenter();
				Progress.progress(getLocales().localizedForKey("initializing") + " " + rc);
				for (TechnologyAdapter<?> ta : getTechnologyAdapters()) {
					if (ta.isActivated()) {
						Progress.progress(getLocales().localizedForKey("scan_resources_for_technology_adapters") + " " + ta.getName());
						ta.resourceCenterAdded(rc);
					}
				}
			}
			if (notification instanceof ResourceCenterRemoved) {
				FlexoResourceCenter<?> rc = ((ResourceCenterRemoved) notification).getRemovedResourceCenter();
				for (TechnologyAdapter<?> ta : getTechnologyAdapters()) {
					ta.resourceCenterRemoved(rc);
				}
			}
		}
	}

	@Override
	public String getServiceName() {
		return "TechnologyAdapterService";
	}

	@Override
	public void initialize() {
		availableFlexoRoleTypes = new HashMap<>();
		availableEditionActionTypes = new HashMap<>();
		availableFMLObjectsTypes = new HashMap<>();
		availableAbstractFetchRequestActionTypes = new HashMap<>();
		availableFetchRequestActionTypes = new HashMap<>();
		availableFlexoBehaviourTypes = new HashMap<>();
		availableBehavioursByFMLKeyword = new HashMap<>();
		availableRolesByFMLKeyword = new HashMap<>();
		availableEditionActionsByFMLKeyword = new HashMap<>();
		availableFMLObjectsByFMLKeyword = new HashMap<>();
		availableTechnologySpecificTypes = new HashMap<>();
		availableTechnologySpecificTypesByFMLKeyword = new HashMap<>();
		loadAvailableTechnologyAdapters();
		status = Status.Started;
	}

	/**
	 * Called to stop the service: forward the stop to the {@link TechnologyContextManager} of every activated
	 * {@link TechnologyAdapter}, so that each technological space may release what it registered outside of the scope of this service
	 * (JVM-global registries, class loaders, etc.)
	 */
	@Override
	public void stop() {
		for (TechnologyAdapter<?> ta : getTechnologyAdapters()) {
			TechnologyContextManager<?> technologyContextManager = ta.getTechnologyContextManager();
			if (technologyContextManager != null) {
				technologyContextManager.stop();
			}
		}
		status = Status.Stopped;
	}

	/**
	 * Return the list of all non-empty {@link ResourceRepositoryImpl} discovered in the scope of {@link FlexoServiceManager}, related to
	 * technology as supplied by {@link TechnologyAdapter} parameter
	 * 
	 * @param technologyAdapter
	 * @return
	 */
	@Override
	public List<ResourceRepository<?, ?>> getAllRepositories(TechnologyAdapter<?> technologyAdapter) {
		List<ResourceRepository<?, ?>> returned = new ArrayList<>();
		for (FlexoResourceCenter<?> rc : getFlexoResourceCenterService().getResourceCenters()) {
			Collection<? extends ResourceRepository<?, ?>> repCollection = rc.getRegistedRepositories(technologyAdapter, true);
			if (repCollection != null) {
				returned.addAll(repCollection);
			}
		}
		return returned;
	}

	/**
	 * Return the list of all global {@link ResourceRepositoryImpl} discovered in this {@link InformationSpace}, related to technology as
	 * supplied by {@link TechnologyAdapter} parameter.<br>
	 * One global repository for each {@link FlexoResourceCenter} is returned
	 * 
	 * @param technologyAdapter
	 * @return
	 */
	@Override
	public <TA extends TechnologyAdapter<TA>> List<TechnologyAdapterResourceRepository<?, TA, ?, ?>> getGlobalRepositories(
			TA technologyAdapter) {
		List<TechnologyAdapterResourceRepository<?, TA, ?, ?>> returned = new ArrayList<>();
		for (FlexoResourceCenter<?> rc : getFlexoResourceCenterService().getResourceCenters()) {
			returned.add(technologyAdapter.getGlobalRepository(rc));
		}
		return returned;
	}

	/**
	 * Return the list of all non-empty {@link ResourceRepositoryImpl} discovered in the scope of {@link FlexoServiceManager} which may give
	 * access to some instance of supplied resource data class, related to technology as supplied by {@link TechnologyAdapter} parameter
	 * 
	 * @param technologyAdapter
	 * @return
	 */
	@Override
	public <RD extends ResourceData<RD>> List<ResourceRepository<? extends FlexoResource<RD>, ?>> getAllRepositories(
			TechnologyAdapter<?> technologyAdapter, Class<RD> resourceDataClass) {
		List<ResourceRepository<? extends FlexoResource<RD>, ?>> returned = new ArrayList<>();
		for (FlexoResourceCenter<?> rc : getFlexoResourceCenterService().getResourceCenters()) {
			Collection<? extends ResourceRepository<?, ?>> repCollection = rc.getRegistedRepositories(technologyAdapter, true);
			if (repCollection != null) {
				for (ResourceRepository<?, ?> rep : repCollection) {
					if (resourceDataClass.isAssignableFrom(rep.getResourceDataClass())) {
						returned.add((ResourceRepositoryImpl<? extends FlexoResource<RD>, ?>) rep);
					}
				}
			}
		}
		return returned;
	}

	/**
	 * Return the list of all non-empty {@link ModelRepository} discovered in the scope of {@link FlexoServiceManager}, related to
	 * technology as supplied by {@link TechnologyAdapter} parameter
	 * 
	 * @param technologyAdapter
	 * @return
	 */
	@Override
	public List<ModelRepository<?, ?, ?, ?, ?, ?>> getAllModelRepositories(TechnologyAdapter<?> technologyAdapter) {
		List<ModelRepository<?, ?, ?, ?, ?, ?>> returned = new ArrayList<>();
		for (FlexoResourceCenter<?> rc : getFlexoResourceCenterService().getResourceCenters()) {
			Collection<? extends ResourceRepository<?, ?>> repCollection = rc.getRegistedRepositories(technologyAdapter, true);
			if (repCollection != null) {
				for (ResourceRepository<?, ?> rep : repCollection) {
					if (rep instanceof ModelRepository) {
						returned.add((ModelRepository<?, ?, ?, ?, ?, ?>) rep);
					}
				}
			}
		}
		return returned;
	}

	/**
	 * Return the list of all non-empty {@link MetaModelRepository} discovered in the scope of {@link FlexoServiceManager}, related to
	 * technology as supplied by {@link TechnologyAdapter} parameter
	 * 
	 * @param technologyAdapter
	 * @return
	 */
	@Override
	public List<MetaModelRepository<?, ?, ?, ?, ?>> getAllMetaModelRepositories(TechnologyAdapter<?> technologyAdapter) {
		List<MetaModelRepository<?, ?, ?, ?, ?>> returned = new ArrayList<>();
		for (FlexoResourceCenter<?> rc : getFlexoResourceCenterService().getResourceCenters()) {
			Collection<? extends ResourceRepository<?, ?>> repCollection = rc.getRegistedRepositories(technologyAdapter, true);
			if (repCollection != null) {
				for (ResourceRepository<?, ?> rep : repCollection) {
					if (rep instanceof MetaModelRepository) {
						returned.add((MetaModelRepository<?, ?, ?, ?, ?>) rep);
					}
				}
			}
		}
		return returned;
	}

	private final Map<Class<? extends CustomType>, CustomTypeFactory<?>> customTypeFactories = new LinkedHashMap<>();

	/**
	 * Return all {@link CustomType} factories defined for all known technologies
	 * 
	 * @return
	 */
	@Override
	public Map<Class<? extends CustomType>, CustomTypeFactory<?>> getCustomTypeFactories() {
		return customTypeFactories;
	}

	/**
	 * Register CustomTypeFactory
	 * 
	 * @param typeClass
	 * @param factory
	 */
	@Override
	public <T extends CustomType> void registerTypeClass(Class<T> typeClass, CustomTypeFactory<T> factory) {
		// System.out.println("registering " + typeClass + " with " + factory);
		customTypeFactories.put(typeClass, factory);
	}

	/**
	 * Enable a {@link TechnologyAdapter}<br>
	 * All resources centers are notified to scan the resources that they may interpret
	 * 
	 * @param technologyAdapter
	 */
	@Override
	public <TA extends TechnologyAdapter<TA>> FlexoTask activateTechnologyAdapter(TA technologyAdapter, boolean now) {

		return getServiceManager().activateTechnologyAdapter(technologyAdapter, now);
	}

	/**
	 * Disable a {@link TechnologyAdapter}<br>
	 * All resources centers are notified to free the resources that they are managing, if possible
	 * 
	 * @param technologyAdapter
	 */
	@Override
	public <TA extends TechnologyAdapter<TA>> FlexoTask disactivateTechnologyAdapter(TA technologyAdapter) {

		return getServiceManager().disactivateTechnologyAdapter(technologyAdapter);
	}

	@Override
	public FlexoResourceType getResourceTypeForDataClass(Class<?> resourceDataClass) {
		return FlexoResourceType.getFlexoResourceType(getResourceFactoryForDataClass(resourceDataClass));
	}

	@Override
	public ITechnologySpecificFlexoResourceFactory<?, ?, ?> getResourceFactoryForDataClass(Class<?> resourceDataClass) {
		if (resourceDataClass == null) {
			return null;
		}
		for (TechnologyAdapter<?> ta : getTechnologyAdapters()) {
			for (ITechnologySpecificFlexoResourceFactory<?, ?, ?> f : ta.getResourceFactories()) {
				// System.out.println("f=" + f + " of " + f.getClass() + " rd=" + f.getResourceDataClass());
				if (f.getResourceDataClass().equals(resourceDataClass)) {
					// System.out.println("Found " + f.getResourceClass());
					return f;
				}
			}
		}
		return null;
	}

	/**
	 * Return {@link TechnologyAdapter} where supplied modelSlotClass has been declared
	 * 
	 * @param modelSlotClass
	 * @return
	 */
	@Override
	public <MS extends ModelSlot<?, ?>> TechnologyAdapter<?> getTechnologyAdapterForModelSlot(Class<MS> modelSlotClass) {
		if (modelSlotClass == null) {
			return null;
		}
		for (TechnologyAdapter<?> ta : getTechnologyAdapters()) {
			// System.out.println("ta: " + ta);
			for (Class<? extends ModelSlot<?, ?>> msType : ta.getAvailableModelSlotTypes()) {
				// System.out.println("msType=" + msType + " modelSlotClass=" + modelSlotClass);
				if (msType != null && msType.isAssignableFrom(modelSlotClass)) {
					return ta;
				}
			}
		}
		return null;
	}

	/**
	 * Return {@link TechnologyAdapter} where supplied modelSlotClass has been declared
	 * 
	 * @param modelSlotClass
	 * @return
	 */
	@Override
	public <B extends FlexoBehaviour> TechnologyAdapter<?> getTechnologyAdapterForBehaviourType(Class<B> behaviourClass) {
		if (behaviourClass == null) {
			return null;
		}

		if (CreationScheme.class.isAssignableFrom(behaviourClass) || ActionScheme.class.isAssignableFrom(behaviourClass)
				|| DeletionScheme.class.isAssignableFrom(behaviourClass)) {
			return getTechnologyAdapter(FMLRTTechnologyAdapter.class);
		}

		for (TechnologyAdapter<?> ta : getTechnologyAdapters()) {
			// System.out.println("ta: " + ta);
			for (Class<? extends ModelSlot<?, ?>> msType : ta.getAvailableModelSlotTypes()) {
				for (Class<? extends FlexoBehaviour> behaviourType : getAvailableFlexoBehaviourTypes(msType)) {
					if (behaviourType != null && behaviourType.isAssignableFrom(behaviourClass)) {
						return ta;
					}
				}
			}
		}
		return null;
	}

	/**
	 * Return the list of {@link FlexoRole} class available for supplied modelSlotClass
	 * 
	 * @param modelSlotClass
	 * @return
	 */
	@Override
	public <MS extends ModelSlot<?, ?>> List<Class<? extends FlexoRole<?>>> getAvailableFlexoRoleTypes(Class<MS> modelSlotClass) {
		List<Class<? extends FlexoRole<?>>> returned = availableFlexoRoleTypes.get(modelSlotClass);
		if (returned == null) {
			returned = new ArrayList<>();
			appendDeclareFlexoRoles(returned, modelSlotClass);
			for (Class<? extends FlexoRole<?>> roleClass : returned) {
				FML annotation = roleClass.getAnnotation(FML.class);
				if (annotation != null) {
					store(availableRolesByFMLKeyword, modelSlotClass, annotation.value(), roleClass);
					// System.out.println("store " + roleClass + " for " + annotation.value());
				}
				// Also store it using class name
				store(availableRolesByFMLKeyword, modelSlotClass, roleClass.getSimpleName(), roleClass);
				// System.out.println("store " + roleClass + " for " + roleClass.getSimpleName());
			}
			// Do it for the ModelSlot itself
			FML annotation = modelSlotClass.getAnnotation(FML.class);
			if (annotation != null) {
				store(availableRolesByFMLKeyword, modelSlotClass, annotation.value(), modelSlotClass);
				// System.out.println("store " + modelSlotClass + " for " + annotation.value());
			}
			// Also store it using class name
			store(availableRolesByFMLKeyword, modelSlotClass, modelSlotClass.getSimpleName(), modelSlotClass);
			// System.out.println("store " + modelSlotClass + " for " + modelSlotClass.getSimpleName());

			availableFlexoRoleTypes.put(modelSlotClass, returned);
		}
		return returned;
	}

	/**
	 * Return the list of {@link TechnologySpecificAction} class available for supplied modelSlotClass
	 * 
	 * @param modelSlotClass
	 * @return
	 */
	@Override
	public <MS extends ModelSlot<?, ?>> List<Class<? extends EditionAction>> getAvailableEditionActionTypes(Class<MS> modelSlotClass) {
		List<Class<? extends EditionAction>> returned = availableEditionActionTypes.get(modelSlotClass);
		if (returned == null) {
			returned = new ArrayList<>();
			appendEditionActionTypes(returned, modelSlotClass);
			for (Class<? extends EditionAction> editionActionClass : returned) {
				FML annotation = editionActionClass.getAnnotation(FML.class);
				if (annotation != null) {
					store(availableEditionActionsByFMLKeyword, modelSlotClass, annotation.value(), editionActionClass);
					// System.out.println("store " + editionActionClass + " for " + annotation.value());
				}
				// Also store it using class name
				store(availableEditionActionsByFMLKeyword, modelSlotClass, editionActionClass.getSimpleName(), editionActionClass);
				// System.out.println("store " + editionActionClass + " for " + editionActionClass.getSimpleName());
			}
			availableEditionActionTypes.put(modelSlotClass, returned);
		}
		return returned;

	}

	/**
	 * Return the list of {@link TechnologySpecificAction} class available for supplied modelSlotClass
	 * 
	 * @param modelSlotClass
	 * @return
	 */
	@Override
	public <TA extends TechnologyAdapter<TA>> List<Class<? extends TechnologySpecificType<TA>>> getAvailableTechnologySpecificTypes(
			Class<TA> taClass) {

		// @DeclareTechnologySpecificTypes

		List<Class<? extends TechnologySpecificType>> returned = availableTechnologySpecificTypes.get(taClass);
		if (returned == null) {
			returned = new ArrayList<>();
			appendTechnologySpecificTypes(returned, taClass);
			for (Class<? extends TechnologySpecificType> taSpecificClass : returned) {
				FML annotation = taSpecificClass.getAnnotation(FML.class);
				if (annotation != null) {
					store(availableTechnologySpecificTypesByFMLKeyword, taClass, annotation.value(), taSpecificClass);
					// System.out.println("store " + editionActionClass + " for " + annotation.value());
				}
				// Also store it using class name
				store(availableTechnologySpecificTypesByFMLKeyword, taClass, taSpecificClass.getSimpleName(), taSpecificClass);
				// System.out.println("store " + editionActionClass + " for " + editionActionClass.getSimpleName());
			}
			availableTechnologySpecificTypes.put(taClass, returned);
		}
		return (List) returned;

	}

	/**
	 * Return the list of {@link FMLObject} class available for supplied modelSlotClass
	 * 
	 * @param modelSlotClass
	 * @return
	 */
	@Override
	public <MS extends ModelSlot<?, ?>> List<Class<? extends FMLObject>> getAvailableFMLObjectTypes(Class<MS> modelSlotClass) {
		List<Class<? extends FMLObject>> returned = availableFMLObjectsTypes.get(modelSlotClass);
		if (returned == null) {
			returned = new ArrayList<>();
			PamelaMetaModel pamelaMetaModel;
			try {
				pamelaMetaModel = PamelaMetaModelLibrary.retrieveMetaModel(modelSlotClass);
				appendFMLObjectsTypes(returned, modelSlotClass, pamelaMetaModel);
				for (Class<? extends FMLObject> objectClass : returned) {
					FML annotation = objectClass.getAnnotation(FML.class);
					if (annotation != null) {
						store(availableFMLObjectsByFMLKeyword, modelSlotClass, annotation.value(), objectClass);
						// System.out.println("store " + objectClass + " for " + annotation.value());
					}
					// Also store it using class name
					store(availableFMLObjectsByFMLKeyword, modelSlotClass, objectClass.getSimpleName(), objectClass);
					// System.out.println("store " + objectClass + " for " + objectClass.getSimpleName());
				}
				availableFMLObjectsTypes.put(modelSlotClass, returned);
			} catch (ModelDefinitionException e) {
				// TODO Auto-generated catch block
				e.printStackTrace();
			}
		}
		return returned;

	}

	/**
	 * Return the list of {@link AbstractFetchRequest} class available for supplied modelSlotClass
	 * 
	 * @param modelSlotClass
	 * @return
	 */
	@Override
	public <MS extends ModelSlot<?, ?>> List<Class<? extends AbstractFetchRequest<?, ?, ?, ?>>> getAvailableAbstractFetchRequestActionTypes(
			Class<MS> modelSlotClass) {
		List<Class<? extends AbstractFetchRequest<?, ?, ?, ?>>> returned = availableAbstractFetchRequestActionTypes.get(modelSlotClass);
		if (returned == null) {
			returned = new ArrayList<>();
			appendAbstractFetchRequestActionTypes(returned, modelSlotClass);
			availableAbstractFetchRequestActionTypes.put(modelSlotClass, returned);
		}
		return returned;
	}

	/**
	 * Return the list of {@link AbstractFetchRequest} class available for supplied modelSlotClass
	 * 
	 * @param modelSlotClass
	 * @return
	 */
	@Override
	public <MS extends ModelSlot<?, ?>> List<Class<? extends FetchRequest<?, ?, ?>>> getAvailableFetchRequestActionTypes(
			Class<MS> modelSlotClass) {
		List<Class<? extends FetchRequest<?, ?, ?>>> returned = availableFetchRequestActionTypes.get(modelSlotClass);
		if (returned == null) {
			returned = new ArrayList<>();
			appendFetchRequestActionTypes(returned, modelSlotClass);
			availableFetchRequestActionTypes.put(modelSlotClass, returned);
		}
		return returned;
	}

	/**
	 * Return the list of {@link FlexoBehaviour} class available for supplied modelSlotClass
	 * 
	 * @param modelSlotClass
	 * @return
	 */
	@Override
	public <MS extends ModelSlot<?, ?>> List<Class<? extends FlexoBehaviour>> getAvailableFlexoBehaviourTypes(Class<MS> modelSlotClass) {
		List<Class<? extends FlexoBehaviour>> returned = availableFlexoBehaviourTypes.get(modelSlotClass);
		if (returned == null) {
			returned = new ArrayList<>();
			appendFlexoBehaviourTypes(returned, modelSlotClass);
			for (Class<? extends FlexoBehaviour> behaviourClass : returned) {
				FML annotation = behaviourClass.getAnnotation(FML.class);
				if (annotation != null) {
					store(availableBehavioursByFMLKeyword, modelSlotClass, annotation.value(), behaviourClass);
					// System.out.println("store " + behaviourClass + " for " + annotation.value());
				}
				// Also store it using class name
				store(availableBehavioursByFMLKeyword, modelSlotClass, behaviourClass.getSimpleName(), behaviourClass);
				// System.out.println("store " + behaviourClass + " for " + behaviourClass.getSimpleName());
			}
			availableFlexoBehaviourTypes.put(modelSlotClass, returned);
		}
		return returned;
	}

	private static <C> void store(Map<Class<?>, Map<String, C>> classes, Class<?> technology, String keyword, C storedClass) {
		classes.computeIfAbsent(technology, c -> new HashMap<>()).put(keyword, storedClass);
	}

	private static <C> C find(Map<Class<?>, Map<String, C>> classes, Class<?> technology, String keyword) {
		return classes.getOrDefault(technology, Collections.emptyMap()).get(keyword);
	}

	@Override
	public <MS extends ModelSlot<?, ?>> Class<? extends FlexoBehaviour> getFlexoBehaviour(Class<MS> modelSlotClass,
			String behaviourKeyword) {
		getAvailableFlexoBehaviourTypes(modelSlotClass);
		return find(availableBehavioursByFMLKeyword, modelSlotClass, behaviourKeyword);
	}

	@Override
	public <MS extends ModelSlot<?, ?>> Class<? extends FlexoRole<?>> getFlexoRole(Class<MS> modelSlotClass, String roleKeyword) {
		getAvailableFlexoRoleTypes(modelSlotClass);
		return find(availableRolesByFMLKeyword, modelSlotClass, roleKeyword);
	}

	@Override
	public <MS extends ModelSlot<?, ?>> Class<? extends TechnologySpecificAction<?, ?>> getEditionAction(Class<MS> modelSlotClass,
			String editionActionKeyword) {
		getAvailableEditionActionTypes(modelSlotClass);
		return (Class<? extends TechnologySpecificAction<?, ?>>) find(availableEditionActionsByFMLKeyword, modelSlotClass, editionActionKeyword);
	}

	@Override
	public <MS extends ModelSlot<?, ?>> Class<? extends FMLObject> getFMLObject(Class<MS> modelSlotClass, String objectKeyword) {
		getAvailableFMLObjectTypes(modelSlotClass);
		return find(availableFMLObjectsByFMLKeyword, modelSlotClass, objectKeyword);
	}

	@Override
	public <MS extends ModelSlot<?, ?>> Class<? extends TechnologySpecificType<?>> getTechnologySpecificType(Class<MS> modelSlotClass,
			String identifier) {
		TechnologyAdapter<?> ta = getTechnologyAdapterForModelSlot(modelSlotClass);
		if (ta == null) {
			// Declared by no technology adapter (CORE-D-125)
			return null;
		}
		getAvailableTechnologySpecificTypes(ta.getClass());
		return (Class) find(availableTechnologySpecificTypesByFMLKeyword, ta.getClass(), identifier);
	}

	private static void appendDeclareFlexoRoles(List<Class<? extends FlexoRole<?>>> aList, Class<?> cl) {
		if (cl.isAnnotationPresent(DeclareFlexoRoles.class)) {
			DeclareFlexoRoles allFlexoRoles = cl.getAnnotation(DeclareFlexoRoles.class);
			for (Class<? extends FlexoRole> roleClass : allFlexoRoles.value()) {
				if (!aList.contains(roleClass)) {
					aList.add((Class<FlexoRole<?>>) roleClass);
				}
			}
		}
		if (cl.getSuperclass() != null) {
			appendDeclareFlexoRoles(aList, cl.getSuperclass());
		}

		for (Class<?> superInterface : cl.getInterfaces()) {
			appendDeclareFlexoRoles(aList, superInterface);
		}
	}

	private static void appendEditionActionTypes(List<Class<? extends EditionAction>> aList, Class<?> cl) {
		if (cl == null) {
			return;
		}
		if (cl.isAnnotationPresent(DeclareEditionActions.class)) {
			DeclareEditionActions allEditionActions = cl.getAnnotation(DeclareEditionActions.class);
			/*for (Class<? extends TechnologySpecificAction> editionActionClass : allEditionActions.value()) {
				if (!aList.contains(editionActionClass)) {
					aList.add((Class<? extends TechnologySpecificAction<?, ?, ?>>) editionActionClass);
				}
			}*/
			for (Class<? extends EditionAction> editionActionClass : allEditionActions.value()) {
				if (!aList.contains(editionActionClass)) {
					aList.add(editionActionClass);
				}
			}
		}
		if (cl.getSuperclass() != null) {
			appendEditionActionTypes(aList, cl.getSuperclass());
		}
		for (Class<?> superInterface : cl.getInterfaces()) {
			appendEditionActionTypes(aList, superInterface);
		}
	}

	private static void appendTechnologySpecificTypes(List<Class<? extends TechnologySpecificType>> aList, Class<?> taClass) {
		if (taClass == null) {
			return;
		}
		if (taClass.isAnnotationPresent(DeclareTechnologySpecificTypes.class)) {
			DeclareTechnologySpecificTypes allTypes = taClass.getAnnotation(DeclareTechnologySpecificTypes.class);
			for (Class<? extends TechnologySpecificType> typeClass : allTypes.value()) {
				if (!aList.contains(typeClass)) {
					aList.add(typeClass);
				}
			}
		}
		if (taClass.getSuperclass() != null) {
			appendTechnologySpecificTypes(aList, taClass.getSuperclass());
		}
		for (Class<?> superInterface : taClass.getInterfaces()) {
			appendTechnologySpecificTypes(aList, superInterface);
		}
	}

	private static void appendFMLObjectsTypes(List<Class<? extends FMLObject>> aList, Class<? extends FMLObject> cl,
			PamelaMetaModel pamelaMetaModel) throws ModelDefinitionException {

		ModelEntity<?> modelEntity = pamelaMetaModel.getModelEntity(cl);

		if (modelEntity == null) {
			logger.warning("Could not find ModelEntity " + cl);
			return;
		}

		if (cl.isAnnotationPresent(FML.class) && !FlexoRole.class.isAssignableFrom(cl) && !FlexoBehaviour.class.isAssignableFrom(cl)
				&& !EditionAction.class.isAssignableFrom(cl)) {
			// Good candidate
			aList.add(cl);
		}

		Iterator<ModelProperty<?>> properties = (Iterator) modelEntity.getProperties();
		while (properties.hasNext()) {
			ModelProperty<?> property = properties.next();
			Method getterMethod = property.getGetterMethod();
			if (getterMethod != null && getterMethod.isAnnotationPresent(FMLAttribute.class)
					&& FMLObject.class.isAssignableFrom(property.getType())) {
				appendFMLObjectsTypes(aList, (Class<? extends FMLObject>) property.getType(), pamelaMetaModel);
			}

		}
	}

	private static void appendAbstractFetchRequestActionTypes(List<Class<? extends AbstractFetchRequest<?, ?, ?, ?>>> aList, Class<?> cl) {
		if (cl.isAnnotationPresent(DeclareFetchRequests.class)) {
			DeclareFetchRequests allFetchRequestActions = cl.getAnnotation(DeclareFetchRequests.class);
			for (Class<? extends AbstractFetchRequest> fetchRequestClass : allFetchRequestActions.value()) {
				if (!aList.contains(fetchRequestClass)) {
					aList.add((Class) fetchRequestClass);
				}
			}
		}
		if (cl.getSuperclass() != null) {
			appendAbstractFetchRequestActionTypes(aList, cl.getSuperclass());
		}
		for (Class<?> superInterface : cl.getInterfaces()) {
			appendAbstractFetchRequestActionTypes(aList, superInterface);
		}
	}

	private static void appendFetchRequestActionTypes(List<Class<? extends FetchRequest<?, ?, ?>>> aList, Class<?> cl) {
		if (cl.isAnnotationPresent(DeclareFetchRequests.class)) {
			DeclareFetchRequests allFetchRequestActions = cl.getAnnotation(DeclareFetchRequests.class);
			for (Class<? extends AbstractFetchRequest> fetchRequestClass : allFetchRequestActions.value()) {
				if (FetchRequest.class.isAssignableFrom(fetchRequestClass) && !aList.contains(fetchRequestClass)) {
					aList.add((Class) fetchRequestClass);
				}
			}
		}
		if (cl.getSuperclass() != null) {
			appendFetchRequestActionTypes(aList, cl.getSuperclass());
		}
		for (Class<?> superInterface : cl.getInterfaces()) {
			appendFetchRequestActionTypes(aList, superInterface);
		}
	}

	private static void appendFlexoBehaviourTypes(List<Class<? extends FlexoBehaviour>> aList, Class<?> cl) {
		if (cl.isAnnotationPresent(DeclareFlexoBehaviours.class)) {
			DeclareFlexoBehaviours allFlexoBehaviours = cl.getAnnotation(DeclareFlexoBehaviours.class);
			for (Class<? extends FlexoBehaviour> flexoBehaviourClass : allFlexoBehaviours.value()) {
				if (!aList.contains(flexoBehaviourClass)) {
					aList.add(flexoBehaviourClass);
				}
			}
		}
		if (cl.getSuperclass() != null) {
			appendFlexoBehaviourTypes(aList, cl.getSuperclass());
		}
		for (Class<?> superInterface : cl.getInterfaces()) {
			appendFlexoBehaviourTypes(aList, superInterface);
		}
	}

	@Override
	public List<Class<? extends ModelSlot<?, ?>>> getModelSlotClassesForFlexoRole(Class<? extends FlexoRole<?>> roleClass) {
		List<Class<? extends ModelSlot<?, ?>>> returned = new ArrayList<>();
		for (TechnologyAdapter<?> ta : getTechnologyAdapters()) {
			for (Class<? extends ModelSlot<?, ?>> modelSlotClass : ta.getAvailableModelSlotTypes()) {
				if (getAvailableFlexoRoleTypes(modelSlotClass).contains(roleClass)) {
					returned.add(modelSlotClass);
				}
			}
		}
		return returned;
	}

	@Override
	public List<Class<? extends ModelSlot<?, ?>>> getModelSlotClassesForFlexoBehaviour(Class<? extends FlexoBehaviour> fbClass) {
		List<Class<? extends ModelSlot<?, ?>>> returned = new ArrayList<>();
		for (TechnologyAdapter<?> ta : getTechnologyAdapters()) {
			for (Class<? extends ModelSlot<?, ?>> modelSlotClass : ta.getAvailableModelSlotTypes()) {
				if (getAvailableFlexoBehaviourTypes(modelSlotClass).contains(fbClass)) {
					returned.add(modelSlotClass);
				}
			}
		}
		return returned;
	}

	@Override
	public List<Class<? extends ModelSlot<?, ?>>> getModelSlotClassesForEditionAction(Class<? extends EditionAction> eaClass) {
		List<Class<? extends ModelSlot<?, ?>>> returned = new ArrayList<>();
		for (TechnologyAdapter<?> ta : getTechnologyAdapters()) {
			for (Class<? extends ModelSlot<?, ?>> modelSlotClass : ta.getAvailableModelSlotTypes()) {
				if (getAvailableAbstractFetchRequestActionTypes(modelSlotClass).contains(eaClass)) {
					returned.add(modelSlotClass);
				}
				if (getAvailableEditionActionTypes(modelSlotClass).contains(eaClass)) {
					returned.add(modelSlotClass);
				}
			}
		}
		return returned;
	}

	@Override
	public String getDisplayableStatus() {
		StringBuffer sb = new StringBuffer();
		sb.append(super.getDisplayableStatus() + " with " + getTechnologyAdapters().size() + " technology adapters");
		for (TechnologyAdapter<?> ta : getTechnologyAdapters()) {
			sb.append("\n" + ta.getIdentifier() + StringUtils.buildWhiteSpaceIndentation(8 - ta.getIdentifier().length()) + " "
					+ ta.getName() + StringUtils.buildWhiteSpaceIndentation(30 - ta.getName().length()) + " status: "
					+ (ta.isActivated() ? "ACTIVATED" : "INACTIVE"));
		}
		return sb.toString();
	}

	@Override
	protected Collection<ServiceOperation<?>> makeAvailableServiceOperations() {
		Collection<ServiceOperation<?>> returned = super.makeAvailableServiceOperations();
		returned.add(ACTIVATE_TA);
		return returned;
	}

	public static ActivateTechnologyAdapter ACTIVATE_TA = new ActivateTechnologyAdapter();

	public static class ActivateTechnologyAdapter implements ServiceOperation<TechnologyAdapterService> {
		private ActivateTechnologyAdapter() {
		}

		@Override
		public String getOperationName() {
			return "activate_ta";
		}

		@Override
		public String usage(TechnologyAdapterService service) {
			return "service " + service.getServiceName() + " activate_ta <ta>";
		}

		@Override
		public String getSyntax(TechnologyAdapterService service) {
			return "service " + service.getServiceName() + " " + getOperationName() + " " + getArgument();
		}

		@Override
		public String description() {
			return "activate technology adapter";
		}

		@Override
		public String getArgument() {
			return "<ta>";
		}

		/*@Override
		public String getArgumentOption() {
			return null;
		}
		
		@Override
		public List<ServiceOperationOption> getOptions() {
			return null;
		}*/

		@Override
		public void execute(TechnologyAdapterService service, PrintStream out, PrintStream err, Object argument, Map<String, ?> options) {
			if (argument instanceof TechnologyAdapter) {
				TechnologyAdapter ta = (TechnologyAdapter) argument;
				out.println("Activate TechnologyAdapter " + ta);
				service.activateTechnologyAdapter(ta, true);
				out.println("TechnologyAdapter " + ta + " has been activated");
			}
		}

		@Override
		public String getStringRepresentation(Object argumentValue) {
			return getOperationName();
		}
	}

	@Override
	public String toString() {
		return getClass().getSimpleName() + "@" + Integer.toHexString(hashCode());
	}

	@Override
	public TechnologyAdapter<?> getDeclaringTechnologyAdapter(Class<? extends FMLObject> fmlObjectClass) {

		if (ModelSlot.class.isAssignableFrom(fmlObjectClass)) {
			return getTechnologyAdapterForModelSlot((Class<? extends ModelSlot>) fmlObjectClass);
		}

		if (FlexoBehaviour.class.isAssignableFrom(fmlObjectClass)) {
			return getTechnologyAdapterForBehaviourType((Class<? extends FlexoBehaviour>) fmlObjectClass);
		}

		if (FlexoRole.class.isAssignableFrom(fmlObjectClass)) {
			List<Class<? extends ModelSlot<?, ?>>> msClasses = getModelSlotClassesForFlexoRole(
					(Class<? extends FlexoRole<?>>) fmlObjectClass);
			if (msClasses.size() > 0) {
				return getTechnologyAdapterForModelSlot(msClasses.get(0));
			}
			return null;
		}

		if (EditionAction.class.isAssignableFrom(fmlObjectClass)) {
			List<Class<? extends ModelSlot<?, ?>>> msClasses = getModelSlotClassesForEditionAction(
					(Class<? extends EditionAction>) fmlObjectClass);
			if (msClasses.size() > 0) {
				return getTechnologyAdapterForModelSlot(msClasses.get(0));
			}
			return null;
		}

		logger.warning("Unexpected type: " + fmlObjectClass);

		return null;
	}

	private Map<Class<? extends FMLObject>, String> htmlReferenceDocumentation = new HashMap<>();

	private String buildHTMLReferenceDocumentation(Class<? extends FMLObject> fmlObjectClass) {

		TechnologyAdapter<?> ta = getDeclaringTechnologyAdapter(fmlObjectClass);
		System.out.println("pour=" + fmlObjectClass + " ta=" + ta);

		/*if (ModelSlot.class.isAssignableFrom(fmlObjectClass)) {
			TechnologyAdapter<?> ta = getTechnologyAdapterForModelSlot((Class<? extends ModelSlot>) fmlObjectClass);
			System.out.println("pour=" + fmlObjectClass + " ta=" + ta);
		}*/

		/*if (TechnologyObject.class.isAssignableFrom(fmlObjectClass)) {
			System.out.println("Pour " + fmlObjectClass);
			Type typeArgument = TypeUtils.getTypeArgument(fmlObjectClass, TechnologyObject.class, 0);
			System.out.println("Pour " + fmlObjectClass + " ta=" + typeArgument);
			if (TechnologyAdapter.class.isAssignableFrom(TypeUtils.getBaseClass(typeArgument))) {
				Class<? extends TechnologyAdapter> taClass = (Class<? extends TechnologyAdapter>) typeArgument;
				System.out.println("taClass=" + taClass);
			}
		}*/

		return ta.getHTMLReferenceDocumentation(fmlObjectClass);
	}

	@Override
	public String getHTMLReferenceDocumentation(Class<? extends FMLObject> fmlObjectClass) {

		String returned = htmlReferenceDocumentation.get(fmlObjectClass);
		if (returned == null) {
			returned = buildHTMLReferenceDocumentation(fmlObjectClass);
			htmlReferenceDocumentation.put(fmlObjectClass, returned);
		}
		return returned;
	}

}
