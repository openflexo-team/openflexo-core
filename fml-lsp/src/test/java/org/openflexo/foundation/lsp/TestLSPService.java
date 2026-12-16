package org.openflexo.foundation.lsp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.eclipse.lsp4j.launch.LSPLauncher;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageServer;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.openflexo.foundation.FlexoEditor;
import org.openflexo.foundation.OpenflexoRuntimeException;
import org.openflexo.foundation.fml.VirtualModel;
import org.openflexo.foundation.fml.VirtualModelLibrary;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.resource.ResourceLoadingCancelledException;
import org.openflexo.foundation.test.OpenflexoTestCase;
import org.openflexo.test.OrderedRunner;
import org.openflexo.test.TestOrder;

@RunWith(OrderedRunner.class)
public class TestLSPService extends OpenflexoTestCase {

	static FlexoEditor editor;
	private static CompilationUnitResource fmlResource;

	@BeforeClass
	public static void setupClass() {
		instanciateTestServiceManager();
	}

	@Test
	@TestOrder(3)
	public void loadFMLResource() throws FileNotFoundException, ResourceLoadingCancelledException, OpenflexoRuntimeException {

		VirtualModelLibrary vmLibrary = serviceManager.getVirtualModelLibrary();
		assertNotNull(vmLibrary);
		VirtualModel virtualModel = vmLibrary.getVirtualModel("http://openflexo.org/test/TestResourceCenter/TestVirtualModelA.fml");
		assertNotNull(virtualModel);

		fmlResource = virtualModel.getResource();
		assertNotNull(fmlResource);
	}

	@Test
	@TestOrder(4)
	public void testInitLSP() {

		// LSPService initialization
		LSPService lspService = serviceManager.getService(LSPService.class);
		assertNotNull(lspService);

	}

	/**
	 * CORE-D-104: the server hosted by the application answers shutdown, and exit ends the session (the service closes the
	 * connection) instead of the JVM. If exit ended the JVM, this test JVM would stop here.
	 */
	@Test
	@TestOrder(5)
	public void testExitEndsTheSessionNotTheJVM() throws Exception {
		Socket socket = connect();
		socket.setSoTimeout(5000);
		Launcher<LanguageServer> launcher = LSPLauncher.createClientLauncher(new SilentClient(), socket.getInputStream(),
				socket.getOutputStream());
		launcher.startListening();
		LanguageServer remote = launcher.getRemoteProxy();
		assertNotNull(remote.initialize(new InitializeParams()).get(5, TimeUnit.SECONDS));
		assertNull(remote.shutdown().get(5, TimeUnit.SECONDS));
		remote.exit();

		// The service closes its side: a read on a closed connection ends the stream (or fails if the connection was reset)
		long deadline = System.currentTimeMillis() + 5000;
		int read = 0;
		while (read != -1 && System.currentTimeMillis() < deadline) {
			try {
				read = socket.getInputStream().read();
			} catch (IOException e) {
				read = -1;
			}
		}
		assertEquals("the service did not close the connection after exit", -1, read);
		socket.close();
	}

	private static Socket connect() throws InterruptedException {
		// The service listens in its own thread, started when the service manager initialized it
		for (int i = 0; i < 50; i++) {
			try {
				return new Socket(InetAddress.getLoopbackAddress(), 5007);
			} catch (IOException e) {
				Thread.sleep(100);
			}
		}
		throw new AssertionError("LSPService is not listening on port 5007");
	}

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
