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

/** What the technology adapters declared with {@code use} bring, tried with the FML-RT adapter of the core */
public class TestTechnology extends OpenflexoTestCase {

	private static final String FIXTURE_URI = "http://openflexo.org/test/TestResourceCenter/TestDerivedInspector.fml";

	private static final String SHOP = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\nmodel Shop {\n  concept Box {\n    String label;\n  }\n"
			+ "  public int add(int a) {\n    return a;\n  }\n}\n";
	private static final String RETURN = "    return a;";
	private static final String MEMBER = "  public int add(int a) {";

	private static CompilationUnitResource resource;
	private static final FMLCompletionEngine ENGINE = FMLCompletionEngine.withRegisteredContributors();

	@BeforeClass
	public static void setUp() throws Exception {
		instanciateTestServiceManager();
		resource = serviceManager.getVirtualModelLibrary().getCompilationUnitResource(FIXTURE_URI);
		assertNotNull(resource);
	}

	private static CompletionResult complete(String replaced, String by) throws Exception {
		FMLCompilationUnit unit = new FMLCompilationUnitParser().parse(SHOP, resource.getCompilationUnit().getFMLModelFactory(), m -> null, true);
		unit.setResource(resource);
		String typed = SHOP.replace(replaced, by);
		return ENGINE.complete(new CompletionRequest(unit, typed.replace("|", ""), typed.indexOf('|'), Trigger.INVOKED, CancellationToken.NONE));
	}

	private static List<String> labels(CompletionResult r) {
		return r.items().stream().map(FMLCompletion::label).collect(Collectors.toList());
	}

	@Test
	public void theAliasesWhereAStatementBegins() throws Exception {
		CompletionResult r = complete(RETURN, "    |");
		assertTrue(labels(r).toString(), labels(r).contains("FMLRT"));
		assertEquals("FMLRT::", r.items().stream().filter(c -> c.label().equals("FMLRT")).findFirst().get().insertion().plainText());
	}

	@Test
	public void whatFollowsTheAliasDependsOnThePlace() throws Exception {
		// An edition action in a body, a fetch request in a select, a role in a declaration
		assertEquals(List.of("ExecuteFlexoBehaviour", "NewInstance"), labels(complete(RETURN, "    FMLRT::|")));
		List<String> fetch = labels(complete(RETURN, "    x = select Box with FMLRT::|"));
		assertTrue(fetch.toString(), fetch.contains("SelectFlexoConceptInstance"));
		assertFalse(fetch.contains("NewInstance"));
		assertEquals(List.of("ConceptInstance", "ModelInstance", "PrimitiveRole"),
				labels(complete(MEMBER, "  Box b with FMLRT::|\n" + MEMBER)));
		// With no alias yet: the roles, and the aliases
		assertEquals(List.of("ConceptInstance", "ModelInstance", "PrimitiveRole", "FMLRT"), labels(complete(MEMBER, "  Box b with |\n" + MEMBER)));
		// The prefix filters
		assertEquals(List.of("NewInstance"), labels(complete(RETURN, "    FMLRT::New|")));
	}

	@Test
	public void theNamesOfTheParameters() throws Exception {
		CompletionResult r = complete(MEMBER, "  Box b with ConceptInstance(|\n" + MEMBER);
		assertTrue(labels(r).toString(), labels(r).containsAll(List.of("container", "virtualModelInstance")));
		assertEquals("container = ", r.items().stream().filter(c -> c.label().equals("container")).findFirst().get().insertion().plainText());
		// A parameter already given is not proposed again
		List<String> after = labels(complete(MEMBER, "  Box b with ConceptInstance(container = x, |\n" + MEMBER));
		assertTrue(after.toString(), after.contains("virtualModelInstance"));
		assertFalse(after.contains("container"));
		assertTrue(labels(complete(MEMBER, "  Box b with FMLRT::ConceptInstance(|\n" + MEMBER)).contains("container"));
		// Nothing known of an unknown keyword
		assertTrue(complete(MEMBER, "  Box b with Unknown(|\n" + MEMBER).items().isEmpty());
	}

	@Test
	public void theTemplatesThatDeclareAModelSlotOrARole() throws Exception {
		CompletionResult r = complete(MEMBER, "  |\n" + MEMBER);
		assertTrue(labels(r).toString(),
				labels(r).containsAll(List.of("declare FMLRTModelSlot", "declare FlexoConceptInstanceRole", "declare PrimitiveRole")));
		// With the other templates, after the types and before the keywords
		List<Kind> kinds = r.items().stream().map(FMLCompletion::kind).collect(Collectors.toList());
		assertTrue(labels(r).toString(), labels(r).indexOf("declare FMLRTModelSlot") > labels(r).indexOf("Box"));
		assertEquals(kinds.toString(), kinds.lastIndexOf(Kind.SNIPPET) - kinds.indexOf(Kind.SNIPPET) + 1,
				kinds.stream().filter(k -> k == Kind.SNIPPET).count());
		assertTrue(kinds.toString(), kinds.indexOf(Kind.KEYWORD) > kinds.lastIndexOf(Kind.SNIPPET));
		FMLCompletion slot = complete(MEMBER, "  dec|\n" + MEMBER).items().stream().filter(c -> c.label().equals("declare FMLRTModelSlot"))
				.findFirst().get();
		assertEquals(Kind.SNIPPET, slot.kind());
		assertTrue(slot.insertion().plainText(), slot.insertion().plainText().startsWith("FMLRTVirtualModelInstance modelSlot with FMLRT::FMLRTModelSlot("));
		assertTrue(slot.insertion().plainText().endsWith(");"));
		assertTrue(slot.detail(), slot.detail().contains("FMLRTModelSlot"));
		// Not after the beginning of a declaration, nor in a body
		assertTrue(labels(complete(MEMBER, "  public |\n" + MEMBER)).contains("declare FMLRTModelSlot"));
		assertFalse(labels(complete(MEMBER, "  Box |\n" + MEMBER)).contains("declare FMLRTModelSlot"));
		assertFalse(labels(complete(RETURN, "    |")).contains("declare FMLRTModelSlot"));
		// The model slot is written by its keyword or by its class name: its parameters are known in both cases
		assertEquals(labels(complete(MEMBER, "  Box b with FMLRT::ModelInstance(|\n" + MEMBER)),
				labels(complete(MEMBER, "  Box b with FMLRT::FMLRTModelSlot(|\n" + MEMBER)));
	}

	@Test
	public void theTypesOfTheAdapters() throws Exception {
		List<String> types = labels(complete(MEMBER, "  public void sub(|\n" + MEMBER));
		assertTrue(types.toString(), types.containsAll(List.of("FlexoConceptInstance", "FMLRTVirtualModelInstance", "Box")));
		assertFalse(types.contains("Object"));
	}
}
