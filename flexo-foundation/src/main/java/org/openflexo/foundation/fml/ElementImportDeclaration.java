/**
 * 
 * Copyright (c) 2014-2015, Openflexo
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

package org.openflexo.foundation.fml;

import java.io.FileNotFoundException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Type;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apache.commons.lang3.StringUtils;
import org.openflexo.connie.BindingFactory;
import org.openflexo.connie.BindingModel;
import org.openflexo.connie.DataBinding;
import org.openflexo.connie.exception.NullReferenceException;
import org.openflexo.connie.exception.TypeMismatchException;
import org.openflexo.connie.type.TypeUtils;
import org.openflexo.foundation.OpenflexoRuntimeException;
import org.openflexo.foundation.FlexoObject;
import org.openflexo.foundation.FlexoServiceManager;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.fml.validation.BindingIsRequiredAndMustBeValid;
import org.openflexo.foundation.fml.validation.BindingMustBeValid;
import org.openflexo.foundation.fml.validation.TypeMustBeResolved;
import org.openflexo.foundation.resource.FlexoResource;
import org.openflexo.foundation.resource.FlexoResourceCenter;
import org.openflexo.foundation.resource.ResourceData;
import org.openflexo.foundation.resource.ResourceLoadingCancelledException;
import org.openflexo.pamela.annotations.CloningStrategy;
import org.openflexo.pamela.annotations.CloningStrategy.StrategyType;
import org.openflexo.pamela.annotations.DefineValidationRule;
import org.openflexo.pamela.annotations.Getter;
import org.openflexo.pamela.annotations.ImplementationClass;
import org.openflexo.pamela.annotations.ModelEntity;
import org.openflexo.pamela.annotations.PropertyIdentifier;
import org.openflexo.pamela.annotations.Setter;
import org.openflexo.pamela.validation.ValidationError;
import org.openflexo.pamela.validation.ValidationIssue;
import org.openflexo.pamela.validation.ValidationRule;

/**
 * The import of an element addressed by URI in a {@link FMLCompilationUnit}: a resource (typically another VirtualModel), or an object in
 * a resource. It is written in FML in one of the following forms:
 * <ul>
 * <li>{@code import ["http://.../AnOtherModel.fml"];}: anonymous import of a resource (see {@link #isAnonymous()})</li>
 * <li>{@code import ["http://.../AResource":"objectId"];}: anonymous import of an object in a resource</li>
 * <li>{@code import Type name from ["http://.../AResource"(:"objectId")];}: named import, whose name ({@link #getAbbrev()}) and declared
 * type ({@link #getDeclaredType()}) can be used in the compilation unit</li>
 * </ul>
 * The URIs are expressions, which may use the namespaces of the compilation unit (e.g. {@code [NS+"AnOtherModel.fml"]}, see
 * {@link NamespaceDeclaration}). The referenced object is retrieved on demand (see {@link #getReferencedObject()}).
 * <p>
 * Importing a VirtualModel is required to use its name as a type, including for a VirtualModel contained in the importing one.
 * <p>
 * An object of an FML unit (a FlexoConcept, a property, a behaviour of another VirtualModel) cannot be imported as an object of its
 * resource: its identifier is its FlexoID, which the textual FML does not keep, so that the import would designate another object once
 * the unit is read again (CORE-D-103). Such an import designates nothing (see {@link #designatesAnObjectOfAnFMLUnit()}) and is reported
 * by validation; import the VirtualModel instead.
 *
 * @author sylvain
 *
 */
@ModelEntity
@ImplementationClass(ElementImportDeclaration.ElementImportDeclarationImpl.class)
public interface ElementImportDeclaration extends FMLPrettyPrintable {

	@PropertyIdentifier(type = FMLCompilationUnit.class)
	public static final String COMPILATION_UNIT_KEY = "compilationUnit";
	@PropertyIdentifier(type = String.class)
	public static final String RESOURCE_REFERENCE_KEY = "resourceReference";
	@PropertyIdentifier(type = String.class)
	public static final String OBJECT_REFERENCE_KEY = "objectReference";
	@PropertyIdentifier(type = String.class)
	public static final String ABBREV_KEY = "abbrev";
	@PropertyIdentifier(type = Type.class)
	public static final String DECLARED_TYPE_KEY = "declaredType";

	@Getter(value = RESOURCE_REFERENCE_KEY)
	public DataBinding<String> getResourceReference();

	@Setter(RESOURCE_REFERENCE_KEY)
	public void setResourceReference(DataBinding<String> resourceReference);

	@Getter(value = OBJECT_REFERENCE_KEY)
	public DataBinding<String> getObjectReference();

