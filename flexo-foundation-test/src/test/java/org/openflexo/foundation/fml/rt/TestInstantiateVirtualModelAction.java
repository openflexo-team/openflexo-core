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

package org.openflexo.foundation.fml.rt;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.openflexo.foundation.fml.FMLTechnologyAdapter;
import org.openflexo.foundation.fml.VirtualModel;
import org.openflexo.foundation.fml.action.CreateContainedVirtualModel;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.fml.rm.CompilationUnitResourceFactory;
import org.openflexo.foundation.fml.rt.action.CreateBasicVirtualModelInstance;
import org.openflexo.foundation.fml.rt.rm.FMLRTVirtualModelInstanceResource;
import org.openflexo.foundation.resource.DirectoryResourceCenter;
import org.openflexo.foundation.test.OpenflexoTestCase;
import org.openflexo.test.OrderedRunner;
import org.openflexo.test.TestOrder;

/**
 * Tests the {@code Instantiate} entry of a {@link VirtualModel} ({@link CreateBasicVirtualModelInstance#instantiateActionType}): which
 * VirtualModels offer it, the folder chosen by default, the validation of the name (the name of the resource: there is no title any more),
 * and the loading of an instance whose file still carries the former {@code title} attribute.
 */
@RunWith(OrderedRunner.class)
public class TestInstantiateVirtualModelAction extends OpenflexoTestCase {

	private static DirectoryResourceCenter resourceCenter;
	private static VirtualModel topLevelVirtualModel;
	private static VirtualModel abstractVirtualModel;
	private static VirtualModel containedVirtualModel;
	private static FMLRTVirtualModelInstanceRepository<?> instanceRepository;
	private static FMLRTVirtualModelInstance newInstance;

	private static VirtualModel makeTopLevelVirtualModel(String name) throws Exception {
		FMLTechnologyAdapter fmlTechnologyAdapter = serviceManager.getTechnologyAdapterService()
				.getTechnologyAdapter(FMLTechnologyAdapter.class);
		CompilationUnitResourceFactory factory = fmlTechnologyAdapter.getCompilationUnitResourceFactory();
		CompilationUnitResource resource = factory.makeTopLevelCompilationUnitResource(name, "http://openflexo.org/test/" + name,
				fmlTechnologyAdapter.getGlobalRepository(resourceCenter).getRootFolder(), true);
		return resource.getLoadedResourceData().getVirtualModel();
	}

	@Test
	@TestOrder(1)
	public void testCreateVirtualModels() throws Exception {
		instanciateTestServiceManager();
		resourceCenter = makeNewDirectoryResourceCenter();

		topLevelVirtualModel = makeTopLevelVirtualModel("Instantiable");
		abstractVirtualModel = makeTopLevelVirtualModel("AbstractOne");
		abstractVirtualModel.setAbstract(true);

		CreateContainedVirtualModel action = CreateContainedVirtualModel.actionType
				.makeNewAction(topLevelVirtualModel.getCompilationUnit(), null, null);
		action.setNewVirtualModelName("Contained");
		action.doAction();
		assertTrue(action.hasActionExecutionSucceeded());
		containedVirtualModel = action.getNewVirtualModel();
		assertSame(topLevelVirtualModel, containedVirtualModel.getContainerVirtualModel());

		instanceRepository = serviceManager.getTechnologyAdapterService().getTechnologyAdapter(FMLRTTechnologyAdapter.class)
				.getVirtualModelInstanceRepository(resourceCenter);
		assertNotNull(instanceRepository);
	}

	/**
	 * Offered on a top-level, non-abstract VirtualModel and on its compilation unit; neither on an abstract nor on a contained one
	 */
	@Test
	@TestOrder(2)
	public void testVisibility() {
		assertTrue(CreateBasicVirtualModelInstance.instantiateActionType.isVisibleForSelection(topLevelVirtualModel, null));
		assertTrue(CreateBasicVirtualModelInstance.instantiateActionType.isVisibleForSelection(topLevelVirtualModel.getCompilationUnit(),
				null));
		assertFalse(CreateBasicVirtualModelInstance.instantiateActionType.isVisibleForSelection(abstractVirtualModel, null));
		assertFalse(CreateBasicVirtualModelInstance.instantiateActionType.isVisibleForSelection(containedVirtualModel, null));
		assertFalse(
				CreateBasicVirtualModelInstance.instantiateActionType.isVisibleForSelection(instanceRepository.getRootFolder(), null));
		// The action is registered on both classes
		assertTrue(topLevelVirtualModel.getActionList().contains(CreateBasicVirtualModelInstance.instantiateActionType));
		assertTrue(topLevelVirtualModel.getCompilationUnit().getActionList()
				.contains(CreateBasicVirtualModelInstance.instantiateActionType));
	}

