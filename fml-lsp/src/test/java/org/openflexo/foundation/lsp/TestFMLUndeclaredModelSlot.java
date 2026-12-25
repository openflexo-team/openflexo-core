package org.openflexo.foundation.lsp;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

import org.junit.Test;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.UnresolvedRole;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;
import org.openflexo.foundation.resource.ResourceIssue;

/**
 * CORE-D-125: a unit uses a model slot whose class is on the classpath but that no technology adapter declares. The unit and the others of
 * its folder are found and load, and the missing technology adapter is reported on the unit. The whole folder used to be left out, by a
 * NullPointerException.
 */
public class TestFMLUndeclaredModelSlot {

	private static final String URI = "http://openflexo.org/test/lsp/undeclared/";

	private static File unit(File folder, String name, String use, String role) throws Exception {
		File directory = new File(folder, name + ".fml");
		directory.mkdirs();
		File file = new File(directory, name + ".fml");
		Files.write(file.toPath(), (use + "@URI(\"" + URI + name + ".fml\")\n@Version(\"0.1\")\nmodel " + name + " {\n" + role
				+ "\tString name;\n}\n").getBytes(StandardCharsets.UTF_8));
		return file;
	}

	private static FMLCompilationUnit load(FMLWorkspace workspace, File unit) throws Exception {
		FMLCompilationUnit[] loaded = new FMLCompilationUnit[1];
		Exception[] failure = new Exception[1];
		workspace.runInModelThread(() -> {
			try {
				CompilationUnitResource resource = workspace.findResource(unit.toURI().toString());
				assertNotNull(unit.getName() + " is not found", resource);
				loaded[0] = resource.getResourceData();
			} catch (Exception e) {
				failure[0] = e;
			}
		});
		if (failure[0] != null) {
			throw failure[0];
		}
		assertNotNull(unit.getName() + " is not loaded", loaded[0]);
		assertNotNull(loaded[0].getVirtualModel().getDeclaredProperty("name"));
		return loaded[0];
	}

	@Test
	public void theFolderIsLoaded() throws Exception {
		File folder = Files.createTempDirectory("fml-lsp-undeclared").toFile();
		File undeclared = unit(folder, "Undeclared", "use " + UndeclaredModelSlot.class.getName() + " as TA;\n",
				"\tString data with TA::UndeclaredModelSlot();\n");
		File withType = unit(folder, "WithType", "use " + UndeclaredModelSlot.class.getName() + " as TA;\n", "\tSomeType(a=\"b\") data;\n");
		File other = unit(folder, "Other", "", "");

		FMLWorkspace workspace = new FMLWorkspace(new StandaloneFMLServiceManager(), 0);
		try {
			workspace.open(Collections.singletonList(folder));
			workspace.waitLoaded(60, TimeUnit.SECONDS);
			load(workspace, other);
			// Types specific to a technology are looked for in the adapter of each model slot used
			load(workspace, withType);
			FMLCompilationUnit unit = load(workspace, undeclared);
			// The class is there: the role is a model slot of that class
			assertTrue(unit.getVirtualModel().getDeclaredProperty("data") instanceof UndeclaredModelSlot);
			// What is missing is reported on the resource
			assertTrue(unit.getResource().getIssues().toString(),
					unit.getResource().getIssues().stream().anyMatch(i -> i.getKind() == ResourceIssue.Kind.MISSING_TECHNOLOGY_ADAPTER));
		} finally {
			workspace.close();
		}
	}

	/** CORE-D-126: the same for a model slot whose class cannot be loaded, reported as that of an absent technology adapter */
	@Test
	public void theFolderIsLoadedWithABrokenModelSlot() throws Exception {
		File folder = Files.createTempDirectory("fml-lsp-broken").toFile();
		File broken = unit(folder, "Broken", "use org.openflexo.foundation.lsp.BrokenModelSlot as TA;\n",
				"\tString data with TA::BrokenModelSlot();\n");
		File other = unit(folder, "Other", "", "");

		FMLWorkspace workspace = new FMLWorkspace(new StandaloneFMLServiceManager(), 0);
		try {
			workspace.open(Collections.singletonList(folder));
			workspace.waitLoaded(60, TimeUnit.SECONDS);
			load(workspace, other);
			FMLCompilationUnit unit = load(workspace, broken);
			assertTrue(unit.getVirtualModel().getDeclaredProperty("data") instanceof UnresolvedRole);
			assertTrue(unit.getPrettyPrintDelegate().getSemanticAnalysisWarnings().stream()
					.anyMatch(w -> w.getMessage().contains("org.openflexo.foundation.lsp.BrokenModelSlot, which cannot be loaded")
							&& w.getMessage().contains("NoClassDefFoundError")));
		} finally {
			workspace.close();
		}
	}
}
