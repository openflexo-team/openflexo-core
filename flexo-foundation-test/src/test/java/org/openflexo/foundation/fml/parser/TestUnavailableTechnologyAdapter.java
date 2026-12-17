package org.openflexo.foundation.fml.parser;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.BeforeClass;
import org.junit.Test;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.FlexoBehaviour;
import org.openflexo.foundation.fml.UnresolvedBehaviour;
import org.openflexo.foundation.fml.UnresolvedRole;
import org.openflexo.foundation.fml.FlexoProperty;
import org.openflexo.foundation.fml.FMLModelFactory;
import org.openflexo.foundation.fml.SemanticAnalysisIssue;
import org.openflexo.foundation.fml.SemanticAnalysisWarning;
import org.openflexo.foundation.test.parser.FMLParserTestCase;
import org.openflexo.pamela.exceptions.ModelDefinitionException;

/**
 * CORE-D-106: a unit whose {@code use} names a model slot class absent from the classpath (its technology adapter is not installed) is
 * parsed: the missing class is a warning on the {@code use}, each role of that technology an issue at its place, and the rest of the unit
 * is there. It used to fail with a NullPointerException, so that the unit was not loaded at all.
 *
 * The JSON and CSV technology adapters are not on the classpath of this module.
 */
public class TestUnavailableTechnologyAdapter extends FMLParserTestCase {

	@BeforeClass
	public static void setUpClass() {
		instanciateTestServiceManager();
	}

	private static FMLCompilationUnit parse(String fml) throws ParseException, ModelDefinitionException, IOException {
		FMLCompilationUnitParser parser = new FMLCompilationUnitParser();
		return parser.parse(fml, new FMLModelFactory(null, serviceManager), (modelSlotClasses) -> null, true);
	}

	/**
	 * The role is kept as an {@link UnresolvedRole}, and printed back as written by both prints; the normalized print parses again into the
	 * same text
	 */
	private static void checkParsed(FMLCompilationUnit unit, String missingModelSlotClass, String taId, String kind, String writtenLine)
			throws Exception {
		assertNotNull(unit.getVirtualModel());
		// The rest of the unit is there
		assertNotNull("the property declared after the role is lost", unit.getVirtualModel().getDeclaredProperty("name"));

		List<String> warnings = unit.getPrettyPrintDelegate().getSemanticAnalysisWarnings().stream().map(SemanticAnalysisWarning::getMessage)
				.collect(Collectors.toList());
		assertTrue(warnings.toString(), warnings.stream().anyMatch(w -> w.contains(missingModelSlotClass)));
		// No semantic issue: the unresolved role is reported by validation
		assertTrue(unit.getPrettyPrintDelegate().getSemanticAnalysisIssues().toString(),
				unit.getPrettyPrintDelegate().getSemanticAnalysisIssues().isEmpty());

		FlexoProperty<?> role = unit.getVirtualModel().getDeclaredProperty(ROLE_NAME);
		assertNotNull("the role is lost", role);
		assertTrue(role.getClass().getName(), role instanceof UnresolvedRole);
		assertEquals(taId, ((UnresolvedRole) role).getTAId());
		assertEquals(kind, ((UnresolvedRole) role).getRoleKind());
		assertEquals("()", ((UnresolvedRole) role).getParametersText());

		String printed = unit.getPrettyPrintDelegate().getRepresentation(unit.getPrettyPrintDelegate().makePrettyPrintContext());
		assertTrue(printed, printed.contains(writtenLine));
		String normalized = unit.getPrettyPrintDelegate()
				.getNormalizedRepresentation(unit.getPrettyPrintDelegate().makePrettyPrintContext());
		assertTrue(normalized, normalized.contains(writtenLine));
		checkRoundTrip(normalized);
	}

	/** The normalized print parses again, and is printed the same */
	private static void checkRoundTrip(String normalized) throws Exception {
		FMLCompilationUnit reparsed = parse(normalized);
		assertEquals(normalized, reparsed.getPrettyPrintDelegate()
				.getNormalizedRepresentation(reparsed.getPrettyPrintDelegate().makePrettyPrintContext()));
	}

	private static final String ROLE_NAME = "data";

	@Test
	public void roleInItsShortForm() throws Exception {
		FMLCompilationUnit unit = parse("use org.openflexo.ta.json.JSONModelSlot as JSON;\n" //
				+ "@URI(\"http://openflexo.org/test/CORE-D-106/Short.fml\")\n" //
				+ "model Short {\n" //
				+ "  JSONDocument data with JSONModelSlot();\n" //
				+ "  String name;\n" //
				+ "}\n");
		checkParsed(unit, "org.openflexo.ta.json.JSONModelSlot", null, "JSONModelSlot", "JSONDocument data with JSONModelSlot();");
	}

