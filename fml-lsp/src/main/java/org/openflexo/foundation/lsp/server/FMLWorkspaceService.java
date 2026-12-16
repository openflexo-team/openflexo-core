package org.openflexo.foundation.lsp.server;

import org.eclipse.lsp4j.DidChangeConfigurationParams;
import org.eclipse.lsp4j.DidChangeWatchedFilesParams;
import org.eclipse.lsp4j.services.WorkspaceService;

/**
 * Workspace service for the FML Language Server.
 * 
 * The server has no setting and watches no file yet: both notifications are accepted and ignored (clients send them unasked, and a
 * notification never gets a response).
 */
public class FMLWorkspaceService implements WorkspaceService{
    @Override
    public void didChangeConfiguration(DidChangeConfigurationParams params) {
    }

    @Override
    public void didChangeWatchedFiles(DidChangeWatchedFilesParams params) {
    }
}
