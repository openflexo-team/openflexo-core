package org.openflexo.foundation.fml.parser;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.openflexo.foundation.fml.parser.TestFMLReindent.parse;

import org.junit.BeforeClass;
import org.junit.Test;
import org.openflexo.foundation.fml.editionaction.FetchRequestCondition;
import org.openflexo.foundation.fml.DeletionScheme;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.controlgraph.FMLControlGraph;
import org.openflexo.foundation.fml.rt.editionaction.FinalizeMatching;

public class TestLeadingDot {

	@BeforeClass
	public static void initServiceManager() {
		TestFMLReindent.initServiceManager();
	}

	private static final String SOURCE = String.join("\n", //
			"@URI(\"http://openflexo.org/test/LeadingDotRoundTrip.fml\")", //
			"public model LeadingDotRoundTrip {", //
			"\tconcept Item {", //
			"\t\tString name;", //
			"\t}", //
			"\tpublic void search(String name) {", //
			"\t\tList<Item> found = select Item from this where (.name == name, !.name.equals(\"x\"));", //
			"\t}", //
			"}", "");

	@Test
	public void theLeadingDotIsKeptAsWritten() throws Exception {
		FMLCompilationUnit unit = parse(SOURCE);
		assertTrue(unit.getFMLPrettyPrint(), unit.getFMLPrettyPrint().contains("where (.name == name, !.name.equals(\"x\"))"));
		String normalized = unit.getNormalizedFML();
		System.out.println("LEADING DOT normalized:\n" + normalized);
		// the text written from the model must parse and keep its meaning
		assertTrue(parse(normalized).getNormalizedFML().equals(normalized));
	}

	@Test
	public void theTextOfAConditionMayBeginWithTheDot() throws Exception {
		FMLCompilationUnit unit = parse(SOURCE);
		FetchRequestCondition condition = unit.getFMLModelFactory().newInstance(FetchRequestCondition.class);
		String read = FMLExpressionParser.parse(".name == \"x\"", condition, unit.getTypingSpace(), unit.getFMLModelFactory()).toString();
		assertTrue(read, read.equals("selected.name == \"x\""));
	}

	/** Written back as typed, such a binding would make a unit which does not load any more */
	@Test(expected = ParseException.class)
	public void anotherBindingMayNotBeginWithTheDot() throws Exception {
		FMLCompilationUnit unit = parse(SOURCE);
		FMLExpressionParser.parse(".name", unit.getVirtualModel(), unit.getTypingSpace(), unit.getFMLModelFactory());
	}

	@Test
	public void theFormerNotationIsDetected() {
		assertTrue(uses("selected.a = b"));
		assertTrue(uses("x && (selected.a = b)"));
		assertFalse(uses("selected.a == b"));
		assertFalse(uses("selected.a != \"x = y\""));
		assertFalse(uses("selected.a >= 1"));
	}

	private static boolean uses(String text) {
		return FetchRequestCondition.AssignmentNotationInConditionIsDeprecated.usesAssignmentNotation(text);
	}

	@Test
	public void theDotIsRefusedInTheCriteriaOfAMatch() throws Exception {
		String match = "match Item from this where (name = name) unmatched: new Item();";
		parse(SOURCE.replace("List<Item> found", match + "\n\t\tList<Item> found"));
		assertRefused(match.replace("= name", "= .name"));
	}

	/** '=' is the former notation of '==' in a condition: it is kept as written, and '==' is written from the model (CORE-D-123) */
	@Test
	public void theDotIsAlsoAcceptedOnTheLeftOfAnAssignment() throws Exception {
		String normalized = parse(SOURCE.replace(".name == name", ".name = .name")).getNormalizedFML();
		assertTrue(normalized, normalized.contains("selected.name == selected.name"));
		assertTrue(parse(SOURCE.replace(".name == name", ".name = .name")).getFMLPrettyPrint().contains(".name = .name"));
	}

	@Test
	public void theDotIsRefusedOutsideAWhereClause() throws Exception {
		assertRefused("return (.name) == \"x\";");
		assertRefused("return this.check(.name);");
		assertRefused("List<Item> found = select Item from this where (.name == \"x\"); return (.name) == \"x\";");
	}

	private static void assertRefused(String body) {
		String source = SOURCE.replace("public void search", "public boolean f(Item selected) {" + body + "}\n\tpublic void search");
		try {
			parse(source);
		} catch (Exception e) {
			return;
		}
		fail("Accepted: " + body);
	}
}
