package org.openflexo.foundation.lsp.server;

import java.io.File;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntConsumer;

import org.eclipse.lsp4j.CompletionOptions;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.TextDocumentSyncKind;
import org.eclipse.lsp4j.WorkspaceFolder;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageClientAware;
import org.eclipse.lsp4j.services.LanguageServer;
import org.eclipse.lsp4j.services.TextDocumentService;
import org.eclipse.lsp4j.services.WorkspaceService;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;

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
    private final FMLWorkspace workspace;
    private volatile boolean shutdownRequested = false;

    /**
     * Builds a server whose {@code exit} does nothing: it does not end the JVM, which may host other services. A server hosted by
     * {@link org.openflexo.foundation.lsp.LSPService} gets the handler of the service, which ends the session.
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
        this(exitHandler, null);
    }

    /**
     * @param exitHandler
     *            see {@link #FMLLanguageServer(IntConsumer)}
     * @param workspace
     *            the view of the FML resources that analyses the documents (CORE-F-35); null for a server that does not analyse FML
     */
    public FMLLanguageServer(IntConsumer exitHandler, FMLWorkspace workspace) {
        this.exitHandler = exitHandler;
        this.workspace = workspace;
        this.textDocumentService = new FMLTextDocumentService(workspace);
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
        if (workspace != null) {
            workspace.connect(client);
        }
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

        if (workspace != null) {
            workspace.open(workspaceFolders(params));
        }

        return CompletableFuture.completedFuture(new InitializeResult(capabilities));
    }

    /**
     * @return the folders of the workspace of the client: its workspace folders, or else its root
     */
    private static List<File> workspaceFolders(InitializeParams params) {
        List<String> uris = new ArrayList<>();
        if (params.getWorkspaceFolders() != null && !params.getWorkspaceFolders().isEmpty()) {
            for (WorkspaceFolder folder : params.getWorkspaceFolders()) {
                uris.add(folder.getUri());
            }
        }
        else if (params.getRootUri() != null) {
            uris.add(params.getRootUri());
        }
        List<File> folders = new ArrayList<>();
        for (String uri : uris) {
            try {
                URI parsed = new URI(uri);
                if ("file".equals(parsed.getScheme())) {
                    folders.add(new File(parsed));
                }
            } catch (Exception e) {
                // Not a file URI: no resource center for it
            }
        }
        return folders;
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