	@Setter(OBJECT_REFERENCE_KEY)
	public void setObjectReference(DataBinding<String> objectReference);

	@Getter(value = COMPILATION_UNIT_KEY, inverse = FMLCompilationUnit.ELEMENT_IMPORTS_KEY)
	@CloningStrategy(StrategyType.IGNORE)
	public FMLCompilationUnit getCompilationUnit();

	@Setter(COMPILATION_UNIT_KEY)
	public void setCompilationUnit(FMLCompilationUnit compilationUnit);

	public boolean isAnonymous();

	@Getter(value = ABBREV_KEY)
	public String getAbbrev();

	@Setter(ABBREV_KEY)
	public void setAbbrev(String abbrev);

	@Getter(value = DECLARED_TYPE_KEY, isStringConvertable = true)
	public Type getDeclaredType();

	@Setter(DECLARED_TYPE_KEY)
	public void setDeclaredType(Type type);

	/**
	 * Retrieve and return object referenced by this import
	 * 
	 * @return
	 */
	public FlexoObject getReferencedObject();

	/**
	 * Programmatically set referenced object
	 * 
	 * @param referencedObject
	 */
	public void setReferencedObject(FlexoObject referencedObject);

	/**
	 * Clear referenced object
	 */
	public void clearReferencedObject();

	public boolean isReferencedObjectLoaded();

	/**
	 * Tell if this import designates an object inside an FML unit ({@code import Type name from [Unit:"id"];} where {@code Unit} is a
	 * {@link CompilationUnitResource}). Such an import is not supported (CORE-D-103): it designates nothing.
	 * 
	 * @return true when the object reference is set and the resource reference designates an FML unit
	 */
	public boolean designatesAnObjectOfAnFMLUnit();

	public Type getAnalyzedType();

	public static abstract class ElementImportDeclarationImpl extends FMLObjectImpl implements ElementImportDeclaration {

		private static final Logger logger = Logger.getLogger(ElementImportDeclarationImpl.class.getPackage().getName());

		private DataBinding<String> resourceReference;
		private DataBinding<String> objectReference;
		private FlexoObject referencedObject;

		@Override
		public boolean isAnonymous() {
			return getAbbrev() == null || StringUtils.isEmpty(getAbbrev());
		}

		@Override
		public FMLCompilationUnit getResourceData() {
			return getCompilationUnit();
		}

		@Override
		public String toString() {
			return "ElementImportDeclaration(" + getResourceReference() + (getObjectReference() != null ? ":" + getObjectReference() : "")
					+ ")";
		}

		@Override
		public String getStringRepresentation() {
			if (org.openflexo.toolbox.StringUtils.isNotEmpty(getAbbrev())) {
				return FMLKeywords.Import.getKeyword() + " " + getAbbrev();
			}
			else {
				if (getReferencedObject() instanceof FlexoResource) {
					return FMLKeywords.Import.getKeyword() + " " + ((FlexoResource) getReferencedObject()).getName();
				}
				else if (getReferencedObject() instanceof ResourceData) {
					return FMLKeywords.Import.getKeyword() + " " + ((ResourceData) getReferencedObject()).getResource().getName();
				}
				else {
					return FMLKeywords.Import.getKeyword() + " " + getReferencedObject();
				}
			}
		}

		@Override
		public BindingModel getBindingModel() {
			if (getCompilationUnit() != null) {
				return getCompilationUnit().getBindingModel();
			}
			return null;
		}

		@Override
		public BindingFactory getBindingFactory() {
			if (getCompilationUnit() != null) {
				return getCompilationUnit().getBindingFactory();
			}
			return null;
		}

		@Override
		public DataBinding<String> getResourceReference() {
			if (resourceReference == null) {
				resourceReference = new DataBinding<String>(this, String.class, DataBinding.BindingDefinitionType.GET);
				resourceReference.setBindingName("resourceReference");
				resourceReference.setMandatory(true);

			}
			return resourceReference;
		}

		@Override
		public void setResourceReference(DataBinding<String> resourceReference) {
			if (resourceReference != null) {
				this.resourceReference = resourceReference;
				this.resourceReference.setOwner(this);
				this.resourceReference.setBindingName("resourceReference");
				this.resourceReference.setMandatory(true);
			}
			referencedObject = null;
			notifiedBindingChanged(resourceReference);
		}

		@Override
		public DataBinding<String> getObjectReference() {
			if (objectReference == null) {
				objectReference = new DataBinding<String>(this, String.class, DataBinding.BindingDefinitionType.GET);
				objectReference.setBindingName("objectReference");
				objectReference.setMandatory(true);

			}
			return objectReference;
		}

