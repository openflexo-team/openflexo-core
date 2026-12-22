package org.openflexo.foundation.lsp.workspace;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

import org.openflexo.foundation.resource.DirectoryResourceCenter;
import org.openflexo.foundation.resource.FlexoResourceCenterService;
import org.openflexo.foundation.technologyadapter.TechnologyAdapter;
import org.openflexo.pamela.annotations.ImplementationClass;
import org.openflexo.pamela.annotations.ModelEntity;
import org.openflexo.pamela.exceptions.ModelDefinitionException;
import org.openflexo.pamela.factory.PamelaModelFactory;

/**
 * The resource center of a workspace folder of the client: a directory resource center that leaves out the folders where a build tool
 * writes, the hidden ones and the like ({@link IgnoredFolders}, CORE-F-39)
 */
@ModelEntity
@ImplementationClass(WorkspaceResourceCenter.WorkspaceResourceCenterImpl.class)
public interface WorkspaceResourceCenter extends DirectoryResourceCenter {

	static WorkspaceResourceCenter newInstance(File folder, FlexoResourceCenterService service)
			throws IOException, ModelDefinitionException {
		PamelaModelFactory factory = new PamelaModelFactory(WorkspaceResourceCenter.class);
		WorkspaceResourceCenter center = factory.newInstance(WorkspaceResourceCenter.class);
		center.setBaseArtefact(folder);
		center.setFlexoResourceCenterService(service);
		center.update();
		if (service.isDirectoryWatchingEnabled()) {
			center.startDirectoryWatching();
		}
		return center;
	}

	/**
	 * Run an exploration of this resource center, which iterates on its files once per resource factory: the folder is walked once, for all
	 * of them, and is supposed not to change meanwhile (a change is notified by the client afterwards)
	 */
	void load(Runnable loading);

	/** As {@link #load(Runnable)}, in an order that supplied schedule may change while the load runs (CORE-F-45) */
	void load(Runnable loading, LoadSchedule schedule);

	/**
	 * List the files of this resource center now: {@link #load} uses that list, rather than walking the folder itself
	 * 
	 * @return the files, in the order they are explored
	 */
	List<File> prepareLoad();

	/** Decides of the course of a load (CORE-F-45) */
	interface LoadSchedule {

		/**
		 * Called between two files: the exploration is not in the middle of a resource, which makes it a safe place to use the model
		 * 
		 * @param afterFirst
		 *            whether the last file explored was one of {@link #first()}
		 */
		void betweenFiles(boolean afterFirst);

		/** The files to explore first, whatever the resource center they belong to; files are only ever added at the end */
		List<File> first();
	}

	abstract class WorkspaceResourceCenterImpl extends DirectoryResourceCenterImpl implements WorkspaceResourceCenter {

		private final IgnoredFolders ignoredFolders = new IgnoredFolders();

		private volatile boolean loading = false;

		/** The files of this resource center, once asked for while it is loaded, null otherwise */
		private volatile List<File> files;

		private LoadSchedule schedule;

		/** The exploration the schedule drives; another one started before its end, by an adapter activated meanwhile, is not */
		private ScheduledIterator scheduled;

		@Override
		public boolean isIgnorable(File file, TechnologyAdapter<?> technologyAdapter) {
			return super.isIgnorable(file, technologyAdapter)
					|| getRootDirectory() != null && ignoredFolders.isIgnored(file, getRootDirectory());
		}

		@Override
		public List<File> prepareLoad() {
			ignoredFolders.remember();
			files = walk();
			return files;
		}

		private List<File> walk() {
			List<File> walked = new ArrayList<>();
			super.iterator().forEachRemaining(walked::add);
			return Collections.unmodifiableList(walked);
		}

		@Override
		public void load(Runnable task) {
			load(task, null);
		}

		@Override
		public void load(Runnable task, LoadSchedule loadSchedule) {
			if (loading) {
				// An adapter activated by a unit found during the load
				task.run();
				return;
			}
			if (files == null) {
				ignoredFolders.remember();
			}
			loading = true;
			schedule = loadSchedule;
			try {
				task.run();
			} finally {
				loading = false;
				schedule = null;
				scheduled = null;
				files = null;
				ignoredFolders.forget();
			}
		}

		/** An adapter activated after the load, by the first unit that uses it, explores the whole folder again */
		@Override
		public void activateTechnology(TechnologyAdapter<?> technologyAdapter) {
			load(() -> super.activateTechnology(technologyAdapter));
		}

		@Override
		public Iterator<File> iterator() {
			if (!loading) {
				return super.iterator();
			}
			if (files == null) {
				files = walk();
			}
			if (schedule == null || scheduled != null && !scheduled.isExhausted()) {
				return files.iterator();
			}
			scheduled = new ScheduledIterator(files, schedule);
			return scheduled;
		}
	}

	/** Goes through all the files of a list, once each, those the schedule asks for first */
	class ScheduledIterator implements Iterator<File> {

		private final List<File> files;
		private final LoadSchedule schedule;
		/** The place of each file in the list, built when the schedule asks for a first file */
		private Map<File, Integer> places;
		/** The files given before their turn */
		private final Set<File> early = new HashSet<>();
		private int nextPlace = 0;
		private int nextFirst = 0;
		private File next;
		private boolean lastWasFirst = false;
		private boolean exhausted = false;

		ScheduledIterator(List<File> files, LoadSchedule schedule) {
			this.files = files;
			this.schedule = schedule;
		}

		boolean isExhausted() {
			return exhausted;
		}

		@Override
		public boolean hasNext() {
			if (next == null && !exhausted) {
				schedule.betweenFiles(lastWasFirst);
				lastWasFirst = false;
				next = findNext();
				exhausted = next == null;
			}
			return next != null;
		}

		private File findNext() {
			List<File> first = schedule.first();
			while (nextFirst < first.size()) {
				File file = first.get(nextFirst++);
				if (places == null) {
					places = new HashMap<>();
					for (int i = 0; i < files.size(); i++) {
						places.put(files.get(i), i);
					}
				}
				Integer place = places.get(file);
				if (place != null && place >= nextPlace && early.add(file)) {
					lastWasFirst = true;
					return file;
				}
			}
			while (nextPlace < files.size()) {
				File file = files.get(nextPlace++);
				if (!early.contains(file)) {
					return file;
				}
			}
			return null;
		}

		@Override
		public File next() {
			if (!hasNext()) {
				throw new NoSuchElementException();
			}
			File returned = next;
			next = null;
			return returned;
		}
	}
}
