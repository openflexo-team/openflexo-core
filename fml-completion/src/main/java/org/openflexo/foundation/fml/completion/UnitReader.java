package org.openflexo.foundation.fml.completion;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.logging.Logger;

import org.openflexo.connie.Bindable;
import org.openflexo.connie.BindingFactory;
import org.openflexo.connie.BindingModel;
import org.openflexo.connie.DataBinding;
import org.openflexo.connie.BindingVariable;
import org.openflexo.connie.DefaultBindable;
import org.openflexo.connie.binding.Function.FunctionArgument;
import org.openflexo.connie.binding.FunctionPathElement;
import org.openflexo.foundation.fml.CreationScheme;
import org.openflexo.foundation.fml.DeletionScheme;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.FlexoConcept;
import org.openflexo.foundation.fml.VirtualModel;
import org.openflexo.foundation.fml.FlexoBehaviour;
import org.openflexo.foundation.fml.FlexoBehaviourArgument;
import org.openflexo.foundation.fml.binding.FlexoBehaviourPathElement;
import org.openflexo.foundation.fml.completion.LexicalContext.BraceKind;
import org.openflexo.foundation.fml.completion.LexicalContext.CallSite;
import org.openflexo.foundation.fml.completion.LexicalContext.Scope;
import org.openflexo.foundation.fml.controlgraph.FMLControlGraph;

/**
 * What the unit of the last good parse knows about the place of the caret: the object that holds it, hence the bindings valid there, and the
 * type of an expression written before a dot. Everything here runs in the thread that owns the model.
 *
 * <p>
 * The text being typed rarely parses, and its positions are not those of the last parse: the object that holds the caret is found by the
 * names of the declarations around it (see {@link #bindableAt}).
 * </p>
 */
final class UnitReader {

	private static final Logger logger = Logger.getLogger(UnitReader.class.getPackage().getName());

	private UnitReader() {
	}

	/**
	 * @return the bindable of the context of the caret ({@code null} when nothing is known there): the unit, a model or a concept, or the control
	 *         graph of the behaviour whose body holds the caret, so that its local variables are seen.
	 *
	 *         <p>
	 *         The object is found by the names of the declarations that enclose the caret in the text being typed, not by a position in the
	 *         text of the last parse: a text that does not parse is edited anywhere, and its positions are no longer those of the unit. A
	 *         declaration that is not in the unit yet (a concept or a behaviour being typed) has no bindable: nothing is known there.
	 *         </p>
	 */
	static Bindable bindableAt(CompletionRequest request, LexicalContext lexical) {
		FMLCompilationUnit unit = request.unit();
		if (unit == null) {
			return null;
		}
		List<Scope> scopes = lexical.scopes;
		VirtualModel model = unit.getVirtualModel();
		if (scopes.isEmpty() || model == null) {
			return unit;
		}
		// The model is the first declaration, whatever its name is in the text (it may be being renamed)
		FlexoConcept current = model;
		int i = 1;
		while (i < scopes.size() && scopes.get(i).kind() == BraceKind.DECLARATIONS) {
			current = declarationNamed(current, scopes.get(i));
			if (current == null) {
				return null;
			}
			i++;
		}
		if (scopes.get(0).kind() != BraceKind.DECLARATIONS) {
			return unit;
		}
		if (i == scopes.size() || scopes.get(i).kind() != BraceKind.BLOCK) {
			// Among the members of the concept
			return current;
		}
		FlexoBehaviour behaviour = behaviourOf(current, scopes.get(i));
		if (behaviour == null) {
			// A behaviour that is not in the unit yet: what the concept offers is valid in its body
			return current;
		}
		return behaviour.getControlGraph() != null ? behaviour.getControlGraph() : behaviour;
	}

	/**
	 * @return what a header of {@code concept}, {@code event}, {@code exception} or {@code model} designates in its container: a model contained
	 *         in a model, a concept nested in a concept, or a concept at the root of a model (which the model does not list as embedded); null
	 *         when the unit has none of that name
	 */
	private static FlexoConcept declarationNamed(FlexoConcept container, Scope header) {
		String name = header.name();
		if (name == null) {
			return null;
		}
		if (container instanceof VirtualModel model) {
			if ("model".equals(header.introducer())) {
				List<VirtualModel> contained = model.getVirtualModels();
				if (contained != null) {
					for (VirtualModel vm : contained) {
						if (name.equals(vm.getName())) {
							return vm;
						}
					}
				}
				return null;
			}
			for (FlexoConcept root : model.getAllRootFlexoConcepts()) {
				if (name.equals(root.getName())) {
					return root;
				}
			}
		}
		return container.getEmbeddedFlexoConcept(name);
	}

