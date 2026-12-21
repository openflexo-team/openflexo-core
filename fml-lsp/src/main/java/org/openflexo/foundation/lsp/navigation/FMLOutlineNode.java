package org.openflexo.foundation.lsp.navigation;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.lsp4j.Range;

/**
 * A node of the outline of an FML unit as the request {@code fml/outline} gives it (CORE-F-35, VSCODE-F-5): an object of the unit with its
 * OpenFlexo nature, which an editor shows with the icon of OpenFlexo. Serialized as JSON by lsp4j: the fields are the protocol.
 */
public class FMLOutlineNode {

	/** The name of the object (a behaviour: its name, {@code create} for an anonymous creation scheme) */
	public String name;
	/**
	 * The OpenFlexo nature of the object: {@code VirtualModel}, {@code FlexoConcept}, {@code FlexoEnum}, {@code FlexoEnumValue},
	 * {@code FlexoEvent}, {@code ModelSlot}, {@code PrimitiveRole.<primitive type>} ({@code PrimitiveRole.String}...),
	 * {@code FlexoConceptInstanceRole}, {@code FMLVariable}, {@code FlexoRole} (a role of a technology), {@code ExpressionProperty},
	 * {@code GetProperty} (with or without a setter), {@code AbstractProperty}, {@code FlexoProperty}, {@code CreationScheme}, {@code ActionScheme},
	 * {@code DeletionScheme}, {@code SynchronizationScheme}, {@code CloningScheme}, {@code NavigationScheme}, {@code EventListener},
	 * {@code FlexoBehaviour}
	 */
	public String nature;
	/** Whether the concept or the behaviour is abstract */
	public boolean abstractDeclaration;
	/** Whether the property or the behaviour overrides one of a parent concept */
	public boolean overridesDeclaration;
	/** The type of a property, the parameters and the return type of a behaviour ({@code (int v) : int}); null otherwise */
	public String detail;
	/** The whole text of the object */
	public Range range;
	/** The name of the object in the text: where a click leads */
	public Range selectionRange;
	public List<FMLOutlineNode> children = new ArrayList<>();
}
