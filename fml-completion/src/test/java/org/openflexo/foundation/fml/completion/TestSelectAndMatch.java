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
import org.openflexo.foundation.fml.parser.FMLCompilationUnitParser;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.test.OpenflexoTestCase;

/** {@code select … where} and {@code match … where} (spec 10.2 and 10.9), completed on a real unit */
public class TestSelectAndMatch extends OpenflexoTestCase {

	private static final String FIXTURE_URI = "http://openflexo.org/test/TestResourceCenter/TestDerivedInspector.fml";

	private static final String SHOP = "model Shop {\n  concept Article {\n    String kind;\n    int quantity;\n  }\n"
			+ "  concept Badge {\n    Article member;\n    String text;\n  }\n  public int add(int a) {\n    return a;\n  }\n}\n";
	private static final String RETURN = "    return a;";

	private static CompilationUnitResource resource;
	private static final FMLCompletionEngine ENGINE = FMLCompletionEngine.withRegisteredContributors();

	@BeforeClass
	public static void setUp() throws Exception {
		instanciateTestServiceManager();
		resource = serviceManager.getVirtualModelLibrary().getCompilationUnitResource(FIXTURE_URI);
		assertNotNull(resource);
	}

	private static FMLCompilationUnit parse() throws Exception {
		FMLCompilationUnit unit = new FMLCompilationUnitParser().parse(SHOP, resource.getCompilationUnit().getFMLModelFactory(), m -> null, true);
		unit.setResource(resource);
		return unit;
	}

	private static CompletionResult complete(FMLCompilationUnit unit, String statement) {
		String typed = SHOP.replace(RETURN, "    " + statement);
		return ENGINE.complete(new CompletionRequest(unit, typed.replace("|", ""), typed.indexOf('|'), Trigger.INVOKED, CancellationToken.NONE));
	}

	private static CompletionResult complete(String statement) throws Exception {
		return complete(parse(), statement);
	}

	private static List<String> labels(CompletionResult r) {
		return r.items().stream().map(FMLCompletion::label).collect(Collectors.toList());
	}

	private static List<String> labels(String statement) throws Exception {
		return labels(complete(statement));
	}

	@Test
	public void selectedInTheWhereOfASelect() throws Exception {
		for (String statement : new String[] { "x = select Article from (this) where (|", "x = select unique Article from this where (|",
				"x = select Article from (this) where (selected.kind == \"a\", |", "x = select Article from (this) where (|)" }) {
			CompletionResult r = complete(statement);
			assertTrue(statement + " " + labels(r), labels(r).contains("selected"));
			// The candidate comes first: it is the nearest name
			assertEquals(statement, "selected", r.items().get(0).label());
		}
		assertFalse(labels("x = |").contains("selected"));
		assertFalse(labels("x = select Article from (|").contains("selected"));
	}

	@Test
	public void theMembersOfSelected() throws Exception {
		List<String> labels = labels("x = select Article from (this) where (selected.|");
		assertTrue(labels.toString(), labels.containsAll(List.of("kind", "quantity")));
		assertFalse(labels.contains("text"));
		// A member of a member
		assertTrue(labels("x = select Article from (this) where (selected.kind.|").contains("length"));
		// In a condition after another one
		assertTrue(labels("x = select Article from (this) where (selected.kind == \"a\" && selected.|").contains("quantity"));
		assertTrue(labels("x = select Badge from (this) where (selected.member.|").contains("kind"));
		// A type that is not known has no candidate
		assertFalse(labels("x = select Unknown from (this) where (|").contains("selected"));
	}

	@Test
	public void theCriteriaOfAMatchAreThePropertiesOfTheConcept() throws Exception {
		CompletionResult r = complete("match Badge in badges from this where (|");
		assertEquals(List.of("member", "text"), labels(r).stream().filter(l -> l.equals("member") || l.equals("text")).sorted()
				.collect(Collectors.toList()));
		assertFalse(labels(r).contains("selected"));
		assertFalse(labels(r).contains("a"));
		FMLCompletion member = r.items().stream().filter(c -> c.label().equals("member")).findFirst().get();
		assertEquals("member = ", member.insertion().plainText());
		assertEquals("Article", member.detail());
		assertTrue(labels("match Badge in badges from this where (member = x, |").contains("text"));
		// The value of a criterion is an expression
		List<String> value = labels("match Badge in badges from this where (member = |");
		assertTrue(value.toString(), value.contains("a"));
		assertFalse(value.contains("selected"));
		assertFalse(value.contains("member"));
	}

	@Test
	public void theKeywordsOfTheClauses() throws Exception {
		assertEquals(List.of("from", "with"), labels("x = select Article |"));
		assertEquals(List.of("where"), labels("x = select Article from this |"));
		assertEquals(List.of("where"), labels("x = select Article from (this) |"));
		assertEquals(List.of("where"), labels("x = select Article from this wh|"));
		assertEquals(List.of("from", "in"), labels("match Badge |"));
		assertEquals(List.of("from"), labels("match Badge in badges |"));
		assertEquals(List.of("unmatched", "where"), labels("match Badge in badges from this |"));
		assertEquals(List.of("from"), labels("x = begin match Badge |"));
		assertEquals(List.of("where"), labels("x = begin match Badge from this |").stream().filter("where"::equals).collect(Collectors.toList()));
		assertEquals(List.of("unmatched"), labels("match Badge in badges from this where (member = a) |"));
		// The source is an expression, after a dot members
		assertTrue(labels("x = select Article from this.|").contains("add"));
	}

	@Test
	public void theCandidateLeavesNoListenerOnTheModel() throws Exception {
		FMLCompilationUnit unit = parse();
		FlexoBehaviour add = unit.getVirtualModel().getFlexoBehaviours().stream().filter(b -> "add".equals(b.getName())).findFirst().get();
		int atStart = add.getControlGraph().getInferedBindingModel().getPropertyChangeSupport().getPropertyChangeListeners().length;
		for (int i = 0; i < 20; i++) {
			assertFalse(complete(unit, "x = select Article from (this) where (selected.|").items().isEmpty());
		}
		assertEquals(atStart, add.getControlGraph().getInferedBindingModel().getPropertyChangeSupport().getPropertyChangeListeners().length);
	}
}
