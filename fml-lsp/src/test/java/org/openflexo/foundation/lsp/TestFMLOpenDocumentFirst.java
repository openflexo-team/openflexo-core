package org.openflexo.foundation.lsp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.services.LanguageClient;
import org.junit.After;
import org.junit.Test;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.lsp.server.providers.CompletionProvider;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;
import org.openflexo.foundation.lsp.workspace.WorkspaceResourceCenter;
import org.openflexo.foundation.resource.DirectoryResourceCenter;
import org.openflexo.foundation.resource.FlexoResourceCenterService;

/**
 * CORE-F-45: the open document is analysed, and the requests on it answered, before the rest of the workspace is loaded; with the
 * diagnostics it would get after the load, or else after it.
 */
public class TestFMLOpenDocumentFirst {

	private static final String BASE = "http://openflexo.org/test/lsp/first/";
	private static final int OTHERS = 20;

	/** What the client got, and the state of the server then (the diagnostics are published from the model thread) */
	private static final class Published {
		private final String uri;
		private final List<Diagnostic> diagnostics;
		private final boolean loading;
		private final int units;

		private Published(String uri, List<Diagnostic> diagnostics, boolean loading, int units) {
			this.uri = uri;
			this.diagnostics = diagnostics;
			this.loading = loading;
			this.units = units;
		}
	}

	private final List<Published> published = new CopyOnWriteArrayList<>();
	private final FMLWorkspace workspace = new FMLWorkspace(new StandaloneFMLServiceManager(), 0);
	private CountDownLatch release;

	@After
	public void close() {
		workspace.close();
	}

	private static File folder(String name) throws Exception {
		return Files.createTempDirectory("fml-lsp-" + name).toFile();
	}

	private static String text(String name, String header, String body) {
		return header + "@URI(\"" + BASE + name + ".fml\")\n@Version(\"0.1\")\nmodel " + name + " {\n" + body + "}\n";
	}

	private static File unit(File folder, String name, String text) throws Exception {
		File directory = new File(folder, name + ".fml");
		directory.mkdirs();
		File file = new File(directory, name + ".fml");
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
		return file;
	}

	/** Units nobody needs, listed around the others whatever the order the disk gives */
	private static void others(File folder) throws Exception {
		for (int i = 0; i < OTHERS; i++) {
			String name = (i % 2 == 0 ? "A" : "Z") + "Other" + i + folder.getName().replaceAll("\\W", "");
			unit(folder, name, text(name, "", ""));
		}
	}

	private static String importing(String name) {
		return "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\nimport [\"" + BASE + name + ".fml\"];\n\n";
	}

	private static final String ITEM = "  concept Item {\n  }\n";
	private static final String USES_ITEM = "  Item item with ConceptInstance();\n";

	/** Hold the model thread, so that what is submitted next is all there when it starts */
	private void hold() throws Exception {
		workspace.connect(client());
		release = new CountDownLatch(1);
		CountDownLatch held = new CountDownLatch(1);
		new Thread(() -> {
			try {
				workspace.runInModelThread(() -> {
					held.countDown();
					try {
						release.await();
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
					}
				});
			} catch (Exception e) {
				// The workspace was closed
			}
		}).start();
		assertTrue(held.await(10, TimeUnit.SECONDS));
	}

	private void releaseAndWaitLoaded() throws Exception {
		release.countDown();
		workspace.waitLoaded(60, TimeUnit.SECONDS);
	}

	private int registeredUnits() {
		return (int) workspace.getServiceManager().getVirtualModelLibrary().getCompilationUnitResources().stream()
				.filter(r -> r.getURI() != null && r.getURI().startsWith(BASE)).count();
	}

	private List<Published> publishedFor(String uri) {
		List<Published> returned = new ArrayList<>();
		published.stream().filter(p -> p.uri.equals(uri)).forEach(returned::add);
		return returned;
	}

