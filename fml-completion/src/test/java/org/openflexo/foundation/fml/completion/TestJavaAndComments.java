package org.openflexo.foundation.fml.completion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.openflexo.foundation.fml.completion.CompletionTestSupport.labels;

import java.util.List;

import org.junit.Test;

/** The packages of an import, and what a comment proposes */
public class TestJavaAndComments {

	@Test
	public void theRootPackagesAfterImport() {
		List<String> labels = labels("import |\nmodel A { }");
		assertTrue(labels.toString(), labels.contains("java"));
		assertTrue(labels("import jav|\nmodel A { }").contains("java"));
	}

	@Test
	public void thePackagesAndClassesUnderAPackage() {
		List<String> util = labels("import java.util.|\nmodel A { }");
		assertTrue(util.toString(), util.containsAll(List.of("ArrayList", "List", "concurrent", "function")));
		assertFalse(util.contains("java"));
		assertTrue(labels("import java.|").contains("time"));
		FMLCompletion list = CompletionTestSupport.ENGINE.complete(CompletionTestSupport.request("import java.util.ArrayLi|")).items().get(0);
		assertEquals("ArrayList;", list.insertion().plainText());
		assertEquals("java.util.ArrayList", list.detail());
	}

	@Test
	public void theMarksOfAComment() {
		assertEquals(List.of("FIXME:", "TODO:"), labels("model A { // | }"));
		assertEquals(List.of("TODO:"), labels("model A {\n  /* TO| */\n}"));
		assertTrue(labels("model A {\n  // to|\n}").isEmpty());
		assertTrue(labels("model A {\n  // a sentence is wri|\n}").isEmpty());
		assertTrue(labels("model A { String s = \"// |\"; }").isEmpty());
	}

	@Test
	public void theTagsOfADocumentationComment() {
		assertTrue(labels("/** @| */ model A { }").containsAll(List.of("@author", "@param", "@return")));
		assertEquals(List.of("@return"), labels("/** @ret| */ model A { }"));
		assertTrue(labels("/** @| */ model A { }").containsAll(List.of("@version", "@todo")));
		// In braces, inside a sentence: the inline tags only, closed
		assertEquals(List.of("@code", "@link"), labels("/** See {@| */ model A { }"));
		assertEquals("link }", CompletionTestSupport.ENGINE.complete(CompletionTestSupport.request("/** {@lin| */ model A { }")).items().get(0)
				.insertion().plainText());
		assertEquals("link ", CompletionTestSupport.ENGINE.complete(CompletionTestSupport.request("/** {@lin|} */ model A { }")).items().get(0)
				.insertion().plainText());
		assertEquals(List.of("TODO:"), labels("/** TO| */ model A { }"));
		assertTrue(labels("/* @| */ model A { }").stream().noneMatch(l -> l.startsWith("@")));
	}
}
