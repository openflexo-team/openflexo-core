package org.openflexo.foundation.lsp.server;



import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;


import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.SignatureHelpParams;
import org.eclipse.lsp4j.HoverParams;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.LocationLink;
import org.eclipse.lsp4j.RenameParams;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.TextDocumentService;
import org.openflexo.foundation.lsp.navigation.FMLNavigation;
import org.openflexo.foundation.lsp.navigation.FMLOutline;
import org.openflexo.foundation.lsp.server.providers.CompletionProvider;
import org.openflexo.foundation.lsp.server.providers.SignatureHelpProvider;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;
import org.openflexo.foundation.lsp.server.providers.HoverProvider;
import org.openflexo.foundation.lsp.server.providers.RenameProvider;

/**
 * Text document service implementation for the FML Language Server.
 * 
 * This class handles document-related LSP features such as:
 * - Receiving and storing document content on open/change/close events.
 * - Providing language features like completion, hover information, and rename.
 *
 * It delegates feature logic to specialized providers: {@link CompletionProvider},
 * {@link HoverProvider}, and {@link RenameProvider}.
 *
 * A connection to the LSP client can be established via the {@code connect} method.
 */
public class FMLTextDocumentService implements TextDocumentService{

    private LanguageClient client;
    
    // In-memory storage of currently open documents, keyed by their URI
    // (written by the notification thread of lsp4j, read by the providers: a concurrent map)
    private Map<String, String> documents = new ConcurrentHashMap<>();
    														
    private final CompletionProvider completionProvider;
    private final SignatureHelpProvider signatureHelpProvider;
    private HoverProvider hoverProvider = new HoverProvider();
    private RenameProvider renameProvider = new RenameProvider();
    
    																		
    // The view of the FML resources that analyses the documents; null when the server does not analyse FML
    private final FMLWorkspace workspace;

    public FMLTextDocumentService(){
        this(null);
    }

    public FMLTextDocumentService(FMLWorkspace workspace){
        this.workspace = workspace;
        this.completionProvider = new CompletionProvider(workspace);
        this.signatureHelpProvider = new SignatureHelpProvider(workspace);
    }
    
    /**
     * Connects the text document service to the LSP client.
     */
    public void connect(LanguageClient client){
        this.client = client;
    }
    
    
    /**
     * The outline of a document (CORE-F-35, phase 3): its VirtualModel, concepts, properties and behaviours
     */
    @Override
    public CompletableFuture<List<Either<SymbolInformation, DocumentSymbol>>> documentSymbol(DocumentSymbolParams params) {
        if (workspace == null) {
            return CompletableFuture.completedFuture(Collections.emptyList());
        }
        return workspace.query(params.getTextDocument().getUri(), FMLOutline::symbols).thenApply(symbols -> {
            List<Either<SymbolInformation, DocumentSymbol>> result = new ArrayList<>();
            if (symbols != null) {
                for (DocumentSymbol symbol : symbols) {
                    result.add(Either.forRight(symbol));
                }
            }
            return result;
        });
    }

    @Override
    public CompletableFuture<Either<List<CompletionItem>, CompletionList>> completion(CompletionParams params) {
    	return completionProvider.provide(params, documents);
    }

    /**
     * What the call the caret is in could be calling, and its argument at the caret (CORE-F-42)
     */
    @Override
    public CompletableFuture<SignatureHelp> signatureHelp(SignatureHelpParams params) {
        return signatureHelpProvider.provide(params, documents);
    }

    /**
     * The documentation of a proposal (CORE-F-42), read from the model when the client shows it
     */
    @Override
    public CompletableFuture<CompletionItem> resolveCompletionItem(CompletionItem unresolved) {
        return completionProvider.resolve(unresolved);
    }
    

    /**
     * The hover: what the word under the cursor refers to, from the model (CORE-F-35, phase 3), or else the description of a keyword
     */
    @Override
    public CompletableFuture<Hover> hover(HoverParams params) {
        if (workspace == null) {
            return hoverProvider.provide(params, documents);
        }
        return workspace.query(params.getTextDocument().getUri(),
                query -> FMLNavigation.hover(query, params.getPosition().getLine(), params.getPosition().getCharacter()))
                .thenCompose(hover -> hover != null ? CompletableFuture.completedFuture(hover) : hoverProvider.provide(params, documents));
    }

    /**
     * Go to definition (CORE-F-35, phase 3): where the object the word under the cursor refers to is declared
     */
    @Override
    public CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> definition(DefinitionParams params) {
        if (workspace == null) {
            return CompletableFuture.completedFuture(Either.forLeft(Collections.emptyList()));
        }
        return workspace.query(params.getTextDocument().getUri(),
                query -> FMLNavigation.definition(query, params.getPosition().getLine(), params.getPosition().getCharacter()))
                .thenApply(locations -> Either.forLeft(locations != null ? locations : Collections.<Location> emptyList()));
    }
    
    
    @Override
    public CompletableFuture<WorkspaceEdit> rename(RenameParams params) {
        return renameProvider.provide(params, documents);
    } 
    
    /**
     * Handles opening a document. Stores its initial content.
     */
    @Override
    public void didOpen(DidOpenTextDocumentParams params) {
    	String uri = params.getTextDocument().getUri();
        String text = params.getTextDocument().getText();
        documents.put(uri, text);
        if (workspace != null) {
            workspace.documentOpened(uri, text);
        }
    }
    
    /**
     * Handles content changes in a document. Updates the in-memory content.
     */
    @Override
    public void didChange(DidChangeTextDocumentParams params) {
    	String uri = params.getTextDocument().getUri();
        String newText = params.getContentChanges().get(0).getText();
        documents.put(uri, newText);
        if (workspace != null) {
            workspace.documentChanged(uri, newText);
        }
    }
    
    /**
     * Handles closing a document. Removes it from in-memory storage.
     */
    @Override
    public void didClose(DidCloseTextDocumentParams params) {
    	documents.remove(params.getTextDocument().getUri());
        if (workspace != null) {
            workspace.documentClosed(params.getTextDocument().getUri());
        }
    }
    
    /**
     * Handles saving a document. Nothing to do: with full synchronization, the content is already known from {@code didChange}.
     */
    @Override
    public void didSave(DidSaveTextDocumentParams params) {
    }
    
}
