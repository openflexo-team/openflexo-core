package org.openflexo.foundation.lsp;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.eclipse.lsp4j.launch.LSPLauncher;
import org.eclipse.lsp4j.services.LanguageClient;
import org.openflexo.foundation.FlexoServiceImpl;
import org.openflexo.foundation.lsp.server.FMLLanguageServer;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;

/**
 * The FML language server, as a service of a {@link org.openflexo.foundation.FlexoServiceManager} (CORE-F-36).
 *
 * <p>
 * The service is <b>opt-in</b>: it is not registered by {@code ServiceLoader}, so a JVM that merely has {@code fml-lsp} on its classpath
 * opens no port. Whoever wants a language server registers it explicitly, with its {@link LSPTransport}:
 * <ul>
 * <li>the standalone server ({@link FMLLanguageServerLauncher}) builds a {@link StandaloneFMLServiceManager}, then registers this service
 * over stdio or over the port given by {@code --port}, with an {@link FMLWorkspace} that analyses the FML of the client's folders;</li>
 * <li>a server embedded in the application would register it over a socket, without workspace for now: it then analyses nothing (the
 * embedded mode, its threads and two editors of the same resource, is still to be designed).</li>
 * </ul>
 *
 * <p>
 * The service serves one client, once, in a thread of its own started when the manager initializes it. It never ends the JVM: {@code exit}
 * ends the session (the connection is closed) and gives its exit code to {@link #awaitExitCode()}, which the standalone launcher hands to
 * {@code System.exit}.
 */
public class LSPService extends FlexoServiceImpl {

	private static final Logger logger = Logger.getLogger(LSPService.class.getPackage().getName());

	/** The exit code of a session that did not end by {@code shutdown} then {@code exit} */
	public static final int ABNORMAL_END = 1;

	private final LSPTransport transport;
	private final FMLWorkspace workspace;
	private final CompletableFuture<Integer> exitCode = new CompletableFuture<>();
	private volatile FMLLanguageServer server;
	private volatile LSPTransport.Connection connection;
	private Thread sessionThread;
	/** Guarded by this: the service serves one session, and a stopped service accepts none */
	private boolean initialized = false;
	private boolean stopped = false;

	/**
	 * A server that analyses nothing: completion and hover of keywords only
	 */
	public LSPService(LSPTransport transport) {
		this(transport, null);
	}

	/**
	 * @param transport
	 *            how the client is reached
	 * @param workspace
	 *            the view of the FML resources that analyses the documents, built on the service manager this service is registered in;
	 *            null for a server that does not analyse FML
	 */
	public LSPService(LSPTransport transport, FMLWorkspace workspace) {
		if (transport == null) {
			throw new IllegalArgumentException("An LSPService needs a transport");
		}
		this.transport = transport;
		this.workspace = workspace;
	}

	@Override
	public String getServiceName() {
		return "LSPService";
	}

	/**
	 * Bind the transport (a port in use fails here, and ends the session with {@link #ABNORMAL_END}), then serve the client in a thread of
	 * its own
	 */
	@Override
	public synchronized void initialize() {
		if (initialized) {
			// One session, once (its exit code is final): a new session needs a new service
			logger.warning("FML language server: this LSPService has already served or is serving its session; register a new one");
			return;
		}
		initialized = true;
		try {
			transport.bind();
		} catch (IOException e) {
			logger.log(Level.SEVERE, "FML language server: cannot listen on " + transport, e);
			exitCode.complete(ABNORMAL_END);
			return;
		}
		sessionThread = new Thread(this::serve, "FML language server connection");
		// An embedded service must not keep the application alive; the standalone launcher waits for awaitExitCode()
		sessionThread.setDaemon(true);
		sessionThread.start();
		status = Status.Started;
	}

	private void serve() {
		try {
			if (transport.getPort() >= 0) {
				logger.info("FML language server waiting for a client on port " + transport.getPort());
			}
			LSPTransport.Connection accepted = transport.accept();
			synchronized (this) {
				if (stopped) {
					// stop() came between accept() and now: it could not close a connection it did not see
					accepted.close();
					return;
				}
				connection = accepted;
			}
			server = new FMLLanguageServer(this::endSession, workspace);
			Launcher<LanguageClient> launcher = LSPLauncher.createServerLauncher(server, connection.in, connection.out);
			server.connect(launcher.getRemoteProxy());
			launcher.startListening().get();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (ExecutionException e) {
			logger.info("FML language server: connection ended: " + e.getCause());
		} catch (Exception e) {
			if (isStopped()) {
				// stop() closed the transport while it waited for a client: the expected way to end
				logger.fine("FML language server: stopped: " + e);
			}
			else {
				logger.log(Level.WARNING, "FML language server: session ended", e);
			}
		} finally {
			// The client closed the connection without exit, or the service was stopped: an abnormal end, unless exit came first
			exitCode.complete(ABNORMAL_END);
			closeConnection();
		}
	}

	/**
	 * Called on {@code exit}, with the code required by the protocol (0 after {@code shutdown}, 1 otherwise): the session ends, not the JVM
	 */
	private void endSession(int code) {
		// The code first: the end of the input below makes the listening thread complete it with ABNORMAL_END when it stops (serve),
		// which must not win, whichever thread lsp4j runs this notification in
		exitCode.complete(code);
		// The listening thread then sees the end of its input, and closes the connection when it stops
		LSPTransport.Connection current = connection;
		if (current != null) {
			try {
				current.endInput();
			} catch (IOException e) {
				closeConnection();
			}
		}
	}

	private synchronized boolean isStopped() {
		return stopped;
	}

	private void closeConnection() {
		LSPTransport.Connection current = connection;
		if (current != null) {
			try {
				current.close();
			} catch (IOException e) {
				logger.fine("FML language server: closing the connection: " + e);
			}
		}
	}

	/**
	 * Stop waiting for a client, or end the session in progress (its exit code is then {@link #ABNORMAL_END}), and release the workspace:
	 * its model thread stops. The service cannot be started again
	 */
	@Override
	public void stop() {
		synchronized (this) {
			stopped = true;
		}
		transport.close();
		closeConnection();
		exitCode.complete(ABNORMAL_END);
		if (workspace != null) {
			workspace.close();
		}
		status = Status.Stopped;
	}

	/**
	 * Wait for the end of the session
	 *
	 * @return 0 when the client sent {@code shutdown} then {@code exit}; {@link #ABNORMAL_END} when it sent {@code exit} alone, closed the
	 *         connection, when the transport could not be bound or when the service was stopped
	 */
	public int awaitExitCode() throws InterruptedException {
		try {
			return exitCode.get();
		} catch (ExecutionException e) {
			// Never completed exceptionally
			return ABNORMAL_END;
		}
	}

	/**
	 * @return true once the session has ended
	 */
	public boolean isEnded() {
		return exitCode.isDone();
	}

	/**
	 * @return the port listened on, once the service is initialized; -1 over stdio
	 */
	public int getPort() {
		return transport.getPort();
	}

	/**
	 * @return the workspace that analyses the documents, null for a server that analyses nothing
	 */
	public FMLWorkspace getWorkspace() {
		return workspace;
	}

	/**
	 * @return the server of the session, once a client is connected (null before)
	 */
	public FMLLanguageServer getServer() {
		return server;
	}
}
