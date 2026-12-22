package org.openflexo.foundation.fml.completion.contributors;

import java.util.List;
import java.util.Set;

import org.openflexo.connie.type.TypeUtils;
import org.openflexo.foundation.fml.FlexoConcept;
import org.openflexo.foundation.fml.FlexoProperty;
import org.openflexo.foundation.fml.completion.CompletionContext;
import org.openflexo.foundation.fml.completion.CompletionContributor;
import org.openflexo.foundation.fml.completion.CompletionSink;
import org.openflexo.foundation.fml.completion.FMLCompletion;
import org.openflexo.foundation.fml.completion.Insertion;
import org.openflexo.foundation.fml.completion.Kind;
import org.openflexo.foundation.fml.completion.Site;

/**
 * The criteria of the {@code where} of a {@code match} (spec 10.9.1): qualified arguments {@code property = value}, the left side a property of
 * the concept matched. There is no {@code selected} there.
 */
public class MatchCriterionContributor implements CompletionContributor {

	private static final double RELEVANCE = 20;

	@Override
	public Set<Site> sites() {
		return Set.of(Site.MATCH_CRITERION);
	}

	@Override
	public void contribute(CompletionContext context, CompletionSink sink) {
		FlexoConcept concept = context.clauseConcept();
		if (concept == null) {
			return;
		}
		List<FlexoProperty<?>> properties = concept.getAccessibleProperties();
		for (FlexoProperty<?> property : properties) {
			String name = property.getName();
			sink.add(FMLCompletion.of(name, Kind.PROPERTY, Insertion.text(context.replaceRange(), name + " = "))
					.withDetail(property.getType() != null ? TypeUtils.simpleRepresentation(property.getType()) : null)
					.withDocumentation(() -> property.getDescription()).withRelevance(RELEVANCE));
		}
	}
}
