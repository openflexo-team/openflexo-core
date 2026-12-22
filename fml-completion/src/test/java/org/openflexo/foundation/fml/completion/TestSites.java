package org.openflexo.foundation.fml.completion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.openflexo.foundation.fml.completion.CompletionTestSupport.context;

import org.junit.Test;

/** The site of the caret, read from the text alone */
public class TestSites {

	private static void assertSite(Site expected, String text) {
		assertEquals(text, expected, context(text).site());
	}

	@Test
	public void topLevel() {
		assertSite(Site.UNIT_TOP_LEVEL, "|");
		assertSite(Site.UNIT_TOP_LEVEL, "use a.B as X;\n|");
		assertSite(Site.UNIT_TOP_LEVEL, "public |");
		assertSite(Site.UNIT_TOP_LEVEL, "@URI(\"x\") |");
		assertSite(Site.IMPORT, "import |");
		assertSite(Site.IMPORT, "import java.util.|");
		assertSite(Site.USE_DECLARATION, "use |");
		assertSite(Site.NONE, "import [|");
		assertSite(Site.NONE, "model A { }\n|");
	}

	@Test
	public void inheritanceClause() {
		assertSite(Site.INHERITANCE_CLAUSE, "model A |");
		assertSite(Site.INHERITANCE_CLAUSE, "public abstract model A |");
		assertSite(Site.NONE, "model |");
		assertSite(Site.REFERENCE_TYPE, "model A extends |");
	}

	@Test
	public void declarationBody() {
		assertSite(Site.DECLARATION_BODY, "model A { | }");
		assertSite(Site.DECLARATION_BODY, "model A { String x; public | }");
		assertSite(Site.DECLARATION_BODY, "model A { concept B { |");
		assertSite(Site.DECLARATION_BODY, "model A { concept B { } | }");
		assertSite(Site.DECLARATION_BODY, "model A { @Foo(a = \"b\") | }");
	}

	@Test
	public void statements() {
		assertSite(Site.STATEMENT, "model A { foo() { | } }");
		assertSite(Site.STATEMENT, "model A { foo() { x = 1; | } }");
		assertSite(Site.STATEMENT, "model A { foo() { if (a) { } | } }");
		assertSite(Site.STATEMENT, "model A { foo() { if (a) | } }");
		assertSite(Site.STATEMENT, "model A { foo() { if (a) b(); else | } }");
		assertSite(Site.EXPRESSION, "model A { foo() { x = | } }");
		assertSite(Site.EXPRESSION, "model A { foo() { bar(| } }");
		assertSite(Site.EXPRESSION, "model A { foo() { return | } }");
	}

	@Test
	public void bindingMember() {
		assertSite(Site.BINDING_MEMBER, "model A { foo() { x = a.| } }");
		assertSite(Site.BINDING_MEMBER, "model A { foo() { this.| } }");
		assertSite(Site.BINDING_MEMBER, "model A { foo() { a.b.c| } }".replace("c|", "|"));
		assertSite(Site.BINDING_MEMBER, "model A { foo() { x = a.b(1).fo| } }");
	}

	@Test
	public void aDotAfterSomethingThatIsNotAPathProposesNothing() {
		assertSite(Site.NONE, "model A { foo() { x = \"a\".| } }");
		assertSite(Site.NONE, "model A { foo() { x = a .| } }");
		assertSite(Site.NONE, "model A { foo() { .| } }");
		assertTrue(CompletionTestSupport.labels("model A { foo() { x = \"a\".| } }").isEmpty());
	}

	@Test
	public void lineBreaksAreOfAnyKind() {
		assertSite(Site.BINDING_MEMBER, "model A {\r  void f() {\r    // c\r    x.|");
		assertSite(Site.BINDING_MEMBER, "model A {\r\n  void f() {\r\n    // c\r\n    x.|");
		assertSite(Site.STATEMENT, "model A {\r  void f() {\r    x = \"a\";\r    |");
	}

	@Test
	public void annotationName() {
		assertSite(Site.ANNOTATION_NAME, "model A { @| }");
		assertSite(Site.ANNOTATION_NAME, "@UR|");
	}

	@Test
	public void noSiteInCommentsStringsAndAnnotationArguments() {
		assertSite(Site.COMMENT, "model A { // a comment |\n }");
		assertSite(Site.COMMENT, "model A { /* a comment | */ }");
		assertSite(Site.DOCUMENTATION_COMMENT, "model A { /** a comment | */ }");
		assertSite(Site.NONE, "model A { foo() { x = \"a str| } }");
		assertSite(Site.NONE, "model A { @Foo(a = | ) }");
		// After the comment is closed
		assertSite(Site.DECLARATION_BODY, "model A { /* c */ // c\n | }");
	}

	@Test
	public void braceInStringDoesNotOpenABlock() {
		assertSite(Site.DECLARATION_BODY, "model A { @Foo(\"{\") | }");
		assertSite(Site.STATEMENT, "model A { foo() { x = \"}\"; | } }");
	}

	@Test
	public void prefixQualifierAndRange() {
		CompletionContext c = context("model A { foo() { x = a.b(1).fo| } }");
		assertEquals("fo", c.prefix());
		assertEquals("a.b(1)", c.qualifier());
		assertEquals(2, c.replaceRange().length());
		// The range covers the whole word around the caret
		c = CompletionTestSupport.context("model A { foo() { re|turn } }");
		assertEquals("re", c.prefix());
		assertEquals(6, c.replaceRange().length());
	}
}
