package org.openflexo.foundation.lsp.navigation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/**
 * CORE-F-35, phase 3: the documentation comment of a declaration, read from the text
 */
public class TestDocumentationComments {

	private static String before(String text) {
		// The declaration is on the last line
		return DocumentationComments.before(text, text.lastIndexOf('\n') + 1);
	}

	@Test
	public void commentRightBefore() {
		assertEquals("An item,\ncounted", before("int x;\n/**\n * An item,\n * counted\n */\nconcept Item {"));
	}

	@Test
	public void annotationsBetweenCommentAndDeclaration() {
		assertEquals("A model", before("/** A model */\n@URI(\"http://a/b(c).fml\")\n@Description(\"a (b) )\")\n@Version(\"0.1\")\nmodel B {"));
	}

	@Test
	public void noDocumentation() {
		// A plain comment, a line comment, another declaration: no documentation, not the one of a declaration above
		assertNull(before("/** Doc of Item */\nconcept Item {\n}\n/* plain */\nconcept Box {"));
		assertNull(before("/** Doc of Item */\nconcept Item {\n}\n// line\nconcept Box {"));
		assertNull(before("/** Doc of Item */\nconcept Item {\n}\nconcept Box {"));
	}

	@Test
	public void emptyComments() {
		assertNull(before("/**/\nconcept Empty {"));
		assertNull(before("/** */\nconcept Empty {"));
		assertNull(before("/**\n *\n */\nconcept Empty {"));
	}

	@Test
	public void commentMarkersInStrings() {
		assertEquals("Doc", before("/** Doc */\n@Description(\"*/ and /** inside\")\nconcept X {"));
	}
}
