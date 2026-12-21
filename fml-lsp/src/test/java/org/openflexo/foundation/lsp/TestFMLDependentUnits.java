package org.openflexo.foundation.lsp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.eclipse.lsp4j.ClientCapabilities;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidChangeWatchedFilesCapabilities;
import org.eclipse.lsp4j.DidChangeWatchedFilesParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.FileChangeType;
import org.eclipse.lsp4j.FileEvent;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializedParams;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Registration;
import org.eclipse.lsp4j.RegistrationParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.TextDocumentContentChangeEvent;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.VersionedTextDocumentIdentifier;
import org.eclipse.lsp4j.WorkspaceClientCapabilities;
import org.eclipse.lsp4j.WorkspaceFolder;
import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.eclipse.lsp4j.launch.LSPLauncher;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageServer;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.openflexo.foundation.lsp.server.FMLLanguageServer;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;
import org.openflexo.test.OrderedRunner;
import org.openflexo.test.TestOrder;

/**
 * CORE-F-35, phase 2: several units. {@code A} imports {@code B} and types a role with its concept {@code Item}; when the model of {@code B} changes (its
 * buffer, its closing, its file on the disk), the diagnostics of {@code A}, open in the editor, follow.
 * Renaming the concept {@code Item} of {@code B} makes the type {@code Item} of {@code A} unresolved.
 */
@RunWith(OrderedRunner.class)
public class TestFMLDependentUnits {

