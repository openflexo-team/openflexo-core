package org.openflexo.foundation.fml.completion;

/**
 * A range of a text, in characters: {@code start} included, {@code end} excluded. Front ends convert it to their own positions (a line and
 * a character for the language server, an offset for the editor).
 */
public record TextRange(int start, int end) {

	public TextRange {
		if (start < 0 || end < start) {
			throw new IllegalArgumentException("Invalid range [" + start + ", " + end + ")");
		}
	}

	public int length() {
		return end - start;
	}

	public static TextRange empty(int offset) {
		return new TextRange(offset, offset);
	}
}
