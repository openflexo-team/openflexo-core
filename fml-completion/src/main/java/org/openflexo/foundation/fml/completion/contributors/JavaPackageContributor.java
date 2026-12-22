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

/** The packages and the classes of the Java platform, in an {@code import}: {@code import java.util.ArrayList;} */
public class JavaPackageContributor implements CompletionContributor {

	/** After the models, which {@code import} proposes too */
	private static final double PACKAGE = 4;
	private static final double CLASS = 6;

	@Override
	public Set<Site> sites() {
		return Set.of(Site.IMPORT);
	}

	@Override
	public void contribute(CompletionContext context, CompletionSink sink) {
		List<String> tokens = context.statementTokens();
		String qualifier = context.qualifier();
		if (qualifier == null) {
			if (!tokens.equals(List.of("import"))) {
				return;
			}
			qualifier = "";
		}
		for (String name : JavaClassIndex.packagesUnder(qualifier)) {
			sink.add(FMLCompletion.of(name, Kind.TYPE, Insertion.text(context.replaceRange(), name))
					.withDetail(qualifier.isEmpty() ? name : qualifier + "." + name).withRelevance(PACKAGE));
		}
		if (!qualifier.isEmpty()) {
			for (String name : JavaClassIndex.publicClassesOf(qualifier)) {
				sink.add(FMLCompletion.of(name, Kind.TYPE, Insertion.text(context.replaceRange(), context.isFollowedBy(";") ? name : name + ";"))
						.withDetail(qualifier + "." + name).withRelevance(CLASS));
			}
		}
	}
}
