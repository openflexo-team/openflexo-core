package org.openflexo.foundation.fml.completion;

import java.lang.reflect.Type;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.openflexo.connie.type.TypeUtils;

/**
 * What a call could be calling: a behaviour or a method of the type of the receiver, with its parameters. Several candidates are overloads.
 *
 * @param documentation
 *            computed on demand, null when there is none
 */
public record CallCandidate(String name, List<Parameter> parameters, Type returnType, Supplier<String> documentation) {

	public record Parameter(String name, Type type) {
		/** {@code String prefix} */
		public String label() {
			return (type != null ? TypeUtils.simpleRepresentation(type) + " " : "") + name;
		}
	}

	public CallCandidate {
		parameters = List.copyOf(parameters);
	}

	/** {@code describe(String prefix, int times) : String} */
	public String label() {
		return name + "(" + parameters.stream().map(Parameter::label).collect(Collectors.joining(", ")) + ")"
				+ (returnType != null ? " : " + TypeUtils.simpleRepresentation(returnType) : "");
	}
}
