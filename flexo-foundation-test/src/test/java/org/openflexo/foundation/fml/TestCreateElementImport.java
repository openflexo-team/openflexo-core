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
import static org.junit.Assert.fail;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.openflexo.foundation.DefaultFlexoEditor;
import org.openflexo.foundation.FlexoEditor;
import org.openflexo.foundation.fml.action.CreateElementImport;
import org.openflexo.foundation.fml.action.CreateFlexoConcept;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.fml.rm.CompilationUnitResourceFactory;
import org.openflexo.connie.DataBinding;
import org.openflexo.foundation.resource.DirectoryResourceCenter;
import org.openflexo.foundation.resource.SaveResourceException;
import org.openflexo.foundation.test.OpenflexoTestCase;
import org.openflexo.pamela.exceptions.ModelDefinitionException;
import org.openflexo.pamela.validation.ValidationIssue;
import org.openflexo.pamela.validation.ValidationReport;
import org.openflexo.test.OrderedRunner;
import org.openflexo.test.TestOrder;

/**
 * Tests the action New &gt; Element import ({@link CreateElementImport}) with the only technology of the core, FML, whose objects it
 * refuses (CORE-D-103): the choices it asks for in order, the refusal of FML objects and of the unit itself, and that a refused action
 * changes nothing, the refusal of ensureElementImport, and that an import of an object of an FML unit written by hand designates
 * nothing and is reported by validation. The import of an element and the rules on aliases are tested with OWL (TestCreateOWLElementImport, owl-ta-test).
 * 
 * @author sylvain
 * 
 */
@RunWith(OrderedRunner.class)
public class TestCreateElementImport extends OpenflexoTestCase {

	private static final String IMPORTING_URI = "http://openflexo.org/test/TestResourceCenter/ElementImportImporting.fml";
	private static final String IMPORTED_URI = "http://openflexo.org/test/TestResourceCenter/ElementImportImported.fml";

	private static DirectoryResourceCenter resourceCenter;
	private static CompilationUnitResource importingResource;
	private static CompilationUnitResource importedResource;
	private static FlexoConcept shape;
	private static FlexoConcept local;

	private static CreateElementImport makeAction(FMLCompilationUnit unit) {
		return CreateElementImport.actionType.makeNewAction(unit, null, null);
	}

	private static FlexoConcept makeConcept(VirtualModel virtualModel, String name, FlexoEditor editor) {
		CreateFlexoConcept action = CreateFlexoConcept.actionType.makeNewAction(virtualModel, null, editor);
		action.setNewFlexoConceptName(name);
		action.doAction();
		assertTrue(action.hasActionExecutionSucceeded());
		return action.getNewFlexoConcept();
	}

	@Test
	@TestOrder(1)
	public void testCreateVirtualModels() throws SaveResourceException, ModelDefinitionException, IOException {
		instanciateTestServiceManager();
		resourceCenter = makeNewDirectoryResourceCenter();
		FlexoEditor editor = new DefaultFlexoEditor(null, serviceManager);

		FMLTechnologyAdapter fmlTA = serviceManager.getTechnologyAdapterService().getTechnologyAdapter(FMLTechnologyAdapter.class);
		CompilationUnitResourceFactory factory = fmlTA.getCompilationUnitResourceFactory();
		importingResource = factory.makeTopLevelCompilationUnitResource("ElementImportImporting", IMPORTING_URI,
				fmlTA.getGlobalRepository(resourceCenter).getRootFolder(), true);
		importedResource = factory.makeTopLevelCompilationUnitResource("ElementImportImported", IMPORTED_URI,
				fmlTA.getGlobalRepository(resourceCenter).getRootFolder(), true);
		shape = makeConcept(importedResource.getLoadedResourceData().getVirtualModel(), "Shape", editor);
		local = makeConcept(importingResource.getLoadedResourceData().getVirtualModel(), "Local", editor);
		assertNotNull(shape);
		assertNotNull(local);
	}

