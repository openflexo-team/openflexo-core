package org.openflexo.foundation.lsp.workspace;

import java.util.Arrays;
import java.util.List;

import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.openflexo.p2pp.RawSource.RawSourceFragment;
import org.openflexo.p2pp.RawSource.RawSourcePosition;

/**
 * Converts the positions of the FML tools into positions of the Language Server Protocol, for one text.
 *
 * <ul>
 * <li>LSP: line and character both start at 0; a character is a UTF-16 code unit, which is what a Java {@code char} is.</li>
 * <li>{@link RawSourcePosition} (pretty-print fragments): line starts at 1, {@code pos} at 0. Its absolute offset counts one character per
 * line break, whatever the line break is (see {@link RawSourcePosition#getOffset()}): lines are split here the same way.</li>
 * <li>SableCC tokens ({@link org.openflexo.foundation.fml.parser.ParseException}): line and column both start at 1.</li>
 * </ul>
 *
 * A position outside the text is brought back into it, so that a client never receives a range it would reject.
 */
public class TextPositions {

	private final List<String> rows;

	public TextPositions(String text) {
		// The same split as RawSource
		rows = Arrays.asList(text.split("\r\n|\r|\n", -1));
	}

	/**
	 * @param line
	 *            0-based line
	 * @param character
	 *            0-based character
	 */
	public Position position(int line, int character) {
		if (line < 0) {
			return new Position(0, 0);
		}
		if (line >= rows.size()) {
			int last = rows.size() - 1;
			return new Position(last, rows.get(last).length());
		}
		return new Position(line, Math.max(0, Math.min(character, rows.get(line).length())));
	}

	/**
	 * @return the range of a pretty-print fragment
	 */
	public Range range(RawSourceFragment fragment) {
		RawSourcePosition start = fragment.getStartPosition();
		RawSourcePosition end = fragment.getEndPosition();
		return new Range(position(start.getLine() - 1, start.getPos()), position(end.getLine() - 1, end.getPos()));
	}

	/**
	 * @param offset
	 *            absolute offset as computed by {@link RawSourcePosition#getOffset()} (one character per line break)
	 */
	public Position positionOfOffset(int offset) {
		if (offset <= 0) {
			return new Position(0, 0);
		}
		int remaining = offset;
		for (int line = 0; line < rows.size(); line++) {
			int length = rows.get(line).length();
			if (remaining <= length) {
				return new Position(line, remaining);
			}
			remaining -= length + 1;
		}
		return position(rows.size(), 0);
	}

	/**
	 * @return the range given by an absolute offset and a length (semantic analysis issues and warnings)
	 */
	public Range rangeOfOffset(int offset, int length) {
		return new Range(positionOfOffset(offset), positionOfOffset(offset + Math.max(0, length)));
	}

	/**
	 * @return the range of a SableCC token
	 * @param line
	 *            1-based line of the token
	 * @param column
	 *            1-based column of the token
	 */
	public Range rangeOfToken(int line, int column, int length) {
		Position start = position(line - 1, column - 1);
		Position end = position(line - 1, column - 1 + Math.max(0, length));
		return new Range(start, end);
	}

	/**
	 * @return the range of the first line, for a diagnostic that has no position of its own
	 */
	public Range startOfText() {
		return new Range(new Position(0, 0), position(0, Integer.MAX_VALUE));
	}
}
