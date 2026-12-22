package org.openflexo.foundation.fml.completion.contributors;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.openflexo.connie.type.TypeUtils;
import org.openflexo.foundation.fml.ElementImportDeclaration;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.FlexoConcept;
import org.openflexo.foundation.fml.FlexoEnum;
import org.openflexo.foundation.fml.FlexoEvent;
import org.openflexo.foundation.fml.FlexoException;
import org.openflexo.foundation.fml.JavaImportDeclaration;
import org.openflexo.foundation.fml.TypeDeclaration;
import org.openflexo.foundation.fml.UseModelSlotDeclaration;
import org.openflexo.foundation.fml.FlexoRole;
import org.openflexo.foundation.technologyadapter.ModelSlot;
import org.openflexo.foundation.fml.VirtualModel;
import org.openflexo.foundation.fml.completion.CompletionContext;
import org.openflexo.foundation.fml.completion.CompletionContext.TypeExpectation;
import org.openflexo.foundation.fml.completion.CompletionContributor;
import org.openflexo.foundation.fml.completion.CompletionSink;
import org.openflexo.foundation.fml.completion.FMLCompletion;
import org.openflexo.foundation.fml.completion.Insertion;
import org.openflexo.foundation.fml.completion.Kind;
import org.openflexo.foundation.fml.completion.Site;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.fml.rt.error.FMLErrorTypes;

/**
 * The type names of the typing space of the unit (spec 4.8), where a type is written: the concepts and models of the unit, those of the models
 * it imports, the Java types it imports, its {@code typedef}s and named imports, the language types and, where a primitive type is accepted, the
 * primitive types. A type is also the way a member of a model begins ({@code Item item;}) and a local variable ({@code String s = ...;}).
 *
 * <p>
 * Not yet: the types of the technology adapters the unit declares with {@code use}, and a Java type the unit does not import (which would come
 * with its import).
 * </p>
 */
public class TypeContributor implements CompletionContributor {

	private static final double UNIT = 20;
	private static final double IMPORTED = 18;
	private static final double DECLARED_ALIAS = 16;
	private static final double LANGUAGE = 12;

	/** spec 4.2 */
	private static final List<String> PRIMITIVES = List.of("boolean", "char", "byte", "short", "int", "long", "float", "double");
	/** spec 4.3: the types that every unit knows */
	private static final List<String> LANGUAGE_TYPES = List.of("String", "ConceptInstance", "MatchingSet");

	@Override
	public Set<Site> sites() {
		return Set.of(Site.TYPE, Site.REFERENCE_TYPE, Site.DECLARATION_BODY, Site.STATEMENT);
	}

	@Override
	public void contribute(CompletionContext context, CompletionSink sink) {
		Site site = context.site();
		TypeExpectation expected = context.typeExpectation();
		if (expected != TypeExpectation.ANY) {
			restricted(context, sink, expected);
			return;
		}
		boolean primitives = site != Site.REFERENCE_TYPE;
		if (primitives) {
			for (String primitive : PRIMITIVES) {
				add(context, sink, primitive, null, Kind.TYPE, LANGUAGE);
			}
		}
		if (site == Site.DECLARATION_BODY) {
			// The return type of a behaviour that returns nothing
			add(context, sink, "void", null, Kind.TYPE, LANGUAGE);
		}
		for (String language : LANGUAGE_TYPES) {
			add(context, sink, language, null, Kind.TYPE, LANGUAGE);
		}
		FMLCompilationUnit unit = context.unit();
		if (unit == null) {
			return;
		}
		concepts(context, sink, unit, true, new HashSet<>());
		for (JavaImportDeclaration java : unit.getJavaImports()) {
			String name = java.getAbbrev() != null ? java.getAbbrev() : simpleName(java.getFullQualifiedClassName());
			add(context, sink, name, java.getFullQualifiedClassName(), Kind.TYPE, DECLARED_ALIAS);
		}
		for (TypeDeclaration typedef : unit.getTypeDeclarations()) {
			add(context, sink, typedef.getAbbrev(),
					typedef.getReferencedType() != null ? TypeUtils.simpleRepresentation(typedef.getReferencedType()) : null, Kind.TYPE,
					DECLARED_ALIAS);
		}
		technologyTypes(context, sink, unit);
		for (ElementImportDeclaration named : unit.getElementImports()) {
			if (!named.isAnonymous()) {
				add(context, sink, named.getAbbrev(),
						named.getDeclaredType() != null ? TypeUtils.simpleRepresentation(named.getDeclaredType()) : null, Kind.TYPE,
						DECLARED_ALIAS);
			}
		}
	}

	/** Only what may be written there: events after {@code fire new}, exceptions, what has instances after {@code select} */
	private void restricted(CompletionContext context, CompletionSink sink, TypeExpectation expected) {
		if (expected == TypeExpectation.EXCEPTION_OR_ERROR) {
			FMLErrorTypes.getImplicitTypes().forEach((name, type) -> add(context, sink, name, null, Kind.TYPE, LANGUAGE));
		}
		FMLCompilationUnit unit = context.unit();
		if (unit == null) {
			return;
		}
		concepts(context, sink, unit, true, new HashSet<>());
		if (expected == TypeExpectation.CONCEPT) {
			technologyTypes(context, sink, unit);
		}
	}