		@Override
		public void setObjectReference(DataBinding<String> objectReference) {
			if (objectReference != null) {
				this.objectReference = objectReference;
				this.objectReference.setOwner(this);
				this.objectReference.setBindingName("objectReference");
				this.objectReference.setMandatory(true);
			}
			referencedObject = null;
			notifiedBindingChanged(objectReference);
		}

		@Override
		public boolean isReferencedObjectLoaded() {
			return referencedObject != null;
		}

		@Override
		public FlexoObject getReferencedObject() {
			if (referencedObject == null) {
				try {
					referencedObject = buildReferencedObject();
				} catch (TypeMismatchException e) {
					e.printStackTrace();
				} catch (NullReferenceException e) {
					e.printStackTrace();
				} catch (InvocationTargetException e) {
					e.printStackTrace();
				} catch (FileNotFoundException e) {
					e.printStackTrace();
				} catch (ResourceLoadingCancelledException e) {
					e.printStackTrace();
				} catch (OpenflexoRuntimeException e) {
					e.printStackTrace();
				} catch (ReflectiveOperationException e) {
					e.printStackTrace();
				}
			}
			return referencedObject;
		}

		@Override
		public void setReferencedObject(FlexoObject referencedObject) {
			this.referencedObject = referencedObject;
		}

		private boolean isBuildingReferencedObject = false;

		private FlexoObject buildReferencedObject() throws TypeMismatchException, NullReferenceException, FileNotFoundException,
				ResourceLoadingCancelledException, OpenflexoRuntimeException, ReflectiveOperationException {

			if (isBuildingReferencedObject) {
				return null;
			}

			isBuildingReferencedObject = true;

			try {

				if (getResourceData() != null && getResourceData().getServiceManager() != null) {

					FlexoServiceManager serviceManager = getResourceData().getServiceManager();

					String resourceURI = null;
					if (getResourceReference().isSet() && getResourceReference().isValid()) {
						resourceURI = getResourceReference().getBindingValue(getReflectedBindingEvaluationContext());
					}
					String objectReference = null;
					if (getObjectReference().isSet() && getObjectReference().isValid()) {
						objectReference = getObjectReference().getBindingValue(getReflectedBindingEvaluationContext());
					}

					// System.out.println("On cherche le referenced object pour " + this);
					// System.out.println("ResourceReference: " + getResourceReference());
					// System.out.println("resourceURI=" + resourceURI);

					/*if (getResourceReference().isSet() && getResourceReference().isValid()) {
						System.out.println("----> On cherche l'uri pour " + getResourceReference());
						for (ElementImportDeclaration imp : getDeclaringCompilationUnit().getElementImports()) {
							System.out.println("imp: " + imp);
						}
						resourceURI = getResourceReference().getBindingValue(getReflectedBindingEvaluationContext());
						System.out.println("resourceURI=" + resourceURI);
					}
					else {
						System.out.println("----> not valid: " + getResourceReference());
						System.out.println("reason: " + getResourceReference().invalidBindingReason());
					}*/

					// System.out.println("resourceURI=" + resourceURI);
					// System.out.println("getObjectReference()=" + getObjectReference());
					// System.out.println("Et objectReference=" + objectReference);
					// System.out.println("reason: " + getObjectReference().invalidBindingReason());

					if (resourceURI == null) {
						// logger.warning("Cannot find object with null URI ");
						return null;
					}

					// Is that a ResourceCenter ?
					FlexoResourceCenter<?> rc = serviceManager.getResourceCenterService().getFlexoResourceCenter(resourceURI);
					if (rc != null) {
						return rc;
					}

					// Is that a Resource ?
					FlexoResource<?> resource = serviceManager.getResourceManager().getResource(resourceURI);
					// The identifier of an object of an FML unit is not kept by the textual FML (CORE-D-103): no need to load the unit
					if (resource instanceof CompilationUnitResource && objectReference != null) {
						return null;
					}

					if (resource != null) {

						// System.out.println("resource=" + resource);
						// System.out.println("resource.getLoadedResourceData()=" + resource.getLoadedResourceData());

						ResourceData<?> resourceData = null;

						// We should have already loaded this resource in the case of normal loading
						// But it may happens during computation of dependencies (when resolution is performed by the
						// VirtualModelInfoExplorer) that the resource is not loaded.
						// In this case, force the loading
						if (resource.isLoaded()) {
							resourceData = resource.getLoadedResourceData();
						}
						else if (resource.isLoading()) {
							// Resources importing each other: this one is being loaded higher in the stack, which will complete it
							// (two-passes loading). Forcing it again would only hit the guard of getResourceData() and log a warning.
							resourceData = resource.getLoadedResourceData();
						}
						else {
							logger.info("Resource not loaded : " + resource.getURI() + ". Force loading");
							resourceData = resource.getResourceData();
						}

						if (objectReference == null) {
							return (FlexoObject) resourceData;
						}

						// Find the right object in resource
						else {
							return findObjectInResource(resource, objectReference);
						}
					}

					logger.warning("Cannot find object with URI " + resourceURI);
					return null;
				}
			} finally {
				isBuildingReferencedObject = false;
			}

			// logger.warning("Cannot access FlexoServiceManager, resourceData=" + getResourceData());

			/*if (getResourceData() instanceof FMLCompilationUnit) {
				FMLCompilationUnitImpl cu = (FMLCompilationUnitImpl) getResourceData();
				System.out.println("vmlib=" + cu.getVirtualModelLibrary());
				System.out.println("dfact=" + cu.getDeserializationFactory());
				System.out.println("sm=" + cu.getServiceManager());
			}
			
			Thread.dumpStack();
			System.exit(-1);*/
			return null;

		}

