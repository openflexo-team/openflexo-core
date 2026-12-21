package org.openflexo.foundation.fml.completion;

import java.util.List;

/**
 * What a proposal writes: the range it replaces, and a template to put there.
 *
 * <p>
 * The syntax of a template is the one of the front end, not of the engine: this class only holds the neutral form.
 * </p>
 */
public record Insertion(TextRange replace, List<Segment> template) {

	public Insertion {
		template = List.copyOf(template);
	}

	/** Plain text */
	public static Insertion text(TextRange replace, String text) {
		return new Insertion(replace, List.of(new Segment.Text(text)));
	}

	/** @return the text that results when each placeholder keeps its default text: what a front end without templates inserts */
	public String plainText() {
		StringBuilder sb = new StringBuilder();
		for (Segment s : template) {
			if (s instanceof Segment.Text t) {
				sb.append(t.text());
			}
			else if (s instanceof Segment.Placeholder p) {
				sb.append(p.defaultText());
			}
		}
		return sb.toString();
	}

	/** @return the offset, in {@link #plainText()}, where the caret ends: its end when the template has no cursor */
	public int cursorOffsetInPlainText() {
		int offset = 0;
		for (Segment s : template) {
			if (s instanceof Segment.Text t) {
				offset += t.text().length();
			}
			else if (s instanceof Segment.Placeholder p) {
				offset += p.defaultText().length();
			}
			else {
				return offset;
			}
		}
		return offset;
	}
}
