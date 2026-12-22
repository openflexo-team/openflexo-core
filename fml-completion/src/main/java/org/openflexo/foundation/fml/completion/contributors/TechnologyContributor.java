package org.openflexo.foundation.fml.completion.contributors;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.openflexo.connie.type.TypeUtils;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.FMLModelContext;
import org.openflexo.foundation.fml.FMLModelContext.FMLEntity;
import org.openflexo.foundation.fml.FMLModelContext.FMLProperty;
import org.openflexo.foundation.fml.FMLModelFactory;
import org.openflexo.foundation.fml.FMLObject;
import org.openflexo.foundation.fml.UseModelSlotDeclaration;
import org.openflexo.foundation.fml.annotations.FML;
import org.openflexo.foundation.fml.completion.CompletionContext;
import org.openflexo.foundation.fml.completion.CompletionContributor;
import org.openflexo.foundation.fml.completion.CompletionSink;
import org.openflexo.foundation.fml.completion.FMLCompletion;
import org.openflexo.foundation.fml.completion.Insertion;
import org.openflexo.foundation.fml.completion.Kind;
import org.openflexo.foundation.fml.completion.LexicalContext.TechnologyRef;
import org.openflexo.foundation.fml.completion.Segment;
import org.openflexo.foundation.fml.completion.Site;
import org.openflexo.foundation.fml.rt.FMLRTModelSlot;
import org.openflexo.foundation.technologyadapter.ModelSlot;
import org.openflexo.foundation.technologyadapter.TechnologyAdapterService;

/**
 * What the technology adapters declared with {@code use} bring (spec 6.5, 7.8, 10.10): after {@code ALIAS::} or {@code with}, the roles, the
 * edition actions, the fetch requests or the behaviours of the adapter, according to where it is written; in the arguments of one of them, the
 * names of its parameters ({@code name = }); where a statement begins, the aliases.
 */
public class TechnologyContributor implements CompletionContributor {

	private static final double RELEVANCE = 20;
	private static final double ALIAS = 7;

	/** The kind of object an adapter writes at a place */
	private enum What {
		ROLE, BEHAVIOUR, FETCH_REQUEST, EDITION_ACTION
	}

	@Override
	public Set<Site> sites() {
		return Set.of(Site.TECHNOLOGY_OBJECT, Site.NAMED_ARGUMENT, Site.STATEMENT);
	}

	@Override
	public void contribute(CompletionContext context, CompletionSink sink) {
		FMLCompilationUnit unit = context.unit();
		if (unit == null || unit.getServiceManager() == null) {
			return;
		}
		TechnologyAdapterService service = unit.getServiceManager().getTechnologyAdapterService();
		if (context.site() == Site.STATEMENT) {
			if (context.statementTokens().isEmpty()) {
				aliases(context, sink, unit);
			}
			return;
		}
		TechnologyRef ref = context.technology();
		if (ref == null || service == null) {
			return;
		}
		if (context.site() == Site.NAMED_ARGUMENT) {
			parameters(context, sink, unit, service, ref);
			return;
		}
		What what = whatAt(context);
		for (Class<? extends ModelSlot<?, ?>> slot : slotsOf(unit, ref.alias())) {
			for (Class<? extends FMLObject> type : objectsOf(service, slot, what)) {
				FML fml = type.getAnnotation(FML.class);
				if (fml != null) {
					sink.add(FMLCompletion.of(fml.value(), Kind.TYPE, Insertion.text(context.replaceRange(), fml.value()))
							.withDetail(type.getSimpleName()).withDocumentation(fml.description().isEmpty() ? null : fml::description)
							.withRelevance(RELEVANCE));
				}
			}
		}
		if (ref.alias() == null) {
			aliases(context, sink, unit);
		}
	}

