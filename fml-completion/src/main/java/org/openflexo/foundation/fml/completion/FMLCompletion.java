package org.openflexo.foundation.fml.completion;

import java.util.List;
import java.util.function.Supplier;

/**
 * A proposal, neutral: no Swing, no protocol. The engine orders and filters the proposals; a front end maps them to its own items.
 *
 * @param label
 *            what is shown, and what the typed prefix is matched against unless {@code filterText} is given
 * @param kind
 *            what it is (an icon, a protocol kind)
 * @param detail
 *            one line: a signature, a type; null when there is none. Shown text: localized by the contributor.
 * @param documentation
 *            markdown, computed on demand (the engine never calls it; a front end does when the item is selected); null when there is none
 * @param insertion
 *            what it writes
 * @param additionalEdits
 *            edits elsewhere than at the caret (an import)
 * @param relevance
 *            set by the contributor, higher first; the engine adds what depends on the prefix
 * @param filterText
 *            what the prefix is matched against, when it is not the label; null otherwise
 * @param deprecated
 *            the proposal is shown struck out
 */
public record FMLCompletion(String label, Kind kind, String detail, Supplier<String> documentation, Insertion insertion,
		List<TextEdit> additionalEdits, double relevance, String filterText, boolean deprecated) {

	public FMLCompletion {
		additionalEdits = List.copyOf(additionalEdits);
	}

	public static FMLCompletion of(String label, Kind kind, Insertion insertion) {
		return new FMLCompletion(label, kind, null, null, insertion, List.of(), 0, null, false);
	}

	/** A keyword, written as it is, over the word being typed */
	public static FMLCompletion keyword(String keyword, TextRange replace) {
		return of(keyword, Kind.KEYWORD, Insertion.text(replace, keyword));
	}

	public FMLCompletion withDetail(String newDetail) {
		return new FMLCompletion(label, kind, newDetail, documentation, insertion, additionalEdits, relevance, filterText, deprecated);
	}

	public FMLCompletion withDocumentation(Supplier<String> newDocumentation) {
		return new FMLCompletion(label, kind, detail, newDocumentation, insertion, additionalEdits, relevance, filterText, deprecated);
	}

	public FMLCompletion withRelevance(double newRelevance) {
		return new FMLCompletion(label, kind, detail, documentation, insertion, additionalEdits, newRelevance, filterText, deprecated);
	}

	public FMLCompletion withAdditionalEdits(List<TextEdit> edits) {
		return new FMLCompletion(label, kind, detail, documentation, insertion, edits, relevance, filterText, deprecated);
	}

	public FMLCompletion withDeprecated(boolean isDeprecated) {
		return new FMLCompletion(label, kind, detail, documentation, insertion, additionalEdits, relevance, filterText, isDeprecated);
	}

	public FMLCompletion withFilterText(String text) {
		return new FMLCompletion(label, kind, detail, documentation, insertion, additionalEdits, relevance, text, deprecated);
	}

	/** @return the text the typed prefix is matched against */
	public String matchText() {
		return filterText != null ? filterText : label;
	}
}
