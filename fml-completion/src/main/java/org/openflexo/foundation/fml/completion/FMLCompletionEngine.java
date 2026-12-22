package org.openflexo.foundation.fml.completion;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The completion engine: reads the place of the caret ({@link CompletionContext}), asks the {@link CompletionContributor}s that serve its
 * {@link Site}, then filters by the typed prefix, orders and caps what they proposed, so that every front end gets the same answer.
 *
 * <p>
 * The engine holds no state of a document: it is thread-safe when its contributors are, and a front end calls it from the thread that
 * owns the model (the model thread for the language server, the one of the editor). A request made from a text alone, without a unit,
 * reads no model and may come from any thread.
 * </p>
 */
public class FMLCompletionEngine {

	private static final Logger logger = Logger.getLogger(FMLCompletionEngine.class.getPackage().getName());

	/** What is returned at most; beyond, the result is marked incomplete */
	public static final int DEFAULT_MAX_ITEMS = 200;

	private final List<CompletionContributor> contributors;
	private final int maxItems;

	public FMLCompletionEngine(List<CompletionContributor> contributors) {
		this(contributors, DEFAULT_MAX_ITEMS);
	}

	public FMLCompletionEngine(List<CompletionContributor> contributors, int maxItems) {
		this.contributors = List.copyOf(contributors);
		this.maxItems = maxItems;
	}

	/** @return an engine with the contributors registered as services (those of this module, and those of the technology adapters) */
	public static FMLCompletionEngine withRegisteredContributors() {
		List<CompletionContributor> found = new ArrayList<>();
		for (CompletionContributor c : ServiceLoader.load(CompletionContributor.class, FMLCompletionEngine.class.getClassLoader())) {
			found.add(c);
		}
		return new FMLCompletionEngine(found);
	}

	public List<CompletionContributor> getContributors() {
		return contributors;
	}

	public CompletionResult complete(CompletionRequest request) {
		CompletionContext context = ContextAnalyzer.analyze(request);
		try {
			return complete(request, context);
		} finally {
			context.dispose();
		}
	}

	private CompletionResult complete(CompletionRequest request, CompletionContext context) {
		if (context.site() == Site.NONE) {
			return CompletionResult.EMPTY;
		}
		// One proposal per label, kind, detail and text inserted (two overloads differ by their detail, two loops by their text): the first contributor to propose wins
		Map<String, FMLCompletion> proposals = new LinkedHashMap<>();
		boolean[] partial = { false };
		CompletionSink sink = new CompletionSink() {
			@Override
			public void setIncomplete() {
				partial[0] = true;
			}

			@Override
			public void add(FMLCompletion completion) {
				proposals.putIfAbsent(completion.kind() + ":" + completion.label() + ":" + completion.detail() + ":" + completion.insertion().plainText(),
						completion);
			}

			@Override
			public boolean isCancelled() {
				return request.cancellation().isCancelled();
			}
		};
		for (CompletionContributor contributor : contributors) {
			if (sink.isCancelled()) {
				return new CompletionResult(List.of(), false, context.site());
			}
			if (contributor.sites().contains(context.site())) {
				try {
					contributor.contribute(context, sink);
				} catch (RuntimeException e) {
					// A contributor that fails must not take the others down
					logger.log(Level.WARNING, "Completion contributor " + contributor.getClass().getName() + " failed", e);
				}
			}
		}
		CompletionResult result = rank(context.site(), context.prefix(), new ArrayList<>(proposals.values()));
		return partial[0] && !result.incomplete() ? new CompletionResult(result.items(), true, result.site()) : result;
	}

	/**
	 * What the call whose arguments the caret is in could be calling, to show beside the caret; null when the caret is not in the arguments of a
	 * call that resolves
	 */
	public SignatureHelp signatureHelp(CompletionRequest request) {
		CompletionContext context = ContextAnalyzer.analyze(request);
		try {
			return signatureHelp(context);
		} finally {
			context.dispose();
		}
	}

	private SignatureHelp signatureHelp(CompletionContext context) {
		if (context.site() == Site.NONE || context.site() == Site.COMMENT || context.site() == Site.DOCUMENTATION_COMMENT
				|| context.callSite() == null) {
			return null;
		}
		int index = context.callSite().argumentIndex();
		List<SignatureHelp.Signature> signatures = new ArrayList<>();
		int active = -1;
		for (CallCandidate candidate : context.callCandidates()) {
			if (active < 0 && candidate.parameters().size() > index) {
				active = signatures.size();
			}
			signatures.add(new SignatureHelp.Signature(candidate.label(),
					candidate.parameters().stream().map(CallCandidate.Parameter::label).toList(), candidate.documentation()));
		}
		return signatures.isEmpty() ? null : new SignatureHelp(signatures, Math.max(active, 0), index);
	}

	private CompletionResult rank(Site site, String prefix, List<FMLCompletion> candidates) {
		List<Scored> kept = new ArrayList<>();
		for (FMLCompletion c : candidates) {
			double bonus = matchBonus(prefix, c.matchText());
			if (bonus >= 0) {
				kept.add(new Scored(c, c.relevance() + bonus));
			}
		}
		kept.sort(Comparator.<Scored> comparingDouble(s -> -s.score).thenComparing(s -> s.completion.label()));
		boolean incomplete = kept.size() > maxItems;
		List<FMLCompletion> items = new ArrayList<>();
		for (Scored s : kept.subList(0, Math.min(kept.size(), maxItems))) {
			items.add(s.completion);
		}
		return new CompletionResult(items, incomplete, site);
	}

	/**
	 * @return negative when the text does not match the prefix; else what a better match adds: the same case, then the same text
	 *         ignoring the case
	 */
	static double matchBonus(String prefix, String text) {
		if (prefix.isEmpty()) {
			return 0;
		}
		if (text.startsWith(prefix)) {
			return text.length() == prefix.length() ? 20 : 10;
		}
		if (text.regionMatches(true, 0, prefix, 0, prefix.length())) {
			return 5;
		}
		return -1;
	}

	private record Scored(FMLCompletion completion, double score) {
	}
}
