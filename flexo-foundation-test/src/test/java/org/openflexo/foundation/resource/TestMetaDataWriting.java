package org.openflexo.foundation.resource;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;

import org.junit.Test;
import org.openflexo.toolbox.FileSystemMetaDataManager;

/**
 * CORE-D-107: a resource center whose service does not write metadata adds no {@code .metadata} file to its folder, and keeps the date of
 * the metadata set in memory, which the technology adapters compare with the date of the file to know whether their cache is up to date
 */
public class TestMetaDataWriting {

	private static DirectoryResourceCenter newCenter(File directory, boolean writing) throws Exception {
		FlexoResourceCenterService service = DefaultResourceCenterService.getNewInstance(false, writing, false);
		return DirectoryResourceCenter.instanciateNewDirectoryResourceCenter(directory, service);
	}

	private static File fileOfAnHourAgo(File directory) throws Exception {
		File file = new File(directory, "model.xml");
		Files.write(file.toPath(), "<model/>".getBytes());
		assertTrue(file.setLastModified(System.currentTimeMillis() - 3600_000));
		return file;
	}

	@Test
	public void noMetaDataFileWithoutWriting() throws Exception {
		File directory = Files.createTempDirectory("metadata-off").toFile();
		File file = fileOfAnHourAgo(directory);
		FileSystemMetaDataManager manager = newCenter(directory, false).getMetaDataManager();

		// Before anything is set, the cache of the file is not up to date (no .metadata)
		assertFalse(file.lastModified() < manager.metaDataLastModified(file));
		manager.setProperty("schemaURI", "http://example.org/schema", file, true);
		manager.saveMetaDataProperties(file);

		assertFalse("a .metadata was written", new File(directory, ".metadata").exists());
		assertEquals("http://example.org/schema", manager.getProperty("schemaURI", file));
		// The metadata set in memory are more recent than the file: its cache is up to date
		assertTrue(file.lastModified() < manager.metaDataLastModified(file));

		// The file changes afterwards: its cache is no longer up to date
		assertTrue(file.setLastModified(System.currentTimeMillis() + 60_000));
		assertFalse(file.lastModified() < manager.metaDataLastModified(file));
	}

	@Test
	public void metaDataFileWithWriting() throws Exception {
		File directory = Files.createTempDirectory("metadata-on").toFile();
		File file = fileOfAnHourAgo(directory);
		FileSystemMetaDataManager manager = newCenter(directory, true).getMetaDataManager();

		manager.setProperty("schemaURI", "http://example.org/schema", file, true);

		assertTrue(new File(directory, ".metadata").exists());
		assertTrue(file.lastModified() < manager.metaDataLastModified(file));
	}
}