	private static void await(BooleanSupplier condition, String what) throws InterruptedException {
		long end = System.currentTimeMillis() + 20_000;
		while (!condition.getAsBoolean()) {
			assertTrue("Timed out waiting for " + what, System.currentTimeMillis() < end);
			Thread.sleep(20);
		}
	}

	private static boolean isError(Diagnostic diagnostic) {
		return diagnostic.getSeverity() == DiagnosticSeverity.Error;
	}

	private static List<Diagnostic> errors(List<Diagnostic> diagnostics) {
		return diagnostics.stream().filter(TestFMLOpenDocumentFirst::isError).collect(Collectors.toList());
	}

	@Test
	public void theOpenDocumentAndItsImportsComeFirst() throws Exception {
		File first = folder("first");
		File second = folder("second");
		others(first);
		others(second);
		String text = text("Importer", importing("Imported"), USES_ITEM);
		String uri = unit(second, "Importer", text).toURI().toString();
		unit(second, "Imported", text("Imported", importing("Deep"), ITEM));
		unit(second, "Deep", text("Deep", "", ""));

		hold();
		workspace.open(Arrays.asList(first, second));
		workspace.documentOpened(uri, text);
		CompletableFuture<Boolean> hover = workspace.query(uri, query -> workspace.isLoading());
		releaseAndWaitLoaded();

		assertTrue("a request on the document is answered during the load", hover.get(10, TimeUnit.SECONDS));
		await(() -> !publishedFor(uri).isEmpty(), "the diagnostics");
		Published early = publishedFor(uri).get(0);
		assertTrue(early.loading);
		assertEquals("only the document and its imports are loaded", 3, early.units);
		assertEquals(Collections.emptyList(), errors(early.diagnostics));

		// Analysed again after the load, with the same result: not published again
		workspace.runInModelThread(() -> {
		});
		workspace.runInModelThread(() -> {
		});
		assertEquals(1, publishedFor(uri).size());
		assertEquals("each unit is registered once", 2 * OTHERS + 3, registeredUnits());
	}

	/** An imported unit is in a folder loaded later: the document waits for it, and gets no false error */
	@Test
	public void anImportOfAnotherFolderIsWaitedFor() throws Exception {
		File first = folder("importer");
		File second = folder("imported");
		String text = text("Importer", importing("Imported"), USES_ITEM);
		String uri = unit(first, "Importer", text).toURI().toString();
		unit(second, "Imported", text("Imported", "", ITEM));

		hold();
		workspace.open(Arrays.asList(first, second));
		workspace.documentOpened(uri, text);
		releaseAndWaitLoaded();
		await(() -> !publishedFor(uri).isEmpty(), "the diagnostics");
		for (Published p : publishedFor(uri)) {
			assertEquals(Collections.emptyList(), errors(p.diagnostics));
			assertEquals(2, p.units);
		}
	}

	@Test
	public void aContainedUnitIsAnalysedFirstToo() throws Exception {
		File folder = folder("contained");
		others(folder);
		File container = unit(folder, "Container", text("Container", "", ""));
		String text = "model Contained {\n}\n";
		String uri = unit(container.getParentFile(), "Contained", text).toURI().toString();

		hold();
		workspace.open(Collections.singletonList(folder));
		workspace.documentOpened(uri, text);
		releaseAndWaitLoaded();
		await(() -> !publishedFor(uri).isEmpty(), "the diagnostics");
		assertTrue(publishedFor(uri).get(0).loading);
		assertTrue(publishedFor(uri).get(0).units <= 2);
	}

