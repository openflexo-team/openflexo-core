package org.openflexo.foundation.lsp;

import org.openflexo.foundation.DefaultFlexoServiceManager;
import org.openflexo.foundation.action.FlexoUndoManager;
import org.openflexo.foundation.resource.DefaultResourceCenterService;
import org.openflexo.foundation.resource.FlexoResourceCenterService;

/**
 * The service manager of an FML language server alone in its process (CORE-F-36), built by {@link FMLLanguageServerLauncher} before it
 * registers the {@link LSPService}:
 * <ul>
 * <li>no directory watching: a watcher would reload a resource in its own thread, outside the model thread of the server, whenever the
 * client saves a file. {@link DefaultFlexoServiceManager} ignores its flag and always watches (CORE-D-109), hence the override;</li>
 * <li>no undo: nothing is ever undone here, and every edit of every analysis would otherwise pile up in one recording that is never
 * closed;</li>
 * <li>no {@code .metadata} file written: the resource centers read those they find but keep what they compute in memory, so that the
 * server adds no file to the folders of the user (CORE-D-107).</li>
 * </ul>
 * The resource centers of the client's folders are added by the {@link org.openflexo.foundation.lsp.workspace.FMLWorkspace} at
 * {@code initialize}; those declared on the classpath are loaded at construction, as in any service manager.
 */
public class StandaloneFMLServiceManager extends DefaultFlexoServiceManager {

	public StandaloneFMLServiceManager() {
		super(null, false, false);
		// The loading of the resource centers of the classpath, in the constructor, has already opened a recording: stop it (before
		// disabling: a disabled undo manager does not stop a recording), then drop the history
		FlexoUndoManager undoManager = getEditingContext().getUndoManager();
		if (undoManager.getCurrentEdition() != null) {
			undoManager.stopRecording(undoManager.getCurrentEdition());
		}
		undoManager.setEnabled(false);
		undoManager.discardAllEdits();
	}

	@Override
	protected FlexoResourceCenterService createResourceCenterService(boolean enableDirectoryWatching) {
		return DefaultResourceCenterService.getNewInstance(false, false, false);
	}
}
