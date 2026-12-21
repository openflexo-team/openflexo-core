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
 * CORE-F-35, phase 3: go to definition inside calls with arguments. Connie visits the arguments of a call before the call and does not
 * enter them: the occurrence under the cursor must still be the one of the text.
 */
public class TestFMLNavigationInCalls {

	private static final String B_URI = "http://openflexo.org/test/lsp/calls/B.fml";
	static final String B_TEXT = "@URI(\"" + B_URI + "\")\n@Version(\"0.1\")\nmodel B {\n"
			+ "  concept Item {\n    int count;\n    public int calc(int v) {\n      return v;\n    }\n  }\n"
			+ "  concept Box {\n    int count;\n    public int calc(int v) {\n      return v;\n    }\n  }\n}\n";
	static final String A_TEXT = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\nimport [\"" + B_URI + "\"];\n\n"
			+ "@URI(\"http://openflexo.org/test/lsp/calls/A.fml\")\n@Version(\"0.1\")\nmodel A {\n"
			+ "  Item item with ConceptInstance();\n  Box box with ConceptInstance();\n"
			+ "  public int compute() {\n    return item.calc(box.calc(1));\n  }\n"
			+ "  public int other() {\n    return item.calc(box.count + item.count);\n  }\n}\n";
	static final String D_TEXT = "@URI(\"http://openflexo.org/test/lsp/calls/D.fml\")\n@Version(\"0.1\")\nmodel D {\n}\n";

	private static String aUri, bUri, dUri;
	private static LanguageServer remote;

	@BeforeClass
	public static void startServer() throws Exception {
		Path workspaceDir = Files.createTempDirectory("fml-lsp-navigation-calls");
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

	/** item.calc(box.calc(1)): the first 'use' is the behaviour of Item (B line 5), not the one of Box (line 11) */
	/** In {@code item.calc(box.calc(1))}, the first {@code calc} is the behaviour of Item (B, line 5) */
	@Test
	@TestOrder(1)
	public void theOuterCallBeforeItsArgument() throws Exception {
		List<? extends Location> locations = definition(aUri, 10, 17);
		assertEquals(locations.toString(), 1, locations.size());
		assertEquals(locations.toString(), 5, locations.get(0).getRange().getStart().getLine());
	}

	/** item.calc(box.count + item.count): 'count' after box is the property of Box (B line 10) */
	/** In {@code item.calc(box.count + item.count)}, the {@code count} after {@code box} is the property of Box (B, line 10) */
	@Test
	@TestOrder(2)
	public void aPathInsideABinaryArgument() throws Exception {
		List<? extends Location> locations = definition(aUri, 13, 26);
		assertEquals(locations.toString(), 1, locations.size());
		assertEquals(locations.toString(), 10, locations.get(0).getRange().getStart().getLine());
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
