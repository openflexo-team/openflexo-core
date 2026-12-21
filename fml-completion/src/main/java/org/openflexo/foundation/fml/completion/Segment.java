package org.openflexo.foundation.fml.completion;

/**
 * A piece of the text a proposal inserts. A template is a list of segments, so that each front end renders it in its own syntax (an LSP
 * snippet, an RSyntaxTextArea template) without the contributors writing the parameters of a behaviour twice.
 */
public sealed interface Segment {

	/** Literal text */
	record Text(String text) implements Segment {
	}

	/** A place to fill in, numbered from 1 in the order of tabulation; the default text is shown and selected */
	record Placeholder(int index, String defaultText) implements Segment {
	}

	/** Where the caret ends once the template is filled in */
	record Cursor() implements Segment {
	}

	/** The one and only place where the caret ends */
	Segment CURSOR = new Cursor();
}
