package org.openflexo.foundation.lsp.server;

import java.io.File;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.lsp4j.DidChangeConfigurationParams;
import org.eclipse.lsp4j.DidChangeWatchedFilesParams;
import org.eclipse.lsp4j.DidChangeWorkspaceFoldersParams;
import org.eclipse.lsp4j.WorkspaceFolder;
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

	@Override
	public void didChangeWorkspaceFolders(DidChangeWorkspaceFoldersParams params) {
		if (workspace != null && params.getEvent() != null) {
			workspace.foldersChanged(folders(params.getEvent().getAdded()), folders(params.getEvent().getRemoved()));
		}
	}

	/** The folders of the file URIs; another URI has no resource center */
	static List<File> folders(List<WorkspaceFolder> workspaceFolders) {
		List<File> folders = new ArrayList<>();
		if (workspaceFolders != null) {
			for (WorkspaceFolder folder : workspaceFolders) {
				File file = file(folder.getUri());
				if (file != null) {
					folders.add(file);
				}
			}
		}
		return folders;
	}

	static File file(String uri) {
		try {
			URI parsed = new URI(uri);
			return "file".equals(parsed.getScheme()) ? new File(parsed) : null;
		} catch (Exception e) {
			return null;
		}
	}
}
