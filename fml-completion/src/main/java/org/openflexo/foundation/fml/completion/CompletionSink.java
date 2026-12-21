package org.openflexo.foundation.fml.completion;

/** Where a {@link CompletionContributor} writes its proposals */
public interface CompletionSink {

	void add(FMLCompletion completion);

	/** @return true when the request is no longer wanted: a contributor that loops over many candidates stops */
	boolean isCancelled();
}
