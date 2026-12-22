package org.openflexo.foundation.fml.completion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;
import org.openflexo.foundation.fml.FMLKeywords;
import org.openflexo.foundation.fml.completion.contributors.KeywordContributor;

public class TestKeywordContributor {

	/** Only the keywords: the other contributors have their own tests */
	private static final FMLCompletionEngine ENGINE = new FMLCompletionEngine(List.of(new KeywordContributor()));

	private static List<String> labels(String textWithCaret) {
		return ENGINE.complete(CompletionTestSupport.request(textWithCaret)).items().stream().map(FMLCompletion::label)
				.collect(java.util.stream.Collectors.toList());
	}

	@Test
	public void headerGroupsKeepTheirOrder() {
		List<String> start = labels("|");
		assertTrue(start.containsAll(List.of("namespace", "use", "import", "typedef", "model", "public", "protected", "private", "abstract")));
		List<String> afterUse = labels("use a.B as X;\n|");
		assertFalse(afterUse.contains("namespace"));
		assertTrue(afterUse.containsAll(List.of("use", "import", "typedef", "model")));
		List<String> afterImport = labels("use a.B as X;\nimport c.D;\n|");
		assertFalse(afterImport.contains("use"));
		assertTrue(afterImport.contains("import"));
		assertFalse(labels("typedef T as U;\n|").contains("import"));
	}

	@Test
	public void modifiersAreNotRepeated() {
		List<String> afterPublic = labels("public |");
		assertFalse(afterPublic.contains("public"));
		assertFalse(afterPublic.contains("private"));
		assertTrue(afterPublic.containsAll(List.of("abstract", "model")));
		assertFalse(afterPublic.contains("use"));
		List<String> afterAbstract = labels("public abstract |");
		assertEquals(List.of("model"), afterAbstract);
	}

	@Test
	public void asAfterAName() {
		assertEquals(List.of("as"), labels("use org.foo.Bar |"));
		assertEquals(List.of("as"), labels("import java.util.List |"));
		assertTrue(labels("use |").isEmpty());
		assertTrue(labels("use org.foo.|").isEmpty());
		assertTrue(labels("use org.foo.Bar as |").isEmpty());
	}

	@Test
	public void extendsAfterTheNameOfAModel() {
		assertEquals(List.of("extends"), labels("public model A |"));
		assertEquals(List.of("extends"), labels("model A { concept B |"));
	}

	@Test
	public void members() {
		List<String> members = labels("model A { | }");
		assertTrue(members.containsAll(List.of("concept", "model", "enum", "event", "exception", "create", "delete", "listen", "assert",
				"public", "abstract")));
		assertFalse(members.contains("if"));
		assertFalse(members.contains("select"));
		assertEquals(List.of("concept", "model"), labels("model A { abstract | }"));
	}

	@Test
	public void statements() {
		List<String> st = labels("model A { foo() { | } }");
		assertTrue(st.containsAll(List.of("if", "while", "do", "for", "return", "throw", "try", "select", "log", "new")));
		assertFalse(st.contains("else"));
		assertFalse(st.contains("concept"));
	}

	@Test
	public void elseCatchFinallyFollowTheirOpener() {
		assertTrue(labels("model A { foo() { if (a) { b(); } | } }").contains("else"));
		assertTrue(labels("model A { foo() { if (a) b(); | } }").contains("else"));
		assertFalse(labels("model A { foo() { x = 1; | } }").contains("else"));
		List<String> afterTry = labels("model A { foo() { try { x(); } | } }");
		assertTrue(afterTry.containsAll(List.of("catch", "finally")));
		assertTrue(labels("model A { foo() { try { x(); } catch (E e) { } | } }").contains("finally"));
	}

	@Test
	public void actionsOnlyWhereTheGrammarAcceptsThem() {
		assertTrue(labels("model A { foo() { x = | } }").contains("select"));
		assertTrue(labels("model A { foo() { return | } }").contains("select"));
		assertTrue(labels("model A { foo() { for (T t : | } }").contains("select"));
		// An action is not an operand
		assertFalse(labels("model A { foo() { x = 1 + | } }").contains("select"));
		assertFalse(labels("model A { foo() { bar(| } }").contains("select"));
		assertFalse(labels("model A { foo() { x == | } }").contains("select"));
		assertTrue(labels("model A { foo() { x = | } }").contains("new"));
		assertEquals(List.of("unique"), labels("model A { foo() { x = select | } }"));
		assertFalse(labels("model A { foo() { x = select | } }").contains("new"));
	}

	@Test
	public void nothingAfterADot() {
		assertTrue(labels("model A { foo() { x = a.| } }").isEmpty());
	}

	@Test
	public void everyProposedKeywordIsAKeywordOfTheLanguage() {
		for (String text : new String[] { "|", "public |", "model A { | }", "model A { foo() { | } }", "model A { foo() { x = | } }",
				"model A { foo() { if (a) b(); | } }", "model A { foo() { try { } | } }", "model A |", "use a.B |" }) {
			for (String label : labels(text)) {
				// true, false and null are literals, which the grammar does not list with the keywords
				assertTrue(label + " is not a keyword of FMLKeywords (" + text + ")",
						FMLKeywords.isKeyword(label) || List.of("true", "false", "null").contains(label));
			}
		}
	}
}