	@Test
	@TestOrder(2)
	public void testChoicesInOrder() {
		FMLCompilationUnit unit = importingResource.getCompilationUnit();
		CreateElementImport action = makeAction(unit);
		assertTrue(CreateElementImport.actionType.isEnabled(unit, null));
		assertEquals("please_choose_a_technology_adapter", action.getInvalidityReason());

		FMLTechnologyAdapter fmlTA = serviceManager.getTechnologyAdapterService().getTechnologyAdapter(FMLTechnologyAdapter.class);
		action.setTechnologyAdapter(fmlTA);
		assertEquals("please_choose_a_resource_type", action.getInvalidityReason());
		assertTrue(action.getAvailableResourceTypes().contains(CompilationUnitResource.class));

		action.setResourceType(CompilationUnitResource.class);
		assertEquals("please_choose_a_resource", action.getInvalidityReason());

		// The resource sets the type of resource when none is chosen
		CreateElementImport other = makeAction(unit);
		other.setResource(importedResource);
		assertSame(fmlTA, other.getTechnologyAdapter());
		assertEquals(CompilationUnitResource.class, other.getResourceType());
		// The type of resource resets a resource that is not of that type
		other.setResourceType(null);
		assertNull(other.getResource());
	}

	@Test
	@TestOrder(3)
	public void testRefusedImports() {
		FMLCompilationUnit unit = importingResource.getCompilationUnit();
		int importCount = unit.getElementImports().size();
		int useCount = unit.getUseDeclarations().size();
		int namespaceCount = unit.getNamespaces().size();

		// The objects of an FML unit: their identifier is not kept by the textual FML (CORE-D-103)
		CreateElementImport fmlObject = makeAction(unit);
		fmlObject.setResource(importedResource);
		fmlObject.setElement(shape);
		assertEquals("an_fml_object_cannot_be_imported_this_way", fmlObject.getInvalidityReason());
		fmlObject.doAction();
		assertTrue(fmlObject.hasActionExecutionFailed());

		// An element of the unit itself
		CreateElementImport self = makeAction(unit);
		self.setResource(importingResource);
		self.setElement(local);
		self.setResourceAlias("Self");
		assertEquals("a_compilation_unit_cannot_import_itself", self.getInvalidityReason());
		self.doAction();
		assertTrue(self.hasActionExecutionFailed());

		// The refused actions declared nothing
		assertEquals(importCount, unit.getElementImports().size());
		assertEquals(useCount, unit.getUseDeclarations().size());
		assertEquals(namespaceCount, unit.getNamespaces().size());
	}

	@Test
	@TestOrder(4)
	public void testEnsureElementImportRefusesAnFMLObject() {
		FMLCompilationUnit unit = importingResource.getCompilationUnit();
		int importCount = unit.getElementImports().size();
		try {
			unit.ensureElementImport(shape, false);
			fail("ensureElementImport accepted an FML object");
		} catch (IllegalArgumentException expected) {
			// CORE-D-103
		}
		assertEquals(importCount, unit.getElementImports().size());
	}

	/**
	 * An import of an object of an FML unit written by hand (as {@code import FlexoConcept S from [Imported:"FLX-n"];} is parsed) designates
	 * nothing, instead of the object that has that FlexoID once the unit is read again, and validation reports it (CORE-D-103)
	 */
	@Test
	@TestOrder(5)
	public void testImportOfAnObjectOfAnFMLUnitIsReported() throws Exception {
		FMLCompilationUnit unit = importingResource.getCompilationUnit();
		ElementImportDeclaration resourceImport = unit.ensureResourceImport(importedResource.getLoadedResourceData(), false);
		ElementImportDeclaration declaration = unit.getFMLModelFactory().newElementImportDeclaration();
		declaration.setResourceReference(new DataBinding<>(resourceImport.getAbbrev()));
		declaration.setObjectReference(new DataBinding<>("\"" + shape.getLocalIdentifier() + "\""));
		declaration.setAbbrev("ShapeConcept");
		unit.addToElementImports(declaration);
		try {
			assertTrue(declaration.designatesAnObjectOfAnFMLUnit());
			assertFalse(resourceImport.designatesAnObjectOfAnFMLUnit());
			assertNull(declaration.getReferencedObject());
			assertSame(importedResource.getLoadedResourceData(), resourceImport.getReferencedObject());

			ValidationReport report = serviceManager.getVirtualModelLibrary().getFMLValidationModel().validate(unit);
			List<Class<?>> rules = new ArrayList<>();
			for (ValidationIssue<?, ?> issue : report.getAllIssues()) {
				if (issue.getValidable() == declaration) {
					rules.add(issue.getCause().getClass());
				}
			}
			assertEquals(List.of(ElementImportDeclaration.FMLUnitObjectCannotBeImported.class), rules);
		} finally {
			unit.removeFromElementImports(declaration);
		}
	}

}
