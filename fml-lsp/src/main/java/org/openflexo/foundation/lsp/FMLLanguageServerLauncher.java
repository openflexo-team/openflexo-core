package org.openflexo.foundation.lsp;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.openflexo.foundation.lsp.workspace.FMLWorkspace;

/**
 * Command-line launcher of the FML language server, for an editor that starts the server itself (VS Code, IntelliJ with LSP4IJ, Eclipse
 * with LSP4E, Neovim, Emacs).
 *
 * <ul>
 * <li>Without argument, the server speaks the protocol on its standard input and output (stdio), the way LSP clients launch a server.
 * Nothing else is written on the standard output: the standard output is the protocol channel.</li>
 * <li>With {@code --port <n>}, the server listens on that port of the loopback interface and serves one client, for a client that connects
 * to a server already running.</li>
 * </ul>
 *
 * The launcher builds the service manager of a server alone in its process ({@link StandaloneFMLServiceManager}), then registers the
 * {@link LSPService} in it with an {@link FMLWorkspace} (CORE-F-36). The process ends when the client sends {@code exit}: with the code 0
 * after {@code shutdown}, 1 otherwise, as the protocol requires. It also ends, with 1, when the client closes the connection.
 */
public class FMLLanguageServerLauncher {

	private static final Logger logger = Logger.getLogger(FMLLanguageServerLauncher.class.getPackage().getName());

	public static void main(String[] args) throws Exception {
		Integer port = null;
		try {
			for (int i = 0; i < args.length; i++) {
				if ("--port".equals(args[i]) && i + 1 < args.length) {
					port = Integer.parseInt(args[++i]);
					if (port < 0 || port > 65535) {
						usage();
					}
				}
				else if ("--stdio".equals(args[i])) {
					port = null;
				}
				else {
					usage();
				}
			}
		} catch (NumberFormatException e) {
			usage();
		}

		LSPTransport transport;
		if (port == null) {
			// The standard output is the protocol channel: whatever else prints on it (a library, a stray System.out, the loading of the
			// service manager) goes to the standard error instead, so that it cannot corrupt a message
			InputStream in = System.in;
			OutputStream out = System.out;
			System.setOut(new PrintStream(System.err, true));
			transport = LSPTransport.stdio(in, out);
		}
		else {
			transport = LSPTransport.socket(port);
		}
		LSPService service;
		try {
			service = startStandaloneServer(transport, FMLWorkspace.DEFAULT_ANALYSIS_DELAY_MS);
		} catch (RuntimeException | Error e) {
			// The service manager is built before the server listens (CORE-F-36): the client gets no message, only the log of the editor
			logger.log(Level.SEVERE, "FML language server: cannot start", e);
			System.exit(LSPService.ABNORMAL_END);
			return;
		}
		System.exit(service.awaitExitCode());
	}

	private static void usage() {
		System.err.println("Usage: fml-lsp [--stdio | --port <n>]");
		System.exit(2);
	}

	/**
	 * Build the service manager of a standalone server and register in it an {@link LSPService} that analyses the FML of the client's
	 * folders: the service starts serving its client at once, in a thread of its own
	 *
	 * @param analysisDelayMs
	 *            delay between the last change of a document and its analysis
	 * @return the service, whose {@link LSPService#awaitExitCode()} tells when and how the session ended
	 */
	public static LSPService startStandaloneServer(LSPTransport transport, long analysisDelayMs) {
		StandaloneFMLServiceManager serviceManager = new StandaloneFMLServiceManager();
		LSPService service = new LSPService(transport, new FMLWorkspace(serviceManager, analysisDelayMs));
		serviceManager.registerService(service);
		return service;
	}
}