		@Override
		public boolean designatesAnObjectOfAnFMLUnit() {
			if (!getObjectReference().isSet() || !getObjectReference().isValid() || getResourceData() == null || getResourceData().getServiceManager() == null) {
				return false;
			}
			try {
				if (getResourceReference().isSet() && getResourceReference().isValid()) {
					String resourceURI = getResourceReference().getBindingValue(getReflectedBindingEvaluationContext());
					return resourceURI != null && getResourceData().getServiceManager().getResourceManager()
							.getResource(resourceURI) instanceof CompilationUnitResource;
				}
			} catch (TypeMismatchException | NullReferenceException | ReflectiveOperationException e) {
				return false;
			}
			return false;
		}

		private FlexoObject findObjectInResource(FlexoResource<?> resource, String identifier) {

			String userIdentifier = null;
			String objectIdentifier;

			if (identifier.contains("-")) {
				userIdentifier = identifier.substring(0, identifier.indexOf("-"));
				objectIdentifier = identifier.substring(identifier.indexOf("-") + 1);
			}
			else {
				objectIdentifier = identifier;
			}
			try {
				// Ensure the resource is loaded
				resource.getResourceData();
				// System.out.println("On retourne " + resource.findObject(objectIdentifier, userIdentifier));
				return (FlexoObject) resource.findObject(objectIdentifier, userIdentifier);
			} catch (RuntimeException | FileNotFoundException | ResourceLoadingCancelledException | OpenflexoRuntimeException e) {
				logger.log(Level.SEVERE, "Error while finding object in resource '" + resource.getURI() + "'", e);
			}
			logger.warning("Cannot find object " + userIdentifier + "_" + objectIdentifier + " in resource " + resource);
			return null;
		}

		/**
		 * Clear referenced object
		 */
		@Override
		public void clearReferencedObject() {
			referencedObject = null;
		}

		@Override
		public void revalidateBindings() {
			super.revalidateBindings();
			getObjectReference().rebuild();
			getResourceReference().rebuild();
		}

		@Override
		public Type getAnalyzedType() {
			if (getReferencedObject() != null) {
				if (getReferencedObject() instanceof FMLCompilationUnit) {
					return VirtualModel.class;
				}
				return getReferencedObject().getImplementedInterface();
			}
			return Object.class;
		}

		@Override
		public void handleRequiredImports(FMLCompilationUnit compilationUnit) {
			super.handleRequiredImports(compilationUnit);
			if (compilationUnit != null && !isAnonymous()) {
				if (getDeclaredType() != null) {
					compilationUnit.ensureJavaImportForType(getDeclaredType());
				}
				if (getAnalyzedType() != null) {
					compilationUnit.ensureJavaImportForType(getAnalyzedType());
				}
			}
		}

		/*@Override
		public void setDeclaredType(Type type) {
			System.out.println("Mon declared type: " + type + " of " + type.getClass());
			System.exit(-1);
			performSuperSetter(DECLARED_TYPE_KEY, type);
		}*/

	}

	@DefineValidationRule
	public static class ResourceReferenceBindingIsRequiredAndMustBeValid extends BindingIsRequiredAndMustBeValid<ElementImportDeclaration> {
		public ResourceReferenceBindingIsRequiredAndMustBeValid() {
			super("'resource_reference'_binding_is_not_valid", ElementImportDeclaration.class);
		}

		@Override
		public DataBinding<String> getBinding(ElementImportDeclaration object) {
			return object.getResourceReference();
		}
	}

