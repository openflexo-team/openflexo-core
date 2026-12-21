package org.openflexo.foundation.fml.completion;

import java.util.List;

/**
 * The answer of the engine.
 *
 * @param items
 *            filtered by the prefix, ordered (best first), at most the cap of the engine
 * @param incomplete
 *            more proposals exist than the ones returned: the front end asks again when the text changes
 */
public record CompletionResult(List<FMLCompletion> items, boolean incomplete) {

	public static final CompletionResult EMPTY = new CompletionResult(List.of(), false);

	public CompletionResult {
		items = List.copyOf(items);
	}
}
