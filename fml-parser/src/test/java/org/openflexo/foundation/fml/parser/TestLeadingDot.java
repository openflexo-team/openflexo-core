package org.openflexo.foundation.fml.parser;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.openflexo.foundation.fml.parser.TestFMLReindent.parse;

import org.junit.BeforeClass;
import org.junit.Test;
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
}