	@DefineValidationRule
	public static class ObjectReferenceBindingMustBeValid extends BindingMustBeValid<ElementImportDeclaration> {
		public ObjectReferenceBindingMustBeValid() {
			super("'object_reference'_binding_is_not_valid", ElementImportDeclaration.class);
		}

		@Override
		public DataBinding<String> getBinding(ElementImportDeclaration object) {
			return object.getObjectReference();
		}
	}

	@DefineValidationRule
	public static class ImportDeclarationMustAddressValidReferencedObject
			extends ValidationRule<ImportDeclarationMustAddressValidReferencedObject, ElementImportDeclaration> {
		public ImportDeclarationMustAddressValidReferencedObject() {
			super(ElementImportDeclaration.class, "import_declaration_must_reference_a_valid_object");
		}

		@Override
		public ValidationIssue<ImportDeclarationMustAddressValidReferencedObject, ElementImportDeclaration> applyValidation(
				ElementImportDeclaration importDeclaration) {
			// Reported by FMLUnitObjectCannotBeImported
			if (importDeclaration.getReferencedObject() == null && !importDeclaration.designatesAnObjectOfAnFMLUnit()) {
				return new ValidationError<>(this, importDeclaration, "import_declaration_must_reference_a_valid_object");
			}
			return null;
		}

	}

	/**
	 * An object of an FML unit cannot be imported as an object of its resource (CORE-D-103): import its VirtualModel instead.
	 */
	@DefineValidationRule
	public static class FMLUnitObjectCannotBeImported extends ValidationRule<FMLUnitObjectCannotBeImported, ElementImportDeclaration> {
		public FMLUnitObjectCannotBeImported() {
			super(ElementImportDeclaration.class, "an_object_of_an_fml_unit_cannot_be_imported_by_its_identifier");
		}

		@Override
		public ValidationIssue<FMLUnitObjectCannotBeImported, ElementImportDeclaration> applyValidation(
				ElementImportDeclaration importDeclaration) {
			if (importDeclaration.designatesAnObjectOfAnFMLUnit()) {
				return new ValidationError<>(this, importDeclaration, "an_object_of_an_fml_unit_cannot_be_imported_by_its_identifier");
			}
			return null;
		}

	}

	@DefineValidationRule
	public static class DeclaredTypeMustBeResolved extends TypeMustBeResolved<ElementImportDeclaration> {
		public DeclaredTypeMustBeResolved() {
			super("declared_type_must_be_resolved", ElementImportDeclaration.class);
		}

		@Override
		public Type getType(ElementImportDeclaration object) {
			return object.getDeclaredType();
		}

	}

	@DefineValidationRule
	public static class DeclaredTypeShouldBeCompatibleWithAnalyzedType
			extends ValidationRule<DeclaredTypeShouldBeCompatibleWithAnalyzedType, ElementImportDeclaration> {

		public DeclaredTypeShouldBeCompatibleWithAnalyzedType() {
			super(ElementImportDeclaration.class, "declared_types_and_analyzed_types_must_be_compatible");
		}

		@Override
		public ValidationIssue<DeclaredTypeShouldBeCompatibleWithAnalyzedType, ElementImportDeclaration> applyValidation(
				ElementImportDeclaration declaration) {

			Type expected = declaration.getDeclaredType();
			Type analyzed = declaration.getAnalyzedType();

			if (expected != null && !TypeUtils.isTypeAssignableFrom(expected, analyzed, true)) {
				return new NotCompatibleTypesIssue(this, declaration, expected, analyzed);
			}

			return null;
		}

		public static class NotCompatibleTypesIssue
				extends ValidationError<DeclaredTypeShouldBeCompatibleWithAnalyzedType, ElementImportDeclaration> {

			private Type expectedType;
			private Type analyzedType;

			public NotCompatibleTypesIssue(DeclaredTypeShouldBeCompatibleWithAnalyzedType rule, ElementImportDeclaration anObject,
					Type expected, Type analyzed) {
				super(rule, anObject, "types_are_not_compatible_in_declaration_:_($expectedType)_is_not_assignable_from_($analyzedType)");
				this.analyzedType = analyzed;
				this.expectedType = expected;
				System.out.println("analyzedType=" + analyzedType + " of " + analyzedType.getClass());
				System.out.println("expectedType=" + expectedType + " of " + expectedType.getClass());
			}

			public String getExpectedType() {
				return TypeUtils.simpleRepresentation(expectedType);
			}

			public String getAnalyzedType() {
				return TypeUtils.simpleRepresentation(analyzedType);
			}

		}

	}

}
