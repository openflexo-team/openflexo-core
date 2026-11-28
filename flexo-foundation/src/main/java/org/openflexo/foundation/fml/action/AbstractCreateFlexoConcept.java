/**
 * 
 * Copyright (c) 2014, Openflexo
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

import java.util.ArrayList;
import java.util.List;
import java.util.Vector;
import java.util.logging.Logger;

import org.openflexo.connie.DataBinding;
import org.openflexo.foundation.FlexoEditor;
import org.openflexo.foundation.FlexoObject;
import org.openflexo.foundation.action.FlexoAction;
import org.openflexo.foundation.action.FlexoActionFactory;
import org.openflexo.foundation.action.LongRunningAction;
import org.openflexo.foundation.fml.CloningScheme;
import org.openflexo.foundation.fml.CreationScheme;
import org.openflexo.foundation.fml.FMLObject;
import org.openflexo.foundation.fml.FlexoBehaviourArgument.FlexoBehaviourArgumentImpl;
import org.openflexo.foundation.fml.FlexoConcept;
import org.openflexo.foundation.fml.FlexoConceptObject;
import org.openflexo.foundation.fml.InconsistentFlexoConceptHierarchyException;
import org.openflexo.foundation.fml.SynchronizationScheme;
import org.openflexo.foundation.fml.Visibility;
import org.openflexo.foundation.fml.action.CreateFlexoBehaviour.BehaviourParameterEntry;
import org.openflexo.foundation.fml.editionaction.AssignationAction;
import org.openflexo.foundation.fml.editionaction.ExpressionAction;
import org.openflexo.foundation.task.Progress;
import org.openflexo.toolbox.PropertyChangedSupportDefaultImplementation;

/**
 * Abstract action creating a {@link FlexoConcept} or any of its subclass
 * 
 * @author sylvain
 * 
 */
