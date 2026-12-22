package org.openflexo.foundation.lsp.workspace;

import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Recognizes the folders of a workspace that are not loaded (CORE-F-39). Those where a build tool writes hold copies of the units, with the
 * same URIs:
 * <ul>
 * <li>a {@code .classpath} of one of its parents declares it as an output folder (Eclipse, hence also the {@code bin/} of Buildship),</li>
 * <li>or it is named {@code build} beside a Gradle build file, or {@code target} beside a {@code pom.xml}.</li>
 * </ul>
 * The hidden folders ({@code .git}, {@code .gradle}) and {@code node_modules} hold no unit, and most of the files of a checkout.<br>
 * The rule only reads the disk: it holds for any client, and for a folder added later. While a folder is loaded ({@link #remember()}), each
 * decision is taken once: asking the disk again for each file took most of the time of the load (CORE-D-117).
 */
class IgnoredFolders {

	private static final Logger logger = Logger.getLogger(IgnoredFolders.class.getPackage().getName());

	/** The output folders declared by a .classpath, with the date of the file they were read at */
	private static final class Outputs {
		private final long lastModified;
		private final Set<File> folders;

		private Outputs(long lastModified, Set<File> folders) {
			this.lastModified = lastModified;
			this.folders = folders;
		}
	}

	private final Map<File, Outputs> classpaths = new ConcurrentHashMap<>();

	/** The decisions taken since {@link #remember()}, null when none is kept */
	private volatile Memory memory;

	private static final class Memory {
		private final Map<File, Boolean> decisions = new ConcurrentHashMap<>();
		private final Map<File, Set<File>> outputs = new ConcurrentHashMap<>();
	}

	/** Keep the decisions, supposing that the disk does not change, until {@link #forget()} */
	void remember() {
		memory = new Memory();
	}

	void forget() {
		memory = null;
	}

	/**
	 * @return true when supplied file is an ignored folder, or lies in one, below supplied root (the root itself never is: a folder the
	 *         client opens is loaded)
	 */
	boolean isIgnored(File file, File root) {
		File absolute = file.getAbsoluteFile();
		File rootFile = root.getAbsoluteFile();
		return absolute.toPath().startsWith(rootFile.toPath()) && isIgnored(absolute, rootFile, memory);
	}

	private boolean isIgnored(File file, File root, Memory memory) {
		if (file.equals(root)) {
			return false;
		}
		Boolean known = memory != null ? memory.decisions.get(file) : null;
		if (known == null) {
			known = isIgnored(file.getParentFile(), root, memory) || isIgnoredItself(file, root, memory);
			if (memory != null) {
				memory.decisions.put(file, known);
			}
		}
		return known;
	}

	private boolean isIgnoredItself(File file, File root, Memory memory) {
		File parent = file.getParentFile();
		String name = file.getName();
		if (name.startsWith(".") || name.equals("node_modules")) {
			return true;
		}
		if (name.equals("build") && (new File(parent, "build.gradle").isFile() || new File(parent, "build.gradle.kts").isFile())) {
			return true;
		}
		if (name.equals("target") && new File(parent, "pom.xml").isFile()) {
			return true;
		}
		// A .classpath above the folder, up to the root
		for (File project = parent; project != null; project = project.getParentFile()) {
			if (declaredOutputs(project, memory).contains(file)) {
				return true;
			}
			if (project.equals(root)) {
				break;
			}
		}
		return false;
	}

	private Set<File> declaredOutputs(File project, Memory memory) {
		return memory != null ? memory.outputs.computeIfAbsent(project, this::declaredOutputs) : declaredOutputs(project);
	}

	private Set<File> declaredOutputs(File project) {
		File classpath = new File(project, ".classpath");
		long lastModified = classpath.lastModified();
		if (lastModified == 0) {
			return Collections.emptySet();
		}
		Outputs outputs = classpaths.get(classpath);
		if (outputs == null || outputs.lastModified != lastModified) {
			outputs = new Outputs(lastModified, readOutputs(classpath, project));
			classpaths.put(classpath, outputs);
		}
		return outputs.folders;
	}

	private static Set<File> readOutputs(File classpath, File project) {
		Set<File> folders = new HashSet<>();
		try {
			DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
			factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
			NodeList entries = factory.newDocumentBuilder().parse(classpath).getElementsByTagName("classpathentry");
			for (int i = 0; i < entries.getLength(); i++) {
				Element entry = (Element) entries.item(i);
				// The default output folder, and the one proper to a source folder
				String path = "output".equals(entry.getAttribute("kind")) ? entry.getAttribute("path") : entry.getAttribute("output");
				// An empty path, or the project itself (classes written beside the sources), excludes nothing
				if (!path.isEmpty() && !path.equals(".")) {
					folders.add(new File(project, path).getAbsoluteFile());
				}
			}
		} catch (Exception e) {
			logger.log(Level.WARNING, "FML language server: cannot read " + classpath, e);
		}
		return folders;
	}
}
