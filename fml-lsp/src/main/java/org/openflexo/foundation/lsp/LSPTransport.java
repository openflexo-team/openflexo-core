package org.openflexo.foundation.lsp;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * How an {@link LSPService} talks to its client (CORE-F-36): over a pair of streams given by whoever starts the server (stdio, the way an
 * editor launches a language server), or over a socket of the loopback interface, for a client that connects to a server already
 * running. Either way the service serves one client, once.
 */
public abstract class LSPTransport {

	/**
	 * @param in
	 *            the stream the client writes to (the standard input of the process, captured before anything else can read it)
	 * @param out
	 *            the stream the client reads (the standard output of the process, captured before it is redirected: nothing else may write
	 *            on it)
	 */
	public static LSPTransport stdio(InputStream in, OutputStream out) {
		return new StreamTransport(in, out);
	}

	/**
	 * @param port
	 *            the port to listen on, on the loopback interface only; 0 for a free port, read afterwards with {@link #getPort()}. There is
	 *            no default port: whoever registers the service chooses it
	 */
	public static LSPTransport socket(int port) {
		return new SocketTransport(port);
	}

	/**
	 * Get ready to accept the client: the socket transport binds its port here, so that a port already in use fails at once
	 */
	abstract void bind() throws IOException;

	/**
	 * Wait for the client and return the connection to it
	 */
	abstract Connection accept() throws IOException;

	/**
	 * @return the port listened on once bound, -1 for a transport that has none
	 */
	public abstract int getPort();

	/**
	 * Stop waiting for a client (a transport that waits for none does nothing)
	 */
	abstract void close();

	/**
	 * A connection to the client: its two streams, how to end the reading of the client's messages, and how to close it
	 */
	static class Connection implements Closeable {
		final InputStream in;
		final OutputStream out;
		private final Closeable inputEnder;
		private final Closeable closer;

		Connection(InputStream in, OutputStream out, Closeable inputEnder, Closeable closer) {
			this.in = in;
			this.out = out;
			this.inputEnder = inputEnder;
			this.closer = closer;
		}

		/**
		 * End the reading of the client's messages: the thread that listens to them sees the end of its input and stops, without the
		 * stack of a closed stream in the log
		 */
		void endInput() throws IOException {
			inputEnder.close();
		}

		@Override
		public void close() throws IOException {
			closer.close();
		}
	}

	private static class StreamTransport extends LSPTransport {
		private final InputStream in;
		private final OutputStream out;

		StreamTransport(InputStream in, OutputStream out) {
			this.in = in;
			this.out = out;
		}

		@Override
		void bind() {
		}

		@Override
		Connection accept() {
			// The end of a session leaves the streams alone: closing the standard input while the listening thread reads it makes lsp4j
			// log a SEVERE error, and the launcher ends the process right after anyway. Closing (stop) closes the input first, which is
			// where the listening thread is blocked
			return new Connection(in, out, () -> {
			}, () -> {
				try {
					in.close();
				} finally {
					out.close();
				}
			});
		}

		@Override
		public int getPort() {
			return -1;
		}

		@Override
		void close() {
		}

		@Override
		public String toString() {
			return "stdio";
		}
	}

	private static class SocketTransport extends LSPTransport {
		private final int requestedPort;
		private volatile ServerSocket serverSocket;

		SocketTransport(int port) {
			if (port < 0 || port > 65535) {
				throw new IllegalArgumentException("Not a port: " + port);
			}
			this.requestedPort = port;
		}

		@Override
		void bind() throws IOException {
			serverSocket = new ServerSocket(requestedPort, 1, InetAddress.getLoopbackAddress());
		}

		@Override
		Connection accept() throws IOException {
			// One client: the server socket is closed as soon as it is connected
			try (ServerSocket listening = serverSocket) {
				Socket socket = listening.accept();
				return new Connection(socket.getInputStream(), socket.getOutputStream(), socket::shutdownInput, socket);
			}
		}

		@Override
		public int getPort() {
			ServerSocket current = serverSocket;
			return current != null ? current.getLocalPort() : -1;
		}

		@Override
		void close() {
			ServerSocket current = serverSocket;
			if (current != null) {
				try {
					current.close();
				} catch (IOException e) {
					// Already closed
				}
			}
		}

		@Override
		public String toString() {
			return "socket on port " + (getPort() >= 0 ? getPort() : requestedPort);
		}
	}
}
