package org.openflexo.foundation.lsp.navigation;

import java.util.Collections;
import java.util.List;

import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.MarkupKind;
import org.eclipse.lsp4j.Range;
import org.openflexo.connie.type.TypeUtils;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.FMLObject;
import org.openflexo.foundation.fml.FMLPrettyPrintable;
import org.openflexo.foundation.fml.FlexoBehaviour;
import org.openflexo.foundation.fml.FlexoBehaviourArgument;
import org.openflexo.foundation.fml.FlexoConcept;
import org.openflexo.foundation.fml.FlexoConceptObject;
import org.openflexo.foundation.fml.FlexoEnum;
import org.openflexo.foundation.fml.FlexoEnumValue;
import org.openflexo.foundation.fml.FlexoEvent;
import org.openflexo.foundation.fml.FlexoProperty;
import org.openflexo.foundation.fml.VirtualModel;
import org.openflexo.foundation.fml.parser.FMLObjectNode;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.lsp.workspace.FMLDocumentQuery;
import org.openflexo.foundation.lsp.workspace.TextPositions;
import org.openflexo.p2pp.RawSource.RawSourceFragment;

/**
 * Go to definition and hover in an FML unit (CORE-F-35, phase 3), on what {@link FMLReferences} finds under the cursor.
 */
public class FMLNavigation {

	/**
	 * @return the place where the object under the cursor is declared: the name of a concept, property, behaviour... in the file of its
	 *         unit; empty when there is none, or when that unit has no file (a resource center in a jar)
	 */
	public static List<Location> definition(FMLDocumentQuery query, int line, int character) {
		FMLObject target = FMLReferences.resolve(FMLReferences.context(query, line, character));
		Location location = target != null ? locationOf(query, target) : null;
		return location != null ? Collections.singletonList(location) : Collections.emptyList();
	}

	/**
	 * @return the description of what the word under the cursor refers to, or else of the object declared there: its kind, name, type and
	 *         container, then its documentation comment; null when there is none (a keyword, a literal...)
	 */
	public static Hover hover(FMLDocumentQuery query, int line, int character) {
		FMLReferences.Context context = FMLReferences.context(query, line, character);
		FMLObject target = FMLReferences.resolve(context);
		if (target == null) {
			return null;
		}
		String text = describe(target, documentationOf(query, target));
		return text != null ? new Hover(new MarkupContent(MarkupKind.MARKDOWN, text)) : null;
	}

	static Location locationOf(FMLDocumentQuery query, FMLObject target) {
		if (!(target instanceof FMLPrettyPrintable) || !(((FMLPrettyPrintable) target).getPrettyPrintDelegate() instanceof FMLObjectNode)) {
			return null;
		}
		FMLCompilationUnit unit = target.getDeclaringCompilationUnit();
		CompilationUnitResource resource = unit != null && unit.getResource() instanceof CompilationUnitResource ? (CompilationUnitResource) unit.getResource() : null;
		String uri = resource != null ? query.uriOf(resource) : null;
		String text = resource != null ? query.textOf(resource) : null;
		if (uri == null || text == null) {
			return null;
		}
		FMLObjectNode<?, ?, ?> node = (FMLObjectNode<?, ?, ?>) ((FMLPrettyPrintable) target).getPrettyPrintDelegate();
		RawSourceFragment fragment = node.getHighlightFragment() != null ? node.getHighlightFragment() : node.getLastParsedFragment();
		if (fragment == null) {
			return null;
		}
		Range range = new TextPositions(text).range(fragment);
		return new Location(uri, range);
	}

	/**
	 * The documentation comment ({@code /** ... *}{@code /}) just before the declaration of an object, in the text of its unit (the parser
	 * keeps no comment: it is read from the text), with its stars and margins removed; null when there is none
	 */
	static String documentationOf(FMLDocumentQuery query, FMLObject target) {
		if (!(target instanceof FMLPrettyPrintable) || !(((FMLPrettyPrintable) target).getPrettyPrintDelegate() instanceof FMLObjectNode)) {
			return null;
		}
		FMLCompilationUnit unit = target.getDeclaringCompilationUnit();
		CompilationUnitResource resource = unit != null && unit.getResource() instanceof CompilationUnitResource
				? (CompilationUnitResource) unit.getResource()
				: null;
		String text = resource != null ? query.textOf(resource) : null;
		// The line of the name of the declaration: its annotations, and a comment between them and the declaration, come before it
		FMLObjectNode<?, ?, ?> node = (FMLObjectNode<?, ?, ?>) ((FMLPrettyPrintable) target).getPrettyPrintDelegate();
		RawSourceFragment fragment = node.getHighlightFragment() != null ? node.getHighlightFragment() : node.getLastParsedFragment();
		if (text == null || fragment == null) {
			return null;
		}
		int lineStart = FMLReferences.offsetOf(text, fragment.getStartPosition().getLine() - 1, 0);
		return lineStart < 0 ? null : DocumentationComments.before(text, lineStart);
	}

