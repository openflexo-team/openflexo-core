/**
 * 
 * Copyright (c) 2019, Openflexo
 * 
 * This file is part of FML-parser, a component of the software infrastructure 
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

package org.openflexo.foundation.fml.parser.fmlnodes;

import java.io.FileNotFoundException;
import java.util.logging.Logger;

import org.openflexo.connie.Bindable;
import org.openflexo.connie.DataBinding;
import org.openflexo.connie.DataBinding.BindingDefinitionType;
import org.openflexo.connie.expr.Constant;
import org.openflexo.connie.type.TypeUtils;
import org.openflexo.foundation.OpenflexoRuntimeException;
import org.openflexo.foundation.FlexoObject;
import org.openflexo.foundation.InnerResourceData;
import org.openflexo.foundation.fml.ElementImportDeclaration;
import org.openflexo.foundation.fml.FMLModelContext.FMLProperty;
import org.openflexo.foundation.fml.FMLObject;
import org.openflexo.foundation.fml.FMLSimplePropertyValue;
import org.openflexo.foundation.fml.parser.ExpressionFactory;
import org.openflexo.foundation.fml.parser.FMLCompilationUnitSemanticsAnalyzer;
import org.openflexo.foundation.fml.parser.node.ASimpleQualifiedArgument;
import org.openflexo.foundation.resource.ResourceData;
import org.openflexo.foundation.resource.ResourceLoadingCancelledException;
import org.openflexo.p2pp.RawSource.RawSourceFragment;
import org.openflexo.pamela.exceptions.InvalidDataException;

/**
 * 
 * <pre>
 *     {simple}         [arg_name]:identifier assign expression
 * </pre>
 * 
 * @author sylvain
 * 
 */
