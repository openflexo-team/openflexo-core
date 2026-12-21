package org.openflexo.foundation.lsp.server;

import org.eclipse.lsp4j.DidChangeConfigurationParams;
import org.eclipse.lsp4j.DidChangeWatchedFilesParams;
import org.eclipse.lsp4j.services.WorkspaceService;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;

/**
 * Workspace service for the FML Language Server.
 * 
 * The server has no setting: that notification is accepted and ignored (clients send it unasked, and a notification never gets a
 * response). The file events of the FML units, which the server asks the client for (CORE-F-35, phase 2), go to the workspace.
 */
public class FMLWorkspaceService implements WorkspaceService {

	private final FMLWorkspace workspace;

	/**
	 * @param workspace
	 *            the view of the FML resources; null for a server that does not analyse FML
	 */
	public FMLWorkspaceService(FMLWorkspace workspace) {
		this.workspace = workspace;
	}

	@Override
	public void didChangeConfiguration(DidChangeConfigurationParams params) {
	}

	@Override
	public void didChangeWatchedFiles(DidChangeWatchedFilesParams params) {
		if (workspace != null && params.getChanges() != null && !params.getChanges().isEmpty()) {
			workspace.filesChanged(params.getChanges());
		}
	}
}
