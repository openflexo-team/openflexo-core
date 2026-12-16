package org.openflexo.foundation.lsp.server;

import java.util.concurrent.CompletableFuture;
import java.util.function.IntConsumer;

import org.eclipse.lsp4j.CompletionOptions;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.TextDocumentSyncKind;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageClientAware;
import org.eclipse.lsp4j.services.LanguageServer;
import org.eclipse.lsp4j.services.TextDocumentService;
import org.eclipse.lsp4j.services.WorkspaceService;

/**
 * Main entry point for the FML Language Server implementation.
 * Acts as a coordinator between the language client and the underlying
 * text document and workspace services.
 * 
 * This class declares the server capabilities and delegates most
 * of the language logic to {@link FMLTextDocumentService} and {@link FMLWorkspaceService}.
 */

public class FMLLanguageServer implements LanguageServer, LanguageClientAware {

    private TextDocumentService textDocumentService;
    private WorkspaceService workspaceService;
    private LanguageClient client;
    private final IntConsumer exitHandler;
    private volatile boolean shutdownRequested = false;

    /**
     * Builds a server whose {@code exit} only ends the session: it does not end the JVM, which may host other services (the
     * {@link org.openflexo.foundation.lsp.LSPService} case).
     */
    public FMLLanguageServer() {
        this(exitCode -> {
        });
    }

    /**
     * @param exitHandler
     *            called on {@code exit} with the exit code required by the protocol: 0 when {@code shutdown} was received before, 1
     *            otherwise. A standalone server passes {@code System::exit}; a server embedded in a larger process closes its connection.
     */
    public FMLLanguageServer(IntConsumer exitHandler) {
        this.exitHandler = exitHandler;
        this.textDocumentService = new FMLTextDocumentService();
        this.workspaceService = new FMLWorkspaceService();
    }

    /**
     * Establishes the connection with the LSP client.
     * @param client the connected client (editor or IDE)
     */
    @Override
    public void connect(LanguageClient client) {
        this.client = client;
        ((FMLTextDocumentService) textDocumentService).connect(this.client);
    }

    /**
     * Initializes the server with supported capabilities (completion, hover, rename, etc.).
     * @param params initialization parameters received from the client
     * @return the server capabilities
     */
    @Override
    public CompletableFuture<InitializeResult> initialize(InitializeParams params) {
        ServerCapabilities capabilities = new ServerCapabilities();

        capabilities.setTextDocumentSync(TextDocumentSyncKind.Full); // Full document synchronization
        
        capabilities.setCompletionProvider(new CompletionOptions()); // Completion support
        
        capabilities.setHoverProvider(true);                         // Hover support
        
        capabilities.setRenameProvider(true);                        // Rename support

        return CompletableFuture.completedFuture(new InitializeResult(capabilities));
    }

    /**
     * Handles the {@code shutdown} request. The protocol requires a response (a null result), after which the client sends {@code exit}.
     */
    @Override
    public CompletableFuture<Object> shutdown() {
        shutdownRequested = true;
        return CompletableFuture.completedFuture(null);
    }

    /**
     * Handles the {@code exit} notification: hands the exit code to the exit handler given at construction.
     */
    @Override
    public void exit() {
        exitHandler.accept(shutdownRequested ? 0 : 1);
    }

    /**
     * @return true when the client has sent {@code shutdown}
     */
    public boolean isShutdownRequested() {
        return shutdownRequested;
    }


    @Override
    public TextDocumentService getTextDocumentService() {
        return ((FMLTextDocumentService) textDocumentService);
    }


    @Override
    public WorkspaceService getWorkspaceService() {
        return workspaceService;
    }

}
