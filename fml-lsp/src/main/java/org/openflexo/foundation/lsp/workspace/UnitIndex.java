package org.openflexo.foundation.lsp.workspace;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The units of folders about to be loaded, with what their text says of their URI and of what they refer to (CORE-F-45). Nothing is parsed:
 * the index only tells in which order to load the units, and what a unit must wait for. What it cannot tell makes a document wait for the
 * end of the load.
 */
class UnitIndex {

	private static final Logger logger = Logger.getLogger(UnitIndex.class.getPackage().getName());

	private static final Pattern URI = Pattern.compile("@URI\\s*\\(\\s*\"([^\"]+)\"");
	private static final Pattern NAMESPACE = Pattern.compile("(?m)^\\s*namespace\\s+\"([^\"]*)\"\\s+as\\s+(\\w+)");
	private static final Pattern IMPORT = Pattern.compile("(?m)^\\s*import\\s+([^;]*);");
	/** What follows import, but for a Java class: [resource], Type NAME from [resource], Type NAME from [resource:object] */
	private static final Pattern RESOURCE_IMPORT = Pattern.compile("(?s)(?:.*\\s(\\w+)\\s+from\\s*)?\\[([^\\]]*)\\]\\s*");
	private static final Pattern TERM = Pattern.compile("\"([^\"]*)\"|(\\w+)|([+:])");
	private static final Pattern QUOTED_URI = Pattern.compile("\"(\\w+://[^\"\\s]+)\"");

	/** What a text refers to */
	private static final class References {
		/** The URIs of the imported resources, and the ones that could not be read (null) */
		private final Set<String> imports = new LinkedHashSet<>();
		/** The other URIs of the text: a reference when one is that of a unit */
		private final Set<String> quoted = new LinkedHashSet<>();
	}

	private static final class Unit {
		private final File directory;
		/** The outermost unit that contains it, itself if none: the platform finds a contained unit through its container */
		private final File root;
		private final String uri;
		private final References references;
		private final List<Unit> contained = new ArrayList<>();
		private Unit container;

		private Unit(File directory, File root, String uri, References references) {
			this.directory = directory;
			this.root = root;
			this.uri = uri;
			this.references = references;
		}
	}

	/** What a document needs before it is analysed */
	static final class Closure {
		/** The directories of the units to load, the outermost ones, in no particular order */
		final Set<File> roots = new LinkedHashSet<>();
		/** The URIs of the resources that must be known */
		final Set<String> uris = new LinkedHashSet<>();
		/** Whether the index knows all that the document needs, and could read it: otherwise it waits for the end of the load */
		boolean complete = true;
	}

	private final Map<File, Unit> byDirectory = new HashMap<>();
	private final Map<File, Unit> byCanonicalFile = new HashMap<>();
	private final Map<String, Unit> byURI = new HashMap<>();
	/** The URIs of several units: which of them is kept depends on the order of the load, which is then not changed */
	private final Set<String> duplicated = new HashSet<>();

	/** Read the units among the files of a folder, containers before contained units as a walk of the disk lists them */
	void add(Collection<File> files) {
		for (File directory : files) {
			if (!directory.getName().endsWith(".fml")) {
				continue;
			}
			File file = new File(directory, directory.getName());
			if (!file.isFile()) {
				continue;
			}
			try {
				String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
				Unit container = byDirectory.get(directory.getParentFile());
				Unit unit = new Unit(directory, container != null ? container.root : directory, uri(directory, text, container),
						references(text));
				if (byDirectory.putIfAbsent(directory, unit) != null) {
					// In two folders, one nested in the other
					if (unit.uri != null) {
						duplicated.add(unit.uri);
					}
					continue;
				}
				byCanonicalFile.put(file.getCanonicalFile(), unit);
				if (container != null) {
					unit.container = container;
					container.contained.add(unit);
				}
				if (unit.uri != null && byURI.putIfAbsent(unit.uri, unit) != null) {
					duplicated.add(unit.uri);
				}
			} catch (IOException e) {
				logger.log(Level.FINE, "FML language server: cannot read " + file, e);
			}
		}
	}

