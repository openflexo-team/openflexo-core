package org.openflexo.foundation.lsp.completion;

import org.eclipse.lsp4j.Position;

/**
 * Converts between the positions of the protocol (a line and a character, both counted from 0, a character being a UTF-16 unit) and the
 * offsets of a text in characters, the line breaks counting for what they are in the text ({@code \n}, {@code \r\n} or {@code \r}).
 */
public final class BufferPositions {

	private BufferPositions() {
	}

	/** @return the offset of a position; a position beyond the end of its line, or of the text, is brought back into it */
	public static int offsetOf(String text, Position position) {
		int line = 0;
		int i = 0;
		while (line < position.getLine() && i < text.length()) {
			i = endOfLine(text, i) + lineBreakLength(text, endOfLine(text, i));
			line++;
		}
		if (line < position.getLine()) {
			return text.length();
		}
		return Math.min(i + Math.max(0, position.getCharacter()), endOfLine(text, i));
	}

	/** @return the position of an offset of the text */
	public static Position positionOf(String text, int offset) {
		int target = Math.max(0, Math.min(offset, text.length()));
		int line = 0;
		int lineStart = 0;
		while (true) {
			int end = endOfLine(text, lineStart);
			int next = end + lineBreakLength(text, end);
			if (target <= end || next > text.length() || end == text.length()) {
				return new Position(line, target - lineStart);
			}
			if (target < next) {
				// In the middle of a line break (between \r and \n): the end of the line
				return new Position(line, end - lineStart);
			}
			line++;
			lineStart = next;
		}
	}

	/** @return the offset of the line break that ends the line starting at {@code from}, or the length of the text */
	private static int endOfLine(String text, int from) {
		int i = from;
		while (i < text.length() && text.charAt(i) != '\n' && text.charAt(i) != '\r') {
			i++;
		}
		return i;
	}

	private static int lineBreakLength(String text, int at) {
		if (at >= text.length()) {
			return 0;
		}
		return text.charAt(at) == '\r' && at + 1 < text.length() && text.charAt(at + 1) == '\n' ? 2 : 1;
	}
}
