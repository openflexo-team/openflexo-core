package org.openflexo.foundation.lsp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.TextDocumentContentChangeEvent;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.VersionedTextDocumentIdentifier;
import org.eclipse.lsp4j.WorkspaceFolder;
import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.eclipse.lsp4j.launch.LSPLauncher;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageServer;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;
import org.openflexo.test.OrderedRunner;
import org.openflexo.test.TestOrder;

/**
 * CORE-F-35, phase 1: the standalone server analyses the FML documents open in the editor and publishes their diagnostics at the right
 * place, driven through the protocol the way an editor does. The workspace folder is a temporary directory holding one FML unit,
 * {@code A.fml/A.fml}; the edits are those of the editor buffer, never saved.
 */
@RunWith(OrderedRunner.class)
public class TestFMLDiagnostics {

	private static final String HEADER = "@URI(\"http://openflexo.org/test/lsp/A.fml\")\n@Version(\"0.1\")\n";
	private static final String TEXT_ON_DISK = HEADER + "model A {\n}\n";

	private static File unitFile;
	private static String uri;
	private static LanguageServer remote;
	private static final LinkedBlockingQueue<PublishDiagnosticsParams> published = new LinkedBlockingQueue<>();
	private static int version = 1;

	@BeforeClass
	public static void startServer() throws Exception {
		Path workspaceDir = Files.createTempDirectory("fml-lsp-workspace");
		File unitDir = new File(workspaceDir.toFile(), "A.fml");
		unitDir.mkdirs();
		unitFile = new File(unitDir, "A.fml");
		Files.write(unitFile.toPath(), TEXT_ON_DISK.getBytes(StandardCharsets.UTF_8));
		uri = unitFile.toURI().toString();

		PipedInputStream serverIn = new PipedInputStream();
		PipedOutputStream clientOut = new PipedOutputStream(serverIn);
		PipedInputStream clientIn = new PipedInputStream();
		PipedOutputStream serverOut = new PipedOutputStream(clientIn);
		// The server as the launcher assembles it (CORE-F-36), over a pair of streams; no delay before an analysis: each change is
		// analysed, in order
		LSPService service = FMLLanguageServerLauncher.startStandaloneServer(LSPTransport.stdio(serverIn, serverOut), 0);
		FMLWorkspace workspace = service.getWorkspace();
		Launcher<LanguageServer> clientLauncher = LSPLauncher.createClientLauncher(new RecordingClient(), clientIn, clientOut);
		remote = clientLauncher.getRemoteProxy();
		clientLauncher.startListening();

		InitializeParams params = new InitializeParams();
		params.setWorkspaceFolders(Collections.singletonList(new WorkspaceFolder(workspaceDir.toUri().toString(), "workspace")));
		remote.initialize(params).get(10, TimeUnit.SECONDS);
		workspace.waitLoaded(60, TimeUnit.SECONDS);
	}

	/**
	 * Send a new text of the unit (opening it the first time) and return the diagnostics published for it
	 */
	private static List<Diagnostic> edit(String body, boolean open) throws Exception {
		return editText(HEADER + body, open);
	}