	private static boolean accepts(TypeExpectation expected, FlexoConcept concept) {
		switch (expected) {
			case EVENT:
				return concept instanceof FlexoEvent;
			case EXCEPTION:
			case EXCEPTION_OR_ERROR:
				return concept instanceof FlexoException;
			case CONCEPT:
				return !(concept instanceof FlexoEvent || concept instanceof FlexoException || concept instanceof FlexoEnum);
			default:
				return true;
		}
	}

	/**
	 * The types that the model slots declared with {@code use} bring (spec 4.8): the type of the slot itself and those of its roles, under their
	 * simple names, as {@code lookupClassInUseDeclarations} resolves them
	 */
	private static void technologyTypes(CompletionContext context, CompletionSink sink, FMLCompilationUnit unit) {
		for (UseModelSlotDeclaration use : unit.getAccessibleUseDeclarations()) {
			Class<? extends ModelSlot<?, ?>> slot = use.getModelSlotClass();
			if (slot == null) {
				continue;
			}
			addType(context, sink, TypeUtils.getTypeArgument(slot, ModelSlot.class, 0));
			if (unit.getServiceManager() != null && unit.getServiceManager().getTechnologyAdapterService() != null) {
				List<?> roles = (List<?>) (List) unit.getServiceManager().getTechnologyAdapterService().getAvailableFlexoRoleTypes((Class) slot);
				for (Object role : roles) {
					addType(context, sink, TypeUtils.getTypeArgument((Class<?>) role, FlexoRole.class, 0));
				}
			}
		}
	}

	private static void addType(CompletionContext context, CompletionSink sink, Type type) {
		Class<?> raw = type != null ? TypeUtils.getRawType(type) : null;
		// "Object" says nothing of the adapter (a role of any Java type)
		if (raw != null && raw != Object.class) {
			add(context, sink, raw.getSimpleName(), raw.getName(), Kind.TYPE, DECLARED_ALIAS - 1);
		}
	}

	/** The concepts, the model and the contained models of a unit, then those of the units it imports (already loaded ones only) */
	private void concepts(CompletionContext context, CompletionSink sink, FMLCompilationUnit unit, boolean own,
			Set<FMLCompilationUnit> visited) {
		if (!visited.add(unit) || sink.isCancelled()) {
			return;
		}
		VirtualModel model = unit.getVirtualModel();
		if (model != null) {
			TypeExpectation expected = context.typeExpectation();
			boolean models = expected == TypeExpectation.ANY || expected == TypeExpectation.CONCEPT;
			double relevance = own ? UNIT : IMPORTED;
			if (models) {
				add(context, sink, model.getName(), null, Kind.MODEL, relevance);
			}
			List<VirtualModel> contained = model.getVirtualModels();
			if (contained != null && models) {
				for (VirtualModel vm : contained) {
					add(context, sink, vm.getName(), qualifiedName(vm, true), Kind.MODEL, relevance);
				}
			}
			for (FlexoConcept concept : model.getAllFlexoConcepts()) {
				if (!accepts(expected, concept)) {
					continue;
				}
				// In its own unit a concept is written by its simple name: say where only a nested one is; of another unit, say which
				add(context, sink, concept.getName(), qualifiedName(concept, !own), Kind.CONCEPT, relevance);
			}
		}
		for (FMLCompilationUnit imported : importedUnits(unit)) {
			concepts(context, sink, imported, false, visited);
		}
	}

	private static List<FMLCompilationUnit> importedUnits(FMLCompilationUnit unit) {
		List<FMLCompilationUnit> returned = new ArrayList<>();
		for (ElementImportDeclaration declaration : unit.getElementImports()) {
			Object referenced = declaration.getReferencedObject();
			if (referenced instanceof CompilationUnitResource resource && resource.isLoaded()) {
				returned.add(resource.getCompilationUnit());
			}
			else if (referenced instanceof FMLCompilationUnit imported) {
				returned.add(imported);
			}
		}
		return returned;
	}

	/**
	 * The name of a concept with those that contain it, as it is written for a concept of another unit ({@code Library$Shelf$Book}); null when
	 * that adds nothing: a concept at the root of its own unit
	 */
	private static String qualifiedName(FlexoConcept concept, boolean withModel) {
		StringBuilder sb = new StringBuilder(concept.getName());
		int containers = 0;
		for (FlexoConcept container = concept.getContainerFlexoConcept(); container != null
				&& container != concept; container = container.getContainerFlexoConcept()) {
			if (!(container instanceof VirtualModel)) {
				sb.insert(0, container.getName() + "$");
				containers++;
			}
		}
		FlexoConcept owner = concept.getOwner();
		if (withModel && owner != null && owner != concept) {
			sb.insert(0, owner.getName() + "$");
		}
		return containers > 0 || withModel ? sb.toString() : null;
	}

	private static String simpleName(String qualified) {
		if (qualified == null) {
			return null;
		}
		return qualified.substring(qualified.lastIndexOf('.') + 1);
	}

	private static void add(CompletionContext context, CompletionSink sink, String name, String detail, Kind kind, double relevance) {
		if (name == null || name.isEmpty()) {
			return;
		}
		sink.add(FMLCompletion.of(name, kind, Insertion.text(context.replaceRange(), name)).withDetail(detail).withRelevance(relevance));
	}
}
