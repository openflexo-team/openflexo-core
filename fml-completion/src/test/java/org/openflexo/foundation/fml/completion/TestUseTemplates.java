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

/** The template of a {@code use} declaration, tried with the FML-RT adapter of the core */
public class TestUseTemplates extends OpenflexoTestCase {

	private static final String FIXTURE_URI = "http://openflexo.org/test/TestResourceCenter/TestDerivedInspector.fml";
	private static final String SLOT = "org.openflexo.foundation.fml.rt.FMLRTModelSlot";

	private static CompilationUnitResource resource;
	private static final FMLCompletionEngine ENGINE = FMLCompletionEngine.withRegisteredContributors();

	@BeforeClass
	public static void setUp() throws Exception {
		instanciateTestServiceManager();
		resource = serviceManager.getVirtualModelLibrary().getCompilationUnitResource(FIXTURE_URI);
		assertNotNull(resource);
	}

	/** Completes {@code typedWithCaret}, the unit of the last good parse being {@code parsed} */
	private static List<FMLCompletion> uses(String parsed, String typedWithCaret) throws Exception {
		FMLCompilationUnit unit = new FMLCompilationUnitParser().parse(parsed, resource.getCompilationUnit().getFMLModelFactory(), m -> null, true);
		unit.setResource(resource);
		int caret = typedWithCaret.indexOf('|');
		CompletionResult r = ENGINE.complete(
				new CompletionRequest(unit, typedWithCaret.replace("|", ""), caret, Trigger.INVOKED, CancellationToken.NONE));
		return r.items().stream().filter(c -> c.kind() == Kind.SNIPPET).collect(Collectors.toList());
	}

	private static final String MODEL = "model Shop {\n}\n";

	@Test
	public void atTheTopOfAUnit() throws Exception {
		FMLCompletion use = uses(MODEL, "|\n" + MODEL).stream().filter(c -> c.insertion().plainText().contains(SLOT)).findFirst().get();
		assertTrue(use.label(), use.label().startsWith("use "));
		String alias = use.label().substring("use ".length());
		assertEquals("use " + SLOT + " as " + alias + ";", use.insertion().plainText());
		assertTrue(use.detail(), use.detail().contains("FMLRTModelSlot"));
		// The prefix filters
		assertTrue(uses(MODEL, "us|\n" + MODEL).stream().anyMatch(c -> c.insertion().plainText().contains(SLOT)));
	}

	@Test
	public void afterUse() throws Exception {
		FMLCompletion use = uses(MODEL, "use |\n" + MODEL).stream().filter(c -> c.label().equals("FMLRTModelSlot")).findFirst().get();
		assertTrue(use.insertion().plainText(), use.insertion().plainText().startsWith(SLOT + " as "));
		assertTrue(uses(MODEL, "use FMLRT|\n" + MODEL).stream().anyMatch(c -> c.label().equals("FMLRTModelSlot")));
	}

	@Test
	public void notAUseThatIsAlreadyThereNorAfterAnImport() throws Exception {
		String used = "use " + SLOT + " as FMLRT;\n\n" + MODEL;
		assertTrue(uses(used, "|\n" + used).stream().noneMatch(c -> c.insertion().plainText().contains(SLOT)));
		assertTrue(uses(MODEL, "use " + SLOT + " as X;\n|\n" + MODEL).stream().noneMatch(c -> c.insertion().plainText().contains(SLOT)));
		assertTrue(uses(MODEL, "import java.util.List;\n|\n" + MODEL).isEmpty());
		assertTrue(uses(MODEL, "model Shop {\n  |\n}\n").stream().noneMatch(c -> c.label().startsWith("use ")));
	}
}
