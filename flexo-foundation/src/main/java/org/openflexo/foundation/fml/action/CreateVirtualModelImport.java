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
import java.util.List;
import java.util.Objects;
import java.util.Vector;
import java.util.regex.Pattern;

import org.openflexo.foundation.FlexoEditor;
import org.openflexo.foundation.FlexoObject;
import org.openflexo.foundation.FlexoObject.FlexoObjectImpl;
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
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.resource.FlexoResource;
import org.openflexo.foundation.resource.FlexoResourceCenter;
import org.openflexo.foundation.resource.ResourceLoadingCancelledException;
import org.openflexo.toolbox.JavaUtils;
import org.openflexo.toolbox.StringUtils;

/**
 * Declares, in an {@link FMLCompilationUnit}, the import of a VirtualModel: {@code import VirtualModel Alias from [uri];}, or, when
 * {@link #isAnonymous()}, an anonymous {@code import [uri];} (the alias is then ignored).
 * <p>
 * The imported VirtualModel is given by its {@link CompilationUnitResource}: a top-level VirtualModel as well as a contained one (which
 * has a resource of its own), including one contained in the importing unit. The unit cannot import itself, nor import twice the same
 * VirtualModel, and an alias must be a valid identifier, not a keyword, and not already used by another import or by a namespace of the unit.
 * 
 * @author sylvain
 *
 */
