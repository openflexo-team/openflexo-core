package org.openflexo.foundation.lsp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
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
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.HoverParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.TextDocumentContentChangeEvent;
import org.eclipse.lsp4j.TextDocumentIdentifier;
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

@RunWith(OrderedRunner.class)
/**
 * CORE-F-35, phase 3: the cases found by the review of the navigation. A word repeated in an expression, a plain or an empty comment
 * before a declaration, a buffer that does not parse.
 */
public class TestFMLNavigationEdgeCases {

	private static final String B_URI = "http://openflexo.org/test/lsp/edges/B.fml";
	static final String B_TEXT = "@URI(\"" + B_URI + "\")\n@Version(\"0.1\")\nmodel B {\n" // 0-2
			+ "  /** Doc of Item */\n  concept Item {\n    int count;\n  }\n" // 3-6
			+ "  /* plain */\n  concept Box {\n    int count;\n  }\n" // 7-10
			+ "  /**/\n  concept Empty {\n  }\n}\n"; // 11-14
	static final String A_TEXT = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\nimport [\"" + B_URI + "\"];\n\n"
			+ "@URI(\"http://openflexo.org/test/lsp/edges/A.fml\")\n@Version(\"0.1\")\nmodel A {\n" // 0-6
			+ "  Item item with ConceptInstance();\n  Box box with ConceptInstance();\n  int total;\n" // 7-9
			+ "  public int compute() {\n    return item.count + box.count;\n  }\n}\n"; // 10-13
	static final String D_TEXT = "@URI(\"http://openflexo.org/test/lsp/edges/D.fml\")\n@Version(\"0.1\")\nmodel D {\n  int first;\n  int total;\n}\n";

	private static String aUri, bUri, dUri;
	private static LanguageServer remote;

	@BeforeClass
	public static void startServer() throws Exception {
		Path workspaceDir = Files.createTempDirectory("fml-lsp-navigation-edges");
		aUri = write(workspaceDir.toFile(), "A", A_TEXT).toURI().toString();
		bUri = write(workspaceDir.toFile(), "B", B_TEXT).toURI().toString();
		dUri = write(workspaceDir.toFile(), "D", D_TEXT).toURI().toString();
		PipedInputStream serverIn = new PipedInputStream();
		PipedOutputStream clientOut = new PipedOutputStream(serverIn);
		PipedInputStream clientIn = new PipedInputStream();
		PipedOutputStream serverOut = new PipedOutputStream(clientIn);
		LSPService service = FMLLanguageServerLauncher.startStandaloneServer(LSPTransport.stdio(serverIn, serverOut), 0);
		FMLWorkspace workspace = service.getWorkspace();
		Launcher<LanguageServer> clientLauncher = LSPLauncher.createClientLauncher(new Client(), clientIn, clientOut);
		remote = clientLauncher.getRemoteProxy();
		clientLauncher.startListening();
		InitializeParams params = new InitializeParams();
		params.setWorkspaceFolders(Collections.singletonList(new WorkspaceFolder(workspaceDir.toUri().toString(), "workspace")));
		remote.initialize(params).get(10, TimeUnit.SECONDS);
		workspace.waitLoaded(60, TimeUnit.SECONDS);
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(aUri, "fml", 1, A_TEXT)));
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(bUri, "fml", 1, B_TEXT)));
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(dUri, "fml", 1, D_TEXT)));
	}

	private static File write(File workspaceDir, String name, String text) throws Exception {
		File dir = new File(workspaceDir, name + ".fml");
		dir.mkdirs();
		File file = new File(dir, name + ".fml");
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
		return file;
	}

	private static String hover(String uri, int line, int character) throws Exception {
		Hover hover = remote.getTextDocumentService().hover(new HoverParams(new TextDocumentIdentifier(uri), new Position(line, character)))
				.get(60, TimeUnit.SECONDS);
		return hover == null ? null : hover.getContents().isRight() ? hover.getContents().getRight().getValue() : hover.getContents().toString();
	}

	private static List<? extends Location> definition(String uri, int line, int character) throws Exception {
		return remote.getTextDocumentService().definition(new DefinitionParams(new TextDocumentIdentifier(uri), new Position(line, character)))
				.get(60, TimeUnit.SECONDS).getLeft();
	}

	/** The second 'count' of 'item.count + box.count' is the property of Box (B, line 9), not the one of Item (line 5) */
	@Test
	@TestOrder(1)
	public void secondOccurrenceOfAWordInAnExpression() throws Exception {
		List<? extends Location> locations = definition(aUri, 11, 29);
		assertEquals(locations.toString(), 1, locations.size());
		assertEquals(locations.toString(), 9, locations.get(0).getRange().getStart().getLine());
	}

	/** A plain comment before a declaration is no documentation: the hover does not show the comment or the code of the concept above */
	@Test
	@TestOrder(2)
	public void plainCommentIsNoDocumentation() throws Exception {
		String hover = hover(bUri, 8, 11);
		assertNotNull(hover);
		assertEquals("**concept** `Box` — in `B`", hover);
	}

	/** An empty documentation comment does not kill the hover */
	@Test
	@TestOrder(3)
	public void emptyDocumentationComment() throws Exception {
		String hover = hover(bUri, 12, 11);
		assertNotNull("no hover for Empty", hover);
		assertTrue(hover, hover.contains("`Empty`"));
	}

	/** A buffer that does not parse: no hover, no definition, no outline (the model is that of an older text, at other places) */
	@Test
	@TestOrder(4)
	public void hoverOnABufferThatDoesNotParse() throws Exception {
		String buffer = D_TEXT.replace("  int first;\n", "  int first;\n  int other;\n").replace("  int total;\n}", "  int total;\n  int ;\n}");
		remote.getTextDocumentService().didChange(new DidChangeTextDocumentParams(new VersionedTextDocumentIdentifier(dUri, 2),
				Collections.singletonList(new TextDocumentContentChangeEvent(buffer))));
		// Nothing is answered rather than places of the older text that parsed
		assertNull(hover(dUri, 4, 7));
		assertTrue(definition(dUri, 5, 7).isEmpty());
		List<DocumentSymbol> outline = remote.getTextDocumentService().documentSymbol(new DocumentSymbolParams(new TextDocumentIdentifier(dUri)))
				.get(60, TimeUnit.SECONDS).stream().map(e -> e.getRight()).collect(Collectors.toList());
		assertTrue(outline.toString(), outline.isEmpty());
	}

	private static class Client implements LanguageClient {
		@Override
		public void telemetryEvent(Object object) {
		}

		@Override
		public void publishDiagnostics(PublishDiagnosticsParams diagnostics) {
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
