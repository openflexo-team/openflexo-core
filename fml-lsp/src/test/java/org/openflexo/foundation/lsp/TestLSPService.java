package org.openflexo.foundation.lsp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ServiceLoader;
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
import org.openflexo.foundation.FlexoService;
import org.openflexo.foundation.OpenflexoRuntimeException;
import org.openflexo.foundation.fml.VirtualModel;
import org.openflexo.foundation.fml.VirtualModelLibrary;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;
import org.openflexo.foundation.resource.ResourceLoadingCancelledException;
import org.openflexo.foundation.test.OpenflexoTestCase;
import org.openflexo.test.OrderedRunner;
import org.openflexo.test.TestOrder;

/**
 * {@link LSPService} hosted by a service manager (CORE-F-36): registered explicitly only, over a socket or a pair of streams, and a session
 * that ends without ending the JVM.
 */
@RunWith(OrderedRunner.class)
public class TestLSPService extends OpenflexoTestCase {

	private static LSPService socketService;

	@BeforeClass
	public static void setupClass() {
		instanciateTestServiceManager();
	}

	/**
	 * A JVM with fml-lsp on its classpath opens no port: the service is not found by ServiceLoader, so a service manager does not register
	 * it by itself
	 */
	@Test
	@TestOrder(1)
	public void lspServiceIsOptIn() {
		assertNull(serviceManager.getService(LSPService.class));
		for (FlexoService service : ServiceLoader.load(FlexoService.class)) {
			assertFalse("LSPService is registered by ServiceLoader", service instanceof LSPService);
		}
	}

	@Test
	@TestOrder(2)
	public void registerOverASocket() {
		socketService = new LSPService(LSPTransport.socket(0));
		serviceManager.registerService(socketService);
		assertSame(socketService, serviceManager.getService(LSPService.class));
		// Bound when the service manager initialized it: the free port given for 0 can be read at once
		assertTrue(socketService.getPort() > 0);
		assertFalse(socketService.isEnded());
	}

	@Test
	@TestOrder(3)
	public void loadFMLResource() throws FileNotFoundException, ResourceLoadingCancelledException, OpenflexoRuntimeException {
		VirtualModelLibrary vmLibrary = serviceManager.getVirtualModelLibrary();
		assertNotNull(vmLibrary);
		VirtualModel virtualModel = vmLibrary.getVirtualModel("http://openflexo.org/test/TestResourceCenter/TestVirtualModelA.fml");
		assertNotNull(virtualModel);
		CompilationUnitResource fmlResource = virtualModel.getResource();
		assertNotNull(fmlResource);
	}