	/** @return the behaviour a header designates among those declared by a concept: its name, its kind and its number of arguments */
	private static FlexoBehaviour behaviourOf(FlexoConcept concept, Scope header) {
		String introducer = header.introducer();
		List<FlexoBehaviour> candidates = new ArrayList<>();
		for (FlexoBehaviour b : concept.getDeclaredFlexoBehaviours()) {
			boolean creation = b instanceof CreationScheme;
			boolean deletion = b instanceof DeletionScheme;
			boolean kindMatches = "create".equals(introducer) ? creation : "delete".equals(introducer) ? deletion : !creation && !deletion;
			// create(...) is anonymous, create::init(...) is named init
			boolean nameMatches = header.name() == null || header.name().equals(introducer) && (creation || deletion)
					|| header.name().equals(b.getName());
			if (kindMatches && nameMatches) {
				candidates.add(b);
			}
		}
		if (candidates.size() > 1 && header.arity() >= 0) {
			List<FlexoBehaviour> sameArity = new ArrayList<>();
			for (FlexoBehaviour b : candidates) {
				if (b.getParameters().size() == header.arity()) {
					sameArity.add(b);
				}
			}
			if (!sameArity.isEmpty()) {
				candidates = sameArity;
			}
		}
		return candidates.isEmpty() ? null : candidates.get(0);
	}

	/**
	 * @return the type of an expression ({@code a.b(1)}) in the context of a bindable, or null when it does not resolve. The expression is
	 *         evaluated against a bindable disconnected from the model, with the same binding model and factory: reading it must change nothing.
	 */
	static Type typeOf(String expression, Bindable context) {
		if (context == null || expression == null) {
			return null;
		}
		Bindable disconnected = disconnectedFrom(context);
		if (disconnected.getBindingFactory() == null || disconnected.getBindingModel() == null) {
			return null;
		}
		DataBinding<?> binding = new DataBinding<>(expression, disconnected);
		try {
			return binding.isValid() ? binding.getAnalyzedType() : null;
		} finally {
			// A binding listens to the binding model of its owner, and to its variables: left alone, each completion would leave listeners on
			// the model
			binding.delete();
		}
	}

	/** @return the creation schemes of the concept of {@code new Name(}, or those of that name of {@code new Name::scheme(} */
	private static List<CallCandidate> creationSchemesOf(CallSite call, FMLCompilationUnit unit) {
		List<CallCandidate> candidates = new ArrayList<>();
		FlexoConcept concept = unit != null ? unit.lookupFlexoConceptWithName(call.name()) : null;
		if (concept == null) {
			return candidates;
		}
		for (CreationScheme scheme : concept.getCreationSchemes()) {
			if (call.scheme() != null && !call.scheme().equals(scheme.getName())) {
				continue;
			}
			List<CallCandidate.Parameter> parameters = new ArrayList<>();
			for (FlexoBehaviourArgument argument : scheme.getParameters()) {
				parameters.add(new CallCandidate.Parameter(argument.getName(), argument.getType()));
			}
			String name = call.scheme() != null ? call.name() + "::" + call.scheme() : call.name();
			candidates.add(new CallCandidate(name, parameters, null, scheme::getDescription));
		}
		return candidates;
	}

	/**
	 * @return what a call may be calling: the behaviours and the methods of that name that the binding factory finds accessible on the type of
	 *         the receiver; empty for a bare call (a behaviour of the same instance is called on {@code this}), or when the receiver does not
	 *         resolve
	 */
	static List<CallCandidate> candidatesOf(CallSite call, Bindable context, FMLCompilationUnit unit) {
		List<CallCandidate> candidates = new ArrayList<>();
		if (call != null && call.creation()) {
			return creationSchemesOf(call, unit);
		}
		if (call == null || call.qualifier() == null || context == null) {
			return candidates;
		}
		Type type = typeOf(call.qualifier(), context);
		Bindable disconnected = disconnectedFrom(context);
		if (type == null || disconnected.getBindingFactory() == null) {
			return candidates;
		}
		for (FunctionPathElement<?> element : disconnected.getBindingFactory()
				.getAccessibleFunctionPathElements(new BindingVariable("temp", type), disconnected)) {
			if (!call.name().equals(element.getMethodName())) {
				continue;
			}
			List<CallCandidate.Parameter> parameters = new ArrayList<>();
			for (FunctionArgument argument : element.getFunctionArguments()) {
				parameters.add(new CallCandidate.Parameter(argument.getArgumentName(), argument.getArgumentType()));
			}
			Supplier<String> documentation = element instanceof FlexoBehaviourPathElement behaviourElement
					? () -> behaviourElement.getFlexoBehaviour().getDescription()
					: null;
			candidates.add(new CallCandidate(call.name(), parameters, element.getType(), documentation));
		}
		return candidates;
	}

	/** @return a disconnected bindable with the binding factory of the context and another binding model */
	static Bindable withBindingModel(Bindable context, BindingModel model) {
		return new DefaultBindable() {
			@Override
			public BindingModel getBindingModel() {
				return model;
			}

			@Override
			public BindingFactory getBindingFactory() {
				return context.getBindingFactory();
			}

			@Override
			public void notifiedBindingDecoded(DataBinding<?> dataBinding) {
			}

			@Override
			public void notifiedBindingChanged(DataBinding<?> dataBinding) {
			}
		};
	}

	static Bindable disconnectedFrom(Bindable context) {
		return new DefaultBindable() {
			@Override
			public BindingModel getBindingModel() {
				if (context instanceof FMLControlGraph controlGraph) {
					return controlGraph.getInferedBindingModel();
				}
				return context.getBindingModel();
			}

			@Override
			public BindingFactory getBindingFactory() {
				return context.getBindingFactory();
			}

			@Override
			public void notifiedBindingDecoded(DataBinding<?> dataBinding) {
			}

			@Override
			public void notifiedBindingChanged(DataBinding<?> dataBinding) {
			}
		};
	}
}