	/** An import nobody knows: the error is only shown once the whole workspace is loaded */
	@Test
	public void aMissingImportIsReportedAfterTheLoad() throws Exception {
		File folder = folder("missing");
		others(folder);
		String text = text("Importer", importing("Nowhere"), USES_ITEM);
		String uri = unit(folder, "Importer", text).toURI().toString();

		hold();
		workspace.open(Collections.singletonList(folder));
		workspace.documentOpened(uri, text);
		CompletableFuture<Boolean> hover = workspace.query(uri, query -> workspace.isLoading());
		releaseAndWaitLoaded();
		await(() -> !publishedFor(uri).isEmpty(), "the diagnostics");
		assertFalse(publishedFor(uri).get(0).loading);
		assertFalse(errors(publishedFor(uri).get(0).diagnostics).isEmpty());
		assertFalse(hover.get(10, TimeUnit.SECONDS));
	}

	/** Two units with one URI: the platform keeps the last one loaded, which an open document must not change */
	@Test
	public void theUnitKeptAmongTwoOfOneURIDoesNotChange() throws Exception {
		File first = folder("one");
		File second = folder("two");
		String text = text("Twice", "", "");
		File inFirst = unit(first, "Twice", text);
		File inSecond = unit(second, "Twice", text);
		others(second);

		for (File open : Arrays.asList(inFirst, inSecond)) {
			FMLWorkspace other = new FMLWorkspace(new StandaloneFMLServiceManager(), 0);
			CountDownLatch blocked = new CountDownLatch(1);
			Thread holder = new Thread(() -> {
				try {
					other.runInModelThread(() -> {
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
			other.open(Arrays.asList(first, second));
			other.documentOpened(open.toURI().toString(), text);
			blocked.countDown();
			other.waitLoaded(60, TimeUnit.SECONDS);
			CompilationUnitResource[] kept = new CompilationUnitResource[1];
			other.runInModelThread(
					() -> kept[0] = other.getServiceManager().getVirtualModelLibrary().getCompilationUnitResource(BASE + "Twice.fml"));
			assertNotNull(kept[0]);
			assertTrue("opened " + open, FMLWorkspace.fileURIOf(kept[0]).contains(second.getName()));
			other.close();
		}
	}

	/** Folders added during a load wait for its end; the document that was waiting for them is then analysed */
	@Test
	public void foldersAddedDuringALoadWaitForItsEnd() throws Exception {
		File first = folder("importer");
		File second = folder("imported");
		others(first);
		String text = text("Importer", importing("Imported"), USES_ITEM);
		String uri = unit(first, "Importer", text).toURI().toString();
		unit(second, "Imported", text("Imported", "", ITEM));

		hold();
		workspace.open(Collections.singletonList(first));
		workspace.foldersChanged(Collections.singletonList(second), Collections.singletonList(first));
		workspace.foldersChanged(Collections.singletonList(first), Collections.emptyList());
		workspace.documentOpened(uri, text);
		releaseAndWaitLoaded();
		await(() -> !workspace.isLoading(), "the folders");
		await(() -> !publishedFor(uri).isEmpty(), "the diagnostics");
		await(() -> publishedFor(uri).get(publishedFor(uri).size() - 1).diagnostics.stream().noneMatch(TestFMLOpenDocumentFirst::isError), "the errors to disappear");
		workspace.runInModelThread(() -> assertEquals(OTHERS + 2, registeredUnits()));
	}

	/** Another resource center, that of a jar for instance, already gives a unit of the same URI: the open one waits for its own */
	@Test
	public void aUnitKnownFromElsewhereIsAnalysed() throws Exception {
		File elsewhere = folder("elsewhere");
		File folder = folder("sources");
		unit(elsewhere, "Known", text("Known", "", ""));
		String text = text("Known", "", "  Unknown x with ConceptInstance();\n");
		String uri = unit(folder, "Known", text).toURI().toString();
		FlexoResourceCenterService centers = workspace.getServiceManager().getResourceCenterService();
		centers.addToResourceCenters(DirectoryResourceCenter.instanciateNewDirectoryResourceCenter(elsewhere, centers));

		hold();
		workspace.open(Collections.singletonList(folder));
		workspace.documentOpened(uri, text);
		releaseAndWaitLoaded();
		await(() -> !publishedFor(uri).isEmpty(), "the diagnostics");
		assertTrue(workspace.isAnalysed(uri));
		assertFalse(publishedFor(uri).get(0).diagnostics.isEmpty());
	}

	@Test
	public void aRequestIsAnsweredWhenTheServerCloses() throws Exception {
		hold();
		CompletableFuture<Boolean> hover = workspace.query("file:///A.fml/A.fml", query -> true);
		workspace.close();
		assertNull(hover.get(10, TimeUnit.SECONDS));
	}

	/** A document already analysed, while folders load: the model is asked, but not for long */
	@Test
	public void aCompletionWaitsForTheModelForAShortTimeOnly() throws Exception {
		File first = folder("completion");
		String text = text("A", "", "");
		String uri = unit(first, "A", text).toURI().toString();
		workspace.connect(client());
		workspace.open(Collections.singletonList(first));
		workspace.documentOpened(uri, text);
		workspace.waitLoaded(60, TimeUnit.SECONDS);
		await(() -> workspace.isAnalysed(uri), "the analysis");

		hold();
		workspace.foldersChanged(Collections.singletonList(folder("late")), Collections.emptyList());
		assertTrue(workspace.isLoading());
		CompletionParams params = new CompletionParams(new TextDocumentIdentifier(uri), new Position(3, 0));
		Either<List<CompletionItem>, CompletionList> answer = new CompletionProvider(workspace)
				.provide(params, Collections.singletonMap(uri, text)).get(10, TimeUnit.SECONDS);
		assertTrue(answer.isRight() && answer.getRight().isIncomplete());
		assertFalse(answer.getRight().getItems().isEmpty());
		release.countDown();
	}

	/** Each file is given once, those asked for first before their turn, also when they are asked for in the middle */
	@Test
	public void eachFileIsGivenOnce() throws Exception {
		File folder = folder("iterator");
		others(folder);
		WorkspaceResourceCenter center = WorkspaceResourceCenter.newInstance(folder,
				new StandaloneFMLServiceManager().getResourceCenterService());
		List<File> files = center.prepareLoad();
		List<File> first = new ArrayList<>();
		int[] pauses = new int[1];
		WorkspaceResourceCenter.LoadSchedule schedule = new WorkspaceResourceCenter.LoadSchedule() {
			@Override
			public void betweenFiles(boolean afterFirst) {
				pauses[0]++;
			}

			@Override
			public List<File> first() {
				return first;
			}
		};
		File last = files.get(files.size() - 1);
		File beforeLast = files.get(files.size() - 2);
		center.load(() -> {
			List<File> given = new ArrayList<>();
			first.add(last);
			first.add(new File("/not/there"));
			for (Iterator<File> it = center.iterator(); it.hasNext();) {
				given.add(it.next());
				if (given.size() == 3) {
					first.add(files.get(0));
					first.add(beforeLast);
					// An adapter activated by this file explores the folder: the load is not interrupted meanwhile
					int before = pauses[0];
					List<File> nested = new ArrayList<>();
					center.iterator().forEachRemaining(nested::add);
					assertEquals(files, nested);
					assertEquals(before, pauses[0]);
				}
			}
			assertEquals(Arrays.asList(last, files.get(0), files.get(1), beforeLast, files.get(2)), given.subList(0, 5));
			assertEquals(files.size(), given.size());
			assertEquals(new HashSet<>(files), new HashSet<>(given));
			assertEquals(files.size() + 1, pauses[0]);
			// The next factory explores the folder in turn, and is interrupted too
			assertEquals(last, center.iterator().next());
		}, schedule);
	}

	private LanguageClient client() {
		return new LanguageClient() {
			@Override
			public void publishDiagnostics(PublishDiagnosticsParams params) {
				published.add(new Published(params.getUri(), params.getDiagnostics(), workspace.isLoading(), registeredUnits()));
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
}
