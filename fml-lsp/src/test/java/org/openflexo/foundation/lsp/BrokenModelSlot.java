package org.openflexo.foundation.lsp;

import org.openflexo.foundation.technologyadapter.FreeModelSlot;

/**
 * A model slot whose class is there but cannot be loaded, as when a library its technology adapter needs is missing, for
 * {@link TestFMLUndeclaredModelSlot}
 */
@SuppressWarnings("rawtypes")
public interface BrokenModelSlot extends FreeModelSlot {

	Object LIBRARY = missingLibrary();

	static Object missingLibrary() {
		throw new NoClassDefFoundError("org/openflexo/absent/Library");
	}
}
