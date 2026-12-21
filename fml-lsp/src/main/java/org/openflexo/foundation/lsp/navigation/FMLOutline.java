package org.openflexo.foundation.lsp.navigation;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.SymbolKind;
import org.openflexo.connie.type.PrimitiveType;
import org.openflexo.connie.type.TypeUtils;
import org.openflexo.foundation.fml.AbstractCreationScheme;
import org.openflexo.foundation.fml.AbstractProperty;
import org.openflexo.foundation.fml.ActionScheme;
import org.openflexo.foundation.fml.CloningScheme;
import org.openflexo.foundation.fml.CreationScheme;
import org.openflexo.foundation.fml.DeletionScheme;
import org.openflexo.foundation.fml.EventListener;
import org.openflexo.foundation.fml.ExpressionProperty;
import org.openflexo.foundation.fml.FMLObject;
import org.openflexo.foundation.fml.FMLVariable;
import org.openflexo.foundation.fml.FlexoBehaviour;
import org.openflexo.foundation.fml.FlexoBehaviourArgument;
import org.openflexo.foundation.fml.FlexoConcept;
import org.openflexo.foundation.fml.FlexoConceptInstanceRole;
import org.openflexo.foundation.fml.FlexoEnum;
import org.openflexo.foundation.fml.FlexoEnumValue;
import org.openflexo.foundation.fml.FlexoEvent;
import org.openflexo.foundation.fml.FlexoProperty;
import org.openflexo.foundation.fml.FlexoRole;
import org.openflexo.foundation.fml.GetProperty;
import org.openflexo.foundation.fml.NavigationScheme;
import org.openflexo.foundation.fml.PrimitiveRole;
import org.openflexo.foundation.fml.SynchronizationScheme;
import org.openflexo.foundation.fml.VirtualModel;
import org.openflexo.foundation.fml.parser.FMLObjectNode;
import org.openflexo.foundation.lsp.workspace.FMLDocumentQuery;
import org.openflexo.foundation.lsp.workspace.TextPositions;
import org.openflexo.foundation.technologyadapter.ModelSlot;
import org.openflexo.p2pp.P2PPNode;
import org.openflexo.p2pp.RawSource.RawSourceFragment;

/**
 * The outline of an FML unit (CORE-F-35, phase 3): its VirtualModel, then the concepts, enums and events it contains, down to their
 * properties and behaviours, read from the nodes of the text last merged into the unit. Each object has the range of its whole text and the
 * range of its name (the fragment the integrated editor highlights), and its OpenFlexo nature (VSCODE-F-5).
 */
public class FMLOutline {

	/**
	 * The outline as the request {@code fml/outline} gives it, with the OpenFlexo nature of each object (VSCODE-F-5)
	 */
	public static List<FMLOutlineNode> nodes(FMLDocumentQuery query) {
		List<FMLOutlineNode> nodes = new ArrayList<>();
		collect(query.getRootNode(), query.getPositions(), nodes);
		return nodes;
	}

	/**
	 * The outline for {@code documentSymbol}: the same tree, with the kinds of LSP
	 */
	public static List<DocumentSymbol> symbols(FMLDocumentQuery query) {
		List<DocumentSymbol> symbols = new ArrayList<>();
		for (FMLOutlineNode node : nodes(query)) {
			symbols.add(symbol(node));
		}
		return symbols;
	}

	private static DocumentSymbol symbol(FMLOutlineNode node) {
		DocumentSymbol symbol = new DocumentSymbol(node.name, kindOf(node.nature), node.range, node.selectionRange);
		symbol.setDetail(node.detail);
		if (!node.children.isEmpty()) {
			List<DocumentSymbol> children = new ArrayList<>();
			for (FMLOutlineNode child : node.children) {
				children.add(symbol(child));
			}
			symbol.setChildren(children);
		}
		return symbol;
	}

	private static SymbolKind kindOf(String nature) {
		switch (nature) {
			case "VirtualModel":
				return SymbolKind.Module;
			case "FlexoConcept":
				return SymbolKind.Class;
			case "FlexoEnum":
				return SymbolKind.Enum;
			case "FlexoEnumValue":
				return SymbolKind.EnumMember;
			case "FlexoEvent":
				return SymbolKind.Event;
			default:
				return nature.endsWith("Scheme") || nature.equals("EventListener") || nature.equals("FlexoBehaviour") ? SymbolKind.Method
						: SymbolKind.Property;
		}
	}

	private static void collect(P2PPNode<?, ?> node, TextPositions positions, List<FMLOutlineNode> into) {
		for (P2PPNode<?, ?> child : node.getChildren()) {
			if (child instanceof FMLObjectNode) {
				FMLOutlineNode outlineNode = outlineNode((FMLObjectNode<?, ?, ?>) child, positions);
				if (outlineNode != null) {
					into.add(outlineNode);
					// Only the members of a container: the statements of a behaviour, the values of a property are not in the outline
					if (isContainer(outlineNode.nature)) {
						collect(child, positions, outlineNode.children);
					}
					continue;
				}
			}
			collect(child, positions, into);
		}
	}

	private static boolean isContainer(String nature) {
		return nature.equals("VirtualModel") || nature.equals("FlexoConcept") || nature.equals("FlexoEnum") || nature.equals("FlexoEvent");
	}

