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
import org.openflexo.foundation.fml.FlexoBehaviour;
import org.openflexo.foundation.fml.FlexoProperty;
import org.openflexo.foundation.fml.parser.FMLCompilationUnitParser;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.test.OpenflexoTestCase;

/**
 * The members proposed after a dot, on a real unit: what the binding factory finds accessible on the type of the qualifier, in the context
 * of the caret. The text being typed is not the text of the last parse.
 */
public class TestBindingMembers extends OpenflexoTestCase {

	private static final String FIXTURE_URI = "http://openflexo.org/test/TestResourceCenter/TestDerivedInspector.fml";

	private static final String BODY_START = "model A {\n" + "  String label;\n" + "  int count;\n" + "  concept Item {\n" + "    String name;\n"
			+ "    public int twice() {\n      return 2;\n    }\n" + "    public String greet(String who, int times) {\n      return who;\n    }\n"
			+ "  }\n" + "  Item first;\n" + "  public void run() {\n" + "    String s = \"a\";\n";
	private static final String BODY_END = "  }\n}\n";

	private static CompilationUnitResource resource;
	private static final FMLCompletionEngine ENGINE = FMLCompletionEngine.withRegisteredContributors();

	@BeforeClass
	public static void setUp() throws Exception {
		instanciateTestServiceManager();
		resource = serviceManager.getVirtualModelLibrary().getCompilationUnitResource(FIXTURE_URI);
		assertNotNull(resource);
	}

	private static FMLCompilationUnit parse(String text) throws Exception {
		FMLCompilationUnit unit = new FMLCompilationUnitParser().parse(text, resource.getCompilationUnit().getFMLModelFactory(), m -> null,
				true);
		// As the editor and the language server do: a binding is parsed through the resource of its unit
		unit.setResource(resource);
		return unit;
	}

	/** Completes at the bar of {@code statements}, written in the body of {@code run()}; the unit is parsed from {@code parsedStatements} */
	private static CompletionResult complete(String parsedStatements, String statementsWithCaret) throws Exception {
		String parsedText = BODY_START + parsedStatements + BODY_END;
		FMLCompilationUnit unit = parse(parsedText);
		int caret = statementsWithCaret.indexOf('|');
		String text = BODY_START + statementsWithCaret.replace("|", "") + BODY_END;
		return ENGINE.complete(new CompletionRequest(unit, text, BODY_START.length() + caret, Trigger.INVOKED,
				CancellationToken.NONE));
	}

	private static List<String> labels(CompletionResult r) {
		return r.items().stream().map(FMLCompletion::label).collect(Collectors.toList());
	}

	private static String describe(CompletionResult r) {
		return r.items().stream().map(c -> c.kind() + ":" + c.label() + c.detail()).collect(Collectors.joining(", "));
	}

	private static FMLCompletion find(CompletionResult r, String label, Kind kind) {
		return r.items().stream().filter(c -> c.label().equals(label) && c.kind() == kind).findFirst().orElse(null);
	}

	@Test
	public void membersOfThis() throws Exception {
		CompletionResult r = complete("    return;\n", "    this.|\n");
		assertTrue(labels(r).toString(), labels(r).containsAll(List.of("label", "count", "first", "run")));
		assertEquals(Kind.PROPERTY, find(r, "label", Kind.PROPERTY).kind());
		assertEquals("String", find(r, "label", Kind.PROPERTY).detail());
		assertNotNull(find(r, "run", Kind.BEHAVIOUR));
		// The members of A are listed before those of the Java types it is built on
		assertTrue(r.items().get(0).relevance() >= 10);
	}

	@Test
	public void membersOfAConceptInstance() throws Exception {
		CompletionResult r = complete("    return;\n", "    first.|\n");
		assertTrue(labels(r).toString(), labels(r).containsAll(List.of("name", "twice", "greet")));
		FMLCompletion greet = find(r, "greet", Kind.BEHAVIOUR);
		assertEquals("(String who, int times) : String", greet.detail());
		assertEquals("greet(who, times)", greet.insertion().plainText());
		assertEquals("greet(who, times)".length(), greet.insertion().cursorOffsetInPlainText());
		assertEquals(2, greet.insertion().template().stream().filter(s -> s instanceof Segment.Placeholder).count());
		assertEquals("twice()", find(r, "twice", Kind.BEHAVIOUR).insertion().plainText());
	}

