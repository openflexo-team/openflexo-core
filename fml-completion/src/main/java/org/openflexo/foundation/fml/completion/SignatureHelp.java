package org.openflexo.foundation.fml.completion;

import java.util.List;
import java.util.function.Supplier;

/**
 * What a call being written could be calling, and where the caret is in its arguments: the help that a front end shows beside the caret.
 *
 * @param signatures
 *            the overloads, in the order of the model; never empty
 * @param activeSignature
 *            the first one that has an argument at the caret, else the first
 * @param activeParameter
 *            the argument the caret is in, from 0
 */
public record SignatureHelp(List<Signature> signatures, int activeSignature, int activeParameter) {

	/**
	 * @param label
	 *            {@code describe(String prefix, int times) : String}
	 * @param parameters
	 *            {@code String prefix}, {@code int times}
	 * @param documentation
	 *            computed on demand, null when there is none
	 */
	public record Signature(String label, List<String> parameters, Supplier<String> documentation) {
		public Signature {
			parameters = List.copyOf(parameters);
		}
	}

	public SignatureHelp {
		signatures = List.copyOf(signatures);
	}
}
