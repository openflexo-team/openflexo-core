package org.openflexo.foundation.lsp.workspace;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Before;
import org.junit.Test;
import org.openflexo.foundation.lsp.workspace.UnitIndex.Closure;

/** CORE-F-45: what the text of a unit says of what it needs, without parsing it */
public class TestUnitIndex {

	private static final String BASE = "http://openflexo.org/test/lsp/index/";

	private File root;
	private final List<File> files = new ArrayList<>();
	private final UnitIndex index = new UnitIndex();

	@Before
	public void setUp() throws Exception {
		root = Files.createTempDirectory("fml-lsp-index").toFile();
	}

	private File unit(File folder, String name, String text) throws Exception {
		File directory = new File(folder, name + ".fml");
		directory.mkdirs();
		File file = new File(directory, name + ".fml");
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
		files.add(directory);
		return file;
	}

	private static String uri(String name) {
		return "@URI(\"" + BASE + name + ".fml\")\n";
	}

	private static Set<String> uris(String... names) {
		Set<String> uris = new HashSet<>();
		Arrays.stream(names).forEach(name -> uris.add(BASE + name + ".fml"));
		return uris;
	}

	private static Set<File> directories(File... units) {
		Set<File> directories = new HashSet<>();
		Arrays.stream(units).forEach(unit -> directories.add(unit.getParentFile()));
		return directories;
	}

	@Test
	public void importsAreFollowed() throws Exception {
		File a = unit(root, "A", "import [\"" + BASE + "B.fml\"];\n" + uri("A") + "model A {}");
		File b = unit(root, "B", "namespace \"" + BASE + "\" as NS;\nimport VirtualModel C from [NS + \"C\"];\n" + uri("B"));
		File c = unit(root, "C", "import java.util.List;\nimport [\"" + BASE + "A.fml\"];\n" + uri("C"));
		unit(root, "Other", uri("Other"));
		index.add(files);

		Closure closure = index.closure(a, "import [\"" + BASE + "B.fml\"];\n" + uri("A"));
		assertTrue(closure.complete);
		assertEquals(directories(a, b, c), closure.roots);
		assertEquals(uris("A", "B", "C"), closure.uris);
	}

	@Test
	public void theTextOfTheBufferCounts() throws Exception {
		File a = unit(root, "A", uri("A"));
		File b = unit(root, "B", uri("B"));
		index.add(files);
		assertEquals(directories(a), index.closure(a, uri("A")).roots);
		assertEquals(directories(a, b), index.closure(a, "import [\"" + BASE + "B.fml\"];\n" + uri("A")).roots);
	}

	@Test
	public void containersAndContainedUnitsGoTogether() throws Exception {
		File container = unit(root, "Container", uri("Container"));
		File contained = unit(container.getParentFile(), "Contained", "import [\"" + BASE + "B.fml\"];\nmodel Contained {}");
		File b = unit(root, "B", uri("B"));
		File importer = unit(root, "Importer", "import [\"" + BASE + "Container.fml/Contained.fml\"];\n" + uri("Importer"));
		index.add(files);

		for (File unit : Arrays.asList(container, contained)) {
			assertEquals(directories(container, b), index.closure(unit, "").roots);
		}
		Closure closure = index.closure(importer, "");
		assertEquals(directories(importer, container, b), closure.roots);
		assertTrue(closure.uris.contains(BASE + "Container.fml/Contained.fml"));
		assertTrue(closure.complete);
	}

	@Test
	public void aResourceThatIsNoUnitIsWaitedFor() throws Exception {
		File a = unit(root, "A", uri("A"));
		index.add(files);
		Closure closure = index.closure(a, "import Diagram D from [\"http://some.diagram\"];\nimport DiagramShape S from [D:\"/shape\"];\n"
				+ "import DiagramShape S2 from [\"http://other.diagram\":\"/shape\"];\n");
		assertTrue(closure.complete);
		assertTrue(closure.uris.containsAll(Arrays.asList("http://some.diagram", "http://other.diagram")));
	}

	@Test
	public void whatIsNotUnderstoodIsNotComplete() throws Exception {
		File a = unit(root, "A", uri("A"));
		File without = unit(root, "Without", "model Without {}");
		index.add(files);
		assertFalse(index.closure(a, "import [UNKNOWN + \"x\"];\n").complete);
		assertFalse(index.closure(a, "import [\"http://not;closed\"];\n").complete);
		assertFalse("a unit whose URI is computed by the platform", index.closure(without, "").complete);
		assertTrue(index.closure(a, "import java.util.List;\n").complete);
	}

	@Test
	public void unitsOfOneURIStayInTheirOrder() throws Exception {
		File a = unit(root, "A", uri("A"));
		File copy = unit(new File(root, "copy"), "A", uri("A"));
		File b = unit(root, "B", uri("B"));
		index.add(files);
		assertFalse(index.closure(a, "").complete);
		assertFalse(index.closure(copy, "").complete);
		assertFalse("imports it", index.closure(b, "import [\"" + BASE + "A.fml\"];").complete);
		assertTrue(index.closure(b, "").complete);
		assertTrue(index.holdsDuplicates(files));
		assertFalse(index.holdsDuplicates(Collections.singletonList(b.getParentFile())));
	}
}
