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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.FileEvent;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.MessageType;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.services.LanguageClient;
import org.openflexo.foundation.FlexoServiceManager;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.FMLTechnologyAdapter;
import org.openflexo.foundation.fml.VirtualModelLibrary;
import org.openflexo.foundation.fml.parser.FMLObjectNode;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.fml.parser.ParseException;
import org.openflexo.foundation.fml.rt.FMLRTTechnologyAdapter;
import org.openflexo.foundation.resource.FileSystemBasedResourceCenter;
import org.openflexo.foundation.resource.FlexoResourceCenterService;
import org.openflexo.foundation.technologyadapter.TechnologyAdapterService;

/**
 * The view of the FML resources of a language server (CORE-F-35): one resource center per workspace folder of the client, added to the
 * service manager given at construction (CORE-F-36: the standalone server gives a
 * {@link org.openflexo.foundation.lsp.StandaloneFMLServiceManager}), and the analysis of the open documents.
 *
 * <ul>
 * <li>A document open in the editor is authoritative: its text replaces, in memory only, the content of its resource. Nothing is ever
 * saved.</li>
 * <li>Every access to the model goes through one thread (the model is not made for concurrent access): the loading of the resource
 * centers, then each analysis, in the order they were asked for.</li>
 * <li>While resource centers are loaded, that thread interrupts the load between two files to run the analyses and the requests whose
 * document is ready; the units the open documents need are loaded first (CORE-F-45, {@link WorkspaceLoad}).</li>
 * <li>An analysis asked while the text keeps changing is delayed, and replaced by the next one.</li>
 * <li>When an analysis changes the model of a unit, the other open documents are analysed again: they may import it, directly or not
 * (CORE-F-35, phase 2).</li>
 * <li>A closed document, and a unit changed on the disk while it is not open, get the text of the disk again; a unit created or deleted
 * on the disk is added to its resource center (the file events the server asks the client for); a deletion is ignored (CORE-D-111).</li>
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
	/** The last text of each open document, analysed again when another unit changes */
	private final Map<String, String> openTexts = new ConcurrentHashMap<>();
	/** The URIs whose pending analysis must analyse the other open documents again if it changes the model (under pendingAnalyses) */
	private final Set<String> pendingCascades = new java.util.HashSet<>();
	/** The resource centers of the workspace folders (model thread) */
	private final List<FileSystemBasedResourceCenter> folderCenters = new java.util.ArrayList<>();

	private volatile LanguageClient client;
	private final FlexoServiceManager serviceManager;
	/** False until the workspace folders are open, and when they could not be: there is then nothing to analyse with */
	private volatile boolean opened = false;

	/** The loads of resource centers submitted to the model thread and not finished: a request queued behind them waits for them */
	private final AtomicInteger pendingLoads = new AtomicInteger();
	private Future<?> loading;

	/** The least time between two looks at the waiting tasks during a load */
	private static final long LOOK_PERIOD_NS = TimeUnit.MILLISECONDS.toNanos(10);

	/** The load in progress, null when there is none (model thread) */
	private WorkspaceLoad load;
	private long nextLook;
	/** The documents analysed at least once since they were opened */
	private final Set<String> analysedDocuments = ConcurrentHashMap.newKeySet();
	/** The documents analysed during the load, then again after it: published again if their diagnostics differ */
	private final Set<String> analysedDuringLoad = new java.util.HashSet<>();
	private final Set<String> analysedAgain = ConcurrentHashMap.newKeySet();
	/** The last diagnostics of the open documents (model thread) */
	private final Map<String, List<Diagnostic>> lastDiagnostics = new HashMap<>();

	/** The analyses and requests submitted to the model thread and not started, which a load may be interrupted for */
	private final List<WaitingTask> waitingTasks = new java.util.LinkedList<>();

	private static final class WaitingTask {
		/** The document that must be ready, null when the task needs none */
		private final String uri;
		private final long due;
		private final Runnable body;
		/** The answer to give when the task will never run, null when nobody waits for one */
		private final CompletableFuture<?> answer;
		private ScheduledFuture<?> future;

		private WaitingTask(String uri, long due, Runnable body, CompletableFuture<?> answer) {
			this.uri = uri;
			this.due = due;
			this.body = body;
			this.answer = answer;
		}
	}

	/**
	 * @param serviceManager
	 *            the service manager whose resources are analysed; from now on it is accessed from the model thread of this workspace only
	 */
	public FMLWorkspace(FlexoServiceManager serviceManager) {
		this(serviceManager, DEFAULT_ANALYSIS_DELAY_MS);
	}

	public FMLWorkspace(FlexoServiceManager serviceManager, long analysisDelayMs) {
		if (serviceManager == null) {
			throw new IllegalArgumentException("An FMLWorkspace needs a service manager");
		}
		this.serviceManager = serviceManager;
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
	 * Activate the FML technology adapters and add a resource center for each folder, in the model thread: returns at once. A folder that
	 * cannot be opened is reported to the client and skipped: the others are analysed
	 */
	public void open(List<File> workspaceFolders) {
		pendingLoads.incrementAndGet();
		loading = modelThread.submit(() -> {
			try {
				TechnologyAdapterService technologyAdapterService = serviceManager.getTechnologyAdapterService();
				technologyAdapterService.activateTechnologyAdapter(technologyAdapterService.getTechnologyAdapter(FMLTechnologyAdapter.class),
						true);
				technologyAdapterService
						.activateTechnologyAdapter(technologyAdapterService.getTechnologyAdapter(FMLRTTechnologyAdapter.class), true);
				opened = true;
				addFolders(workspaceFolders);
			} catch (Exception e) {
				logger.log(Level.SEVERE, "FML language server: cannot open the workspace", e);
				logToClient(MessageType.Error, "FML language server: cannot open the workspace: " + e);
			} finally {
				pendingLoads.decrementAndGet();
			}
		});
	}

	/**
	 * Model thread: add the resource centers of the workspace folders that have none yet, the units the open documents need first. The
	 * analyses and the requests that can be answered meanwhile are run between two files ({@link #runWaitingTasks})
	 */
	private void addFolders(List<File> folders) {
		load = new WorkspaceLoad(this::isKnownURI, this::hasResource);
		nextLook = 0;
		try {
			Set<File> added = new java.util.HashSet<>();
			for (File folder : folders) {
				try {
					if (folderCenter(folder) == null && added.add(folder.getCanonicalFile())) {
						load.add(WorkspaceResourceCenter.newInstance(folder, serviceManager.getResourceCenterService()));
					}
				} catch (Exception e) {
					cannotOpen(folder, e);
				}
			}
			WorkspaceResourceCenter.LoadSchedule schedule = new WorkspaceResourceCenter.LoadSchedule() {
				@Override
				public void betweenFiles(boolean afterFirst) {
					if (afterFirst) {
						// A document may be ready now
						nextLook = 0;
					}
					runWaitingTasks();
				}

				@Override
				public List<File> first() {
					return load.first();
				}
			};
			runWaitingTasks();
			for (WorkspaceResourceCenter center = load.nextFolder(); center != null; center = load.nextFolder()) {
				addFolder(center, schedule);
			}
		} finally {
			load = null;
			// What was found missing may be there now: a safety net, a document analysed during the load had all it refers to
			for (String uri : analysedDuringLoad) {
				String text = openTexts.get(uri);
				if (text != null) {
					analysedAgain.add(uri);
					schedule(uri, text, analysisDelayMs, false);
				}
			}
			analysedDuringLoad.clear();
		}
	}

	private void addFolder(WorkspaceResourceCenter center, WorkspaceResourceCenter.LoadSchedule schedule) {
		try {
			center.load(() -> serviceManager.getResourceCenterService().addToResourceCenters(center), schedule);
			folderCenters.add(center);
			logger.info("FML language server: resource center " + center.getRootDirectory());
		} catch (Exception e) {
			cannotOpen(center.getRootDirectory(), e);
		}
	}

	private void cannotOpen(File folder, Exception e) {
		logger.log(Level.WARNING, "FML language server: cannot open the folder " + folder, e);
		logToClient(MessageType.Error, "FML language server: cannot open the folder " + folder + ": " + e);
	}

	/** Model thread: whether a resource of supplied URI is registered; a unit is also known by its URI without its suffix */
	private boolean isKnownURI(String uri) {
		VirtualModelLibrary library = serviceManager.getVirtualModelLibrary();
		return library.getCompilationUnitResource(uri) != null || library.getCompilationUnitResource(uri + ".fml") != null
				|| serviceManager.getResourceManager().getResource(uri) != null;
	}

	private boolean hasResource(String uri) {
		try {
			return findResource(uri) != null;
		} catch (IOException e) {
			return false;
		}
	}

	/**
	 * Model thread, during a load and between two files: run the tasks that are due and whose document is ready, in the order they were
	 * submitted. Looking at them must not slow the load down: it is done from time to time.
	 */
	private void runWaitingTasks() {
		long start = System.nanoTime();
		if (nextLook != 0 && start - nextLook < 0 || isClosed()) {
			return;
		}
		long running = 0;
		for (WaitingTask task = nextWaitingTask(); task != null; task = nextWaitingTask()) {
			long taskStart = System.nanoTime();
			try {
				task.body.run();
			} catch (Throwable e) {
				// As the executor does for any other task: it must not stop the load
				logger.log(Level.WARNING, "FML language server: a task run during the load failed", e);
			}
			running += System.nanoTime() - taskStart;
		}
		long end = System.nanoTime();
		nextLook = end + Math.max(LOOK_PERIOD_NS, 10 * (end - start - running));
	}

	/** Model thread: the next task to run during the load, taken from the executor; null when there is none */
	private WaitingTask nextWaitingTask() {
		// Every open document is looked at, also one with no task due: the units it needs are loaded first
		for (Map.Entry<String, String> document : openTexts.entrySet()) {
			isReady(document.getKey(), document.getValue());
		}
		List<WaitingTask> candidates;
		synchronized (pendingAnalyses) {
			candidates = new java.util.ArrayList<>(waitingTasks);
		}
		long now = System.nanoTime();
		for (WaitingTask task : candidates) {
			if (task.due - now <= 0 && (task.uri == null || isReady(task.uri, openTexts.get(task.uri)))) {
				synchronized (pendingAnalyses) {
					// False when it was cancelled meanwhile
					if (waitingTasks.remove(task) && task.future.cancel(false)) {
						return task;
					}
				}
			}
		}
		return null;
	}

	/** Model thread, during a load: whether the open document can be analysed now */
	private boolean isReady(String uri, String text) {
		File file = toFile(uri);
		if (text == null || file == null) {
			return false;
		}
		try {
			return load.isReady(uri, file, text);
		} catch (IOException e) {
			return false;
		}
	}

	/**
	 * Under the lock of pendingAnalyses: submit a task that a load in progress may run between two files, instead of the executor after it
	 * 
	 * @param uri
	 *            the document that must be ready then, null when the task needs none
	 * @param answer
	 *            completed with null if the workspace is closed before the task runs; may be null
	 */
	private ScheduledFuture<?> submit(String uri, long delayMs, CompletableFuture<?> answer, Runnable body) {
		WaitingTask task = new WaitingTask(uri, System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(delayMs), body, answer);
		task.future = modelThread.schedule(() -> {
			synchronized (pendingAnalyses) {
				waitingTasks.remove(task);
			}
			body.run();
		}, delayMs, TimeUnit.MILLISECONDS);
		waitingTasks.add(task);
		return task.future;
	}

	/** Under the lock of pendingAnalyses: cancel a submitted task; false when it is started or done */
	private boolean cancel(ScheduledFuture<?> future) {
		waitingTasks.removeIf(task -> task.future == future);
		return future.cancel(false);
	}

	/** Model thread: the resource center of exactly this workspace folder, or null */
	private FileSystemBasedResourceCenter folderCenter(File folder) throws IOException {
		File canonical = folder.getCanonicalFile();
		for (FileSystemBasedResourceCenter center : folderCenters) {
			if (center.getRootDirectory().getCanonicalFile().equals(canonical)) {
				return center;
			}
		}
		return null;
	}

	/**
	 * Model thread: remove the resource center of a workspace folder. A unit that lies in two folders (a folder nested in another) is
	 * registered once, by one of them: the folders left that overlap the removed one are closed and opened again, so that they keep their
	 * units.
	 */
	private void removeFolder(File folder) {
		try {
			FileSystemBasedResourceCenter center = folderCenter(folder);
			if (center == null) {
				return;
			}
			List<File> overlapping = new java.util.ArrayList<>();
			File removed = center.getRootDirectory().getCanonicalFile();
			for (FileSystemBasedResourceCenter other : folderCenters) {
				File root = other.getRootDirectory().getCanonicalFile();
				if (other != center && (root.toPath().startsWith(removed.toPath()) || removed.toPath().startsWith(root.toPath()))) {
					overlapping.add(other.getRootDirectory());
				}
			}
			closeFolder(center);
			logger.info("FML language server: resource center removed " + folder);
			for (File other : overlapping) {
				closeFolder(folderCenter(other));
			}
			addFolders(overlapping);
		} catch (Exception e) {
			logger.log(Level.WARNING, "FML language server: cannot close the folder " + folder, e);
			logToClient(MessageType.Error, "FML language server: cannot close the folder " + folder + ": " + e);
		}
	}

	/** Model thread: unload the units of a resource center and remove it; nothing is saved nor deleted */
	private void closeFolder(FileSystemBasedResourceCenter center) {
		VirtualModelLibrary library = serviceManager.getVirtualModelLibrary();
		List<CompilationUnitResource> units = library.getCompilationUnitResources().stream()
				.filter(resource -> resource.getResourceCenter() == center).collect(Collectors.toList());
		// The validation reports of its units listen to them: released before the units are unloaded
		units.forEach(analyzer::release);
		center.stop();
		serviceManager.getResourceCenterService().removeFromResourceCenters(center);
		// The library keeps the units of a removed resource center (CORE-D-114)
		units.forEach(library::unregisterCompilationUnit);
		folderCenters.remove(center);
	}

	/**
	 * Folders added to and removed from the workspace of the client (CORE-F-44): their resource centers are added and removed, then the
	 * open documents are analysed again. Returns at once.
	 */
	public void foldersChanged(List<File> added, List<File> removed) {
		synchronized (pendingAnalyses) {
			if (isClosed()) {
				return;
			}
			pendingLoads.incrementAndGet();
			modelThread.execute(() -> {
				try {
					if (!opened) {
						return;
					}
					removed.forEach(this::removeFolder);
					addFolders(added);
					analyseOpenDocumentsAgain(null);
				} finally {
					pendingLoads.decrementAndGet();
				}
			});
		}
	}

	/**
	 * @return the service manager whose resources are analysed
	 */
	public FlexoServiceManager getServiceManager() {
		return serviceManager;
	}

	/**
	 * @return true while resource centers are being loaded or removed: the model thread then answers late the requests on a document that
	 *         is not ready, which takes long on a large workspace
	 */
	public boolean isLoading() {
		return pendingLoads.get() > 0;
	}

	/**
	 * @return true when the open document was analysed: its model can be asked, even while the rest of the workspace loads
	 */
	public boolean isAnalysed(String uri) {
		return analysedDocuments.contains(uri);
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
		synchronized (pendingAnalyses) {
			openDocuments.add(uri);
			openTexts.put(uri, text);
		}
		schedule(uri, text, 0, true);
	}

	/**
	 * The text of a document changed: analyse it after a delay, unless it changes again before
	 */
	public void documentChanged(String uri, String text) {
		synchronized (pendingAnalyses) {
			if (!openDocuments.contains(uri)) {
				return;
			}
			openTexts.put(uri, text);
			// Published even if the diagnostics are the same: the edit may have moved them in the editor
			analysedAgain.remove(uri);
		}
		schedule(uri, text, analysisDelayMs, true);
	}

	/**
	 * A document was closed: forget its pending analysis and its diagnostics, and release its validation report. The diagnostics are
	 * cleared from the model thread, after any analysis already running, so that it cannot publish after them. Its unit gets the text of
	 * the disk again, which the other open documents then see (CORE-F-35, phase 2).
	 */
	public void documentClosed(String uri) {
		synchronized (pendingAnalyses) {
			openDocuments.remove(uri);
			openTexts.remove(uri);
			analysedDocuments.remove(uri);
			pendingCascades.remove(uri);
			ScheduledFuture<?> pending = pendingAnalyses.remove(uri);
			if (pending != null) {
				cancel(pending);
			}
			if (isClosed()) {
				return;
			}
			// Under the lock, as in schedule(): close() cannot shut the thread down between the check and the submission
			submit(null, 0, null, () -> {
				try {
					if (opened) {
						CompilationUnitResource resource = findResource(uri);
						if (resource != null) {
							analyzer.forget(resource);
							if (mergeDiskText(resource, toFile(uri))) {
								analyseOpenDocumentsAgain(null);
							}
						}
					}
				} catch (IOException e) {
					logger.log(Level.WARNING, "FML language server: cannot find the resource of " + uri, e);
				}
				publish(uri, Collections.emptyList());
			});
		}
	}

	/**
	 * @param cascade
	 *            whether the analysis, if it changes the model, analyses the other open documents again; an analysis that replaces a
	 *            pending one keeps its cascade
	 */
	private void schedule(String uri, String text, long delayMs, boolean cascade) {
		synchronized (pendingAnalyses) {
			// A document closed meanwhile is not analysed: its unit has the text of the disk again (documentClosed removes it from the
			// open documents before taking this lock)
			if (isClosed() || !openDocuments.contains(uri)) {
				return;
			}
			ScheduledFuture<?> pending = pendingAnalyses.remove(uri);
			if (pending != null) {
				cancel(pending);
			}
			boolean cascading = cascade || pendingCascades.remove(uri);
			if (cascading) {
				pendingCascades.add(uri);
			}
			// The task removes its own entry only: a newer analysis may have replaced it in the map meanwhile
			ScheduledFuture<?>[] self = new ScheduledFuture<?>[1];
			self[0] = submit(uri, delayMs, null, () -> {
				synchronized (pendingAnalyses) {
					if (pendingAnalyses.remove(uri, self[0])) {
						pendingCascades.remove(uri);
					}
				}
				analyse(uri, text, cascading);
			});
			pendingAnalyses.put(uri, self[0]);
		}
	}

	/**
	 * Analyse again every open document but one (null for all), with the text of its buffer, after the usual delay: another unit
	 * changed, which they may import (CORE-F-35, phase 2). These analyses do not cascade.
	 */
	private void analyseOpenDocumentsAgain(String except) {
		for (String uri : openDocuments) {
			String text = openTexts.get(uri);
			if (text != null && !uri.equals(except)) {
				schedule(uri, text, analysisDelayMs, false);
			}
		}
	}

	/**
	 * Merge the text of the disk into the unit of a resource that is loaded, when it is not the text last merged (model thread)
	 * 
	 * @return true when the model changed
	 */
	private boolean mergeDiskText(CompilationUnitResource resource, File file) {
		if (!resource.isLoaded() || file == null || !file.isFile()) {
			return false;
		}
		try {
			String diskText = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
			boolean changed = analyzer.isNewText(resource, diskText);
			if (changed) {
				analyzer.merge(resource, diskText);
			}
			// The unit is its file again (also when the buffer had come back to it): it is not modified
			if (resource.isLoaded() && resource.isModified()) {
				resource.getLoadedResourceData().clearIsModified();
			}
			return changed;
		} catch (ParseException e) {
			// The unit keeps its model; the resource knows its text does not parse
			return false;
		} catch (Exception e) {
			logger.log(Level.WARNING, "FML language server: cannot merge the text of " + file, e);
			return false;
		}
	}

	/**
	 * Files changed on the disk, as reported by the client (the server asks it for the events of the FML units): a unit changed and not
	 * open gets the text of the disk, a unit created is added to its resource center, then the open documents are analysed again
	 * (CORE-F-35, phase 2). A deletion is ignored: the platform does not remove the resource of a deleted file (CORE-D-111). Returns at
	 * once.
	 */
	public void filesChanged(List<FileEvent> events) {
		synchronized (pendingAnalyses) {
			if (isClosed()) {
				return;
			}
			modelThread.execute(() -> {
				if (!opened) {
					return;
				}
				boolean changed = false;
				Set<CompilationUnitResource> openResources = new java.util.HashSet<>();
				for (String uri : openDocuments) {
					try {
						CompilationUnitResource resource = findResource(uri);
						if (resource != null) {
							openResources.add(resource);
						}
					} catch (IOException e) {
						logger.log(Level.FINE, "FML language server: no resource for " + uri, e);
					}
				}
				for (FileEvent event : events) {
					try {
						changed |= fileChanged(event, openResources);
					} catch (Exception e) {
						logger.log(Level.WARNING, "FML language server: cannot handle the change of " + event.getUri(), e);
					}
				}
				if (changed) {
					analyseOpenDocumentsAgain(null);
				}
			});
		}
	}

	/** Model thread; returns true when a unit was changed or added */
	private boolean fileChanged(FileEvent event, Set<CompilationUnitResource> openResources) throws IOException {
		File file = toFile(event.getUri());
		if (file == null) {
			return false;
		}
		// The event may be about the file Foo.fml or about its directory Foo.fml (the file of a unit is named after its directory); a
		// file Foo.fml that is not in a directory Foo.fml is no unit
		File unitFile = file.isDirectory() ? new File(file, file.getName()) : file;
		if (unitFile.getParentFile() == null || !unitFile.getName().equals(unitFile.getParentFile().getName())) {
			return false;
		}
		CompilationUnitResource resource = findResource(unitFile.toURI().toString());
		switch (event.getType()) {
			case Changed:
				// An open document: its buffer is authoritative
				return resource != null && !openResources.contains(resource) && mergeDiskText(resource, unitFile);
			case Created:
				if (resource != null) {
					// A unit replaced on the disk (deleted then created, as git or a copy do): the deletion was ignored (CORE-D-111),
					// the resource is still there; its new text is a change
					return !openResources.contains(resource) && mergeDiskText(resource, unitFile);
				}
				FileSystemBasedResourceCenter center = folderCenterOf(unitFile.getParentFile());
				if (center == null) {
					return false;
				}
				center.fileAdded(unitFile.getParentFile());
				return true;
			case Deleted:
				// Ignored: the platform does not remove the resource of a file deleted outside the application (CORE-D-111)
				return false;
			default:
				return false;
		}
	}

	/** The resource center of a workspace folder that contains supplied file, the deepest one */
	private FileSystemBasedResourceCenter folderCenterOf(File file) throws IOException {
		FileSystemBasedResourceCenter found = null;
		String path = file.getCanonicalPath();
		int foundLength = -1;
		for (FileSystemBasedResourceCenter center : folderCenters) {
			String root = center.getRootDirectory().getCanonicalPath();
			if ((path.equals(root) || path.startsWith(root + File.separator)) && root.length() > foundLength) {
				found = center;
				foundLength = root.length();
			}
		}
		return found;
	}

	/**
	 * Answer a request about an open document (outline, hover, definition: CORE-F-35, phase 3) in the model thread: an analysis of the
	 * document still pending is run first, so that the answer refers to the text of the buffer. The function gets the unit as last merged;
	 * the future gets null when the document is no FML unit of the workspace, or its unit has no node (never parsed), and when the
	 * function fails (logged).
	 */
	public <T> CompletableFuture<T> query(String uri, Function<FMLDocumentQuery, T> function) {
		return query(uri, false, function);
	}

	/**
	 * Answer a completion request (CORE-F-42): as {@link #query}, but also when the buffer does not parse, and without running the analysis
	 * still pending (it would be run, and its diagnostics published, at each keystroke that asks for a completion). A completion is asked while the
	 * text is being typed, so the buffer is most often not the text the unit was last merged with: the function gets both
	 * ({@link FMLDocumentQuery#getText()} and {@link FMLDocumentQuery#getBufferText()}) and reads the context where they agree.
	 */
	public <T> CompletableFuture<T> queryForCompletion(String uri, Function<FMLDocumentQuery, T> function) {
		return query(uri, true, function);
	}

	/** Run a computation in the model thread (the documentation of a proposal is read from the model); the future gets null if it fails */
	public <T> CompletableFuture<T> supplyInModelThread(Supplier<T> supplier) {
		CompletableFuture<T> result = new CompletableFuture<>();
		synchronized (pendingAnalyses) {
			if (isClosed()) {
				result.complete(null);
				return result;
			}
			submit(null, 0, result, () -> {
				try {
					result.complete(supplier.get());
				} catch (Exception e) {
					logger.log(Level.WARNING, "FML language server: a computation in the model thread failed", e);
					result.complete(null);
				}
			});
		}
		return result;
	}

	private <T> CompletableFuture<T> query(String uri, boolean allowStaleBuffer, Function<FMLDocumentQuery, T> function) {
		CompletableFuture<T> result = new CompletableFuture<>();
		synchronized (pendingAnalyses) {
			if (isClosed()) {
				result.complete(null);
				return result;
			}
			submit(uri, 0, result, () -> {
				try {
					if (result.isDone()) {
						// Nobody waits for it any more
						return;
					}
					if (!allowStaleBuffer) {
						runPendingAnalysis(uri);
					}
					result.complete(opened ? answer(uri, allowStaleBuffer, function) : null);
				} catch (Exception e) {
					logger.log(Level.WARNING, "FML language server: request on " + uri + " failed", e);
					result.complete(null);
				}
			});
		}
		return result;
	}

	/** Model thread: run now the analysis of a document still pending */
	private void runPendingAnalysis(String uri) {
		String text;
		boolean cascade;
		synchronized (pendingAnalyses) {
			ScheduledFuture<?> pending = pendingAnalyses.remove(uri);
			if (pending == null || !cancel(pending)) {
				return;
			}
			cascade = pendingCascades.remove(uri);
			text = openTexts.get(uri);
		}
		if (text != null) {
			analyse(uri, text, cascade);
		}
	}

	private <T> T answer(String uri, boolean allowStaleBuffer, Function<FMLDocumentQuery, T> function) throws IOException {
		CompilationUnitResource resource = findResource(uri);
		if (resource == null || !resource.isLoaded()) {
			return null;
		}
		FMLCompilationUnit unit = resource.getCompilationUnit();
		String text = analyzer.getMergedText(resource);
		// A buffer that does not parse: the model is that of an older text, whose positions are not those the client shows. Nothing is
		// answered rather than a wrong place
		String buffer = openTexts.get(uri);
		if (unit == null || text == null || (!allowStaleBuffer && buffer != null && !buffer.equals(text))
				|| !(unit.getPrettyPrintDelegate() instanceof FMLObjectNode)) {
			return null;
		}
		return function.apply(new FMLDocumentQuery(uri, resource, unit, (FMLObjectNode<?, ?, ?>) unit.getPrettyPrintDelegate(), text,
				buffer != null ? buffer : text, this::textOf, this::uriOf));
	}

	/**
	 * Model thread: the text the nodes of a unit refer to, the text last merged into it or else the text of its file; null when the unit is
	 * open with a buffer that does not parse (its nodes are those of an older text)
	 */
	private String textOf(CompilationUnitResource resource) {
		String merged = analyzer.getMergedText(resource);
		for (String uri : openDocuments) {
			try {
				if (findResource(uri) == resource) {
					String buffer = openTexts.get(uri);
					return buffer != null && buffer.equals(merged) ? merged : null;
				}
			} catch (IOException e) {
				return null;
			}
		}
		if (merged != null) {
			return merged;
		}
		String uri = fileURIOf(resource);
		try {
			return uri != null ? readFile(uri) : null;
		} catch (IOException e) {
			return null;
		}
	}

	/**
	 * @return the URI of the file of a unit (the file Foo.fml in the directory Foo.fml), for a definition in another unit; null when the
	 *         unit has no file (a resource center in a jar)
	 */
	/**
	 * Model thread: the URI a client knows a unit by: the URI it opened the document with, else the URI of its file
	 */
	private String uriOf(CompilationUnitResource resource) {
		for (String uri : openDocuments) {
			try {
				if (findResource(uri) == resource) {
					return uri;
				}
			} catch (IOException e) {
				// Not this one
			}
		}
		return fileURIOf(resource);
	}

	public static String fileURIOf(CompilationUnitResource resource) {
		Object artefact = resource != null && resource.getIODelegate() != null ? resource.getIODelegate().getSerializationArtefact() : null;
		if (!(artefact instanceof File)) {
			return null;
		}
		File file = (File) artefact;
		if (file.isDirectory()) {
			file = new File(file, file.getName());
		}
		// file:///... as the clients write it (File.toURI gives file:/...)
		return file.isFile() ? file.toPath().toUri().toString() : null;
	}

	/** Run in the model thread */
	private void analyse(String uri, String text, boolean cascade) {
		try {
			if (!openDocuments.contains(uri)) {
				// Closed after this analysis was scheduled: its unit has, or will have, the text of the disk
				return;
			}
			if (!opened) {
				// The workspace could not be opened, or was never: nothing to analyse with
				return;
			}
			if (load != null) {
				// Whatever its result
				analysedDuringLoad.add(uri);
			}
			CompilationUnitResource resource = findResource(uri);
			if (resource == null) {
				logToClient(MessageType.Info, "FML language server: " + uri
						+ " is not a FML unit of a workspace folder (a file Foo.fml inside a directory Foo.fml, not in a build output folder nor in a hidden one): it is not analysed");
				publish(uri, Collections.emptyList());
				return;
			}
			if (!resource.isLoaded() || !analyzer.knowsText(resource)) {
				// Loaded now, or already loaded through the import of another unit: its model is the text of the disk
				analyzer.setLoadedText(resource, readFile(uri));
			}
			boolean newText = analyzer.isNewText(resource, text);
			List<Diagnostic> diagnostics = analyzer.analyse(resource, text);
			boolean unchanged = analysedAgain.remove(uri) && diagnostics.equals(lastDiagnostics.get(uri));
			synchronized (pendingAnalyses) {
				if (openDocuments.contains(uri)) {
					analysedDocuments.add(uri);
				}
			}
			if (openDocuments.contains(uri) && !unchanged) {
				publish(uri, diagnostics);
			}
			// A text that parsed is now the text last merged: the model changed, the units that import it may have other diagnostics
			if (cascade && newText && !analyzer.isNewText(resource, text)) {
				analyseOpenDocumentsAgain(uri);
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (Exception | StackOverflowError | LinkageError | AssertionError e) {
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

	/** Model thread */
	private void publish(String uri, List<Diagnostic> diagnostics) {
		if (openDocuments.contains(uri)) {
			lastDiagnostics.put(uri, diagnostics);
		}
		else {
			lastDiagnostics.remove(uri);
		}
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
	 * Stop the model thread: pending analyses are dropped, and nothing is published any more. The service manager is left as it is: it
	 * belongs to whoever gave it
	 */
	public void close() {
		client = null;
		synchronized (pendingAnalyses) {
			for (ScheduledFuture<?> pending : pendingAnalyses.values()) {
				pending.cancel(false);
			}
			pendingAnalyses.clear();
			waitingTasks.stream().filter(task -> task.answer != null).forEach(task -> task.answer.complete(null));
			waitingTasks.clear();
			modelThread.shutdownNow();
		}
	}

	/**
	 * @return true once {@link #close()} was called
	 */
	public boolean isClosed() {
		return modelThread.isShutdown();
	}

	/**
	 * Run a task in the model thread and wait for it (for the tests)
	 */
	public void runInModelThread(Runnable task) throws InterruptedException, ExecutionException {
		modelThread.submit(task).get();
	}
}
