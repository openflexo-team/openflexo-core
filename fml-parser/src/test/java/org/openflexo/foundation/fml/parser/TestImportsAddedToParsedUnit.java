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
import static org.junit.Assert.assertTrue;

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
 * an enum, and the additions made in the same update as a removal or a move of parsed children (P2PP-D-16)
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

	private static final String TAIL_HEAD = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\n";
	private static final String TAIL_UNIT = TAIL_HEAD + "import java.lang.String;\nimport org.openflexo.foundation.fml.VirtualModel;\n\n"
			+ "model M {\n}\n";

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
		FMLCompilationUnit unit = TestFMLReindent.parse(TAIL_UNIT);
		unit.removeFromJavaImports(find(unit, "org.openflexo.foundation.fml.VirtualModel"));
		unit.addToJavaImports(javaImport(unit, "java.lang.Integer"));
		unit.addToJavaImports(javaImport(unit, "java.lang.Boolean"));
		assertEquals(TAIL_HEAD + "import java.lang.String;\nimport java.lang.Integer;\nimport java.lang.Boolean;\n\nmodel M {\n}\n",
				unit.getFMLPrettyPrint());
	}

	/** A parsed import moved to the end, one added after it */
	@Test
	public void importMovedThenOneAdded() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(TAIL_UNIT);
		JavaImportDeclaration string = find(unit, "java.lang.String");
		unit.removeFromJavaImports(string);
		unit.addToJavaImports(string);
		unit.addToJavaImports(javaImport(unit, "java.lang.Integer"));
		assertEquals(TAIL_HEAD + "import org.openflexo.foundation.fml.VirtualModel;\nimport java.lang.String;\nimport java.lang.Integer;\n\n"
				+ "model M {\n}\n", unit.getFMLPrettyPrint());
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

	/** The last value of a parsed enum replaced by two (row style, indented) */
	@Test
	public void lastEnumValueReplacedByTwo() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(ENUM);
		FlexoEnum e = (FlexoEnum) unit.getVirtualModel().getAllRootFlexoConcepts().get(0);
		e.removeFromValues(e.getValues().get(1));
		FlexoEnumValue c = unit.getFMLModelFactory().newFlexoEnumValue();
		c.setName("C");
		e.addToValues(c);
		FlexoEnumValue d = unit.getFMLModelFactory().newFlexoEnumValue();
		d.setName("D");
		e.addToValues(d);
		assertEquals(ENUM.replace("\t\tB\n", "\t\tC,\n\t\tD\n"), unit.getFMLPrettyPrint());
	}

	/** The two last parsed imports removed, one added */
	@Test
	public void lastTwoImportsReplacedByOne() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(TAIL_UNIT.replace("VirtualModel;\n", "VirtualModel;\nimport java.lang.Double;\n"));
		unit.removeFromJavaImports(find(unit, "org.openflexo.foundation.fml.VirtualModel"));
		unit.removeFromJavaImports(find(unit, "java.lang.Double"));
		unit.addToJavaImports(javaImport(unit, "java.lang.Boolean"));
		assertEquals(TAIL_HEAD + "import java.lang.String;\nimport java.lang.Boolean;\n\nmodel M {\n}\n", unit.getFMLPrettyPrint());
	}

	/** The last parsed import removed, nothing added: the path P2PP-D-16 does not take */
	@Test
	public void lastImportRemoved() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(TAIL_UNIT);
		unit.removeFromJavaImports(find(unit, "org.openflexo.foundation.fml.VirtualModel"));
		assertEquals(TAIL_HEAD + "import java.lang.String;\n\nmodel M {\n}\n", unit.getFMLPrettyPrint());
	}

	private static final String THREE_IMPORTS_UNIT = TAIL_HEAD
			+ "import java.lang.String;\nimport java.lang.Double;\nimport org.openflexo.foundation.fml.VirtualModel;\n\nmodel M {\n}\n";

	/** First import moved after the second, the last removed, one added */
	@Test
	public void moveAndRemoveLastThenAdd() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(THREE_IMPORTS_UNIT);
		JavaImportDeclaration string = find(unit, "java.lang.String");
		unit.removeFromJavaImports(find(unit, "org.openflexo.foundation.fml.VirtualModel"));
		unit.removeFromJavaImports(string);
		unit.addToJavaImports(string);
		unit.addToJavaImports(javaImport(unit, "java.lang.Integer"));
		assertEquals(TAIL_HEAD + "import java.lang.Double;\nimport java.lang.String;\nimport java.lang.Integer;\n\nmodel M {\n}\n",
				unit.getFMLPrettyPrint());
	}

	/** Middle import removed, last kept, two added */
	@Test
	public void middleRemovedTwoAdded() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(THREE_IMPORTS_UNIT);
		unit.removeFromJavaImports(find(unit, "java.lang.Double"));
		unit.addToJavaImports(javaImport(unit, "java.lang.Integer"));
		unit.addToJavaImports(javaImport(unit, "java.lang.Boolean"));
		assertEquals(TAIL_HEAD + "import java.lang.String;\nimport org.openflexo.foundation.fml.VirtualModel;\nimport java.lang.Integer;\nimport java.lang.Boolean;\n\nmodel M {\n}\n",
				unit.getFMLPrettyPrint());
	}

	private static final String BEHAVIOUR_THREE_PARAMS = TAIL_HEAD + "import java.lang.String;\n\nmodel M {\n\n\tcreate::init(String a, String y, String z) {\n\t}\n\n}\n";

	/** Two last parameters removed, two added */
	@Test
	public void twoLastParametersReplacedByTwo() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(BEHAVIOUR_THREE_PARAMS);
		FlexoBehaviour b = unit.getVirtualModel().getFlexoBehaviours().get(0);
		b.removeFromParameters(b.getParameters().get(2));
		b.removeFromParameters(b.getParameters().get(1));
		param(unit, b, "b");
		param(unit, b, "c");
		assertEquals(BEHAVIOUR_THREE_PARAMS.replace("(String a, String y, String z)", "(String a, String b, String c)"), unit.getFMLPrettyPrint());
	}

	/** Parameter moved to the end and the (old) last removed, one added */
	@Test
	public void parameterMovedLastRemovedOneAdded() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(BEHAVIOUR_THREE_PARAMS);
		FlexoBehaviour b = unit.getVirtualModel().getFlexoBehaviours().get(0);
		FlexoBehaviourArgument a = b.getParameters().get(0);
		b.removeFromParameters(b.getParameters().get(2));
		b.removeFromParameters(a);
		b.addToParameters(a);
		param(unit, b, "c");
		assertEquals(BEHAVIOUR_THREE_PARAMS.replace("(String a, String y, String z)", "(String y, String a, String c)"), unit.getFMLPrettyPrint());
	}

	private static final String ENUM_THREE_VALUES = TAIL_HEAD + "model M {\n\n\tenum E {\n\t\tA,\n\t\tB,\n\t\tX\n\t}\n\n}\n";

	/** Two last enum values removed, two added */
	@Test
	public void twoLastEnumValuesReplacedByTwo() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(ENUM_THREE_VALUES);
		FlexoEnum e = (FlexoEnum) unit.getVirtualModel().getAllRootFlexoConcepts().get(0);
		e.removeFromValues(e.getValues().get(2));
		e.removeFromValues(e.getValues().get(1));
		FlexoEnumValue c = unit.getFMLModelFactory().newFlexoEnumValue();
		c.setName("C");
		e.addToValues(c);
		FlexoEnumValue d = unit.getFMLModelFactory().newFlexoEnumValue();
		d.setName("D");
		e.addToValues(d);
		assertEquals(ENUM_THREE_VALUES.replace("\t\tB,\n\t\tX\n", "\t\tC,\n\t\tD\n"), unit.getFMLPrettyPrint());
	}

	/** The last value of a parsed enum removed, nothing added (row style, indented) */
	@Test
	public void lastEnumValueRemoved() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(ENUM_THREE_VALUES);
		FlexoEnum e = (FlexoEnum) unit.getVirtualModel().getAllRootFlexoConcepts().get(0);
		e.removeFromValues(e.getValues().get(2));
		assertEquals(ENUM_THREE_VALUES.replace("\t\tB,\n\t\tX\n", "\t\tB\n"), unit.getFMLPrettyPrint());
	}

	/** The last parameter of a parsed behaviour removed, nothing added */
	@Test
	public void lastParameterRemoved() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(BEHAVIOUR_THREE_PARAMS);
		FlexoBehaviour b = unit.getVirtualModel().getFlexoBehaviours().get(0);
		b.removeFromParameters(b.getParameters().get(2));
		assertEquals(BEHAVIOUR_THREE_PARAMS.replace("(String a, String y, String z)", "(String a, String y)"), unit.getFMLPrettyPrint());
	}

	/** A parameter moved to the front and the last one removed in the same update (P2PP-D-21): the separators stay between the items */
	@Test
	public void parameterMovedToFrontLastRemoved() throws Exception {
		FMLCompilationUnit unit = TestFMLReindent.parse(BEHAVIOUR_THREE_PARAMS);
		FlexoBehaviour b = unit.getVirtualModel().getFlexoBehaviours().get(0);
		b.moveParameterToIndex(b.getParameters().get(1), 0);
		b.removeFromParameters(b.getParameters().get(2));
		assertEquals(BEHAVIOUR_THREE_PARAMS.replace("(String a, String y, String z)", "(String y, String a)"), unit.getFMLPrettyPrint());
	}

	/**
	 * Two lists of rows in one node, the second one with a comment above its first item: removing the only item of the first list and the
	 * last item of the second in the same update (found by the review of P2PP-F-3: a zone that went up to the comment overlapped the end of
	 * the first list). Strict mode, set by the tests, makes an overlap throw.
	 */
	@Test
	public void useRemovedAndLastImportRemovedUnderAComment() throws Exception {
		String source = String.join("\n", "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;", "", "// the imports", "import java.lang.String;",
				"import org.openflexo.foundation.fml.VirtualModel;", "", "@URI(\"http://openflexo.org/test/ImportsAdded.fml\")",
				"public model ImportsAdded {", "}", "");
		FMLCompilationUnit unit = TestFMLReindent.parse(source);
		unit.removeFromUseDeclarations(unit.getUseDeclarations().get(0));
		unit.removeFromJavaImports(unit.getJavaImports().get(1));
		String fml = unit.getFMLPrettyPrint();
		assertTrue(fml, fml.contains("// the imports\nimport java.lang.String;\n\n@URI"));
		assertTrue(fml, !fml.contains("use ") && !fml.contains("VirtualModel;"));
	}
}
