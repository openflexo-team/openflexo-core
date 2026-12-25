package org.openflexo.foundation.technologyadapter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Test;
import org.openflexo.foundation.fml.FMLTechnologyAdapter;
import org.openflexo.foundation.resource.FlexoResourceCenter;
import org.openflexo.foundation.test.OpenflexoTestCase;

/**
 * CORE-D-126: a technology adapter of the classpath that cannot be instantiated is left out, and the others are loaded. It used to stop
 * the initialization of the application.
 */
public class TestBrokenTechnologyAdapter extends OpenflexoTestCase {

	private static final String UNLINKABLE = "org.openflexo.absent.UnlinkableTechnologyAdapter";

	/** Fails as an adapter does when a library is missing from the classpath */
	public static class BrokenTechnologyAdapter extends WorkingTechnologyAdapter {
		public BrokenTechnologyAdapter() {
			throw new NoClassDefFoundError("org/openflexo/absent/Library");
		}
	}

	public static class WorkingTechnologyAdapter extends TechnologyAdapter<WorkingTechnologyAdapter> {
		@Override
		public String getName() {
			return "Working technology adapter";
		}

		@Override
		public String getIdentifier() {
			return "WORKING";
		}

		@Override
		protected String getLocalizationDirectory() {
			return "FlexoLocalization/FMLTechnologyAdapter";
		}

		@Override
		public <I> boolean isIgnorable(FlexoResourceCenter<I> resourceCenter, I contents) {
			return false;
		}

		@Override
		public TechnologyAdapterBindingFactory getTechnologyAdapterBindingFactory() {
			return null;
		}
	}

	@Test
	public void theOtherAdaptersAreLoaded() throws Exception {
		File classpath = Files.createTempDirectory("broken-ta").toFile();
		File services = new File(classpath, "META-INF/services/" + TechnologyAdapter.class.getName());
		services.getParentFile().mkdirs();
		// The ways to fail, before the adapter that works: a class that is not there, one whose superclass is not, a constructor that fails
		Files.write(services.toPath(), ("org.openflexo.absent.AbsentTechnologyAdapter\n" + UNLINKABLE + "\n" + BrokenTechnologyAdapter.class.getName() + "\n"
				+ WorkingTechnologyAdapter.class.getName() + "\n").getBytes(StandardCharsets.UTF_8));

		ClassLoader previous = Thread.currentThread().getContextClassLoader();
		try (URLClassLoader loader = new URLClassLoader(new URL[] { classpath.toURI().toURL() }, previous) {
			@Override
			protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
				if (UNLINKABLE.equals(name)) {
					// What defining a class whose superclass is missing does
					throw new NoClassDefFoundError("org/openflexo/absent/Superclass");
				}
				return super.loadClass(name, resolve);
			}
		}) {
			Thread.currentThread().setContextClassLoader(loader);
			instanciateTestServiceManager();
		} finally {
			Thread.currentThread().setContextClassLoader(previous);
			services.delete();
			services.getParentFile().delete();
			services.getParentFile().getParentFile().delete();
			classpath.delete();
		}

		TechnologyAdapterService service = serviceManager.getTechnologyAdapterService();
		assertNotNull(service.getTechnologyAdapter(FMLTechnologyAdapter.class));
		assertNotNull("the adapter that works is not loaded", service.getTechnologyAdapter(WorkingTechnologyAdapter.class));
		assertNull(service.getTechnologyAdapter((Class) BrokenTechnologyAdapter.class));
		assertEquals(1, service.getTechnologyAdapters().stream().filter(ta -> ta instanceof WorkingTechnologyAdapter).count());
	}
}
