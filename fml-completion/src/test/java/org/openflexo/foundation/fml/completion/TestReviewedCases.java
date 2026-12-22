package org.openflexo.foundation.fml.completion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.BeforeClass;
import org.junit.Test;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.parser.FMLCompilationUnitParser;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.test.OpenflexoTestCase;

/** The defects proven by the review of the completion: what is chosen must parse, and nothing must be asked for nothing */
public class TestReviewedCases extends OpenflexoTestCase {

	private static final String FIXTURE_URI = "http://openflexo.org/test/TestResourceCenter/TestDerivedInspector.fml";
	private static final String PEOPLE = "http://openflexo.org/test/TestResourceCenter/People.fml";
	private static final String MODEL = "model Shop {\n  concept Item {\n  }\n}\n";

	private static CompilationUnitResource resource;
	private static final FMLCompletionEngine ENGINE = FMLCompletionEngine.withRegisteredContributors();

	@BeforeClass
	public static void setUp() throws Exception {
		instanciateTestServiceManager();
		resource = serviceManager.getVirtualModelLibrary().getCompilationUnitResource(FIXTURE_URI);
		assertNotNull(resource);
	}

	private static FMLCompilationUnit parse(String text) throws Exception {
		FMLCompilationUnit unit = new FMLCompilationUnitParser().parse(text, resource.getCompilationUnit().getFMLModelFactory(), m -> null, true);
		unit.setResource(resource);
		return unit;
	}

	private static CompletionResult ask(String parsed, String typed) throws Exception {
		return ENGINE.complete(new CompletionRequest(parse(parsed), typed.replace("|", ""), typed.indexOf('|'), Trigger.INVOKED,
				CancellationToken.NONE));
	}

	/** The text once the proposal is chosen */
	private static String apply(String typed, FMLCompletion c) {
		StringBuilder text = new StringBuilder(typed.replace("|", ""));
		text.replace(c.insertion().replace().start(), c.insertion().replace().end(), c.insertion().plainText());
		List<TextEdit> edits = new ArrayList<>(c.additionalEdits());
		edits.sort(Comparator.comparingInt((TextEdit e) -> e.range().start()).reversed());
		edits.forEach(e -> text.replace(e.range().start(), e.range().end(), e.newText()));
		return text.toString();
	}

	private static List<String> labels(CompletionResult r) {
		return r.items().stream().map(FMLCompletion::label).collect(Collectors.toList());
	}

	@Test
	public void whatIsChosenInTheHeaderParses() throws Exception {
		for (String typed : List.of("|\n" + MODEL, "use |\n" + MODEL, "use FMLRTMod| as X;\n" + MODEL,
				"import java.util.ArrayLi|;\n" + MODEL, "import Peo|;\n" + MODEL)) {
			List<FMLCompletion> chosen = ask(MODEL, typed).items().stream().filter(c -> c.label().startsWith("use ")
					|| c.label().equals("FMLRTModelSlot") || c.label().equals("ArrayList") || c.label().equals("People"))
					.collect(Collectors.toList());
			assertFalse(typed, chosen.isEmpty());
			for (FMLCompletion c : chosen) {
				parse(apply(typed, c));
			}
		}
	}

	@Test
	public void aSentenceInACommentProposesNothing() throws Exception {
		for (String typed : List.of("  // End of sentence.|", "  /* End. */ // foo@|", "  /** End.| */")) {
			assertTrue(typed, ask(MODEL, "model Shop {\n" + typed + "\n}\n").items().isEmpty());
		}
		assertEquals(List.of("FIXME:", "TODO:"), labels(ask(MODEL, "model Shop {\n  // |\n}\n")));
	}

	@Test
	public void aCutListSaysSo() throws Exception {
		assertTrue(ask(MODEL, "model Shop {\n  public void f() {\n    x = new S|\n  }\n}\n").incomplete());
		CompletionResult set = ask(MODEL, "model Shop {\n  public void f() {\n    x = new Se|\n  }\n}\n");
		assertTrue(set.incomplete());
		assertTrue(labels(set).toString(), labels(set).contains("Set"));
	}

	@Test
	public void aModelImportedThroughANamespaceIsNotImportedTwice() throws Exception {
		String header = "namespace \"http://openflexo.org/test/TestResourceCenter/\" as TRC;\nimport [TRC+\"People.fml\"];\n";
		assertTrue(ask(header + MODEL, header + "model Shop extends Peo|").items().stream().noneMatch(c -> PEOPLE.equals(c.detail())));
	}

	@Test
	public void theGetterHasTheTypeOfTheProperty() throws Exception {
		for (String type : List.of("List<Item>", "Map<String,Item>", "java.util.List", "String")) {
			CompletionResult r = ask(MODEL, "model Shop {\n  " + type + " full {\n    |\n");
			assertEquals(type + " get() {\n\t\n}", r.items().get(0).insertion().plainText());
		}
	}

	@Test
	public void typesWhereTheyAreWritten() throws Exception {
		for (String statement : new String[] { "match It|", "x = begin match It|", "end match It|", "List<It|" }) {
			List<String> labels = labels(ask(MODEL, "model Shop {\n  concept Item {\n  }\n  public void f() {\n    " + statement + "\n  }\n}\n"));
			assertTrue(statement + " " + labels, labels.contains("Item"));
		}
		for (String member : new String[] { "List<It|", "public void g(List<It|" }) {
			List<String> labels = labels(ask(MODEL, "model Shop {\n  concept Item {\n  }\n  " + member + "\n}\n"));
			assertTrue(member + " " + labels, labels.contains("Item"));
		}
		// A comparison is not a type argument
		assertFalse(labels(ask(MODEL, "model Shop {\n  public void f() {\n    int i = 0;\n    if (i < |\n  }\n}\n")).contains("Item"));
	}

	@Test
	public void theHeaderIsWrittenInItsOrder() throws Exception {
		for (String typed : List.of("@URI(\"x\")\n|\n" + MODEL, "|\nnamespace \"http://x/\" as X;\n" + MODEL)) {
			List<String> labels = labels(ask(MODEL, typed));
			assertTrue(typed + labels, labels.stream().noneMatch(l -> l.startsWith("use") || l.equals("import")));
		}
	}
}
