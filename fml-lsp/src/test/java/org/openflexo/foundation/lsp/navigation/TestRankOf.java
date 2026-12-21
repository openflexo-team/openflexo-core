package org.openflexo.foundation.lsp.navigation;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * CORE-F-35, phase 3: the rank of the occurrence of a word under the cursor, counted in the code only
 */
public class TestRankOf {

	@Test
	public void occurrencesBefore() {
		assertEquals(0, FMLReferences.rankOf("item.co", "count"));
		assertEquals(1, FMLReferences.rankOf("item.count + box.cou", "count"));
		assertEquals(1, FMLReferences.rankOf("item.count + box.", "count"));
	}

	@Test
	public void notInStringsOrComments() {
		assertEquals(0, FMLReferences.rankOf("\"count: \" + item.cou", "count"));
		assertEquals(0, FMLReferences.rankOf("\"a \\\" count\" + item.", "count"));
		assertEquals(0, FMLReferences.rankOf("/* count */ item.", "count"));
	}

	@Test
	public void wholeWordsOnly() {
		assertEquals(0, FMLReferences.rankOf("counter + item.", "count"));
	}
}
