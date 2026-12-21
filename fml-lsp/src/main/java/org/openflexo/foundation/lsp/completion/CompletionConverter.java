package org.openflexo.foundation.lsp.completion;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemKind;
import org.eclipse.lsp4j.CompletionTriggerKind;
import org.eclipse.lsp4j.InsertTextFormat;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.TextEdit;
import org.openflexo.foundation.fml.completion.FMLCompletion;
import org.openflexo.foundation.fml.completion.Insertion;
import org.openflexo.foundation.fml.completion.Kind;
import org.openflexo.foundation.fml.completion.Segment;
import org.openflexo.foundation.fml.completion.TextRange;
import org.openflexo.foundation.fml.completion.Trigger;

/**
 * What the completion engine says, in the words of the protocol (CORE-F-42): kinds, ranges, snippets. No state, no model access: the
 * documentation, which reads the model, is left to {@code completionItem/resolve}.
 */
public final class CompletionConverter {

	private CompletionConverter() {
	}

	public static Trigger triggerOf(CompletionTriggerKind kind) {
		if (kind == CompletionTriggerKind.TriggerCharacter) {
			return Trigger.CHARACTER;
		}
		if (kind == CompletionTriggerKind.TriggerForIncompleteCompletions) {
			return Trigger.INCOMPLETE_RETRIGGER;
		}
		return Trigger.INVOKED;
	}

	/**
	 * @param rank
	 *            the place of the proposal in the answer of the engine, which is already ordered: the protocol orders by {@code sortText}
	 * @param documentationKey
	 *            what {@code completionItem/resolve} gives back to find the documentation, or null when the proposal has none
	 */
	public static CompletionItem toItem(FMLCompletion completion, String buffer, int rank, String documentationKey) {
		CompletionItem item = new CompletionItem(completion.label());
		item.setKind(kindOf(completion.kind()));
		item.setDetail(completion.detail());
		item.setFilterText(completion.filterText());
		item.setSortText(String.format("%05d", rank));
		item.setTextEdit(textEdit(completion.insertion(), buffer));
		item.setInsertTextFormat(isPlain(completion.insertion()) ? InsertTextFormat.PlainText : InsertTextFormat.Snippet);
		if (completion.deprecated()) {
			item.setDeprecated(true);
		}
		if (!completion.additionalEdits().isEmpty()) {
			List<TextEdit> edits = new ArrayList<>();
			completion.additionalEdits().forEach(e -> edits.add(new TextEdit(range(e.range(), buffer), e.newText())));
			item.setAdditionalTextEdits(edits);
		}
		item.setData(documentationKey);
		return item;
	}

	static TextEdit textEdit(Insertion insertion, String buffer) {
		String newText = isPlain(insertion) ? insertion.plainText() : toSnippet(insertion.template());
		return new TextEdit(range(insertion.replace(), buffer), newText);
	}

	static Range range(TextRange range, String buffer) {
		Position start = BufferPositions.positionOf(buffer, range.start());
		Position end = BufferPositions.positionOf(buffer, range.end());
		return new Range(start, end);
	}

	/** @return true when the template is only text: it is inserted as it is, with nothing to escape */
	static boolean isPlain(Insertion insertion) {
		return insertion.template().stream().allMatch(s -> s instanceof Segment.Text);
	}

	/** The syntax of snippets of the protocol: {@code ${1:default}} for a place to fill in, {@code $0} for the end; a dollar sign and a backslash are escaped in the text, and the closing brace too in the default text of a place */
	static String toSnippet(List<Segment> template) {
		StringBuilder sb = new StringBuilder();
		for (Segment s : template) {
			if (s instanceof Segment.Text t) {
				sb.append(escapeText(t.text()));
			}
			else if (s instanceof Segment.Placeholder p) {
				sb.append("${").append(p.index()).append(':').append(escapePlaceholder(p.defaultText())).append('}');
			}
			else {
				sb.append("$0");
			}
		}
		return sb.toString();
	}

	/** In the text of a snippet, a dollar sign and a backslash are escaped */
	private static String escapeText(String text) {
		return text.replace("\\", "\\\\").replace("$", "\\$");
	}

	/** In the default text of a place to fill in, the closing brace is escaped too */
	private static String escapePlaceholder(String text) {
		return escapeText(text).replace("}", "\\}");
	}

	static CompletionItemKind kindOf(Kind kind) {
		switch (kind) {
			case KEYWORD:
				return CompletionItemKind.Keyword;
			case CONCEPT:
			case TYPE:
				return CompletionItemKind.Class;
			case MODEL:
				return CompletionItemKind.Module;
			case PROPERTY:
				return CompletionItemKind.Property;
			case BEHAVIOUR:
			case METHOD:
				return CompletionItemKind.Method;
			case ANNOTATION:
				return CompletionItemKind.Interface;
			case VARIABLE:
				return CompletionItemKind.Variable;
			default:
				return CompletionItemKind.Snippet;
		}
	}

	/** Keep the suppliers of the documentation of an answer under the keys given to the items */
	public static final class Documentation {
		private final String generation;
		private final Map<String, Supplier<String>> suppliers = new java.util.concurrent.ConcurrentHashMap<>();

		public Documentation(long generation) {
			this.generation = generation + ":";
		}

		public String register(int rank, Supplier<String> supplier) {
			String key = generation + rank;
			suppliers.put(key, supplier);
			return key;
		}

		public Supplier<String> find(String key) {
			return key == null ? null : suppliers.get(key);
		}
	}
}
