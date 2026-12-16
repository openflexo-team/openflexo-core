package org.openflexo.foundation.lsp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.Test;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;

/**
 * CORE-F-35, phase 1: repeated analyses of a document leave nothing behind. A new validation report at each analysis left its listeners on
 * every object of the unit, and every edit of every analysis piled up in one undo recording that was never closed.
 */
public class TestFMLWorkspaceAnalyses {

	private static final String HEADER = "@URI(\"http://openflexo.org/test/lsp/B.fml\")\n@Version(\"0.1\")\n";
	private static final String TEXT_1 = HEADER + "model B {\n  String name;\n  concept C {\n    int x;\n  }\n}\n";
	private static final String TEXT_2 = HEADER + "model B {\n  String name;\n  String other;\n  concept C {\n    int x;\n  }\n}\n";

	@Test
	public void repeatedAnalysesLeaveNothingBehind() throws Exception {
		Path workspaceDir = Files.createTempDirectory("fml-lsp-workspace");
		File unitDir = new File(workspaceDir.toFile(), "B.fml");
		unitDir.mkdirs();
		File unitFile = new File(unitDir, "B.fml");
		Files.write(unitFile.toPath(), TEXT_1.getBytes(StandardCharsets.UTF_8));
		String uri = unitFile.toURI().toString();

		FMLWorkspace workspace = new FMLWorkspace(0);
		workspace.open(Collections.singletonList(workspaceDir.toFile()));
		workspace.waitLoaded(60, TimeUnit.SECONDS);

		AtomicReference<CompilationUnitResource> resource = new AtomicReference<>();
		workspace.runInModelThread(() -> {
			try {
				resource.set(workspace.findResource(uri));
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
		assertNotNull(resource.get());

		workspace.documentOpened(uri, TEXT_1);
		AtomicInteger listenersAfterTwo = new AtomicInteger();
		for (int i = 1; i <= 10; i++) {
			workspace.documentChanged(uri, i % 2 == 0 ? TEXT_1 : TEXT_2);
			// The analysis runs in the model thread: this waits for it
			workspace.runInModelThread(() -> {
			});
			if (i == 2) {
				workspace.runInModelThread(() -> listenersAfterTwo.set(listenerCount(resource.get())));
			}
		}
		AtomicInteger listenersAfterTen = new AtomicInteger();
		workspace.runInModelThread(() -> listenersAfterTen.set(listenerCount(resource.get())));
		assertTrue(listenersAfterTwo.get() > 0);
		assertEquals("listeners pile up on the unit at each analysis", listenersAfterTwo.get(), listenersAfterTen.get());

		// No undo recording was opened by the analyses
		assertNull(workspace.getServiceManager().getEditingContext().getUndoManager().getCurrentEdition());

		// Closing the document releases its validation report, which stops listening to the unit
		workspace.documentClosed(uri);
		AtomicInteger listenersAfterClose = new AtomicInteger();
		workspace.runInModelThread(() -> listenersAfterClose.set(listenerCount(resource.get())));
		assertTrue("closing did not release the listeners of the validation report", listenersAfterClose.get() < listenersAfterTen.get());
	}

	private static int listenerCount(CompilationUnitResource resource) {
		return resource.getCompilationUnit().getPropertyChangeSupport().getPropertyChangeListeners().length;
	}
}
