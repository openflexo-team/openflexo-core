package org.openflexo.foundation.fml.completion;

import java.util.List;
import java.util.stream.Collectors;

/** Tests write the text with a bar where the caret is: {@code "concept A { | }"} */
final class CompletionTestSupport {

	static final FMLCompletionEngine ENGINE = FMLCompletionEngine.withRegisteredContributors();

	private CompletionTestSupport() {
	}

	static CompletionRequest request(String textWithCaret) {
		int caret = textWithCaret.indexOf('|');
		if (caret < 0 || textWithCaret.indexOf('|', caret + 1) >= 0) {
			throw new IllegalArgumentException("exactly one | expected in " + textWithCaret);
		}
		return CompletionRequest.ofText(textWithCaret.substring(0, caret) + textWithCaret.substring(caret + 1), caret);
	}

	static CompletionContext context(String textWithCaret) {
		return ContextAnalyzer.analyze(request(textWithCaret));
	}

	static List<String> labels(String textWithCaret) {
		return ENGINE.complete(request(textWithCaret)).items().stream().map(FMLCompletion::label).collect(Collectors.toList());
	}
}
