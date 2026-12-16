package org.openflexo.foundation.lsp;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutionException;
import java.util.logging.Logger;

import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.eclipse.lsp4j.launch.LSPLauncher;
import org.eclipse.lsp4j.services.LanguageClient;
import org.openflexo.foundation.lsp.server.FMLLanguageServer;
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
 * The process ends when the client sends {@code exit}: with the code 0 after {@code shutdown}, 1 otherwise, as the protocol requires. It
 * also ends when the client closes the connection.
 *
 * Unlike {@link LSPService}, this launcher starts no service manager.
 */
public class FMLLanguageServerLauncher {

	private static final Logger logger = Logger.getLogger(FMLLanguageServerLauncher.class.getPackage().getName());

	public static void main(String[] args) throws Exception {
		Integer port = null;
		try {
			for (int i = 0; i < args.length; i++) {
				if ("--port".equals(args[i]) && i + 1 < args.length) {
					port = Integer.parseInt(args[++i]);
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

		if (port == null) {
			// The standard output is the protocol channel: whatever else prints on it (a library, a stray System.out) goes to the
			// standard error instead, so that it cannot corrupt a message
			InputStream in = System.in;
			OutputStream out = System.out;
			System.setOut(new PrintStream(System.err, true));
			run(in, out);
		}
		else {
			try (ServerSocket serverSocket = new ServerSocket(port, 1, InetAddress.getLoopbackAddress())) {
				logger.info("FML language server waiting for a client on port " + port);
				try (Socket socket = serverSocket.accept()) {
					run(socket.getInputStream(), socket.getOutputStream());
				}
			}
		}
		// The client closed the connection without sending exit
		System.exit(1);
	}

	private static void usage() {
		System.err.println("Usage: fml-lsp [--stdio | --port <n>]");
		System.exit(2);
	}

	private static void run(InputStream in, OutputStream out) throws InterruptedException, IOException {
		FMLLanguageServer server = new FMLLanguageServer(System::exit, new FMLWorkspace());
		Launcher<LanguageClient> launcher = LSPLauncher.createServerLauncher(server, in, out);
		server.connect(launcher.getRemoteProxy());
		try {
			launcher.startListening().get();
		} catch (ExecutionException e) {
			logger.warning("FML language server connection ended: " + e.getCause());
		}
	}
}
