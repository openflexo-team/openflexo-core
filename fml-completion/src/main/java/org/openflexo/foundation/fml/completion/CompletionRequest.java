package org.openflexo.foundation.fml.completion;

import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.parser.FMLObjectNode;

/**
 * What a front end asks: complete the text at an offset.
 *
 * <p>
 * The text is the text being typed, which often does not parse ({@code a.}, {@code foo(}); {@code unit} and {@code rootNode} are the ones of
 * the last good parse and may be null (a front end that has none yet, a test). The engine reads the place of the caret from the text, and
 * what is known there from the unit.
 * </p>
 *
 * @param unit
 *            the compilation unit of the last good parse, or null
 * @param rootNode
 *            its node, whose positions refer to the text of that parse, or null
 * @param parsedText
 *            the text {@code rootNode} was parsed from (what its positions refer to), or null when it is {@code text}
 * @param text
 *            the text being typed
 * @param offset
 *            the caret, in characters from the start of the text
 */
public record CompletionRequest(FMLCompilationUnit unit, FMLObjectNode<?, ?, ?> rootNode, String parsedText, String text, int offset,
		Trigger trigger, CancellationToken cancellation) {

	public CompletionRequest {
		if (text == null) {
			throw new IllegalArgumentException("text");
		}
		if (offset < 0 || offset > text.length()) {
			throw new IllegalArgumentException("offset " + offset + " is not in the text of length " + text.length());
		}
		trigger = trigger != null ? trigger : Trigger.INVOKED;
		cancellation = cancellation != null ? cancellation : CancellationToken.NONE;
	}

	/** @return the text the positions of {@link #rootNode()} refer to */
	public String textOfRootNode() {
		return parsedText != null ? parsedText : text;
	}

	/** A request on a text alone: nothing is known of the unit */
	public static CompletionRequest ofText(String text, int offset) {
		return new CompletionRequest(null, null, null, text, offset, Trigger.INVOKED, CancellationToken.NONE);
	}
}
