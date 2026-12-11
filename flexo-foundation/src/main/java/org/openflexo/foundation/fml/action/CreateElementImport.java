/**
 * 
 * Copyright (c) 2026, Openflexo
 * 
 * This file is part of Flexo-foundation, a component of the software infrastructure 
 * developed at Openflexo.
 * 
 * 
 * Openflexo is dual-licensed under the European Union Public License (EUPL, either 
 * version 1.1 of the License, or any later version ), which is available at 
 * https://joinup.ec.europa.eu/software/page/eupl/licence-eupl
 * and the GNU General Public License (GPL, either version 3 of the License, or any 
 * later version), which is available at http://www.gnu.org/licenses/gpl.html .
 * 
 * You can redistribute it and/or modify under the terms of either of these licenses
 * 
 * If you choose to redistribute it and/or modify under the terms of the GNU GPL, you
 * must include the following additional permission.
 *
 *          Additional permission under GNU GPL version 3 section 7
 *
 *          If you modify this Program, or any covered work, by linking or 
 *          combining it with software containing parts covered by the terms 
 *          of EPL 1.0, the licensors of this Program grant you additional permission
 *          to convey the resulting work. * 
 * 
 * This software is distributed in the hope that it will be useful, but WITHOUT ANY 
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A 
 * PARTICULAR PURPOSE. 
 *
 * See http://www.openflexo.org/license.html for details.
 * 
 * 
 * Please contact Openflexo (openflexo-contacts@openflexo.org)
 * or visit www.openflexo.org if you need additional information.
 * 
 */


package org.openflexo.foundation.fml.action;

import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Vector;
import java.util.regex.Pattern;

import org.openflexo.foundation.FlexoEditor;
import org.openflexo.foundation.FlexoObject;
import org.openflexo.foundation.FlexoObject.FlexoObjectImpl;
import org.openflexo.foundation.InnerResourceData;
import org.openflexo.foundation.OpenflexoRuntimeException;
import org.openflexo.foundation.action.FlexoAction;
import org.openflexo.foundation.action.FlexoActionFactory;
import org.openflexo.foundation.action.TechnologySpecificFlexoAction;
import org.openflexo.foundation.fml.ElementImportDeclaration;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.FMLKeywords;
import org.openflexo.foundation.fml.FMLObject;
import org.openflexo.foundation.fml.FMLTechnologyAdapter;
import org.openflexo.foundation.fml.NamespaceDeclaration;
import org.openflexo.foundation.fml.UseModelSlotDeclaration;
import org.openflexo.foundation.resource.FlexoResource;
import org.openflexo.foundation.resource.FlexoResourceCenter;
import org.openflexo.foundation.resource.ResourceData;
import org.openflexo.foundation.resource.ResourceLoadingCancelledException;
import org.openflexo.foundation.technologyadapter.TechnologyAdapter;
import org.openflexo.foundation.technologyadapter.TechnologyAdapterResource;
import org.openflexo.toolbox.JavaUtils;
import org.openflexo.toolbox.StringUtils;

/**
 * Declares, in an {@link FMLCompilationUnit}, the import of an element of a resource of any technology:
 * {@code import ElementAlias from ResourceAlias:"localIdentifier";}, or, when {@link #isAnonymous()}, the same import without alias.
 * <p>
 * The element is an {@link InnerResourceData} of a resource of the chosen {@link TechnologyAdapter} and of the chosen type of resource
 * (one of {@link TechnologyAdapter#getAvailableResourceTypes()}). The action also declares the import of the resource itself, under
 * {@link #getResourceAlias()}, unless the unit already imports it (an existing import is never renamed: an anonymous one only receives
 * the alias, since an element import refers to its resource by that alias). It declares no {@code use}: an import does not need one.
 * <p>
 * The objects of an FML unit are refused: their local identifier is a FlexoID, which the textual FML does not keep (CORE-D-103); a
 * VirtualModel is imported with {@link CreateVirtualModelImport}.
 * Aliases must be valid identifiers, not keywords, distinct from each other and from the aliases already declared by the unit (imports,
 * namespaces, uses).
 *
 * @author sylvain
 *
 */
