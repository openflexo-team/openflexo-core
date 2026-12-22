package org.openflexo.foundation.fml.completion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.stream.Collectors;

import org.junit.Test;

/** A class of the Java platform that is not imported is proposed with the import it needs */
public class TestJavaImports {

	private static List<FMLCompletion> javaProposals(String textWithCaret) {
		return CompletionTestSupport.ENGINE.complete(CompletionTestSupport.request(textWithCaret)).items().stream()
				.filter(c -> !c.additionalEdits().isEmpty()).collect(Collectors.toList());
	}

	private static FMLCompletion proposal(String textWithCaret, String qualified) {
		return javaProposals(textWithCaret).stream().filter(c -> c.detail().equals(qualified)).findFirst().orElse(null);
	}

	/** The text once the proposal is chosen: the word at the caret replaced, then the import added */
	private static String choose(String textWithCaret, String qualified) {
		FMLCompletion chosen = proposal(textWithCaret, qualified);
		assertNotNull(qualified, chosen);
		String text = textWithCaret.replace("|", "");
		TextRange word = chosen.insertion().replace();
		String result = text.substring(0, word.start()) + chosen.insertion().plainText() + text.substring(word.end());
		TextEdit edit = chosen.additionalEdits().get(0);
		return result.substring(0, edit.range().start()) + edit.newText() + result.substring(edit.range().end());
	}

	@Test
	public void theImportIsAddedAfterTheLastImport() {
		String text = "use a.B as X;\nimport java.util.List;\n\nmodel A {\n  public void f() {\n    x = new ArrayLi|\n  }\n}\n";
		assertEquals("use a.B as X;\nimport java.util.List;\nimport java.util.ArrayList;\n\nmodel A {\n  public void f() {\n    x = new ArrayList\n  }\n}\n",
				choose(text, "java.util.ArrayList"));
	}

	@Test
	public void theImportIsPlacedByTheOrderOfTheHeader() {
		assertTrue(choose("use a.B as X;\n\nmodel A { f() { x = new ArrayLi| } }", "java.util.ArrayList")
				.startsWith("use a.B as X;\nimport java.util.ArrayList;\n\nmodel A"));
		assertTrue(choose("namespace \"http://x/;y\" as N;\n\nmodel A { f() { x = new ArrayLi| } }", "java.util.ArrayList")
				.startsWith("namespace \"http://x/;y\" as N;\nimport java.util.ArrayList;\n"));
		// Before the first declaration, the comments left above
		assertTrue(choose("// header ; import x;\n/* a use; */\n@URI(\"u\")\nmodel A { f() { x = new ArrayLi| } }", "java.util.ArrayList")
				.startsWith("// header ; import x;\n/* a use; */\nimport java.util.ArrayList;\n\n@URI(\"u\")\nmodel A"));
		// The documentation comment of the model stays with it
		assertTrue(choose("// header\n/** The shop */\n@URI(\"u\")\nmodel A { f() { x = new ArrayLi| } }", "java.util.ArrayList")
				.startsWith("// header\nimport java.util.ArrayList;\n\n/** The shop */\n@URI(\"u\")\nmodel A"));
		// The typedefs come after the imports
		assertTrue(choose("use a.B as X;\ntypedef String as L;\nmodel A { f() { x = new ArrayLi| } }", "java.util.ArrayList")
				.startsWith("use a.B as X;\nimport java.util.ArrayList;\ntypedef"));
	}

	@Test
	public void theyAreProposedWithTheirPackageWhereATypeOrAStaticCallIsWritten() {
		FMLCompletion date = proposal("model A { public void sub(LocalDat| }", "java.time.LocalDate");
		assertEquals(Kind.TYPE, date.kind());
		assertEquals("LocalDate", date.label());
		assertNotNull(proposal("model A { f() { x = Collectio| } }", "java.util.Collections"));
		assertNotNull(proposal("model A { LinkedHashMa| }", "java.util.LinkedHashMap"));
	}

	@Test
	public void onlyOnceAClassNameIsTypedAndOnlyWhatIsNotImported() {
		assertTrue(javaProposals("model A { f() { x = new | } }").isEmpty());
		assertTrue(javaProposals("model A { f() { x = new A| } }").isEmpty());
		assertTrue(javaProposals("model A { f() { x = new arr| } }").isEmpty());
		assertTrue(javaProposals("model A { f() { x = a.ArrayLi| } }").isEmpty());
		assertTrue(javaProposals("import java.util.ArrayList;\nmodel A { f() { x = new ArrayLi| } }").stream()
				.noneMatch(c -> c.label().equals("ArrayList")));
		assertTrue(javaProposals("import java.util.ArrayList as ArrayLi2;\nmodel A { f() { x = new ArrayLi| } }").stream()
				.noneMatch(c -> c.label().equals("ArrayList")));
		// Every unit knows String
		assertTrue(javaProposals("model A { f() { x = new Stri| } }").stream().noneMatch(c -> c.label().equals("String")));
		// Only public classes
		assertFalse(javaProposals("model A { f() { x = new AbstractStr| } }").stream().anyMatch(c -> c.label().equals("AbstractStringBuilder")));
	}

	@Test
	public void theyComeAfterWhatTheLanguageKnows() {
		List<String> labels = CompletionTestSupport.labels("model A { f() { x = new Con| } }");
		// ConceptInstance is a type of the language: before any class of the platform
		assertTrue(labels.toString(), labels.indexOf("ConceptInstance") >= 0);
		assertTrue(labels.toString(), labels.indexOf("ConceptInstance") < labels.indexOf("ConcurrentHashMap"));
	}
}
