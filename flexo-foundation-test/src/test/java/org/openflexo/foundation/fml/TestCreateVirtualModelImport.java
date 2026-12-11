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

package org.openflexo.foundation.fml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.openflexo.foundation.fml.action.CreateVirtualModelImport;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.fml.rm.CompilationUnitResourceFactory;
import org.openflexo.foundation.resource.DirectoryResourceCenter;
import org.openflexo.foundation.resource.FileSystemBasedResourceCenter;
import org.openflexo.foundation.resource.SaveResourceException;
import org.openflexo.foundation.test.OpenflexoTestCase;
import org.openflexo.pamela.exceptions.ModelDefinitionException;
import org.openflexo.rm.ResourceLocator;
import org.openflexo.test.OrderedRunner;
import org.openflexo.test.TestOrder;

/**
 * Tests the action New &gt; VirtualModel import ({@link CreateVirtualModelImport}) on an {@link FMLCompilationUnit}: import of a
 * top-level VirtualModel with an alias, of a contained VirtualModel as an anonymous import, the refused cases, and the reload of the imports
 * 
 * @author sylvain
 * 
 */
@RunWith(OrderedRunner.class)
public class TestCreateVirtualModelImport extends OpenflexoTestCase {

	private static final String IMPORTING_URI = "http://openflexo.org/test/TestResourceCenter/VMImportImporting.fml";
	private static final String IMPORTED_URI = "http://openflexo.org/test/TestResourceCenter/VMImportImported.fml";

	private static DirectoryResourceCenter resourceCenter;
	private static CompilationUnitResource importingResource;
	private static CompilationUnitResource importedResource;
	private static CompilationUnitResource containedResource;

	private static CreateVirtualModelImport makeAction(FMLCompilationUnit unit) {
		return CreateVirtualModelImport.actionType.makeNewAction(unit, null, null);
	}

	@Test
	@TestOrder(1)
	public void testCreateVirtualModels() throws SaveResourceException, ModelDefinitionException, IOException {
		instanciateTestServiceManager();
		resourceCenter = makeNewDirectoryResourceCenter();

		FMLTechnologyAdapter fmlTA = serviceManager.getTechnologyAdapterService().getTechnologyAdapter(FMLTechnologyAdapter.class);
		CompilationUnitResourceFactory factory = fmlTA.getCompilationUnitResourceFactory();
		importingResource = factory.makeTopLevelCompilationUnitResource("VMImportImporting", IMPORTING_URI,
				fmlTA.getGlobalRepository(resourceCenter).getRootFolder(), true);
		importedResource = factory.makeTopLevelCompilationUnitResource("VMImportImported", IMPORTED_URI,
				fmlTA.getGlobalRepository(resourceCenter).getRootFolder(), true);
		containedResource = factory.makeContainedCompilationUnitResource("VMImportContained", importedResource, true);
		assertNotNull(importingResource.getLoadedResourceData().getVirtualModel());
		assertNotNull(importedResource.getLoadedResourceData().getVirtualModel());
		assertNotNull(containedResource.getLoadedResourceData().getVirtualModel());
	}

	@Test
	@TestOrder(2)
	public void testImportTopLevelWithAlias() {
		FMLCompilationUnit unit = importingResource.getCompilationUnit();
		CreateVirtualModelImport action = makeAction(unit);
		assertTrue(CreateVirtualModelImport.actionType.isEnabled(unit, null));
		assertEquals("please_choose_a_virtual_model_to_import", action.getInvalidityReason());

		action.setImportedResource(importedResource);
		// The alias defaults to the name of the VirtualModel
		assertEquals("VMImportImported", action.getAlias());
		action.setAlias("Imported");
		assertNull(action.getInvalidityReason());

		action.doAction();
		assertTrue(action.hasActionExecutionSucceeded());
		ElementImportDeclaration declaration = action.getNewImportDeclaration();
		assertNotNull(declaration);
		assertEquals("Imported", declaration.getAbbrev());
		assertSame(declaration, unit.getElementImport("Imported"));
		assertTrue(unit.getElementImports().contains(declaration));

		String fml = unit.getFMLPrettyPrint();
		assertTrue(fml, fml.contains("import VirtualModel Imported from [TESTRESOURCECENTER+\"/VMImportImported.fml\"];"));
	}

