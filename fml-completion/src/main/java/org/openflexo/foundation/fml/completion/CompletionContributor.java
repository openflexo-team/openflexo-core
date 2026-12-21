package org.openflexo.foundation.fml.completion;

import java.util.Set;

/**
 * A source of proposals. Each case of completion is one contributor, tested alone: it declares the {@link Site}s it serves and writes its
 * proposals into the sink. It does not filter by the prefix, nor order: the engine does.
 *
 * <p>
 * Contributors are found through {@link java.util.ServiceLoader} ({@code META-INF/services/} of the jar that holds them), so that a
 * technology adapter contributes its own.
 * </p>
 */
public interface CompletionContributor {

	/** @return the sites where {@link #contribute} is called */
	Set<Site> sites();

	void contribute(CompletionContext context, CompletionSink sink);
}