	/**
	 * CORE-D-104: the server hosted by a service manager answers shutdown, and exit ends the session (the service closes the connection)
	 * instead of the JVM. If exit ended the JVM, this test JVM would stop here.
	 */
	@Test
	@TestOrder(4)
	public void testExitEndsTheSessionNotTheJVM() throws Exception {
		Socket socket = new Socket(InetAddress.getLoopbackAddress(), socketService.getPort());
		socket.setSoTimeout(5000);
		LanguageServer remote = connectClient(socket.getInputStream(), socket.getOutputStream());
		assertNotNull(remote.initialize(new InitializeParams()).get(5, TimeUnit.SECONDS));
		assertNull(remote.shutdown().get(5, TimeUnit.SECONDS));
		remote.exit();

		assertEquals(0, awaitEnd(socketService));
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

	/**
	 * Over a pair of streams, as the standalone launcher does with the standard input and output
	 */
	@Test
	@TestOrder(5)
	public void stdioSessionEndsWithShutdownThenExit() throws Exception {
		Pipes pipes = new Pipes();
		LSPService service = new LSPService(LSPTransport.stdio(pipes.serverIn, pipes.serverOut));
		serviceManager.registerService(service);
		assertEquals(-1, service.getPort());

		LanguageServer remote = connectClient(pipes.clientIn, pipes.clientOut);
		assertNotNull(remote.initialize(new InitializeParams()).get(5, TimeUnit.SECONDS));
		assertNull(remote.shutdown().get(5, TimeUnit.SECONDS));
		remote.exit();
		assertEquals(0, awaitEnd(service));
	}

	@Test
	@TestOrder(6)
	public void clientClosingWithoutExitIsAnAbnormalEnd() throws Exception {
		Pipes pipes = new Pipes();
		LSPService service = new LSPService(LSPTransport.stdio(pipes.serverIn, pipes.serverOut));
		serviceManager.registerService(service);

		LanguageServer remote = connectClient(pipes.clientIn, pipes.clientOut);
		assertNotNull(remote.initialize(new InitializeParams()).get(5, TimeUnit.SECONDS));
		// The editor goes away: the server reads the end of its input
		pipes.clientOut.close();
		assertEquals(LSPService.ABNORMAL_END, awaitEnd(service));
	}

	@Test
	@TestOrder(7)
	public void portInUseEndsTheSessionAtOnce() throws Exception {
		try (ServerSocket taken = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			LSPService service = new LSPService(LSPTransport.socket(taken.getLocalPort()));
			serviceManager.registerService(service);
			assertTrue("the session should have ended when the port could not be bound", service.isEnded());
			assertEquals(LSPService.ABNORMAL_END, service.awaitExitCode());
		}
	}

	@Test
	@TestOrder(8)
	public void stopEndsTheWaitForAClient() throws Exception {
		LSPService service = new LSPService(LSPTransport.socket(0));
		serviceManager.registerService(service);
		int port = service.getPort();
		service.stop();
		assertEquals(LSPService.ABNORMAL_END, awaitEnd(service));
		// Nothing listens on the port any more
		try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
			throw new AssertionError("the service still listens on port " + port + " after stop");
		} catch (IOException e) {
			// Expected: connection refused
		}
	}

	@Test
	@TestOrder(9)
	public void stopReleasesTheWorkspace() throws Exception {
		FMLWorkspace workspace = new FMLWorkspace(serviceManager, 0);
		LSPService service = new LSPService(LSPTransport.socket(0), workspace);
		serviceManager.registerService(service);
		service.stop();
		assertEquals(LSPService.ABNORMAL_END, awaitEnd(service));
		assertTrue("stop did not release the workspace", workspace.isClosed());
	}

	/**
	 * One session, once: initializing the service again (the 'start' operation of a service) does not listen again
	 */
	@Test
	@TestOrder(10)
	public void aServiceServesOneSession() throws Exception {
		LSPService service = new LSPService(LSPTransport.socket(0));
		serviceManager.registerService(service);
		int port = service.getPort();
		service.initialize();
		assertEquals(port, service.getPort());
		service.stop();
		assertEquals(LSPService.ABNORMAL_END, awaitEnd(service));
	}

	/**
	 * Wait for the end of the session of a service, for at most 5 seconds
	 */
	private static int awaitEnd(LSPService service) throws InterruptedException {
		long deadline = System.currentTimeMillis() + 5000;
		while (!service.isEnded() && System.currentTimeMillis() < deadline) {
			Thread.sleep(20);
		}
		assertTrue("the session did not end", service.isEnded());
		return service.awaitExitCode();
	}

	private static LanguageServer connectClient(InputStream in, OutputStream out) {
		Launcher<LanguageServer> launcher = LSPLauncher.createClientLauncher(new SilentClient(), in, out);
		launcher.startListening();
		return launcher.getRemoteProxy();
	}

	/**
	 * Two pipes between a client and a server in the same JVM
	 */
	private static class Pipes {
		final PipedInputStream serverIn = new PipedInputStream();
		final PipedOutputStream clientOut;
		final PipedInputStream clientIn = new PipedInputStream();
		final PipedOutputStream serverOut;

		Pipes() throws IOException {
			clientOut = new PipedOutputStream(serverIn);
			serverOut = new PipedOutputStream(clientIn);
		}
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
