package org.openflexo.foundation.fml.completion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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

/** What may be written at particular places: literals, initial values, restricted types, get/set, and where nothing may */
public class TestPlaces extends OpenflexoTestCase {

	private static final String FIXTURE_URI = "http://openflexo.org/test/TestResourceCenter/TestDerivedInspector.fml";

	private static final String SHOP = "model Shop {\n  concept Item {\n    String name;\n  }\n  event Sold {\n  }\n  exception Empty {\n  }\n"
			+ "  Item first;\n  public void run() {\n    int i = 0;\n  }\n}\n";

	private static CompilationUnitResource resource;
	private static final FMLCompletionEngine ENGINE = FMLCompletionEngine.withRegisteredContributors();

	@BeforeClass
	public static void setUp() throws Exception {
		instanciateTestServiceManager();
		resource = serviceManager.getVirtualModelLibrary().getCompilationUnitResource(FIXTURE_URI);
		assertNotNull(resource);
	}

	private static CompletionResult complete(String typed) throws Exception {
		FMLCompilationUnit unit = new FMLCompilationUnitParser().parse(SHOP, resource.getCompilationUnit().getFMLModelFactory(), m -> null, true);
		unit.setResource(resource);
		int caret = typed.indexOf('|');
		return ENGINE.complete(new CompletionRequest(unit, typed.replace("|", ""), caret, Trigger.INVOKED, CancellationToken.NONE));
	}

	private static List<String> statement(String statement) throws Exception {
		return labels(complete(SHOP.replace("    int i = 0;\n", "    int i = 0;\n    " + statement + "\n")));
	}

	private static List<String> member(String member) throws Exception {
		return labels(complete(SHOP.replace("  Item first;\n", "  Item first;\n  " + member + "\n")));
	}

	private static List<String> labels(CompletionResult r) {
		return r.items().stream().map(FMLCompletion::label).collect(Collectors.toList());
	}

	@Test
	public void literals() throws Exception {
		List<String> labels = statement("if (i == |");
		assertTrue(labels.toString(), labels.containsAll(List.of("true", "false", "null", "i", "first")));
	}

	@Test
	public void initialAndDefaultValues() throws Exception {
		for (String member : new String[] { "String s = |", "Item other = |", "public void g(Item c = |" }) {
			List<String> labels = member(member);
			assertTrue(member + " " + labels, labels.containsAll(List.of("first", "null", "new")));
			assertFalse(member, labels.contains("super"));
			assertFalse(member, labels.contains("log"));
		}
		assertTrue(member("String s = first.|").contains("name"));
	}

	@Test
	public void typesAfterInstanceofAndAs() throws Exception {
		for (String statement : new String[] { "if (first instanceof |", "x = first as |" }) {
			List<String> labels = statement(statement);
			assertTrue(statement + " " + labels, labels.contains("Item"));
			assertFalse(statement, labels.contains("first"));
		}
	}

	@Test
	public void onlyTheTypesThatMayBeWritten() throws Exception {
		assertEquals(List.of("Sold"), statement("fire new |"));
		assertEquals(List.of("Empty"), statement("throw new |"));
		List<String> caught = statement("try { } catch (|");
		assertTrue(caught.toString(), caught.containsAll(List.of("Empty", "FMLError", "FMLTypeError")));
		assertFalse(caught.contains("Item"));
		assertFalse(caught.contains("String"));
		assertTrue(member("public void g() throws |").contains("Empty"));
		List<String> selected = statement("x = select |");
		assertTrue(selected.toString(), selected.containsAll(List.of("Item", "TestDerivedInspector", "unique")));
		assertFalse(selected.contains("Sold"));
		assertFalse(selected.contains("Empty"));
		assertFalse(selected.contains("String"));
	}

	@Test
	public void getAndSetInTheBracesOfAProperty() throws Exception {
		CompletionResult r = complete(SHOP.replace("  Item first;\n", "  Item first;\n  String full {\n    |\n"));
		assertEquals(Site.PROPERTY_BLOCK, r.site());
		assertEquals(List.of("get", "set"), labels(r));
		assertEquals("String get() {\n\t\n}", r.items().get(0).insertion().plainText());
		assertEquals("set(String value) {\n\t\n}", r.items().get(1).insertion().plainText());
		// A body of a behaviour is not one
		assertTrue(statement("|").contains("if"));
		assertTrue(member("public void g() {\n    |").contains("if"));
	}

	@Test
	public void noNoise() throws Exception {
		assertTrue(statement("i |").isEmpty());
		assertTrue(statement("first.name = \"a\" |").isEmpty());
		assertTrue(statement("String |").isEmpty());
		List<String> deleted = statement("delete |");
		assertTrue(deleted.toString(), deleted.containsAll(List.of("first", "this")));
		assertFalse(deleted.contains("i"));
		assertFalse(deleted.contains("new"));
		assertEquals(List.of("new"), statement("throw |"));
	}
}
