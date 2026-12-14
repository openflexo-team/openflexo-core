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

package org.openflexo.foundation.fml.parser;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import org.openflexo.foundation.FlexoObject;
import org.openflexo.foundation.fml.FMLObject;
import org.openflexo.foundation.fml.FMLPrettyPrintDelegate;
import org.openflexo.foundation.fml.FMLPrettyPrintable;
import org.openflexo.foundation.fml.parser.node.Node;
import org.openflexo.p2pp.P2PPNode;
import org.openflexo.p2pp.RawSource.RawSourceFragment;
import org.openflexo.p2pp.RawSource.RawSourcePosition;

/**
 * Maintains consistency between the model (represented by an {@link FMLObject}) and source code represented in FML language
 * 
 * Works
 * 
 * @author sylvain
 * 
 */
public abstract class FMLObjectNode<N extends Node, T extends FMLPrettyPrintable, A extends FMLSemanticsAnalyzer>
		extends ObjectNode<N, T, A> implements FMLPrettyPrintDelegate<T> {

	@SuppressWarnings("unused")
	private static final Logger logger = Logger.getLogger(FMLObjectNode.class.getPackage().getName());

	public FMLObjectNode(N astNode, FMLCompilationUnitSemanticsAnalyzer analyzer) {
		super(astNode, analyzer);

		if (modelObject != null) {
			linkToModelObject();
			modelObject.initializeDeserialization(getFactory());
		}
	}

	public FMLObjectNode(T aFMLObject, FMLCompilationUnitSemanticsAnalyzer analyzer) {
		super(aFMLObject, analyzer);

		linkToModelObject();
		definePrettyPrint(false);
	}

	/**
	 * Make this node the pretty-print delegate of its model object. The delegate is built when the object is printed (a use declaration
	 * added in memory has none until then): linking it is not an edition of the object, which must not be marked modified (CORE-D-45). The
	 * property is persistent, so the object would otherwise be marked by the PAMELA setter itself, whatever the setter does.
	 */
	private void linkToModelObject() {
		if (modelObject instanceof FlexoObject) {
			((FlexoObject) modelObject).runWithoutMarkingModified(() -> modelObject.setPrettyPrintDelegate(this));
		}
		else {
			modelObject.setPrettyPrintDelegate(this);
		}
	}

	@Override
	public FMLCompilationUnitSemanticsAnalyzer getSemanticsAnalyzer() {
		return (FMLCompilationUnitSemanticsAnalyzer) super.getSemanticsAnalyzer();
	}

	@Override
	public void setModelObject(T modelObject) {
		super.setModelObject(modelObject);
		linkToModelObject();
	}

	/**
	 * Lookup the most precised {@link FMLObject} represented by supplied position in actual FML pretty-print of this {@link FMLObjectNode}
	 * 
	 * @param row
	 * @param col
	 * @return
	 */
	public FMLPrettyPrintable getFMLObjectAtLocation(int row, int col) {
		return getFMLObjectAtLocation(row, col, FMLPrettyPrintable.class);
	}

	/**
	 * The fragment of text to highlight in the editor when the object is selected. By default the whole parsed fragment; a node whose
	 * fragment spans several lines (concept, behaviour, ...) overrides it to return a short, significant part (identifier, signature).
	 * Null means nothing to highlight.
	 */
	public RawSourceFragment getHighlightFragment() {
		return getLastParsedFragment();
	}

	/**
	 * Lookup the most precised object of supplied type represented by supplied position in actual FML pretty-print of this
	 * {@link FMLObjectNode}
	 * 
	 * @param <T2>
	 * @param row
	 * @param col
	 * @param objectClass
	 * @return
	 */
	public <T2 extends FMLPrettyPrintable> T2 getFMLObjectAtLocation(int row, int col, Class<T2> objectClass) {
		FMLObjectNode<?, T2, ?> node = getFMLObjectNodeAtLocation(row, col, objectClass);
		if (node != null) {
			return node.getModelObject();
		}
		return null;
	}

	/**
	 * Lookup the most precised object of supplied type represented by supplied position in actual FML pretty-print of this
	 * {@link FMLObjectNode}
	 * 
	 * @param <T2>
	 * @param row
	 * @param col
	 * @param objectClass
	 * @return
	 */
	public <T2 extends FMLPrettyPrintable> FMLObjectNode<?, T2, ?> getFMLObjectNodeAtLocation(int row, int col, Class<T2> objectClass) {
		if (getLastParsedFragment() == null) {
			return null;
		}
		RawSourcePosition position = getRawSource().new RawSourcePosition(row, col);
		FMLObjectNode<?, T2, ?> nodeAtPosition = searchFMLObjectNodeAtPosition(position, objectClass);
		if (nodeAtPosition != null) {
			return nodeAtPosition;
		}
		return null;
	}

	/**
	 * The objects whose text, in the last parsed FML, holds the supplied position: this object first, then each nested one down to the
	 * most precise (what {@link #getFMLObjectAtLocation(int, int)} returns is the last). Empty when the position is outside this object or
	 * when it was not parsed.
	 *
	 * @param row
	 *            row, numbered from 1
	 * @param col
	 *            column, numbered from 0
	 */
	public List<FMLPrettyPrintable> getFMLObjectsAtLocation(int row, int col) {
		List<FMLPrettyPrintable> returned = new ArrayList<>();
		if (getLastParsedFragment() == null) {
			return returned;
		}
		collectFMLObjectsAtPosition(getRawSource().new RawSourcePosition(row, col), returned);
		return returned;
	}

	private void collectFMLObjectsAtPosition(RawSourcePosition position, List<FMLPrettyPrintable> path) {
		if (getLastParsedFragment() == null || !position.isInside(getLastParsedFragment())) {
			return;
		}
		path.add(getModelObject());
		for (P2PPNode<?, ?> p2ppNode : getChildren()) {
			if (p2ppNode instanceof FMLObjectNode) {
				FMLObjectNode<?, ?, ?> child = (FMLObjectNode<?, ?, ?>) p2ppNode;
				int size = path.size();
				child.collectFMLObjectsAtPosition(position, path);
				if (path.size() > size) {
					return;
				}
			}
		}
	}

	/**
	 * Internally used to lookup objects
	 *
	 * @param <T2>
	 * @param position
	 * @param objectClass
	 * @return
	 */
	private <T2 extends FMLPrettyPrintable> FMLObjectNode<?, T2, ?> searchFMLObjectNodeAtPosition(RawSourcePosition position,
			Class<T2> objectClass) {
		if (position.isInside(getLastParsedFragment())) {
			FMLObjectNode<?, T2, ?> returned = null;
			if (objectClass.isAssignableFrom(getModelObject().getClass())) {
				returned = (FMLObjectNode<?, T2, ?>) this;
			}
			for (P2PPNode<?, ?> p2ppNode : getChildren()) {
				if (p2ppNode instanceof FMLObjectNode) {
					FMLObjectNode<?, ?, ?> child = (FMLObjectNode<?, ?, ?>) p2ppNode;
					FMLObjectNode<?, T2, ?> moreSpecialized = child.searchFMLObjectNodeAtPosition(position, objectClass);
					if (moreSpecialized != null) {
						return moreSpecialized;
					}
				}
			}
			return returned;
		}
		return null;

	}

}
