package org.openflexo.foundation.fml.completion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.openflexo.foundation.fml.completion.CompletionTestSupport.labels;

import java.util.List;
import java.util.Set;

import org.junit.Test;

/** The annotations proposed after an at sign: those of the declaration that follows the caret (spec chapter 11) */
public class TestAnnotations {

	private static final Set<String> CONCEPT = Set.of("Author", "Description", "Inspector", "Renderer", "UI");
	private static final Set<String> BEHAVIOUR = Set.of("Description", "Enable", "UI", "Visible");

	private static Set<String> names(String text) {
		return Set.copyOf(labels(text));
	}

	@Test
	public void theAnnotationsOfTheModel() {
		assertEquals(Set.of("Author", "Description", "Inspector", "Renderer", "UI", "URI", "Version"), names("@|\nmodel A { }"));
		assertEquals(Set.of("Author", "Description", "Inspector", "Renderer", "UI", "URI", "Version"), names("@URI(\"x\")\n@|"));
	}

	@Test
	public void theyDependOnWhatFollows() {
		assertEquals(CONCEPT, names("model A {\n  @|\n  concept B { }\n}"));
		assertEquals(CONCEPT, names("model A {\n  @|\n  public abstract concept B extends C { }\n}"));
		assertEquals(CONCEPT, names("model A {\n  @|\n  enum Color { RED }\n}"));
		assertEquals(BEHAVIOUR, names("model A {\n  @|\n  public void f() { }\n}"));
		assertEquals(BEHAVIOUR, names("model A {\n  @|\n  create::init(String s) { }\n}"));
		assertEquals(BEHAVIOUR, names("model A {\n  @|\n  listen E from x { }\n}"));
		assertEquals(Set.of("Description"), names("model A {\n  @|\n  String name;\n}"));
		assertEquals(Set.of("Description"), names("model A {\n  @|\n  int count = 1;\n}"));
		assertEquals(Set.of("Description"), names("model A {\n  @|\n  public Item item with ConceptInstance();\n}"));
		// Annotations and comments in between are skipped, strings included
		assertEquals(CONCEPT, names("model A {\n  @|\n  @Description(\"a ( b ;\")\n  // a comment\n  /* and ( one */\n  concept B { }\n}"));
	}

	@Test
	public void beforeNothingEveryMemberAnnotation() {
		Set<String> all = names("model A {\n  @|\n}");
		assertTrue(all.toString(), all.containsAll(List.of("Description", "Renderer", "Visible", "Enable", "UI")));
		assertFalse(all.contains("URI"));
		assertFalse(all.contains("Version"));
	}

	@Test
	public void thePrefixFilters() {
		assertEquals(List.of("Description"), labels("model A { @Des| }"));
		assertEquals(List.of("UI", "URI"), labels("@U| model A { }"));
	}

	@Test
	public void theNestedAnnotationsOfUIAreTheWidgets() {
		Set<String> widgets = names("model A {\n  @UI(@|\n  public void f(String s) { }\n}");
		assertTrue(widgets.toString(), widgets.containsAll(List.of("TextField", "TextArea", "Checkbox", "IntegerWidget", "DropDown")));
		assertFalse(widgets.contains("Description"));
		assertTrue(names("model A { @UI(@TextField(value = \"a\"), @|").contains("TextArea"));
		// Not in a string, nor in another annotation
		assertTrue(labels("model A { @Description(\"mail@|\") String s; }").isEmpty());
		assertTrue(labels("model A { @Other(@|").isEmpty());
		assertTrue(labels("model A { @UI(x = | }").isEmpty());
	}

	@Test
	public void noAnnotationOnAStatementNorAnArgument() {
		assertTrue(labels("model A { f() { @| } }").isEmpty());
		assertTrue(labels("model A { public void f(@| }").isEmpty());
		assertTrue(labels("model A { enum C { @| } }").isEmpty());
	}

	private static FMLCompletion first(String text) {
		return CompletionTestSupport.ENGINE.complete(CompletionTestSupport.request(text)).items().get(0);
	}

	@Test
	public void theyAreInsertedWithTheirArgumentsUnlessTheyAreThereAlready() {
		FMLCompletion uri = first("@UR|\nmodel A { }");
		assertEquals(Kind.ANNOTATION, uri.kind());
		assertEquals("URI(\"uri\")", uri.insertion().plainText());
		assertEquals("@URI(\"…\")", uri.detail());
		assertEquals("URI", first("@UR|(\"x\")\nmodel A { }").insertion().plainText());
		assertEquals("Renderer(name)", first("model A { @Ren| concept B { } }").insertion().plainText());
		assertEquals("Checkbox(value = \"argument\", label = \"key\")", first("model A { @UI(@Check| ) }").insertion().plainText());
	}
}
