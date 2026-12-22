package org.openflexo.foundation.fml.completion.contributors;

import java.io.IOException;
import java.lang.module.ModuleDescriptor;
import java.lang.module.ModuleFinder;
import java.lang.module.ModuleReference;
import java.lang.reflect.Modifier;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeSet;
import java.util.TreeMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * The classes of the Java platform that FML may import: those of the exported packages of the {@code java.*} modules of the running JDK, by
 * simple name. Built once, on first use, from the runtime image; a class is loaded only to check that it is public.
 */
final class JavaClassIndex {

	private static final Logger logger = Logger.getLogger(JavaClassIndex.class.getPackage().getName());

	private static NavigableMap<String, List<String>> bySimpleName;
	private static final List<String> FIRST_PACKAGES = List.of("java.util", "java.lang", "java.time", "java.io", "java.math",
			"java.nio.file");
	private static final Set<String> packages = new TreeSet<>();

	private JavaClassIndex() {
	}

	/** @return the names of the packages directly under a package ({@code ""} for the roots), in order */
	static List<String> packagesUnder(String packageName) {
		index();
		String start = packageName.isEmpty() ? "" : packageName + ".";
		Set<String> found = new TreeSet<>();
		for (String exported : packages) {
			if (exported.startsWith(start)) {
				int dot = exported.indexOf('.', start.length());
				found.add(exported.substring(start.length(), dot < 0 ? exported.length() : dot));
			}
		}
		return new ArrayList<>(found);
	}

	/** @return the simple names of the public classes of a package */
	static List<String> publicClassesOf(String packageName) {
		List<String> found = new ArrayList<>();
		for (var entry : index().entrySet()) {
			String qualified = packageName + "." + entry.getKey();
			if (entry.getValue().contains(qualified) && isPublic(qualified)) {
				found.add(entry.getKey());
			}
		}
		return found;
	}

	/**
	 * @return the fully qualified names of the public classes whose simple name begins with the prefix (same case), ordered by simple name, at
	 *         most {@code max}
	 */
	static List<String> publicClassesStartingWith(String prefix, int max) {
		List<String> candidates = new ArrayList<>();
		for (var entry : index().tailMap(prefix, true).entrySet()) {
			if (!entry.getKey().startsWith(prefix)) {
				break;
			}
			candidates.addAll(entry.getValue());
		}
		// The packages that are used the most come first: the list is cut, Set must not be lost behind the classes of AWT
		candidates.sort(Comparator.comparingInt(JavaClassIndex::rankOfPackage));
		List<String> found = new ArrayList<>();
		for (String qualified : candidates) {
			if (isPublic(qualified)) {
				found.add(qualified);
				if (found.size() >= max) {
					break;
				}
			}
		}
		return found;
	}

	private static int rankOfPackage(String qualified) {
		int i = FIRST_PACKAGES.indexOf(qualified.substring(0, qualified.lastIndexOf('.')));
		return i < 0 ? FIRST_PACKAGES.size() : i;
	}

	private static boolean isPublic(String qualified) {
		try {
			Class<?> loaded = Class.forName(qualified, false, ClassLoader.getPlatformClassLoader());
			return Modifier.isPublic(loaded.getModifiers());
		} catch (ClassNotFoundException | LinkageError e) {
			return false;
		}
	}

	private static synchronized NavigableMap<String, List<String>> index() {
		if (bySimpleName == null) {
			NavigableMap<String, List<String>> index = new TreeMap<>();
			try {
				FileSystem runtime = FileSystems.getFileSystem(URI.create("jrt:/"));
				for (ModuleReference module : ModuleFinder.ofSystem().findAll()) {
					ModuleDescriptor descriptor = module.descriptor();
					if (!descriptor.name().startsWith("java.")) {
						continue;
					}
					for (ModuleDescriptor.Exports exported : descriptor.exports()) {
						if (!exported.isQualified()) {
							addPackage(index, runtime.getPath("modules", descriptor.name(), exported.source().replace('.', '/')),
									exported.source());
						}
					}
				}
				index.values().forEach(names -> names.sort(null));
			} catch (IOException | RuntimeException e) {
				logger.log(Level.WARNING, "The classes of the Java platform cannot be listed: no Java import is proposed", e);
			}
			bySimpleName = index;
		}
		return bySimpleName;
	}

	private static void addPackage(NavigableMap<String, List<String>> index, Path directory, String packageName) throws IOException {
		if (!Files.isDirectory(directory)) {
			return;
		}
		try (Stream<Path> files = Files.list(directory)) {
			files.forEach(file -> {
				packages.add(packageName);
				String name = file.getFileName().toString();
				if (name.endsWith(".class") && name.indexOf('$') < 0 && !name.endsWith("-info.class")) {
					String simple = name.substring(0, name.length() - ".class".length());
					index.computeIfAbsent(simple, k -> new ArrayList<>()).add(packageName + "." + simple);
				}
			});
		}
	}
}
