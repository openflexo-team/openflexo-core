package org.openflexo.foundation.fml.completion.contributors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.UseModelSlotDeclaration;
import org.openflexo.foundation.fml.annotations.FML;
import org.openflexo.foundation.fml.completion.CompletionContext;
import org.openflexo.foundation.fml.completion.CompletionContributor;
import org.openflexo.foundation.fml.completion.CompletionSink;
import org.openflexo.foundation.fml.completion.FMLCompletion;
import org.openflexo.foundation.fml.completion.Insertion;
import org.openflexo.foundation.fml.completion.Kind;
import org.openflexo.foundation.fml.completion.Segment;
import org.openflexo.foundation.fml.completion.Site;
import org.openflexo.foundation.technologyadapter.ModelSlot;
import org.openflexo.foundation.technologyadapter.TechnologyAdapter;
import org.openflexo.foundation.technologyadapter.TechnologyAdapterService;
import org.openflexo.localization.LocalizedDelegate;
import org.openflexo.toolbox.JavaUtils;

/**
 * The template of a {@code use} declaration (spec 3), for each model slot of the technology adapters that the unit does not use yet:
 * {@code use org.openflexo...MySlot as ALIAS;}. Proposed where the header of a unit is written ({@code use DIAGRAM}), and after {@code use}
 * (the class name). The alias is left to change.
 */
public class UseContributor implements CompletionContributor {

	private static final double RELEVANCE = 8;

	@Override
	public Set<Site> sites() {
		return Set.of(Site.UNIT_TOP_LEVEL, Site.USE_DECLARATION);
	}

	@Override
	public void contribute(CompletionContext context, CompletionSink sink) {
		FMLCompilationUnit unit = context.unit();
		if (unit == null || unit.getServiceManager() == null || unit.getServiceManager().getTechnologyAdapterService() == null) {
			return;
		}
		boolean afterUse = context.site() == Site.USE_DECLARATION;
		if (afterUse) {
			// Only the class is left to write: nothing of it is there yet, but the word being typed
			if (context.qualifier() != null || !context.statementTokens().equals(List.of("use"))) {
				return;
			}
		}
		else if (!context.statementTokens().isEmpty() || context.topLevelKeywords().contains("import")
				|| context.topLevelKeywords().contains("typedef") || context.isAfterAnnotation() || context.isFollowedByNamespace()) {
			// spec 3.1: namespaces, uses, imports, typedefs, then the annotations of the model
			return;
		}
		TechnologyAdapterService service = unit.getServiceManager().getTechnologyAdapterService();
		LocalizedDelegate locales = TemplateContributor.localesOf(unit);
		String text = context.request().text();
		Set<String> aliases = new HashSet<>();
		for (UseModelSlotDeclaration use : unit.getAccessibleUseDeclarations()) {
			aliases.add(use.getAbbrev());
		}
		for (TechnologyAdapter<?> adapter : service.getTechnologyAdapters()) {
			List<Class<? extends ModelSlot<?, ?>>> slots = new ArrayList<>(adapter.getAvailableModelSlotTypes());
			for (Class<? extends ModelSlot<?, ?>> slot : slots) {
				if (unit.uses((Class) slot) || text.contains("use " + slot.getCanonicalName())) {
					continue;
				}
				String alias = aliasOf(adapter, slot, slots.size());
				while (aliases.contains(alias)) {
					alias = alias + "2";
				}
				List<Segment> template = new ArrayList<>();
				if (afterUse && context.isFollowedBy("as ")) {
					// The class of a declaration that is written already is being replaced
					template.add(new Segment.Text(slot.getCanonicalName()));
				}
				else {
					template.add(new Segment.Text((afterUse ? "" : "use ") + slot.getCanonicalName() + " as "));
					template.add(new Segment.Placeholder(1, alias));
					if (!context.isFollowedBy(";")) {
						template.add(new Segment.Text(";"));
					}
					template.add(Segment.CURSOR);
				}
				Insertion insertion = new Insertion(context.replaceRange(), template);
				String code = (afterUse ? "use " : "") + insertion.plainText();
				sink.add(FMLCompletion.of(afterUse ? slot.getSimpleName() : "use " + alias, Kind.SNIPPET, insertion)
						.withDetail(locales != null ? locales.localizedForKeyWithParams("use_model_slot_($object.simpleName)", slot) : null)
						.withDocumentation(() -> code).withRelevance(RELEVANCE));
			}
		}
	}

	/** The identifier of the adapter; when it has several model slots, the name of the slot tells them apart */
	private static String aliasOf(TechnologyAdapter<?> adapter, Class<?> slot, int count) {
		FML fml = slot.getAnnotation(FML.class);
		if (count > 1 && fml != null) {
			return JavaUtils.getConstantJavaName(fml.value());
		}
		// The identifier of an adapter is not always a name ("FML@RT")
		return adapter.getIdentifier().replaceAll("[^A-Za-z0-9_]", "");
	}
}
