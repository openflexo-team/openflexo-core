package org.openflexo.foundation.fml.completion;

/** How a completion was asked */
public enum Trigger {
	/** Explicitly (Ctrl+Space) */
	INVOKED,
	/** By typing a character that opens a completion (a dot, an opening parenthesis, an at sign) */
	CHARACTER,
	/** Again, because the previous answer was marked incomplete and the text changed */
	INCOMPLETE_RETRIGGER
}
