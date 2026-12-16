package org.openflexo.foundation.lsp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DidChangeConfigurationParams;
import org.eclipse.lsp4j.DidChangeWatchedFilesParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.HoverParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.eclipse.lsp4j.launch.LSPLauncher;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageServer;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openflexo.foundation.lsp.server.FMLLanguageServer;

/**
 * Drives the FML language server through the protocol (JSON-RPC over in-memory streams), the way an editor does: lifecycle
 * (CORE-D-104), notifications sent unasked by clients (CORE-D-105), and the features the server announces.
 */
public class TestFMLLanguageServerProtocol {

	private static final String URI = "file:///test/Test.fml";
	private static final String TEXT = "model Test {\n  String name;\n}\n";

	private FMLLanguageServer server;
	private LanguageServer remoteServer;
	private final AtomicInteger exitCode = new AtomicInteger(-1);
	private final CountDownLatch exited = new CountDownLatch(1);
	private Future<Void> serverListening;
	private Future<Void> clientListening;

	@Before
	public void connect() throws IOException {
		PipedInputStream serverIn = new PipedInputStream();
		PipedOutputStream clientOut = new PipedOutputStream(serverIn);
		PipedInputStream clientIn = new PipedInputStream();
		PipedOutputStream serverOut = new PipedOutputStream(clientIn);

		server = new FMLLanguageServer(code -> {
			exitCode.set(code);
			exited.countDown();
		});
		Launcher<LanguageClient> serverLauncher = LSPLauncher.createServerLauncher(server, serverIn, serverOut);
		server.connect(serverLauncher.getRemoteProxy());
		serverListening = serverLauncher.startListening();

		Launcher<LanguageServer> clientLauncher = LSPLauncher.createClientLauncher(new SilentClient(), clientIn, clientOut);
		remoteServer = clientLauncher.getRemoteProxy();
		clientListening = clientLauncher.startListening();
	}

	@After
	public void disconnect() {
		serverListening.cancel(true);
		clientListening.cancel(true);
	}

	private void initializeAndOpen() throws Exception {
		InitializeResult init = remoteServer.initialize(new InitializeParams()).get(5, TimeUnit.SECONDS);
		assertNotNull(init.getCapabilities());
		assertNotNull(init.getCapabilities().getHoverProvider());
		remoteServer.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(URI, "fml", 1, TEXT)));
	}

	@Test
	public void shutdownIsAnsweredThenExitGivesZero() throws Exception {
		initializeAndOpen();
		// CORE-D-104: shutdown returned no future, so the client never got a response
		assertNull(remoteServer.shutdown().get(5, TimeUnit.SECONDS));
		assertTrue(server.isShutdownRequested());
		remoteServer.exit();
		assertTrue("exit did not reach the exit handler", exited.await(5, TimeUnit.SECONDS));
		assertEquals(0, exitCode.get());
	}

	@Test
	public void exitWithoutShutdownGivesOne() throws Exception {
		initializeAndOpen();
		remoteServer.exit();
		assertTrue("exit did not reach the exit handler", exited.await(5, TimeUnit.SECONDS));
		assertEquals(1, exitCode.get());
	}

	@Test
	public void embeddedServerDoesNotEndTheJvm() {
		// The no-argument constructor is the one of a server hosted by the application (LSPService): exit must not end the JVM.
		// If it did, this test (and the whole test JVM) would not go further.
		FMLLanguageServer embedded = new FMLLanguageServer();
		embedded.shutdown();
		embedded.exit();
		assertTrue(embedded.isShutdownRequested());
	}

	@Test
	public void notificationsSentByClientsAreAccepted() throws Exception {
		// CORE-D-105: these threw UnsupportedOperationException
		server.getTextDocumentService().didSave(new DidSaveTextDocumentParams(new TextDocumentIdentifier(URI)));
		server.getWorkspaceService().didChangeConfiguration(new DidChangeConfigurationParams(new Object()));
		server.getWorkspaceService().didChangeWatchedFiles(new DidChangeWatchedFilesParams());

		// And through the protocol, the session goes on after them
		initializeAndOpen();
		remoteServer.getTextDocumentService().didSave(new DidSaveTextDocumentParams(new TextDocumentIdentifier(URI)));
		remoteServer.getWorkspaceService().didChangeConfiguration(new DidChangeConfigurationParams(new Object()));
		Hover hover = remoteServer.getTextDocumentService()
				.hover(new HoverParams(new TextDocumentIdentifier(URI), new Position(0, 2))).get(5, TimeUnit.SECONDS);
		assertNotNull(hover);
	}

	@Test
	public void announcedFeaturesAnswer() throws Exception {
		initializeAndOpen();
		Hover onKeyword = remoteServer.getTextDocumentService()
				.hover(new HoverParams(new TextDocumentIdentifier(URI), new Position(0, 2))).get(5, TimeUnit.SECONDS);
		assertTrue(onKeyword.getContents().getRight().getValue().contains("`model`"));
		Hover onType = remoteServer.getTextDocumentService()
				.hover(new HoverParams(new TextDocumentIdentifier(URI), new Position(1, 3))).get(5, TimeUnit.SECONDS);
		assertNull(onType);

		List<CompletionItem> items = remoteServer.getTextDocumentService()
				.completion(new CompletionParams(new TextDocumentIdentifier(URI), new Position(1, 0))).get(5, TimeUnit.SECONDS).getLeft();
		assertTrue(items.stream().anyMatch(i -> "model".equals(i.getLabel())));
		assertFalse(items.isEmpty());
	}

	/**
	 * A client that ignores what the server sends it.
	 */
	private static class SilentClient implements LanguageClient {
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
