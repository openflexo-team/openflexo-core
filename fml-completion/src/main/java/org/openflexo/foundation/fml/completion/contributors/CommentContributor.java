package org.openflexo.foundation.fml.completion.contributors;

import java.util.List;
import java.util.Set;

import org.openflexo.foundation.fml.completion.CompletionContext;
import org.openflexo.foundation.fml.completion.CompletionContributor;
import org.openflexo.foundation.fml.completion.CompletionSink;
import org.openflexo.foundation.fml.completion.FMLCompletion;
import org.openflexo.foundation.fml.completion.Insertion;
import org.openflexo.foundation.fml.completion.Kind;
import org.openflexo.foundation.fml.completion.Site;

/**
 * In the comments: the marks {@code TODO:} and {@code FIXME:}, and, after an at sign of a documentation comment, its tags. Proposed only for a
 * word that begins with a capital (or none), so that the words of a sentence are left alone.
 */
public class CommentContributor implements CompletionContributor {

	private static final List<String> TAGS = List.of("author", "deprecated", "exception", "param", "return", "see", "since", "throws");

	@Override
	public Set<Site> sites() {
		return Set.of(Site.COMMENT, Site.DOCUMENTATION_COMMENT);
	}

	@Override
	public void contribute(CompletionContext context, CompletionSink sink) {
		int start = context.replaceRange().start();
		String text = context.request().text();
		char before = start > 0 ? text.charAt(start - 1) : ' ';
		boolean inTag = context.site() == Site.DOCUMENTATION_COMMENT && before == '@' && (start < 2 || isSeparator(text.charAt(start - 2)));
		if (inTag) {
			for (String tag : TAGS) {
				sink.add(FMLCompletion.of("@" + tag, Kind.KEYWORD, Insertion.text(context.replaceRange(), tag + " ")).withFilterText(tag));
			}
			return;
		}
		// A mark is a word of its own: the dot that ends a sentence, or an at sign, asks for nothing
		if (!isSeparator(before)) {
			return;
		}
		String prefix = context.prefix();
		if (prefix.isEmpty() || Character.isUpperCase(prefix.charAt(0))) {
			for (String mark : List.of("TODO", "FIXME")) {
				sink.add(FMLCompletion.of(mark + ":", Kind.KEYWORD, Insertion.text(context.replaceRange(), mark + ": ")).withFilterText(mark));
			}
		}
	}

	private static boolean isSeparator(char c) {
		return Character.isWhitespace(c) || c == '*' || c == '/';
	}
}