public class FMLSimplePropertyValueNode<M extends FMLObject, T>
		extends AbstractFMLPropertyValueNode<ASimpleQualifiedArgument, FMLSimplePropertyValue<M, T>, M, T> {

	private static final Logger logger = Logger.getLogger(FMLSimplePropertyValueNode.class.getPackage().getName());

	public FMLSimplePropertyValueNode(ASimpleQualifiedArgument astNode, FMLCompilationUnitSemanticsAnalyzer analyzer) {
		super(astNode, analyzer);
	}

	public FMLSimplePropertyValueNode(FMLSimplePropertyValue<M, T> propertyValue, FMLCompilationUnitSemanticsAnalyzer analyzer) {
		super(propertyValue, analyzer);
	}

	@Override
	public FMLSimplePropertyValueNode<M, T> deserialize() {

		String propertyName = getASTNode().getArgName().getText();
		// System.out.println("Node: " + getASTNode());
		// System.out.println("Pour la propriete: " + propertyName);
		// System.out.println("parent: " + getParent());
		// System.out.println("parent model: " + getParent().getModelObject());
		FMLProperty fmlProperty = ((FMLObject) getParent().getModelObject()).getFMLProperty(propertyName, getFactory());
		// System.out.println("fmlProperty: " + fmlProperty);

		if (fmlProperty == null) {
			getModelObject().setUnresolvedPropertyName(propertyName);
			logger.warning("Cannot find FML property " + propertyName + " in " + getParent().getModelObject());
			// if (!getParent().getModelObject().toString().contains("WrappedFMLObject")) {
			// System.out.println("Available properties");
			// for (FMLProperty<?, ?> p : ((FMLObject) getParent().getModelObject()).getFMLProperties(getFactory())) {
			// System.out.println(" > " + p);
			// }
			// }
			return (FMLSimplePropertyValueNode<M, T>) super.deserialize();
		}

		getModelObject().setProperty(fmlProperty);

		// DataBinding<Object> value = makeBinding(getASTNode().getExpression(), modelObject);

		boolean isBindingProperty = DataBinding.class.equals(TypeUtils.getBaseClass(fmlProperty.getType()));

		// A value which is not a binding is a constant, or the name of an import of the compilation unit, resolved below: the binding built
		// here only carries the expression. Its owner is then the compilation unit, whose binding model knows the named imports (the one of
		// the property value is the one of the object it decorates, which does not): it would never be valid, and be reported as such.
		Bindable bindable = modelObject;
		if (!isBindingProperty && getCompilationUnit() != null) {
			bindable = getCompilationUnit();
		}

		DataBinding<Object> value = ExpressionFactory.makeDataBinding(getASTNode().getExpression(), bindable, BindingDefinitionType.GET,
				Object.class, getSemanticsAnalyzer(), this);
		// System.out.println("value=" + value);

		if (isBindingProperty) {
			// logger.info("Set " + fmlProperty.getName() + " = " + value);
			// fmlProperty.set(value, modelObject);
			getModelObject().setValue((T) value);
		}
		else if (value.isConstant()) {
			Object constantValue = ((Constant) value.getExpression()).getValue();

			if (constantValue != null) {
				if (TypeUtils.isTypeAssignableFrom(fmlProperty.getType(), constantValue.getClass())) {
					// logger.info("Set " + fmlProperty.getName() + " = " + constantValue);
					// fmlProperty.set(constantValue, modelObject);
					getModelObject().setValue((T) constantValue);
				}
				else if (constantValue instanceof String) {

					try {
						T deserializedValue = getFactory().getStringEncoder().fromString((Class<T>) fmlProperty.getType(),
								(String) constantValue);
						// System.err.println("Deserialized " + constantValue + " for " + fmlProperty + " -> " + deserializedValue);
						getModelObject().setValue(deserializedValue);
					} catch (InvalidDataException e) {
						logger.warning("Don't know how to convert " + propertyName);
						e.printStackTrace();
						return null;
					}
				}
				else {
					logger.warning("Invalid value for property " + fmlProperty.getLabel() + " expected type: " + fmlProperty.getType()
							+ " value: " + constantValue + " of " + constantValue.getClass());
				}
			}
		}
		else {
			boolean found = false;
			if (getCompilationUnit() != null) {
				for (ElementImportDeclaration elementImportDeclaration : getCompilationUnit().getElementImports()) {
					// System.out.println(
					// "> J'ai deja: " + elementImportDeclaration.getAbbrev() + "=" + elementImportDeclaration.getReferencedObject());
					if (elementImportDeclaration.getAbbrev() != null && elementImportDeclaration.getAbbrev().equals(value.toString())) {
						// System.out.println("Trouve !!!");
						// fmlProperty.set(elementImportDeclaration.getReferencedObject(), modelObject);
						found = true;
						getModelObject().setValue((T) elementImportDeclaration.getReferencedObject());
					}
				}
			}

			if (!found) {
				logger.warning("Unexpected value for property " + fmlProperty.getLabel() + " expected type: " + fmlProperty.getType()
						+ " value: " + value);
			}
		}

		return (FMLSimplePropertyValueNode<M, T>) super.deserialize();
	}

	@Override
	public FMLSimplePropertyValue<M, T> buildModelObjectFromAST(ASimpleQualifiedArgument astNode) {

		return (FMLSimplePropertyValue<M, T>) getFactory().newSimplePropertyValue();
	}

	@Override
	public void definePrettyPrint(boolean hasParsedVersion) {
		super.definePrettyPrint(hasParsedVersion);

		append(dynamicContents(() -> getModelObject().getPropertyName()), getArgNameFragment());
		append(staticContents("="), getAssignFragment());
		append(dynamicContents(() -> encodeFMLProperty(getModelObject().getValue())), getValueFragment());
	}

	// Internaly used to cast to double types
	private <T2 extends InnerResourceData & FlexoObject> T2 castType(T value) {
		return (T2) value;
	}

	private String encodeFMLProperty(T value) {
		if (value == null) {
			return "null";
		}
		if (getCompilationUnit() != null) {
			for (ElementImportDeclaration elementImportDeclaration : getCompilationUnit().getElementImports()) {
				if (elementImportDeclaration.getReferencedObject() == value) {
					return elementImportDeclaration.getAbbrev();
				}
			}

			if (value instanceof ResourceData) {
				// The import is declared because the value is printed: that is not an edition of the unit (CORE-D-45)
				ElementImportDeclaration[] importDeclaration = new ElementImportDeclaration[1];
				getCompilationUnit().runWithoutMarkingModified(() -> {
					try {
						importDeclaration[0] = getCompilationUnit().ensureResourceImport(((ResourceData) value).getResource(), false);
					} catch (FileNotFoundException | ResourceLoadingCancelledException | OpenflexoRuntimeException e) {
						e.printStackTrace();
					}
				});
				if (importDeclaration[0] != null) {
					return importDeclaration[0].getAbbrev();
				}
			}

			// An object of an FML unit cannot be imported by its identifier (CORE-D-103)
			if (value instanceof InnerResourceData && !(value instanceof FMLObject)) {
				ElementImportDeclaration[] importDeclaration = new ElementImportDeclaration[1];
				getCompilationUnit().runWithoutMarkingModified(
						() -> importDeclaration[0] = getCompilationUnit().ensureElementImport(castType(value), false));
				return importDeclaration[0].getAbbrev();
			}

			// Is that type convertable natively into a String ?
			else if (getFactory().getStringEncoder().isConvertable(TypeUtils.getBaseClass(getModelObject().getProperty().getType()))) {
				try {
					String returned = getFactory().getStringEncoder().toString(value);
					if (value instanceof String) {
						returned = "\"" + returned + "\"";
					}
					return returned;

				} catch (InvalidDataException e) {
					// TODO Auto-generated catch block
					e.printStackTrace();
				}
			}

			else {
				logger.warning("While serializing property " + getModelObject().getProperty() + " don't know what to do with " + value);
				return null;
			}
		}

		logger.warning("While serializing property " + getModelObject().getProperty() + " no compilation unit");
		return null;

		/*if (value instanceof FlexoResource && getCompilationUnit() != null) {
			try {
				ElementImportDeclaration importDeclaration = getCompilationUnit().ensureResourceImport((FlexoResource) value);
				return importDeclaration.getAbbrev();
			} catch (FileNotFoundException e) {
				// TODO Auto-generated catch block
				e.printStackTrace();
			} catch (ResourceLoadingCancelledException e) {
				// TODO Auto-generated catch block
				e.printStackTrace();
			} catch (OpenflexoRuntimeException e) {
				// TODO Auto-generated catch block
				e.printStackTrace();
			}
		
		}*/

		/*String returned;
		try {
			returned = getFactory().getStringEncoder().toString(value);
			if (value instanceof String) {
				returned = "\"" + returned + "\"";
			}
		} catch (InvalidDataException e) {
			logger.warning("Don't know what to do with " + value);
			e.printStackTrace();
			return null;
		}
		
		return returned;*/
	}

	private RawSourceFragment getArgNameFragment() {
		if (getASTNode() != null) {
			return getFragment(getASTNode().getArgName());
		}
		return null;
	}

	private RawSourceFragment getValueFragment() {
		if (getASTNode() != null) {
			return getFragment(getASTNode().getExpression());
		}
		return null;
	}

	private RawSourceFragment getAssignFragment() {
		if (getASTNode() != null) {
			return getFragment(getASTNode().getAssign());
		}
		return null;
	}
}
