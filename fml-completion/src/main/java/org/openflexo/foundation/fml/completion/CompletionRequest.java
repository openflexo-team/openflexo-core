package org.openflexo.foundation.fml.completion;

import org.openflexo.foundation.fml.FMLCompilationUnit;

/**
 * What a front end asks: complete the text at an offset.
 *
 * <p>
 * The text is the text being typed, which often does not parse ({@code a.}, {@code foo(}); {@code unit} is the one of the last good parse and
 * may be null (a front end that has none yet, a test). The engine reads the place of the caret from the text, and what is known there from the
 * unit: it never relies on a position of the text that was parsed, since the text being typed is edited anywhere.
 * </p>
 *
 * @param unit
 *            the compilation unit of the last good parse, or null
 * @param text
 *            the text being typed
 * @param offset
 *            the caret, in characters from the start of the text
 */
public record CompletionRequest(FMLCompilationUnit unit, String text, int offset, Trigger trigger, CancellationToken cancellation) {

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

	/** A request on a text alone: nothing is known of the unit */
	public static CompletionRequest ofText(String text, int offset) {
		return new CompletionRequest(null, text, offset, Trigger.INVOKED, CancellationToken.NONE);
	}
}
