package org.openflexo.foundation.fml.completion.contributors;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.FlexoConcept;
import org.openflexo.foundation.fml.completion.CompletionContext;
import org.openflexo.foundation.fml.completion.CompletionContributor;
import org.openflexo.foundation.fml.completion.CompletionSink;
import org.openflexo.foundation.fml.completion.FMLCompletion;
import org.openflexo.foundation.fml.completion.Insertion;
import org.openflexo.foundation.fml.completion.Kind;
import org.openflexo.foundation.fml.completion.Site;

/**
 * The classes of the Java platform that the unit does not import: proposed with the {@code import} they need, added with the proposal. Only once
 * a few letters of a class name are typed (two, the first a capital), and after the names of the unit and the keywords: a class of the platform
 * is rarely what is meant where a concept or a variable is valid too.
 */
public class JavaImportContributor implements CompletionContributor {

	private static final double RELEVANCE = 1;
	private static final int MIN_PREFIX = 2;
	private static final int MAX = 30;

	/** What every unit knows: imported by none */
	private static final Set<String> KNOWN = Set.of("String", "ConceptInstance", "MatchingSet");

	@Override
	public Set<Site> sites() {
		return Set.of(Site.TYPE, Site.REFERENCE_TYPE, Site.DECLARATION_BODY, Site.STATEMENT, Site.EXPRESSION);
	}

	@Override
	public void contribute(CompletionContext context, CompletionSink sink) {
		String prefix = context.prefix();
		if (context.typeExpectation() != CompletionContext.TypeExpectation.ANY) {
			return;
		}
		if (context.qualifier() != null || prefix.isEmpty() || !Character.isUpperCase(prefix.charAt(0))) {
			return;
		}
		if (prefix.length() < MIN_PREFIX) {
			// The classes come with the next letter: the front end has to ask again
			sink.setIncomplete();
			return;
		}
		ImportPlace place = new ImportPlace(context.request().text());
		Set<String> taken = new HashSet<>(place.importedNames());
		taken.addAll(KNOWN);
		FMLCompilationUnit unit = context.unit();
		if (unit != null && unit.getVirtualModel() != null) {
			taken.add(unit.getVirtualModel().getName());
			for (FlexoConcept concept : unit.getVirtualModel().getAllFlexoConcepts()) {
				taken.add(concept.getName());
			}
		}
		List<String> classes = JavaClassIndex.publicClassesStartingWith(prefix, MAX + 1);
		if (classes.size() > MAX) {
			sink.setIncomplete();
			classes = classes.subList(0, MAX);
		}
		for (String qualified : classes) {
			String simple = qualified.substring(qualified.lastIndexOf('.') + 1);
			if (taken.contains(simple) || taken.contains(qualified)) {
				continue;
			}
			sink.add(FMLCompletion.of(simple, Kind.TYPE, Insertion.text(context.replaceRange(), simple)).withDetail(qualified)
					.withAdditionalEdits(List.of(place.add(qualified))).withRelevance(RELEVANCE));
		}
	}
}
