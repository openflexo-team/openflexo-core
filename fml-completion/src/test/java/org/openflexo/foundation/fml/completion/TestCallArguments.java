package org.openflexo.foundation.fml.completion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.stream.Collectors;

import org.junit.BeforeClass;
import org.junit.Test;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.completion.LexicalContext.CallSite;
import org.openflexo.foundation.fml.parser.FMLCompilationUnitParser;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.test.OpenflexoTestCase;

/** The arguments of a call: which call the caret is in, what it could be calling, and the names that fit the parameter */
public class TestCallArguments extends OpenflexoTestCase {

	private static final String FIXTURE_URI = "http://openflexo.org/test/TestResourceCenter/TestDerivedInspector.fml";

	private static final String SHOP = "model Shop {\n  concept Box {\n    public String describe(String prefix, int times) {\n      return prefix;\n    }\n"
			+ "    public String describe(String prefix) {\n      return prefix;\n    }\n  }\n  Box first;\n  String label;\n  int count;\n"
			+ "  public int add(int a) {\n    return a;\n  }\n}\n";
	private static final String RETURN = "    return a;";

	private static CompilationUnitResource resource;
	private static final FMLCompletionEngine ENGINE = FMLCompletionEngine.withRegisteredContributors();

	@BeforeClass
	public static void setUp() throws Exception {
		instanciateTestServiceManager();
		resource = serviceManager.getVirtualModelLibrary().getCompilationUnitResource(FIXTURE_URI);
		assertNotNull(resource);
	}

	private static CompletionRequest request(String statement) throws Exception {
		FMLCompilationUnit unit = new FMLCompilationUnitParser().parse(SHOP, resource.getCompilationUnit().getFMLModelFactory(), m -> null, true);
		unit.setResource(resource);
		String typed = SHOP.replace(RETURN, "    " + statement);
		return new CompletionRequest(unit, typed.replace("|", ""), typed.indexOf('|'), Trigger.INVOKED, CancellationToken.NONE);
	}

	private static CallSite callSite(String text) {
		return CompletionTestSupport.context(text).callSite();
	}

	@Test
	public void theCallTheCaretIsIn() {
		assertEquals(new CallSite("describe", "first", 0), callSite("model A { f() { first.describe(| } }"));
		assertEquals(new CallSite("describe", "first", 1), callSite("model A { f() { first.describe(label, | } }"));
		assertEquals(new CallSite("describe", "first", 1), callSite("model A { f() { x = first.describe(a, b| } }"));
		assertEquals(new CallSite("describe", "this.first", 0), callSite("model A { f() { this.first.describe(| } }"));
		assertEquals(new CallSite("describe", "first.next()", 0), callSite("model A { f() { first.next().describe(| } }"));
		assertEquals(new CallSite("describe", "first", 2), callSite("model A { f() { first.describe(\"a, b\", g(1, 2), | } }"));
		// The innermost call
		assertEquals(new CallSite("bar", "x", 0), callSite("model A { f() { first.foo(x.bar(| } }"));
		assertEquals(new CallSite("foo", "first", 1), callSite("model A { f() { first.foo(x.bar(1), | } }"));
		// A keyword before the receiver is not part of it
		assertEquals(new CallSite("describe", "first", 0), callSite("model A { f() { return first.describe(| } }"));
		assertEquals(new CallSite("describe", "first.next()", 1), callSite("model A { f() { throw first.next().describe(a, | } }"));
		// A bare call has no receiver
		assertEquals(new CallSite("twin", null, 0), callSite("model A { f() { twin(| } }"));
	}

	@Test
	public void notACall() {
		assertNull(callSite("model A { f() { if (| } }"));
		assertNull(callSite("model A { f() { while (a < (| } }"));
		assertNull(callSite("model A { f() { x = select T from (| } }"));
		assertNull(callSite("model A { f() { first.describe(label); | } }"));
		assertNull(callSite("model A { f() { (| } }"));
		assertNull(callSite("model A { f() { first.describe(label) | } }"));
	}

	@Test
	public void whatTheCallCouldBeCalling() throws Exception {
		CompletionContext context = ContextAnalyzer.analyze(request("first.describe(|"));
		List<String> labels = context.callCandidates().stream().map(CallCandidate::label).collect(Collectors.toList());
		assertEquals(labels.toString(), 2, labels.size());
		assertTrue(labels.toString(), labels.contains("describe(String prefix, int times) : String"));
		assertTrue(labels.toString(), labels.contains("describe(String prefix) : String"));
		// Both overloads take a String first
		assertEquals(2, context.expectedArgumentTypes().size());
		// Only one has a second parameter
		assertEquals(1, ContextAnalyzer.analyze(request("first.describe(label, |")).expectedArgumentTypes().size());
		assertTrue(ContextAnalyzer.analyze(request("first.describe(label, count, |")).expectedArgumentTypes().isEmpty());
		// A receiver that does not resolve calls nothing
		assertTrue(ContextAnalyzer.analyze(request("nothing.describe(|")).callCandidates().isEmpty());
		assertTrue(ContextAnalyzer.analyze(request("twin(|")).callCandidates().isEmpty());
	}

	private static double relevanceOf(CompletionResult r, String label) {
		return r.items().stream().filter(c -> c.label().equals(label)).findFirst().get().relevance();
	}

	@Test
	public void theNamesThatFitTheParameterComeFirst() throws Exception {
		CompletionResult first = ENGINE.complete(request("first.describe(|"));
		// The first parameter is a String
		assertTrue(relevanceOf(first, "label") > relevanceOf(first, "count"));
		assertTrue(relevanceOf(first, "label") > relevanceOf(first, "first"));
		List<String> labels = first.items().stream().map(FMLCompletion::label).collect(Collectors.toList());
		assertTrue(labels.toString(), labels.indexOf("label") < labels.indexOf("count"));
		// The second is an int
		CompletionResult second = ENGINE.complete(request("first.describe(label, |"));
		assertTrue(relevanceOf(second, "count") > relevanceOf(second, "label"));
		assertTrue(relevanceOf(second, "a") > relevanceOf(second, "label"));
		// Nothing is known of a bare call: the order of the scopes, with no bonus (a name has at most 30 without one)
		CompletionResult bare = ENGINE.complete(request("twin(|"));
		assertTrue(relevanceOf(bare, "label") <= 30 && relevanceOf(bare, "count") <= 30);
		assertTrue(relevanceOf(first, "label") > 30);
	}

	@Test
	public void signatureHelp() throws Exception {
		SignatureHelp help = ENGINE.signatureHelp(request("first.describe(label, |"));
		assertNotNull(help);
		assertEquals(2, help.signatures().size());
		assertEquals(1, help.activeParameter());
		// The one that has a second parameter is the active one
		SignatureHelp.Signature active = help.signatures().get(help.activeSignature());
		assertEquals("describe(String prefix, int times) : String", active.label());
		assertEquals(List.of("String prefix", "int times"), active.parameters());
		assertEquals(0, ENGINE.signatureHelp(request("first.describe(|")).activeParameter());
		assertNull(ENGINE.signatureHelp(request("if (|")));
		assertNull(ENGINE.signatureHelp(request("nothing.describe(|")));
		assertNull(ENGINE.signatureHelp(request("first.describe(label); |")));
		assertNull(ENGINE.signatureHelp(request("x = \"first.describe(|")));
	}
}
