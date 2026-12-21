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

/** The names that begin a path, on a real unit: locals, arguments, properties of the concept and of the model, built-in names */
public class TestRootBindings extends OpenflexoTestCase {

	private static final String FIXTURE_URI = "http://openflexo.org/test/TestResourceCenter/TestDerivedInspector.fml";

	private static final String SHOP = "model Shop {\n  String name;\n  concept Box {\n    String label;\n    public int weigh(int w) {\n"
			+ "      int local = 1;\n      return w;\n    }\n  }\n}\n";

	private static CompilationUnitResource resource;
	private static final FMLCompletionEngine ENGINE = FMLCompletionEngine.withRegisteredContributors();

	@BeforeClass
	public static void setUp() throws Exception {
		instanciateTestServiceManager();
		resource = serviceManager.getVirtualModelLibrary().getCompilationUnitResource(FIXTURE_URI);
		assertNotNull(resource);
	}

	/** Completes at the bar of {@code typed}, which replaces the statement {@code return w;} of weigh() */
	private static CompletionResult complete(String typed) throws Exception {
		FMLCompilationUnit unit = new FMLCompilationUnitParser().parse(SHOP, resource.getCompilationUnit().getFMLModelFactory(), m -> null, true);
		unit.setResource(resource);
		String text = SHOP.replace("return w;", typed);
		int caret = text.indexOf('|');
		return ENGINE.complete(new CompletionRequest(unit, text.replace("|", ""), caret, Trigger.INVOKED, CancellationToken.NONE));
	}

	private static List<String> labels(CompletionResult r) {
		return r.items().stream().map(FMLCompletion::label).collect(Collectors.toList());
	}

	private static String describe(CompletionResult r) {
		return r.items().stream().map(c -> c.kind() + ":" + c.label() + "/" + c.detail() + "@" + c.relevance()).collect(Collectors.joining(", "));
	}

	@Test
	public void theNamesVisibleAtTheStartOfAStatement() throws Exception {
		CompletionResult r = complete("|");
		List<String> labels = labels(r);
		assertTrue(describe(r), labels.containsAll(List.of("local", "w", "this", "label", "name", "container")));
		FMLCompletion local = r.items().stream().filter(c -> c.label().equals("local")).findFirst().get();
		assertEquals(Kind.VARIABLE, local.kind());
		assertEquals("int", local.detail());
		// The nearest scope first: a local before the property of the concept, before the property of the model
		assertTrue(describe(r), labels.indexOf("local") < labels.indexOf("label"));
		assertTrue(describe(r), labels.indexOf("label") < labels.indexOf("name"));
		// The keywords of a statement are proposed with them
		assertTrue(labels.contains("if"));
	}

	@Test
	public void parametersIsStillThereButDeprecated() throws Exception {
		CompletionResult r = complete("|");
		FMLCompletion parameters = r.items().stream().filter(c -> c.label().equals("parameters")).findFirst().get();
		assertTrue(parameters.deprecated());
		assertTrue(parameters.relevance() < r.items().stream().filter(c -> c.label().equals("w")).findFirst().get().relevance());
	}

	@Test
	public void inAnExpression() throws Exception {
		assertEquals(List.of("local"), labels(complete("int z = loc|;")));
		// "log" is an edition action, accepted on the right of an assignment: it matches the same prefix, after the name
		assertEquals(List.of("local", "log"), labels(complete("int z = lo|;")));
		assertFalse(labels(complete("int z = |;")).contains("if"));
		assertTrue(labels(complete("int z = |;")).containsAll(List.of("w", "local", "new")));
	}

	@Test
	public void aBehaviourOfTheSameInstanceIsNotProposedBare() throws Exception {
		// weigh() is declared in the concept: a bare call does not resolve (spec 7.4); it is written this.weigh()
		assertFalse(labels(complete("|")).contains("weigh"));
	}

	@Test
	public void nothingKnownWithoutAUnit() {
		assertFalse(CompletionTestSupport.labels("model A { f() { | } }").contains("this"));
	}
}
