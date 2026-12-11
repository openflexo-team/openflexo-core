/**
 *
 * Copyright (c) 2026, Openflexo
 *
 * This file is part of Openflexo-core, a component of the software infrastructure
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
 *          of EPL 1.0, the licensors of this Program grant you additional
 *          permission to convey the resulting work. *
 *
 * This software is distributed in the hope that it will be useful, but WITHOUT ANY
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR
 * PURPOSE.
 *
 * See http://www.openflexo.org/license.html for details.
 *
 *
 * Please contact Openflexo (openflexo-contacts@openflexo.org)
 * or visit www.openflexo.org if you need additional information.
 *
 */


package org.openflexo.foundation.fml.parser;

import static org.junit.Assert.assertEquals;

import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.FlexoBehaviour;
import org.openflexo.foundation.fml.FlexoBehaviourArgument;
import org.openflexo.foundation.fml.JavaImportDeclaration;

/**
 * P2PP-D-16: children added at the end of a parsed list in the same update as a removal or a move of its parsed children still come out
 * misplaced (the cases P2PP-D-15 leaves to the general code). These tests fail until the defect is fixed. Skipped unless the environment
 * variable {@code OPENFLEXO_KNOWN_DEFECTS} is set:
 * 
 * <pre>
 * OPENFLEXO_KNOWN_DEFECTS=1 ./gradlew :fml-parser:cleanTest :fml-parser:test --tests '*KnownDefectsListTailInsertion*'
 * </pre>
 */
public class KnownDefectsListTailInsertionTest {

	@BeforeClass
	public static void initServiceManager() {
		Assume.assumeTrue("Known defects are run only when OPENFLEXO_KNOWN_DEFECTS is set", System.getenv("OPENFLEXO_KNOWN_DEFECTS") != null);
		TestFMLReindent.initServiceManager();
	}

	private static final String HEAD = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\n";
	private static final String UNIT = HEAD + "import java.lang.String;\nimport org.openflexo.foundation.fml.VirtualModel;\n\n"
			+ "model M {\n}\n";

	private static JavaImportDeclaration javaImport(FMLCompilationUnit unit, String className) {
		JavaImportDeclaration returned = unit.getFMLModelFactory().newJavaImportDeclaration();
		returned.setFullQualifiedClassName(className);
		return returned;
	}

	private static JavaImportDeclaration find(FMLCompilationUnit unit, String className) {
		for (JavaImportDeclaration i : unit.getJavaImports()) {
			if (i.getFullQualifiedClassName().equals(className)) {
				return i;
			}
		}
		throw new AssertionError(className);
	}

	/** The last parsed import removed, two added in the same update */
	@Test
	public void lastImportReplacedByTwo() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(UNIT);
		unit.removeFromJavaImports(find(unit, "org.openflexo.foundation.fml.VirtualModel"));
		unit.addToJavaImports(javaImport(unit, "java.lang.Integer"));
		unit.addToJavaImports(javaImport(unit, "java.lang.Boolean"));
		assertEquals(HEAD + "import java.lang.String;\nimport java.lang.Integer;\nimport java.lang.Boolean;\n\nmodel M {\n}\n",
				unit.getFMLPrettyPrint());
	}

	/** A parsed import moved to the end, one added after it */
	@Test
	public void importMovedThenOneAdded() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(UNIT);
		JavaImportDeclaration string = find(unit, "java.lang.String");
		unit.removeFromJavaImports(string);
		unit.addToJavaImports(string);
		unit.addToJavaImports(javaImport(unit, "java.lang.Integer"));
		assertEquals(HEAD + "import org.openflexo.foundation.fml.VirtualModel;\nimport java.lang.String;\nimport java.lang.Integer;\n\n"
				+ "model M {\n}\n", unit.getFMLPrettyPrint());
	}

	private static final String BEHAVIOUR = HEAD + "import java.lang.String;\n\nmodel M {\n\n\tcreate::init(String a) {\n\t}\n\n}\n";

	private static FlexoBehaviourArgument param(FMLCompilationUnit unit, FlexoBehaviour b, String name) throws Exception {
		FlexoBehaviourArgument p = unit.getFMLModelFactory().newParameter(b);
		p.setName(name);
		p.setType(String.class);
		return p;
	}

	/** The last parsed parameter removed, two added */
	@Test
	public void lastParameterReplacedByTwo() throws Exception {
		String source = BEHAVIOUR.replace("(String a)", "(String a, String z)");
		FMLCompilationUnit unit = TestFMLReindent.parse(source);
		FlexoBehaviour b = unit.getVirtualModel().getFlexoBehaviours().get(0);
		b.removeFromParameters(b.getParameters().get(1));
		param(unit, b, "b");
		param(unit, b, "c");
		assertEquals(BEHAVIOUR.replace("(String a)", "(String a, String b, String c)"), unit.getFMLPrettyPrint());
	}

}