	@Test
	@TestOrder(3)
	public void testRefusedImports() {
		FMLCompilationUnit unit = importingResource.getCompilationUnit();
		int importCount = unit.getElementImports().size();

		CreateVirtualModelImport self = makeAction(unit);
		self.setImportedResource(importingResource);
		assertEquals("a_compilation_unit_cannot_import_itself", self.getInvalidityReason());

		CreateVirtualModelImport twice = makeAction(unit);
		twice.setImportedResource(importedResource);
		assertEquals("this_virtual_model_is_already_imported", twice.getInvalidityReason());
		twice.doAction();
		assertTrue(twice.hasActionExecutionFailed());

		CreateVirtualModelImport badAlias = makeAction(unit);
		badAlias.setImportedResource(containedResource);
		badAlias.setAlias("1Contained");
		assertEquals("the_alias_must_be_a_valid_identifier", badAlias.getInvalidityReason());
		badAlias.setAlias("Imported");
		assertEquals("this_alias_is_already_used_by_another_import", badAlias.getInvalidityReason());
		badAlias.setAlias("from");
		assertEquals("the_alias_must_not_be_a_keyword", badAlias.getInvalidityReason());
		badAlias.setAlias("null");
		assertEquals("the_alias_must_not_be_a_keyword", badAlias.getInvalidityReason());
		// The namespace of the resource center, declared by the first import
		assertEquals(1, unit.getNamespaces().size());
		badAlias.setAlias(unit.getNamespaces().get(0).getAbbrev());
		assertEquals("this_alias_is_already_used_by_another_import", badAlias.getInvalidityReason());

		assertEquals(importCount, unit.getElementImports().size());
	}

	@Test
	@TestOrder(4)
	public void testImportContainedAnonymous() throws SaveResourceException {
		FMLCompilationUnit unit = importingResource.getCompilationUnit();
		CreateVirtualModelImport action = makeAction(unit);
		action.setImportedResource(containedResource);
		assertEquals("VMImportContained", action.getAlias());
		assertFalse(action.isAnonymous());
		// Without the anonymous option, an alias is required
		action.setAlias("");
		assertEquals("please_choose_an_alias", action.getInvalidityReason());
		// Anonymous: the alias, even an invalid one, is ignored
		action.setAlias("1Ignored");
		action.setAnonymous(true);
		assertNull(action.getInvalidityReason());

		action.doAction();
		assertTrue(action.hasActionExecutionSucceeded());
		ElementImportDeclaration declaration = action.getNewImportDeclaration();
		assertNotNull(declaration);
		assertNull(declaration.getAbbrev());

		String fml = unit.getFMLPrettyPrint();
		assertTrue(fml, fml.contains("import [TESTRESOURCECENTER+\"/VMImportImported.fml/VMImportContained.fml\"];"));

		importingResource.save();
		importedResource.save();
		containedResource.save();
	}

	/**
	 * The imports are found again, with their alias, in a fresh service manager reading the saved unit
	 */
	@Test
	@TestOrder(5)
	public void testReload() throws IOException {
		File importingDir = ResourceLocator.retrieveResourceAsFile(importingResource.getDirectory());
		File importedDir = ResourceLocator.retrieveResourceAsFile(importedResource.getDirectory());

		instanciateTestServiceManager();
		resourceCenter = makeNewDirectoryResourceCenter();
		copyIntoResourceCenter(importedDir, (FileSystemBasedResourceCenter) resourceCenter);
		copyIntoResourceCenter(importingDir, (FileSystemBasedResourceCenter) resourceCenter);

		CompilationUnitResource reloaded = serviceManager.getVirtualModelLibrary().getCompilationUnitResource(IMPORTING_URI);
		assertNotNull(reloaded);
		FMLCompilationUnit unit = reloaded.getCompilationUnit();
		assertNotNull(unit);

		ElementImportDeclaration aliased = unit.getElementImport("Imported");
		assertNotNull(aliased);
		assertTrue(aliased.getReferencedObject() instanceof FMLCompilationUnit);
		assertEquals(IMPORTED_URI, ((FMLCompilationUnit) aliased.getReferencedObject()).getVirtualModel().getURI());

		boolean containedFound = false;
		for (ElementImportDeclaration declaration : unit.getElementImports()) {
			if (declaration.getAbbrev() == null && declaration.getReferencedObject() instanceof FMLCompilationUnit
					&& "VMImportContained".equals(((FMLCompilationUnit) declaration.getReferencedObject()).getVirtualModel().getName())) {
				containedFound = true;
			}
		}
		assertTrue(unit.getFMLPrettyPrint(), containedFound);
	}

}