	/**
	 * Called on the VirtualModel: the VirtualModel is preset, the folder defaults to the root of the instances of its resource center, and
	 * the name is the only thing to give
	 */
	@Test
	@TestOrder(3)
	public void testInstantiate() throws Exception {
		CreateBasicVirtualModelInstance action = CreateBasicVirtualModelInstance.instantiateActionType
				.makeNewAction(topLevelVirtualModel.getCompilationUnit(), null, null);
		assertSame(topLevelVirtualModel, action.getVirtualModel());
		assertTrue(action.isFolderToBeChosen());
		assertSame(instanceRepository.getRootFolder(), action.getFolder());
		assertEquals("no_virtual_model_instance_name_defined", action.getInvalidityReason());

		action.setFolder(null);
		action.setNewVirtualModelInstanceName("MyInstance");
		assertEquals("no_folder_selected_for_virtual_model_instance", action.getInvalidityReason());
		action.setFolder(instanceRepository.getRootFolder());
		assertNull(action.getInvalidityReason());

		action.doAction();
		assertTrue(String.valueOf(action.getFailure()), action.hasActionExecutionSucceeded());
		newInstance = action.getNewVirtualModelInstance();
		assertNotNull(newInstance);
		assertSame(topLevelVirtualModel, newInstance.getVirtualModel());
		assertEquals("MyInstance", newInstance.getName());
		assertEquals("MyInstance", newInstance.getResource().getName());
		assertSame(newInstance.getResource(), instanceRepository.getRootFolder().getResourceWithName("MyInstance"));
		assertTrue(((FMLRTVirtualModelInstanceResource) newInstance.getResource()).getIODelegate().exists());

		// The New > Instantiate virtual model entry, on a folder, does not ask for a folder
		CreateBasicVirtualModelInstance onFolder = CreateBasicVirtualModelInstance.actionType
				.makeNewAction(instanceRepository.getRootFolder(), null, null);
		assertFalse(onFolder.isFolderToBeChosen());

		// Whatever the entry, an abstract VirtualModel cannot be instantiated; a contained one may be, in a folder, as FML scripts do
		onFolder.setNewVirtualModelInstanceName("Other");
		onFolder.setVirtualModel(abstractVirtualModel);
		assertEquals("an_abstract_virtual_model_cannot_be_instantiated", onFolder.getInvalidityReason());
		onFolder.setVirtualModel(containedVirtualModel);
		assertNull(onFolder.getInvalidityReason());
		onFolder.setVirtualModel(topLevelVirtualModel);
		assertNull(onFolder.getInvalidityReason());
	}

	/**
	 * A second instance with the same name is refused, before and during execution
	 */
	@Test
	@TestOrder(4)
	public void testDuplicateNameIsRefused() {
		CreateBasicVirtualModelInstance action = CreateBasicVirtualModelInstance.instantiateActionType.makeNewAction(topLevelVirtualModel,
				null, null);
		action.setNewVirtualModelInstanceName("MyInstance");
		assertEquals("a_virtual_model_instance_with_that_name_already_exists", action.getInvalidityReason());
		action.doAction();
		assertTrue(action.hasActionExecutionFailed());
		assertNull(action.getNewVirtualModelInstance());
	}

	/**
	 * An instance saved before the title was removed carries a {@code title} attribute: it is ignored on loading, and dropped at the next
	 * save
	 */
	@Test
	@TestOrder(5)
	public void testLegacyTitleAttributeIsIgnored() throws Exception {
		FMLRTVirtualModelInstanceResource resource = (FMLRTVirtualModelInstanceResource) newInstance.getResource();
		resource.save();
		File xmlFile = findSerializationFile("MyInstance");
		String xml = Files.readString(xmlFile.toPath(), StandardCharsets.UTF_8);
		assertFalse(xml.contains(" title="));
		Files.writeString(xmlFile.toPath(), xml.replaceFirst("<FMLRTVirtualModelInstance ", "<FMLRTVirtualModelInstance title=\"Legacy title\" "),
				StandardCharsets.UTF_8);

		resource.unloadResourceData(false);
		FMLRTVirtualModelInstance reloaded = resource.getResourceData();
		assertNotNull(reloaded);
		assertEquals("MyInstance", reloaded.getName());
		assertSame(topLevelVirtualModel, reloaded.getVirtualModel());

		reloaded.setIsModified();
		resource.save();
		assertFalse(Files.readString(xmlFile.toPath(), StandardCharsets.UTF_8).contains(" title="));
	}

	private static File findSerializationFile(String instanceName) throws IOException {
		try (Stream<Path> paths = Files.walk(resourceCenter.getRootDirectory().toPath())) {
			List<Path> found = paths.filter(p -> p.getFileName().toString().equals(instanceName + ".fml.rt.xml"))
					.collect(Collectors.toList());
			assertEquals(String.valueOf(found), 1, found.size());
			return found.get(0).toFile();
		}
	}
}
