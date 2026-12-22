package org.openflexo.foundation.fml.completion.contributors;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.openflexo.foundation.fml.ElementImportDeclaration;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.VirtualModelLibrary;
import org.openflexo.foundation.fml.completion.CompletionContext;
import org.openflexo.foundation.fml.completion.CompletionContributor;
import org.openflexo.foundation.fml.completion.CompletionSink;
import org.openflexo.foundation.fml.completion.FMLCompletion;
import org.openflexo.foundation.fml.completion.Insertion;
import org.openflexo.foundation.fml.completion.Kind;
import org.openflexo.foundation.fml.completion.Site;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;

/**
 * The models known to the platform (those of the resource centers), by name: after {@code import}, the whole {@code import ["uri"];}; where
 * a type or an expression is written, once two letters are typed (the first a capital), the name of a model that the unit does not import, with its import added.
 * Nothing is loaded: only the names and the addresses are read, so the concepts of a model that is not imported are not proposed.
 */
public class ModelImportContributor implements CompletionContributor {

	private static final double AFTER_IMPORT = 10;
	/** After the names of the unit and the keywords, before the classes of the Java platform */
	private static final double WITH_IMPORT = 2;
	private static final int MIN_PREFIX = 2;
	private static final String SUFFIX = ".fml";

	@Override
	public Set<Site> sites() {
		return Set.of(Site.IMPORT, Site.TYPE, Site.REFERENCE_TYPE, Site.DECLARATION_BODY, Site.STATEMENT, Site.EXPRESSION);
	}

	@Override
	public void contribute(CompletionContext context, CompletionSink sink) {
		FMLCompilationUnit unit = context.unit();
		if (unit == null || unit.getServiceManager() == null || context.qualifier() != null) {
			return;
		}
		boolean afterImport = context.site() == Site.IMPORT;
		CompletionContext.TypeExpectation expected = context.typeExpectation();
		if (expected != CompletionContext.TypeExpectation.ANY && expected != CompletionContext.TypeExpectation.CONCEPT) {
			return;
		}
		String prefix = context.prefix();
		// Where a name of the unit may be written too: only once it looks like the name of a model, as for the classes of Java
		if (!afterImport && prefix.length() == 1 && Character.isUpperCase(prefix.charAt(0))) {
			sink.setIncomplete();
		}
		if (afterImport ? !context.statementTokens().equals(List.of("import"))
				: prefix.length() < MIN_PREFIX || !Character.isUpperCase(prefix.charAt(0))) {
			return;
		}
		VirtualModelLibrary library = unit.getServiceManager().getVirtualModelLibrary();
		if (library == null) {
			return;
		}
		ImportPlace place = new ImportPlace(context.request().text());
		// An import may designate a model through a namespace: what the unit resolved says it
		Set<String> imported = new HashSet<>();
		for (ElementImportDeclaration declaration : unit.getElementImports()) {
			if (declaration.getReferencedObject() instanceof CompilationUnitResource referenced) {
				imported.add(referenced.getURI());
			}
			else if (declaration.getReferencedObject() instanceof FMLCompilationUnit referenced) {
				imported.add(referenced.getVirtualModel().getURI());
			}
		}
		for (CompilationUnitResource resource : library.getCompilationUnitResources()) {
			if (sink.isCancelled()) {
				return;
			}
			String uri = resource.getURI();
			String name = resource.getName();
			if (uri == null || name == null || resource == unit.getResource() || imported.contains(uri) || place.designates(uri)) {
				continue;
			}
			if (name.endsWith(SUFFIX)) {
				name = name.substring(0, name.length() - SUFFIX.length());
			}
			Insertion insertion = Insertion.text(context.replaceRange(), afterImport ? "[\"" + uri + "\"]" + (context.isFollowedBy(";") ? "" : ";") : name);
			FMLCompletion completion = FMLCompletion.of(name, Kind.MODEL, insertion).withDetail(uri)
					.withRelevance(afterImport ? AFTER_IMPORT : WITH_IMPORT);
			sink.add(afterImport ? completion : completion.withAdditionalEdits(List.of(place.addModel(uri))));
		}
	}
}
