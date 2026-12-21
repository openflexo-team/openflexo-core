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

import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.HoverParams;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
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

/**
 * CORE-F-35, phase 3: navigation in the FML units open in the editor, through the protocol. {@code A} imports {@code B}, types a role with
 * its concept {@code Item} and calls its behaviour {@code twice()} in an expression; {@code C} extends {@code Item} and takes it as
 * a parameter.
 */
@RunWith(OrderedRunner.class)
public class TestFMLNavigation {

	private static final String B_URI = "http://openflexo.org/test/lsp/nav/B.fml";
	static final String B_TEXT = "@URI(\"" + B_URI + "\")\n@Version(\"0.1\")\n/**\n * A model of items\n */\nmodel B {\n"
			+ "  /**\n   * An item, counted\n   */\n  concept Item {\n    int count;\n    String label;\n"
			+ "    public int twice() {\n      return count * 2;\n    }\n  }\n}\n";
	static final String A_TEXT = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\nimport [\"" + B_URI + "\"];\n\n"
			+ "@URI(\"http://openflexo.org/test/lsp/nav/A.fml\")\n@Version(\"0.1\")\nmodel A {\n  Item item with ConceptInstance();\n"
			+ "  int total;\n  public int compute() {\n    return item.twice();\n  }\n}\n";

	static final String C_TEXT = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\nimport [\"" + B_URI + "\"];\n\n"
			+ "@URI(\"http://openflexo.org/test/lsp/nav/C.fml\")\n@Version(\"0.1\")\nmodel C {\n  concept Special extends Item {\n  }\n"
			+ "  public int count(Item it) {\n    return it.twice();\n  }\n}\n";

	private static String aUri;
	private static String cUri;
	private static String bUri;
	private static LanguageServer remote;
	private static final LinkedBlockingQueue<PublishDiagnosticsParams> published = new LinkedBlockingQueue<>();

	@BeforeClass
	public static void startServer() throws Exception {
		Path workspaceDir = Files.createTempDirectory("fml-lsp-navigation");
		aUri = write(workspaceDir.toFile(), "A", A_TEXT).toURI().toString();
		bUri = write(workspaceDir.toFile(), "B", B_TEXT).toURI().toString();
		cUri = write(workspaceDir.toFile(), "C", C_TEXT).toURI().toString();

		PipedInputStream serverIn = new PipedInputStream();
		PipedOutputStream clientOut = new PipedOutputStream(serverIn);
		PipedInputStream clientIn = new PipedInputStream();
		PipedOutputStream serverOut = new PipedOutputStream(clientIn);
		LSPService service = FMLLanguageServerLauncher.startStandaloneServer(LSPTransport.stdio(serverIn, serverOut), 0);
		FMLWorkspace workspace = service.getWorkspace();
		Launcher<LanguageServer> clientLauncher = LSPLauncher.createClientLauncher(new RecordingClient(), clientIn, clientOut);
		remote = clientLauncher.getRemoteProxy();
		clientLauncher.startListening();
		InitializeParams params = new InitializeParams();
		params.setWorkspaceFolders(Collections.singletonList(new WorkspaceFolder(workspaceDir.toUri().toString(), "workspace")));
		remote.initialize(params).get(10, TimeUnit.SECONDS);
		workspace.waitLoaded(60, TimeUnit.SECONDS);
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(aUri, "fml", 1, A_TEXT)));
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(bUri, "fml", 1, B_TEXT)));
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(cUri, "fml", 1, C_TEXT)));
	}

	private static File write(File workspaceDir, String name, String text) throws Exception {
		File dir = new File(workspaceDir, name + ".fml");
		dir.mkdirs();
		File file = new File(dir, name + ".fml");
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
		return file;
	}

	private static List<DocumentSymbol> outline(String uri) throws Exception {
		List<Either<SymbolInformation, DocumentSymbol>> result = remote.getTextDocumentService()
				.documentSymbol(new DocumentSymbolParams(new TextDocumentIdentifier(uri))).get(60, TimeUnit.SECONDS);
		return result.stream().map(Either::getRight).collect(Collectors.toList());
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

	private static void assertSymbol(DocumentSymbol symbol, SymbolKind kind, String name, int line, int character) {
		assertEquals(kind, symbol.getKind());
		assertEquals(name, symbol.getName());
		assertEquals(name + " selection", new Position(line, character), symbol.getSelectionRange().getStart());
	}

	private static void assertDefinition(List<? extends Location> locations, String uri, int line, int character) {
		assertEquals(locations.toString(), 1, locations.size());
		assertEquals(uri, locations.get(0).getUri());
		assertEquals(new Position(line, character), locations.get(0).getRange().getStart());
	}

	@Test
	@TestOrder(1)
	public void outline() throws Exception {
		List<DocumentSymbol> b = outline(bUri);
		assertEquals(1, b.size());
		assertSymbol(b.get(0), SymbolKind.Module, "B", 5, 6);
		assertEquals(1, b.get(0).getChildren().size());
		DocumentSymbol item = b.get(0).getChildren().get(0);
		assertSymbol(item, SymbolKind.Class, "Item", 9, 10);
		assertEquals(3, item.getChildren().size());
		assertSymbol(item.getChildren().get(0), SymbolKind.Property, "count", 10, 4);
		assertEquals("int", item.getChildren().get(0).getDetail());
		assertSymbol(item.getChildren().get(1), SymbolKind.Property, "label", 11, 4);
		assertSymbol(item.getChildren().get(2), SymbolKind.Method, "twice", 12, 4);
		// The statements of a behaviour are not in the outline
		assertTrue(item.getChildren().get(2).getChildren() == null || item.getChildren().get(2).getChildren().isEmpty());

		List<DocumentSymbol> a = outline(aUri);
		assertEquals(1, a.size());
		assertEquals(3, a.get(0).getChildren().size());
		assertSymbol(a.get(0).getChildren().get(0), SymbolKind.Property, "item", 7, 2);
		assertEquals("Item", a.get(0).getChildren().get(0).getDetail());
	}

	@Test
	@TestOrder(2)
	public void hover() throws Exception {
		// The concept of B typing the role of A, with its documentation comment
		assertEquals("**concept** `Item` — in `B`\n\nAn item, counted", hover(aUri, 7, 3));
		// A behaviour of B called in an expression of A
		assertEquals("**behaviour** `twice()` : `int` — in `Item`, unit `B`", hover(aUri, 10, 17));
		// A property of A named in an expression
		assertEquals("**property** `item` : `Item` — in `A`", hover(aUri, 10, 12));
		// An import: the model it imports, with its documentation comment (between its annotations and its declaration)
		assertEquals("**model** `B`\n\nA model of items", hover(aUri, 2, 12));
		// A keyword keeps the hover of the keywords
		assertNotNull(hover(aUri, 6, 2));
	}

	@Test
	@TestOrder(3)
	public void definition() throws Exception {
		// A type: the name of the concept, in the file of B
		assertDefinition(definition(aUri, 7, 3), bUri, 9, 10);
		// The first element of an expression: the property of A
		assertDefinition(definition(aUri, 10, 12), aUri, 7, 2);
		// A behaviour called in an expression: its declaration in B
		assertDefinition(definition(aUri, 10, 17), bUri, 12, 4);
		// An import: the model of the imported unit
		assertDefinition(definition(aUri, 2, 12), bUri, 5, 6);
		// A keyword: nothing
		assertTrue(definition(aUri, 9, 3).isEmpty());
	}

	/**
	 * The concept extended, the type of a parameter, a parameter named in an expression (C)
	 */
	@Test
	@TestOrder(4)
	public void definitionOfExtendsAndParameters() throws Exception {
		assertDefinition(definition(cUri, 7, 28), bUri, 9, 10);
		assertDefinition(definition(cUri, 9, 20), bUri, 9, 10);
		assertDefinition(definition(cUri, 10, 15), bUri, 12, 4);
		List<? extends Location> parameter = definition(cUri, 10, 12);
		assertEquals(parameter.toString(), 1, parameter.size());
		assertEquals(cUri, parameter.get(0).getUri());
		assertEquals(9, parameter.get(0).getRange().getStart().getLine());
	}

	/**
	 * A request right after an edit of the buffer answers on the new text: the analysis still pending runs first
	 */
	@Test
	@TestOrder(5)
	public void aRequestRightAfterAnEditAnswersOnTheNewText() throws Exception {
		String shifted = A_TEXT.replace("model A {\n", "model A {\n\n\n");
		remote.getTextDocumentService().didChange(new DidChangeTextDocumentParams(new VersionedTextDocumentIdentifier(aUri, 2),
				Collections.singletonList(new TextDocumentContentChangeEvent(shifted))));
		assertDefinition(definition(aUri, 9, 3), bUri, 9, 10);
		assertDefinition(definition(aUri, 12, 12), aUri, 9, 2);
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
