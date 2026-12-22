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

/** The templates of FML: a skeleton where a member begins, a control structure where a statement begins */
public class TestTemplates extends OpenflexoTestCase {

	private static final String FIXTURE_URI = "http://openflexo.org/test/TestResourceCenter/TestDerivedInspector.fml";

	private static final String SHOP = "import java.util.List;\n\nmodel Shop {\n  concept Box {\n  }\n  List<Box> boxes;\n  List<String> names;\n  Box first;\n"
			+ "  public int add(int a) {\n    return a;\n  }\n}\n";

	private static CompilationUnitResource resource;
	private static final FMLCompletionEngine ENGINE = FMLCompletionEngine.withRegisteredContributors();

	@BeforeClass
	public static void setUp() throws Exception {
		instanciateTestServiceManager();
		resource = serviceManager.getVirtualModelLibrary().getCompilationUnitResource(FIXTURE_URI);
		assertNotNull(resource);
	}

	private static List<FMLCompletion> snippets(String replaced, String by) throws Exception {
		FMLCompilationUnit unit = new FMLCompilationUnitParser().parse(SHOP, resource.getCompilationUnit().getFMLModelFactory(), m -> null, true);
		unit.setResource(resource);
		String typed = SHOP.replace(replaced, by);
		int caret = typed.indexOf('|');
		CompletionResult r = ENGINE.complete(new CompletionRequest(unit, typed.replace("|", ""), caret, Trigger.INVOKED, CancellationToken.NONE));
		return r.items().stream().filter(c -> c.kind() == Kind.SNIPPET).collect(Collectors.toList());
	}

	private static final String MEMBER = "  public int add(int a) {";
	private static final String RETURN = "    return a;";

	private static FMLCompletion only(List<FMLCompletion> snippets, String label) {
		List<FMLCompletion> found = snippets.stream().filter(c -> c.label().equals(label)).collect(Collectors.toList());
		assertEquals(label + " in " + labels(snippets), 1, found.size());
		return found.get(0);
	}

	private static List<String> labels(List<FMLCompletion> items) {
		return items.stream().map(FMLCompletion::label).collect(Collectors.toList());
	}

	@Test
	public void theSkeletonsOfAMemberOfAModel() throws Exception {
		List<FMLCompletion> snippets = snippets(MEMBER, "  |\n" + MEMBER);
		assertTrue(labels(snippets).toString(), labels(snippets).containsAll(
				List.of("concept", "event", "enum", "action_scheme()", "create()", "create::creation_scheme()", "delete()", "delete::deletion_scheme()")));
		FMLCompletion concept = only(snippets, "concept");
		assertEquals("concept NewConcept {\n\t\n}", concept.insertion().plainText());
		// The caret ends in the body, after the tab
		assertEquals("concept NewConcept {\n\t".length(), concept.insertion().cursorOffsetInPlainText());
		assertEquals(1, concept.insertion().template().stream().filter(s -> s instanceof Segment.Placeholder).count());
		// The short description is the one of the dictionary of FML, in the language of the platform
		assertNotNull(concept.detail());
		assertFalse(concept.detail(), concept.detail().contains("_template"));
		assertEquals("Create new FML concept", concept.detail());
		assertEquals("create::behaviour_name() {\n\t\n}", only(snippets, "create::creation_scheme()").insertion().plainText());
		assertEquals("enum NewEnum {\n\tVALUE_1,\n\tVALUE_2,\n\tVALUE_3\n}", only(snippets, "enum").insertion().plainText());
		// The code is the documentation
		assertEquals("concept NewConcept {\n\t\n}", concept.documentation().get());
	}

	@Test
	public void thePropertiesDefinedByTheirBehaviours() throws Exception {
		List<FMLCompletion> snippets = snippets(MEMBER, "  |\n" + MEMBER);
		FMLCompletion get = only(snippets, "get property");
		FMLCompletion getSet = only(snippets, "get/set property");
		assertEquals("String propertyName {\n\tString get() {\n\t\t\n\t}\n};", get.insertion().plainText());
		assertEquals("String propertyName {\n\tString get() {\n\t\t\n\t}\n\tset(String value) {\n\t\t\n\t}\n};",
				getSet.insertion().plainText());
		// What is inserted parses, in a model and in a concept, once the getter returns a value
		for (FMLCompletion property : List.of(get, getSet)) {
			String code = property.insertion().plainText().replaceFirst("get\\(\\) \\{\n\t\t", "get() {\n\t\treturn \"x\";");
			String text = "model Shop {\n" + code + "\n  concept Box {\n" + code.replace("propertyName", "other") + "\n  }\n}\n";
			FMLCompilationUnit unit = new FMLCompilationUnitParser().parse(text, resource.getCompilationUnit().getFMLModelFactory(), m -> null,
					true);
			assertNotNull(unit.getVirtualModel().getAccessibleProperty("propertyName"));
			assertNotNull(unit.getVirtualModel().getFlexoConcept("Box").getAccessibleProperty("other"));
		}
	}

	private static FMLCompilationUnit parse(String text) throws Exception {
		return new FMLCompilationUnitParser().parse(text, resource.getCompilationUnit().getFMLModelFactory(), m -> null, true);
	}