	private static void aliases(CompletionContext context, CompletionSink sink, FMLCompilationUnit unit) {
		for (UseModelSlotDeclaration use : unit.getAccessibleUseDeclarations()) {
			if (use.getAbbrev() != null && use.getModelSlotClass() != null) {
				sink.add(FMLCompletion.of(use.getAbbrev(), Kind.MODEL, Insertion.text(context.replaceRange(), use.getAbbrev() + "::"))
						.withDetail(use.getModelSlotClass().getSimpleName()).withRelevance(ALIAS));
			}
		}
	}

	private static What whatAt(CompletionContext context) {
		List<String> tokens = context.statementTokens();
		if (context.isAmongDeclarations()) {
			// "String name() with ..." is a behaviour; "Type name with ..." a property bound to a role
			return tokens.contains("(") ? What.BEHAVIOUR : What.ROLE;
		}
		return tokens.contains("select") ? What.FETCH_REQUEST : What.EDITION_ACTION;
	}

	/** The model slots an alias designates; with no alias, all those the unit uses and the one of FML-RT, which needs none */
	private static List<Class<? extends ModelSlot<?, ?>>> slotsOf(FMLCompilationUnit unit, String alias) {
		List<Class<? extends ModelSlot<?, ?>>> slots = new ArrayList<>();
		for (UseModelSlotDeclaration use : unit.getAccessibleUseDeclarations()) {
			if (use.getModelSlotClass() != null && (alias == null || alias.equals(use.getAbbrev()))) {
				slots.add(use.getModelSlotClass());
			}
		}
		if (alias == null && !slots.contains(FMLRTModelSlot.class)) {
			slots.add((Class) FMLRTModelSlot.class);
		}
		return slots;
	}

	private static List<Class<? extends FMLObject>> objectsOf(TechnologyAdapterService service, Class<? extends ModelSlot<?, ?>> slot,
			What what) {
		List<Class<? extends FMLObject>> objects = new ArrayList<>();
		switch (what) {
			case ROLE:
				objects.addAll((List) service.getAvailableFlexoRoleTypes((Class) slot));
				break;
			case BEHAVIOUR:
				objects.addAll((List) service.getAvailableFlexoBehaviourTypes((Class) slot));
				break;
			case FETCH_REQUEST:
				objects.addAll((List) service.getAvailableFetchRequestActionTypes((Class) slot));
				objects.addAll((List) service.getAvailableAbstractFetchRequestActionTypes((Class) slot));
				break;
			default:
				objects.addAll((List) service.getAvailableEditionActionTypes((Class) slot));
		}
		return objects;
	}

	private static void parameters(CompletionContext context, CompletionSink sink, FMLCompilationUnit unit, TechnologyAdapterService service,
			TechnologyRef ref) {
		FMLModelFactory factory = unit.getFMLModelFactory();
		for (Class<? extends ModelSlot<?, ?>> slot : slotsOf(unit, ref.alias())) {
			for (What what : What.values()) {
				for (Class<? extends FMLObject> type : objectsOf(service, slot, what)) {
					FML fml = type.getAnnotation(FML.class);
					if (fml != null && fml.value().equals(ref.keyword())) {
						parametersOf(context, sink, FMLModelContext.getFMLEntity((Class) type, factory), ref.given());
					}
				}
			}
		}
	}

	private static void parametersOf(CompletionContext context, CompletionSink sink, FMLEntity<?> entity, List<String> given) {
		if (entity == null) {
			return;
		}
		for (FMLProperty<?, ?> property : entity.getProperties()) {
			String name = property.getName();
			if (given.contains(name)) {
				continue;
			}
			String description = property.getDescription();
			sink.add(FMLCompletion.of(name, Kind.PROPERTY, new Insertion(context.replaceRange(), List.of(new Segment.Text(name + " = "))))
					.withDetail(property.getType() != null ? TypeUtils.simpleRepresentation(property.getType()) : null)
					.withDocumentation(description == null || description.isEmpty() ? null : () -> description)
					.withRelevance(RELEVANCE + (property.isRequired() ? 1 : 0)));
		}
	}
}
