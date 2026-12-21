package org.openflexo.foundation.lsp.navigation;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.openflexo.connie.DataBinding;
import org.openflexo.connie.binding.FunctionPathElement;
import org.openflexo.connie.binding.IBindingPathElement;
import org.openflexo.connie.expr.VisitorException;
import org.openflexo.connie.expr.BindingPath;
import org.openflexo.connie.expr.Expression;
import org.openflexo.foundation.fml.ElementImportDeclaration;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.FMLObject;
import org.openflexo.foundation.fml.FMLPrettyPrintable;
import org.openflexo.foundation.fml.FlexoBehaviour;
import org.openflexo.foundation.fml.FlexoBehaviourArgument;
import org.openflexo.foundation.fml.FlexoConcept;
import org.openflexo.foundation.fml.FlexoConceptInstanceType;
import org.openflexo.foundation.fml.FlexoProperty;
import org.openflexo.foundation.fml.VirtualModel;
import org.openflexo.foundation.fml.VirtualModelInstanceType;
import org.openflexo.foundation.fml.parser.FMLObjectNode;
import org.openflexo.foundation.lsp.workspace.FMLDocumentQuery;
import org.openflexo.p2pp.RawSource.RawSourceFragment;
import org.openflexo.pamela.annotations.Getter;

/**
 * What the word under the cursor refers to, in an FML unit (CORE-F-35, phase 3): the object declared elsewhere that a go to definition
 * reaches and a hover describes.
 *
 * The objects whose text holds the cursor are examined from the most precise one outwards:
 * <ol>
 * <li>the expressions of the object (its {@link DataBinding}s): a path element whose label is the word gives the property, behaviour,
 * creation scheme, parameter or declaration it denotes (path elements have no position of their own: the word finds them again);</li>
 * <li>the references the object declares: its type and the types of its parameters (the concept or VirtualModel of an instance type), the
 * concepts it extends, the unit of an {@code import};</li>
 * <li>the object itself, when the word is its name.</li>
 * </ol>
 */
public class FMLReferences {

	private static final Logger logger = Logger.getLogger(FMLReferences.class.getPackage().getName());

	/** The accessors of a path element or a binding variable that give the FML object it denotes, most precise first */
	private static final String[] TARGET_ACCESSORS = { "getFlexoProperty", "getFlexoBehaviour", "getCreationScheme", "getParameter",
			"getFlexoBehaviourParameter", "getArgument", "getDeclarationStatement", "getFlexoConcept", "getVirtualModel" };

	/** The word under the cursor and the objects whose text holds it, outermost first */
	public static class Context {
		public final String word;
		public final List<FMLPrettyPrintable> path;
		/** The text the positions refer to, and the offset of the cursor in it */
		final String text;
		final int offset;

		Context(String word, List<FMLPrettyPrintable> path, String text, int offset) {
			this.word = word;
			this.path = path;
			this.text = text;
			this.offset = offset;
		}

		/** The most precise object at the cursor */
		public FMLPrettyPrintable innermost() {
			return path.isEmpty() ? null : path.get(path.size() - 1);
		}
	}

	/**
	 * @param line
	 *            0-based line of the cursor
	 * @param character
	 *            0-based character of the cursor
	 */
	public static Context context(FMLDocumentQuery query, int line, int character) {
		String word = wordAt(query.getText(), line, character);
		return new Context(word, query.getRootNode().getFMLObjectsAtLocation(line + 1, character), query.getText(),
				offsetOf(query.getText(), line, character));
	}

	/** The offset in a text of a 0-based line and character (-1 when outside the text); lines end with \\n, \\r\\n or \\r */
	static int offsetOf(String text, int line, int character) {
		int offset = 0;
		int currentLine = 0;
		while (currentLine < line) {
			if (offset >= text.length()) {
				return -1;
			}
			char c = text.charAt(offset++);
			if (c == '\r' && offset < text.length() && text.charAt(offset) == '\n') {
				offset++;
				currentLine++;
			}
			else if (c == '\n' || c == '\r') {
				currentLine++;
			}
		}
		return offset + character <= text.length() ? offset + character : -1;
	}

	/**
	 * @return the object the word under the cursor refers to, null when none
	 */
	public static FMLObject resolve(Context context) {
		if (context.word == null) {
			return null;
		}
		for (int i = context.path.size() - 1; i >= 0; i--) {
			FMLPrettyPrintable object = context.path.get(i);
			FMLObject target = fromBindings(object, context);
			if (target == null) {
				target = fromDeclarations(object, context.word);
			}
			if (target != null) {
				return target;
			}
		}
		return null;
	}