public class CreateElementImport extends FlexoAction<CreateElementImport, FMLCompilationUnit, FMLObject>
		implements TechnologySpecificFlexoAction<FMLTechnologyAdapter> {

	private static final List<String> LITERALS = Arrays.asList("true", "false", "null");

	private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

	public static FlexoActionFactory<CreateElementImport, FMLCompilationUnit, FMLObject> actionType = new FlexoActionFactory<CreateElementImport, FMLCompilationUnit, FMLObject>(
			"element_import", FlexoActionFactory.newMenu, FlexoActionFactory.newMenuGroup1, FlexoActionFactory.ADD_ACTION_TYPE) {

		@Override
		public CreateElementImport makeNewAction(FMLCompilationUnit focusedObject, Vector<FMLObject> globalSelection, FlexoEditor editor) {
			return new CreateElementImport(focusedObject, globalSelection, editor);
		}

		@Override
		public boolean isVisibleForSelection(FMLCompilationUnit object, Vector<FMLObject> globalSelection) {
			return object != null;
		}

		@Override
		public boolean isEnabledForSelection(FMLCompilationUnit object, Vector<FMLObject> globalSelection) {
			return object != null && object.getFMLModelFactory() != null;
		}

	};

	static {
		FlexoObjectImpl.addActionForClass(CreateElementImport.actionType, FMLCompilationUnit.class);
	}

	private TechnologyAdapter<?> technologyAdapter;
	private Class<? extends TechnologyAdapterResource<?, ?>> resourceType;
	private TechnologyAdapterResource<?, ?> resource;
	private InnerResourceData<?> element;
	private String resourceAlias;
	private String alias;
	private boolean anonymous = false;

	private ElementImportDeclaration newImportDeclaration;

	private CreateElementImport(FMLCompilationUnit focusedObject, Vector<FMLObject> globalSelection, FlexoEditor editor) {
		super(actionType, focusedObject, globalSelection, editor);
	}

	@Override
	public Class<? extends FMLTechnologyAdapter> getTechnologyAdapterClass() {
		return FMLTechnologyAdapter.class;
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	@Override
	protected void doAction(Object context) throws OpenflexoRuntimeException {
		if (!isValid()) {
			throw new OpenflexoRuntimeException("Invalid element import: " + getInvalidityReason());
		}
		FMLCompilationUnit unit = getFocusedObject();

		ResourceData resourceData;
		try {
			resourceData = getResource().getResourceData();
		} catch (FileNotFoundException | ResourceLoadingCancelledException e) {
			throw new OpenflexoRuntimeException("Cannot load " + getResource().getURI(), e);
		}

		ElementImportDeclaration resourceImport = getExistingResourceImport();
		if (resourceImport == null) {
			resourceImport = unit.ensureResourceImport((ResourceData & FlexoObject) resourceData, false);
			if (resourceImport == null) {
				throw new OpenflexoRuntimeException("Could not import " + getResource().getURI());
			}
			resourceImport.setAbbrev(getResourceAlias());
		}
		else if (resourceImport.isAnonymous()) {
			// The element import refers to its resource by the alias of the resource import
			resourceImport.setAbbrev(getResourceAlias());
		}

		List<ElementImportDeclaration> existingImports = new ArrayList<>(unit.getElementImports());
		ElementImportDeclaration importDeclaration = ensureElementImport(unit, getElement(), anonymous);
		if (importDeclaration == null) {
			throw new OpenflexoRuntimeException("Could not import " + getElement());
		}
		if (existingImports.contains(importDeclaration)) {
			// Already imported under a rule isAlreadyImported() did not see: never rename that import
			throw new OpenflexoRuntimeException("Invalid element import: this_element_is_already_imported");
		}
		newImportDeclaration = importDeclaration;
		if (!isAnonymous()) {
			newImportDeclaration.setAbbrev(getAlias());
		}
	}

	/**
	 * Calls {@link FMLCompilationUnit#ensureElementImport} on an element known only as an {@link InnerResourceData} (checked to be a
	 * {@link FlexoObject} by {@link #getInvalidityReason()}). A type variable, since the Eclipse compiler refuses the cast to the
	 * intersection type that javac accepts.
	 */
	@SuppressWarnings("unchecked")
	private static <RD extends ResourceData<RD> & FlexoObject, E extends InnerResourceData<RD> & FlexoObject> ElementImportDeclaration ensureElementImport(
			FMLCompilationUnit unit, Object element, boolean anonymous) {
		return unit.ensureElementImport((E) element, anonymous);
	}

	/**
	 * @return the import declaration of the element created by this action, after its execution
	 */
	public ElementImportDeclaration getNewImportDeclaration() {
		return newImportDeclaration;
	}

	public TechnologyAdapter<?> getTechnologyAdapter() {
		return technologyAdapter;
	}

	/**
	 * Sets the technology of the element. The type of resource and the resource are reset unless they belong to that technology.
	 */
	public void setTechnologyAdapter(TechnologyAdapter<?> technologyAdapter) {
		if (this.technologyAdapter != technologyAdapter) {
			TechnologyAdapter<?> oldValue = this.technologyAdapter;
			this.technologyAdapter = technologyAdapter;
			getPropertyChangeSupport().firePropertyChange("technologyAdapter", oldValue, technologyAdapter);
			if (getResourceType() != null && !getAvailableResourceTypes().contains(getResourceType())) {
				setResourceType(null);
			}
			if (getResource() != null && getResource().getTechnologyAdapter() != technologyAdapter) {
				setResource(null);
			}
		}
	}

	/**
	 * @return the types of resource of the chosen technology (its resource factories), among which {@link #getResourceType()} is chosen
	 */
	public List<Class<? extends TechnologyAdapterResource<?, ?>>> getAvailableResourceTypes() {
		if (getTechnologyAdapter() == null) {
			return Collections.emptyList();
		}
		return getTechnologyAdapter().getAvailableResourceTypes();
	}

	public Class<? extends TechnologyAdapterResource<?, ?>> getResourceType() {
		return resourceType;
	}

	/**
	 * Sets the type of the resource holding the element. The resource is reset unless it is of that type.
	 */
	public void setResourceType(Class<? extends TechnologyAdapterResource<?, ?>> resourceType) {
		if (this.resourceType != resourceType) {
			Class<? extends TechnologyAdapterResource<?, ?>> oldValue = this.resourceType;
			this.resourceType = resourceType;
			getPropertyChangeSupport().firePropertyChange("resourceType", oldValue, resourceType);
			if (getResource() != null && (resourceType == null || !resourceType.isInstance(getResource()))) {
				setResource(null);
			}
		}
	}

	public TechnologyAdapterResource<?, ?> getResource() {
		return resource;
	}

	/**
	 * Sets the resource holding the element. The element is reset unless it belongs to that resource, and the resource alias follows the
	 * resource when it was empty or the default alias of the previous resource.
	 */
	public void setResource(TechnologyAdapterResource<?, ?> resource) {
		if (this.resource != resource) {
			TechnologyAdapterResource<?, ?> oldValue = this.resource;
			boolean defaultAlias = StringUtils.isEmpty(resourceAlias)
					|| (oldValue != null && resourceAlias.equals(getDefaultResourceAlias(oldValue)));
			this.resource = resource;
			getPropertyChangeSupport().firePropertyChange("resource", oldValue, resource);
			if (resource != null && getTechnologyAdapter() != resource.getTechnologyAdapter()) {
				setTechnologyAdapter(resource.getTechnologyAdapter());
			}
			if (resource != null && (getResourceType() == null || !getResourceType().isInstance(resource))) {
				for (Class<? extends TechnologyAdapterResource<?, ?>> type : getAvailableResourceTypes()) {
					if (type.isInstance(resource)) {
						setResourceType(type);
						break;
					}
				}
			}
			if (getElement() != null && !belongsToResource(getElement())) {
				setElement(null);
			}
			ElementImportDeclaration existing = getExistingResourceImport();
			if (existing != null && !existing.isAnonymous()) {
				setResourceAlias(existing.getAbbrev());
			}
			else if (defaultAlias && resource != null) {
				setResourceAlias(getDefaultResourceAlias(resource));
			}
		}
	}

	public InnerResourceData<?> getElement() {
		return element;
	}

	/**
	 * Sets the element to import. When the alias was empty or was the default alias of the previous element, it becomes the default alias
	 * of the new one.
	 */
	public void setElement(InnerResourceData<?> element) {
		if (this.element != element) {
			InnerResourceData<?> oldValue = this.element;
			boolean defaultAlias = StringUtils.isEmpty(alias) || (oldValue != null && alias.equals(getDefaultAlias(oldValue)));
			this.element = element;
			getPropertyChangeSupport().firePropertyChange("element", oldValue, element);
			if (defaultAlias && element != null) {
				setAlias(getDefaultAlias(element));
			}
		}
	}

	/**
	 * @return true when the import of the element is anonymous: it has no alias, and {@link #getAlias()} is ignored
	 */
	public boolean isAnonymous() {
		return anonymous;
	}

	public void setAnonymous(boolean anonymous) {
		if (this.anonymous != anonymous) {
			this.anonymous = anonymous;
			getPropertyChangeSupport().firePropertyChange("anonymous", !anonymous, anonymous);
		}
	}

	/**
	 * @return the alias of the element import, required unless the import is anonymous
	 */
	public String getAlias() {
		return alias;
	}

	public void setAlias(String alias) {
		if (alias != null) {
			alias = alias.trim();
		}
		if (!Objects.equals(this.alias, alias)) {
			String oldValue = this.alias;
			this.alias = alias;
			getPropertyChangeSupport().firePropertyChange("alias", oldValue, alias);
		}
	}

	/**
	 * @return the alias under which the resource is imported. Ignored when the unit already imports the resource under an alias: the
	 *         existing one is kept (see {@link #isResourceAliasEditable()})
	 */
	public String getResourceAlias() {
		return resourceAlias;
	}

	public void setResourceAlias(String resourceAlias) {
		if (resourceAlias != null) {
			resourceAlias = resourceAlias.trim();
		}
		if (!Objects.equals(this.resourceAlias, resourceAlias)) {
			String oldValue = this.resourceAlias;
			this.resourceAlias = resourceAlias;
			getPropertyChangeSupport().firePropertyChange("resourceAlias", oldValue, resourceAlias);
		}
	}

	/**
	 * @return false when the unit already imports the resource under an alias, which this action keeps
	 */
	public boolean isResourceAliasEditable() {
		ElementImportDeclaration existing = getExistingResourceImport();
		return existing == null || existing.isAnonymous();
	}

	/**
	 * @return the import of {@link #getResource()} already declared by the unit, null when there is none
	 */
	public ElementImportDeclaration getExistingResourceImport() {
		if (getResource() == null || getFocusedObject() == null) {
			return null;
		}
		for (ElementImportDeclaration importDeclaration : getFocusedObject().getElementImports()) {
			if (importDeclaration.getObjectReference().isSet()) {
				// The import of an element, not of a resource
				continue;
			}
			FlexoObject referenced = importDeclaration.getReferencedObject();
			if (referenced == getResource()) {
				return importDeclaration;
			}
			if (referenced instanceof ResourceData) {
				FlexoResource<?> referencedResource = ((ResourceData<?>) referenced).getResource();
				if (referencedResource == getResource()
						|| (referencedResource != null && getResource().getURI().equals(referencedResource.getURI()))) {
					return importDeclaration;
				}
			}
		}
		return null;
	}

	/**
	 * @return true when the element is already imported by the focused unit
	 */
	public boolean isAlreadyImported() {
		if (getElement() == null || getFocusedObject() == null) {
			return false;
		}
		for (ElementImportDeclaration importDeclaration : getFocusedObject().getElementImports()) {
			FlexoObject referenced = importDeclaration.getReferencedObject();
			if (referenced == getElement() || (referenced != null && getElement() instanceof FlexoObject
					&& referenced.equalsObject(getElement()))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Tell if the resource finds the element again from the identifier the import will write, as the import does when the unit is read
	 * (ElementImportDeclarationImpl.findObjectInResource: a user identifier before the first '-', the object identifier after it). An
	 * element that is not found again would make an import that never resolves (e.g. an XSD type whose URI is not in the metamodel's).
	 */
	private boolean isFoundAgain(InnerResourceData<?> anElement) {
		String identifier = anElement.getLocalIdentifier();
		String userIdentifier = null;
		String objectIdentifier = identifier;
		if (identifier.contains("-")) {
			userIdentifier = identifier.substring(0, identifier.indexOf('-'));
			objectIdentifier = identifier.substring(identifier.indexOf('-') + 1);
		}
		try {
			return getResource().findObject(objectIdentifier, userIdentifier) == anElement;
		} catch (RuntimeException e) {
			return false;
		}
	}

	private boolean belongsToResource(InnerResourceData<?> anElement) {
		return getResource() != null && getResource().isLoaded() && anElement.getResourceData() == getResource().getLoadedResourceData();
	}

	/**
	 * @return the localization key of the reason why this action cannot be performed, null when it can
	 */
	public String getInvalidityReason() {
		if (getTechnologyAdapter() == null) {
			return "please_choose_a_technology_adapter";
		}
		if (getResourceType() == null) {
			return "please_choose_a_resource_type";
		}
		if (getResource() == null) {
			return "please_choose_a_resource";
		}
		if (getResource().getTechnologyAdapter() != getTechnologyAdapter()) {
			return "the_resource_does_not_belong_to_this_technology";
		}
		if (getResource() == getFocusedObject().getResource()) {
			return "a_compilation_unit_cannot_import_itself";
		}
		if (!getResourceType().isInstance(getResource())) {
			return "the_resource_is_not_of_the_chosen_type";
		}
		if (getElement() == null) {
			return "please_choose_an_element_to_import";
		}
		if (getElement() instanceof FMLObject) {
			return "an_fml_object_cannot_be_imported_this_way";
		}
		if (!(getElement() instanceof FlexoObject) || StringUtils.isEmpty(getElement().getLocalIdentifier())) {
			return "this_element_cannot_be_imported";
		}
		if (!belongsToResource(getElement())) {
			return "the_element_does_not_belong_to_the_resource";
		}
		if (!isFoundAgain(getElement())) {
			return "this_element_cannot_be_found_again_by_its_identifier";
		}
		if (isAlreadyImported()) {
			return "this_element_is_already_imported";
		}
		if (isResourceAliasEditable()) {
			String reason = getAliasInvalidityReason(getResourceAlias(), "resource");
			if (reason != null) {
				return reason;
			}
		}
		if (!isAnonymous()) {
			String reason = getAliasInvalidityReason(getAlias(), "element");
			if (reason != null) {
				return reason;
			}
			if (getAlias().equals(isResourceAliasEditable() ? getResourceAlias() : getExistingResourceImport().getAbbrev())) {
				return "the_element_alias_and_the_resource_alias_must_differ";
			}
		}
		return null;
	}

	/**
	 * @param kind
	 *            "resource" or "element", which picks the keys of the messages
	 */
	private String getAliasInvalidityReason(String anAlias, String kind) {
		if (StringUtils.isEmpty(anAlias)) {
			return "please_choose_an_alias_for_the_" + kind;
		}
		if (!IDENTIFIER.matcher(anAlias).matches()) {
			return "the_alias_of_the_" + kind + "_must_be_a_valid_identifier";
		}
		if (FMLKeywords.isKeyword(anAlias) || LITERALS.contains(anAlias)) {
			return "the_alias_of_the_" + kind + "_must_not_be_a_keyword";
		}
		if (getFocusedObject().getElementImport(anAlias) != null || isNamespaceAbbrev(anAlias) || isUseAbbrev(anAlias)) {
			return "the_alias_of_the_" + kind + "_is_already_used";
		}
		return null;
	}

	/**
	 * Tell if the alias is, or would be, the abbreviation of a namespace of the unit: a namespace already declared, or the one that
	 * {@link FMLCompilationUnit#ensureResourceImport} declares for the resource center of the resource (same name as
	 * FMLCompilationUnitImpl.findUniqueRCAbbrev computes)
	 */
	private boolean isNamespaceAbbrev(String anAlias) {
		for (NamespaceDeclaration namespace : getFocusedObject().getNamespaces()) {
			if (anAlias.equals(namespace.getAbbrev())) {
				return true;
			}
		}
		if (getExistingResourceImport() == null) {
			FlexoResourceCenter<?> rc = getResource().getResourceCenter();
			if (rc != null && rc.getName() != null) {
				String rcName = rc.getName();
				rcName = rcName.substring(rcName.lastIndexOf('/') + 1);
				rcName = rcName.substring(rcName.lastIndexOf('\\') + 1);
				return anAlias.equalsIgnoreCase(JavaUtils.getJavaName(rcName));
			}
		}
		return false;
	}

	private boolean isUseAbbrev(String anAlias) {
		for (UseModelSlotDeclaration use : getFocusedObject().getUseDeclarations()) {
			if (anAlias.equals(use.getAbbrev())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * @return the default alias of the import of a resource: its name without extension, as a Java constant (as
	 *         {@link FMLCompilationUnit#ensureResourceImport} names the import of a resource that is not an FML unit)
	 */
	public static String getDefaultResourceAlias(FlexoResource<?> aResource) {
		String name = aResource.getName();
		if (name == null) {
			return null;
		}
		if (name.contains(".")) {
			name = name.substring(0, name.lastIndexOf('.'));
		}
		name = name.substring(name.lastIndexOf('/') + 1);
		name = name.substring(name.lastIndexOf('\\') + 1);
		return JavaUtils.getConstantJavaName(JavaUtils.getJavaName(name));
	}

	/**
	 * @return the default alias of the import of an element, as {@link FMLCompilationUnit#ensureElementImport} names it
	 */
	public static String getDefaultAlias(InnerResourceData<?> anElement) {
		String name = anElement.defaultAbbrevName();
		if (name == null) {
			return null;
		}
		return JavaUtils.getConstantJavaName(JavaUtils.getJavaName(name));
	}

	@Override
	public boolean isValid() {
		return getInvalidityReason() == null;
	}

}
