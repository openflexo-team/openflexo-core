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

/** The headers of listeners and behaviours, the arguments of a creation, and the names of the expected type */
public class TestHeadersAndExpectedTypes extends OpenflexoTestCase {

	private static final String FIXTURE_URI = "http://openflexo.org/test/TestResourceCenter/TestDerivedInspector.fml";

	private static final String SHOP = "import java.util.List;\n\nmodel Shop {\n  concept Item {\n    create(String name, int size) {\n    }\n"
			+ "    create::named(String label) {\n    }\n  }\n  event Sold {\n  }\n  Item first;\n  List<Item> items;\n  List<String> words;\n"
			+ "  String title;\n  int count;\n  public void run() {\n    int i = 0;\n  }\n}\n";

	private static CompilationUnitResource resource;
	private static final FMLCompletionEngine ENGINE = FMLCompletionEngine.withRegisteredContributors();

	@BeforeClass
	public static void setUp() throws Exception {
		instanciateTestServiceManager();
		resource = serviceManager.getVirtualModelLibrary().getCompilationUnitResource(FIXTURE_URI);
		assertNotNull(resource);
	}

	private static CompletionRequest request(String typed) throws Exception {
		FMLCompilationUnit unit = new FMLCompilationUnitParser().parse(SHOP, resource.getCompilationUnit().getFMLModelFactory(), m -> null, true);
		unit.setResource(resource);
		int caret = typed.indexOf('|');
		return new CompletionRequest(unit, typed.replace("|", ""), caret, Trigger.INVOKED, CancellationToken.NONE);
	}

	private static CompletionRequest statement(String statement) throws Exception {
		return request(SHOP.replace("    int i = 0;\n", "    int i = 0;\n    " + statement + "\n"));
	}

	private static CompletionRequest member(String member) throws Exception {
		return request(SHOP.replace("  Item first;\n", "  Item first;\n  " + member + "\n"));
	}

	private static List<String> labels(CompletionRequest request) {
		return ENGINE.complete(request).items().stream().map(FMLCompletion::label).collect(Collectors.toList());
	}

	@Test
	public void theHeaderOfAListener() throws Exception {
		assertEquals(List.of("Sold"), labels(member("listen |")));
		assertEquals(List.of("from"), labels(member("listen Sold |")));
		List<String> source = labels(member("listen Sold from |"));
		assertTrue(source.toString(), source.contains("this"));
	}

	@Test
	public void afterTheParametersOfABehaviour() throws Exception {
		assertEquals(List.of("throws", "with"), labels(member("public void g(int a) |")));
		assertEquals(List.of("throws"), labels(member("create(int a) |")));
		assertTrue(labels(member("public void g() throws FMLError |")).isEmpty());
	}

	@Test
	public void theArgumentsOfACreation() throws Exception {
		SignatureHelp help = ENGINE.signatureHelp(statement("first = new Item(|"));
		assertNotNull(help);
		assertTrue(help.signatures().toString(),
				help.signatures().stream().anyMatch(s -> s.label().equals("Item(String name, int size)")));
		assertEquals(1, ENGINE.signatureHelp(statement("first = new Item(title, |")).activeParameter());
		SignatureHelp named = ENGINE.signatureHelp(statement("first = new Item::named(|"));
		assertEquals("Item::named(String label)", named.signatures().get(0).label());
		assertEquals(1, named.signatures().size());
		// The names that fit the parameter come first
		List<String> labels = labels(statement("first = new Item(title, |"));
		assertTrue(labels.toString(), labels.indexOf("count") < labels.indexOf("title"));
	}

	@Test
	public void theNamesOfTheExpectedTypeComeFirst() throws Exception {
		for (String statement : new String[] { "title = |", "String s = |", "this.title = |" }) {
			List<String> labels = labels(statement(statement));
			assertEquals(statement + " " + labels, "title", labels.get(0));
		}
		assertEquals("first", labels(statement("Item other = |")).get(0));
		List<String> numbers = labels(statement("count = |"));
		assertTrue(numbers.toString(), numbers.indexOf("count") < numbers.indexOf("title"));
		assertEquals("title", labels(member("public String g() {\n    return |")).get(0));
		assertEquals("items", labels(statement("for (Item it : |")).get(0));
		assertEquals("words", labels(statement("for (String w : |")).get(0));
		assertEquals("title", labels(member("String other = |")).get(0));
	}
}
