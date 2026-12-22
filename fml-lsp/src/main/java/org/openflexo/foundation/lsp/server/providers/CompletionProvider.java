package org.openflexo.foundation.lsp.server.providers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemKind;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.MarkupKind;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.openflexo.foundation.fml.completion.CompletionRequest;
import org.openflexo.foundation.fml.completion.CompletionResult;
import org.openflexo.foundation.fml.completion.FMLCompletion;
import org.openflexo.foundation.fml.completion.FMLCompletionEngine;
import org.openflexo.foundation.lsp.completion.BufferPositions;
import org.openflexo.foundation.lsp.completion.CompletionConverter;
import org.openflexo.foundation.lsp.completion.CompletionConverter.Documentation;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;

/**
 * Code completion of the language server (CORE-F-42): the protocol side of the completion engine of the module {@code fml-completion}.
 *
 * <p>
 * A request is answered in the model thread from the unit as last merged and the text of the buffer, which usually differ (a text being
 * typed does not parse). A document the workspace does not know, or whose unit was never parsed, is completed from its text alone: the
 * engine then proposes what the place of the caret allows, without what the model knows. So is a request received while the workspace
 * loads, unless the document is already analysed and the load can be interrupted soon ({@link #PATIENCE_MS}).
 * </p>
 *
 * <p>
 * The documentation of a proposal is not computed with the answer: the item carries a key, and {@code completionItem/resolve} computes it
 * (in the model thread) when the client shows it. Only the documentation of the last answer can be resolved.
 * </p>
 */
public class CompletionProvider {

	/** How long a request waits for the model while the workspace loads: a load is interrupted between two files, which may take long */
	private static final long PATIENCE_MS = 500;

	private final FMLWorkspace workspace;
	private final FMLCompletionEngine engine = FMLCompletionEngine.withRegisteredContributors();
	private final AtomicLong generations = new AtomicLong();
	private final AtomicReference<Documentation> lastDocumentation = new AtomicReference<>(new Documentation(0));

	/** @param workspace the view of the FML resources; null when the server does not analyse FML */
	public CompletionProvider(FMLWorkspace workspace) {
		this.workspace = workspace;
	}

	public CompletableFuture<Either<List<CompletionItem>, CompletionList>> provide(CompletionParams params, Map<String, String> documents) {
		String uri = params.getTextDocument().getUri();
		String openText = documents.get(uri);
		if (workspace == null) {
			return CompletableFuture.completedFuture(answer(textOnly(openText, params), openText, params));
		}
		boolean loading = workspace.isLoading();
		if (loading && !workspace.isAnalysed(uri)) {
			// The model thread would answer once the document is ready, which may take seconds: what the text allows is proposed at once
			return CompletableFuture.completedFuture(incomplete(answer(textOnly(openText, params), openText, params)));
		}
		CompletableFuture<Answered> fromModel = workspace.queryForCompletion(uri, query -> {
			// The text the client saw when it asked: the position of the request is relative to it, not to a text typed since
			String buffer = openText != null ? openText : query.getBufferText();
			int offset = BufferPositions.offsetOf(buffer, params.getPosition());
			CompletionRequest request = new CompletionRequest(query.getUnit(), buffer, offset,
					CompletionConverter.triggerOf(params.getContext() != null ? params.getContext().getTriggerKind() : null), null);
			return new Answered(engine.complete(request), buffer);
		});
		if (loading) {
			fromModel.completeOnTimeout(null, PATIENCE_MS, TimeUnit.MILLISECONDS);
		}
		return fromModel.thenApply(answered -> {
			Either<List<CompletionItem>, CompletionList> answer = answered != null ? answer(answered.result, answered.buffer, params)
					: answer(textOnly(openText, params), openText, params);
			return loading ? incomplete(answer) : answer;
		});
	}

	/** Marked incomplete, so that the client asks again: more will be known once the workspace is loaded */
	private static Either<List<CompletionItem>, CompletionList> incomplete(Either<List<CompletionItem>, CompletionList> answer) {
		return Either.forRight(new CompletionList(true, answer.isLeft() ? answer.getLeft() : answer.getRight().getItems()));
	}

	private record Answered(CompletionResult result, String buffer) {
	}

	private CompletionResult textOnly(String text, CompletionParams params) {
		if (text == null) {
			return CompletionResult.EMPTY;
		}
		int offset = BufferPositions.offsetOf(text, params.getPosition());
		return engine.complete(CompletionRequest.ofText(text, offset));
	}

	private Either<List<CompletionItem>, CompletionList> answer(CompletionResult result, String buffer, CompletionParams params) {
		Documentation documentation = new Documentation(generations.incrementAndGet());
		lastDocumentation.set(documentation);
		List<CompletionItem> items = new ArrayList<>();
		int rank = 0;
		for (FMLCompletion completion : result.items()) {
			String key = completion.documentation() != null ? documentation.register(rank, completion.documentation()) : null;
			items.add(CompletionConverter.toItem(completion, buffer, rank, key));
			rank++;
		}
		return result.incomplete() ? Either.forRight(new CompletionList(true, items)) : Either.forLeft(items);
	}

	/** {@code completionItem/resolve}: the documentation, read from the model */
	public CompletableFuture<CompletionItem> resolve(CompletionItem item) {
		Object data = item.getData();
		String key = data instanceof com.google.gson.JsonElement json ? json.getAsString() : (data != null ? data.toString() : null);
		Supplier<String> supplier = lastDocumentation.get().find(key);
		if (supplier == null) {
			return CompletableFuture.completedFuture(item);
		}
		CompletableFuture<String> text = workspace != null ? workspace.supplyInModelThread(supplier)
				: CompletableFuture.supplyAsync(supplier);
		return text.thenApply(markdown -> {
			if (markdown != null && !markdown.isBlank()) {
				// A template shows its code
				String shown = item.getKind() == CompletionItemKind.Snippet ? "```fml\n" + markdown + "\n```" : markdown;
				item.setDocumentation(new MarkupContent(MarkupKind.MARKDOWN, shown));
			}
			return item;
		});
	}
}
