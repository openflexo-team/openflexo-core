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

/** The type names of the typing space, where a type is written, on a real unit that imports another one */
public class TestTypes extends OpenflexoTestCase {

	private static final String FIXTURE_URI = "http://openflexo.org/test/TestResourceCenter/TestDerivedInspector.fml";

	private static final String HEAD = "import java.util.List;\nimport [\"" + FIXTURE_URI + "\"];\ntypedef String as Label;\n\n";
	private static final String SHOP = HEAD + "model Shop {\n  concept Box {\n    concept Part {\n    }\n  }\n"
			+ "  public int add(int a) {\n    return a;\n  }\n}\n";

	private static CompilationUnitResource resource;
	private static final FMLCompletionEngine ENGINE = FMLCompletionEngine.withRegisteredContributors();

	@BeforeClass
	public static void setUp() throws Exception {
		instanciateTestServiceManager();
		resource = serviceManager.getVirtualModelLibrary().getCompilationUnitResource(FIXTURE_URI);
		assertNotNull(resource);
	}

	private static CompletionResult complete(String typedWithCaret) throws Exception {
		FMLCompilationUnit unit = new FMLCompilationUnitParser().parse(SHOP, resource.getCompilationUnit().getFMLModelFactory(), m -> null, true);
		unit.setResource(resource);
		int caret = typedWithCaret.indexOf('|');
		return ENGINE.complete(new CompletionRequest(unit, typedWithCaret.replace("|", ""), caret, Trigger.INVOKED, CancellationToken.NONE));
	}

	/** The text of the unit with the member or the statement being typed at the place of the bar */
	private static List<String> labels(String replaced, String by) throws Exception {
		return labels(complete(SHOP.replace(replaced, by)));
	}

	private static List<String> labels(CompletionResult r) {
		return r.items().stream().map(FMLCompletion::label).collect(Collectors.toList());
	}

	private static String describe(CompletionResult r) {
		return r.items().stream().map(c -> c.kind() + ":" + c.label() + "/" + c.detail()).collect(Collectors.joining(", "));
	}

	private static final String MEMBER = "  public int add(int a) {";
	private static final String RETURN = "    return a;";

	@Test
	public void aMemberOfAModelBeginsWithAType() throws Exception {
		CompletionResult r = complete(SHOP.replace(MEMBER, "  |\n" + MEMBER));
		List<String> labels = labels(r);
		assertTrue(describe(r), labels.containsAll(
				List.of("TestDerivedInspector", "Box", "Part", "int", "boolean", "void", "String", "ConceptInstance", "List", "Label", "ConceptB", "concept", "public")));
		assertEquals(Kind.CONCEPT, r.items().stream().filter(c -> c.label().equals("Box")).findFirst().get().kind());
		assertEquals(Kind.MODEL, r.items().stream().filter(c -> c.label().equals("TestDerivedInspector")).findFirst().get().kind());
		// The concepts of the unit come before those it imports, and before the keywords
		assertTrue(labels.indexOf("Box") < labels.indexOf("ConceptB"));
		assertTrue(labels.indexOf("ConceptB") < labels.indexOf("concept"));
		// A nested concept says where it is declared; an imported one says of which unit (here the unit imports its own resource)
		assertEquals("TestDerivedInspector$ConceptB", r.items().stream().filter(c -> c.label().equals("ConceptB")).findFirst().get().detail());
		assertEquals(null, r.items().stream().filter(c -> c.label().equals("Box")).findFirst().get().detail());
		assertEquals("Box$Part", r.items().stream().filter(c -> c.label().equals("Part")).findFirst().get().detail());
		assertEquals("java.util.List", r.items().stream().filter(c -> c.label().equals("List")).findFirst().get().detail());
	}

	@Test
	public void aLocalVariableBeginsWithAType() throws Exception {
		List<String> labels = labels(RETURN, "    |");
		assertTrue(labels.toString(), labels.containsAll(List.of("int", "Box", "ConceptB", "a", "if")));
		// void is the type of no variable
		assertFalse(labels.contains("void"));
	}

	@Test
	public void theArgumentsOfABehaviourAreTypes() throws Exception {
		List<String> first = labels(MEMBER, "  public int sub(|");
		assertTrue(first.toString(), first.containsAll(List.of("int", "Box", "Part", "ConceptB", "String")));
		assertFalse(first.contains("void"));
		assertFalse(first.contains("if"));
		assertFalse(first.contains("concept"));
		assertTrue(labels(MEMBER, "  public int sub(int a, |").contains("Box"));
		assertTrue(labels(MEMBER, "  public int sub(required |").contains("Box"));
		// The name of an argument is not a type
		assertTrue(labels(MEMBER, "  public int sub(int |").isEmpty());
		// A default value is an expression, not a type
		assertFalse(labels(MEMBER, "  public int sub(int a = |").contains("Box"));
	}

	@Test
	public void aReferenceTypeFollowsExtendsNewThrowsAndCatch() throws Exception {
		for (String typed : new String[] { "  concept Crate extends |", "  concept Crate extends Box, |", "  public int g() throws |",
				"  public int g() {\n    x = new |\n  }", "  public int g() {\n    try {\n    } catch (|\n  }" }) {
			CompletionResult r = complete(SHOP.replace(MEMBER, typed + "\n" + MEMBER));
			List<String> labels = labels(r);
			assertTrue(typed + " " + describe(r), labels.containsAll(List.of("Box", "Part", "ConceptB", "List", "String")));
			// No primitive type, no keyword
			assertFalse(typed, labels.contains("int"));
			assertFalse(typed, labels.contains("new"));
			assertFalse(typed, labels.contains("if"));
		}
	}

	@Test
	public void selectTakesAConceptAndUnique() throws Exception {
		List<String> labels = labels(RETURN, "    x = select |");
		assertTrue(labels.toString(), labels.containsAll(List.of("unique", "Box", "ConceptB")));
		assertFalse(labels.contains("int"));
		List<String> afterUnique = labels(RETURN, "    x = select unique |");
		assertTrue(afterUnique.toString(), afterUnique.containsAll(List.of("Box", "ConceptB")));
		assertFalse(afterUnique.contains("unique"));
	}

	@Test
	public void theTypedPrefixFilters() throws Exception {
		// The same case first (Box), then the others that begin the same way once the case is ignored (boolean)
		assertEquals("Box", labels(MEMBER, "  public int sub(Bo|").get(0));
		assertEquals(List.of("int"), labels(MEMBER, "  public int sub(in|"));
	}

	@Test
	public void withoutAUnitOnlyThePrimitiveAndLanguageTypes() {
		List<String> labels = CompletionTestSupport.labels("model A { f() { x = new | } }");
		assertEquals(List.of("ConceptInstance", "MatchingSet", "String"), labels);
	}
}
