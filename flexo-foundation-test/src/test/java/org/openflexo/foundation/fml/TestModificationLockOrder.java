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

package org.openflexo.foundation.fml;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.AfterClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.fml.rm.CompilationUnitResourceFactory;
import org.openflexo.foundation.resource.DirectoryResourceCenter;
import org.openflexo.foundation.test.OpenflexoTestCase;
import org.openflexo.test.OrderedRunner;
import org.openflexo.test.TestOrder;

/**
 * CORE-D-102: marking an FML object modified must not hold the lock of the object while it marks its compilation unit, and
 * {@link FlexoObject#runWithoutMarkingModified(Runnable)} only ignores the modifications of the calling thread.
 */
@RunWith(OrderedRunner.class)
public class TestModificationLockOrder extends OpenflexoTestCase {

	private static VirtualModel virtualModel;
	private static FMLCompilationUnit compilationUnit;
	private static CreationScheme creationScheme;

	@AfterClass
	public static void tearDownClass() {
		deleteTestResourceCenters();
		unloadServiceManager();
	}

	@Test
	@TestOrder(1)
	public void testSetUp() throws Exception {
		instanciateTestServiceManager();
		DirectoryResourceCenter resourceCenter = makeNewDirectoryResourceCenter();
		FMLTechnologyAdapter fmlTA = serviceManager.getTechnologyAdapterService().getTechnologyAdapter(FMLTechnologyAdapter.class);
		CompilationUnitResourceFactory factory = fmlTA.getCompilationUnitResourceFactory();
		CompilationUnitResource resource = factory.makeTopLevelCompilationUnitResource("LockOrder", "http://openflexo.org/test/LockOrder.fml",
				fmlTA.getGlobalRepository(resourceCenter).getRootFolder(), true);
		virtualModel = resource.getLoadedResourceData().getVirtualModel();
		compilationUnit = virtualModel.getCompilationUnit();
		creationScheme = virtualModel.getFMLModelFactory().newCreationScheme();
		creationScheme.setName("init");
		virtualModel.addToFlexoBehaviours(creationScheme);
		assertSame(compilationUnit, creationScheme.getResourceData());
	}

	/**
	 * When an object marks its compilation unit, the thread does not hold the lock of the object
	 */
	@Test
	@TestOrder(2)
	public void testCompilationUnitMarkedWithoutHoldingTheObjectLock() {
		compilationUnit.clearIsModified();
		AtomicBoolean notified = new AtomicBoolean();
		AtomicBoolean heldObjectLock = new AtomicBoolean();
		java.beans.PropertyChangeListener listener = evt -> {
			if ("FMLPrettyPrint".equals(evt.getPropertyName())) {
				notified.set(true);
				heldObjectLock.compareAndSet(false, Thread.holdsLock(creationScheme));
			}
		};
		compilationUnit.getPropertyChangeSupport().addPropertyChangeListener(listener);
		try {
			creationScheme.setIsModified();
		} finally {
			compilationUnit.getPropertyChangeSupport().removePropertyChangeListener(listener);
		}
		assertTrue(notified.get());
		assertFalse("the lock of the creation scheme was held while its compilation unit was marked", heldObjectLock.get());
		assertTrue(compilationUnit.isModified());
	}

	/**
	 * The interleaving of the deadlock: a thread holds the compilation unit (as its pretty-print does) and reaches the creation scheme
	 * (linking its pretty-print node), while another thread marks the creation scheme modified. Last of the class: when it fails, the two
	 * threads stay deadlocked on the fixture.
	 */
	@Test
	@TestOrder(4)
	public void testNoDeadlockBetweenPrettyPrintAndModification() throws Exception {
		compilationUnit.clearIsModified();
		creationScheme.setModified(false);
		Thread modifier = new Thread(() -> creationScheme.setIsModified(), "CORE-D-102 modifier");
		modifier.setDaemon(true);
		CountDownLatch done = new CountDownLatch(1);
		AtomicBoolean reachedInterleaving = new AtomicBoolean();
		Thread printer = new Thread(() -> {
			synchronized (compilationUnit) {
				modifier.start();
				// As in the dump of CORE-D-102: the modifying thread waits for the compilation unit
				reachedInterleaving.set(waitUntilBlocked(modifier));
				creationScheme.runWithoutMarkingModified(() -> {
				});
				synchronized (creationScheme) {
					// Before the fix, the modifying thread held this lock while it waited for the compilation unit
				}
			}
			done.countDown();
		}, "CORE-D-102 printer");
		printer.setDaemon(true);
		printer.start();
		assertTrue("deadlock between the pretty-print and the modification", done.await(20, TimeUnit.SECONDS));
		assertTrue("the modifying thread never waited for the compilation unit: the interleaving was not tested", reachedInterleaving.get());
		modifier.join(20000);
		assertFalse(modifier.isAlive());
		assertTrue(compilationUnit.isModified());
	}

	/**
	 * runWithoutMarkingModified() ignores the modifications of the calling thread only
	 */
	@Test
	@TestOrder(3)
	public void testRunWithoutMarkingModifiedIsPerThread() throws Exception {
		compilationUnit.clearIsModified();
		creationScheme.setModified(false);
		creationScheme.runWithoutMarkingModified(() -> {
			creationScheme.setIsModified();
			assertFalse(creationScheme.isModified());
			assertFalse(compilationUnit.isModified());
			Thread other = new Thread(() -> creationScheme.setIsModified());
			other.start();
			try {
				other.join(10000);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			assertTrue("another thread's modification was ignored", creationScheme.isModified());
		});
		assertTrue(compilationUnit.isModified());
		assertNotNull(creationScheme.getName());
	}

	/**
	 * Wait (at most 10 seconds) until the supplied thread is blocked on a lock; tell whether it was
	 */
	private static boolean waitUntilBlocked(Thread thread) {
		long end = System.currentTimeMillis() + 10000;
		while (System.currentTimeMillis() < end) {
			if (thread.getState() == Thread.State.BLOCKED) {
				return true;
			}
			Thread.onSpinWait();
		}
		return false;
	}

}
