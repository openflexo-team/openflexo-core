package org.openflexo.foundation.lsp.server;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntConsumer;

import org.eclipse.lsp4j.CompletionOptions;
import org.eclipse.lsp4j.SignatureHelpOptions;
import org.eclipse.lsp4j.DidChangeWatchedFilesRegistrationOptions;
import org.eclipse.lsp4j.FileSystemWatcher;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.InitializedParams;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.MessageType;
import org.eclipse.lsp4j.Registration;
import org.eclipse.lsp4j.RegistrationParams;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.TextDocumentSyncKind;
import org.eclipse.lsp4j.WorkspaceFolder;
import org.eclipse.lsp4j.WorkspaceFoldersOptions;
import org.eclipse.lsp4j.WorkspaceServerCapabilities;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageClientAware;
import org.eclipse.lsp4j.services.LanguageServer;
import org.eclipse.lsp4j.services.TextDocumentService;
import org.eclipse.lsp4j.services.WorkspaceService;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.jsonrpc.services.JsonRequest;
import org.openflexo.foundation.lsp.navigation.FMLOutline;
import org.openflexo.foundation.lsp.navigation.FMLOutlineNode;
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
        this.workspaceService = new FMLWorkspaceService(workspace);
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
        
        // Completion support (CORE-F-42): the dot opens a member, the at sign an annotation; the documentation is resolved on demand
        CompletionOptions completionOptions = new CompletionOptions(true, java.util.Arrays.asList(".", "@"));
        capabilities.setCompletionProvider(completionOptions);
        // The arguments of a call: opened by the parenthesis, followed by the commas
        capabilities.setSignatureHelpProvider(new SignatureHelpOptions(java.util.Arrays.asList("(", ",")));
        
        capabilities.setHoverProvider(true);                         // Hover support
        
        capabilities.setRenameProvider(true);                        // Rename support

        if (workspace != null) {
            // Built on the analysis of the documents (CORE-F-35, phase 3)
            capabilities.setDocumentSymbolProvider(true);
            capabilities.setDefinitionProvider(true);
        }

        if (workspace != null) {
            // The folders added and removed later are followed (CORE-F-44)
            WorkspaceFoldersOptions folders = new WorkspaceFoldersOptions();
            folders.setSupported(true);
            folders.setChangeNotifications(true);
            capabilities.setWorkspace(new WorkspaceServerCapabilities(folders));
            workspace.open(workspaceFolders(params));
        }
        clientWatchesFilesOnRequest = params.getCapabilities() != null && params.getCapabilities().getWorkspace() != null
                && params.getCapabilities().getWorkspace().getDidChangeWatchedFiles() != null
                && Boolean.TRUE.equals(params.getCapabilities().getWorkspace().getDidChangeWatchedFiles().getDynamicRegistration());

        return CompletableFuture.completedFuture(new InitializeResult(capabilities));
    }

    /** Whether the client accepts to watch files on the request of the server (dynamic registration) */
    private boolean clientWatchesFilesOnRequest = false;

    /** The glob of the files whose events the server asks for: the FML units (a file Foo.fml in a directory Foo.fml) */
    public static final String WATCHED_FILES = "**/*.fml";

    /**
     * Once the client is initialized, ask it for the events of the FML units of its folders (CORE-F-35, phase 2): a unit changed,
     * created or deleted outside the editor. A client that does not support it gets no request, and the server sees no such change.
     */
    @Override
    public void initialized(InitializedParams params) {
        if (workspace == null || client == null) {
            return;
        }
        if (clientWatchesFilesOnRequest) {
            DidChangeWatchedFilesRegistrationOptions options = new DidChangeWatchedFilesRegistrationOptions(
                    Collections.singletonList(new FileSystemWatcher(WATCHED_FILES)));
            client.registerCapability(new RegistrationParams(Collections.singletonList(
                    new Registration("fml-watched-files", "workspace/didChangeWatchedFiles", options))))
                    .exceptionally(failure -> {
                        client.logMessage(new MessageParams(MessageType.Warning, "FML language server: the editor refused to report the"
                                + " changes of the FML files (" + failure + "): a unit changed outside the editor is not seen"));
                        return null;
                    });
        }
        else {
            client.logMessage(new MessageParams(MessageType.Warning, "FML language server: the editor does not report the changes of files"
                    + " on request (dynamic registration of workspace/didChangeWatchedFiles): a unit changed outside the editor is not seen"));
        }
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
            File folder = FMLWorkspaceService.file(uri);
            if (folder != null) {
                folders.add(folder);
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


    /**
     * The request {@code fml/outline}, proper to OpenFlexo (VSCODE-F-5): the outline of a document with the OpenFlexo nature of each
     * object, for an editor that shows it with the icons of OpenFlexo. Its parameter is {@code { "uri": ... }}; the result is null when
     * there is no outline to give now: a document that is no FML unit of the workspace, or whose buffer does not parse (an editor then
     * keeps the last outline it got, as the Outline view of VS Code does).
     */
    @JsonRequest("fml/outline")
    public CompletableFuture<List<FMLOutlineNode>> outline(TextDocumentIdentifier document) {
        if (workspace == null || document == null || document.getUri() == null) {
            return CompletableFuture.completedFuture(Collections.emptyList());
        }
        return workspace.query(document.getUri(), FMLOutline::nodes);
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
