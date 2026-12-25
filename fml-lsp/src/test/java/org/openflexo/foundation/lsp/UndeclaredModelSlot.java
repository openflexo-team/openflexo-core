package org.openflexo.foundation.lsp;

import org.openflexo.foundation.technologyadapter.FreeModelSlot;
import org.openflexo.pamela.annotations.ImplementationClass;
import org.openflexo.pamela.annotations.ModelEntity;

/**
 * A model slot that no technology adapter declares, for {@link TestFMLUndeclaredModelSlot} (a class of its own, as the model slots that
 * a unit names)
 */
@ModelEntity
@ImplementationClass(UndeclaredModelSlot.UndeclaredModelSlotImpl.class)
@SuppressWarnings({ "rawtypes", "unchecked" })
public interface UndeclaredModelSlot extends FreeModelSlot {

	public static abstract class UndeclaredModelSlotImpl extends FreeModelSlotImpl implements UndeclaredModelSlot {
	}
}
