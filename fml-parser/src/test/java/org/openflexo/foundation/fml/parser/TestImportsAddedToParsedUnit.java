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

import org.junit.BeforeClass;
import org.junit.Test;
import org.openflexo.connie.DataBinding;
import org.openflexo.foundation.fml.ElementImportDeclaration;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.FlexoBehaviour;
import org.openflexo.foundation.fml.FlexoBehaviourArgument;
import org.openflexo.foundation.fml.FlexoEnum;
import org.openflexo.foundation.fml.FlexoEnumValue;
import org.openflexo.foundation.fml.JavaImportDeclaration;

/**
 * Imports added to a parsed unit (as New &gt; Element import does, CORE-F-32): each one on its own row, in their order, the blank row
 * after the group kept. Two imports added at once used to come out in reverse order, one of them on the row of the last parsed import
 * (P2PP-D-15). Also the other lists of FML whose last item has a postlude of its own: the parameters of a behaviour and the values of
 * an enum. Cases P2PP-D-15 does not cover are in KnownDefectsListTailInsertionTest (P2PP-D-16)
 */
public class TestImportsAddedToParsedUnit {

	@BeforeClass
	public static void initServiceManager() {
		TestFMLReindent.initServiceManager();
	}

	private static final String UNIT = String.join("\n", //
			"use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;", //
			"", //
			"import java.lang.String;", //
			"import org.openflexo.foundation.fml.VirtualModel;", //
			"", //
			"import [\"http://openflexo.org/test/A.fml\"];", //
			"", //
			"@URI(\"http://openflexo.org/test/ImportsAdded.fml\")", //
			"public model ImportsAdded {", //
			"}", "");

	private static JavaImportDeclaration javaImport(FMLCompilationUnit unit, String className) {
		JavaImportDeclaration returned = unit.getFMLModelFactory().newJavaImportDeclaration();
		returned.setFullQualifiedClassName(className);
		return returned;
	}

	private static ElementImportDeclaration elementImport(FMLCompilationUnit unit, String uri, String abbrev) {
		ElementImportDeclaration returned = unit.getFMLModelFactory().newElementImportDeclaration();
		returned.setResourceReference(new DataBinding<>("\"" + uri + "\""));
		returned.setAbbrev(abbrev);
		return returned;
	}

	@Test
	public void twoJavaImportsAdded() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(UNIT);
		unit.addToJavaImports(javaImport(unit, "java.lang.Integer"));
		unit.addToJavaImports(javaImport(unit, "java.lang.Boolean"));
		assertEquals(String.join("\n", //
				"use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;", //
				"", //
				"import java.lang.String;", //
				"import org.openflexo.foundation.fml.VirtualModel;", //
				"import java.lang.Integer;", //
				"import java.lang.Boolean;", //
				"", //
				"import [\"http://openflexo.org/test/A.fml\"];", //
				"", //
				"@URI(\"http://openflexo.org/test/ImportsAdded.fml\")", //
				"public model ImportsAdded {", //
				"}", ""), unit.getFMLPrettyPrint());
	}

	@Test
	public void oneJavaImportAdded() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(UNIT);
		unit.addToJavaImports(javaImport(unit, "java.lang.Integer"));
		assertEquals(String.join("\n", //
				"use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;", //
				"", //
				"import java.lang.String;", //
				"import org.openflexo.foundation.fml.VirtualModel;", //
				"import java.lang.Integer;", //
				"", //
				"import [\"http://openflexo.org/test/A.fml\"];", //
				"", //
				"@URI(\"http://openflexo.org/test/ImportsAdded.fml\")", //
				"public model ImportsAdded {", //
				"}", ""), unit.getFMLPrettyPrint());
	}

	@Test
	public void twoElementImportsAdded() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(UNIT);
		unit.addToElementImports(elementImport(unit, "http://openflexo.org/test/B.fml", "B"));
		unit.addToElementImports(elementImport(unit, "http://openflexo.org/test/C.fml", "C"));
		assertEquals(String.join("\n", //
				"use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;", //
				"", //
				"import java.lang.String;", //
				"import org.openflexo.foundation.fml.VirtualModel;", //
				"", //
				"import [\"http://openflexo.org/test/A.fml\"];", //
				"import Object B from [\"http://openflexo.org/test/B.fml\"];", //
				"import Object C from [\"http://openflexo.org/test/C.fml\"];", //
				"", //
				"@URI(\"http://openflexo.org/test/ImportsAdded.fml\")", //
				"public model ImportsAdded {", //
				"}", ""), unit.getFMLPrettyPrint());
	}

	private static final String BEHAVIOUR = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\n" + "import java.lang.String;\n\nmodel M {\n\n\tcreate::init(String a) {\n\t}\n\n}\n";

	private static FlexoBehaviourArgument param(FMLCompilationUnit unit, FlexoBehaviour b, String name) throws Exception {
		FlexoBehaviourArgument p = unit.getFMLModelFactory().newParameter(b);
		p.setName(name);
		p.setType(String.class);
		return p;
	}

	/** Two parameters added at the end of a parsed behaviour (prelude "", postlude ", ", postlude for last "") */
	@Test
	public void twoParametersAdded() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(BEHAVIOUR);
		FlexoBehaviour b = unit.getVirtualModel().getFlexoBehaviours().get(0);
		param(unit, b, "b");
		param(unit, b, "c");
		assertEquals(BEHAVIOUR.replace("(String a)", "(String a, String b, String c)"), unit.getFMLPrettyPrint());
	}

	/** One parameter added at the end of a parsed behaviour: unchanged path */
	@Test
	public void oneParameterAdded() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(BEHAVIOUR);
		FlexoBehaviour b = unit.getVirtualModel().getFlexoBehaviours().get(0);
		param(unit, b, "b");
		assertEquals(BEHAVIOUR.replace("(String a)", "(String a, String b)"), unit.getFMLPrettyPrint());
	}

	private static final String ENUM = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\n" + "model M {\n\n\tenum E {\n\t\tA,\n\t\tB\n\t}\n\n}\n";

	/** Two values added at the end of a parsed enum (row style, indented, postlude ",\n", postlude for last "\n") */
	@Test
	public void twoEnumValuesAdded() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(ENUM);
		FlexoEnum e = (FlexoEnum) unit.getVirtualModel().getAllRootFlexoConcepts().get(0);
		FlexoEnumValue c = unit.getFMLModelFactory().newFlexoEnumValue();
		c.setName("C");
		e.addToValues(c);
		FlexoEnumValue d = unit.getFMLModelFactory().newFlexoEnumValue();
		d.setName("D");
		e.addToValues(d);
		assertEquals(ENUM.replace("\t\tB\n", "\t\tB,\n\t\tC,\n\t\tD\n"), unit.getFMLPrettyPrint());
	}

}