	@Test
	public void membersOfAJavaType() throws Exception {
		CompletionResult r = complete("    return;\n", "    s.|\n");
		// Connie reads a getter-like method without argument as a property: s.length
		FMLCompletion length = find(r, "length", Kind.PROPERTY);
		assertNotNull(describe(r), length);
		assertEquals("int", length.detail());
		assertEquals("length", length.insertion().plainText());
		FMLCompletion charAt = find(r, "charAt", Kind.METHOD);
		assertEquals("(int arg0) : char", charAt.detail());
		// Overloads are distinct proposals
		assertTrue(r.items().stream().filter(c -> c.label().equals("substring")).count() >= 2);
	}

	@Test
	public void theTextBeingTypedIsNotTheParsedText() throws Exception {
		// "first." does not parse: the unit is the one of the text without it
		CompletionResult r = complete("", "    first.|");
		assertTrue(labels(r).toString(), labels(r).contains("twice"));
	}

	@Test
	public void aLocalVariableDeclaredBeforeTheCaretIsKnown() throws Exception {
		CompletionResult r = complete("    int n = 1;\n", "    int n = 1;\n    s.|");
		assertNotNull(describe(r), find(r, "length", Kind.PROPERTY));
	}

	@Test
	public void prefixFiltersTheMembers() throws Exception {
		CompletionResult r = complete("    return;\n", "    first.tw|\n");
		assertEquals(List.of("twice"), labels(r));
	}

	@Test
	public void anUnresolvedQualifierProposesNothing() throws Exception {
		assertTrue(complete("    return;\n", "    nothingLikeThis.|\n").items().isEmpty());
		assertTrue(complete("    return;\n", "    first.nothingLikeThis.|\n").items().isEmpty());
	}

	@Test
	public void aCallIsAQualifier() throws Exception {
		CompletionResult r = complete("    return;\n", "    first.greet(\"a\", 1).|\n");
		assertNotNull(describe(r), find(r, "length", Kind.PROPERTY));
		assertFalse(labels(r).contains("twice"));
	}

	@Test
	public void completingLeavesNoListenerOnTheModel() throws Exception {
		String parsedText = BODY_START + "    return;\n" + BODY_END;
		FMLCompilationUnit unit = parse(parsedText);
		FlexoBehaviour run = unit.getVirtualModel().getFlexoBehaviours().stream().filter(b -> "run".equals(b.getName())).findFirst().get();
		FlexoProperty<?> first = unit.getVirtualModel().getAccessibleProperty("first");
		int atStart = listeners(run) + listeners(first);
		String text = BODY_START + "    first." + BODY_END;
		for (int i = 0; i < 20; i++) {
			assertFalse(ENGINE.complete(new CompletionRequest(unit, text, BODY_START.length() + "    first.".length(),
					Trigger.INVOKED, CancellationToken.NONE)).items().isEmpty());
		}
		assertEquals(atStart, listeners(run) + listeners(first));
	}

	private static int listeners(FlexoBehaviour behaviour) {
		return behaviour.getControlGraph().getInferedBindingModel().getPropertyChangeSupport().getPropertyChangeListeners().length
				+ behaviour.getBindingModel().getPropertyChangeSupport().getPropertyChangeListeners().length;
	}

	private static int listeners(FlexoProperty<?> property) {
		return property.getFlexoConcept().getBindingModel().getPropertyChangeSupport().getPropertyChangeListeners().length;
	}

	private static final String SCOPES = "model A {\n  String top;\n  concept Outer {\n    String o;\n    concept Inner {\n      String i;\n"
			+ "      public int f() {\n        return 1;\n      }\n    }\n  }\n"
			+ "  public int g(int a) {\n    return a;\n  }\n"
			+ "  public int g(String s, int b) {\n    return b;\n  }\n"
			+ "  create(int n) {\n    return;\n  }\n"
			+ "  create::init(String label) {\n    return;\n  }\n}\n";