	private static List<Diagnostic> editText(String text, boolean open) throws Exception {
		published.clear();
		if (open) {
			remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(uri, "fml", version, text)));
		}
		else {
			version++;
			remote.getTextDocumentService().didChange(new DidChangeTextDocumentParams(new VersionedTextDocumentIdentifier(uri, version),
					Collections.singletonList(new TextDocumentContentChangeEvent(text))));
		}
		PublishDiagnosticsParams diagnostics = published.poll(60, TimeUnit.SECONDS);
		assertNotNull("no diagnostics published", diagnostics);
		assertEquals(uri, diagnostics.getUri());
		return diagnostics.getDiagnostics();
	}

	private static List<Diagnostic> errors(List<Diagnostic> diagnostics) {
		return diagnostics.stream().filter(d -> d.getSeverity() == DiagnosticSeverity.Error).collect(Collectors.toList());
	}

	private static Range range(int startLine, int startCharacter, int endLine, int endCharacter) {
		return new Range(new Position(startLine, startCharacter), new Position(endLine, endCharacter));
	}

	@Test
	@TestOrder(1)
	public void correctUnitHasNoError() throws Exception {
		// No diagnostic at all: a concept without behaviour, deletion scheme or property is no longer reported (CORE-D-108)
		assertEquals(Collections.emptyList(), edit("model A {\n}\n", true));
	}

	@Test
	@TestOrder(2)
	public void syntaxErrorIsTheOnlyDiagnostic() throws Exception {
		// Line 3 lacks its ';': the parser stops on the '}' of line 4, column 0
		List<Diagnostic> diagnostics = edit("model A {\n  String name\n}\n", false);
		assertEquals(1, diagnostics.size());
		Diagnostic syntaxError = diagnostics.get(0);
		assertEquals(DiagnosticSeverity.Error, syntaxError.getSeverity());
		assertEquals(range(4, 0, 4, 1), syntaxError.getRange());
		assertTrue(syntaxError.getMessage(), syntaxError.getMessage().contains("';'"));
	}

	@Test
	@TestOrder(3)
	public void unresolvedType() throws Exception {
		List<Diagnostic> errors = errors(edit("model A {\n  Foo name;\n}\n", false));
		assertEquals(1, errors.size());
		assertEquals(range(3, 2, 3, 11), errors.get(0).getRange());
		assertTrue(errors.get(0).getMessage(), errors.get(0).getMessage().contains("Unresolved type Foo"));
	}

	@Test
	@TestOrder(4)
	public void invalidBindingIsAValidationError() throws Exception {
		List<Diagnostic> errors = errors(edit("model A {\n  String name;\n  String other = unknownThing;\n}\n", false));
		assertEquals(1, errors.size());
		assertEquals(range(4, 2, 4, 30), errors.get(0).getRange());
		assertTrue(errors.get(0).getMessage(), errors.get(0).getMessage().contains("unknownThing"));
	}

	@Test
	@TestOrder(5)
	public void duplicatePropertiesInAConcept() throws Exception {
		List<Diagnostic> errors = errors(edit("model A {\n  concept C {\n    int x;\n    int x;\n  }\n}\n", false));
		assertEquals(2, errors.size());
		assertEquals(range(4, 4, 4, 10), errors.get(0).getRange());
		assertEquals(range(5, 4, 5, 10), errors.get(1).getRange());
	}

	@Test
	@TestOrder(6)
	public void correctedUnitHasNoErrorAndTheDiskIsUntouched() throws Exception {
		assertEquals(Collections.emptyList(), errors(edit("model A {\n  String name;\n}\n", false)));
		// The server never saves: the file still holds the text it had before the edits of the buffer
		assertEquals(TEXT_ON_DISK, new String(Files.readAllBytes(unitFile.toPath()), StandardCharsets.UTF_8));
		// Nor does it add any file to the folder of the user: no .metadata (CORE-D-107)
		File workspaceDir = unitFile.getParentFile().getParentFile();
		try (java.util.stream.Stream<Path> files = Files.walk(workspaceDir.toPath())) {
			assertEquals(Collections.emptyList(),
					files.filter(f -> f.getFileName().toString().equals(".metadata")).collect(Collectors.toList()));
		}
	}

	/**
	 * CORE-D-106: a unit that uses a technology absent from the server (JSON) is analysed; its behaviour of that technology is reported
	 * by validation, at its place, instead of an internal error
	 */
	@Test
	@TestOrder(7)
	public void behaviourOfAnAbsentTechnology() throws Exception {
		List<Diagnostic> diagnostics = editText("use org.openflexo.ta.json.JSONModelSlot as JSON;\n" + HEADER
				+ "model A {\n  String name;\n  void foo() with JSON::JSONBehaviour() {\n    name = \"x\";\n  }\n}\n", false);
		assertTrue(diagnostics.toString(), diagnostics.stream().noneMatch(d -> d.getMessage().contains("Internal error")));
		List<Diagnostic> unresolved = diagnostics.stream().filter(d -> d.getMessage().contains("JSONBehaviour")).collect(Collectors.toList());
		assertEquals(diagnostics.toString(), 1, unresolved.size());
		assertEquals(DiagnosticSeverity.Error, unresolved.get(0).getSeverity());
		assertEquals(diagnostics.toString(), 5, unresolved.get(0).getRange().getStart().getLine());
		// The missing technology is a warning on the use, line 0
		assertTrue(diagnostics.toString(), diagnostics.stream()
				.anyMatch(d -> d.getMessage().contains("org.openflexo.ta.json.JSONModelSlot") && d.getRange().getStart().getLine() == 0));
	}

	/**
	 * The warnings of the validation are published, at the place of their object: a role of a concept type without the recommended
	 * 'virtualModelInstance' binding
	 */
	@Test
	@TestOrder(8)
	public void validationWarningAtItsPlace() throws Exception {
		List<Diagnostic> diagnostics = edit("model A {\n  concept B {\n  }\n  B b;\n}\n", false);
		assertEquals(diagnostics.toString(), Collections.emptyList(), errors(diagnostics));
		List<Diagnostic> warnings = diagnostics.stream().filter(d -> d.getSeverity() == DiagnosticSeverity.Warning)
				.collect(Collectors.toList());
		assertEquals(diagnostics.toString(), 1, warnings.size());
		assertTrue(warnings.toString(), warnings.get(0).getMessage().contains("virtualModelInstance"));
		assertEquals(warnings.toString(), 5, warnings.get(0).getRange().getStart().getLine());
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
	}
}
