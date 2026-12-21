package org.openflexo.foundation.fml.completion;

/** Lets a front end stop a completion that is no longer wanted (a newer keystroke, a protocol cancellation) */
@FunctionalInterface
public interface CancellationToken {

	CancellationToken NONE = () -> false;

	boolean isCancelled();
}