	/** Every template, with its default values, is text that the grammar accepts */
	@Test
	public void everyTemplateParses() throws Exception {
		String head = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\nimport java.util.List;\n\nmodel Shop {\n"
				+ "  concept Type {\n  }\n  event Event {\n  }\n  exception Failure {\n  }\n";
		List<String> failures = new java.util.ArrayList<>();
		for (FMLCompletion c : snippets(MEMBER, "  |\n" + MEMBER)) {
			// A constructor or a behaviour without a return type is written by the user
			String code = c.insertion().plainText().replace("Type behaviour_name", "void behaviour_name");
			try {
				parse(head + code + "\n}\n");
			} catch (Exception e) {
				failures.add(c.label() + ": " + code + " " + e.getMessage());
			}
		}
		for (FMLCompletion c : snippets(RETURN, "    |")) {
			try {
				parse(head + "  public void run() {\n" + c.insertion().plainText() + "\n  }\n}\n");
			} catch (Exception e) {
				failures.add(c.label() + ": " + c.insertion().plainText() + " " + e.getMessage());
			}
		}
		assertTrue(failures.toString(), failures.isEmpty());
		// A control: the parser does reject what is not FML
		try {
			parse(head + "  public void run() {\n    fire new ;\n  }\n}\n");
			org.junit.Assert.fail("a syntax error must be reported");
		} catch (org.openflexo.foundation.fml.parser.ParseException expected) {
		}
	}

	@Test
	public void theOtherTemplates() throws Exception {
		assertTrue(labels(snippets(MEMBER, "  |\n" + MEMBER)).containsAll(
				List.of("exception", "abstract concept", "list property", "expression property", "listen", "assert")));
		List<String> afterVisibility = labels(snippets(MEMBER, "  public |\n" + MEMBER));
		assertFalse(afterVisibility.contains("listen"));
		assertFalse(afterVisibility.contains("assert"));
		assertTrue(labels(snippets(RETURN, "    |"))
				.containsAll(List.of("try", "select", "select unique", "begin match", "fire", "throw")));
	}

	@Test
	public void noSkeletonOfAConceptAfterAbstractNorInAStatement() throws Exception {
		assertTrue(snippets(MEMBER, "  abstract |\n" + MEMBER).isEmpty());
		assertFalse(labels(snippets(RETURN, "    |")).contains("concept"));
		// Not in the middle of a statement or of a declaration
		assertTrue(snippets(RETURN, "    x = |").isEmpty());
		assertTrue(snippets(MEMBER, "  Box |\n" + MEMBER).isEmpty());
	}

	@Test
	public void theControlStructuresOfAStatement() throws Exception {
		List<FMLCompletion> snippets = snippets(RETURN, "    |");
		assertEquals(List.of("if", "if"), labels(snippets).stream().filter(l -> l.equals("if")).collect(Collectors.toList()));
		assertTrue(labels(snippets).containsAll(List.of("log", "while", "do", "for")));
		FMLCompletion log = only(snippets, "log");
		assertEquals("log \"\";", log.insertion().plainText());
		// The caret ends between the quotes
		assertEquals("log \"".length(), log.insertion().cursorOffsetInPlainText());
		FMLCompletion whileLoop = only(snippets, "while");
		assertEquals("while (condition) {\n\t\n}", whileLoop.insertion().plainText());
		// The two ifs are told apart by their description
		List<String> ifDetails = snippets.stream().filter(c -> c.label().equals("if")).map(FMLCompletion::detail).collect(Collectors.toList());
		assertEquals(2, ifDetails.stream().distinct().count());
	}

	@Test
	public void theIteratorLoopMirrorsItsVariable() throws Exception {
		List<FMLCompletion> loops = snippets(RETURN, "    |").stream()
				.filter(c -> c.label().equals("for") && c.insertion().plainText().startsWith("for (int ")).collect(Collectors.toList());
		assertEquals(1, loops.size());
		assertEquals("for (int i = 0; i < 10; i++) {\n\t\n}", loops.get(0).insertion().plainText());
		// i is one place used three times: the same index
		List<Integer> indexes = loops.get(0).insertion().template().stream().filter(s -> s instanceof Segment.Placeholder)
				.map(s -> ((Segment.Placeholder) s).index()).collect(Collectors.toList());
		assertEquals(List.of(1, 1, 2, 1), indexes);
	}

	@Test
	public void aLoopOverEachVisibleCollection() throws Exception {
		List<String> loops = snippets(RETURN, "    |").stream().filter(c -> c.label().equals("for")).map(c -> c.insertion().plainText())
				.collect(Collectors.toList());
		assertTrue(loops.toString(), loops.contains("for (Box box : boxes) {\n\t\n}"));
		assertTrue(loops.toString(), loops.contains("for (String string : names) {\n\t\n}"));
		// The generic one stays, after the ones that know their collection
		assertTrue(loops.toString(), loops.contains("for (Type item : collection) {\n\t\n}"));
		List<FMLCompletion> snippets = snippets(RETURN, "    |");
		double specific = snippets.stream().filter(c -> c.insertion().plainText().startsWith("for (Box box")).findFirst().get().relevance();
		double generic = snippets.stream().filter(c -> c.insertion().plainText().startsWith("for (Type")).findFirst().get().relevance();
		assertTrue(specific > generic);
		// A property that is not a collection is not looped on
		assertFalse(loops.toString(), loops.stream().anyMatch(l -> l.endsWith(": first) {\n\t\n}")));
	}

	@Test
	public void noTemplateWithoutAUnit() {
		assertTrue(ENGINE.complete(CompletionRequest.ofText("model A { f() { | } }".replace("|", ""), "model A { f() { ".length())).items().stream()
				.noneMatch(c -> c.kind() == Kind.SNIPPET));
	}
}