	static String describe(FMLObject object, String documentation) {
		String kind;
		String type = null;
		if (object instanceof VirtualModel) {
			kind = "model";
		}
		else if (object instanceof FlexoEnum) {
			kind = "enum";
		}
		else if (object instanceof FlexoEnumValue) {
			kind = "enum value";
		}
		else if (object instanceof FlexoEvent) {
			kind = "event";
		}
		else if (object instanceof FlexoConcept) {
			kind = "concept";
		}
		else if (object instanceof FlexoProperty) {
			kind = "property";
			type = ((FlexoProperty<?>) object).getType() != null ? TypeUtils.simpleRepresentation(((FlexoProperty<?>) object).getType()) : null;
		}
		else if (object instanceof FlexoBehaviour) {
			kind = "behaviour";
			type = ((FlexoBehaviour) object).getReturnType() != null ? TypeUtils.simpleRepresentation(((FlexoBehaviour) object).getReturnType())
					: null;
		}
		else if (object instanceof FlexoBehaviourArgument) {
			kind = "parameter";
			type = ((FlexoBehaviourArgument) object).getType() != null
					? TypeUtils.simpleRepresentation(((FlexoBehaviourArgument) object).getType())
					: null;
		}
		else {
			kind = null;
		}
		String name = object instanceof FlexoBehaviour ? ((FlexoBehaviour) object).getSignature() : object.getName();
		if (name == null) {
			return null;
		}
		StringBuilder sb = new StringBuilder();
		if (kind != null) {
			sb.append("**").append(kind).append("** ");
		}
		sb.append('`').append(name).append('`');
		if (type != null) {
			sb.append(" : `").append(type).append('`');
		}
		// Where it is declared: its concept, and its unit when that is another name (the unit of a VirtualModel is its own)
		String container = containerOf(object);
		String unit = object instanceof VirtualModel ? null : unitOf(object);
		if (container != null && unit != null && !container.equals(unit)) {
			sb.append(" — in `").append(container).append("`, unit `").append(unit).append('`');
		}
		else if (container != null || unit != null) {
			sb.append(" — in `").append(container != null ? container : unit).append('`');
		}
		if (documentation != null) {
			sb.append("\n\n").append(documentation);
		}
		String description = object.getDescription();
		if (description != null && !description.trim().isEmpty() && !description.trim().equals(documentation)) {
			sb.append("\n\n").append(description.trim());
		}
		return sb.toString();
	}

	/** The name of the unit declaring an object: the name of its VirtualModel, else of its resource */
	private static String unitOf(FMLObject object) {
		FMLCompilationUnit unit = object.getDeclaringCompilationUnit();
		if (unit == null) {
			return null;
		}
		if (unit.getVirtualModel() != null && unit.getVirtualModel().getName() != null) {
			return unit.getVirtualModel().getName();
		}
		return unit.getResource() != null ? unit.getResource().getName() : null;
	}

	/** The concept, or else the unit, an object belongs to */
	private static String containerOf(FMLObject object) {
		if (object instanceof FlexoConcept) {
			FlexoConcept concept = (FlexoConcept) object;
			if (concept.getContainerFlexoConcept() != null) {
				return concept.getContainerFlexoConcept().getName();
			}
			if (!(concept instanceof VirtualModel) && concept.getOwner() != null) {
				return concept.getOwner().getName();
			}
			return null;
		}
		if (object instanceof FlexoConceptObject && ((FlexoConceptObject) object).getFlexoConcept() != null) {
			return ((FlexoConceptObject) object).getFlexoConcept().getName();
		}
		return null;
	}
}
