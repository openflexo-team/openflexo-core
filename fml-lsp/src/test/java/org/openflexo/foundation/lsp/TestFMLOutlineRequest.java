package org.openflexo.foundation.lsp;

import static org.junit.Assert.assertEquals;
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

import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.WorkspaceFolder;
import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageServer;
import org.eclipse.lsp4j.jsonrpc.services.JsonRequest;
import org.openflexo.foundation.lsp.navigation.FMLOutlineNode;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;
import org.openflexo.test.OrderedRunner;
import org.openflexo.test.TestOrder;

/**
 * VSCODE-F-5: the request {@code fml/outline}, proper to OpenFlexo, gives the outline of a unit with the OpenFlexo nature of each object
 */
@RunWith(OrderedRunner.class)
public class TestFMLOutlineRequest {

	static final String N_TEXT = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\n"
			+ "@URI(\"http://openflexo.org/test/lsp/outline/N.fml\")\n@Version(\"0.1\")\nmodel N {\n" // 0-4
			+ "  String label;\n" // 5
			+ "  enum Color {\n    RED,\n    GREEN\n  }\n" // 6-9
			+ "  event Ping {\n  }\n" // 10-11
			+ "  abstract concept Shape {\n    abstract String sound();\n  }\n" // 12-14
			+ "  concept Item extends Shape {\n    int count;\n    Item next with ConceptInstance();\n" // 15-17
			+ "    create() {\n    }\n" // 18-19
			+ "    String shown {\n      String get() {\n        return label;\n      }\n    };\n" // 20-24
			+ "    public String sound() {\n      return \"x\";\n    }\n" // 25-27
			+ "    public int twice(int factor) {\n      return count * factor;\n    }\n" // 28-30
			+ "    delete() {\n    }\n  }\n}\n"; // 31-34

	/** The server as an editor sees it, with the request proper to OpenFlexo */
	public interface FMLServer extends LanguageServer {
		@JsonRequest("fml/outline")
		CompletableFuture<List<FMLOutlineNode>> outline(TextDocumentIdentifier document);
	}

	private static String nUri;
	private static FMLServer remote;

	@BeforeClass
	public static void startServer() throws Exception {
		Path workspaceDir = Files.createTempDirectory("fml-lsp-outline");
		File dir = new File(workspaceDir.toFile(), "N.fml");
		dir.mkdirs();
		File file = new File(dir, "N.fml");
		Files.write(file.toPath(), N_TEXT.getBytes(StandardCharsets.UTF_8));
		nUri = file.toURI().toString();

		PipedInputStream serverIn = new PipedInputStream();
		PipedOutputStream clientOut = new PipedOutputStream(serverIn);
		PipedInputStream clientIn = new PipedInputStream();
		PipedOutputStream serverOut = new PipedOutputStream(clientIn);
		LSPService service = FMLLanguageServerLauncher.startStandaloneServer(LSPTransport.stdio(serverIn, serverOut), 0);
		FMLWorkspace workspace = service.getWorkspace();
		Launcher<FMLServer> clientLauncher = new Launcher.Builder<FMLServer>().setLocalService(new RecordingClient())
				.setRemoteInterface(FMLServer.class).setInput(clientIn).setOutput(clientOut).create();
		remote = clientLauncher.getRemoteProxy();
		clientLauncher.startListening();
		InitializeParams params = new InitializeParams();
		params.setWorkspaceFolders(Collections.singletonList(new WorkspaceFolder(workspaceDir.toUri().toString(), "workspace")));
		remote.initialize(params).get(10, TimeUnit.SECONDS);
		workspace.waitLoaded(60, TimeUnit.SECONDS);
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(nUri, "fml", 1, N_TEXT)));
	}

	private static String describe(List<FMLOutlineNode> nodes) {
		StringBuilder sb = new StringBuilder();
		for (FMLOutlineNode node : nodes) {
			sb.append(sb.length() > 0 ? ", " : "").append(node.nature).append(node.abstractDeclaration ? " abstract" : "")
					.append(node.overridesDeclaration ? " overrides" : "").append(' ').append(node.name);
			if (node.detail != null && node.nature.endsWith("Scheme")) {
				sb.append(' ').append(node.detail);
			}
			if (!node.children.isEmpty()) {
				sb.append(" [").append(describe(node.children)).append(']');
			}
		}
		return sb.toString();
	}

	@Test
	@TestOrder(1)
	public void naturesOfTheObjects() throws Exception {
		List<FMLOutlineNode> nodes = remote.outline(new TextDocumentIdentifier(nUri)).get(60, TimeUnit.SECONDS);
		assertEquals("VirtualModel N [PrimitiveRole.String label, FlexoEnum Color [FlexoEnumValue RED, FlexoEnumValue GREEN], FlexoEvent Ping, "
				+ "FlexoConcept abstract Shape [ActionScheme abstract sound () : String], "
				+ "FlexoConcept Item [PrimitiveRole.Integer count, FlexoConceptInstanceRole next, CreationScheme create (), GetProperty shown, "
				+ "ActionScheme overrides sound () : String, ActionScheme twice (int factor) : int, DeletionScheme delete ()]]", describe(nodes));
		FMLOutlineNode item = nodes.get(0).children.get(4);
		assertEquals(new Position(15, 10), item.selectionRange.getStart());
	}

	@Test
	@TestOrder(2)
	public void noOutlineForANonUnit() throws Exception {
		// No outline to give: null (an editor keeps the last one it got)
		assertNull(remote.outline(new TextDocumentIdentifier("file:///nowhere/X.fml/X.fml")).get(60, TimeUnit.SECONDS));
	}

	private static class RecordingClient implements LanguageClient {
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
