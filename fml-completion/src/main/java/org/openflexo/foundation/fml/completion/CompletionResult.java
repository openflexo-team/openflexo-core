package org.openflexo.foundation.fml.completion;

import java.util.List;

/**
 * The answer of the engine.
 *
 * @param items
 *            filtered by the prefix, ordered (best first), at most the cap of the engine
 * @param incomplete
 *            more proposals exist than the ones returned: the front end asks again when the text changes
 * @param site
 *            where the caret is: a front end that adds proposals of its own (templates, what the engine does not know yet) chooses them by it
 */
public record CompletionResult(List<FMLCompletion> items, boolean incomplete, Site site) {

	public static final CompletionResult EMPTY = new CompletionResult(List.of(), false, Site.NONE);

	public CompletionResult {
		items = List.copyOf(items);
		site = site != null ? site : Site.NONE;
	}
}
