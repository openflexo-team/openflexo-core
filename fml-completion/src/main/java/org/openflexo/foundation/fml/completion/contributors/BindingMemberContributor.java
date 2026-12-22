package org.openflexo.foundation.fml.completion.contributors;

import java.lang.reflect.Type;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.openflexo.connie.Bindable;
import org.openflexo.connie.BindingFactory;
import org.openflexo.connie.BindingVariable;
import org.openflexo.connie.binding.Function.FunctionArgument;
import org.openflexo.connie.binding.FunctionPathElement;
import org.openflexo.connie.binding.SimplePathElement;
import org.openflexo.connie.type.TypeUtils;
import org.openflexo.foundation.fml.FlexoBehaviour;
import org.openflexo.foundation.fml.FlexoProperty;
import org.openflexo.foundation.fml.binding.FlexoBehaviourPathElement;
import org.openflexo.foundation.fml.binding.FlexoPropertyPathElement;
import org.openflexo.foundation.fml.completion.CompletionContext;
import org.openflexo.foundation.fml.completion.CompletionContributor;
import org.openflexo.foundation.fml.completion.CompletionSink;
import org.openflexo.foundation.fml.completion.FMLCompletion;
import org.openflexo.foundation.fml.completion.Insertion;
import org.openflexo.foundation.fml.completion.Kind;
import org.openflexo.foundation.fml.completion.Segment;
import org.openflexo.foundation.fml.completion.Site;

/**
 * After a dot: the properties and the behaviours (or the fields and the methods of a Java type) that the binding factory finds accessible
 * on the type of what precedes the dot. Nothing is proposed when the qualifier does not resolve, since nothing valid is known to follow it.
 */
public class BindingMemberContributor implements CompletionContributor {

	/** The members declared in FML come before those of the Java types they are built on */
	private static final double FML_RELEVANCE = 10;

	@Override
	public Set<Site> sites() {
		return Set.of(Site.BINDING_MEMBER);
	}

	@Override
	public void contribute(CompletionContext context, CompletionSink sink) {
		Type type = context.qualifierType();
		Bindable bindable = context.bindable();
		if (type == null || bindable == null) {
			return;
		}
		BindingFactory factory = bindable.getBindingFactory();
		if (factory == null) {
			return;
		}
		Bindable disconnected = context.disconnectedBindable();
		BindingVariable parent = new BindingVariable("temp", type);
		for (SimplePathElement<?> element : factory.getAccessibleSimplePathElements(parent, disconnected)) {
			if (sink.isCancelled()) {
				return;
			}
			if (element instanceof FlexoPropertyPathElement || isPublicInJava(parent.getType(), element.getPropertyName(), false)) {
				sink.add(simple(context, element));
			}
		}
		for (FunctionPathElement<?> element : factory.getAccessibleFunctionPathElements(parent, disconnected)) {
			if (sink.isCancelled()) {
				return;
			}
			if (element instanceof FlexoBehaviourPathElement || isPublicInJava(parent.getType(), element.getMethodName(), true)) {
				sink.add(function(context, element));
			}
		}
	}

	/**
	 * The binding factory lists the members of a Java class whatever their visibility ({@code coder} of a {@code String}): only the public ones
	 * may be written. A type that is not a plain Java one (a concept) is left as it is.
	 */
	private static boolean isPublicInJava(Type type, String name, boolean method) {
		if (!(type instanceof Class || type instanceof ParameterizedType)) {
			return true;
		}
		Class<?> raw = TypeUtils.getBaseClass(type);
		if (raw == null || raw.isArray() || raw.isPrimitive()) {
			return true;
		}
		String capitalized = Character.toUpperCase(name.charAt(0)) + name.substring(1);
		for (Method m : raw.getMethods()) {
			if (m.getName().equals(name) || !method && (m.getName().equals("get" + capitalized) || m.getName().equals("is" + capitalized))) {
				return true;
			}
		}
		if (!method) {
			for (Field field : raw.getFields()) {
				if (field.getName().equals(name)) {
					return true;
				}
			}
		}
		// The methods of Object, which an interface does not list
		return raw.isInterface() && ("class".equals(name) || isPublicInJava(Object.class, name, method));
	}

	private static FMLCompletion simple(CompletionContext context, SimplePathElement<?> element) {
		String name = element.getPropertyName();
		FMLCompletion completion = FMLCompletion.of(name, Kind.PROPERTY, Insertion.text(context.replaceRange(), name))
				.withDetail(TypeUtils.simpleRepresentation(element.getType()));
		if (element instanceof FlexoPropertyPathElement<?> fmlProperty) {
			FlexoProperty<?> property = fmlProperty.getProperty();
			completion = completion.withRelevance(FML_RELEVANCE).withDocumentation(() -> property.getDescription());
		}
		return completion;
	}

	private static FMLCompletion function(CompletionContext context, FunctionPathElement<?> element) {
		String name = element.getMethodName();
		List<Segment> template = new ArrayList<>();
		template.add(new Segment.Text(name + "("));
		List<String> signature = new ArrayList<>();
		int index = 1;
		for (FunctionArgument argument : element.getFunctionArguments()) {
			if (index > 1) {
				template.add(new Segment.Text(", "));
			}
			template.add(new Segment.Placeholder(index++, argument.getArgumentName()));
			signature.add(TypeUtils.simpleRepresentation(argument.getArgumentType()) + " " + argument.getArgumentName());
		}
		template.add(new Segment.Text(")"));
		template.add(new Segment.Cursor());
		String detail = "(" + String.join(", ", signature) + ") : " + TypeUtils.simpleRepresentation(element.getType());
		boolean fml = element instanceof FlexoBehaviourPathElement;
		FMLCompletion completion = FMLCompletion
				.of(name, fml ? Kind.BEHAVIOUR : Kind.METHOD, new Insertion(context.replaceRange(), template)).withDetail(detail);
		if (fml) {
			FlexoBehaviour behaviour = ((FlexoBehaviourPathElement) element).getFlexoBehaviour();
			completion = completion.withRelevance(FML_RELEVANCE).withDocumentation(() -> behaviour.getDescription());
		}
		return completion;
	}
}
