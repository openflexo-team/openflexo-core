package org.openflexo.foundation.fml.completion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.stream.Collectors;

import org.junit.BeforeClass;
import org.junit.Test;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.parser.FMLCompilationUnitParser;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.test.OpenflexoTestCase;

/** The models of the resource centers, proposed after {@code import} and, with their import, where a type is written */
public class TestModelImports extends OpenflexoTestCase {

	private static final String FIXTURE_URI = "http://openflexo.org/test/TestResourceCenter/TestDerivedInspector.fml";
	private static final String PEOPLE = "http://openflexo.org/test/TestResourceCenter/People.fml";
	private static final String MODEL = "model Shop {\n}\n";

	private static CompilationUnitResource resource;
	private static final FMLCompletionEngine ENGINE = FMLCompletionEngine.withRegisteredContributors();

	@BeforeClass
	public static void setUp() throws Exception {
		instanciateTestServiceManager();
		resource = serviceManager.getVirtualModelLibrary().getCompilationUnitResource(FIXTURE_URI);
		assertNotNull(resource);
		assertNotNull(serviceManager.getVirtualModelLibrary().getCompilationUnitResource(PEOPLE));
	}

	private static List<FMLCompletion> models(String typedWithCaret) throws Exception {
		FMLCompilationUnit unit = new FMLCompilationUnitParser().parse(MODEL, resource.getCompilationUnit().getFMLModelFactory(), m -> null, true);
		unit.setResource(resource);
		int caret = typedWithCaret.indexOf('|');
		return ENGINE
				.complete(new CompletionRequest(unit, typedWithCaret.replace("|", ""), caret, Trigger.INVOKED, CancellationToken.NONE))
				.items().stream().filter(c -> PEOPLE.equals(c.detail())).collect(Collectors.toList());
	}

	@Test
	public void afterImportTheWholeDeclaration() throws Exception {
		FMLCompletion people = models("import Peo|\n" + MODEL).get(0);
		assertEquals("People", people.label());
		assertEquals(Kind.MODEL, people.kind());
		assertEquals("[\"" + PEOPLE + "\"];", people.insertion().plainText());
		assertTrue(people.additionalEdits().isEmpty());
		assertEquals(1, models("import |\n" + MODEL).size());
	}

	@Test
	public void theNameOfAModelComesWithItsImport() throws Exception {
		FMLCompletion people = models("model Shop extends Peo|").get(0);
		assertEquals("People", people.insertion().plainText());
		assertEquals("import [\"" + PEOPLE + "\"];\n\n", people.additionalEdits().get(0).newText());
		assertEquals(1, models("model Shop {\n  public void f() {\n    x = new Peo|\n  }\n}\n").size());
		// After the imports that are there
		assertEquals("\nimport [\"" + PEOPLE + "\"];",
				models("import java.util.List;\nmodel Shop extends Peo|").get(0).additionalEdits().get(0).newText());
	}

	@Test
	public void onlyWhatIsNotImportedAndOnceANameIsTyped() throws Exception {
		assertTrue(models("import [\"" + PEOPLE + "\"];\nmodel Shop extends Peo|").isEmpty());
		assertTrue(models("import [\"" + PEOPLE + "\"];\nimport Peo|\n" + MODEL).isEmpty());
		assertTrue(models("model Shop extends P|").isEmpty());
		assertTrue(models("model Shop extends peo|").isEmpty());
		assertTrue(models("model Shop {\n  public void f() {\n    x = a.Peo|\n  }\n}\n").isEmpty());
	}
}
