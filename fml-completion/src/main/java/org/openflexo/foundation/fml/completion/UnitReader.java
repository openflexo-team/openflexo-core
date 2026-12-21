package org.openflexo.foundation.fml.completion;

import java.lang.reflect.Type;
import java.util.List;
import java.util.logging.Logger;

import org.openflexo.connie.Bindable;
import org.openflexo.connie.BindingFactory;
import org.openflexo.connie.BindingModel;
import org.openflexo.connie.DataBinding;
import org.openflexo.connie.DefaultBindable;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.FlexoBehaviour;
import org.openflexo.foundation.fml.controlgraph.FMLControlGraph;
import org.openflexo.foundation.fml.parser.FMLObjectNode;
import org.openflexo.foundation.fml.parser.fmlnodes.FMLCompilationUnitNode;
import org.openflexo.foundation.fml.FMLPrettyPrintable;

/**
 * What the unit of the last good parse knows about the place of the caret: the object that holds it, hence the bindings valid there, and the
 * type of an expression written before a dot. Everything here runs in the thread that owns the model.
 *
 * <p>
 * The positions of the nodes refer to the text that was parsed, not to the text being typed: the caret is looked up where the two texts
 * still agree (the start of the expression being completed), which is where the last parse is a reliable witness of the context.
 * </p>
 */
final class UnitReader {

	private static final Logger logger = Logger.getLogger(UnitReader.class.getPackage().getName());

	private UnitReader() {
	}

	/** @return the bindable of the context of the caret ({@code null} when nothing is known), as the editor chooses it */
	static Bindable bindableAt(CompletionRequest request, LexicalContext lexical) {
		FMLCompilationUnit unit = request.unit();
		if (unit == null) {
			return null;
		}
		FMLObjectNode<?, ?, ?> root = request.rootNode();
		if (root == null && unit.getPrettyPrintDelegate() instanceof FMLCompilationUnitNode) {
			root = (FMLCompilationUnitNode) unit.getPrettyPrintDelegate();
		}
		if (root == null) {
			return unit;
		}
		String parsed = request.textOfRootNode();
		int anchor = lexical.qualifier != null ? lexical.qualifierStart : lexical.replaceRange.start();
		int position = Math.min(anchor, commonPrefixLength(request.text(), parsed));
		int row = 1;
		int lineStart = 0;
		for (int i = 0; i < position; i++) {
			// The line breaks of RawSource: \r\n, \r or \n
			char c = parsed.charAt(i);
			if (c == '\n' || c == '\r' && (i + 1 >= parsed.length() || parsed.charAt(i + 1) != '\n')) {
				row++;
				lineStart = i + 1;
			}
		}
		List<FMLPrettyPrintable> path = root.getFMLObjectsAtLocation(row, position - lineStart);
		boolean inBody = !lexical.braces.isEmpty() && lexical.braces.get(lexical.braces.size() - 1) == LexicalContext.BraceKind.BLOCK;
		for (int i = path.size() - 1; i >= 0; i--) {
			Bindable bindable = bindableOf(path.get(i), inBody);
			if (bindable != null) {
				return bindable;
			}
		}
		return unit;
	}

	private static Bindable bindableOf(Object object, boolean inBody) {
		if (object instanceof FlexoBehaviour behaviour) {
			// Between the braces of its body the caret sees the local variables of the body, not only the arguments
			return inBody && behaviour.getControlGraph() != null ? behaviour.getControlGraph() : behaviour;
		}
		if (object instanceof FMLControlGraph || object instanceof Bindable) {
			return (Bindable) object;
		}
		return null;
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

	private static int commonPrefixLength(String a, String b) {
		int n = Math.min(a.length(), b.length());
		int i = 0;
		while (i < n && a.charAt(i) == b.charAt(i)) {
			i++;
		}
		return i;
	}
}
