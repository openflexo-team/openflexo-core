package org.openflexo.foundation.lsp.workspace;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.ServiceLoader;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.MessageType;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.services.LanguageClient;
import org.openflexo.foundation.DefaultFlexoServiceManager;
import org.openflexo.foundation.FlexoService;
import org.openflexo.foundation.FlexoServiceManager;
import org.openflexo.foundation.action.FlexoUndoManager;
import org.openflexo.foundation.fml.FMLTechnologyAdapter;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.fml.rt.FMLRTTechnologyAdapter;
import org.openflexo.foundation.lsp.LSPService;
import org.openflexo.foundation.resource.DefaultResourceCenterService;
import org.openflexo.foundation.resource.DirectoryResourceCenter;
import org.openflexo.foundation.resource.FlexoResourceCenterService;
import org.openflexo.foundation.technologyadapter.TechnologyAdapterService;

/**
 * The view of the FML resources of a standalone language server (CORE-F-35): a service manager of its own, one resource center per
 * workspace folder of the client, and the analysis of the open documents.
 *
 * <ul>
 * <li>A document open in the editor is authoritative: its text replaces, in memory only, the content of its resource. Nothing is ever
 * saved.</li>
 * <li>Every access to the model goes through one thread (the model is not made for concurrent access): the loading of the resource
 * centers, then each analysis, in the order they were asked for.</li>
 * <li>An analysis asked while the text keeps changing is delayed, and replaced by the next one.</li>
 * </ul>
 */
public class FMLWorkspace {

	private static final Logger logger = Logger.getLogger(FMLWorkspace.class.getPackage().getName());

	/** Default delay between the last change of a document and its analysis */
	public static final long DEFAULT_ANALYSIS_DELAY_MS = 300;

	private final long analysisDelayMs;
	private final ScheduledExecutorService modelThread;
	private final FMLDocumentAnalyzer analyzer = new FMLDocumentAnalyzer();
	/** Analyses scheduled and not started yet, by document URI (accessed from the threads of lsp4j and the model thread) */
	private final Map<String, ScheduledFuture<?>> pendingAnalyses = new HashMap<>();
	/** The documents open in the client: diagnostics are published for them only (a document closed during its analysis gets none) */
	private final Set<String> openDocuments = ConcurrentHashMap.newKeySet();

	private volatile LanguageClient client;
	private FlexoServiceManager serviceManager;
	private Future<?> loading;

	public FMLWorkspace() {
		this(DEFAULT_ANALYSIS_DELAY_MS);
	}

	public FMLWorkspace(long analysisDelayMs) {
		this.analysisDelayMs = analysisDelayMs;
		modelThread = Executors.newSingleThreadScheduledExecutor(runnable -> {
			Thread thread = new Thread(runnable, "FML language server model");
			thread.setDaemon(true);
			return thread;
		});
	}

	public void connect(LanguageClient client) {
		this.client = client;
	}

	/**
	 * Create the service manager and a resource center for each folder, in the model thread: returns at once
	 */
	public void open(List<File> workspaceFolders) {
		loading = modelThread.submit(() -> {
			try {
				serviceManager = createServiceManager();
				FlexoResourceCenterService centerService = serviceManager.getResourceCenterService();
				for (File folder : workspaceFolders) {
					DirectoryResourceCenter center = DirectoryResourceCenter.instanciateNewDirectoryResourceCenter(folder, centerService);
					centerService.addToResourceCenters(center);
					logger.info("FML language server: resource center " + folder);
				}
			} catch (Exception e) {
				logger.log(Level.SEVERE, "FML language server: cannot open the workspace", e);
				logToClient(MessageType.Error, "FML language server: cannot open the workspace: " + e);
			}
		});
	}

	/**
	 * A service manager that does not register {@link LSPService}: that one would open its own socket inside this server
	 */
	private static FlexoServiceManager createServiceManager() {
		FlexoServiceManager manager = new DefaultFlexoServiceManager(null, false, false) {
			@Override
			protected void registerAvailableServices() {
				for (FlexoService service : ServiceLoader.load(FlexoService.class)) {
					if (!(service instanceof LSPService)) {
						registerService(service);
					}
				}
			}

			/**
			 * Without directory watching: DefaultFlexoServiceManager ignores the flag and always watches. A watcher would reload a
			 * resource in its own thread, outside the model thread, whenever the client saves a file
			 */
			@Override
			protected FlexoResourceCenterService createResourceCenterService(boolean enableDirectoryWatching) {
				return DefaultResourceCenterService.getNewInstance(false, false);
			}
		};
		// Nothing is ever undone here: without this, every edit of every analysis would pile up in one recording that is never closed.
		// The loading of the resource centers of the classpath, in the constructor, has already opened one: close it and drop the history
		FlexoUndoManager undoManager = manager.getEditingContext().getUndoManager();
		if (undoManager.getCurrentEdition() != null) {
			// Before disabling: a disabled undo manager does not stop a recording
			undoManager.stopRecording(undoManager.getCurrentEdition());
		}
		undoManager.setEnabled(false);
		undoManager.discardAllEdits();
		TechnologyAdapterService technologyAdapterService = manager.getTechnologyAdapterService();
		technologyAdapterService.activateTechnologyAdapter(technologyAdapterService.getTechnologyAdapter(FMLTechnologyAdapter.class), true);
		technologyAdapterService.activateTechnologyAdapter(technologyAdapterService.getTechnologyAdapter(FMLRTTechnologyAdapter.class),
				true);
		return manager;
	}

	/**
	 * @return the service manager, once the workspace is loaded (null before)
	 */
	public FlexoServiceManager getServiceManager() {
		return serviceManager;
	}