	/** Completes in {@code typed}, whose caret is a bar, the unit being the one of {@code SCOPES}: the text being typed is not the parsed one */
	private static List<String> completeInScopes(String typed) throws Exception {
		FMLCompilationUnit unit = parse(SCOPES);
		int caret = typed.indexOf('|');
		String text = typed.replace("|", "");
		return labels(ENGINE.complete(new CompletionRequest(unit, text, caret, Trigger.INVOKED, CancellationToken.NONE)));
	}

	@Test
	public void theCaretIsLocatedByTheNamesOfTheDeclarationsAroundIt() throws Exception {
		// In a nested concept: its own members (and, by containment, those of its containers)
		List<String> inInner = completeInScopes(SCOPES.replace("return 1;", "this.|"));
		assertTrue(inInner.toString(), inInner.containsAll(List.of("i", "f")));
		// In the model
		List<String> inModel = completeInScopes(SCOPES.replace("return a;", "this.|"));
		assertTrue(inModel.toString(), inModel.contains("top"));
		// What a concept nested in the model declares is not a member of the model
		assertFalse(inModel.contains("i"));
		assertFalse(inModel.contains("o"));
	}

	@Test
	public void overloadsAreToldApartByTheirNumberOfArguments() throws Exception {
		List<String> one = completeInScopes(SCOPES.replace("return a;", "parameters.|"));
		assertTrue(one.toString(), one.contains("a"));
		assertFalse(one.contains("s"));
		List<String> two = completeInScopes(SCOPES.replace("return b;", "parameters.|"));
		assertTrue(two.toString(), two.containsAll(List.of("s", "b")));
		assertFalse(two.contains("a"));
	}

	@Test
	public void creationSchemesAreToldApartByTheirName() throws Exception {
		List<String> anonymous = completeInScopes(SCOPES.replace("create(int n) {\n    return;", "create(int n) {\n    parameters.|"));
		assertTrue(anonymous.toString(), anonymous.contains("n"));
		assertFalse(anonymous.contains("label"));
		List<String> named = completeInScopes(SCOPES.replace("create::init(String label) {\n    return;", "create::init(String label) {\n    parameters.|"));
		assertTrue(named.toString(), named.contains("label"));
		assertFalse(named.contains("n"));
	}

	@Test
	public void anEditionEarlierInTheTextDoesNotMoveTheCaret() throws Exception {
		// An unfinished line in Inner, then a completion lower down: the text and the parsed text differ in two places
		String typed = SCOPES.replace("      String i;\n", "      String i;\n      Str\n").replace("return a;", "this.|");
		List<String> labels = completeInScopes(typed);
		assertTrue(labels.toString(), labels.contains("top"));
		assertFalse(labels.contains("i"));
	}

	@Test
	public void aBehaviourBeingTypedSeesItsConcept() throws Exception {
		List<String> labels = completeInScopes(SCOPES.replace("  create(int n)", "  public int h() {\n    this.|\n  }\n  create(int n)"));
		assertTrue(labels.toString(), labels.contains("top"));
	}

	@Test
	public void aConceptBeingTypedIsNotKnownYet() throws Exception {
		assertTrue(completeInScopes(SCOPES.replace("  create(int n)", "  concept Fresh {\n    public int k() {\n      this.|\n    }\n  }\n  create(int n)"))
				.isEmpty());
	}

	@Test
	public void onlyThePublicMembersOfAJavaClass() throws Exception {
		List<String> labels = labels(complete("    String s = \"a\";\n    return;\n", "    String s = \"a\";\n    s.|"));
		assertTrue(labels.toString(), labels.containsAll(List.of("length", "charAt", "substring", "class")));
		assertFalse(labels.contains("coder"));
		assertFalse(labels.contains("clone"));
	}

	@Test
	public void noUnitNoMember() {
		assertTrue(CompletionTestSupport.labels("model A { f() { x = a.| } }").isEmpty());
	}
}
