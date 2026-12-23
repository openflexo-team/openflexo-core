package org.openflexo.foundation.lsp;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import org.junit.BeforeClass;
import org.junit.Test;
import org.openflexo.foundation.fml.FMLKeywords;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** The colouring grammar given to VS Code and Eclipse (src/main/editor) knows the keywords of FML */
public class TestFMLGrammarOfEditors {

	private static Pattern keywords;

	@BeforeClass
	public static void readGrammar() throws Exception {
		String text = Files.readString(Path.of("src/main/editor/fml.tmLanguage.json"), StandardCharsets.UTF_8);
		JsonObject rules = JsonParser.parseString(text).getAsJsonObject().getAsJsonObject("repository");
		keywords = Pattern.compile(
				rules.getAsJsonObject("keywords").getAsJsonArray("patterns").get(0).getAsJsonObject().get("match").getAsString());
	}

	@Test
	public void allKeywordsAreColoured() {
		for (FMLKeywords keyword : FMLKeywords.values()) {
			assertTrue(keyword.getKeyword(), keywords.matcher(keyword.getKeyword()).matches());
		}
	}

	/** It was spelled instanceOf, which is not the token of the grammar of FML */
	@Test
	public void instanceofIsAKeyword() {
		assertTrue(FMLKeywords.isKeyword("instanceof"));
		assertFalse(FMLKeywords.isKeyword("instanceOf"));
	}
}