	@Test
	public void roleInItsQualifiedForm() throws Exception {
		FMLCompilationUnit unit = parse("use org.openflexo.ta.csv.CSVModelSlot as CSV;\n" //
				+ "@URI(\"http://openflexo.org/test/CORE-D-106/Qualified.fml\")\n" //
				+ "model Qualified {\n" //
				+ "  CSVDocument data with CSV::CSVModelSlot();\n" //
				+ "  String name;\n" //
				+ "}\n");
		checkParsed(unit, "org.openflexo.ta.csv.CSVModelSlot", "CSV", "CSVModelSlot", "CSVDocument data with CSV::CSVModelSlot();");
	}

	private static final String JSON_USE = "use org.openflexo.ta.json.JSONModelSlot as JSON;\n";

	private static FMLCompilationUnit unitWith(String declaration) throws Exception {
		return parse(JSON_USE + "@URI(\"http://openflexo.org/test/CORE-D-106/Other.fml\")\nmodel Other {\n" + declaration
				+ "\n  String name;\n}\n");
	}

	private static void checkLoaded(FMLCompilationUnit unit) {
		assertNotNull(unit.getVirtualModel());
		assertNotNull("the property declared after is lost", unit.getVirtualModel().getDeclaredProperty("name"));
		List<String> warnings = unit.getPrettyPrintDelegate().getSemanticAnalysisWarnings().stream().map(SemanticAnalysisWarning::getMessage)
				.collect(Collectors.toList());
		assertTrue(warnings.toString(), warnings.stream().anyMatch(w -> w.contains("org.openflexo.ta.json.JSONModelSlot")));
	}

	/**
	 * The behaviour is kept as an {@link UnresolvedBehaviour}, and printed back as written, by the print that keeps the parsed text and by
	 * the normalized print alike
	 */
	private static void checkUnresolvedBehaviour(FMLCompilationUnit unit, String taId, String kind, String parameters, String writtenClause)
			throws Exception {
		checkLoaded(unit);
		FlexoBehaviour foo = unit.getVirtualModel().getDeclaredFlexoBehaviours().stream().filter(b -> "foo".equals(b.getName())).findFirst()
				.orElse(null);
		assertNotNull("the behaviour is lost", foo);
		assertTrue(foo.getClass().getName(), foo instanceof UnresolvedBehaviour);
		assertEquals(taId, ((UnresolvedBehaviour) foo).getTAId());
		assertEquals(kind, ((UnresolvedBehaviour) foo).getBehaviourKind());
		assertEquals(parameters, ((UnresolvedBehaviour) foo).getParametersText());
		// Its body is there, and the call to a property of the unit resolves
		assertNotNull(foo.getControlGraph());

		String printed = unit.getPrettyPrintDelegate().getRepresentation(unit.getPrettyPrintDelegate().makePrettyPrintContext());
		assertTrue(printed, printed.contains(writtenClause));
		String normalized = unit.getPrettyPrintDelegate()
				.getNormalizedRepresentation(unit.getPrettyPrintDelegate().makePrettyPrintContext());
		assertTrue(normalized, normalized.contains(writtenClause));
		checkRoundTrip(normalized);
	}

	@Test
	public void behaviourInItsShortForm() throws Exception {
		checkUnresolvedBehaviour(unitWith("  void foo() with JSONBehaviour() {\n    name = \"x\";\n  }"), null, "JSONBehaviour", "()",
				"with JSONBehaviour()");
	}

	@Test
	public void behaviourInItsQualifiedForm() throws Exception {
		checkUnresolvedBehaviour(unitWith("  void foo() with JSON::JSONBehaviour(key=\"nodes\") {\n    name = \"x\";\n  }"), "JSON",
				"JSONBehaviour", "(key=\"nodes\")", "with JSON::JSONBehaviour(key=\"nodes\")");
	}

	@Test
	public void technologySpecificType() throws Exception {
		checkLoaded(unitWith("  JSONObject() obj;"));
	}

	@Test
	public void anAbsentUseBeforeAPresentOne() throws Exception {
		// The use of FML-RT, present, comes after the absent one: its role must still resolve
		FMLCompilationUnit unit = parse(JSON_USE + "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n"
				+ "@URI(\"http://openflexo.org/test/CORE-D-106/Mixed.fml\")\nmodel Mixed {\n"
				+ "  FMLRTVirtualModelInstance other with FMLRTModelSlot();\n  String name;\n}\n");
		checkLoaded(unit);
		assertNotNull("the role of the present technology is lost", unit.getVirtualModel().getDeclaredProperty("other"));
	}
}