	private static final String B_URI = "http://openflexo.org/test/lsp/B.fml";
	private static final String B_TEXT = "@URI(\"" + B_URI + "\")\n@Version(\"0.1\")\nmodel B {\n  concept Item {\n  }\n}\n";
	private static final String B_RENAMED = "@URI(\"" + B_URI + "\")\n@Version(\"0.1\")\nmodel B {\n  concept Other {\n  }\n}\n";
	private static final String A_TEXT = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\nimport [\"" + B_URI + "\"];\n\n"
			+ "@URI(\"http://openflexo.org/test/lsp/A.fml\")\n@Version(\"0.1\")\nmodel A {\n  Item item with ConceptInstance();\n}\n";

	private static File bDir;
	private static File bFile;
	private static String aUri;
	private static String bUri;
	private static LanguageServer remote;
	private static FMLWorkspace workspace;
	private static final LinkedBlockingQueue<PublishDiagnosticsParams> published = new LinkedBlockingQueue<>();
	private static final List<Registration> registrations = Collections.synchronizedList(new ArrayList<>());
	private static int version = 1;

	@BeforeClass
	public static void startServer() throws Exception {
		Path workspaceDir = Files.createTempDirectory("fml-lsp-dependents");
		aUri = write(workspaceDir.toFile(), "A", A_TEXT).toURI().toString();
		bFile = write(workspaceDir.toFile(), "B", B_TEXT);
		bDir = bFile.getParentFile();
		bUri = bFile.toURI().toString();

		PipedInputStream serverIn = new PipedInputStream();
		PipedOutputStream clientOut = new PipedOutputStream(serverIn);
		PipedInputStream clientIn = new PipedInputStream();
		PipedOutputStream serverOut = new PipedOutputStream(clientIn);
		LSPService service = FMLLanguageServerLauncher.startStandaloneServer(LSPTransport.stdio(serverIn, serverOut), 0);
		workspace = service.getWorkspace();
		Launcher<LanguageServer> clientLauncher = LSPLauncher.createClientLauncher(new RecordingClient(), clientIn, clientOut);
		remote = clientLauncher.getRemoteProxy();
		clientLauncher.startListening();

		InitializeParams params = new InitializeParams();
		params.setWorkspaceFolders(Collections.singletonList(new WorkspaceFolder(workspaceDir.toUri().toString(), "workspace")));
		// A client that watches files on the request of the server, as VS Code and Emacs (eglot) do
		WorkspaceClientCapabilities workspaceCapabilities = new WorkspaceClientCapabilities();
		workspaceCapabilities.setDidChangeWatchedFiles(new DidChangeWatchedFilesCapabilities(true));
		ClientCapabilities capabilities = new ClientCapabilities();
		capabilities.setWorkspace(workspaceCapabilities);
		params.setCapabilities(capabilities);
		remote.initialize(params).get(10, TimeUnit.SECONDS);
		remote.initialized(new InitializedParams());
		workspace.waitLoaded(60, TimeUnit.SECONDS);
	}

	private static File write(File workspaceDir, String name, String text) throws Exception {
		File dir = new File(workspaceDir, name + ".fml");
		dir.mkdirs();
		File file = new File(dir, name + ".fml");
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
		return file;
	}

	/** Wait until the diagnostics published for a document satisfy a predicate; fail after 60 s */
	private static List<Diagnostic> awaitDiagnostics(String uri, Predicate<List<Diagnostic>> predicate, String what) throws Exception {
		long deadline = System.currentTimeMillis() + 60_000;
		List<Diagnostic> last = null;
		while (System.currentTimeMillis() < deadline) {
			PublishDiagnosticsParams params = published.poll(1, TimeUnit.SECONDS);
			if (params != null && params.getUri().equals(uri)) {
				last = params.getDiagnostics();
				if (predicate.test(last)) {
					return last;
				}
			}
		}
		throw new AssertionError("timed out waiting for " + what + "; last diagnostics: " + last);
	}

	private static List<Diagnostic> errors(List<Diagnostic> diagnostics) {
		return diagnostics.stream().filter(d -> d.getSeverity() == DiagnosticSeverity.Error).collect(Collectors.toList());
	}

	/**
	 * The role of A typed with a concept that B no longer has: FML leaves its type undefined, which the validation reports as a warning on
	 * the role (line 7)
	 */
	private static boolean typeUnresolved(Diagnostic d) {
		return d.getRange().getStart().getLine() == 7 && d.getMessage().contains("should have a type");
	}

	private static final Predicate<List<Diagnostic>> NO_ERROR = d -> errors(d).isEmpty()
			&& d.stream().noneMatch(TestFMLDependentUnits::typeUnresolved);
	private static final Predicate<List<Diagnostic>> B_UNRESOLVED = d -> d.stream().anyMatch(TestFMLDependentUnits::typeUnresolved);

	private static void change(String uri, String text) {
		version++;
		remote.getTextDocumentService().didChange(new DidChangeTextDocumentParams(new VersionedTextDocumentIdentifier(uri, version),
				Collections.singletonList(new TextDocumentContentChangeEvent(text))));
	}

	private static void fileEvent(File file, FileChangeType type) {
		remote.getWorkspaceService().didChangeWatchedFiles(
				new DidChangeWatchedFilesParams(Collections.singletonList(new FileEvent(file.toURI().toString(), type))));
	}

	@Test
	@TestOrder(1)
	public void theServerAsksForTheEventsOfTheFMLUnits() throws Exception {
		long deadline = System.currentTimeMillis() + 10_000;
		while (registrations.isEmpty() && System.currentTimeMillis() < deadline) {
			Thread.sleep(100);
		}
		assertEquals(1, registrations.size());
		assertEquals("workspace/didChangeWatchedFiles", registrations.get(0).getMethod());
		String options = registrations.get(0).getRegisterOptions().toString();
		assertTrue(options, options.contains(FMLLanguageServer.WATCHED_FILES));
	}

	@Test
	@TestOrder(2)
	public void bothUnitsOpenWithoutError() throws Exception {
		published.clear();
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(aUri, "fml", version, A_TEXT)));
		awaitDiagnostics(aUri, NO_ERROR, "A without error");
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(bUri, "fml", version, B_TEXT)));
		awaitDiagnostics(bUri, NO_ERROR, "B without error");
	}

	@Test
	@TestOrder(3)
	public void anEditOfTheBufferOfBIsSeenByA() throws Exception {
		published.clear();
		change(bUri, B_RENAMED);
		awaitDiagnostics(aUri, B_UNRESOLVED, "the error of A once B is renamed in its buffer");
		change(bUri, B_TEXT);
		awaitDiagnostics(aUri, NO_ERROR, "A without error once B is restored");
	}

	@Test
	@TestOrder(4)
	public void closingBWithoutSavingGivesATheDiskVersion() throws Exception {
		published.clear();
		change(bUri, B_RENAMED);
		awaitDiagnostics(aUri, B_UNRESOLVED, "the error of A once B is renamed in its buffer");
		remote.getTextDocumentService().didClose(new DidCloseTextDocumentParams(new TextDocumentIdentifier(bUri)));
		awaitDiagnostics(aUri, NO_ERROR, "A without error once B is closed unsaved");
		assertEquals(B_TEXT, new String(Files.readAllBytes(bFile.toPath()), StandardCharsets.UTF_8));
	}

	@Test
	@TestOrder(5)
	public void aChangeOfTheFileOfBIsSeenByA() throws Exception {
		published.clear();
		Files.write(bFile.toPath(), B_RENAMED.getBytes(StandardCharsets.UTF_8));
		fileEvent(bFile, FileChangeType.Changed);
		awaitDiagnostics(aUri, B_UNRESOLVED, "the error of A once the file of B is renamed");
		Files.write(bFile.toPath(), B_TEXT.getBytes(StandardCharsets.UTF_8));
		fileEvent(bFile, FileChangeType.Changed);
		awaitDiagnostics(aUri, NO_ERROR, "A without error once the file of B is restored");
	}

	/**
	 * A unit created on the disk is added to its resource center: a role of A typed with its concept, unresolved before, resolves. (A
	 * deletion is not tested: the platform does not remove the resource of a deleted file, CORE-D-111.)
	 */
	@Test
	@TestOrder(6)
	public void aUnitCreatedOnTheDiskIsSeenByA() throws Exception {
		String cUri = "http://openflexo.org/test/lsp/C.fml";
		String aWithC = A_TEXT.replace("import [\"" + B_URI + "\"];", "import [\"" + B_URI + "\"];\nimport [\"" + cUri + "\"];")
				.replace("model A {\n  Item item with ConceptInstance();", "model A {\n  Item item with ConceptInstance();\n  Thing thing with ConceptInstance();");
		published.clear();
		change(aUri, aWithC);
		awaitDiagnostics(aUri, d -> d.stream().anyMatch(x -> x.getRange().getStart().getLine() == 9 && x.getMessage().contains("should have a type")),
				"the unresolved type of A before C exists");
		File cFile = write(bDir.getParentFile(), "C",
				"@URI(\"" + cUri + "\")\n@Version(\"0.1\")\nmodel C {\n  concept Thing {\n  }\n}\n");
		fileEvent(cFile, FileChangeType.Created);
		awaitDiagnostics(aUri, d -> d.stream().noneMatch(x -> x.getMessage().contains("should have a type")) && errors(d).isEmpty(),
				"A without unresolved type once C is created");
	}

	/**
	 * A unit replaced on the disk (deleted, then created again, as git or a copy do) is seen: the deletion is ignored (CORE-D-111), the
	 * creation of a unit whose resource is still there is a change
	 */
	@Test
	@TestOrder(7)
	public void aUnitReplacedOnTheDiskIsSeenByA() throws Exception {
		published.clear();
		change(aUri, A_TEXT);
		awaitDiagnostics(aUri, NO_ERROR, "A without error");
		replaceB(B_RENAMED);
		awaitDiagnostics(aUri, B_UNRESOLVED, "the unresolved type of A once B is replaced on the disk");
		replaceB(B_TEXT);
		awaitDiagnostics(aUri, NO_ERROR, "A without error once B is replaced again");
	}

	private static void replaceB(String text) throws Exception {
		Files.delete(bFile.toPath());
		Files.delete(bDir.toPath());
		bFile = write(bDir.getParentFile(), "B", text);
		remote.getWorkspaceService().didChangeWatchedFiles(new DidChangeWatchedFilesParams(java.util.Arrays.asList(
				new FileEvent(bDir.toURI().toString(), FileChangeType.Deleted), new FileEvent(bDir.toURI().toString(), FileChangeType.Created))));
	}

	/**
	 * A unit loaded through the import of another (C, created in test 6, imported by A, never opened) is not marked modified when it is
	 * opened with the text of its file
	 */
	@Test
	@TestOrder(8)
	public void openingAUnitLoadedThroughAnImportDoesNotModifyIt() throws Exception {
		File cFile = new File(new File(bDir.getParentFile(), "C.fml"), "C.fml");
		String cUri = cFile.toURI().toString();
		String cText = new String(Files.readAllBytes(cFile.toPath()), StandardCharsets.UTF_8);
		published.clear();
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(cUri, "fml", version, cText)));
		awaitDiagnostics(cUri, d -> true, "the diagnostics of C");
		assertFalse("opening C, loaded through the import of A, marked it modified", isModified(cUri));
		remote.getTextDocumentService().didClose(new DidCloseTextDocumentParams(new TextDocumentIdentifier(cUri)));
	}

	/**
	 * A unit opened, edited and closed without saving is its file again, and is not left modified
	 */
	@Test
	@TestOrder(9)
	public void aUnitClosedUnsavedIsNotLeftModified() throws Exception {
		published.clear();
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(bUri, "fml", version, B_TEXT)));
		awaitDiagnostics(bUri, d -> true, "the diagnostics of B");
		assertFalse("opening B marked it modified", isModified(bUri));
		change(bUri, B_RENAMED);
		awaitDiagnostics(aUri, B_UNRESOLVED, "the unresolved type of A once B is renamed in its buffer");
		assertTrue(isModified(bUri));
		remote.getTextDocumentService().didClose(new DidCloseTextDocumentParams(new TextDocumentIdentifier(bUri)));
		awaitDiagnostics(aUri, NO_ERROR, "A without error once B is closed unsaved");
		assertFalse("B is its file again but is still modified", isModified(bUri));
	}

	private static boolean isModified(String uri) throws Exception {
		boolean[] modified = new boolean[1];
		workspace.runInModelThread(() -> {
			try {
				modified[0] = workspace.findResource(uri).isModified();
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
		return modified[0];
	}

	private static class RecordingClient implements LanguageClient {
		@Override
		public void telemetryEvent(Object object) {
		}

		@Override
		public void publishDiagnostics(PublishDiagnosticsParams diagnostics) {
			published.add(diagnostics);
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

		@Override
		public CompletableFuture<Void> registerCapability(RegistrationParams params) {
			registrations.addAll(params.getRegistrations());
			return CompletableFuture.completedFuture(null);
		}
	}
}
