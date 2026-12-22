package org.openflexo.foundation.fml.completion.contributors;

import java.lang.reflect.Type;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.openflexo.connie.Bindable;
import org.openflexo.connie.BindingModel;
import org.openflexo.connie.BindingVariable;
import org.openflexo.connie.type.TypeUtils;
import org.openflexo.foundation.fml.FlexoConceptInstanceType;
import org.openflexo.foundation.fml.FlexoEnumType;
import org.openflexo.foundation.fml.FlexoException;
import org.openflexo.foundation.fml.completion.CompletionContext;
import org.openflexo.foundation.fml.rt.error.FMLError;
import org.openflexo.foundation.fml.completion.CompletionContributor;
import org.openflexo.foundation.fml.completion.CompletionSink;
import org.openflexo.foundation.fml.completion.FMLCompletion;
import org.openflexo.foundation.fml.completion.Insertion;
import org.openflexo.foundation.fml.completion.Kind;
import org.openflexo.foundation.fml.completion.Site;

/**
 * The names that begin a path (spec 9.6.3): the local variables, the arguments, the properties of the concept and of what contains it, and the
 * built-in names ({@code this}, {@code container}...). They are the variables of the binding model of the place of the caret, innermost first:
 * a name hidden by a nearer one is proposed once.
 *
 * <p>
 * A behaviour of the same instance is not proposed: a bare call does not resolve (spec 7.4), it is written {@code this.name()}, which the
 * members after {@code this.} propose.
 * </p>
 */
public class RootBindingContributor implements CompletionContributor {

	/** The nearest scope comes first: a local variable before a property of the model */
	private static final double FIRST = 30;
	private static final double LAST = 10;
	/** The name has the type that the parameter expects */
	private static final double FITS = 15;

	/** Still resolved, but the arguments are written by their name (spec 7.2.1) */
	private static final String DEPRECATED_NAME = "parameters";

	@Override
	public Set<Site> sites() {
		return Set.of(Site.STATEMENT, Site.EXPRESSION);
	}

	@Override
	public void contribute(CompletionContext context, CompletionSink sink) {
		Bindable bindable = context.disconnectedBindable();
		BindingModel model = bindable != null ? bindable.getBindingModel() : null;
		if (model == null) {
			return;
		}
		List<BindingVariable> variables = model.getAccessibleBindingVariables();
		if (variables == null) {
			return;
		}
		// In the arguments of a call: the names whose type fits the parameter come first
		List<Type> expected = context.expectedArgumentTypes();
		Set<String> seen = new HashSet<>();
		int rank = 0;
		for (BindingVariable variable : variables) {
			if (sink.isCancelled()) {
				return;
			}
			String name = variable.getVariableName();
			if (name == null || !seen.add(name)) {
				continue;
			}
			if ("delete".equals(context.lastToken()) && !isInstance(variable.getType())
					|| "throw".equals(context.lastToken()) && !isRaisable(variable.getType())) {
				continue;
			}
			boolean deprecated = DEPRECATED_NAME.equals(name);
			double relevance = Math.max(LAST, FIRST - rank++) - (deprecated ? 20 : 0);
			if (!expected.isEmpty() && variable.getType() != null
					&& expected.stream().anyMatch(type -> TypeUtils.isTypeAssignableFrom(type, variable.getType()))) {
				relevance += FITS;
			}
			sink.add(FMLCompletion.of(name, Kind.VARIABLE, Insertion.text(context.replaceRange(), name))
					.withDetail(variable.getType() != null ? TypeUtils.simpleRepresentation(variable.getType()) : null).withRelevance(relevance)
					.withDeprecated(deprecated));
		}
	}

	/** What may be deleted: an instance of a concept (not a value of an enum) */
	private static boolean isInstance(Type type) {
		return type instanceof FlexoConceptInstanceType && !(type instanceof FlexoEnumType);
	}

	/** What may be thrown: an exception, or an error that was caught */
	private static boolean isRaisable(Type type) {
		if (type instanceof FlexoConceptInstanceType instanceType) {
			return instanceType.getFlexoConcept() instanceof FlexoException;
		}
		Class<?> raw = type != null ? TypeUtils.getRawType(type) : null;
		return raw != null && FMLError.class.isAssignableFrom(raw);
	}
}