	/**
	 * Wait until the resource centers are loaded (for the tests)
	 */
	public void waitLoaded(long timeout, TimeUnit unit) throws Exception {
		if (loading != null) {
			loading.get(timeout, unit);
		}
	}

	/**
	 * A document was opened: analyse it at once
	 */
	public void documentOpened(String uri, String text) {
		openDocuments.add(uri);
		schedule(uri, text, 0);
	}

	/**
	 * The text of a document changed: analyse it after a delay, unless it changes again before
	 */
	public void documentChanged(String uri, String text) {
		schedule(uri, text, analysisDelayMs);
	}

	/**
	 * A document was closed: forget its pending analysis and its diagnostics, and release its validation report. The diagnostics are
	 * cleared from the model thread, after any analysis already running, so that it cannot publish after them. Its resource keeps the
	 * text of the buffer until phase 2 (CORE-F-35) brings it back to the disk.
	 */
	public void documentClosed(String uri) {
		openDocuments.remove(uri);
		synchronized (pendingAnalyses) {
			ScheduledFuture<?> pending = pendingAnalyses.remove(uri);
			if (pending != null) {
				pending.cancel(false);
			}
		}
		modelThread.execute(() -> {
			try {
				if (serviceManager != null) {
					CompilationUnitResource resource = findResource(uri);
					if (resource != null) {
						analyzer.forget(resource);
					}
				}
			} catch (IOException e) {
				logger.log(Level.WARNING, "FML language server: cannot find the resource of " + uri, e);
			}
			publish(uri, Collections.emptyList());
		});
	}

	private void schedule(String uri, String text, long delayMs) {
		synchronized (pendingAnalyses) {
			ScheduledFuture<?> pending = pendingAnalyses.remove(uri);
			if (pending != null) {
				pending.cancel(false);
			}
			// The task removes its own entry only: a newer analysis may have replaced it in the map meanwhile
			ScheduledFuture<?>[] self = new ScheduledFuture<?>[1];
			self[0] = modelThread.schedule(() -> {
				synchronized (pendingAnalyses) {
					pendingAnalyses.remove(uri, self[0]);
				}
				analyse(uri, text);
			}, delayMs, TimeUnit.MILLISECONDS);
			pendingAnalyses.put(uri, self[0]);
		}
	}

	/** Run in the model thread */
	private void analyse(String uri, String text) {
		try {
			if (serviceManager == null) {
				// The workspace could not be opened, or was never: nothing to analyse with
				return;
			}
			CompilationUnitResource resource = findResource(uri);
			if (resource == null) {
				logToClient(MessageType.Info, "FML language server: " + uri
						+ " is not a FML unit of a workspace folder (a file Foo.fml inside a directory Foo.fml): it is not analysed");
				publish(uri, Collections.emptyList());
				return;
			}
			if (!resource.isLoaded()) {
				analyzer.setLoadedText(resource, readFile(uri));
			}
			List<Diagnostic> diagnostics = analyzer.analyse(resource, text);
			if (openDocuments.contains(uri)) {
				publish(uri, diagnostics);
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (Exception e) {
			// A defect of the server or of the platform, not of the document: say so, at the start of the document
			logger.log(Level.WARNING, "FML language server: analysis of " + uri + " failed", e);
			Diagnostic internal = new Diagnostic(new TextPositions(text).startOfText(),
					"Internal error of the FML language server, the document could not be analysed: " + e, DiagnosticSeverity.Error,
					FMLDocumentAnalyzer.SOURCE);
			publish(uri, Collections.singletonList(internal));
		}
	}

	/**
	 * @return the resource whose text is the file of supplied URI: the file {@code Foo.fml} inside the directory {@code Foo.fml}. The
	 *         serialization artefact of a resource of a directory resource center is that file; the directory is accepted too.
	 */
	public CompilationUnitResource findResource(String uri) throws IOException {
		File file = toFile(uri);
		if (file == null || file.getParentFile() == null || !file.getName().equals(file.getParentFile().getName())) {
			return null;
		}
		File canonicalFile = file.getCanonicalFile();
		File canonicalDirectory = canonicalFile.getParentFile();
		for (CompilationUnitResource resource : serviceManager.getVirtualModelLibrary().getCompilationUnitResources()) {
			Object artefact = resource.getIODelegate() != null ? resource.getIODelegate().getSerializationArtefact() : null;
			if (artefact instanceof File) {
				File canonicalArtefact = ((File) artefact).getCanonicalFile();
				if (canonicalArtefact.equals(canonicalFile) || canonicalArtefact.equals(canonicalDirectory)) {
					return resource;
				}
			}
		}
		return null;
	}

	private static File toFile(String uri) {
		try {
			URI parsed = new URI(uri);
			return "file".equals(parsed.getScheme()) ? new File(parsed) : null;
		} catch (Exception e) {
			return null;
		}
	}

	private static String readFile(String uri) throws IOException {
		return new String(Files.readAllBytes(toFile(uri).toPath()), StandardCharsets.UTF_8);
	}

	private void publish(String uri, List<Diagnostic> diagnostics) {
		LanguageClient currentClient = client;
		if (currentClient != null) {
			currentClient.publishDiagnostics(new PublishDiagnosticsParams(uri, diagnostics));
		}
	}

	private void logToClient(MessageType type, String message) {
		LanguageClient currentClient = client;
		if (currentClient != null) {
			currentClient.logMessage(new MessageParams(type, message));
		}
	}

	/**
	 * Run a task in the model thread and wait for it (for the tests)
	 */
	public void runInModelThread(Runnable task) throws InterruptedException, ExecutionException {
		modelThread.submit(task).get();
	}
}