	private static String uri(File directory, String text, Unit container) {
		if (container != null) {
			return container.uri != null ? container.uri + "/" + directory.getName() : null;
		}
		Matcher matcher = URI.matcher(text);
		return matcher.find() ? matcher.group(1) : null;
	}

	/** @return true when one of the units among supplied files has the URI of another unit */
	boolean holdsDuplicates(Collection<File> files) {
		for (File file : files) {
			Unit unit = byDirectory.get(file);
			if (unit != null && unit.uri != null && duplicated.contains(unit.uri)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * @return what a document needs, directly or not, whose text may not be the one of its file
	 */
	Closure closure(File file, String text) throws IOException {
		Closure closure = new Closure();
		Set<Unit> visited = new HashSet<>();
		Unit unit = byCanonicalFile.get(file.getCanonicalFile());
		if (unit != null) {
			visit(unit, visited, closure);
		}
		follow(references(text), visited, closure);
		return closure;
	}

	private void visit(Unit unit, Set<Unit> visited, Closure closure) {
		if (!visited.add(unit)) {
			return;
		}
		closure.roots.add(unit.root);
		if (unit.uri == null || duplicated.contains(unit.uri)) {
			closure.complete = false;
		}
		else {
			closure.uris.add(unit.uri);
		}
		if (unit.container != null) {
			visit(unit.container, visited, closure);
		}
		for (Unit contained : unit.contained) {
			visit(contained, visited, closure);
		}
		follow(unit.references, visited, closure);
	}

	private void follow(References references, Set<Unit> visited, Closure closure) {
		for (String uri : references.imports) {
			if (uri == null) {
				closure.complete = false;
				continue;
			}
			Unit imported = unit(uri);
			if (imported != null) {
				visit(imported, visited, closure);
			}
			else {
				closure.uris.add(uri);
			}
		}
		for (String uri : references.quoted) {
			Unit referenced = unit(uri);
			if (referenced != null) {
				visit(referenced, visited, closure);
			}
		}
	}

	/** The platform accepts the URI of a unit without its suffix */
	private Unit unit(String uri) {
		Unit unit = byURI.get(uri);
		return unit != null ? unit : byURI.get(uri + ".fml");
	}

	private static References references(String text) {
		References references = new References();
		Map<String, String> namespaces = new HashMap<>();
		Matcher matcher = NAMESPACE.matcher(text);
		while (matcher.find()) {
			namespaces.put(matcher.group(2), matcher.group(1));
		}
		Set<String> imported = new HashSet<>();
		matcher = IMPORT.matcher(text);
		while (matcher.find()) {
			if (!matcher.group(1).contains("[")) {
				continue;
			}
			Matcher resource = RESOURCE_IMPORT.matcher(matcher.group(1));
			if (!resource.matches()) {
				references.imports.add(null);
				continue;
			}
			addImport(resource.group(2), namespaces, imported, references);
			if (resource.group(1) != null) {
				imported.add(resource.group(1));
			}
		}
		matcher = QUOTED_URI.matcher(text);
		while (matcher.find()) {
			references.quoted.add(matcher.group(1));
		}
		return references;
	}

	/** The resource of an import: strings and namespaces, concatenated; what follows a colon is an object of that resource */
	private static void addImport(String expression, Map<String, String> namespaces, Set<String> imported, References references) {
		StringBuilder uri = new StringBuilder();
		Matcher term = TERM.matcher(expression);
		while (term.find()) {
			if (term.group(1) != null) {
				uri.append(term.group(1));
			}
			else if (term.group(2) != null) {
				String namespace = namespaces.get(term.group(2));
				if (namespace == null) {
					// An object of a resource imported before, which is itself among the imports; or a name this index does not understand
					if (!imported.contains(term.group(2))) {
						references.imports.add(null);
					}
					return;
				}
				uri.append(namespace);
			}
			else if (term.group(3).equals(":")) {
				break;
			}
		}
		references.imports.add(uri.length() > 0 ? uri.toString() : null);
	}
}