public abstract class AbstractCreateFlexoConcept<A extends FlexoAction<A, T1, T2>, T1 extends FlexoObject, T2 extends FMLObject>
		extends FlexoAction<A, T1, T2> implements LongRunningAction {

	@SuppressWarnings("unused")
	private static final Logger logger = Logger.getLogger(AbstractCreateFlexoConcept.class.getPackage().getName());

	private boolean isAbstract = false;
	private Visibility visibility = Visibility.Public;

	private final List<ParentFlexoConceptEntry> parentFlexoConceptEntries;

	private final List<PropertyEntry<?>> propertiesEntries;
	private List<PropertyEntry<?>> propertiesUsedForCreationScheme;

	public static final String PARENT_FLEXO_CONCEPT_ENTRIES = "parentFlexoConceptEntries";
	public static final String PROPERTIES_ENTRIES = "propertiesEntries";

	protected AbstractCreateFlexoConcept(FlexoActionFactory<A, T1, T2> actionType, T1 focusedObject, Vector<T2> globalSelection,
			FlexoEditor editor) {
		super(actionType, focusedObject, globalSelection, editor);
		parentFlexoConceptEntries = new ArrayList<>();
		propertiesEntries = new ArrayList<>();
	}

	public abstract FlexoConcept getNewFlexoConcept();

	public boolean getIsAbstract() {
		return isAbstract;
	}

	public void setIsAbstract(boolean isAbstract) {
		boolean wasValid = isValid();
		this.isAbstract = isAbstract;
		getPropertyChangeSupport().firePropertyChange("isAbstract", null, isAbstract);
		getPropertyChangeSupport().firePropertyChange("isValid", wasValid, isValid());
	}

	public Visibility getVisibility() {
		return visibility;
	}

	public void setVisibility(Visibility visibility) {
		boolean wasValid = isValid();
		this.visibility = visibility;
		getPropertyChangeSupport().firePropertyChange("visibility", null, visibility);
		getPropertyChangeSupport().firePropertyChange("isValid", wasValid, isValid());
	}

	public List<ParentFlexoConceptEntry> getParentFlexoConceptEntries() {
		return parentFlexoConceptEntries;
	}

	public ParentFlexoConceptEntry newParentFlexoConceptEntry() {
		ParentFlexoConceptEntry returned = new ParentFlexoConceptEntry();
		parentFlexoConceptEntries.add(returned);
		getPropertyChangeSupport().firePropertyChange(PARENT_FLEXO_CONCEPT_ENTRIES, null, returned);
		return returned;
	}

	public void deleteParentFlexoConceptEntry(ParentFlexoConceptEntry parentFlexoConceptEntryToDelete) {
		parentFlexoConceptEntries.remove(parentFlexoConceptEntryToDelete);
		parentFlexoConceptEntryToDelete.delete();
		getPropertyChangeSupport().firePropertyChange(PARENT_FLEXO_CONCEPT_ENTRIES, parentFlexoConceptEntryToDelete, null);
	}

	public ParentFlexoConceptEntry addToParentConcepts(FlexoConcept parentFlexoConcept) {
		ParentFlexoConceptEntry newParentFlexoConceptEntry = new ParentFlexoConceptEntry(parentFlexoConcept);
		parentFlexoConceptEntries.add(newParentFlexoConceptEntry);
		getPropertyChangeSupport().firePropertyChange(PARENT_FLEXO_CONCEPT_ENTRIES, null, newParentFlexoConceptEntry);
		return newParentFlexoConceptEntry;
	}

	protected void performSetParentConcepts() throws InconsistentFlexoConceptHierarchyException {
		for (ParentFlexoConceptEntry entry : getParentFlexoConceptEntries()) {
			getNewFlexoConcept().addToParentFlexoConcepts(entry.getParentConcept());
		}
	}

	public List<PropertyEntry<?>> getPropertiesEntries() {
		return propertiesEntries;
	}

	public List<PropertyEntry<?>> getPropertiesUsedForCreationScheme() {
		if (propertiesUsedForCreationScheme == null) {
			propertiesUsedForCreationScheme = new ArrayList<>();
			propertiesUsedForCreationScheme.addAll(getPropertiesEntries());
		}
		return propertiesUsedForCreationScheme;
	}

	public PropertyEntry<?> newPropertyEntry() {
		PropertyEntry<?> returned = new PropertyEntry<>("property" + (getPropertiesEntries().size() + 1), getLocales(),
				getFocusedObject() instanceof FlexoConceptObject ? (FlexoConceptObject) getFocusedObject() : null);
		returned.setType(String.class);
		propertiesEntries.add(returned);
		getPropertyChangeSupport().firePropertyChange(PROPERTIES_ENTRIES, null, returned);
		return returned;
	}

	public void deletePropertyEntry(PropertyEntry<?> propertyEntryToDelete) {
		propertiesEntries.remove(propertyEntryToDelete);
		propertyEntryToDelete.delete();
		getPropertyChangeSupport().firePropertyChange(PROPERTIES_ENTRIES, propertyEntryToDelete, null);
	}

	public void propertyFirst(PropertyEntry<?> p) {
		getPropertiesEntries().remove(p);
		getPropertiesEntries().add(0, p);
		getPropertyChangeSupport().firePropertyChange(PROPERTIES_ENTRIES, null, getPropertiesEntries());
	}

	public void propertyUp(PropertyEntry<?> p) {
		int index = getPropertiesEntries().indexOf(p);
		if (index > 0) {
			getPropertiesEntries().remove(p);
			getPropertiesEntries().add(index - 1, p);
			getPropertyChangeSupport().firePropertyChange(PROPERTIES_ENTRIES, null, getPropertiesEntries());
		}
	}

	public void propertyDown(PropertyEntry<?> p) {
		int index = getPropertiesEntries().indexOf(p);
		if (index > -1) {
			getPropertiesEntries().remove(p);
			getPropertiesEntries().add(index + 1, p);
			getPropertyChangeSupport().firePropertyChange(PROPERTIES_ENTRIES, null, getPropertiesEntries());
		}
	}

	public void propertyLast(PropertyEntry<?> p) {
		getPropertiesEntries().remove(p);
		getPropertiesEntries().add(p);
		getPropertyChangeSupport().firePropertyChange(PROPERTIES_ENTRIES, null, getPropertiesEntries());
	}

	protected void performCreateProperties() {
		for (PropertyEntry<?> entry : getPropertiesEntries()) {
			entry.performCreateProperty(getNewFlexoConcept(), this);
		}
	}

	private static String paramNameForEntry(PropertyEntry<?> entry) {
		String capitalizedName = entry.getName().substring(0, 1).toUpperCase() + entry.getName().substring(1);
		if (capitalizedName.startsWith("A") || capitalizedName.startsWith("E") || capitalizedName.startsWith("I")
				|| capitalizedName.startsWith("O") || capitalizedName.startsWith("U")) {
			return "an" + capitalizedName;
		}
		return "a" + capitalizedName;
	}

	protected void performCreateBehaviours() {
		if (getDefineSomeBehaviours()) {
			if (getDefineDefaultCreationScheme()) {
				CreateFlexoBehaviour createCreationScheme = CreateFlexoBehaviour.actionType.makeNewEmbeddedAction(getNewFlexoConcept(),
						null, this);
				// "create" is a keyword: the default scheme is the anonymous one, declared as create() { ... }
				createCreationScheme.setAnonymous(true);
				createCreationScheme.setFlexoBehaviourClass(CreationScheme.class);
				for (PropertyEntry<?> entry : getPropertiesUsedForCreationScheme()) {
					BehaviourParameterEntry newEntry = createCreationScheme.newParameterEntry();
					newEntry.setParameterName(paramNameForEntry(entry));
					newEntry.setParameterType(entry.getType());
					newEntry.setContainer(entry.getContainer());
					newEntry.setDefaultValue(entry.getDefaultValue());
					newEntry.setParameterDescription(entry.getDescription());
				}
				createCreationScheme.doAction();
				CreationScheme creationScheme = (CreationScheme) createCreationScheme.getNewFlexoBehaviour();
				for (PropertyEntry<?> entry : getPropertiesUsedForCreationScheme()) {
					CreateEditionAction assignAction = CreateEditionAction.actionType
							.makeNewEmbeddedAction(creationScheme.getControlGraph(), null, this);
					assignAction.setEditionActionClass(ExpressionAction.class);
					assignAction.setAssignation(new DataBinding<>("this." + entry.getName()));
					assignAction.doAction();
					AssignationAction<?> createRightMember = (AssignationAction<?>) assignAction.getNewEditionAction();
					((ExpressionAction<?>) createRightMember.getAssignableAction())
							.setExpression(new DataBinding<>(paramNameForEntry(entry)));
				}

			}

			if (getDefineDefaultDeletionScheme()) {
				getNewFlexoConcept().generateDefaultDeletionScheme();
			}

			if (getDefineSynchronizationScheme()) {
				CreateFlexoBehaviour createSynchronizationScheme = CreateFlexoBehaviour.actionType
						.makeNewEmbeddedAction(getNewFlexoConcept(), null, this);
				createSynchronizationScheme.setFlexoBehaviourName("synchronize");
				createSynchronizationScheme.setFlexoBehaviourClass(SynchronizationScheme.class);
				createSynchronizationScheme.doAction();
			}

			if (getDefineCloningScheme()) {
				CreateFlexoBehaviour createCloningScheme = CreateFlexoBehaviour.actionType.makeNewEmbeddedAction(getNewFlexoConcept(), null,
						this);
				createCloningScheme.setFlexoBehaviourName("clone");
				createCloningScheme.setFlexoBehaviourClass(CloningScheme.class);
				createCloningScheme.doAction();
			}
		}
	}

	private boolean defineSomeBehaviours = false;
	private boolean defineDefaultCreationScheme = true;
	private boolean defineDefaultDeletionScheme = true;
	private boolean defineSynchronizationScheme = false;
	private boolean defineCloningScheme = false;

	public boolean getDefineSomeBehaviours() {
		return defineSomeBehaviours;
	}

	public boolean getDefineDefaultCreationScheme() {
		return defineDefaultCreationScheme;
	}

	public boolean getDefineDefaultDeletionScheme() {
		return defineDefaultDeletionScheme;
	}

	public boolean getDefineSynchronizationScheme() {
		return defineSynchronizationScheme;
	}

	public boolean getDefineCloningScheme() {
		return defineCloningScheme;
	}

	public void setDefineSomeBehaviours(boolean defineSomeBehaviours) {
		if (defineSomeBehaviours != this.defineSomeBehaviours) {
			this.defineSomeBehaviours = defineSomeBehaviours;
			getPropertyChangeSupport().firePropertyChange("defineSomeBehaviours", !defineSomeBehaviours, defineSomeBehaviours);
		}
	}

	public void setDefineDefaultCreationScheme(boolean defineDefaultCreationScheme) {
		if (defineDefaultCreationScheme != this.defineDefaultCreationScheme) {
			this.defineDefaultCreationScheme = defineDefaultCreationScheme;
			getPropertyChangeSupport().firePropertyChange("defineDefaultCreationScheme", !defineDefaultCreationScheme,
					defineDefaultCreationScheme);
		}
	}

	public void setDefineDefaultDeletionScheme(boolean defineDefaultDeletionScheme) {
		if (defineDefaultDeletionScheme != this.defineDefaultDeletionScheme) {
			this.defineDefaultDeletionScheme = defineDefaultDeletionScheme;
			getPropertyChangeSupport().firePropertyChange("defineDefaultDeletionScheme", !defineDefaultDeletionScheme,
					defineDefaultDeletionScheme);
		}
	}

	public void setDefineSynchronizationScheme(boolean defineSynchronizationScheme) {
		if (defineSynchronizationScheme != this.defineSynchronizationScheme) {
			this.defineSynchronizationScheme = defineSynchronizationScheme;
			getPropertyChangeSupport().firePropertyChange("defineSynchronizationScheme", !defineSynchronizationScheme,
					defineSynchronizationScheme);
		}
	}

	public void setDefineCloningScheme(boolean defineCloningScheme) {
		if (defineCloningScheme != this.defineCloningScheme) {
			this.defineCloningScheme = defineCloningScheme;
			getPropertyChangeSupport().firePropertyChange("defineCloningScheme", !defineCloningScheme, defineCloningScheme);
		}
	}

	public static class ParentFlexoConceptEntry extends PropertyChangedSupportDefaultImplementation {

		private FlexoConcept parentConcept;

		public ParentFlexoConceptEntry() {
			super();
		}

		public ParentFlexoConceptEntry(FlexoConcept parentConcept) {
			super();
			this.parentConcept = parentConcept;
		}

		public void delete() {
			parentConcept = null;
		}

		public FlexoConcept getParentConcept() {
			return parentConcept;
		}

		public void setParentConcept(FlexoConcept parentConcept) {
			if ((parentConcept == null && this.parentConcept != null)
					|| (parentConcept != null && !parentConcept.equals(this.parentConcept))) {
				FlexoConcept oldValue = this.parentConcept;
				this.parentConcept = parentConcept;
				getPropertyChangeSupport().firePropertyChange("parentConcept", oldValue, parentConcept);
			}
		}
	}

}
