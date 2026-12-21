package org.openflexo.foundation.fml.completion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.openflexo.foundation.fml.completion.CompletionTestSupport.ENGINE;
import static org.openflexo.foundation.fml.completion.CompletionTestSupport.request;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.Test;

public class TestFMLCompletionEngine {

	/** A contributor that proposes what it is given, at every statement site */
	private static CompletionContributor proposing(double relevance, String... labels) {
		return new CompletionContributor() {
			@Override
			public Set<Site> sites() {
				return Set.of(Site.STATEMENT);
			}

			@Override
			public void contribute(CompletionContext context, CompletionSink sink) {
				for (String l : labels) {
					sink.add(FMLCompletion.of(l, Kind.VARIABLE, Insertion.text(context.replaceRange(), l)).withRelevance(relevance));
				}
			}
		};
	}

	private static List<String> labelsOf(FMLCompletionEngine engine, String text) {
		List<String> out = new ArrayList<>();
		engine.complete(request(text)).items().forEach(c -> out.add(c.label()));
		return out;
	}

	@Test
	public void registeredContributorsAreFound() {
		assertFalse(ENGINE.getContributors().isEmpty());
	}

	@Test
	public void prefixFiltersAndSameCaseComesFirst() {
		FMLCompletionEngine engine = new FMLCompletionEngine(List.of(proposing(0, "alpha", "Alpine", "beta", "ALPHA")));
		assertEquals(List.of("alpha", "ALPHA", "Alpine"), labelsOf(engine, "model A { f() { al| } }"));
		// An exact match leads
		assertEquals("alpha", labelsOf(engine, "model A { f() { alpha| } }").get(0));
	}

	@Test
	public void relevanceOrdersThenLabel() {
		FMLCompletionEngine engine = new FMLCompletionEngine(List.of(proposing(1, "b", "a"), proposing(5, "z")));
		assertEquals(List.of("z", "a", "b"), labelsOf(engine, "model A { f() { | } }"));
	}

	@Test
	public void sameLabelAndKindIsProposedOnce() {
		FMLCompletionEngine engine = new FMLCompletionEngine(List.of(proposing(1, "a"), proposing(9, "a")));
		assertEquals(List.of("a"), labelsOf(engine, "model A { f() { | } }"));
	}

	@Test
	public void resultIsCappedAndMarkedIncomplete() {
		FMLCompletionEngine engine = new FMLCompletionEngine(List.of(proposing(0, "a", "b", "c", "d")), 3);
		CompletionResult r = engine.complete(request("model A { f() { | } }"));
		assertEquals(3, r.items().size());
		assertTrue(r.incomplete());
		assertFalse(new FMLCompletionEngine(List.of(proposing(0, "a")), 3).complete(request("model A { f() { | } }")).incomplete());
	}

	@Test
	public void aFailingContributorDoesNotStopTheOthers() {
		CompletionContributor failing = new CompletionContributor() {
			@Override
			public Set<Site> sites() {
				return Set.of(Site.STATEMENT);
			}

			@Override
			public void contribute(CompletionContext context, CompletionSink sink) {
				throw new IllegalStateException("boom");
			}
		};
		FMLCompletionEngine engine = new FMLCompletionEngine(List.of(failing, proposing(0, "ok")));
		assertEquals(List.of("ok"), labelsOf(engine, "model A { f() { | } }"));
	}

	@Test
	public void contributorsOfOtherSitesAreNotCalled() {
		AtomicBoolean called = new AtomicBoolean();
		CompletionContributor other = new CompletionContributor() {
			@Override
			public Set<Site> sites() {
				return Set.of(Site.IMPORT);
			}

			@Override
			public void contribute(CompletionContext context, CompletionSink sink) {
				called.set(true);
			}
		};
		new FMLCompletionEngine(List.of(other)).complete(request("model A { f() { | } }"));
		assertFalse(called.get());
	}

	@Test
	public void cancelledRequestAnswersNothing() {
		FMLCompletionEngine engine = new FMLCompletionEngine(List.of(proposing(0, "a")));
		CompletionRequest r = request("model A { f() { | } }");
		CompletionResult result = engine.complete(new CompletionRequest(null, null, null, r.text(), r.offset(), Trigger.INVOKED, () -> true));
		assertTrue(result.items().isEmpty());
	}

	@Test
	public void insertionTemplates() {
		Insertion i = new Insertion(TextRange.empty(0),
				List.of(new Segment.Text("foo("), new Segment.Placeholder(1, "a"), new Segment.Text(", "), new Segment.Placeholder(2, "b"),
						new Segment.Text(")"), new Segment.Cursor()));
		assertEquals("foo(a, b)", i.plainText());
		assertEquals(9, i.cursorOffsetInPlainText());
		assertEquals(3, Insertion.text(TextRange.empty(0), "abc").cursorOffsetInPlainText());
	}

	@Test
	public void keywordReplacesTheWholeWordAroundTheCaret() {
		CompletionResult r = ENGINE.complete(request("model A { f() { re|xyz } }"));
		FMLCompletion ret = r.items().stream().filter(c -> c.label().equals("return")).findFirst().orElseThrow();
		assertEquals(new TextRange(16, 21), ret.insertion().replace());
		assertEquals("return", ret.insertion().plainText());
	}
}
