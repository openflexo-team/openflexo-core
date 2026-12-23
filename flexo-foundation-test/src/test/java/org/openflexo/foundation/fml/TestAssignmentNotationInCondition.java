package org.openflexo.foundation.fml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.AfterClass;
import org.junit.Test;
import org.openflexo.connie.DataBinding;
import org.openflexo.foundation.test.OpenflexoTestCase;
import org.openflexo.foundation.fml.editionaction.FetchRequestCondition;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.pamela.validation.ProblemIssue;
import org.openflexo.pamela.validation.ValidationIssue;
import org.openflexo.pamela.validation.ValidationReport;

/**
 * A '=' in a condition is read as '==', reported as deprecated, and rewritten by the fix proposed with the warning (CORE-D-123)
 */
public class TestAssignmentNotationInCondition extends OpenflexoTestCase {

	@AfterClass
	public static void tearDownClass() {
		unloadServiceManager();
	}

	@Test
	public void theWarningProposesToRewriteTheCondition() throws Exception {
		instanciateTestServiceManager();
		CompilationUnitResource resource = serviceManager.getVirtualModelLibrary()
				.getCompilationUnitResource("http://openflexo.org/test/TestResourceCenter/LeadingDot.fml");
		assertNotNull(resource);
		FMLCompilationUnit unit = resource.getCompilationUnit();

		List<ProblemIssue<?, ?>> warnings = warnings(unit);
		assertEquals(2, warnings.size());
		// The resource is not saved: the fixture stays as it is
		for (ProblemIssue<?, ?> warning : warnings) {
			DataBinding<Boolean> condition = ((FetchRequestCondition) warning.getValidable()).getCondition();
			String meaning = condition.toString();
			warning.getFixProposals().get(0).apply(false);
			assertEquals(meaning, condition.toString());
			assertEquals(meaning, condition.getPrettyPrint());
		}
		assertEquals(0, warnings(unit).size());

		String text = unit.getFMLPrettyPrint();
		assertFalse(text, text.contains("selected.name = name"));
		assertFalse(text, text.contains(".tag.name = \"red\""));
	}

	private static List<ProblemIssue<?, ?>> warnings(FMLCompilationUnit unit) throws Exception {
		List<ProblemIssue<?, ?>> returned = new ArrayList<>();
		ValidationReport report = serviceManager.getVirtualModelLibrary().getFMLValidationModel().validate(unit.getVirtualModel());
		for (ValidationIssue<?, ?> issue : report.getAllIssues()) {
			if (issue instanceof ProblemIssue && ((ProblemIssue<?, ?>) issue)
					.getValidationRule() instanceof FetchRequestCondition.AssignmentNotationInConditionIsDeprecated) {
				returned.add((ProblemIssue<?, ?>) issue);
			}
		}
		return returned;
	}
}
