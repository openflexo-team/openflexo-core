package org.openflexo.foundation.lsp.workspace;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import org.openflexo.foundation.lsp.workspace.UnitIndex.Closure;

/**
 * The course of a load of workspace folders (CORE-F-45): the units an open document needs are loaded first, and the document is ready to be
 * analysed as soon as they are, while the rest is not loaded yet.<br>
 * A document is only declared ready when its own unit and all that it imports, directly or not, are registered; an import that is unknown,
 * or not understood, makes it wait for the end.
 * Used by the model thread of {@link FMLWorkspace} only.
 */
class WorkspaceLoad {

	/** What is known of an open document, for one text of its buffer */
	private static final class Document {
		private final String text;
		private final Closure closure;
		private boolean ready = false;

		private Document(String text, Closure closure) {
			this.text = text;
			this.closure = closure;
		}
	}

	private final UnitIndex index = new UnitIndex();
	/** The folders not loaded yet, in the order the client gave them, with their files */
	private final Map<WorkspaceResourceCenter, List<File>> pending = new java.util.LinkedHashMap<>();
	private final List<File> first = new ArrayList<>();
	private final Set<File> firstSet = new HashSet<>();
	private final Map<String, Document> documents = new HashMap<>();
	private final Predicate<String> isKnownURI;
	private final Predicate<String> hasResource;

	/**
	 * @param isKnownURI
	 *            whether a resource of that URI is registered
	 * @param hasResource
	 *            whether the document of that URI (the one of the client) is the text of a registered unit
	 */
	WorkspaceLoad(Predicate<String> isKnownURI, Predicate<String> hasResource) {
		this.isKnownURI = isKnownURI;
		this.hasResource = hasResource;
	}

	/** Add a folder to load */
	void add(WorkspaceResourceCenter center) {
		List<File> files = center.prepareLoad();
		index.add(files);
		pending.put(center, files);
	}

	/** The folder to load now, null when none is left: the first one that holds a file to load first, else the next one */
	WorkspaceResourceCenter nextFolder() {
		WorkspaceResourceCenter next = null;
		for (Map.Entry<WorkspaceResourceCenter, List<File>> folder : pending.entrySet()) {
			if (next == null) {
				next = folder.getKey();
			}
			// Of two units with one URI the last one loaded is kept: a folder that holds one stays at its place
			if (!firstSet.isEmpty() && folder.getValue().stream().anyMatch(firstSet::contains)
					&& !index.holdsDuplicates(folder.getValue())) {
				next = folder.getKey();
				break;
			}
		}
		pending.remove(next);
		return next;
	}

	/** The directories of the units to load first */
	List<File> first() {
		return first;
	}

	/** An open document, with the text of its buffer: what it needs is loaded first */
	private Document document(String uri, File file, String text) throws IOException {
		Document document = documents.get(uri);
		if (document == null || !document.text.equals(text)) {
			document = new Document(text, index.closure(file, text));
			documents.put(uri, document);
			if (document.closure.complete) {
				for (File root : document.closure.roots) {
					if (firstSet.add(root)) {
						first.add(root);
					}
				}
			}
		}
		return document;
	}

	/**
	 * @return true when all that the document needs is registered: its analysis finds what it would find at the end of the load
	 */
	boolean isReady(String uri, File file, String text) throws IOException {
		Document document = document(uri, file, text);
		if (!document.ready && document.closure.complete) {
			document.ready = document.closure.uris.stream().allMatch(isKnownURI) && hasResource.test(uri);
		}
		return document.ready;
	}
}