	/** The identifier (letters, digits, underscore) holding the cursor, null when the cursor is on none */
	static String wordAt(String text, int line, int character) {
		String[] rows = text.split("\r\n|\r|\n", -1);
		if (line < 0 || line >= rows.length) {
			return null;
		}
		String row = rows[line];
		int start = Math.min(character, row.length());
		int end = start;
		while (start > 0 && isIdentifierChar(row.charAt(start - 1))) {
			start--;
		}
		while (end < row.length() && isIdentifierChar(row.charAt(end))) {
			end++;
		}
		return end > start ? row.substring(start, end) : null;
	}

	private static boolean isIdentifierChar(char c) {
		return Character.isLetterOrDigit(c) || c == '_';
	}

	private static FMLObject fromDeclarations(FMLPrettyPrintable object, String word) {
		if (object instanceof ElementImportDeclaration) {
			// Anywhere on an import: the object it imports
			Object imported = ((ElementImportDeclaration) object).getReferencedObject();
			// A unit is shown by its VirtualModel
			if (imported instanceof FMLCompilationUnit && ((FMLCompilationUnit) imported).getVirtualModel() != null) {
				return ((FMLCompilationUnit) imported).getVirtualModel();
			}
			return imported instanceof FMLObject ? (FMLObject) imported : null;
		}
		FMLObject found = null;
		if (object instanceof FlexoProperty) {
			found = fromType(((FlexoProperty<?>) object).getType(), word);
		}
		else if (object instanceof FlexoBehaviour) {
			FlexoBehaviour behaviour = (FlexoBehaviour) object;
			found = fromType(behaviour.getReturnType(), word);
			if (found == null && behaviour.getParameters() != null) {
				for (FlexoBehaviourArgument parameter : behaviour.getParameters()) {
					found = fromType(parameter.getType(), word);
					if (found != null) {
						break;
					}
				}
			}
		}
		else if (object instanceof FlexoConcept && ((FlexoConcept) object).getParentFlexoConcepts() != null) {
			for (FlexoConcept parent : ((FlexoConcept) object).getParentFlexoConcepts()) {
				if (word.equals(parent.getName())) {
					found = parent;
					break;
				}
			}
		}
		if (found == null && object instanceof FMLObject && word.equals(((FMLObject) object).getName())) {
			found = (FMLObject) object;
		}
		return found;
	}

