package org.openflexo.foundation.lsp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.FileChangeType;
import org.eclipse.lsp4j.FileEvent;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.services.LanguageClient;

import org.junit.Test;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.lsp.server.providers.CompletionProvider;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;
import org.openflexo.foundation.lsp.workspace.WorkspaceResourceCenter;

/**
 * CORE-F-44: folders added to and removed from the workspace. CORE-F-39: the output folders of the build tools are not loaded.
 */
public class TestFMLWorkspaceFolders {

	private static String text(String name) {
		return "@URI(\"http://openflexo.org/test/lsp/folders/" + name + ".fml\")\n@Version(\"0.1\")\nmodel " + name + " {\n}\n";
	}

	private static File unit(File folder, String name) throws IOException {
		File directory = new File(folder, name + ".fml");
		directory.mkdirs();
		File file = new File(directory, name + ".fml");
		Files.write(file.toPath(), text(name).getBytes(StandardCharsets.UTF_8));
		return file;
	}

	private static File folder(String name) throws IOException {
		return Files.createTempDirectory("fml-lsp-" + name).toFile();
	}

	private static CompilationUnitResource resource(FMLWorkspace workspace, File unit) throws Exception {
		AtomicReference<CompilationUnitResource> resource = new AtomicReference<>();
		workspace.runInModelThread(() -> {
			try {
				resource.set(workspace.findResource(unit.toURI().toString()));
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
		});
		return resource.get();
	}

	/** The number of units of the workspace folders whose URI is that of a unit of this test */
	private static int units(FMLWorkspace workspace) throws Exception {
		AtomicInteger count = new AtomicInteger();
		workspace.runInModelThread(() -> count.set((int) workspace.getServiceManager().getVirtualModelLibrary().getCompilationUnitResources()
				.stream().filter(r -> r.getURI() != null && r.getURI().startsWith("http://openflexo.org/test/lsp/folders/")).count()));
		return count.get();
	}

	@Test
	public void foldersAreAddedAndRemoved() throws Exception {
		File first = folder("first");
		File second = folder("second");
		File a = unit(first, "A");
		File b = unit(second, "B");

		FMLWorkspace workspace = new FMLWorkspace(new StandaloneFMLServiceManager(), 0);
		workspace.open(Collections.singletonList(first));
		workspace.waitLoaded(60, TimeUnit.SECONDS);
		assertNotNull(resource(workspace, a));
		assertNull(resource(workspace, b));

		workspace.foldersChanged(Collections.singletonList(second), Collections.emptyList());
		assertNotNull(resource(workspace, b));

		workspace.foldersChanged(Collections.emptyList(), Collections.singletonList(second));
		assertNull(resource(workspace, b));
		assertNotNull(resource(workspace, a));

		// The same folder again: its units come back
		workspace.foldersChanged(Collections.singletonList(second), Collections.emptyList());
		assertNotNull(resource(workspace, b));
		assertEquals(2, units(workspace));
		workspace.close();
	}

	/** A unit in two folders, one nested in the other: removing either one keeps it, whichever registered it */
	@Test
	public void removingAnOverlappingFolderKeepsTheUnits() throws Exception {
		File parent = folder("parent");
		File child = new File(parent, "child");
		File a = unit(child, "Nested");
		for (List<File> folders : Arrays.asList(Arrays.asList(parent, child), Arrays.asList(child, parent))) {
			for (File removed : folders) {
				FMLWorkspace workspace = new FMLWorkspace(new StandaloneFMLServiceManager(), 0);
				workspace.open(folders);
				workspace.waitLoaded(60, TimeUnit.SECONDS);
				workspace.foldersChanged(Collections.emptyList(), Collections.singletonList(removed));
				assertNotNull("opened " + folders + ", removed " + removed, resource(workspace, a));
				workspace.close();
			}
		}
	}

	/** A completion asked while the workspace loads is answered from the text, without waiting for the load */
	@Test
	public void completionDoesNotWaitForTheLoad() throws Exception {
		File first = folder("loading");
		File a = unit(first, "A");
		FMLWorkspace workspace = new FMLWorkspace(new StandaloneFMLServiceManager(), 0);
		CountDownLatch held = new CountDownLatch(1);
		CountDownLatch blocked = new CountDownLatch(1);
		// The model thread is held, so that the load submitted next cannot end before the request is answered
		Thread holder = new Thread(() -> {
			try {
				workspace.runInModelThread(() -> {
					held.countDown();
					try {
						blocked.await();
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
					}
				});
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
		holder.start();
		assertTrue(held.await(10, TimeUnit.SECONDS));
		workspace.open(Collections.singletonList(first));
		assertTrue(workspace.isLoading());

		String uri = a.toURI().toString();
		CompletionParams params = new CompletionParams(new TextDocumentIdentifier(uri), new Position(3, 0));
		Either<List<CompletionItem>, CompletionList> answer = new CompletionProvider(workspace)
				.provide(params, Collections.singletonMap(uri, text("A"))).get(10, TimeUnit.SECONDS);
		assertTrue(answer.isRight() && answer.getRight().isIncomplete());
		assertFalse(answer.getRight().getItems().isEmpty());

		blocked.countDown();
		holder.join();
		workspace.waitLoaded(60, TimeUnit.SECONDS);
		assertFalse(workspace.isLoading());
		workspace.close();
	}

	private static final String B_URI = "http://openflexo.org/test/lsp/folders/Late.fml";
	private static final String IMPORTER = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\nimport [\"" + B_URI
			+ "\"];\n\n@URI(\"http://openflexo.org/test/lsp/folders/Importer.fml\")\n@Version(\"0.1\")\nmodel Importer {\n"
			+ "  Item item with ConceptInstance();\n}\n";

	/** A unit of a folder added after the importer was analysed, the importer sees it */
	@Test
	public void aUnitOfAFolderAddedLaterIsSeen() throws Exception {
		File first = folder("importer");
		File second = folder("imported");
		File importer = unit(first, "Importer");
		Files.write(importer.toPath(), IMPORTER.getBytes(StandardCharsets.UTF_8));

		FMLWorkspace workspace = new FMLWorkspace(new StandaloneFMLServiceManager(), 0);
		Map<String, List<Diagnostic>> published = new ConcurrentHashMap<>();
		workspace.connect(client(published));
		workspace.open(Collections.singletonList(first));
		workspace.waitLoaded(60, TimeUnit.SECONDS);
		String uri = importer.toURI().toString();
		workspace.documentOpened(uri, IMPORTER);
		await(() -> published.containsKey(uri) && !errors(published.get(uri)).isEmpty(), "the errors of the missing import");

		// As Eclipse does for a new project: the folder first, then its unit
		workspace.foldersChanged(Collections.singletonList(second), Collections.emptyList());
		File late = unit(second, "Late");
		Files.write(late.toPath(), text("Late").replace("{\n", "{\n  concept Item {\n  }\n").getBytes(StandardCharsets.UTF_8));
		workspace.filesChanged(Collections.singletonList(new FileEvent(late.toURI().toString(), FileChangeType.Created)));
		await(() -> errors(published.get(uri)).isEmpty(), "the errors to disappear");

		workspace.close();
	}

	/** The unit, loaded through the import and never opened, is changed on the disk just after: the importer must follow */
	@Test
	public void aChangeOfAUnitNeverOpenedIsSeen() throws Exception {
		File first = folder("importer");
		File second = folder("imported");
		File importer = unit(first, "Importer");
		Files.write(importer.toPath(), IMPORTER.getBytes(StandardCharsets.UTF_8));

		FMLWorkspace workspace = new FMLWorkspace(new StandaloneFMLServiceManager(), 0);
		Map<String, List<Diagnostic>> published = new ConcurrentHashMap<>();
		workspace.connect(client(published));
		workspace.open(Collections.singletonList(first));
		workspace.waitLoaded(60, TimeUnit.SECONDS);
		String uri = importer.toURI().toString();
		workspace.documentOpened(uri, IMPORTER);
		await(() -> published.containsKey(uri) && !errors(published.get(uri)).isEmpty(), "the errors of the missing import");

		// As Eclipse does for a new project: the folder first, then its unit
		workspace.foldersChanged(Collections.singletonList(second), Collections.emptyList());
		File late = unit(second, "Late");
		Files.write(late.toPath(), text("Late").replace("{\n", "{\n  concept Item {\n  }\n").getBytes(StandardCharsets.UTF_8));
		workspace.filesChanged(Collections.singletonList(new FileEvent(late.toURI().toString(), FileChangeType.Created)));
		await(() -> errors(published.get(uri)).isEmpty(), "the errors to disappear");

		Files.write(late.toPath(), text("Late").replace("{\n", "{\n  concept Other {\n  }\n").getBytes(StandardCharsets.UTF_8));
		workspace.filesChanged(Collections.singletonList(new FileEvent(late.toURI().toString(), FileChangeType.Changed)));
		// A type that does not resolve any more is reported by a warning
		await(() -> published.get(uri).stream().anyMatch(d -> d.getMessage().contains("should have a type")),
				"the unresolved type of the renamed concept");
		workspace.close();
	}

	private static List<Diagnostic> errors(List<Diagnostic> diagnostics) {
		return diagnostics.stream().filter(d -> d.getSeverity() == DiagnosticSeverity.Error).collect(Collectors.toList());
	}

	private static void await(BooleanSupplier condition, String what) throws InterruptedException {
		long end = System.currentTimeMillis() + 20_000;
		while (!condition.getAsBoolean()) {
			assertTrue("Timed out waiting for " + what, System.currentTimeMillis() < end);
			Thread.sleep(50);
		}
	}

	private static LanguageClient client(Map<String, List<Diagnostic>> published) {
		return new LanguageClient() {
			@Override
			public void publishDiagnostics(PublishDiagnosticsParams params) {
				published.put(params.getUri(), params.getDiagnostics());
			}

			@Override
			public void telemetryEvent(Object object) {
			}

			@Override
			public void showMessage(MessageParams messageParams) {
			}

			@Override
			public CompletableFuture<MessageActionItem> showMessageRequest(ShowMessageRequestParams requestParams) {
				return CompletableFuture.completedFuture(null);
			}

			@Override
			public void logMessage(MessageParams message) {
			}
		};
	}

	@Test
	public void buildOutputFoldersAreNotLoaded() throws Exception {
		File root = folder("outputs");
		File source = unit(new File(root, "eclipse/src"), "A");
		File binCopy = unit(new File(root, "eclipse/bin/main"), "A");
		Files.write(new File(root, "eclipse/.classpath").toPath(),
				("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<classpath>\n <classpathentry kind=\"src\" path=\"src\" output=\"bin/main\"/>\n"
						+ " <classpathentry kind=\"output\" path=\"bin/default\"/>\n</classpath>\n").getBytes(StandardCharsets.UTF_8));
		File gradleCopy = unit(new File(root, "gradle/build/resources"), "B");
		new File(root, "gradle/build.gradle").createNewFile();
		File mavenCopy = unit(new File(root, "maven/target/classes"), "C");
		new File(root, "maven/pom.xml").createNewFile();
		File hiddenCopy = unit(new File(root, ".worktree/src"), "D");
		File nodeCopy = unit(new File(root, "node_modules/some"), "D");
		// A folder named build beside no build file is an ordinary folder
		File notAnOutput = unit(new File(root, "other/build"), "D");

		FMLWorkspace workspace = new FMLWorkspace(new StandaloneFMLServiceManager(), 0);
		workspace.open(Arrays.asList(root));
		workspace.waitLoaded(60, TimeUnit.SECONDS);
		assertNotNull(resource(workspace, source));
		assertNull(resource(workspace, binCopy));
		assertNull(resource(workspace, gradleCopy));
		assertNull(resource(workspace, mavenCopy));
		assertNull(resource(workspace, hiddenCopy));
		assertNull(resource(workspace, nodeCopy));
		assertNotNull(resource(workspace, notAnOutput));
		assertEquals(2, units(workspace));
		workspace.close();
	}

	/** The rule is asked to the disk again once the folder is loaded: a unit and a .classpath created later are seen */
	@Test
	public void theDiskIsReadAgainAfterTheLoad() throws Exception {
		File root = folder("hidden").toPath().resolve(".hidden").toFile();
		File a = unit(root, "A");
		FMLWorkspace workspace = new FMLWorkspace(new StandaloneFMLServiceManager(), 0);
		workspace.open(Collections.singletonList(root));
		workspace.waitLoaded(60, TimeUnit.SECONDS);
		assertNotNull("the root is loaded, hidden or not", resource(workspace, a));

		File b = unit(new File(root, "src"), "B");
		File copy = unit(new File(root, "out"), "C");
		Files.write(new File(root, ".classpath").toPath(),
				"<classpath><classpathentry kind=\"output\" path=\"out\"/></classpath>".getBytes(StandardCharsets.UTF_8));
		workspace.filesChanged(Arrays.asList(new FileEvent(b.toURI().toString(), FileChangeType.Created),
				new FileEvent(copy.toURI().toString(), FileChangeType.Created)));
		assertNotNull(resource(workspace, b));
		assertNull(resource(workspace, copy));
		workspace.close();
	}

	private static boolean lists(WorkspaceResourceCenter center, File file) {
		for (File f : center) {
			if (f.equals(file)) {
				return true;
			}
		}
		return false;
	}

	/** The files are listed once during a load, nested or not, and again after it, even when it fails */
	@Test
	public void theFilesAreListedOncePerLoad() throws Exception {
		File root = folder("listing");
		File a = unit(root, "A");
		WorkspaceResourceCenter center = WorkspaceResourceCenter.newInstance(root,
				new StandaloneFMLServiceManager().getResourceCenterService());
		AtomicReference<File> late = new AtomicReference<>();
		try {
			center.load(() -> {
				assertTrue(lists(center, a));
				try {
					late.set(unit(root, "Late"));
				} catch (IOException e) {
					throw new RuntimeException(e);
				}
				center.load(() -> assertFalse(lists(center, late.get())));
				assertFalse(lists(center, late.get()));
				throw new IllegalStateException("the load fails");
			});
			fail("the failure of the load is lost");
		} catch (IllegalStateException e) {
			assertTrue(lists(center, late.get()));
		}
	}
}