	/** The OpenFlexo nature of an object of the outline, null for an object that is not in it (most specific first) */
	static String natureOf(Object object) {
		if (object instanceof VirtualModel) {
			return "VirtualModel";
		}
		if (object instanceof FlexoEnum) {
			return "FlexoEnum";
		}
		if (object instanceof FlexoEnumValue) {
			return "FlexoEnumValue";
		}
		if (object instanceof FlexoEvent) {
			return "FlexoEvent";
		}
		if (object instanceof FlexoConcept) {
			return "FlexoConcept";
		}
		if (object instanceof ModelSlot) {
			return "ModelSlot";
		}
		if (object instanceof PrimitiveRole) {
			PrimitiveType type = ((PrimitiveRole<?>) object).getPrimitiveType();
			return "PrimitiveRole." + (type != null ? type.name() : "Unknown");
		}
		if (object instanceof FlexoConceptInstanceRole) {
			return "FlexoConceptInstanceRole";
		}
		if (object instanceof FMLVariable) {
			return "FMLVariable";
		}
		if (object instanceof FlexoRole) {
			return "FlexoRole";
		}
		if (object instanceof ExpressionProperty) {
			return "ExpressionProperty";
		}
		if (object instanceof GetProperty) {
			// With or without a setter, as FMLIconLibrary shows them
			return "GetProperty";
		}
		if (object instanceof AbstractProperty) {
			return "AbstractProperty";
		}
		if (object instanceof FlexoProperty) {
			return "FlexoProperty";
		}
		if (object instanceof CreationScheme) {
			return "CreationScheme";
		}
		if (object instanceof DeletionScheme) {
			return "DeletionScheme";
		}
		if (object instanceof EventListener) {
			return "EventListener";
		}
		if (object instanceof SynchronizationScheme) {
			return "SynchronizationScheme";
		}
		if (object instanceof CloningScheme) {
			return "CloningScheme";
		}
		if (object instanceof NavigationScheme) {
			return "NavigationScheme";
		}
		if (object instanceof ActionScheme) {
			return "ActionScheme";
		}
		if (object instanceof FlexoBehaviour) {
			return "FlexoBehaviour";
		}
		return null;
	}

	private static FMLOutlineNode outlineNode(FMLObjectNode<?, ?, ?> node, TextPositions positions) {
		Object object = node.getModelObject();
		String nature = natureOf(object);
		RawSourceFragment fragment = node.getLastParsedFragment();
		if (nature == null || fragment == null) {
			return null;
		}
		FMLOutlineNode outlineNode = new FMLOutlineNode();
		outlineNode.nature = nature;
		if (object instanceof FlexoBehaviour) {
			FlexoBehaviour behaviour = (FlexoBehaviour) object;
			// An anonymous constructor or destructor, create(...) or delete(...), as it is written
			if (behaviour instanceof CreationScheme && Boolean.TRUE.equals(((CreationScheme) behaviour).isAnonymous())) {
				outlineNode.name = "create";
			}
			else if (behaviour instanceof DeletionScheme && Boolean.TRUE.equals(((DeletionScheme) behaviour).isAnonymous())) {
				outlineNode.name = "delete";
			}
			else {
				outlineNode.name = behaviour.getName();
			}
			outlineNode.detail = signatureOf(behaviour);
			outlineNode.abstractDeclaration = behaviour.isAbstract();
			outlineNode.overridesDeclaration = !behaviour.isAbstract() && behaviour.overrides();
		}
		else if (object instanceof FlexoProperty) {
			FlexoProperty<?> property = (FlexoProperty<?>) object;
			outlineNode.name = property.getName();
			outlineNode.detail = property.getType() != null ? TypeUtils.simpleRepresentation(property.getType()) : null;
			outlineNode.overridesDeclaration = property.overrides();
		}
		else {
			outlineNode.name = ((FMLObject) object).getName();
			outlineNode.abstractDeclaration = object instanceof FlexoConcept && !(object instanceof VirtualModel)
					&& ((FlexoConcept) object).isAbstract();
		}
		if (outlineNode.name == null || outlineNode.name.isEmpty()) {
			outlineNode.name = "?";
		}
		Range range = positions.range(fragment);
		RawSourceFragment highlight = node.getHighlightFragment();
		Range selection = highlight != null ? positions.range(highlight) : range;
		outlineNode.range = range;
		outlineNode.selectionRange = contains(range, selection) ? selection : range;
		return outlineNode;
	}

	/** The parameters with their types, and the return type: {@code (int v, String s) : int} ({@code void} left out) */
	static String signatureOf(FlexoBehaviour behaviour) {
		StringBuilder sb = new StringBuilder("(");
		if (behaviour.getParameters() != null) {
			boolean first = true;
			for (FlexoBehaviourArgument parameter : behaviour.getParameters()) {
				sb.append(first ? "" : ", ");
				if (parameter.getType() != null) {
					sb.append(TypeUtils.simpleRepresentation(parameter.getType())).append(' ');
				}
				sb.append(parameter.getName());
				first = false;
			}
		}
		sb.append(')');
		// A constructor or a destructor returns no value of its own (the type of a constructor is the instance it creates)
		Type returned = behaviour instanceof AbstractCreationScheme || behaviour instanceof DeletionScheme ? null : behaviour.getReturnType();
		if (returned != null && returned != Void.TYPE && returned != Void.class) {
			sb.append(" : ").append(TypeUtils.simpleRepresentation(returned));
		}
		return sb.toString();
	}

	private static boolean contains(Range outer, Range inner) {
		return compare(outer.getStart(), inner.getStart()) <= 0 && compare(inner.getEnd(), outer.getEnd()) <= 0;
	}

	private static int compare(org.eclipse.lsp4j.Position a, org.eclipse.lsp4j.Position b) {
		return a.getLine() != b.getLine() ? Integer.compare(a.getLine(), b.getLine()) : Integer.compare(a.getCharacter(), b.getCharacter());
	}
}