public class CreateVirtualModelImport extends FlexoAction<CreateVirtualModelImport, FMLCompilationUnit, FMLObject>
		implements TechnologySpecificFlexoAction<FMLTechnologyAdapter> {

	private static final List<String> LITERALS = Arrays.asList("true", "false", "null");

	private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

	public static FlexoActionFactory<CreateVirtualModelImport, FMLCompilationUnit, FMLObject> actionType = new FlexoActionFactory<CreateVirtualModelImport, FMLCompilationUnit, FMLObject>(
			"virtual_model_import", FlexoActionFactory.newMenu, FlexoActionFactory.newMenuGroup1, FlexoActionFactory.ADD_ACTION_TYPE) {

		@Override
		public CreateVirtualModelImport makeNewAction(FMLCompilationUnit focusedObject, Vector<FMLObject> globalSelection,
				FlexoEditor editor) {
			return new CreateVirtualModelImport(focusedObject, globalSelection, editor);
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
		FlexoObjectImpl.addActionForClass(CreateVirtualModelImport.actionType, FMLCompilationUnit.class);
	}

	private CompilationUnitResource importedResource;
	private String alias;
	private boolean anonymous = false;
	private ElementImportDeclaration newImportDeclaration;

	private CreateVirtualModelImport(FMLCompilationUnit focusedObject, Vector<FMLObject> globalSelection, FlexoEditor editor) {
		super(actionType, focusedObject, globalSelection, editor);
	}

	@Override
	public Class<? extends FMLTechnologyAdapter> getTechnologyAdapterClass() {
		return FMLTechnologyAdapter.class;
	}

	@Override
	protected void doAction(Object context) throws OpenflexoRuntimeException {
		if (!isValid()) {
			throw new OpenflexoRuntimeException("Invalid VirtualModel import: " + getInvalidityReason());
		}
		boolean anonymous = isAnonymous();
		List<ElementImportDeclaration> existingImports = new ArrayList<>(getFocusedObject().getElementImports());
		ElementImportDeclaration importDeclaration;
		try {
			importDeclaration = getFocusedObject().ensureResourceImport(getImportedResource(), anonymous);
		} catch (FileNotFoundException | ResourceLoadingCancelledException e) {
			throw new OpenflexoRuntimeException("Cannot load " + getImportedResource().getURI(), e);
		}
		if (importDeclaration == null) {
			throw new OpenflexoRuntimeException("Could not import " + getImportedResource().getURI());
		}
		if (existingImports.contains(importDeclaration)) {
			// The unit already imported this VirtualModel under a rule isAlreadyImported() did not see: never rename that import
			throw new OpenflexoRuntimeException("Invalid VirtualModel import: this_virtual_model_is_already_imported");
		}
		newImportDeclaration = importDeclaration;
		if (!anonymous) {
			newImportDeclaration.setAbbrev(getAlias());
		}
	}

	/**
	 * @return the import declaration created by this action, after its execution
	 */
	public ElementImportDeclaration getNewImportDeclaration() {
		return newImportDeclaration;
	}

	public CompilationUnitResource getImportedResource() {
		return importedResource;
	}

	/**
	 * Sets the VirtualModel to import. When the alias was empty or was the default alias of the previous VirtualModel, it becomes the name
	 * of the new one.
	 */
	public void setImportedResource(CompilationUnitResource importedResource) {
		if (this.importedResource != importedResource) {
			CompilationUnitResource oldValue = this.importedResource;
			boolean defaultAlias = StringUtils.isEmpty(alias) || (oldValue != null && alias.equals(oldValue.getName()));
			this.importedResource = importedResource;
			getPropertyChangeSupport().firePropertyChange("importedResource", oldValue, importedResource);
			if (defaultAlias && importedResource != null) {
				setAlias(importedResource.getName());
			}
		}
	}

	/**
	 * @return true when the import is anonymous: it has no alias, and {@link #getAlias()} is ignored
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
	 * @return the alias of the import ({@code import VirtualModel Alias from [uri];}), required unless the import is anonymous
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
	 * @return true when the imported VirtualModel is already imported by the focused unit
	 */
	public boolean isAlreadyImported() {
		if (getImportedResource() == null || getFocusedObject() == null) {
			return false;
		}
		for (ElementImportDeclaration importDeclaration : getFocusedObject().getElementImports()) {
			FlexoObject referenced = importDeclaration.getReferencedObject();
			if (referenced instanceof FMLCompilationUnit) {
				FlexoResource<?> referencedResource = ((FMLCompilationUnit) referenced).getResource();
				if (referencedResource == getImportedResource()
						|| (referencedResource != null && getImportedResource().getURI().equals(referencedResource.getURI()))) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * @return the localization key of the reason why this action cannot be performed, null when it can
	 */
	public String getInvalidityReason() {
		if (getImportedResource() == null) {
			return "please_choose_a_virtual_model_to_import";
		}
		if (getImportedResource() == getFocusedObject().getResource()) {
			return "a_compilation_unit_cannot_import_itself";
		}
		if (isAlreadyImported()) {
			return "this_virtual_model_is_already_imported";
		}
		if (!isAnonymous()) {
			if (StringUtils.isEmpty(getAlias())) {
				return "please_choose_an_alias";
			}
			if (!IDENTIFIER.matcher(getAlias()).matches()) {
				return "the_alias_must_be_a_valid_identifier";
			}
			if (FMLKeywords.isKeyword(getAlias()) || LITERALS.contains(getAlias())) {
				return "the_alias_must_not_be_a_keyword";
			}
			if (getFocusedObject().getElementImport(getAlias()) != null || isNamespaceAbbrev(getAlias())) {
				return "this_alias_is_already_used_by_another_import";
			}
		}
		return null;
	}

	/**
	 * Tell if the alias is, or would be, the abbreviation of a namespace of the unit: a namespace already declared, or the one that
	 * {@link FMLCompilationUnit#ensureResourceImport} declares for the resource center of the imported VirtualModel (same name as
	 * FMLCompilationUnitImpl.findUniqueRCAbbrev computes)
	 */
	private boolean isNamespaceAbbrev(String alias) {
		for (NamespaceDeclaration namespace : getFocusedObject().getNamespaces()) {
			if (alias.equals(namespace.getAbbrev())) {
				return true;
			}
		}
		FlexoResourceCenter<?> rc = getImportedResource().getResourceCenter();
		if (rc != null && rc.getName() != null) {
			String rcName = rc.getName();
			rcName = rcName.substring(rcName.lastIndexOf('/') + 1);
			rcName = rcName.substring(rcName.lastIndexOf('\\') + 1);
			return alias.equalsIgnoreCase(JavaUtils.getJavaName(rcName));
		}
		return false;
	}

	@Override
	public boolean isValid() {
		return getInvalidityReason() == null;
	}

}