	/** The concept or VirtualModel of a type (also inside a parameterized type, such as a list) whose name is the word */
	private static FMLObject fromType(Type type, String word) {
		if (type instanceof FlexoConceptInstanceType) {
			FlexoConcept concept = ((FlexoConceptInstanceType) type).getFlexoConcept();
			return concept != null && word.equals(concept.getName()) ? concept : null;
		}
		if (type instanceof VirtualModelInstanceType) {
			VirtualModel virtualModel = ((VirtualModelInstanceType) type).getVirtualModel();
			return virtualModel != null && word.equals(virtualModel.getName()) ? virtualModel : null;
		}
		if (type instanceof ParameterizedType) {
			for (Type argument : ((ParameterizedType) type).getActualTypeArguments()) {
				FMLObject found = fromType(argument, word);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}

	/**
	 * A path element (or the variable starting a path) of an expression of the object, whose label is the word. Path elements have no
	 * position: the occurrence of the word under the cursor is found by its rank among the occurrences of the word in the text of the
	 * expression (found in the text of the object), and the element of the same rank among those of the expression with that label, in
	 * the order of the text.
	 */
	private static FMLObject fromBindings(FMLPrettyPrintable object, Context context) {
		List<DataBinding<?>> bindings = bindingsOf(object);
		if (bindings.isEmpty()) {
			return null;
		}
		int[] objectRange = rangeOf(object, context.text);
		List<List<FMLObject>> matchesPerBinding = new ArrayList<>();
		for (DataBinding<?> binding : bindings) {
			List<FMLObject> matches = matches(binding, context.word);
			matchesPerBinding.add(matches);
			if (matches.isEmpty() || objectRange == null || context.offset < 0) {
				continue;
			}
			// The expression in the text of the object, holding the cursor
			String expression = binding.toString();
			int from = objectRange[0];
			while (expression != null && !expression.isEmpty()) {
				int at = context.text.indexOf(expression, from);
				if (at < 0 || at > objectRange[1]) {
					break;
				}
				if (context.offset >= at && context.offset <= at + expression.length()) {
					int rank = rankOf(context.text.substring(at, context.offset), context.word);
					return rank < matches.size() ? matches.get(rank) : null;
				}
				from = at + 1;
			}
		}
		// The expression was not found as written (its text was normalized): the rank of the word in the text of the object
		List<FMLObject> all = new ArrayList<>();
		matchesPerBinding.forEach(all::addAll);
		if (all.isEmpty()) {
			return null;
		}
		int rank = objectRange != null && context.offset >= objectRange[0] && context.offset <= objectRange[1]
				? rankOf(context.text.substring(objectRange[0], context.offset), context.word)
				: 0;
		return rank < all.size() ? all.get(rank) : null;
	}

	/** The offsets of the text of an object (its last parsed fragment), null when unknown */
	private static int[] rangeOf(FMLPrettyPrintable object, String text) {
		if (!(object.getPrettyPrintDelegate() instanceof FMLObjectNode)) {
			return null;
		}
		RawSourceFragment fragment = ((FMLObjectNode<?, ?, ?>) object.getPrettyPrintDelegate()).getLastParsedFragment();
		if (fragment == null) {
			return null;
		}
		int start = offsetOf(text, fragment.getStartPosition().getLine() - 1, fragment.getStartPosition().getPos());
		int end = offsetOf(text, fragment.getEndPosition().getLine() - 1, fragment.getEndPosition().getPos());
		return start >= 0 && end >= start ? new int[] { start, end } : null;
	}

	/**
	 * The rank of the word under the cursor among the occurrences of that word: supplied text ends at the cursor, which may be inside the
	 * word or just after it; the occurrences (as whole identifiers) before the identifier holding the cursor are counted
	 */
	static int rankOf(String before, String word) {
		int wordStart = before.length();
		while (wordStart > 0 && isIdentifierChar(before.charAt(wordStart - 1))) {
			wordStart--;
		}
		// The occurrences in the code only: not in a string literal or a comment, which are no path elements
		int count = 0;
		int i = 0;
		while (i < wordStart) {
			char c = before.charAt(i);
			if (c == '"' || c == '\'') {
				i++;
				while (i < before.length() && before.charAt(i) != c) {
					i += before.charAt(i) == '\\' ? 2 : 1;
				}
				i++;
			}
			else if (c == '/' && i + 1 < before.length() && before.charAt(i + 1) == '*') {
				int end = before.indexOf("*/", i + 2);
				i = end < 0 ? before.length() : end + 2;
			}
			else if (c == '/' && i + 1 < before.length() && before.charAt(i + 1) == '/') {
				int end = before.indexOf('\n', i);
				i = end < 0 ? before.length() : end + 1;
			}
			else if (isIdentifierChar(c)) {
				int end = i;
				while (end < before.length() && isIdentifierChar(before.charAt(end))) {
					end++;
				}
				if (end <= wordStart && word.equals(before.substring(i, end))) {
					count++;
				}
				i = end;
			}
			else {
				i++;
			}
		}
		return count;
	}

	/**
	 * The targets of the path elements (and variables) of an expression whose label is the word, in the order of the text: one entry per
	 * occurrence, null when that occurrence denotes no FML object (a Java method, an unresolved element), so that the ranks stay those of
	 * the text. Connie visits the arguments of a call before the call itself, and does not enter them: the expression is walked here.
	 */
	private static List<FMLObject> matches(DataBinding<?> binding, String word) {
		List<FMLObject> found = new ArrayList<>();
		if (binding.getExpression() != null) {
			walk(binding.getExpression(), word, found);
		}
		return found;
	}

	private static void walk(Expression expression, String word, List<FMLObject> found) {
		if (expression instanceof BindingPath) {
			BindingPath path = (BindingPath) expression;
			if (path.getBindingVariable() != null && word.equals(path.getBindingVariable().getVariableName())) {
				found.add(targetOf(path.getBindingVariable()));
			}
			if (path.getBindingPath() != null) {
				for (IBindingPathElement element : path.getBindingPath()) {
					if (word.equals(labelOf(element))) {
						found.add(targetOf(element));
					}
					if (element instanceof FunctionPathElement && ((FunctionPathElement<?>) element).getArguments() != null) {
						for (DataBinding<?> argument : ((FunctionPathElement<?>) element).getArguments()) {
							if (argument != null && argument.getExpression() != null) {
								walk(argument.getExpression(), word, found);
							}
						}
					}
				}
			}
			return;
		}
		for (Expression child : childrenOf(expression)) {
			if (child != null) {
				walk(child, word, found);
			}
		}
	}

	/** The sub-expressions of an expression, in the order of the text (Expression.getChilds, protected in Connie) */
	@SuppressWarnings("unchecked")
	private static List<Expression> childrenOf(Expression expression) {
		try {
			Method getChilds = Expression.class.getDeclaredMethod("getChilds");
			getChilds.setAccessible(true);
			Object children = getChilds.invoke(expression);
			return children instanceof List ? (List<Expression>) children : new ArrayList<>();
		} catch (Exception e) {
			logger.log(Level.FINE, "Cannot read the sub-expressions of " + expression, e);
			return new ArrayList<>();
		}
	}

	/** The label of a path element without its arguments: {@code twice} for {@code twice()} */
	private static String labelOf(IBindingPathElement element) {
		String label = element.getLabel();
		if (label == null) {
			return null;
		}
		int parenthesis = label.indexOf('(');
		return parenthesis >= 0 ? label.substring(0, parenthesis) : label;
	}

	/** The FML object a path element (or a variable) denotes, null when it denotes none */
	private static FMLObject targetOf(Object element) {
		for (String accessor : TARGET_ACCESSORS) {
			try {
				Method method = element.getClass().getMethod(accessor);
				Object value = method.invoke(element);
				if (value instanceof FMLObject) {
					return (FMLObject) value;
				}
			} catch (NoSuchMethodException e) {
				// Not this kind of element
			} catch (Exception e) {
				logger.log(Level.FINE, "Cannot read " + accessor + " of " + element, e);
			}
		}
		// Else the type of the element: an instance of a concept
		try {
			Object type = element.getClass().getMethod("getType").invoke(element);
			if (type instanceof FlexoConceptInstanceType && ((FlexoConceptInstanceType) type).getFlexoConcept() != null) {
				return ((FlexoConceptInstanceType) type).getFlexoConcept();
			}
		} catch (Exception e) {
			// No type
		}
		return null;
	}

	/**
	 * The expressions of an object: the values of its PAMELA properties ({@link Getter}) of type {@link DataBinding}. Computed getters are
	 * not called: some have side effects (a derived inspector is rebuilt)
	 */
	private static List<DataBinding<?>> bindingsOf(Object object) {
		List<DataBinding<?>> bindings = new ArrayList<>();
		java.util.Set<String> seen = new java.util.HashSet<>();
		for (Class<?> type : interfacesOf(object.getClass())) {
			Method[] methods = type.getDeclaredMethods();
			// An order that does not depend on the JVM (getDeclaredMethods has none)
			java.util.Arrays.sort(methods, java.util.Comparator.comparing(Method::getName));
			for (Method method : methods) {
				if (method.getParameterCount() == 0 && DataBinding.class.isAssignableFrom(method.getReturnType())
						&& !Modifier.isStatic(method.getModifiers()) && method.isAnnotationPresent(Getter.class) && seen.add(method.getName())) {
					try {
						Object value = method.invoke(object);
						if (value instanceof DataBinding && !bindings.contains(value)) {
							bindings.add((DataBinding<?>) value);
						}
					} catch (Exception e) {
						logger.log(Level.FINE, "Cannot read " + method.getName() + " of " + object, e);
					}
				}
			}
		}
		return bindings;
	}

	/** Every interface a class implements, directly or not */
	private static java.util.Set<Class<?>> interfacesOf(Class<?> type) {
		java.util.Set<Class<?>> interfaces = new java.util.LinkedHashSet<>();
		java.util.Deque<Class<?>> toVisit = new java.util.ArrayDeque<>();
		for (Class<?> c = type; c != null; c = c.getSuperclass()) {
			toVisit.addAll(java.util.Arrays.asList(c.getInterfaces()));
		}
		while (!toVisit.isEmpty()) {
			Class<?> next = toVisit.poll();
			if (interfaces.add(next)) {
				toVisit.addAll(java.util.Arrays.asList(next.getInterfaces()));
			}
		}
		return interfaces;
	}
}
