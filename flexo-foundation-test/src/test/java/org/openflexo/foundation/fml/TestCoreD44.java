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

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.IOException;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.openflexo.foundation.fml.action.CreateFlexoConcept;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.fml.rm.CompilationUnitResourceFactory;
import org.openflexo.foundation.resource.DirectoryResourceCenter;
import org.openflexo.foundation.test.OpenflexoTestCase;
import org.openflexo.test.OrderedRunner;
import org.openflexo.test.TestOrder;

/**
 * CORE-D-44: looking a concept up by name or URI ({@link FMLCompilationUnit#getFlexoConcept(String)}) in compilation units that import
 * each other visits each unit once: an unknown name gives null instead of a {@link StackOverflowError}, a known one is found through the
 * cycle.
 * 
 * @author sylvain
 * 
 */
@RunWith(OrderedRunner.class)
public class TestCoreD44 extends OpenflexoTestCase {

	private static final String BASE_URI = "http://openflexo.org/test/TestResourceCenter/";

	private static FMLCompilationUnit unitA;
	private static FMLCompilationUnit unitB;
	private static FMLCompilationUnit unitC;
	private static FlexoConcept conceptInC;

	@Test
	@TestOrder(1)
	public void testMakeImportCycle() throws Exception {
		instanciateTestServiceManager();
		DirectoryResourceCenter rc = makeNewDirectoryResourceCenter();
		FMLTechnologyAdapter fmlTA = serviceManager.getTechnologyAdapterService().getTechnologyAdapter(FMLTechnologyAdapter.class);
		CompilationUnitResourceFactory factory = fmlTA.getCompilationUnitResourceFactory();
		unitA = makeUnit(factory, fmlTA, rc, "CoreD44A");
		unitB = makeUnit(factory, fmlTA, rc, "CoreD44B");
		unitC = makeUnit(factory, fmlTA, rc, "CoreD44C");

		CreateFlexoConcept createConcept = CreateFlexoConcept.actionType.makeNewAction(unitC.getVirtualModel(), null, null);
		createConcept.setNewFlexoConceptName("InC");
		createConcept.doAction();
		assertTrue(createConcept.hasActionExecutionSucceeded());
		conceptInC = createConcept.getNewFlexoConcept();

		// A -> B -> A, and B -> C: a cycle, with a concept reachable through it
		unitA.ensureResourceImport(unitB, false);
		unitB.ensureResourceImport(unitA, false);
		unitB.ensureResourceImport(unitC, false);
		assertTrue(unitA.getElementImports().size() > 0 && unitB.getElementImports().size() > 1);
	}

	private static FMLCompilationUnit makeUnit(CompilationUnitResourceFactory factory, FMLTechnologyAdapter fmlTA,
			DirectoryResourceCenter rc, String name) throws Exception {
		CompilationUnitResource resource = factory.makeTopLevelCompilationUnitResource(name, BASE_URI + name + ".fml",
				fmlTA.getGlobalRepository(rc).getRootFolder(), true);
		return resource.getLoadedResourceData();
	}

	@Test
	@TestOrder(2)
	public void testUnknownNameInCycle() {
		assertNull(unitA.getFlexoConcept("NoSuchConcept"));
		assertNull(unitB.getFlexoConcept("NoSuchConcept"));
	}

	@Test
	@TestOrder(3)
	public void testKnownNamesThroughCycle() throws IOException {
		assertSame(conceptInC, unitA.getFlexoConcept("InC"));
		assertSame(conceptInC, unitA.getFlexoConcept(conceptInC.getURI()));
		assertSame(unitB.getVirtualModel(), unitA.getFlexoConcept("CoreD44B"));
		assertSame(unitA.getVirtualModel(), unitB.getFlexoConcept("CoreD44A"));
	}

}
