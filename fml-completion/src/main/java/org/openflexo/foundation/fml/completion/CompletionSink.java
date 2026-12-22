package org.openflexo.foundation.fml.completion;

/** Where a {@link CompletionContributor} writes its proposals */
public interface CompletionSink {

	void add(FMLCompletion completion);

	/** A contributor has more to propose than it gave: a front end asks again when more is typed, instead of filtering what it has */
	default void setIncomplete() {
	}

	/** @return true when the request is no longer wanted: a contributor that loops over many candidates stops */
	boolean isCancelled();
}
